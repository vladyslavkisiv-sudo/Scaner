package com.example.lanarpscanner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerApp(vm: ScannerViewModel = viewModel()) {
    val activeTab by vm.activeTab.collectAsState()
    val lanState by vm.lanState.collectAsState()
    val pingState by vm.pingState.collectAsState()
    val portState by vm.portState.collectAsState()

    val selectedDevice = remember(lanState.selectedDeviceIp, lanState.devices) {
        lanState.selectedDeviceIp?.let { ip -> lanState.devices.firstOrNull { it.ip == ip } }
    }

    Scaffold(
        containerColor = ScannerColors.Background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ScannerColors.Background,
                    titleContentColor = ScannerColors.TextPrimary
                ),
                title = {
                    Column {
                        Text(
                            text = when (activeTab) {
                                AppTab.SCANNER -> "Power LAN Scanner"
                                AppTab.PING -> "Ping"
                                AppTab.PORTS -> "Сканер портов"
                            },
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (activeTab) {
                                AppTab.SCANNER -> "mDNS · NetBIOS · SSDP · TCP · ARP"
                                AppTab.PING -> "Диагностика задержки и потерь ICMP"
                                AppTab.PORTS -> "Многопоточный TCP-сканер"
                            },
                            fontSize = 12.sp,
                            color = ScannerColors.TextSecondary
                        )
                    }
                },
                actions = {
                    if (activeTab == AppTab.SCANNER) {
                        IconButton(onClick = { vm.refreshNetworkInfo() }) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Обновить сеть",
                                tint = ScannerColors.TextSecondary
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = ScannerColors.Surface,
                tonalElevation = 0.dp
            ) {
                AppTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val icon = when (tab) {
                        AppTab.SCANNER -> Icons.Rounded.Radar
                        AppTab.PING -> Icons.Rounded.NetworkCheck
                        AppTab.PORTS -> Icons.Rounded.Security
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { vm.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 12.sp, fontWeight = FontWeight.Medium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ScannerColors.Accent,
                            selectedTextColor = ScannerColors.Accent,
                            unselectedIconColor = ScannerColors.TextMuted,
                            unselectedTextColor = ScannerColors.TextMuted,
                            indicatorColor = ScannerColors.AccentMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                AppTab.SCANNER -> LanScannerScreen(
                    state = lanState,
                    onStartScan = vm::startLanScan,
                    onStopScan = vm::stopLanScan,
                    onSearchChange = vm::updateSearchQuery,
                    onFilterSelect = vm::selectFilter,
                    onDeviceClick = vm::selectDevice
                )
                AppTab.PING -> PingScreen(
                    state = pingState,
                    gatewayIp = lanState.networkInfo?.gatewayIp,
                    onHostChange = vm::updatePingHost,
                    onStart = vm::startPing,
                    onStop = vm::stopPing
                )
                AppTab.PORTS -> PortScannerScreen(
                    state = portState,
                    gatewayIp = lanState.networkInfo?.gatewayIp,
                    onHostChange = vm::updatePortHost,
                    onRangeChange = vm::updatePortRange,
                    onPreset = vm::applyPortPreset,
                    onStart = vm::startPortScan,
                    onStop = vm::stopPortScan
                )
            }
        }
    }

    if (selectedDevice != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { vm.selectDevice(null) },
            sheetState = sheetState,
            containerColor = ScannerColors.Surface,
            contentColor = ScannerColors.TextPrimary
        ) {
            DeviceDetailSheet(
                device = selectedDevice,
                arpRestricted = lanState.arpRestricted,
                onPing = { vm.openPingFor(selectedDevice.ip) },
                onPortScan = { vm.openPortScanFor(selectedDevice.ip) }
            )
        }
    }
}

// =========================================================================
// TAB 1: LAN SCANNER SCREEN
// =========================================================================

@Composable
private fun LanScannerScreen(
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
                DeviceFilter.INFRA -> d.deviceType in setOf(DeviceType.ROUTER, DeviceType.PC, DeviceType.SERVER_IOT, DeviceType.PRINTER)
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
        // Network header & scan control card
        item(key = "header") {
            NetworkSummaryCard(
                state = state,
                onStartScan = onStartScan,
                onStopScan = onStopScan
            )
        }

        // Android 11+ MAC restriction informational note (only when ARP table was blocked)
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
                            text = "Имя и MAC-адрес могут быть недоступны из-за настроек устройства или ограничений Android.",
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = ScannerColors.TextPrimary
                        )
                    }
                }
            }
        }

        // Error card if Wi-Fi unavailable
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

        // Search & filters (visible once devices exist)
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
        }

        // Empty state
        if (state.devices.isNotEmpty()) {
            item(key = "results_summary") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        resultSummary(filteredDevices.size, state.devices.size),
                        modifier = Modifier.weight(1f),
                        color = ScannerColors.TextSecondary,
                        fontSize = 14.sp
                    )
                    if (state.searchQuery.isNotEmpty() || state.filter != DeviceFilter.ALL) {
                        androidx.compose.material3.TextButton(onClick = {
                            onSearchChange("")
                            onFilterSelect(DeviceFilter.ALL)
                        }) { Text("Сбросить всё") }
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

        // Device cards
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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

            // MAC + Vendor line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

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

            // Open ports + Discovery source chips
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
private fun DeviceDetailSheet(
    device: Device,
    arpRestricted: Boolean,
    onPing: () -> Unit,
    onPortScan: () -> Unit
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

        // Quick action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPing,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ScannerColors.Accent,
                    contentColor = Color(0xFF04201C)
                )
            ) {
                Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ping", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onPortScan,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ScannerColors.Secondary,
                    contentColor = Color(0xFF051C36)
                )
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Порты", fontWeight = FontWeight.Bold)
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

