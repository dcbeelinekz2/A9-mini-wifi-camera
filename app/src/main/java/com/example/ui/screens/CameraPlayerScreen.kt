package com.example.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.CameraEntity
import com.example.data.model.AspectMode
import com.example.data.model.FlipMode
import com.example.data.model.StreamState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberIr
import com.example.ui.theme.CrimsonRecord
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoStyle
import com.example.ui.viewmodel.CameraPlayerViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraPlayerScreen(
    viewModel: CameraPlayerViewModel,
    onBack: () -> Unit,
    onEditCamera: (CameraEntity) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showRebootConfirm by remember { mutableStateOf(false) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    val context = LocalContext.current
    DisposableEffect(prefs.keepScreenOn) {
        val window = (context as? Activity)?.window
        if (prefs.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toast.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BackHandler(enabled = state.isFullscreen) {
        viewModel.setFullscreen(false)
    }

    val camera = state.camera
    val activeFlip = state.localFlipOverride ?: camera?.flipEnum() ?: FlipMode.NORMAL
    val mirrorSignH = if (activeFlip.flipH xor (camera?.localMirrorFix == true)) -1f else 1f
    val mirrorSignV = if (activeFlip.flipV) -1f else 1f

    val colorMatrix = remember(state.brightnessBoost, state.contrastBoost) {
        val c = state.contrastBoost
        val b = (state.brightnessBoost - 1f) * 180f + (1f - c) * 128f
        ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, b,
                0f, c, 0f, 0f, b,
                0f, 0f, c, 0f, b,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }

    if (state.isFullscreen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            VideoViewport(
                state = state,
                showOsd = prefs.showOsdOverlay,
                showTimestamp = prefs.showTimestamp,
                zoomScale = zoomScale,
                panX = panX,
                panY = panY,
                mirrorSignH = mirrorSignH,
                mirrorSignV = mirrorSignV,
                colorMatrix = colorMatrix,
                onGesture = { scaleChange, pan ->
                    zoomScale = (zoomScale * scaleChange).coerceIn(1f, 5f)
                    if (zoomScale > 1f) {
                        panX += pan.x
                        panY += pan.y
                    } else {
                        panX = 0f
                        panY = 0f
                    }
                },
                onDoubleTapZoom = {
                    if (zoomScale > 1.2f) {
                        zoomScale = 1f
                        panX = 0f
                        panY = 0f
                    } else {
                        zoomScale = 2.5f
                    }
                },
                onReconnect = { viewModel.startStream() },
                modifier = Modifier.fillMaxSize(),
            )

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { viewModel.takeSnapshot() }) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = stringResource(R.string.cd_snapshot), tint = Color.White)
                }
                IconButton(onClick = { viewModel.toggleBurstRecording() }) {
                    Icon(
                        if (state.isRecordingBurst) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                        contentDescription = stringResource(R.string.cd_record),
                        tint = if (state.isRecordingBurst) CrimsonRecord else Color.White,
                    )
                }
                IconButton(onClick = { viewModel.toggleIrLed() }) {
                    Icon(
                        Icons.Rounded.NightlightRound,
                        contentDescription = stringResource(R.string.cd_ir_led),
                        tint = if (camera?.irEnabled == true) AmberIr else Color.White,
                    )
                }
                if (zoomScale > 1.05f) {
                    IconButton(onClick = { zoomScale = 1f; panX = 0f; panY = 0f }) {
                        Icon(Icons.Rounded.ZoomOutMap, contentDescription = stringResource(R.string.cd_zoom_reset), tint = Color.White)
                    }
                }
                IconButton(onClick = { viewModel.setFullscreen(false) }) {
                    Icon(Icons.Rounded.FullscreenExit, contentDescription = "Выйти из полного экрана", tint = Color.White)
                }
            }
        }
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("player_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = camera?.name ?: "Камера A9",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (camera != null) {
                            Text(
                                text = camera.endpointDisplay(),
                                style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    if (camera != null) {
                        ProtocolBadge(protocol = camera.protocolEnum())
                        IconButton(onClick = { onEditCamera(camera) }) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.cd_edit))
                        }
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
            if (camera == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Камера не найдена", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    item {
                        val aspect = when (state.aspectMode) {
                            AspectMode.RATIO_4_3 -> 4f / 3f
                            else -> 16f / 9f
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(aspect)
                                .background(Color.Black),
                        ) {
                            VideoViewport(
                                state = state,
                                showOsd = prefs.showOsdOverlay,
                                showTimestamp = prefs.showTimestamp,
                                zoomScale = zoomScale,
                                panX = panX,
                                panY = panY,
                                mirrorSignH = mirrorSignH,
                                mirrorSignV = mirrorSignV,
                                colorMatrix = colorMatrix,
                                onGesture = { scaleChange, pan ->
                                    zoomScale = (zoomScale * scaleChange).coerceIn(1f, 5f)
                                    if (zoomScale > 1f) {
                                        panX += pan.x
                                        panY += pan.y
                                    } else {
                                        panX = 0f
                                        panY = 0f
                                    }
                                },
                                onDoubleTapZoom = {
                                    if (zoomScale > 1.2f) {
                                        zoomScale = 1f
                                        panX = 0f
                                        panY = 0f
                                    } else {
                                        zoomScale = 2.5f
                                    }
                                },
                                onReconnect = { viewModel.startStream() },
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (zoomScale > 1.05f) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .clickable { zoomScale = 1f; panX = 0f; panY = 0f },
                                ) {
                                    Text(
                                        text = "${"%.1f".format(zoomScale)}× • Сброс",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Primary Transport & Capture Bar
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PrimaryActionCircle(
                                icon = Icons.Rounded.CameraAlt,
                                label = "Снимок",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                iconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                tag = "player_snapshot_button",
                                onClick = { viewModel.takeSnapshot() },
                            )
                            PrimaryActionCircle(
                                icon = if (state.isRecordingBurst) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                label = if (state.isRecordingBurst) "Стоп (${state.burstFramesSaved})" else "Серия",
                                containerColor = if (state.isRecordingBurst) CrimsonRecord else MaterialTheme.colorScheme.surfaceContainerHigh,
                                iconColor = if (state.isRecordingBurst) Color.White else CrimsonRecord,
                                tag = "player_record_button",
                                onClick = { viewModel.toggleBurstRecording() },
                            )
                            PrimaryActionCircle(
                                icon = if (state.streamState is StreamState.Live || state.streamState is StreamState.Connecting) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                label = if (state.streamState is StreamState.Live || state.streamState is StreamState.Connecting) "Пауза" else "Старт",
                                containerColor = MaterialTheme.colorScheme.primary,
                                iconColor = MaterialTheme.colorScheme.onPrimary,
                                tag = "player_play_pause_button",
                                onClick = { viewModel.togglePlayPause() },
                            )
                            PrimaryActionCircle(
                                icon = Icons.Rounded.DirectionsRun,
                                label = "Движение",
                                containerColor = if (state.motionState.enabled) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                iconColor = if (state.motionState.enabled) AmberIr else MaterialTheme.colorScheme.onSurface,
                                tag = "player_motion_button",
                                onClick = { viewModel.toggleMotionDetector() },
                            )
                            PrimaryActionCircle(
                                icon = Icons.Rounded.Fullscreen,
                                label = "Экран",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                iconColor = MaterialTheme.colorScheme.onSurface,
                                tag = "player_fullscreen_button",
                                onClick = { viewModel.setFullscreen(true) },
                            )
                        }
                    }

                    // Motion indicator strip
                    item {
                        AnimatedVisibility(visible = state.motionState.enabled) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (state.motionState.detected) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (state.motionState.detected) CrimsonRecord else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.DirectionsRun,
                                            contentDescription = null,
                                            tint = if (state.motionState.detected) CrimsonRecord else AmberIr,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = if (state.motionState.detected) "ДВИЖЕНИЕ!" else "Анализ движения активен",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (state.motionState.detected) CrimsonRecord else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Text(
                                        text = "${"%.1f".format(state.motionState.scorePercent)}% • Событий: ${state.motionState.triggerCount}",
                                        style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    // Hardware A9 Command Grid
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Управление камерой A9",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HardwareToggleTile(
                                    icon = Icons.Rounded.NightlightRound,
                                    title = "ИК-подсветка",
                                    subtitle = if (camera.irEnabled) "Вкл (202)" else "Выкл (202)",
                                    active = camera.irEnabled,
                                    activeColor = AmberIr,
                                    tag = "hw_ir_button",
                                    onClick = { viewModel.toggleIrLed() },
                                    modifier = Modifier.weight(1f),
                                )
                                HardwareToggleTile(
                                    icon = Icons.Rounded.LightMode,
                                    title = "Индикатор LED",
                                    subtitle = if (camera.ledEnabled) "Вкл (210)" else "Выкл (210)",
                                    active = camera.ledEnabled,
                                    activeColor = EmeraldLive,
                                    tag = "hw_led_button",
                                    onClick = { viewModel.toggleStatusLed() },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HardwareToggleTile(
                                    icon = Icons.Rounded.Flip,
                                    title = "Поворот кадра",
                                    subtitle = "${activeFlip.label} (216)",
                                    active = activeFlip != FlipMode.NORMAL,
                                    activeColor = MaterialTheme.colorScheme.primary,
                                    tag = "hw_flip_button",
                                    onClick = { viewModel.cycleFlipMode(sendToHardware = true) },
                                    modifier = Modifier.weight(1f),
                                )
                                HardwareToggleTile(
                                    icon = Icons.Rounded.RestartAlt,
                                    title = "Перезагрузка",
                                    subtitle = "Команда 299",
                                    active = false,
                                    activeColor = CrimsonRecord,
                                    tag = "hw_reboot_button",
                                    onClick = { showRebootConfirm = true },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Secondary Tabs: Image / Console / HA Info
                    item {
                        PrimaryTabRow(
                            selectedTabIndex = selectedTab,
                            containerColor = MaterialTheme.colorScheme.background,
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            listOf("Изображение", "Консоль", "Инфо и HA").forEachIndexed { idx, title ->
                                Tab(
                                    selected = selectedTab == idx,
                                    onClick = { selectedTab = idx },
                                    text = { Text(title, maxLines = 1) },
                                    modifier = Modifier.testTag("player_tab_$idx"),
                                )
                            }
                        }
                    }

                    item {
                        Box(modifier = Modifier.padding(16.dp)) {
                            when (selectedTab) {
                                0 -> ImageTuningPanel(
                                    aspectMode = state.aspectMode,
                                    currentFlip = activeFlip,
                                    brightness = state.brightnessBoost,
                                    contrast = state.contrastBoost,
                                    onSelectAspect = { viewModel.setAspectMode(it) },
                                    onLocalFlip = { viewModel.cycleFlipMode(sendToHardware = false) },
                                    onBrightnessChange = { viewModel.setImageAdjustments(it, state.contrastBoost) },
                                    onContrastChange = { viewModel.setImageAdjustments(state.brightnessBoost, it) },
                                    onReset = { viewModel.resetImageAdjustments() },
                                )
                                1 -> ConsoleDiagnosticsPanel(
                                    camera = camera,
                                    logs = state.logs,
                                    isProbing = state.isProbingPorts,
                                    portResults = state.portProbeResults,
                                    isSending = state.isSendingCommand,
                                    onSendRaw = { viewModel.sendRawCommand(it) },
                                    onRunProbe = { viewModel.runPortDiagnostics() },
                                    onClearLogs = { viewModel.clearLogs() },
                                )
                                2 -> CameraInfoAndHaPanel(
                                    camera = camera,
                                    telemetry = state.telemetry,
                                    onReconnect = { viewModel.startStream() },
                                    onCopied = {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Конфиг Home Assistant скопирован")
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRebootConfirm && camera != null) {
        ConfirmActionDialog(
            title = "Перезагрузить камеру?",
            message = "Будет отправлена команда code=299&reboot=1 на «${camera.name}». Поток прервётся на 15–30 секунд.",
            confirmLabel = "Перезагрузить",
            isDestructive = true,
            onConfirm = {
                showRebootConfirm = false
                viewModel.rebootCamera()
            },
            onDismiss = { showRebootConfirm = false },
        )
    }
}

@Composable
private fun VideoViewport(
    state: com.example.ui.viewmodel.PlayerUiState,
    showOsd: Boolean,
    showTimestamp: Boolean,
    zoomScale: Float,
    panX: Float,
    panY: Float,
    mirrorSignH: Float,
    mirrorSignV: Float,
    colorMatrix: ColorMatrix,
    onGesture: (Float, androidx.compose.ui.geometry.Offset) -> Unit,
    onDoubleTapZoom: () -> Unit,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val standbyPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_camera_standby) else null

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(0.dp))
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { onDoubleTapZoom() })
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    onGesture(zoom, pan)
                }
            },
    ) {
        val frame = state.frame
        if (frame != null) {
            Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = stringResource(R.string.cd_camera_preview),
                contentScale = if (state.aspectMode == AspectMode.FILL) ContentScale.Crop else ContentScale.Fit,
                colorFilter = ColorFilter.colorMatrix(colorMatrix),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale * mirrorSignH
                        scaleY = zoomScale * mirrorSignV
                        translationX = panX
                        translationY = panY
                    },
            )
        } else {
            AsyncImage(
                model = R.drawable.img_camera_standby,
                contentDescription = "Нет активного видеопотока",
                placeholder = standbyPainter,
                error = standbyPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // State overlay when not live or no frame yet
        when (val st = state.streamState) {
            is StreamState.Connecting -> if (frame == null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = st.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            is StreamState.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.72f), MaterialTheme.shapes.medium)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Нет сигнала",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Text(
                        text = st.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                    )
                    if (st.retryInSec != null) {
                        Text(
                            text = "Повтор через ${st.retryInSec} с...",
                            style = MonoStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Button(onClick = onReconnect) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Повторить")
                    }
                }
            }
            is StreamState.Paused -> {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Text(
                        text = "ПАУЗА",
                        style = MonoStyle,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            else -> Unit
        }

        // Top OSD Telemetry HUD
        if (showOsd) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (state.streamState) {
                        is StreamState.Live -> StatusPill("LIVE", EmeraldLive)
                        is StreamState.Connecting -> StatusPill("СОЕД.", AmberIr)
                        is StreamState.Paused -> StatusPill("ПАУЗА", Color.LightGray)
                        is StreamState.Error -> StatusPill("ОФФЛАЙН", CrimsonRecord)
                        StreamState.Idle -> StatusPill("ОЖИДАНИЕ", Color.LightGray)
                    }
                    if (state.isRecordingBurst) {
                        val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
                        val pulseAlpha by pulseTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = 0.28f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(650),
                                repeatMode = RepeatMode.Reverse,
                            ),
                            label = "rec_alpha",
                        )
                        val m = state.burstElapsedSec / 60
                        val s = state.burstElapsedSec % 60
                        StatusPill("REC %02d:%02d".format(m, s), CrimsonRecord.copy(alpha = pulseAlpha))
                    }
                }
                if (state.streamState is StreamState.Live) {
                    val res = if (state.telemetry.frameWidth > 0) "${state.telemetry.frameWidth}×${state.telemetry.frameHeight} " else ""
                    Surface(
                        color = Color.Black.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "${res}${"%.1f".format(state.telemetry.fps)} FPS • ${state.telemetry.kbps.toInt()} kbps",
                            style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        if (showTimestamp && state.frame != null) {
            val ts = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(state.telemetry.lastFrameTimeMs.takeIf { it > 0L } ?: System.currentTimeMillis()))
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = ts,
                    style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun PrimaryActionCircle(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    iconColor: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        IconButton(
            onClick = onClick,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = containerColor,
                contentColor = iconColor,
            ),
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .testTag(tag),
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun HardwareToggleTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    activeColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .testTag(tag)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (active) activeColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) activeColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
