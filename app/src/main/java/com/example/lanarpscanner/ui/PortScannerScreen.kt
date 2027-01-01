package com.example.lanarpscanner.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lanarpscanner.PortCatalog
import com.example.lanarpscanner.PortScanUiState
import com.example.lanarpscanner.ScanProtocol
import com.example.lanarpscanner.ScannerColors

@Composable
internal fun PortScannerScreen(
    state: PortScanUiState,
    gatewayIp: String?,
    onHostChange: (String) -> Unit,
    onRangeChange: (String, String) -> Unit,
    onPreset: (Int, Int) -> Unit,
    onProtocolChange: (ScanProtocol) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScanProtocol.entries.forEach { protocol ->
                val selected = state.protocol == protocol
                FilterChip(
                    selected = selected,
                    enabled = !state.isRunning,
                    onClick = { onProtocolChange(protocol) },
                    label = { Text(protocol.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ScannerColors.AccentMuted,
                        selectedLabelColor = ScannerColors.Accent,
                        containerColor = ScannerColors.Surface,
                        labelColor = ScannerColors.TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = !state.isRunning,
                        selected = selected,
                        borderColor = ScannerColors.Border,
                        selectedBorderColor = ScannerColors.Accent.copy(alpha = 0.6f)
                    )
                )
            }
            if (state.protocol == ScanProtocol.UDP) {
                Text(
                    text = "Показывает отвечающие UDP-сервисы",
                    fontSize = 11.sp,
                    color = ScannerColors.TextMuted
                )
            }
        }

        OutlinedTextField(
            value = state.host,
            onValueChange = onHostChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Целевой IP-адрес или домен") },
            shape = RoundedCornerShape(14.dp),
            colors = scannerTextFieldColors()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = state.startPort,
                onValueChange = { onRangeChange(it.filter(Char::isDigit), state.endPort) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Порт от") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                colors = scannerTextFieldColors()
            )
            OutlinedTextField(
                value = state.endPort,
                onValueChange = { onRangeChange(state.startPort, it.filter(Char::isDigit)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Порт до") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                colors = scannerTextFieldColors()
            )
        }

        val presets = listOf(
            Triple("1–1024", 1, 1024),
            Triple("Веб (80–8443)", 80, 8443),
            Triple("1–100", 1, 100),
            Triple("1–5000", 1, 5000)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (gatewayIp != null && state.host != gatewayIp) {
                item {
                    FilterChip(
                        selected = false,
                        onClick = { onHostChange(gatewayIp) },
                        label = { Text("Шлюз: $gatewayIp", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ScannerColors.Surface,
                            labelColor = ScannerColors.Secondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = ScannerColors.Secondary.copy(alpha = 0.4f)
                        )
                    )
                }
            }
            items(presets) { (label, s, e) ->
                val active = state.startPort == s.toString() && state.endPort == e.toString()
                FilterChip(
                    selected = active,
                    onClick = { onPreset(s, e) },
                    label = { Text(label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ScannerColors.AccentMuted,
                        selectedLabelColor = ScannerColors.Accent,
                        containerColor = ScannerColors.Surface,
                        labelColor = ScannerColors.TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = active,
                        borderColor = ScannerColors.Border,
                        selectedBorderColor = ScannerColors.Accent.copy(alpha = 0.6f)
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onStart,
                enabled = !state.isRunning,
                modifier = Modifier
                    .weight(2f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ScannerColors.Accent,
                    contentColor = Color(0xFF04201C)
                )
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("СКАНИРОВАТЬ", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onStop,
                enabled = state.isRunning,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ScannerColors.Danger,
                    contentColor = Color.White
                )
            ) {
                Text("СТОП", fontWeight = FontWeight.Bold)
            }
        }

        if (state.errorText != null) {
            Text(state.errorText, color = ScannerColors.Danger, fontSize = 13.sp)
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (state.isRunning || state.progress > 0f) {
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = ScannerColors.Accent,
                    trackColor = ScannerColors.SurfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }
            Text(state.statusText, fontSize = 12.sp, color = ScannerColors.TextSecondary)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.openPorts, key = { it }) { port ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = ScannerColors.Surface),
                    border = BorderStroke(1.dp, ScannerColors.Border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(ScannerColors.Accent)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Порт $port (${state.protocol.label})",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = ScannerColors.TextPrimary
                            )
                            Text(
                                text = "Сервис: ${PortCatalog.serviceName(port)} · ОТКРЫТ",
                                fontSize = 12.sp,
                                color = ScannerColors.Accent
                            )
                        }
                        if (state.protocol == ScanProtocol.TCP && PortCatalog.isWebPort(port)) {
                            OutlinedButton(
                                onClick = { openInBrowser(context, PortCatalog.webUrl(state.host.trim(), port)) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, ScannerColors.Accent.copy(alpha = 0.5f))
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Открыть", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
