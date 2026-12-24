package rs.rajofearth.galery.ui

import android.content.pm.ActivityInfo
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem as PlayerMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.data.formatDuration
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryMotion
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySlider
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.theme.GalleryIcon
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography
import rs.rajofearth.galery.ui.theme.tabular
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

@Composable
internal fun MediaViewer(
    items: List<MediaItem>,
    initialIndex: Int,
    initialThumbnail: MemoryCache.Key? = null,
    onDismiss: () -> Unit,
    visible: Boolean,
    entrySettled: Boolean,
    onGlassSource: ((() -> GlassFrame?)?) -> Unit = {},
    onPageChanged: (MediaItem) -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onShare: (MediaItem) -> Unit,
    onRestore: ((MediaItem) -> Unit)? = null,
    onDetails: (MediaItem) -> Unit,
    onTrash: ((MediaItem) -> Unit)? = null,
    onEdit: ((MediaItem) -> Unit)? = null,
    backEnabled: Boolean = visible,
    onDismissDrag: ((Rect?, Float) -> Unit)? = null,
    onDragFraction: (Float) -> Unit = {},
) {
    if (items.isEmpty()) return
    var slideshow by remember { mutableStateOf(false) }
    BackHandler(enabled = backEnabled) {
        if (slideshow) slideshow = false else onDismiss()
    }
    val pager = rememberPagerState(initialIndex.coerceIn(items.indices), pageCount = { items.size })
    val pageIndex = pager.settledPage.coerceIn(items.indices)
    val currentItem = items[pageIndex]
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val hasSlideshow = remember(items) { items.asSequence().filterNot { it.isVideo }.take(2).count() == 2 }
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    val view = LocalView.current
    DisposableEffect(view, slideshow) {
        if (!slideshow) return@DisposableEffect onDispose {}
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { slideshow = false }
    LaunchedEffect(visible, dragging) {
        if (!visible || dragging) slideshow = false
    }
    LaunchedEffect(slideshow, visible, dragging, pageIndex) {
        if (slideshow && visible && !dragging) {
            delay(3_000)
            val next = ((pageIndex + 1)..items.lastIndex).firstOrNull { !items[it].isVideo }
                ?: items.indexOfFirst { !it.isVideo }
            if (next == pageIndex + 1) {
                pager.animateScrollToPage(next, animationSpec = GalleryMotion.spatial())
            } else {
                pager.scrollToPage(next)
            }
        }
    }
    var showViewerChrome by remember { mutableStateOf(true) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(currentItem.key, visible) {
        if (!visible) {
            dragFraction = 0f
            onDragFraction(0f)
        }
    }
    val backdrop = rememberGlassBackdrop(enabled = visible && entrySettled && showViewerChrome && !currentItem.isVideo)
    val videoBackdrop = remember(currentItem.key) { mutableStateOf<GlassFrame?>(null) }
    val toggleChrome: () -> Unit = {
        if (slideshow) slideshow = false else showViewerChrome = !showViewerChrome
    }
    val chromeAction = stringResource(if (showViewerChrome) R.string.viewer_hide_controls else R.string.viewer_show_controls)
    val mediaFrame: () -> GlassFrame? = remember(backdrop, videoBackdrop, currentItem.isVideo) {
        if (currentItem.isVideo) ({ videoBackdrop.value }) else ({ backdrop.frame })
    }
    val publishSource by rememberUpdatedState(onGlassSource)
    DisposableEffect(mediaFrame) {
        publishSource(mediaFrame)
        onDispose { publishSource(null) }
    }
    val activity = LocalActivity.current
    LaunchedEffect(currentItem.key) { onPageChanged(currentItem) }

    val backdropAlpha = (1f - dragFraction).coerceIn(0f, 1f)
    val chromeVisible = showViewerChrome && dragFraction == 0f

    CompositionLocalProvider(LocalGalleryGlass provides backdrop) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(GalleryTheme.colors.background.copy(alpha = backdropAlpha)),
        ) {
            val isWideScreen = maxWidth >= 600.dp
            val allowRotation = visible && (currentItem.isVideo || currentItem.aspectRatio > 1.15f)
            DisposableEffect(activity, allowRotation, isWideScreen) {
                if (activity == null || !allowRotation) return@DisposableEffect onDispose {}
                val previous = activity.requestedOrientation
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
                onDispose {
                    activity.requestedOrientation = if (isWideScreen) {
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    } else {
                        previous
                    }
                }
            }

            val landscapeVideo = currentItem.isVideo && maxWidth > maxHeight
            val wideVideo = landscapeVideo && isWideScreen
            val hasFilmstrip = items.size > 1
            val handleDismiss: (Rect?, Float) -> Unit = { rect, velocity ->
                if (onDismissDrag != null) onDismissDrag(rect, velocity) else onDismiss()
            }
            val updateDragFraction: (Float) -> Unit = { fraction ->
                dragFraction = fraction
                onDragFraction(fraction)
            }

            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().then(
                    if (backdrop.enabled) Modifier.glassBackdropSource(backdrop) else Modifier,
                ),
                key = { items[it].key },
                userScrollEnabled = visible,
                beyondViewportPageCount = if (entrySettled) 1 else 0,
            ) { page ->
                val item = items[page]
                val selected = pager.settledPage == page
                if (item.isVideo) {
                    ViewerVideo(
                        item = item,
                        active = selected && visible,
                        actionBackdrop = videoBackdrop.takeIf { selected },
                        wideVideo = wideVideo,
                        hasFilmstrip = hasFilmstrip,
                        showControls = chromeVisible,
                        chromeAction = chromeAction,
                        onTap = toggleChrome,
                        onDetails = { onDetails(item) },
                        onDismissDrag = handleDismiss,
                        onDragFraction = updateDragFraction,
                    )
                } else {
                    ViewerPhoto(
                        item = item,
                        selected = selected,
                        chromeAction = chromeAction,
                        thumbnail = initialThumbnail.takeIf { page == initialIndex },
                        onTap = toggleChrome,
                        onTransform = { slideshow = false },
                        onDetails = { onDetails(item) },
                        onDismissDrag = handleDismiss,
                        onDragFraction = updateDragFraction,
                    )
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(GalleryMotion.effects()),
                exit = fadeOut(GalleryMotion.effects()),
            ) {
                ViewerHeader(
                    item = currentItem,
                    onDismiss = onDismiss,
                    frame = mediaFrame,
                    slideshow = slideshow,
                    onSlideshow = if (onEdit != null && hasSlideshow && !currentItem.isVideo) {
                        { slideshow = !slideshow }
                    } else null,
                )
            }

            AnimatedVisibility(
                visible = chromeVisible,
                modifier = Modifier.align(if (wideVideo) Alignment.BottomEnd else Alignment.BottomCenter),
                enter = fadeIn(GalleryMotion.effects()),
                exit = fadeOut(GalleryMotion.effects()),
            ) {
                Column(
                    Modifier
                        .then(if (wideVideo) Modifier.width(240.dp) else Modifier)
                        .navigationBarsPadding()
                        .padding(bottom = GallerySpacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(GallerySpacing.xs),
                ) {
                    if (hasFilmstrip) {
                        PhotoFilmstrip(items, pageIndex) { index ->
                            slideshow = false
                            scope.launch { pager.animateScrollToPage(index, animationSpec = GalleryMotion.spatial()) }
                        }
                    }
                    val tint = GalleryTheme.colors.viewerGlassTint
                    Row(
                        Modifier
                            .widthIn(max = GallerySizes.viewerBarMaxWidth)
                            .fillMaxWidth()
                            .padding(horizontal = GallerySpacing.lg),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val shareIcon = if (onRestore == null) GalleryIcons.Share else GalleryIcons.Restore
                        val shareLabel = stringResource(if (onRestore == null) R.string.share_selection else R.string.restore_media)
                        GalleryIconButton(
                            shareIcon,
                            shareLabel,
                            { if (onRestore == null) onShare(currentItem) else onRestore(currentItem) },
                            Modifier.sampledGlass(CircleShape, tint, mediaFrame),
                        )
                        val editPhoto = onEdit?.takeUnless { currentItem.isVideo }
                        if (onToggleFavorite != null || onTrash != null || editPhoto != null) {
                            Row(
                                Modifier
                                    .sampledGlass(CircleShape, tint, mediaFrame)
                                    .padding(horizontal = GallerySpacing.xs),
                            ) {
                                if (editPhoto != null) {
                                    GalleryIconButton(
                                        GalleryIcons.Edit,
                                        stringResource(R.string.photo_edit),
                                        {
                                            slideshow = false
                                            editPhoto(currentItem)
                                        },
                                    )
                                }
                                if (onToggleFavorite != null) {
                                    GalleryIconButton(
                                        if (isFavorite) GalleryIcons.Favorite else GalleryIcons.FavoriteBorder,
                                        stringResource(
                                            if (isFavorite) R.string.viewer_remove_favorite else R.string.viewer_add_favorite,
                                        ),
                                        {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleFavorite()
                                        },
                                        Modifier.semantics { selected = isFavorite },
                                        tint = if (isFavorite) GalleryTheme.colors.primary else GalleryTheme.colors.onSurface,
                                    )
                                }
                                if (onRestore == null && onTrash != null) {
                                    GalleryIconButton(
                                        GalleryIcons.DeleteOutline,
                                        stringResource(R.string.viewer_trash),
                                        { onTrash(currentItem) },
                                    )
                                }
                            }
                        }
                        GalleryIconButton(
                            GalleryIcons.Info,
                            stringResource(R.string.selection_details),
                            { onDetails(currentItem) },
                            Modifier.sampledGlass(CircleShape, tint, mediaFrame),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerHeader(
    item: MediaItem,
    onDismiss: () -> Unit,
    frame: () -> GlassFrame?,
    slideshow: Boolean,
    onSlideshow: (() -> Unit)?,
) {
    val colors = GalleryTheme.colors
    val tint = colors.viewerGlassTint
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(GallerySizes.dock)
            .padding(horizontal = GallerySpacing.md),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GalleryIconButton(
            GalleryIcons.ArrowBack,
            stringResource(R.string.viewer_close),
            onDismiss,
            Modifier.sampledGlass(CircleShape, tint, frame),
            size = GallerySizes.visualButton,
        )
        Column(
            Modifier
                .weight(1f, fill = false)
                .sampledGlass(CircleShape, tint, frame)
                .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.xs),
        ) {
            val timestamp = item.dateMillis
            if (timestamp > 0L) {
                val date = remember(timestamp) { galleryDayLabel(timestamp) }
                val time = remember(timestamp) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(timestamp)) }
                GalleryText(date, style = GalleryTypography.titleSmall)
                GalleryText(time, style = GalleryTypography.labelSmall, color = colors.onSurfaceVariant)
            } else {
                GalleryText(item.displayName, color = colors.onMedia, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onSlideshow != null) {
            GalleryIconButton(
                if (slideshow) GalleryIcons.Pause else GalleryIcons.Slideshow,
                stringResource(if (slideshow) R.string.viewer_slideshow_pause else R.string.viewer_slideshow_start),
                onSlideshow,
                Modifier.sampledGlass(CircleShape, tint, frame).semantics { selected = slideshow },
                size = GallerySizes.visualButton,
            )
        }
    }
}

@Composable
private fun PhotoFilmstrip(
    items: List<MediaItem>,
    page: Int,
    onPage: (Int) -> Unit,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = page)
    val haptics = LocalHapticFeedback.current
    val colors = GalleryTheme.colors
    LaunchedEffect(page) { listState.animateScrollToItem(page) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(52.dp)) {
        val side = ((maxWidth - 48.dp) / 2).coerceAtLeast(0.dp)
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = side),
            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                val shape = GalleryShapes.thumb
                val selected = page == index
                val thumbWidth by animateDpAsState(
                    targetValue = if (selected) 48.dp else 40.dp,
                    animationSpec = GalleryMotion.spatial(),
                    label = "Filmstrip thumb width",
                )
                Box(
                    Modifier
                        .heightIn(min = GallerySizes.touchTarget)
                        .semantics { this.selected = selected }
                        .clickable(role = Role.Button) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPage(index)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = thumbWidth, height = 40.dp)
                            .clip(shape)
                            .then(if (selected) Modifier.border(2.dp, colors.onMedia, shape) else Modifier),
                    ) {
                        AsyncImage(
                            model = rememberMediaImageModel(item, thumbnail = true),
                            onSuccess = galleryImageReady(),
                            contentDescription = item.displayName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                        if (item.isVideo) {
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(colors.mediaScrim),
                                contentAlignment = Alignment.Center,
                            ) {
                                GalleryIcon(
                                    imageVector = GalleryIcons.PlayArrow,
                                    contentDescription = null,
                                    size = 14.dp,
                                    tint = colors.onMedia,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class FrameBounds(val origin: Offset, val size: IntSize)

@Composable
private fun ViewerVideo(
    item: MediaItem,
    active: Boolean,
    actionBackdrop: MutableState<GlassFrame?>?,
    wideVideo: Boolean,
    hasFilmstrip: Boolean,
    showControls: Boolean,
    chromeAction: String,
    onTap: () -> Unit,
    onDetails: () -> Unit,
    onDismissDrag: (Rect?, Float) -> Unit,
    onDragFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    var foreground by remember(owner) {
        mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val playingPage = active && foreground
    var state by remember(item.key) { mutableStateOf(VideoPlaybackState(durationMs = item.durationMs)) }
    var texture by remember { mutableStateOf<TextureView?>(null) }
    var bounds by remember { mutableStateOf(FrameBounds(Offset.Zero, IntSize.Zero)) }
    var aspect by remember(item.key) { mutableFloatStateOf(item.aspectRatio) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var rendered by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    var playbackError by remember(item.key) { mutableStateOf(false) }
    var retryAttempt by remember(item.key) { mutableIntStateOf(0) }

    var dismissY by remember(item.key) { mutableFloatStateOf(0f) }
    var dragX by remember(item.key) { mutableFloatStateOf(0f) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(Size.Zero) }

    val toggleChrome by rememberUpdatedState(onTap)
    val openDetails by rememberUpdatedState(onDetails)
    val dismissWithDrag by rememberUpdatedState(onDismissDrag)
    val reportDragFraction by rememberUpdatedState(onDragFraction)

    val audioAttributes = remember {
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
    }

    val keepVideoScreenOn = playingPage && state.isPlaying && !ended && !playbackError
    DisposableEffect(view, keepVideoScreenOn) {
        if (!keepVideoScreenOn) return@DisposableEffect onDispose {}
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }

    DisposableEffect(item.key, playingPage, retryAttempt) {
        if (!playingPage) return@DisposableEffect onDispose {}
        playbackError = false
        val exo = ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, !state.isMuted)
            .setHandleAudioBecomingNoisy(true)
            .build()
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { rendered = true }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0 && videoSize.width > 0) {
                    aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    exo.playWhenReady = false
                    state = state.onPlaybackEnded()
                    ended = true
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                playbackError = true
                state = state.copy(isPlaying = false)
            }
        }
        exo.addListener(listener)
        exo.setMediaItem(PlayerMediaItem.fromUri(item.contentUri), state.positionMs)
        exo.volume = if (state.isMuted) 0f else 1f
        exo.playWhenReady = state.isPlaying
        exo.prepare()
        player = exo
        onDispose {
            state = state.onPositionChange(exo.currentPosition)
            exo.removeListener(listener)
            exo.release()
            player = null
            rendered = false
        }
    }
    DisposableEffect(player, texture) {
        val exo = player
        val surfaceView = texture
        exo?.setVideoTextureView(surfaceView)
        onDispose { if (exo != null && player === exo) exo.clearVideoTextureView(surfaceView) }
    }
    LaunchedEffect(player, scrubbing) {
        val exo = player ?: return@LaunchedEffect
        while (!scrubbing) {
            if (exo.duration > 0) state = state.onDurationAvailable(exo.duration)
            state = state.onPositionChange(exo.currentPosition)
            delay(250)
        }
    }
    fun togglePlay() {
        if (ended) {
            player?.seekTo(0)
            state = state.onPositionChange(0)
            ended = false
        }
        state = state.togglePlay()
        player?.playWhenReady = state.isPlaying
    }

    val frame = rememberBlurredVideoFrame(
        textureView = texture,
        aspectRatio = aspect,
        enabled = playingPage && rendered && showControls && bounds.size != IntSize.Zero,
        playing = state.isPlaying,
        positionMs = state.positionMs,
    )
    SideEffect {
        actionBackdrop?.value = frame?.let { GlassFrame(it, bounds.origin, bounds.size) }
    }

    val animatedDragY by animateFloatAsState(
        targetValue = dismissY,
        animationSpec = if (dismissY == 0f) GalleryMotion.spatial() else snap(),
        label = "Video drag Y",
    )
    val animatedDragX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = if (dragX == 0f) GalleryMotion.spatial() else snap(),
        label = "Video drag X",
    )
    val dragFraction = (animatedDragY / ViewerZoomState.DISMISS_FADE_DISTANCE).coerceIn(0f, 1f)
    val dismissScale = 1f - 0.18f * dragFraction
    val visualDragY = rubberBand(animatedDragY, ViewerZoomState.DISMISS_THRESHOLD)

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                rootOrigin = it.positionInRoot()
                containerSize = Size(it.size.width.toFloat(), it.size.height.toFloat())
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier
                .graphicsLayer {
                    scaleX = dismissScale
                    scaleY = dismissScale
                    translationX = animatedDragX
                    translationY = visualDragY
                }
                .aspectRatio(aspect.coerceAtLeast(0.1f)),
            contentAlignment = Alignment.Center,
        ) {
            if (playingPage && !playbackError) {
                AndroidView(
                    factory = { ctx -> TextureView(ctx).also { texture = it } },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (rendered) 1f else 0f }
                        .onGloballyPositioned { bounds = FrameBounds(it.positionOnScreen(), it.size) },
                    onRelease = { texture = null },
                )
            }
            if (!rendered || !playingPage || playbackError) {
                AsyncImage(
                    model = rememberMediaImageModel(item),
                    contentDescription = item.displayName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
        }

        if (active && !playbackError) {
            Box(
                Modifier
                    .fillMaxSize()
                    .semantics { onClick(chromeAction) { toggleChrome(); true } }
                    .pointerInput(item.key) {
                        handleVideoVerticalGestures(
                            onDrag = { dx, dy ->
                                dragX = dx
                                dismissY = dy
                                reportDragFraction((dy / ViewerZoomState.DISMISS_FADE_DISTANCE).coerceIn(0f, 1f))
                            },
                            onCrossThreshold = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDismiss = { velocityY ->
                                val currentRect = computeDraggedMediaRect(
                                    containerSize = containerSize,
                                    rootOrigin = rootOrigin,
                                    aspectRatio = aspect,
                                    dragX = dragX,
                                    dismissY = dismissY,
                                )
                                dismissWithDrag(currentRect, velocityY)
                            },
                            onCancel = {
                                dragX = 0f
                                dismissY = 0f
                                reportDragFraction(0f)
                            },
                            onSwipeUp = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                openDetails()
                            },
                        )
                    }
                    .pointerInput(item.key) { detectTapGestures { toggleChrome() } },
            )
        }

        if (playbackError && active) {
            val colors = GalleryTheme.colors
            Column(
                Modifier
                    .sampledGlass(GalleryShapes.panel, colors.viewerGlassTint) { actionBackdrop?.value }
                    .padding(horizontal = GallerySpacing.xl, vertical = GallerySpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
            ) {
                GalleryText(
                    text = stringResource(R.string.viewer_video_error),
                    color = colors.onMedia,
                    style = GalleryTypography.bodyMedium,
                )
                GalleryPillAction(
                    label = stringResource(R.string.viewer_retry),
                    primary = true,
                    onClick = {
                        ended = false
                        state = state.copy(isPlaying = true)
                        retryAttempt++
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showControls && active && !playbackError,
            enter = fadeIn(GalleryMotion.effects()),
            exit = fadeOut(GalleryMotion.effects()),
        ) {
            Box(Modifier.fillMaxSize()) {
                val colors = GalleryTheme.colors
                val tint = colors.viewerGlassTint
                val frameAtDraw = { actionBackdrop?.value }
                val bottomClearance = when {
                    wideVideo -> GallerySpacing.sm
                    hasFilmstrip -> GallerySizes.touchTarget + 56.dp + GallerySpacing.md
                    else -> GallerySizes.touchTarget + GallerySpacing.md
                }
                Row(
                    Modifier
                        .align(if (wideVideo) Alignment.BottomStart else Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .then(if (wideVideo) Modifier.padding(end = 240.dp) else Modifier)
                        .padding(horizontal = GallerySpacing.lg)
                        .padding(bottom = bottomClearance)
                        .widthIn(max = GallerySizes.viewerBarMaxWidth)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val playIcon = if (ended) {
                        GalleryIcons.Replay
                    } else if (state.isPlaying) {
                        GalleryIcons.Pause
                    } else {
                        GalleryIcons.PlayArrow
                    }
                    val playLabel = if (ended) {
                        R.string.viewer_replay
                    } else if (state.isPlaying) {
                        R.string.viewer_pause
                    } else {
                        R.string.viewer_play
                    }
                    GalleryIconButton(
                        playIcon,
                        stringResource(playLabel),
                        ::togglePlay,
                        Modifier.sampledGlass(CircleShape, tint, frameAtDraw),
                    )
                    Row(
                        Modifier
                            .weight(1f)
                            .sampledGlass(CircleShape, tint, frameAtDraw)
                            .padding(horizontal = GallerySpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GalleryText(
                            text = formatDuration(state.positionMs),
                            color = colors.onMedia,
                            style = GalleryTypography.labelSmall.tabular(),
                        )
                        GallerySlider(
                            value = if (state.durationMs > 0) {
                                (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                            } else 0f,
                            onValueChange = { fraction ->
                                scrubbing = true
                                ended = false
                                state = state.onPositionChange((fraction * state.durationMs).toLong())
                            },
                            modifier = Modifier.weight(1f),
                            enabled = state.durationMs > 0,
                            contentDescription = stringResource(R.string.viewer_seek),
                            onMedia = true,
                            onValueChangeFinished = {
                                player?.seekTo(state.positionMs)
                                scrubbing = false
                            },
                        )
                        GalleryText(
                            text = if (state.durationMs > 0) formatDuration(state.durationMs) else item.durationLabel,
                            color = colors.onMedia,
                            style = GalleryTypography.labelSmall.tabular(),
                        )
                    }
                    GalleryIconButton(
                        if (state.isMuted) GalleryIcons.VolumeOff else GalleryIcons.VolumeUp,
                        stringResource(if (state.isMuted) R.string.viewer_unmute else R.string.viewer_mute),
                        {
                            state = state.toggleMute()
                            player?.let { exo ->
                                exo.volume = if (state.isMuted) 0f else 1f
                                exo.setAudioAttributes(audioAttributes, !state.isMuted)
                            }
                        },
                        Modifier.sampledGlass(CircleShape, tint, frameAtDraw),
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerPhoto(
    item: MediaItem,
    selected: Boolean,
    chromeAction: String,
    thumbnail: MemoryCache.Key?,
    onTap: () -> Unit,
    onTransform: () -> Unit,
    onDetails: () -> Unit,
    onDismissDrag: (Rect?, Float) -> Unit,
    onDragFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var zoom by remember(item.key) { mutableStateOf(ViewerZoomState()) }
    var dragX by remember(item.key) { mutableFloatStateOf(0f) }
    var decodedAspect by remember(item.key) { mutableFloatStateOf(item.aspectRatio) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(Size.Zero) }
    val backdrop = LocalGalleryGlass.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var zoomAnimJob by remember(item.key) { mutableStateOf<Job?>(null) }

    val toggleChrome by rememberUpdatedState(onTap)
    val transform by rememberUpdatedState(onTransform)
    val openDetails by rememberUpdatedState(onDetails)
    val dismissWithDrag by rememberUpdatedState(onDismissDrag)
    val reportDragFraction by rememberUpdatedState(onDragFraction)

    LaunchedEffect(selected) {
        if (!selected) {
            zoomAnimJob?.cancel()
            zoom = ViewerZoomState()
            dragX = 0f
        }
    }

    val dragY by animateFloatAsState(
        targetValue = zoom.dismissY,
        animationSpec = if (zoom.dismissY == 0f) GalleryMotion.spatial() else snap(),
        label = "Photo drag Y",
    )
    val animatedDragX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = if (dragX == 0f) GalleryMotion.spatial() else snap(),
        label = "Photo drag X",
    )
    val dragFraction = (dragY / ViewerZoomState.DISMISS_FADE_DISTANCE).coerceIn(0f, 1f)
    val dismissScale = 1f - 0.18f * dragFraction
    val visualDragY = rubberBand(dragY, ViewerZoomState.DISMISS_THRESHOLD)
    val onImageReady = galleryImageReady()

    Box(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .onGloballyPositioned {
                rootOrigin = it.positionInRoot()
                containerSize = Size(it.size.width.toFloat(), it.size.height.toFloat())
            }
            .semantics { onClick(chromeAction) { toggleChrome(); true } }
            .pointerInput(item.key) {
                fun bounded(value: ViewerZoomState) = value.boundPan(size.width, size.height, decodedAspect)
                handlePhotoGestures(
                    zoom = { zoom },
                    onGestureStart = { zoomAnimJob?.cancel() },
                    onZoomChange = { next, horizontalDrag ->
                        transform()
                        zoom = bounded(next)
                        dragX = horizontalDrag
                        reportDragFraction((zoom.dismissY / ViewerZoomState.DISMISS_FADE_DISTANCE).coerceIn(0f, 1f))
                    },
                    onCrossThreshold = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onDismiss = { velocityY ->
                        val currentRect = computeDraggedMediaRect(
                            containerSize = containerSize,
                            rootOrigin = rootOrigin,
                            aspectRatio = decodedAspect,
                            dragX = dragX,
                            dismissY = zoom.dismissY,
                        )
                        dismissWithDrag(currentRect, velocityY)
                    },
                    onSwipeUp = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        openDetails()
                    },
                )
            }
            .pointerInput(item.key) {
                detectTapGestures(
                    onTap = { toggleChrome() },
                    onDoubleTap = { tap ->
                        transform()
                        zoomAnimJob?.cancel()
                        val start = zoom.copy(dismissY = 0f)
                        val toggled = start.toggleDoubleTap()
                        val delta = Offset(size.width / 2f, size.height / 2f) - tap
                        val target = if (toggled.scale > ViewerZoomState.MIN_SCALE) {
                            toggled.panBy(delta.x * (toggled.scale - 1f), delta.y * (toggled.scale - 1f))
                                .boundPan(size.width, size.height, decodedAspect)
                        } else {
                            toggled
                        }
                        zoomAnimJob = scope.launch {
                            val anim = Animatable(0f)
                            anim.animateTo(1f, GalleryMotion.spatial()) {
                                val f = value
                                zoom = ViewerZoomState(
                                    scale = start.scale + (target.scale - start.scale) * f,
                                    offsetX = start.offsetX + (target.offsetX - start.offsetX) * f,
                                    offsetY = start.offsetY + (target.offsetY - start.offsetY) * f,
                                )
                            }
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = rememberMediaImageModel(item, placeholder = thumbnail),
            contentDescription = item.displayName,
            onSuccess = { success ->
                val intrinsic = success.painter.intrinsicSize
                if (intrinsic.width > 0f && intrinsic.height > 0f &&
                    intrinsic.width.isFinite() && intrinsic.height.isFinite()
                ) {
                    decodedAspect = intrinsic.width / intrinsic.height
                }
                onImageReady?.invoke(success)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom.scale * dismissScale
                    scaleY = zoom.scale * dismissScale
                    translationX = zoom.offsetX + animatedDragX
                    translationY = zoom.offsetY + visualDragY
                    backdrop?.invalidate()
                },
            contentScale = ContentScale.Fit,
        )
    }
}

private fun rubberBand(value: Float, limit: Float): Float {
    if (value <= limit) return value
    return limit + (value - limit) * 0.45f
}

private fun computeDraggedMediaRect(
    containerSize: Size,
    rootOrigin: Offset,
    aspectRatio: Float,
    dragX: Float,
    dismissY: Float,
): Rect? {
    if (containerSize.width <= 0f || containerSize.height <= 0f) return null
    val fitted = computeFittedRect(containerSize, aspectRatio)
    val dragFraction = (dismissY / ViewerZoomState.DISMISS_FADE_DISTANCE).coerceIn(0f, 1f)
    val scale = 1f - 0.18f * dragFraction
    val visualY = rubberBand(dismissY, ViewerZoomState.DISMISS_THRESHOLD)
    val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
    return Rect(
        left = center.x + (fitted.left - center.x) * scale + dragX,
        top = center.y + (fitted.top - center.y) * scale + visualY,
        right = center.x + (fitted.right - center.x) * scale + dragX,
        bottom = center.y + (fitted.bottom - center.y) * scale + visualY,
    ).translate(rootOrigin)
}

private suspend fun PointerInputScope.handlePhotoGestures(
    zoom: () -> ViewerZoomState,
    onGestureStart: () -> Unit,
    onZoomChange: (ViewerZoomState, Float) -> Unit,
    onCrossThreshold: () -> Unit,
    onDismiss: (Float) -> Unit,
    onSwipeUp: () -> Unit,
) {
    val swipeUpThreshold = 72.dp.toPx()
    val flingMinDrag = 48.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var claimed = false
        var dismissing = false
        var swipingUp = false
        var pinched = false
        var crossedThreshold = false
        var horizontalDrag = 0f
        var upwardTravel = 0f
        val velocityTracker = VelocityTracker()
        velocityTracker.addPosition(down.uptimeMillis, down.position)

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val active = event.changes.filter { it.pressed }
            if (active.isEmpty()) break
            val current = zoom()
            if (active.size >= 2) {
                if (!pinched) onGestureStart()
                pinched = true
                claimed = true
                dismissing = false
                swipingUp = false
                horizontalDrag = 0f
                val previous = event.calculateCentroid(useCurrent = false)
                if (previous != Offset.Unspecified) {
                    val next = current.zoomBy(event.calculateZoom()).copy(dismissY = 0f)
                    val factor = next.scale / current.scale
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val previousOffset = Offset(current.offsetX, current.offsetY)
                    val offset = previousOffset * factor + (previous - center) * (1f - factor) + event.calculatePan()
                    onZoomChange(next.copy(offsetX = offset.x, offsetY = offset.y), 0f)
                }
            } else {
                val change = active.first()
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                val travel = change.position - down.position
                if (!claimed && travel.getDistance() >= viewConfiguration.touchSlop) {
                    if (current.scale == ViewerZoomState.MIN_SCALE && abs(travel.y) > abs(travel.x)) {
                        if (travel.y > 0f) {
                            dismissing = true
                        } else {
                            swipingUp = true
                        }
                    }
                    claimed = dismissing || swipingUp || current.scale > ViewerZoomState.MIN_SCALE
                    if (claimed) onGestureStart() else break
                }
                if (claimed) {
                    val delta = change.positionChange()
                    when {
                        dismissing -> {
                            horizontalDrag += delta.x * 0.35f
                            val next = current.panBy(delta.x, delta.y)
                            val nowPast = next.dismissY >= ViewerZoomState.DISMISS_THRESHOLD
                            if (nowPast && !crossedThreshold) onCrossThreshold()
                            crossedThreshold = nowPast
                            onZoomChange(next, horizontalDrag)
                        }
                        swipingUp -> {
                            upwardTravel = (down.position.y - change.position.y).coerceAtLeast(0f)
                        }
                        current.scale > ViewerZoomState.MIN_SCALE -> {
                            onZoomChange(current.panBy(delta.x, delta.y), 0f)
                        }
                    }
                }
            }
            if (claimed) event.changes.forEach { it.consume() }
        }

        val velocityY = velocityTracker.calculateVelocity().y
        when {
            !pinched && dismissing && (
                zoom().dismissY >= ViewerZoomState.DISMISS_THRESHOLD ||
                    (velocityY > 1_400f && zoom().dismissY >= flingMinDrag)
                ) -> onDismiss(velocityY)
            !pinched && swipingUp && (
                upwardTravel >= swipeUpThreshold ||
                    (velocityY < -1_000f && upwardTravel >= 32.dp.toPx())
                ) -> onSwipeUp()
            zoom().dismissY != 0f || horizontalDrag != 0f -> {
                onZoomChange(zoom().copy(dismissY = 0f), 0f)
            }
        }
    }
}

private suspend fun PointerInputScope.handleVideoVerticalGestures(
    onDrag: (Float, Float) -> Unit,
    onCrossThreshold: () -> Unit,
    onDismiss: (Float) -> Unit,
    onCancel: () -> Unit,
    onSwipeUp: () -> Unit,
) {
    val swipeUpThreshold = 72.dp.toPx()
    val flingMinDrag = 48.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var dismissing = false
        var swipingUp = false
        var crossedThreshold = false
        var dragX = 0f
        var dismissY = 0f
        var upwardTravel = 0f
        val velocityTracker = VelocityTracker()
        velocityTracker.addPosition(down.uptimeMillis, down.position)

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val active = event.changes.filter { it.pressed }
            if (active.isEmpty()) break
            if (active.size >= 2) {
                dismissing = false
                swipingUp = false
                break
            }
            val change = active.first()
            velocityTracker.addPosition(change.uptimeMillis, change.position)
            val travel = change.position - down.position
            if (!dismissing && !swipingUp && travel.getDistance() >= viewConfiguration.touchSlop) {
                if (abs(travel.y) > abs(travel.x)) {
                    if (travel.y > 0f) dismissing = true else swipingUp = true
                } else {
                    break
                }
            }
            if (dismissing) {
                val delta = change.positionChange()
                dragX += delta.x * 0.35f
                dismissY = (dismissY + delta.y).coerceAtLeast(0f)
                val nowPast = dismissY >= ViewerZoomState.DISMISS_THRESHOLD
                if (nowPast && !crossedThreshold) onCrossThreshold()
                crossedThreshold = nowPast
                onDrag(dragX, dismissY)
                event.changes.forEach { it.consume() }
            } else if (swipingUp) {
                upwardTravel = (down.position.y - change.position.y).coerceAtLeast(0f)
                event.changes.forEach { it.consume() }
            }
        }

        val velocityY = velocityTracker.calculateVelocity().y
        when {
            dismissing && (
                dismissY >= ViewerZoomState.DISMISS_THRESHOLD ||
                    (velocityY > 1_400f && dismissY >= flingMinDrag)
                ) -> onDismiss(velocityY)
            swipingUp && (
                upwardTravel >= swipeUpThreshold ||
                    (velocityY < -1_000f && upwardTravel >= 32.dp.toPx())
                ) -> onSwipeUp()
            dismissY != 0f || dragX != 0f -> onCancel()
        }
    }
}
