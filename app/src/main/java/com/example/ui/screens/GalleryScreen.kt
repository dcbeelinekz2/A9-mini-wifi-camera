package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.MediaItemEntity
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.theme.AmberIr
import com.example.ui.theme.CrimsonRecord
import com.example.ui.theme.MonoStyle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    items: List<MediaItemEntity>,
    onDelete: (MediaItemEntity) -> Unit,
    onClearAll: () -> Unit,
    getShareUri: (String) -> android.net.Uri?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var kindFilter by remember { mutableStateOf("ALL") }
    var cameraFilter by remember { mutableStateOf<String?>(null) }
    var activeItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val cameraNames = remember(items) {
        items.map { it.cameraName }.distinct().sorted()
    }
    val filtered = remember(items, kindFilter, cameraFilter) {
        items.filter { item ->
            (kindFilter == "ALL" || item.kind == kindFilter) &&
                (cameraFilter == null || item.cameraName == cameraFilter)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.nav_gallery),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                actions = {
                    if (items.isNotEmpty()) {
                        IconButton(
                            onClick = { confirmClearAll = true },
                            modifier = Modifier.testTag("clear_gallery_button"),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Очистить галерею")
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp),
            ) {
                if (items.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val filters = listOf(
                            "ALL" to "Все (${items.size})",
                            "SNAPSHOT" to "Снимки",
                            "MOTION" to "Движение",
                            "BURST" to "Серии",
                        )
                        items(filters) { (key, label) ->
                            FilterChip(
                                selected = kindFilter == key,
                                onClick = { kindFilter = key },
                                label = { Text(label) },
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }
                    if (cameraNames.size > 1) {
                        LazyRow(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item {
                                FilterChip(
                                    selected = cameraFilter == null,
                                    onClick = { cameraFilter = null },
                                    label = { Text("Все камеры") },
                                    modifier = Modifier.height(48.dp),
                                )
                            }
                            items(cameraNames) { camName ->
                                FilterChip(
                                    selected = cameraFilter == camName,
                                    onClick = { cameraFilter = if (cameraFilter == camName) null else camName },
                                    label = { Text(camName) },
                                    modifier = Modifier.height(48.dp),
                                )
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Collections,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(56.dp),
                            )
                            Text(
                                text = "Снимков пока нет",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Делайте снимки, записывайте серии кадров или включите авто-снимок по движению прямо из экрана камеры.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 164.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            MediaGridCard(
                                item = item,
                                onClick = { activeItem = item },
                            )
                        }
                    }
                }
            }
        }
    }

    activeItem?.let { item ->
        MediaViewerDialog(
            item = item,
            onShare = {
                val uri = getShareUri(item.filePath) ?: return@MediaViewerDialog
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Поделиться снимком"))
            },
            onDelete = {
                onDelete(item)
                activeItem = null
            },
            onDismiss = { activeItem = null },
        )
    }

    if (confirmClearAll) {
        ConfirmActionDialog(
            title = "Очистить галерею?",
            message = "Все сохранённые снимки внутри приложения (${items.size}) будут удалены.",
            confirmLabel = "Удалить всё",
            isDestructive = true,
            onConfirm = {
                confirmClearAll = false
                onClearAll()
            },
            onDismiss = { confirmClearAll = false },
        )
    }
}

@Composable
private fun MediaGridCard(item: MediaItemEntity, onClick: () -> Unit) {
    val file = remember(item.filePath) { File(item.filePath) }
    val timeLabel = remember(item.createdAtMs) {
        SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(item.createdAtMs))
    }
    val badgeInfo = when (item.kind) {
        "MOTION" -> "ДВИЖ." to AmberIr
        "BURST" -> "СЕРИЯ" to CrimsonRecord
        else -> "ФОТО" to MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(Color.Black),
            ) {
                AsyncImage(
                    model = file,
                    contentDescription = "Снимок ${item.cameraName}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))),
                        ),
                )
                Surface(
                    color = badgeInfo.second.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Text(
                        text = badgeInfo.first,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = timeLabel,
                    style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                )
            }
            Text(
                text = item.cameraName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun MediaViewerDialog(
    item: MediaItemEntity,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offX by remember { mutableFloatStateOf(0f) }
    var offY by remember { mutableFloatStateOf(0f) }
    val dateLabel = remember(item.createdAtMs) {
        SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(item.createdAtMs))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            AsyncImage(
                model = File(item.filePath),
                contentDescription = "Снимок ${item.cameraName}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            if (scale > 1f) {
                                offX += pan.x
                                offY += pan.y
                            } else {
                                offX = 0f
                                offY = 0f
                            }
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offX
                        translationY = offY
                    },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color.White)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(item.cameraName, style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(
                        "$dateLabel • ${item.width}×${item.height} • ${item.sizeBytes / 1024} КБ",
                        style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
                Spacer(Modifier.size(48.dp))
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton(onClick = onShare) {
                    Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.cd_share), tint = Color.White)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.cd_delete), tint = CrimsonRecord)
                }
            }
            Spacer(Modifier.height(1.dp))
        }
    }
}
