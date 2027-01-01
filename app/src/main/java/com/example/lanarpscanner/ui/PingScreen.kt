package com.example.lanarpscanner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lanarpscanner.PingUiState
import com.example.lanarpscanner.ScannerColors

@Composable
internal fun PingScreen(
    state: PingUiState,
    gatewayIp: String?,
    onHostChange: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    LaunchedEffect(state.lines.size) {
        if (state.lines.isNotEmpty()) {
            listState.animateScrollToItem(state.lines.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = state.host,
            onValueChange = onHostChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("IP-адрес или домен") },
            shape = RoundedCornerShape(14.dp),
            colors = scannerTextFieldColors()
        )

        val presets = buildList {
            if (gatewayIp != null) add("Шлюз ($gatewayIp)" to gatewayIp)
            add("1.1.1.1" to "1.1.1.1")
            add("8.8.8.8" to "8.8.8.8")
            add("google.com" to "google.com")
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(presets) { (label, target) ->
                FilterChip(
                    selected = state.host == target,
                    onClick = { onHostChange(target) },
                    label = { Text(label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ScannerColors.AccentMuted,
                        selectedLabelColor = ScannerColors.Accent,
                        containerColor = ScannerColors.Surface,
                        labelColor = ScannerColors.TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = state.host == target,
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
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ScannerColors.Accent,
                    contentColor = Color(0xFF04201C)
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("СТАРТ", fontWeight = FontWeight.Bold)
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
                Icon(Icons.Rounded.Stop, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("СТОП", fontWeight = FontWeight.Bold)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatTile("Отпр.", "${state.sent}", Modifier.weight(1f))
            StatTile("Потери", "${state.lossPercent}%", Modifier.weight(1f))
            StatTile("Средн.", state.avgMs?.let { "%.1f".format(it) } ?: "—", Modifier.weight(1f))
            StatTile(
                "Мин/Макс",
                if (state.minMs != null && state.maxMs != null) {
                    "${state.minMs.toInt()}/${state.maxMs.toInt()}"
                } else {
                    "—"
                },
                Modifier.weight(1f)
            )
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = ScannerColors.Surface),
            border = BorderStroke(1.dp, ScannerColors.Border)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ScannerColors.SurfaceElevated)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("ВЫВОД ТЕРМИНАЛА", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ScannerColors.TextSecondary)
                    if (state.lines.isNotEmpty()) {
                        IconButton(
                            onClick = { copyToClipboard(context, "Ping log", state.lines.joinToString("\n")) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Копировать", tint = ScannerColors.TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (state.lines.isEmpty()) {
                        item {
                            Text(
                                text = "Нажмите «Старт» для запуска ICMP-пинга…",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = ScannerColors.TextMuted
                            )
                        }
                    } else {
                        items(state.lines) { line ->
                            val lineColor = when {
                                line.startsWith("$") -> ScannerColors.Accent
                                line.contains("error", ignoreCase = true) || line.contains("Ошибка") || line.contains("unreachable", ignoreCase = true) -> ScannerColors.Danger
                                line.startsWith("---") -> ScannerColors.Secondary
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
    }
}
