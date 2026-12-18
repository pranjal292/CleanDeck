package com.personal.cleandeck.ui.media

import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.personal.cleandeck.core.theme.LocalCleanDeckSemanticColors
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.domain.DeckSortOrder
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.domain.MediaType
import com.personal.cleandeck.ui.components.ReviewBinHeaderPill
import com.personal.cleandeck.ui.components.springPressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

@OptIn(UnstableApi::class)
@Composable
fun SwipeDeckView(
    title: String,
    items: List<MediaItem>,
    sortOrder: DeckSortOrder,
    invertSwipeDirection: Boolean,
    undoCount: Int,
    binCount: Int,
    binBytes: Long,
    onOpenReviewBin: () -> Unit,
    onSortChange: (DeckSortOrder) -> Unit,
    onKeep: (MediaItem) -> Unit,
    onDelete: (MediaItem) -> Unit,
    onUndo: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val semantic = LocalCleanDeckSemanticColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showSortMenu by remember { mutableStateOf(false) }
    var inspectingItem by remember { mutableStateOf<MediaItem?>(null) }

    // Optimistic dismissal tracking prevents a 1-frame reset/flicker while Room persists asynchronously
    var optimisticDismissedKeys by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(items) {
        val currentKeys = items.mapTo(HashSet(items.size)) { it.fileKey }
        val pruned = optimisticDismissedKeys.intersect(currentKeys)
        if (pruned != optimisticDismissedKeys) {
            optimisticDismissedKeys = pruned
        }
    }

    val displayItems = remember(items, optimisticDismissedKeys) {
        if (optimisticDismissedKeys.isEmpty()) items
        else items.filterNot { it.fileKey in optimisticDismissedKeys }
    }

    val topItem = displayItems.firstOrNull()

    // Viewport pixel dimensions for constrained Coil pre-decoding (prevents 12MP-50MP raw decode stalls)
    var cardWidthPx by remember { mutableIntStateOf(960) }
    var cardHeightPx by remember { mutableIntStateOf(1320) }

    // Preload & pre-decode next 4 items into Coil's memory cache
    val preloadKeys = remember(displayItems) { displayItems.take(4).map { it.fileKey } }
    LaunchedEffect(preloadKeys, cardWidthPx, cardHeightPx) {
        val targetW = cardWidthPx.coerceIn(320, 1440)
        val targetH = cardHeightPx.coerceIn(320, 2048)
        val loader = context.imageLoader
        displayItems.take(4).forEach { item ->
            val req = ImageRequest.Builder(context)
                .data(item.contentUri ?: File(item.filePath))
                .size(targetW, targetH)
                .precision(Precision.INEXACT)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build()
            loader.enqueue(req)
        }
    }

    // Single reusable ExoPlayer bound asynchronously only when top card is a video
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
        }
    }
    var readyVideoKey by remember { mutableStateOf<String?>(null) }
    var activePreparedVideoKey by remember { mutableStateOf<String?>(null) }
    var isVideoPlaying by remember { mutableStateOf(true) }
    var isVideoMuted by remember { mutableStateOf(true) }
    var videoPositionMs by remember { mutableLongStateOf(0L) }
    var videoDurationMs by remember { mutableLongStateOf(1L) }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                readyVideoKey = activePreparedVideoKey
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val d = exoPlayer.duration
                    if (d > 0L) videoDurationMs = d
                }
            }
        }
        exoPlayer.addListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.playWhenReady = false
                isVideoPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(topItem?.fileKey) {
        readyVideoKey = null
        if (topItem != null && topItem.mediaType == MediaType.VIDEO) {
            activePreparedVideoKey = topItem.fileKey
            val uri = topItem.contentUri ?: Uri.fromFile(File(topItem.filePath))
            videoDurationMs = topItem.durationMs.coerceAtLeast(1L)
            videoPositionMs = 0L
            exoPlayer.stop()
            exoPlayer.setMediaItem(ExoMediaItem.fromUri(uri))
            exoPlayer.volume = if (isVideoMuted) 0f else 1f
            exoPlayer.playWhenReady = true
            isVideoPlaying = true
            exoPlayer.prepare()
        } else {
            activePreparedVideoKey = null
            exoPlayer.playWhenReady = false
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            isVideoPlaying = false
        }
    }

    LaunchedEffect(topItem?.fileKey, exoPlayer) {
        if (topItem?.mediaType == MediaType.VIDEO) {
            while (true) {
                videoPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val d = exoPlayer.duration
                if (d > 0L) videoDurationMs = d
                isVideoPlaying = exoPlayer.isPlaying
                delay(180L)
            }
        }
    }

    // Shared drag progress (0f..1f) read strictly inside graphicsLayer so background cards interpolate smoothly with zero recomposition
    val topDragProgress = remember { mutableFloatStateOf(0f) }
    var dismissSignal by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(top = 6.dp, bottom = 84.dp)
    ) {
        // Top Header Bar with integrated Review Bin pill (zero overlap with bottom controls)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = onClose,
                modifier = Modifier.springPressScale()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back"
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${displayItems.size} remaining",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                Surface(
                    onClick = { showSortMenu = true },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, semantic.hairline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = sortOrder.label,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    DeckSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    order.label,
                                    fontWeight = if (sortOrder == order) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                showSortMenu = false
                                onSortChange(order)
                            }
                        )
                    }
                }
            }

            ReviewBinHeaderPill(
                itemCount = binCount,
                totalBytes = binBytes,
                onClick = onOpenReviewBin
            )
        }

        // Unified Layered Card Stack keyed by item.fileKey so promoting index 1 -> 0 never flickers or recreates the card
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .onSizeChanged {
                    cardWidthPx = it.width.coerceAtLeast(320)
                    cardHeightPx = it.height.coerceAtLeast(320)
                },
            contentAlignment = Alignment.Center
        ) {
            if (topItem == null) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(30.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, semantic.hairline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = null,
                            tint = semantic.keep,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "All Caught Up",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Every file in this selection has been reviewed.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(22.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (undoCount > 0) {
                                FilledTonalButton(
                                    onClick = {
                                        optimisticDismissedKeys = emptySet()
                                        onUndo()
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.springPressScale()
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Undo Last")
                                }
                            }
                            FilledTonalButton(
                                onClick = onClose,
                                shape = CircleShape,
                                modifier = Modifier.springPressScale()
                            ) {
                                Text("Done")
                            }
                        }
                    }
                }
            } else {
                val thresholdPx = (cardWidthPx * 0.26f).coerceAtLeast(150f)
                val visibleCards = displayItems.take(3)

                for (stackIndex in visibleCards.indices.reversed()) {
                    val item = visibleCards[stackIndex]
                    key(item.fileKey) {
                        SwipeDeckCardSlot(
                            item = item,
                            stackIndex = stackIndex,
                            cardWidthPx = cardWidthPx,
                            cardHeightPx = cardHeightPx,
                            thresholdPx = thresholdPx,
                            invertSwipeDirection = invertSwipeDirection,
                            topDragProgress = topDragProgress,
                            dismissSignal = dismissSignal,
                            exoPlayer = exoPlayer,
                            isVideoFirstFrameReady = readyVideoKey == item.fileKey,
                            isVideoPlaying = isVideoPlaying,
                            isVideoMuted = isVideoMuted,
                            videoPositionMs = videoPositionMs,
                            videoDurationMs = videoDurationMs,
                            onToggleVideoPlay = {
                                val next = !exoPlayer.playWhenReady
                                exoPlayer.playWhenReady = next
                                isVideoPlaying = next
                            },
                            onToggleVideoMute = {
                                isVideoMuted = !isVideoMuted
                                exoPlayer.volume = if (isVideoMuted) 0f else 1f
                            },
                            onVideoSeek = { target ->
                                exoPlayer.seekTo(target)
                                videoPositionMs = target
                            },
                            onInspect = { inspectingItem = item },
                            onDismissComplete = { isDelete, dismissedItem ->
                                dismissSignal = null
                                topDragProgress.floatValue = 0f
                                optimisticDismissedKeys = optimisticDismissedKeys + dismissedItem.fileKey
                                if (isDelete) onDelete(dismissedItem) else onKeep(dismissedItem)
                            }
                        )
                    }
                }
            }
        }

        // Strict Bottom Control Row: [Delete]  [Undo]  [Keep] — zero Magnifier button, zero overlap
        if (topItem != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. LEFT: Delete
                FilledIconButton(
                    onClick = {
                        if (dismissSignal == null) {
                            val toRight = !invertSwipeDirection
                            dismissSignal = topItem.fileKey to toRight
                        }
                    },
                    modifier = Modifier
                        .size(64.dp)
                        .springPressScale(0.92f),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = semantic.deleteContainer,
                        contentColor = semantic.delete
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete",
                        modifier = Modifier.size(30.dp)
                    )
                }

                // 2. CENTER: Undo
                BadgedBox(
                    badge = {
                        if (undoCount > 0) {
                            Badge { Text(undoCount.toString()) }
                        }
                    }
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            optimisticDismissedKeys = emptySet()
                            onUndo()
                        },
                        enabled = undoCount > 0,
                        modifier = Modifier
                            .size(54.dp)
                            .springPressScale(0.92f)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo"
                        )
                    }
                }

                // 3. RIGHT: Keep
                FilledIconButton(
                    onClick = {
                        if (dismissSignal == null) {
                            val toRight = invertSwipeDirection
                            dismissSignal = topItem.fileKey to toRight
                        }
                    },
                    modifier = Modifier
                        .size(64.dp)
                        .springPressScale(0.92f),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = semantic.keepContainer,
                        contentColor = semantic.keep
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Keep",
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }

    inspectingItem?.let { item ->
        InspectMediaDialog(
            item = item,
            onDismiss = { inspectingItem = null }
        )
    }
}

