package com.example.lanarpscanner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lanarpscanner.ui.DeviceDetailSheet
import com.example.lanarpscanner.ui.LanScannerScreen
import com.example.lanarpscanner.ui.PingScreen
import com.example.lanarpscanner.ui.PortScannerScreen
import com.example.lanarpscanner.ui.SshTerminalScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerApp(vm: ScannerViewModel = viewModel()) {
    val activeTab by vm.activeTab.collectAsState()
    val lanState by vm.lanState.collectAsState()
    val pingState by vm.pingState.collectAsState()
    val portState by vm.portState.collectAsState()
    val sshState by vm.sshState.collectAsState()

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
                                AppTab.SCANNER -> "NetTools SSH"
                                AppTab.PING -> "Ping"
                                AppTab.PORTS -> "Сканер портов"
                                AppTab.SSH -> "SSH-терминал"
                            },
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (activeTab) {
                                AppTab.SCANNER -> "mDNS · NetBIOS · SSDP · TCP · ARP"
                                AppTab.PING -> "Диагностика задержки и потерь ICMP"
                                AppTab.PORTS -> "Многопоточный TCP / UDP сканер"
                                AppTab.SSH -> "Интерактивная SSH-сессия с проверкой ключей"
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
                        AppTab.SSH -> Icons.Rounded.Terminal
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
                    onProtocolChange = vm::selectScanProtocol,
                    onStart = vm::startPortScan,
                    onStop = vm::stopPortScan
                )
                AppTab.SSH -> SshTerminalScreen(
                    state = sshState,
                    gatewayIp = lanState.networkInfo?.gatewayIp,
                    onHostChange = vm::updateSshHost,
                    onPortChange = vm::updateSshPort,
                    onUsernameChange = vm::updateSshUsername,
                    onPasswordChange = vm::updateSshPassword,
                    onAuthModeChange = vm::toggleSshAuthMode,
                    onPrivateKeyChange = vm::updateSshPrivateKey,
                    onPrivateKeyPassphraseChange = vm::updateSshPrivateKeyPassphrase,
                    onConnect = vm::connectSsh,
                    onDisconnect = vm::disconnectSsh,
                    onCommandInputChange = vm::updateSshCommandInput,
                    onSendCommand = vm::sendSshCommand,
                    onSendControl = vm::sendSshControl,
                    onClearTerminal = vm::clearSshTerminal,
                    onClearTrustedHosts = vm::clearTrustedSshHosts,
                    onAnswerHostKeyPrompt = vm::answerHostKeyPrompt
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
                onPortScan = { vm.openPortScanFor(selectedDevice.ip) },
                onSsh = { vm.openSshFor(selectedDevice.ip) }
            )
        }
    }
}