// =========================================================================
// TAB 2: PING SCREEN
// =========================================================================

@Composable
private fun PingScreen(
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

        // Quick target presets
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

        // Live stats bar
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

        // Terminal output card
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

// =========================================================================
// TAB 3: PORT SCANNER SCREEN
// =========================================================================

@Composable
private fun PortScannerScreen(
    state: PortScanUiState,
    gatewayIp: String?,
    onHostChange: (String) -> Unit,
    onRangeChange: (String, String) -> Unit,
    onPreset: (Int, Int) -> Unit,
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

        // Presets row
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
                                text = "Порт $port",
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
                        if (PortCatalog.isWebPort(port)) {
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

// =========================================================================
// SHARED UI COMPONENTS & HELPERS
// =========================================================================

@Composable
private fun SmallBadge(text: String, textColor: Color, bgColor: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bgColor
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ScannerColors.Surface,
        border = BorderStroke(1.dp, ScannerColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ScannerColors.Accent)
            Text(label, fontSize = 11.sp, color = ScannerColors.TextSecondary)
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, fontSize = 13.sp, color = ScannerColors.TextSecondary, modifier = Modifier.weight(0.4f))
        Text(
            text = value,
            fontSize = 13.sp,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            fontWeight = FontWeight.Medium,
            color = ScannerColors.TextPrimary,
            modifier = Modifier.weight(0.6f)
        )
    }
}

@Composable
private fun scannerTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ScannerColors.Accent,
    unfocusedBorderColor = ScannerColors.Border,
    focusedContainerColor = ScannerColors.Surface,
    unfocusedContainerColor = ScannerColors.Surface,
    focusedTextColor = ScannerColors.TextPrimary,
    unfocusedTextColor = ScannerColors.TextPrimary,
    focusedLabelColor = ScannerColors.Accent,
    unfocusedLabelColor = ScannerColors.TextSecondary,
    cursorColor = ScannerColors.Accent
)

private fun deviceStyle(type: DeviceType): Triple<ImageVector, Color, Color> = when (type) {
    DeviceType.ROUTER -> Triple(Icons.Rounded.Router, ScannerColors.Accent, ScannerColors.AccentMuted)
    DeviceType.THIS_DEVICE -> Triple(Icons.Rounded.Smartphone, ScannerColors.Secondary, ScannerColors.SecondaryMuted)
    DeviceType.PC -> Triple(Icons.Rounded.Computer, ScannerColors.Secondary, ScannerColors.SecondaryMuted)
    DeviceType.APPLE -> Triple(Icons.Rounded.LaptopMac, Color(0xFFE0E6ED), Color(0x26E0E6ED))
    DeviceType.PHONE -> Triple(Icons.Rounded.Smartphone, ScannerColors.Accent, ScannerColors.AccentMuted)
    DeviceType.TV_MEDIA -> Triple(Icons.Rounded.Tv, ScannerColors.Warning, ScannerColors.WarningMuted)
    DeviceType.PRINTER -> Triple(Icons.Rounded.Print, Color(0xFFB39DDB), Color(0x26B39DDB))
    DeviceType.SERVER_IOT -> Triple(Icons.Rounded.Memory, ScannerColors.Warning, ScannerColors.WarningMuted)
    DeviceType.UNKNOWN -> Triple(Icons.Rounded.Devices, ScannerColors.TextSecondary, ScannerColors.SurfaceVariant)
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val copied = runCatching {
        requireNotNull(clipboard).setPrimaryClip(ClipData.newPlainText(label, value))
    }.isSuccess
    if (!copied) {
        Toast.makeText(context, "Не удалось скопировать данные", Toast.LENGTH_SHORT).show()
    } else if (android.os.Build.VERSION.SDK_INT < 33) {
        Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
    }
}

private fun openInBrowser(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "Не удалось открыть $url", Toast.LENGTH_SHORT).show()
    }
}

internal fun resultSummary(visible: Int, total: Int): String =
    if (visible == total) "Всего устройств: $total" else "Показано: $visible из $total"