@Composable
private fun SwipeDeckCardSlot(
    item: MediaItem,
    stackIndex: Int,
    cardWidthPx: Int,
    cardHeightPx: Int,
    thresholdPx: Float,
    invertSwipeDirection: Boolean,
    topDragProgress: androidx.compose.runtime.MutableFloatState,
    dismissSignal: Pair<String, Boolean>?,
    exoPlayer: ExoPlayer,
    isVideoFirstFrameReady: Boolean,
    isVideoPlaying: Boolean,
    isVideoMuted: Boolean,
    videoPositionMs: Long,
    videoDurationMs: Long,
    onToggleVideoPlay: () -> Unit,
    onToggleVideoMute: () -> Unit,
    onVideoSeek: (Long) -> Unit,
    onInspect: () -> Unit,
    onDismissComplete: (isDelete: Boolean, item: MediaItem) -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val semantic = LocalCleanDeckSemanticColors.current

    // Each card owns its own Animatable offset, so promoting stackIndex 1 -> 0 NEVER inherits the old card's off-screen offset!
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }

    val currentStackIndex by rememberUpdatedState(stackIndex)
    val currentInvert by rememberUpdatedState(invertSwipeDirection)
    val currentCardWidth by rememberUpdatedState(cardWidthPx)
    val currentThreshold by rememberUpdatedState(thresholdPx)
    val currentItem by rememberUpdatedState(item)

    fun animateAndCompleteDismiss(toRight: Boolean) {
        if (isDismissing) return
        isDismissing = true
        val isDelete = if (currentInvert) !toRight else toRight
        view.performHapticFeedback(
            if (isDelete) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.CONFIRM
        )
        scope.launch {
            val targetX = if (toRight) currentCardWidth * 1.45f else -currentCardWidth * 1.45f
            offsetX.animateTo(
                targetValue = targetX,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) {
                topDragProgress.floatValue = (abs(value) / currentThreshold).coerceIn(0f, 1f)
            }
            onDismissComplete(isDelete, currentItem)
        }
    }

    // Trigger programmatic dismiss when bottom Keep/Delete buttons are tapped
    LaunchedEffect(dismissSignal, stackIndex) {
        if (stackIndex == 0 && dismissSignal != null && dismissSignal.first == item.fileKey) {
            animateAndCompleteDismiss(toRight = dismissSignal.second)
        }
    }

    val keepColor = semantic.keep
    val deleteColor = semantic.delete

    val dragModifier = if (stackIndex == 0) {
        Modifier.pointerInput(item.fileKey) {
            val velocityTracker = VelocityTracker()
            var crossedDir = 0
            detectDragGestures(
                onDragStart = {
                    velocityTracker.resetTracking()
                    crossedDir = 0
                },
                onDrag = { change, dragAmount ->
                    if (isDismissing || currentStackIndex != 0) return@detectDragGestures
                    change.consume()
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    scope.launch {
                        val nextX = offsetX.value + dragAmount.x
                        offsetX.snapTo(nextX)
                        offsetY.snapTo(offsetY.value + dragAmount.y)
                        topDragProgress.floatValue = (abs(nextX) / currentThreshold).coerceIn(0f, 1f)

                        val dir = when {
                            nextX >= currentThreshold -> 1
                            nextX <= -currentThreshold -> -1
                            else -> 0
                        }
                        if (dir != 0 && dir != crossedDir) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        crossedDir = dir
                    }
                },
                onDragEnd = {
                    if (isDismissing || currentStackIndex != 0) return@detectDragGestures
                    val vx = velocityTracker.calculateVelocity().x
                    val dx = offsetX.value
                    val flickRight = vx >= 950f && dx > 40f
                    val flickLeft = vx <= -950f && dx < -40f
                    if (abs(dx) >= currentThreshold || flickRight || flickLeft) {
                        animateAndCompleteDismiss(toRight = dx > 0f)
                    } else {
                        scope.launch {
                            launch {
                                offsetX.animateTo(
                                    0f,
                                    spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ) {
                                    topDragProgress.floatValue = (abs(value) / currentThreshold).coerceIn(0f, 1f)
                                }
                            }
                            launch {
                                offsetY.animateTo(
                                    0f,
                                    spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    }
                },
                onDragCancel = {
                    if (isDismissing || currentStackIndex != 0) return@detectDragGestures
                    scope.launch {
                        launch {
                            offsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy)) {
                                topDragProgress.floatValue = (abs(value) / currentThreshold).coerceIn(0f, 1f)
                            }
                        }
                        launch {
                            offsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy))
                        }
                    }
                }
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                when (stackIndex) {
                    0 -> {
                        translationX = offsetX.value
                        translationY = offsetY.value * 0.22f
                        rotationZ = (offsetX.value / cardWidthPx.toFloat()) * 10f
                        scaleX = 1f
                        scaleY = 1f
                        alpha = 1f
                    }
                    1 -> {
                        val p = topDragProgress.floatValue
                        val s = 0.94f + (0.06f * p)
                        scaleX = s
                        scaleY = s
                        translationY = (14.dp.toPx()) * (1f - p)
                        alpha = 0.72f + (0.28f * p)
                    }
                    else -> {
                        val p = topDragProgress.floatValue
                        val s = 0.89f + (0.05f * p)
                        scaleX = s
                        scaleY = s
                        translationY = (26.dp.toPx()) - (12.dp.toPx() * p)
                        alpha = 0.45f + (0.27f * p)
                    }
                }
            }
            .clip(RoundedCornerShape(28.dp))
            .drawWithContent {
                drawContent()
                if (stackIndex == 0) {
                    val dx = offsetX.value
                    if (abs(dx) > 12f) {
                        val progress = (abs(dx) / thresholdPx).coerceIn(0f, 1f)
                        val isRight = dx > 0f
                        val isDel = if (currentInvert) !isRight else isRight
                        val borderCol = (if (isDel) deleteColor else keepColor)
                            .copy(alpha = 0.85f * progress)
                        val strokePx = (2.dp + 3.dp * progress).toPx()
                        drawRoundRect(
                            color = borderCol,
                            cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx()),
                            style = Stroke(width = strokePx)
                        )
                    }
                }
            }
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(dragModifier)
    ) {
        // Preloaded Coil thumbnail immediately present on every slot (no flash on promote)
        PreloadedMediaThumbnail(
            item = item,
            targetWidthPx = cardWidthPx,
            targetHeightPx = cardHeightPx
        )

        if (stackIndex == 0) {
            if (item.mediaType == MediaType.VIDEO) {
                ActiveVideoSurface(
                    exoPlayer = exoPlayer,
                    isFirstFrameReady = isVideoFirstFrameReady,
                    isPlaying = isVideoPlaying,
                    isMuted = isVideoMuted,
                    positionMs = videoPositionMs,
                    durationMs = videoDurationMs,
                    onTogglePlay = onToggleVideoPlay,
                    onToggleMute = onToggleVideoMute,
                    onSeek = onVideoSeek
                )
            }

            if (item.isFlaggedBlurOrDark) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 14.dp),
                    shape = CircleShape,
                    color = semantic.warningContainer.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Low Sharpness / Dark • Score ${item.blurScore?.toInt() ?: 0}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = semantic.onWarningContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Metadata pill (tap to inspect & pinch-to-zoom)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Surface(
                    onClick = onInspect,
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, semantic.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val dim = if (item.width > 0 && item.height > 0) {
                                " • ${item.width}×${item.height}"
                            } else ""
                            Text(
                                text = "${FormatUtils.formatBytes(item.sizeBytes)} • ${FormatUtils.formatDateShort(item.dateModifiedMillis)}$dim",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Inspect details",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            SwipeOverlayBadge(
                isDeleteBadge = !invertSwipeDirection,
                isLeftPosition = true,
                offsetXProvider = { offsetX.value },
                thresholdPx = thresholdPx,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(18.dp)
            )
            SwipeOverlayBadge(
                isDeleteBadge = invertSwipeDirection,
                isLeftPosition = false,
                offsetXProvider = { offsetX.value },
                thresholdPx = thresholdPx,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(18.dp)
            )
        }
    }
}

