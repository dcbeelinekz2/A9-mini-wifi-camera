package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CameraEntity
import com.example.data.model.CameraProtocol

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditCameraSheet(
    initialCamera: CameraEntity?,
    defaultBridgePort: Int = 8557,
    onSave: (CameraEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var protocol by remember {
        mutableStateOf(initialCamera?.protocolEnum() ?: CameraProtocol.NAXCLOW_BRIDGE)
    }
    var name by remember { mutableStateOf(initialCamera?.name ?: "A9 Гостиная") }
    var host by remember {
        mutableStateOf(
            initialCamera?.host ?: when (protocol) {
                CameraProtocol.AP_UDP_DIRECT -> "192.168.4.1"
                else -> "192.168.1.100"
            },
        )
    }
    var portText by remember {
        mutableStateOf(
            (initialCamera?.port ?: if (protocol == CameraProtocol.NAXCLOW_BRIDGE) defaultBridgePort else protocol.defaultPort).toString(),
        )
    }
    var auxPortText by remember { mutableStateOf((initialCamera?.auxPort ?: 8070).toString()) }
    var cameraId by remember { mutableStateOf(initialCamera?.cameraId.orEmpty()) }
    var uid by remember { mutableStateOf(initialCamera?.uid.orEmpty()) }
    var streamUrl by remember { mutableStateOf(initialCamera?.streamUrl.orEmpty()) }
    var snapshotUrl by remember { mutableStateOf(initialCamera?.snapshotUrl.orEmpty()) }
    var username by remember { mutableStateOf(initialCamera?.username.orEmpty()) }
    var password by remember { mutableStateOf(initialCamera?.password.orEmpty()) }
    var localMirror by remember { mutableStateOf(initialCamera?.localMirrorFix ?: false) }
    var notes by remember { mutableStateOf(initialCamera?.notes.orEmpty()) }
    var hostError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (initialCamera == null) "Новая камера A9" else "Редактировать камеру",
                    style = MaterialTheme.typography.headlineSmall,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_back))
                }
            }

            Text(
                text = "Протокол подключения",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CameraProtocol.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { item ->
                            val selected = protocol == item
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    protocol = item
                                    if (initialCamera == null) {
                                        portText = when (item) {
                                            CameraProtocol.NAXCLOW_BRIDGE -> defaultBridgePort.toString()
                                            else -> item.defaultPort.toString()
                                        }
                                        if (item == CameraProtocol.AP_UDP_DIRECT && host == "192.168.1.100") {
                                            host = "192.168.4.1"
                                        }
                                    }
                                },
                                label = {
                                    Text(
                                        text = item.shortLabel,
                                        maxLines = 1,
                                    )
                                },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("protocol_chip_${item.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = protocol.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp),
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Название камеры") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("camera_name_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = {
                        host = it
                        hostError = false
                    },
                    label = { Text("IP-адрес / хост") },
                    isError = hostError,
                    supportingText = if (hostError) {
                        { Text("Укажите IP") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.7f)
                        .testTag("camera_host_input"),
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                    label = { Text("Порт") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("camera_port_input"),
                )
            }

            when (protocol) {
                CameraProtocol.NAXCLOW_BRIDGE -> {
                    OutlinedTextField(
                        value = cameraId,
                        onValueChange = { cameraId = it },
                        label = { Text("ID камеры (из /dev/list)") },
                        placeholder = { Text("Например: NAX_123456") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("camera_id_input"),
                    )
                }

                CameraProtocol.AP_UDP_DIRECT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = auxPortText,
                            onValueChange = { auxPortText = it.filter(Char::isDigit).take(5) },
                            label = { Text("Порт Keep-Alive (0f)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("192.168.4.1", "192.168.169.1").forEach { preset ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.clickable { host = preset },
                            ) {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }

                CameraProtocol.HTTP_MJPEG -> {
                    OutlinedTextField(
                        value = streamUrl,
                        onValueChange = { streamUrl = it },
                        label = { Text("URL MJPEG потока (опц.)") },
                        placeholder = { Text("http://$host:$portText/stream") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = snapshotUrl,
                        onValueChange = { snapshotUrl = it },
                        label = { Text("URL снимка JPEG (опц.)") },
                        placeholder = { Text("http://$host:$portText/snapshot") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Логин") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Пароль") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                CameraProtocol.PPPP_LAN -> {
                    OutlinedTextField(
                        value = uid,
                        onValueChange = { uid = it },
                        label = { Text("UID камеры (например, DGOK-...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Пароль (если задан)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Заметка (место, прошивка)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { localMirror = !localMirror }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Исправить отражение локально", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Программный поворот для камер с перевёрнутой матрицей",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = localMirror, onCheckedChange = { localMirror = it })
            }

            Button(
                onClick = {
                    val cleanHost = host.trim()
                    if (cleanHost.isBlank()) {
                        hostError = true
                        return@Button
                    }
                    val entity = (initialCamera ?: CameraEntity(name = "", host = "", port = protocol.defaultPort)).copy(
                        name = name.trim().ifBlank { "A9 Камера" },
                        host = cleanHost,
                        port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: protocol.defaultPort,
                        auxPort = auxPortText.toIntOrNull()?.coerceIn(1, 65535) ?: 8070,
                        protocol = protocol.name,
                        cameraId = cameraId.trim(),
                        uid = uid.trim(),
                        streamUrl = streamUrl.trim(),
                        snapshotUrl = snapshotUrl.trim(),
                        username = username.trim(),
                        password = password,
                        localMirrorFix = localMirror,
                        notes = notes.trim(),
                    )
                    onSave(entity)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_camera_button"),
            ) {
                Text(if (initialCamera == null) "Добавить камеру" else "Сохранить изменения")
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
