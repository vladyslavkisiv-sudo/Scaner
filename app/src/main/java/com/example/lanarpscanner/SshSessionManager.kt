package com.example.lanarpscanner

import android.content.Context
import android.util.Base64
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class HostKeyPrompt(
    val host: String,
    val port: Int,
    val keyType: String,
    val fingerprintSha256: String,
    val isKeyChanged: Boolean
)

/**
 * Manages a persistent interactive SSH shell session with Trust-On-First-Use (TOFU)
 * host-key verification backed by app-private SharedPreferences.
 */
class SshSessionManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var session: Session? = null

    @Volatile
    private var channel: ChannelShell? = null

    @Volatile
    private var outputStream: OutputStream? = null

    @Volatile
    private var readerThread: Thread? = null

    private val connectedFlag = AtomicBoolean(false)
    private val pendingDecisionLatch = AtomicReference<CountDownLatch?>(null)
    private val pendingDecisionValue = AtomicBoolean(false)
    private val pendingChangedHostKey = AtomicReference<HostKeyPrompt?>(null)

    fun isConnected(): Boolean = connectedFlag.get() && session?.isConnected == true && channel?.isConnected == true

    fun trustedHostCount(): Int = prefs.all.size

    fun clearTrustedHosts() {
        prefs.edit().clear().apply()
    }

    fun resolveHostKeyPrompt(accept: Boolean) {
        pendingDecisionValue.set(accept)
        pendingDecisionLatch.getAndSet(null)?.countDown()
    }

    fun removeTrustedHost(host: String, port: Int) {
        prefs.edit().remove(hostPrefKey(host, port)).apply()
    }

    /**
     * Connects to the remote SSH server using an interactive PTY shell.
     * Must be invoked from a background IO thread.
     */
    fun connect(
        host: String,
        port: Int,
        username: String,
        password: String,
        privateKeyPem: String?,
        privateKeyPassphrase: String?,
        onOutput: (String) -> Unit,
        onHostKeyPrompt: (HostKeyPrompt) -> Unit,
        onDisconnected: (String?) -> Unit
    ) {
        disconnect(notify = false)
        pendingChangedHostKey.set(null)

        val jsch = JSch()
        if (!privateKeyPem.isNullOrBlank()) {
            val passBytes = privateKeyPassphrase?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
            jsch.addIdentity(
                "nettools-key",
                privateKeyPem.trim().toByteArray(Charsets.UTF_8),
                null,
                passBytes
            )
        }

        val repo = PrefsHostKeyRepository(
            host = host,
            port = port,
            onKeyChangedDetected = { prompt -> pendingChangedHostKey.set(prompt) }
        )
        jsch.setHostKeyRepository(repo)

        val newSession = jsch.getSession(username, host, port)
        if (privateKeyPem.isNullOrBlank()) {
            newSession.setPassword(password)
        }
        newSession.setConfig("StrictHostKeyChecking", "ask")
        newSession.setConfig("PreferredAuthentications", "publickey,password,keyboard-interactive")
        newSession.setServerAliveInterval(15_000)
        newSession.setServerAliveCountMax(3)

        newSession.userInfo = object : UserInfo {
            override fun getPassphrase(): String? = privateKeyPassphrase?.takeIf { it.isNotEmpty() }
            override fun getPassword(): String? = password.takeIf { privateKeyPem.isNullOrBlank() }
            override fun promptPassword(message: String?): Boolean = privateKeyPem.isNullOrBlank()
            override fun promptPassphrase(message: String?): Boolean = !privateKeyPassphrase.isNullOrEmpty()
            override fun showMessage(message: String?) {
                if (!message.isNullOrBlank()) onOutput(message)
            }

            override fun promptYesNo(message: String?): Boolean {
                val hk = newSession.hostKey
                val prompt = HostKeyPrompt(
                    host = host,
                    port = port,
                    keyType = hk?.type ?: "unknown",
                    fingerprintSha256 = hk?.key?.let { sha256FromBase64Key(it) } ?: "unknown",
                    isKeyChanged = false
                )
                val latch = CountDownLatch(1)
                pendingDecisionValue.set(false)
                pendingDecisionLatch.set(latch)
                onHostKeyPrompt(prompt)
                val answered = runCatching { latch.await(120, TimeUnit.SECONDS) }.getOrDefault(false)
                pendingDecisionLatch.set(null)
                return answered && pendingDecisionValue.get()
            }
        }

        try {
            newSession.connect(10_000)
        } catch (e: Exception) {
            runCatching { newSession.disconnect() }
            val changed = pendingChangedHostKey.getAndSet(null)
            if (changed != null) {
                onHostKeyPrompt(changed)
                throw HostKeyChangedException(changed)
            }
            throw e
        }

        val shell = newSession.openChannel("shell") as ChannelShell
        shell.setPty(true)
        shell.setPtyType("dumb")
        shell.setPtySize(100, 36, 800, 600)

        val input: InputStream = shell.inputStream
        val output: OutputStream = shell.outputStream

        try {
            shell.connect(8_000)
        } catch (e: Exception) {
            runCatching { shell.disconnect() }
            runCatching { newSession.disconnect() }
            throw e
        }

        session = newSession
        channel = shell
        outputStream = output
        connectedFlag.set(true)

        val reader = Thread({
            val buf = ByteArray(4096)
            var disconnectReason: String? = null
            try {
                while (connectedFlag.get()) {
                    val read = input.read(buf)
                    if (read < 0) break
                    if (read > 0) {
                        val chunk = String(buf, 0, read, Charsets.UTF_8)
                        onOutput(InputValidation.stripAnsi(chunk))
                    }
                }
            } catch (e: Exception) {
                if (connectedFlag.get()) {
                    disconnectReason = e.message ?: "Соединение разорвано"
                }
            } finally {
                val wasConnected = connectedFlag.getAndSet(false)
                cleanupInternal()
                if (wasConnected) {
                    onDisconnected(disconnectReason)
                }
            }
        }, "ssh-shell-reader")
        reader.isDaemon = true
        readerThread = reader
        reader.start()
    }

    fun sendRaw(text: String) {
        val out = outputStream ?: return
        if (!isConnected()) return
        synchronized(out) {
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    fun sendCommand(command: String) {
        sendRaw("$command\n")
    }

    fun disconnect(notify: Boolean = false, onDisconnected: ((String?) -> Unit)? = null) {
        pendingDecisionLatch.getAndSet(null)?.countDown()
        val wasConnected = connectedFlag.getAndSet(false)
        cleanupInternal()
        if (notify && wasConnected) {
            onDisconnected?.invoke(null)
        }
    }

    private fun cleanupInternal() {
        runCatching { outputStream?.close() }
        outputStream = null
        runCatching { channel?.disconnect() }
        channel = null
        runCatching { session?.disconnect() }
        session = null
        readerThread?.interrupt()
        readerThread = null
    }

    private inner class PrefsHostKeyRepository(
        private val host: String,
        private val port: Int,
        private val onKeyChangedDetected: (HostKeyPrompt) -> Unit
    ) : HostKeyRepository {
        override fun check(hostArg: String?, key: ByteArray?): Int {
            if (key == null) return HostKeyRepository.NOT_INCLUDED
            val prefKey = hostPrefKey(host, port)
            val saved = prefs.getString(prefKey, null) ?: return HostKeyRepository.NOT_INCLUDED
            val incomingB64 = Base64.encodeToString(key, Base64.NO_WRAP)
            return if (saved == incomingB64) {
                HostKeyRepository.OK
            } else {
                onKeyChangedDetected(
                    HostKeyPrompt(
                        host = host,
                        port = port,
                        keyType = "SSH host key",
                        fingerprintSha256 = sha256Fingerprint(key),
                        isKeyChanged = true
                    )
                )
                HostKeyRepository.CHANGED
            }
        }

        override fun add(hostkey: HostKey?, ui: UserInfo?) {
            val keyB64 = hostkey?.key ?: return
            prefs.edit().putString(hostPrefKey(host, port), keyB64).apply()
        }

        override fun remove(hostArg: String?, type: String?) {
            prefs.edit().remove(hostPrefKey(host, port)).apply()
        }

        override fun remove(hostArg: String?, type: String?, key: ByteArray?) {
            prefs.edit().remove(hostPrefKey(host, port)).apply()
        }

        override fun getKnownHostsRepositoryID(): String = "NetToolsSshTrustedHosts"

        override fun getHostKey(): Array<HostKey> = emptyArray()

        override fun getHostKey(hostArg: String?, type: String?): Array<HostKey> = emptyArray()
    }

    class HostKeyChangedException(val prompt: HostKeyPrompt) :
        Exception("Ключ хоста ${prompt.host}:${prompt.port} изменился!")

    companion object {
        private const val PREFS_NAME = "nettools_ssh_known_hosts"

        private fun hostPrefKey(host: String, port: Int): String = "${host.trim().lowercase()}:$port"

        fun sha256Fingerprint(rawKey: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(rawKey)
            return "SHA256:" + Base64.encodeToString(digest, Base64.NO_WRAP or Base64.NO_PADDING)
        }

        private fun sha256FromBase64Key(base64Key: String): String =
            runCatching {
                val raw = Base64.decode(base64Key, Base64.DEFAULT)
                sha256Fingerprint(raw)
            }.getOrDefault(base64Key.take(32))
    }
}