@Composable
private fun SwipeOverlayBadge(
    isDeleteBadge: Boolean,
    isLeftPosition: Boolean,
    offsetXProvider: () -> Float,
    thresholdPx: Float,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCleanDeckSemanticColors.current
    val bg = if (isDeleteBadge) semantic.deleteContainer else semantic.keepContainer
    val fg = if (isDeleteBadge) semantic.delete else semantic.keep

    Surface(
        modifier = modifier.graphicsLayer {
            val dx = offsetXProvider()
            val matchesSide = if (isLeftPosition) dx > 30f else dx < -30f
            val p = if (matchesSide) (abs(dx) / thresholdPx).coerceIn(0f, 1f) else 0f
            alpha = p
            val s = 0.85f + 0.15f * p
            scaleX = s
            scaleY = s
        },
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.5.dp, fg.copy(alpha = 0.55f)),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isDeleteBadge) Icons.Rounded.DeleteOutline else Icons.Rounded.Favorite,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = if (isDeleteBadge) "DELETE" else "KEEP",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = fg
            )
        }
    }
}

@Composable
private fun PreloadedMediaThumbnail(
    item: MediaItem,
    targetWidthPx: Int,
    targetHeightPx: Int
) {
    val context = LocalContext.current
    val req = remember(item.fileKey, targetWidthPx, targetHeightPx) {
        ImageRequest.Builder(context)
            .data(item.contentUri ?: File(item.filePath))
            .size(targetWidthPx.coerceIn(320, 1440), targetHeightPx.coerceIn(320, 2048))
            .precision(Precision.INEXACT)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
    AsyncImage(
        model = req,
        contentDescription = item.displayName,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize()
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun ActiveVideoSurface(
    exoPlayer: ExoPlayer,
    isFirstFrameReady: Boolean,
    isPlaying: Boolean,
    isMuted: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlay: () -> Unit,
    onToggleMute: () -> Unit,
    onSeek: (Long) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onTogglePlay)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (isFirstFrameReady) 1f else 0f }
        )

        Surface(
            onClick = onToggleMute,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.62f),
            contentColor = Color.White
        ) {
            Icon(
                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (isMuted) "Unmute" else "Mute",
                modifier = Modifier
                    .padding(10.dp)
                    .size(20.dp)
            )
        }

        if (!isPlaying) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                contentColor = Color.White
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play",
                    modifier = Modifier
                        .padding(16.dp)
                        .size(34.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 84.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Toggle Play",
                    tint = Color.White
                )
            }
            Slider(
                value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = { frac -> onSeek((frac * durationMs).toLong()) },
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                )
            )
            Text(
                text = FormatUtils.formatDurationMs(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

@Composable
private fun InspectMediaDialog(
    item: MediaItem,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(item.fileKey) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = newScale
                                if (newScale > 1f) {
                                    panX += pan.x
                                    panY += pan.y
                                } else {
                                    panX = 0f
                                    panY = 0f
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = item.contentUri ?: File(item.filePath),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = panX
                                translationY = panY
                            }
                    )
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "File Details",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Size: ${FormatUtils.formatBytes(item.sizeBytes)} (${item.sizeBytes} bytes)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Modified: ${FormatUtils.formatDateTime(item.dateModifiedMillis)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (item.width > 0 && item.height > 0) {
                            Text(
                                text = "Resolution: ${item.width} × ${item.height}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (item.mimeType.isNotBlank()) {
                            Text(
                                text = "Type: ${item.mimeType}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Text(
                            text = "Path: ${item.filePath}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
