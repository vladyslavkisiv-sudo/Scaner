package com.example.lanarpscanner.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lanarpscanner.HostKeyPrompt
import com.example.lanarpscanner.ScannerColors
import com.example.lanarpscanner.SshUiState

@Composable
internal fun SshTerminalScreen(
    state: SshUiState,
    gatewayIp: String?,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onAuthModeChange: (Boolean) -> Unit,
    onPrivateKeyChange: (String) -> Unit,
    onPrivateKeyPassphraseChange: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onCommandInputChange: (String) -> Unit,
    onSendCommand: (String?) -> Unit,
    onSendControl: (String) -> Unit,
    onClearTerminal: () -> Unit,
    onClearTrustedHosts: () -> Unit,
    onAnswerHostKeyPrompt: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var showPassword by remember { mutableStateOf(false) }

    LaunchedEffect(state.terminalLines.size, state.terminalLines.lastOrNull()) {
        if (state.terminalLines.isNotEmpty()) {
            listState.animateScrollToItem(state.terminalLines.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Collapsible connection card (compact header when connected so terminal gets max height)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = ScannerColors.Surface),
            border = BorderStroke(
                1.dp,
                if (state.isConnected) ScannerColors.Accent.copy(alpha = 0.5f) else ScannerColors.Border
            )
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        state.isConnected -> ScannerColors.Accent
                                        state.isConnecting -> ScannerColors.Warning
                                        else -> ScannerColors.TextMuted
                                    }
                                )
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = state.statusText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (state.isConnected) ScannerColors.Accent else ScannerColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                    if (state.isConnected || state.isConnecting) {
                        Button(
                            onClick = onDisconnect,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ScannerColors.Danger,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Отключить", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                AnimatedVisibility(visible = !state.isConnected) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.host,
                                onValueChange = onHostChange,
                                enabled = !state.isConnecting,
                                label = { Text("Хост / IP") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = scannerTextFieldColors()
                            )
                            OutlinedTextField(
                                value = state.port,
                                onValueChange = onPortChange,
                                enabled = !state.isConnecting,
                                label = { Text("Порт") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(92.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = scannerTextFieldColors()
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = state.username,
                                onValueChange = onUsernameChange,
                                enabled = !state.isConnecting,
                                label = { Text("Пользователь") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = scannerTextFieldColors()
                            )
                            if (gatewayIp != null && state.host != gatewayIp) {
                                OutlinedButton(
                                    onClick = { onHostChange(gatewayIp) },
                                    enabled = !state.isConnecting,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
                                    border = BorderStroke(1.dp, ScannerColors.Secondary.copy(alpha = 0.5f))
                                ) {
                                    Text("Шлюз", fontSize = 12.sp, color = ScannerColors.Secondary)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !state.usePrivateKey,
                                enabled = !state.isConnecting,
                                onClick = { onAuthModeChange(false) },
                                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Пароль", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ScannerColors.AccentMuted,
                                    selectedLabelColor = ScannerColors.Accent,
                                    containerColor = ScannerColors.SurfaceVariant,
                                    labelColor = ScannerColors.TextSecondary
                                )
                            )
                            FilterChip(
                                selected = state.usePrivateKey,
                                enabled = !state.isConnecting,
                                onClick = { onAuthModeChange(true) },
                                leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("SSH-ключ", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ScannerColors.AccentMuted,
                                    selectedLabelColor = ScannerColors.Accent,
                                    containerColor = ScannerColors.SurfaceVariant,
                                    labelColor = ScannerColors.TextSecondary
                                )
                            )
                            Spacer(Modifier.weight(1f))
                            if (state.trustedHostCount > 0) {
                                TextButton(
                                    onClick = onClearTrustedHosts,
                                    enabled = !state.isConnecting,
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) {
                                    Text("Ключи (${state.trustedHostCount}) ✕", fontSize = 11.sp, color = ScannerColors.TextSecondary)
                                }
                            }
                        }

                        if (!state.usePrivateKey) {
                            OutlinedTextField(
                                value = state.password,
                                onValueChange = onPasswordChange,
                                enabled = !state.isConnecting,
                                label = { Text("Пароль") },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "Показать пароль",
                                            tint = ScannerColors.TextSecondary
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = scannerTextFieldColors()
                            )
                        } else {
                            OutlinedTextField(
                                value = state.privateKeyPem,
                                onValueChange = onPrivateKeyChange,
                                enabled = !state.isConnecting,
                                label = { Text("Приватный ключ (PEM / OpenSSH)") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = scannerTextFieldColors()
                            )
                            OutlinedTextField(
                                value = state.privateKeyPassphrase,
                                onValueChange = onPrivateKeyPassphraseChange,
                                enabled = !state.isConnecting,
                                label = { Text("Парольная фраза ключа (если есть)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = scannerTextFieldColors()
                            )
                        }

                        Button(
                            onClick = onConnect,
                            enabled = !state.isConnecting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ScannerColors.Accent,
                                contentColor = Color(0xFF04201C)
                            )
                        ) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (state.isConnecting) "ПОДКЛЮЧЕНИЕ…" else "ПОДКЛЮЧИТЬСЯ ПО SSH",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (state.isConnecting) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = ScannerColors.Accent,
                        trackColor = ScannerColors.SurfaceVariant
                    )
                }
            }
        }

        if (state.errorText != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ScannerColors.DangerMuted,
                border = BorderStroke(1.dp, ScannerColors.Danger.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ScannerColors.Danger, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(state.errorText, color = ScannerColors.TextPrimary, fontSize = 12.sp)
                }
            }
        }

        // Terminal console card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF080E14)),
            border = BorderStroke(1.dp, ScannerColors.Border)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ScannerColors.SurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (state.isConnected) "SSH · ${state.username}@${state.host}" else "КОНСОЛЬ SSH",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (state.isConnected) ScannerColors.Accent else ScannerColors.TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.terminalLines.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    copyToClipboard(context, "SSH log", state.terminalLines.joinToString("\n"))
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Копировать", tint = ScannerColors.TextSecondary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = onClearTerminal,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Очистить", tint = ScannerColors.TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (state.terminalLines.isEmpty()) {
                        item {
                            Text(
                                text = "Подключитесь к серверу, чтобы открыть интерактивный SSH-терминал.\nОтпечаток ключа проверяется при первом подключении (TOFU).",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = ScannerColors.TextMuted
                            )
                        }
                    } else {
                        itemsIndexed(state.terminalLines) { _, line ->
                            val lineColor = when {
                                line.startsWith("---") -> ScannerColors.Secondary
                                line.startsWith("Ошибка SSH:") -> ScannerColors.Danger
                                else -> ScannerColors.TextPrimary
                            }
                            Text(
                                text = line,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = lineColor
                            )
                        }
                    }
                }
            }
        }

        // Quick keys & command input bar (active while connected)
        if (state.isConnected) {
            val quickActions = listOf(
                "Ctrl+C" to { onSendControl("\u0003") },
                "Ctrl+D" to { onSendControl("\u0004") },
                "Tab" to { onSendControl("\t") },
                "ls -la" to { onSendCommand("ls -la") },
                "uname -a" to { onSendCommand("uname -a") },
                "df -h" to { onSendCommand("df -h") },
                "clear" to { onClearTerminal() }
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(quickActions) { (label, action) ->
                    FilterChip(
                        selected = false,
                        onClick = action,
                        label = {
                            Text(
                                label,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ScannerColors.Surface,
                            labelColor = ScannerColors.Accent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = ScannerColors.Border
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.commandInput,
                    onValueChange = onCommandInputChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Введите команду…", fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSendCommand(null) }),
                    shape = RoundedCornerShape(12.dp),
                    colors = scannerTextFieldColors()
                )
                Button(
                    onClick = { onSendCommand(null) },
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerColors.Accent,
                        contentColor = Color(0xFF04201C)
                    )
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = "Отправить", modifier = Modifier.size(20.dp))
                }
            }
        }
    }

    state.pendingHostKeyPrompt?.let { prompt ->
        HostKeyVerificationDialog(
            prompt = prompt,
            onAccept = { onAnswerHostKeyPrompt(true) },
            onReject = { onAnswerHostKeyPrompt(false) }
        )
    }
}

