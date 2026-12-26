package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.AppPreferences
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.MonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    onThemeChange: (AppThemeMode) -> Unit,
    onOsdChange: (Boolean) -> Unit,
    onTimestampChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onAutoReconnectChange: (Int) -> Unit,
    onMotionSensitivityChange: (Float) -> Unit,
    onMotionAutoSnapshotChange: (Boolean) -> Unit,
    onSaveToGalleryChange: (Boolean) -> Unit,
    onBurstIntervalChange: (Int) -> Unit,
    onSnapshotPollingChange: (Int) -> Unit,
    onDefaultBridgePortChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.headlineSmall,
                    )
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
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    SettingsSectionCard(title = "Оформление") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = prefs.themeMode == mode,
                                    onClick = { onThemeChange(mode) },
                                    label = { Text(mode.label, maxLines = 1) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("theme_chip_${mode.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }

                item {
                    SettingsSectionCard(title = "Видеоплеер и поток") {
                        SwitchSettingRow(
                            title = "Показывать телеметрию (OSD)",
                            subtitle = "Статус LIVE, FPS, битрейт и разрешение поверх видео",
                            checked = prefs.showOsdOverlay,
                            onCheckedChange = onOsdChange,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Метка даты и времени",
                            subtitle = "Отображать текущую дату в нижнем углу кадра",
                            checked = prefs.showTimestamp,
                            onCheckedChange = onTimestampChange,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Не гасить экран при просмотре",
                            subtitle = "Удерживать подсветку во время открытого эфира",
                            checked = prefs.keepScreenOn,
                            onCheckedChange = onKeepScreenOnChange,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SliderSettingRow(
                            title = "Авто-переподключение",
                            valueLabel = if (prefs.autoReconnectSec == 0) "Выкл" else "${prefs.autoReconnectSec} с",
                            value = prefs.autoReconnectSec.toFloat(),
                            range = 0f..30f,
                            steps = 5,
                            onValueChange = { onAutoReconnectChange(it.toInt()) },
                        )
                        SliderSettingRow(
                            title = "Интервал опроса снимков HTTP",
                            valueLabel = "${prefs.snapshotPollingMs} мс",
                            value = prefs.snapshotPollingMs.toFloat(),
                            range = 100f..1500f,
                            steps = 13,
                            onValueChange = { onSnapshotPollingChange((it / 50).toInt() * 50) },
                        )
                    }
                }

                item {
                    SettingsSectionCard(title = "Локальный детектор движения") {
                        SliderSettingRow(
                            title = "Чувствительность анализа",
                            valueLabel = "${(prefs.motionSensitivity * 100).toInt()}%",
                            value = prefs.motionSensitivity,
                            range = 0.15f..0.95f,
                            steps = 0,
                            onValueChange = onMotionSensitivityChange,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Авто-снимок при движении",
                            subtitle = "Сохранять кадр при тревоге (не чаще 1 раза в 8 сек)",
                            checked = prefs.motionAutoSnapshot,
                            onCheckedChange = onMotionAutoSnapshotChange,
                        )
                    }
                }

                item {
                    SettingsSectionCard(title = "Снимки и серийная запись") {
                        SwitchSettingRow(
                            title = "Копировать в системную галерею",
                            subtitle = "Экспорт JPEG в папку Pictures/A9Camera без лишних разрешений",
                            checked = prefs.saveToGallery,
                            onCheckedChange = onSaveToGalleryChange,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SliderSettingRow(
                            title = "Интервал серийной записи",
                            valueLabel = "${"%.1f".format(prefs.burstIntervalMs / 1000f)} с",
                            value = prefs.burstIntervalMs.toFloat(),
                            range = 250f..5000f,
                            steps = 18,
                            onValueChange = { onBurstIntervalChange((it / 250).toInt() * 250) },
                        )
                    }
                }

                item {
                    SettingsSectionCard(title = "Сеть и мост V720") {
                        Text(
                            text = "Порт моста по умолчанию",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(8557, 8080, 8081).forEach { port ->
                                FilterChip(
                                    selected = prefs.defaultBridgePort == port,
                                    onClick = { onDefaultBridgePortChange(port) },
                                    label = { Text(":$port", style = MonoStyle) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("bridge_port_chip_$port"),
                                )
                            }
                        }
                    }
                }

                item {
                    SettingsSectionCard(title = "О приложении") {
                        Text(
                            text = "A9 Камера — автономный локальный клиент для управления мини-камерами A9 без передачи видео в облако. Поддерживает протоколы из обсуждения Home Assistant (#230108): V720/Naxclow Bridge (:8557), прямой AP UDP Little Stars (:8080 / :8070), PPPP LAN (:32108) и стандартный HTTP MJPEG.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Автор",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "DCBEELINEKZ",
                                    style = MonoStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    style = MonoStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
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
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderSettingRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(valueLabel, style = MonoStyle, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
        )
    }
}
