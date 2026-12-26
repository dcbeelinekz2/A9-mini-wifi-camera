package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CameraEntity
import com.example.data.model.AspectMode
import com.example.data.model.CameraProtocol
import com.example.data.model.FlipMode
import com.example.data.model.PortProbeResult
import com.example.data.model.ProtocolLogEntry
import com.example.data.model.StreamTelemetry
import com.example.network.HomeAssistantExport
import com.example.ui.components.ProtocolLogRow
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoStyle

@Composable
fun ImageTuningPanel(
    aspectMode: AspectMode,
    currentFlip: FlipMode,
    brightness: Float,
    contrast: Float,
    onSelectAspect: (AspectMode) -> Unit,
    onLocalFlip: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onReset: () -> Unit,
) {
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
                Text("Формат кадра", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Сброс",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onReset)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AspectMode.entries.forEach { mode ->
                    FilterChip(
                        selected = aspectMode == mode,
                        onClick = { onSelectAspect(mode) },
                        label = { Text(mode.label, maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Локальный поворот", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Текущий режим: ${currentFlip.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onLocalFlip) {
                    Text("Повернуть")
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Яркость", style = MaterialTheme.typography.bodyMedium)
                    Text("${(brightness * 100).toInt()}%", style = MonoStyle, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = brightness,
                    onValueChange = onBrightnessChange,
                    valueRange = 0.6f..1.6f,
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Контрастность", style = MaterialTheme.typography.bodyMedium)
                    Text("${(contrast * 100).toInt()}%", style = MonoStyle, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = contrast,
                    onValueChange = onContrastChange,
                    valueRange = 0.7f..1.5f,
                )
            }
        }
    }
}

@Composable
fun ConsoleDiagnosticsPanel(
    camera: CameraEntity,
    logs: List<ProtocolLogEntry>,
    isProbing: Boolean,
    portResults: List<PortProbeResult>,
    isSending: Boolean,
    onSendRaw: (String) -> Unit,
    onRunProbe: () -> Unit,
    onClearLogs: () -> Unit,
) {
    val defaultHint = when (camera.protocolEnum()) {
        CameraProtocol.NAXCLOW_BRIDGE -> "code=202&IrLed=1"
        CameraProtocol.AP_UDP_DIRECT -> "42 76"
        else -> "code=101"
    }
    var commandText by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                Text("Ручная команда", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        label = { Text("Параметры или HEX") },
                        placeholder = { Text(defaultHint) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("raw_command_input"),
                    )
                    Button(
                        onClick = {
                            if (commandText.isNotBlank()) {
                                onSendRaw(commandText)
                            }
                        },
                        enabled = !isSending && commandText.isNotBlank(),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("send_raw_command_button"),
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = "Отправить", modifier = Modifier.size(18.dp))
                    }
                }
                val presets = when (camera.protocolEnum()) {
                    CameraProtocol.NAXCLOW_BRIDGE -> listOf(
                        "ИК Вкл" to "code=202&IrLed=1",
                        "ИК Выкл" to "code=202&IrLed=0",
                        "LED Выкл" to "code=210&instLed=0",
                        "180°" to "code=216&mirrorFlip=4",
                    )
                    CameraProtocol.AP_UDP_DIRECT -> listOf(
                        "Старт (Bv)" to "42 76",
                        "Ping (0f)" to "30 66",
                    )
                    else -> listOf(
                        "Запрос" to "code=101",
                        "Видео" to "code=111",
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (label, cmd) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.clickable { commandText = cmd },
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Проверка портов ${camera.host}", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(
                        onClick = onRunProbe,
                        enabled = !isProbing,
                        modifier = Modifier.testTag("probe_ports_button"),
                    ) {
                        if (isProbing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isProbing) "Опрос..." else "Проверить")
                    }
                }
                if (portResults.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        portResults.forEach { res ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = ":${res.port}",
                                        style = MonoStyle,
                                        color = if (res.isOpen) EmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = res.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = if (res.port == 32108) "UDP" else if (res.isOpen) "ОТКРЫТ (${res.latencyMs}мс)" else "ЗАКРЫТ",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (res.isOpen) EmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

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
                    Text("Журнал TX / RX (${logs.size})", style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = onClearLogs) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Очистить лог",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(6.dp))
                if (logs.isEmpty()) {
                    Text(
                        text = "События протокола появятся после подключения или отправки команд.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    logs.take(18).forEach { ProtocolLogRow(it) }
                }
            }
        }
    }
}

@Composable
fun CameraInfoAndHaPanel(
    camera: CameraEntity,
    telemetry: StreamTelemetry,
    onReconnect: () -> Unit,
    onCopied: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val yaml = remember(camera) { HomeAssistantExport.buildYaml(camera) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Телеметрия и адрес", style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = onReconnect) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить")
                    }
                }
                InfoRow("Протокол", camera.protocolEnum().displayName)
                InfoRow("Поток", camera.resolvedStreamUrl())
                if (camera.resolvedSnapshotUrl().isNotBlank()) {
                    InfoRow("Снимок", camera.resolvedSnapshotUrl())
                }
                if (camera.cameraId.isNotBlank()) InfoRow("ID устройства", camera.cameraId)
                if (camera.uid.isNotBlank()) InfoRow("UID", camera.uid)
                InfoRow("Кадров принято", "${telemetry.totalFrames}")
                InfoRow("Разрешение", if (telemetry.frameWidth > 0) "${telemetry.frameWidth}×${telemetry.frameHeight}" else "н/д")
                InfoRow("Батарея", telemetry.batteryPercent?.let { "$it%" } ?: "н/д")
                InfoRow("Wi-Fi сигнал", telemetry.rssiDbm?.let { "$it дБм" } ?: "н/д")
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Home Assistant YAML", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(yaml))
                            onCopied()
                        },
                        modifier = Modifier.testTag("copy_ha_yaml_button"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Копировать")
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = yaml,
                        style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(120.dp),
        )
        Text(
            text = value,
            style = MonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}
