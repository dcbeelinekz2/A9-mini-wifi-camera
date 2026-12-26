package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CameraProtocol
import com.example.data.model.LogDirection
import com.example.data.model.ProtocolLogEntry
import com.example.ui.theme.AmberIr
import com.example.ui.theme.CrimsonRecord
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProtocolBadge(protocol: CameraProtocol, modifier: Modifier = Modifier) {
    val bg = when (protocol) {
        CameraProtocol.NAXCLOW_BRIDGE -> MaterialTheme.colorScheme.primaryContainer
        CameraProtocol.AP_UDP_DIRECT -> MaterialTheme.colorScheme.tertiaryContainer
        CameraProtocol.HTTP_MJPEG -> MaterialTheme.colorScheme.secondaryContainer
        CameraProtocol.PPPP_LAN -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fg = when (protocol) {
        CameraProtocol.NAXCLOW_BRIDGE -> MaterialTheme.colorScheme.onPrimaryContainer
        CameraProtocol.AP_UDP_DIRECT -> MaterialTheme.colorScheme.onTertiaryContainer
        CameraProtocol.HTTP_MJPEG -> MaterialTheme.colorScheme.onSecondaryContainer
        CameraProtocol.PPPP_LAN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = protocol.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Black.copy(alpha = 0.65f),
) {
    val animatedDot by animateColorAsState(dotColor, label = "dot")
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, animatedDot.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(animatedDot),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun ProtocolLogRow(entry: ProtocolLogEntry, modifier: Modifier = Modifier) {
    val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(entry.timestampMs))
    val tagColor = when (entry.direction) {
        LogDirection.TX -> MaterialTheme.colorScheme.primary
        LogDirection.RX -> EmeraldLive
        LogDirection.INFO -> AmberIr
        LogDirection.ERROR -> CrimsonRecord
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = timeStr,
            style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = entry.direction.name,
            style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Bold),
            color = tagColor,
            modifier = Modifier.width(38.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
            if (entry.payload.isNotBlank()) {
                Text(
                    text = entry.payload,
                    style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (isDestructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                },
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

fun formatRelativeTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Ещё не подключалась"
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Только что"
        diffSec < 3600L -> "${diffSec / 60L} мин назад"
        diffSec < 86400L -> "${diffSec / 3600L} ч назад"
        else -> SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(timestampMs))
    }
}
