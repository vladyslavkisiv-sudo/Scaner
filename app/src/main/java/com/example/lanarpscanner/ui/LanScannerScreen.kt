package com.example.lanarpscanner.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lanarpscanner.Device
import com.example.lanarpscanner.DeviceFilter
import com.example.lanarpscanner.DeviceType
import com.example.lanarpscanner.DiscoverySource
import com.example.lanarpscanner.InputValidation
import com.example.lanarpscanner.LanUiState
import com.example.lanarpscanner.PortCatalog
import com.example.lanarpscanner.ScannerColors

@Composable
internal fun LanScannerScreen(
    state: LanUiState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (DeviceFilter) -> Unit,
    onDeviceClick: (Device) -> Unit
) {
    val filteredDevices = remember(state.devices, state.searchQuery, state.filter) {
        val q = state.searchQuery.trim().lowercase()
        state.devices.filter { d ->
            val matchesFilter = when (state.filter) {
                DeviceFilter.ALL -> true
                DeviceFilter.WITH_PORTS -> d.openPorts.isNotEmpty()
                DeviceFilter.NAMED -> !d.hostname.isNullOrBlank() || !d.friendlyName.isNullOrBlank()
                DeviceFilter.INFRA -> d.deviceType in setOf(
                    DeviceType.ROUTER,
                    DeviceType.PC,
                    DeviceType.SERVER_IOT,
                    DeviceType.PRINTER
                )
            }
            val matchesQuery = q.isEmpty() ||
                d.ip.lowercase().contains(q) ||
                d.displayName.lowercase().contains(q) ||
                (d.hostname?.lowercase()?.contains(q) == true) ||
                (d.mac?.lowercase()?.contains(q) == true) ||
                d.vendor.lowercase().contains(q) ||
                d.openPorts.any { it.toString().contains(q) }
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "header") {
            NetworkSummaryCard(
                state = state,
                onStartScan = onStartScan,
                onStopScan = onStopScan
            )
        }

        if (state.arpRestricted && state.devices.size > 1) {
            item(key = "arp_note") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ScannerColors.WarningMuted,
                    border = BorderStroke(1.dp, ScannerColors.Warning.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = ScannerColors.Warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Имя и MAC-адрес могут быть скрыты политикой Android 10+. Данные автоматически извлекаются через NetBIOS, mDNS, SSDP и DNS роутера.",
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = ScannerColors.TextPrimary
                        )
                    }
                }
            }
        }

        if (state.errorText != null) {
            item(key = "error") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ScannerColors.DangerMuted,
                    border = BorderStroke(1.dp, ScannerColors.Danger.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ScannerColors.Danger)
                        Spacer(Modifier.width(10.dp))
                        Text(state.errorText, color = ScannerColors.TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        }

        if (state.devices.isNotEmpty()) {
            item(key = "search_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Поиск по IP, имени, MAC, порту…", fontSize = 14.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ScannerColors.TextMuted) },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Очистить", tint = ScannerColors.TextMuted)
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = scannerTextFieldColors()
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DeviceFilter.entries) { filter ->
                            val selected = state.filter == filter
                            val label = if (filter == DeviceFilter.ALL) {
                                "${filter.label} (${state.devices.size})"
                            } else {
                                filter.label
                            }
                            FilterChip(
                                selected = selected,
                                onClick = { onFilterSelect(filter) },
                                label = { Text(label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ScannerColors.AccentMuted,
                                    selectedLabelColor = ScannerColors.Accent,
                                    containerColor = ScannerColors.Surface,
                                    labelColor = ScannerColors.TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = ScannerColors.Border,
                                    selectedBorderColor = ScannerColors.Accent.copy(alpha = 0.6f)
                                )
                            )
                        }
                    }
                }
            }

            item(key = "results_summary") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = InputValidation.resultSummary(filteredDevices.size, state.devices.size),
                        modifier = Modifier.weight(1f),
                        color = ScannerColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    if (state.searchQuery.isNotEmpty() || state.filter != DeviceFilter.ALL) {
                        TextButton(onClick = {
                            onSearchChange("")
                            onFilterSelect(DeviceFilter.ALL)
                        }) {
                            Text("Сбросить всё", fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        if (filteredDevices.isEmpty() && !state.isScanning && state.errorText == null) {
            item(key = "empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = ScannerColors.Surface),
                    border = BorderStroke(1.dp, ScannerColors.Border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = null,
                            tint = ScannerColors.TextMuted,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (state.devices.isEmpty()) "Устройства пока не найдены" else "Нет совпадений по фильтру",
                            fontWeight = FontWeight.SemiBold,
                            color = ScannerColors.TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (state.devices.isEmpty()) {
                                "Подключитесь к Wi-Fi и нажмите «Сканировать сеть»"
                            } else {
                                "Попробуйте изменить запрос или сбросить фильтр"
                            },
                            fontSize = 13.sp,
                            color = ScannerColors.TextSecondary
                        )
                    }
                }
            }
        }

        items(filteredDevices, key = { it.ip }) { device ->
            DeviceCard(device = device, onClick = { onDeviceClick(device) })
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun NetworkSummaryCard(
    state: LanUiState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit
) {
    val info = state.networkInfo
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ScannerColors.Surface),
        border = BorderStroke(1.dp, ScannerColors.Border)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (info != null) ScannerColors.AccentMuted else ScannerColors.DangerMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (info != null) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = if (info != null) ScannerColors.Accent else ScannerColors.Danger
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = info?.subnetCidr ?: "Wi-Fi не обнаружен",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = ScannerColors.TextPrimary
                    )
                    Text(
                        text = if (info != null) {
                            "Ваш IP: ${info.localIp}  ·  Шлюз: ${info.gatewayIp ?: "—"}"
                        } else {
                            "Подключитесь к локальной Wi-Fi сети"
                        },
                        fontSize = 12.sp,
                        color = ScannerColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (!state.isScanning) {
                Button(
                    onClick = onStartScan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerColors.Accent,
                        contentColor = Color(0xFF04201C)
                    )
                ) {
                    Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("СКАНИРОВАТЬ СЕТЬ", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            } else {
                Button(
                    onClick = onStopScan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerColors.Danger,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ОСТАНОВИТЬ", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(12.dp))

            AnimatedVisibility(visible = state.isScanning || state.progress > 0f) {
                Column {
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
                    Spacer(Modifier.height(8.dp))
                }
            }

            Text(
                text = state.statusText,
                fontSize = 12.sp,
                color = ScannerColors.TextSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceCard(device: Device, onClick: () -> Unit) {
    val (icon, iconTint, iconBg) = deviceStyle(device.deviceType)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ScannerColors.Surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (device.isGateway) ScannerColors.Accent.copy(alpha = 0.45f) else ScannerColors.Border
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = device.deviceType.label, tint = iconTint, modifier = Modifier.size(22.dp))
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = device.displayName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ScannerColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (device.isGateway) {
                            Spacer(Modifier.width(6.dp))
                            SmallBadge("ШЛЮЗ", ScannerColors.Accent, ScannerColors.AccentMuted)
                        } else if (device.isSelf) {
                            Spacer(Modifier.width(6.dp))
                            SmallBadge("ВЫ", ScannerColors.Secondary, ScannerColors.SecondaryMuted)
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = device.ip,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            color = ScannerColors.Accent
                        )
                        if (!device.hostname.isNullOrBlank() && device.hostname != device.displayName) {
                            Text(
                                text = "  ·  ${device.hostname}",
                                fontSize = 12.sp,
                                color = ScannerColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (device.latencyMs != null) {
                    Spacer(Modifier.width(8.dp))
                    SmallBadge("${device.latencyMs} мс", ScannerColors.TextSecondary, ScannerColors.SurfaceVariant)
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = if (device.mac != null) {
                    "MAC: ${device.mac}${device.macSource?.let { " ($it)" } ?: ""}"
                } else {
                    "MAC: недоступен (ограничение ОС)"
                },
                fontSize = 12.sp,
                fontFamily = if (device.mac != null) FontFamily.Monospace else FontFamily.Default,
                color = if (device.mac != null) ScannerColors.TextPrimary else ScannerColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val subtitle = buildString {
                if (device.vendor != "Не определён") append(device.vendor)
                if (!device.modelInfo.isNullOrBlank() && device.modelInfo != device.displayName) {
                    if (isNotEmpty()) append(" · ")
                    append(device.modelInfo)
                }
            }
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = ScannerColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (device.openPorts.isNotEmpty() || device.sources.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    device.openPorts.take(6).forEach { port ->
                        SmallBadge(
                            text = PortCatalog.formatPort(port),
                            textColor = ScannerColors.Accent,
                            bgColor = ScannerColors.AccentMuted
                        )
                    }
                    if (device.openPorts.size > 6) {
                        SmallBadge(
                            text = "+${device.openPorts.size - 6}",
                            textColor = ScannerColors.Accent,
                            bgColor = ScannerColors.AccentMuted
                        )
                    }
                    device.sources
                        .filter { it != DiscoverySource.SELF }
                        .take(4)
                        .forEach { src ->
                            SmallBadge(
                                text = src.tag,
                                textColor = ScannerColors.TextSecondary,
                                bgColor = ScannerColors.SurfaceVariant
                            )
                        }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeviceDetailSheet(
    device: Device,
    arpRestricted: Boolean,
    onPing: () -> Unit,
    onPortScan: () -> Unit,
    onSsh: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = device.displayName,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = ScannerColors.TextPrimary
        )
        Text(
            text = device.deviceType.label,
            fontSize = 13.sp,
            color = ScannerColors.Accent
        )

        HorizontalDivider(color = ScannerColors.Border)

        DetailRow("IP-адрес", device.ip, mono = true)
        DetailRow("Hostname", device.hostname ?: "Не определён")
        if (!device.friendlyName.isNullOrBlank() && device.friendlyName != device.hostname) {
            DetailRow("Имя сервиса", device.friendlyName)
        }
        DetailRow(
            label = "MAC-адрес",
            value = device.mac?.let { "$it (${device.macSource ?: "LAN"})" }
                ?: if (arpRestricted) "Скрыт политикой Android 10+" else "Не определён",
            mono = device.mac != null
        )
        DetailRow("Производитель", device.vendor)
        if (!device.modelInfo.isNullOrBlank()) {
            DetailRow("Модель / Сервер", device.modelInfo)
        }
        if (device.latencyMs != null) {
            DetailRow("Задержка", "${device.latencyMs} мс")
        }
        if (device.services.isNotEmpty()) {
            DetailRow("Службы", device.services.joinToString(", "))
        }
        if (device.sources.isNotEmpty()) {
            DetailRow("Источники", device.sources.joinToString(", ") { it.tag })
        }

        if (device.openPorts.isNotEmpty()) {
            Text("Открытые TCP-порты", fontSize = 12.sp, color = ScannerColors.TextSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                device.openPorts.forEach { port ->
                    SmallBadge(PortCatalog.formatPort(port), ScannerColors.Accent, ScannerColors.AccentMuted)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPing,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ScannerColors.Accent,
                    contentColor = Color(0xFF04201C)
                )
            ) {
                Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Ping", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Button(
                onClick = onPortScan,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ScannerColors.Secondary,
                    contentColor = Color(0xFF051C36)
                )
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Порты", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Button(
                onClick = onSsh,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (22 in device.openPorts) ScannerColors.Warning else ScannerColors.SurfaceVariant,
                    contentColor = if (22 in device.openPorts) Color(0xFF2B1700) else ScannerColors.TextPrimary
                )
            ) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("SSH", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { copyToClipboard(context, "IP", device.ip) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ScannerColors.Border)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("IP", fontSize = 13.sp)
            }
            if (device.mac != null) {
                OutlinedButton(
                    onClick = { copyToClipboard(context, "MAC", device.mac) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ScannerColors.Border)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("MAC", fontSize = 13.sp)
                }
            }
            val webUrl = device.primaryWebUrl
            if (webUrl != null) {
                OutlinedButton(
                    onClick = { openInBrowser(context, webUrl) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ScannerColors.Accent.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Веб", fontSize = 13.sp)
                }
            }
        }
    }
}