@Composable
private fun HostKeyVerificationDialog(
    prompt: HostKeyPrompt,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onReject,
        containerColor = ScannerColors.Surface,
        titleContentColor = if (prompt.isKeyChanged) ScannerColors.Danger else ScannerColors.TextPrimary,
        textContentColor = ScannerColors.TextPrimary,
        icon = {
            Icon(
                imageVector = if (prompt.isKeyChanged) Icons.Rounded.Warning else Icons.Rounded.Key,
                contentDescription = null,
                tint = if (prompt.isKeyChanged) ScannerColors.Danger else ScannerColors.Accent
            )
        },
        title = {
            Text(
                text = if (prompt.isKeyChanged) {
                    "Ключ сервера изменился!"
                } else {
                    "Подтверждение SSH-ключа"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (prompt.isKeyChanged) {
                        "Отпечаток хоста ${prompt.host}:${prompt.port} не совпадает с ранее сохранённым. Это может быть переустановка сервера или атака MITM."
                    } else {
                        "Вы впервые подключаетесь к ${prompt.host}:${prompt.port}. Проверьте отпечаток сервера перед продолжением:"
                    },
                    fontSize = 13.sp,
                    color = ScannerColors.TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ScannerColors.SurfaceElevated,
                    border = BorderStroke(1.dp, ScannerColors.Border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Тип: ${prompt.keyType}", fontSize = 12.sp, color = ScannerColors.TextSecondary)
                        Text(
                            text = prompt.fingerprintSha256,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (prompt.isKeyChanged) ScannerColors.Danger else ScannerColors.Accent
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (prompt.isKeyChanged) ScannerColors.Danger else ScannerColors.Accent,
                    contentColor = if (prompt.isKeyChanged) Color.White else Color(0xFF04201C)
                )
            ) {
                Text(
                    text = if (prompt.isKeyChanged) "Заменить ключ" else "Доверять",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onReject) {
                Text("Отмена", color = ScannerColors.TextSecondary)
            }
        }
    )
}
