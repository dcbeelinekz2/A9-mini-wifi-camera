package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DiscoveredDevice
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.ProtocolLogRow
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoStyle
import com.example.ui.viewmodel.DiscoveryUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    state: DiscoveryUiState,
    onBridgeTargetChange: (String, String) -> Unit,
    onStartFullScan: () -> Unit,
    onScanBridgeOnly: () -> Unit,
    onStopScan: () -> Unit,
    onImportDevice: (DiscoveredDevice) -> Unit,
    onClearLogs: () -> Unit,
    onRefreshIp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showGuide by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.nav_discover),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                            }
                        },
                        modifier = Modifier.testTag("open_wifi_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = stringResource(R.string.cd_wifi_settings),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Local Network Status & Full Scan Card
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text("Локальная сеть", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (state.localIp.isNotBlank()) "IP телефона: ${state.localIp}" else "Wi-Fi не подключён",
                                        style = MonoStyle,
                                        color = if (state.localIp.isNotBlank()) EmeraldLive else MaterialTheme.colorScheme.error,
                                    )
                                }
                                IconButton(onClick = onRefreshIp) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Обновить IP")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = if (state.isScanning) onStopScan else onStartFullScan,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("full_scan_button"),
                                ) {
                                    Icon(
                                        imageVector = if (state.isScanning) Icons.Rounded.Stop else Icons.Rounded.Radar,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (state.isScanning) "Остановить" else "Сканировать всё")
                                }
                            }

                            if (state.isScanning) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            if (state.scanStatus.isNotBlank()) {
                                Text(
                                    text = state.scanStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // V720 / Naxclow HA Bridge Importer
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Импорт с моста V720 / Home Assistant", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Опрашивает GET http://IP:8557/dev/list аддона a9-camera-ha-add-on и добавляет найденные камеры одним нажатием.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = state.bridgeHost,
                                    onValueChange = { onBridgeTargetChange(it, state.bridgePort) },
                                    label = { Text("IP сервера HA") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1.7f)
                                        .testTag("bridge_host_input"),
                                )
                                OutlinedTextField(
                                    value = state.bridgePort,
                                    onValueChange = { onBridgeTargetChange(state.bridgeHost, it.filter(Char::isDigit).take(5)) },
                                    label = { Text("Порт") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            FilledTonalButton(
                                onClick = onScanBridgeOnly,
                                enabled = !state.isScanning,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("scan_bridge_button"),
                            ) {
                                Text("Запросить список /dev/list")
                            }
                        }
                    }
                }

                // Discovered devices
                if (state.discoveredDevices.isNotEmpty()) {
                    item {
                        Text(
                            text = "Найденные устройства (${state.discoveredDevices.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    items(state.discoveredDevices, key = { it.key }) { device ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        ProtocolBadge(device.protocol)
                                        Text(
                                            text = device.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Text(
                                        text = "${device.host}:${device.port}${if (device.cameraId.isNotBlank()) " • ${device.cameraId}" else ""}",
                                        style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (device.detail.isNotBlank()) {
                                        Text(
                                            text = device.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (device.alreadyAdded) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = EmeraldLive.copy(alpha = 0.14f),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(16.dp))
                                            Text("Есть", style = MaterialTheme.typography.labelMedium, color = EmeraldLive)
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onImportDevice(device) },
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Добавить")
                                    }
                                }
                            }
                        }
                    }
                }

                // Expandable A9 Setup Guide (Home Assistant thread 230108)
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showGuide = !showGuide }
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Справочник по ревизиям A9 (HA)", style = MaterialTheme.typography.titleSmall)
                                Icon(
                                    imageVector = if (showGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                )
                            }
                            AnimatedVisibility(visible = showGuide) {
                                Column(
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    GuideSection(
                                        title = "1. V720 / Naxclow (рекомендуется для HA)",
                                        body = "Перенаправьте DNS *.naxclow.com и *.naxclow.com.cn (AdGuard Home / dnsmasq) на IP сервера Home Assistant с аддоном dbuezas/a9-camera-ha-add-on. Приложение подключится к порту 8557 и получит поток, снимки и команды code=202 (ИК), 210 (LED), 216 (поворот), 299 (перезагрузка).",
                                    )
                                    GuideSection(
                                        title = "2. Прямой режим AP (Little Stars / BK7252)",
                                        body = "Подключитесь к Wi-Fi точке доступа самой камеры (адрес шлюза обычно 192.168.4.1 или 192.168.169.1). Приложение отправляет триггер «Bv» (UDP 8080) и keep-alive «0f» (UDP 8070), собирая кадры JPEG по маркерам FF D8 / FF D9.",
                                    )
                                    GuideSection(
                                        title = "3. PPPP / iLnkP2P (HDWiFiCamPro)",
                                        body = "Поиск выполняется UDP broadcast-пакетом MSG_LAN_SEARCH (F1 30 00 00) на порт 32108. Если прошивка шифрует видеопоток PSK-ключом, используйте локальный мост cam-reverse / go2rtc и добавьте камеру как HTTP MJPEG.",
                                    )
                                }
                            }
                        }
                    }
                }

                // Discovery TX/RX Log
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Лог сканирования (${state.logs.size})", style = MaterialTheme.typography.titleSmall)
                                IconButton(onClick = onClearLogs) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Очистить лог", modifier = Modifier.size(18.dp))
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(6.dp))
                            if (state.logs.isEmpty()) {
                                Text(
                                    text = "Нажмите «Сканировать всё» для поиска камер в локальной сети.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                state.logs.take(15).forEach { ProtocolLogRow(it) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
