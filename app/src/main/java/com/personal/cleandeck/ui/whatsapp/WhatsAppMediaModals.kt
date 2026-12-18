package com.personal.cleandeck.ui.whatsapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.scanner.WhatsAppFileItem
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs

fun openDocumentWithFileProvider(context: Context, item: WhatsAppFileItem): Boolean {
    val file = File(item.filePath)
    if (!file.exists()) return false
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull() ?: return false
    val mime = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(item.extension.lowercase())
        ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return runCatching {
        context.startActivity(Intent.createChooser(intent, "Open ${item.displayName}"))
        true
    }.getOrDefault(false)
}

@Composable
fun VisualPreviewDialog(
    item: WhatsAppFileItem,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (item.extension in setOf("mp4", "3gp", "mkv", "webm", "mov")) {
                    WhatsAppVideoModalPlayer(item = item)
                } else {
                    AsyncImage(
                        model = File(item.filePath),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        contentColor = Color.White,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = "${item.displayName} • ${FormatUtils.formatBytes(item.sizeBytes)}",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun WhatsAppVideoModalPlayer(item: WhatsAppFileItem) {
    val context = LocalContext.current
    var isMuted by remember(item.fileKey) { mutableStateOf(false) }
    var isPlaying by remember(item.fileKey) { mutableStateOf(true) }
    var posMs by remember(item.fileKey) { mutableLongStateOf(0L) }
    var durMs by remember(item.fileKey) { mutableLongStateOf(1L) }

    val player = remember(item.fileKey) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(Uri.fromFile(File(item.filePath))))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    LaunchedEffect(player) {
        while (true) {
            posMs = player.currentPosition.coerceAtLeast(0L)
            val d = player.duration
            if (d > 0L) durMs = d
            isPlaying = player.isPlaying
            delay(160L)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    val next = !player.playWhenReady
                    player.playWhenReady = next
                    isPlaying = next
                }
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play or Pause",
                    tint = Color.White
                )
            }
            Slider(
                value = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = { frac ->
                    val target = (frac * durMs).toLong()
                    player.seekTo(target)
                    posMs = target
                },
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    isMuted = !isMuted
                    player.volume = if (isMuted) 0f else 1f
                }
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Mute toggle",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
fun InlineAudioWaveformPlayer(
    item: WhatsAppFileItem,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember(item.fileKey) { mutableStateOf(true) }
    var posMs by remember(item.fileKey) { mutableLongStateOf(0L) }
    var durMs by remember(item.fileKey) { mutableLongStateOf(1L) }

    val exoPlayer = remember(item.fileKey) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(Uri.fromFile(File(item.filePath))))
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0L) durMs = d
            isPlaying = exoPlayer.isPlaying
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                isPlaying = false
            }
            delay(120L)
        }
    }

    // Deterministic waveform heights derived from file bytes/metadata
    val bars = remember(item.fileKey) {
        val seed = abs(item.fileKey.hashCode())
        List(36) { idx ->
            val v = ((seed xor (idx * 2654435761L).toInt()) ushr (idx % 13)) and 0xFF
            0.22f + (v / 255f) * 0.78f
        }
    }
    val progress = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${FormatUtils.formatDurationMs(posMs)} / ${FormatUtils.formatDurationMs(durMs)} • ${FormatUtils.formatBytes(item.sizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close player")
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledIconButton(
                    onClick = {
                        if (exoPlayer.playbackState == Player.STATE_ENDED) {
                            exoPlayer.seekTo(0L)
                            exoPlayer.playWhenReady = true
                            isPlaying = true
                        } else {
                            val next = !exoPlayer.playWhenReady
                            exoPlayer.playWhenReady = next
                            isPlaying = next
                        }
                    },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play"
                    )
                }

                Spacer(Modifier.width(12.dp))

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .pointerInput(item.fileKey, durMs) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val target = (frac * durMs).toLong()
                                exoPlayer.seekTo(target)
                                posMs = target
                            }
                        }
                ) {
                    val count = bars.size
                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * 0.58f).coerceAtLeast(2f)
                    bars.forEachIndexed { idx, amp ->
                        val frac = idx.toFloat() / count.toFloat()
                        val barH = size.height * amp
                        val top = (size.height - barH) / 2f
                        drawRoundRect(
                            color = if (frac <= progress) activeColor else inactiveColor,
                            topLeft = Offset(idx * slotWidth + (slotWidth - barWidth) / 2f, top),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UnlockLatestBackupDialogs(
    item: WhatsAppFileItem?,
    onDismiss: () -> Unit,
    onConfirmUnlock: (WhatsAppFileItem) -> Unit
) {
    if (item == null) return
    var step by remember(item.fileKey) { mutableStateOf(1) }

    if (step == 1) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Locked Latest Backup") },
            text = {
                Text(
                    "${item.displayName} is your most recent local WhatsApp backup (${FormatUtils.formatBytes(item.sizeBytes)}). Deleting it can prevent local chat restoration if you reinstall WhatsApp."
                )
            },
            confirmButton = {
                TextButton(onClick = { step = 2 }) {
                    Text("Unlock Anyway", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Keep Protected")
                }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Confirm Unlock") },
            text = {
                Text("Are you completely sure you want to unlock ${item.displayName} so it can be staged for deletion?")
            },
            confirmButton = {
                TextButton(onClick = { onConfirmUnlock(item) }) {
                    Text("Yes, Unlock Backup", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        )
    }
}
