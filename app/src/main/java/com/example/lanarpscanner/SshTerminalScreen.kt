package com.example.lanarpscanner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@Composable
fun SshTerminalScreen() {
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("22") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var knownHost by remember { mutableStateOf("") }
    var command by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val output = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("SSH-терминал", style = MaterialTheme.typography.headlineSmall)
        Text("Проверка ключа сервера обязательна. Вставьте строку из known_hosts, полученную по доверенному каналу.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(host, { host = it }, label = { Text("Хост или IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(username, { username = it }, label = { Text("Пользователь") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Порт") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(90.dp))
        }
        OutlinedTextField(password, { password = it }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(knownHost, { knownHost = it }, label = { Text("Строка known_hosts для этого сервера") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(command, { command = it }, label = { Text("Команда") }, singleLine = true, modifier = Modifier.weight(1f))
            IconButton(enabled = !busy, onClick = {
                val h = host.trim(); val u = username.trim(); val pw = password; val kh = knownHost.trim(); val cmd = command.trim(); val p = port.toIntOrNull() ?: 22
                if (h.isBlank() || u.isBlank() || cmd.isBlank() || kh.isBlank() || p !in 1..65535) {
                    output.add("Заполните хост, пользователя, порт, known_hosts и команду")
                    return@IconButton
                }
                busy = true
                output.add("$ $cmd")
                command = ""
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val client = JSch()
                            client.setKnownHosts(ByteArrayInputStream((kh + "\n").toByteArray(Charsets.UTF_8)))
                            val session = client.getSession(u, h, p)
                            session.setPassword(pw)
                            session.setConfig("StrictHostKeyChecking", "yes")
                            session.connect(8000)
                            try {
                                val channel = session.openChannel("exec") as ChannelExec
                                val stdout = ByteArrayOutputStream()
                                val stderr = ByteArrayOutputStream()
                                channel.setCommand(cmd)
                                channel.setOutputStream(stdout)
                                channel.setErrStream(stderr)
                                channel.connect(5000)
                                val deadline = System.currentTimeMillis() + 20000
                                while (!channel.isClosed && System.currentTimeMillis() < deadline) Thread.sleep(100)
                                val response = stdout.toString("UTF-8") + stderr.toString("UTF-8")
                                val exit = channel.exitStatus
                                channel.disconnect()
                                response.ifBlank { "Команда завершена (код $exit)" }
                            } finally { session.disconnect() }
                        }.getOrElse { "SSH: ${it.message ?: "ошибка подключения"}" }
                    }
                    output.addAll(result.lines().filter { it.isNotEmpty() })
                    busy = false
                }
            }) { Icon(Icons.Rounded.Send, contentDescription = "Выполнить команду") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(output) { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
