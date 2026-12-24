package rs.rajofearth.galery.ui

import android.text.format.DateFormat
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.data.MediaLayout
import rs.rajofearth.galery.data.MediaSortField
import rs.rajofearth.galery.ui.design.GalleryBadge
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryMotion
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.theme.GalleryIcon
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private const val FAST_SCRUBBER_MIN_ITEMS = 24
private const val FAST_SCRUBBER_HIDE_DELAY_MS = 1_200L

internal sealed interface PhotoGridEntry {
    val key: String

    data class Photo(val item: MediaItem) : PhotoGridEntry {
        override val key get() = item.key
    }

    data class Day(val day: Long, val timestamp: Long) : PhotoGridEntry {
        override val key get() = "day-$day"
    }
}

private fun photoGridEntries(items: List<MediaItem>, dated: Boolean): List<PhotoGridEntry> = buildList {
    val zone = TimeZone.getDefault()
    var previousDay: Long? = null
    for (item in items) {
        if (dated) {
            val time = item.dateMillis
            val day = if (time > 0L) Math.floorDiv(time + zone.getOffset(time), 86_400_000L) else Long.MIN_VALUE
            if (day != previousDay) {
                add(PhotoGridEntry.Day(day, time))
                previousDay = day
            }
        }
        add(PhotoGridEntry.Photo(item))
    }
}

internal class MediaTileContent(
    internal val items: List<MediaItem>,
    val layout: MediaLayout,
    dated: Boolean,
) {
    val grid = if (layout == MediaLayout.Grid) photoGridEntries(items, dated) else emptyList()
    val rows = if (layout == MediaLayout.Mosaic) MosaicLayout.rows(items) else emptyList()
}

internal class MediaTilesState internal constructor(
    internal val listState: LazyListState,
    internal val gridState: LazyGridState,
    private val content: MediaTileContent,
    internal val targets: MediaTileTargets = MediaTileTargets(),
    internal val thumbnailKeys: MutableMap<String, MemoryCache.Key> = mutableMapOf(),
) {
    val layout get() = content.layout
    internal val items get() = content.items
    internal val grid get() = content.grid
    internal val rows get() = content.rows
    internal val visiblePhotoKeys: Sequence<String>
        get() = if (layout == MediaLayout.Grid) {
            gridState.layoutInfo.visibleItemsInfo.asSequence()
                .mapNotNull { (grid.getOrNull(it.index) as? PhotoGridEntry.Photo)?.key }
        } else {
            listState.layoutInfo.visibleItemsInfo.asSequence()
                .flatMap { rows.getOrNull(it.index).orEmpty().asSequence() }.map { it.item.key }
        }

    fun boundsInRoot(key: String): Rect? = targets.boundsInRoot(key)

    fun thumbnailKey(key: String): MemoryCache.Key? = thumbnailKeys[key]

    fun resetScroll() {
        listState.requestScrollToItem(0)
        gridState.requestScrollToItem(0)
    }

    fun jumpToDate(key: String) {
        when (layout) {
            MediaLayout.Grid -> {
                val index = grid.indexOfFirst { it.key == key }
                if (index >= 0) {
                    val target = if (grid.getOrNull(index - 1) is PhotoGridEntry.Day) index - 1 else index
                    gridState.requestScrollToItem(target)
                }
            }
            MediaLayout.Mosaic -> {
                val index = rows.indexOfFirst { row -> row.any { it.item.key == key } }
                if (index >= 0) listState.requestScrollToItem(index)
            }
        }
    }

    suspend fun reveal(key: String): Boolean {
        val viewport = targets.viewport?.takeIf { it.isAttached }
        val tileBounds = targets.boundsInRoot(key)
        if (viewport != null && tileBounds != null) {
            val viewportRect = viewport.boundsInRoot()
            if (viewportRect.contains(tileBounds.center)) return false
        }
        val viewportHeight = viewport?.size?.height ?: 0
        val scrollOffset = -(viewportHeight / 3)
        return when (layout) {
            MediaLayout.Grid -> {
                val index = grid.indexOfFirst { it.key == key }
                if (index < 0) return false
                gridState.scrollToItem(index, scrollOffset)
                true
            }
            MediaLayout.Mosaic -> {
                val index = rows.indexOfFirst { row -> row.any { it.item.key == key } }
                if (index < 0) return false
                listState.scrollToItem(index, scrollOffset)
                true
            }
        }
    }

    internal fun populateGrid(
        scope: androidx.compose.foundation.lazy.grid.LazyGridScope,
        targets: MediaTileTargets,
        onThumbnailReady: ((String) -> Unit)?,
        selectedKeys: Set<String>,
        onOpen: (MediaItem, MemoryCache.Key?) -> Unit,
        onSelect: (MediaItem) -> Unit,
        hiddenKey: String? = null,
    ) = with(scope) {
        items(
            grid,
            key = { it.key },
            span = { GridItemSpan(if (it is PhotoGridEntry.Day) maxLineSpan else 1) },
            contentType = { if (it is PhotoGridEntry.Day) "date" else "media" },
        ) { entry ->
            when (entry) {
                is PhotoGridEntry.Photo -> MediaTile(
                    targets = targets,
                    thumbnailKeys = thumbnailKeys,
                    item = entry.item,
                    selectedKeys = selectedKeys,
                    onOpen = onOpen,
                    onSelect = onSelect,
                    modifier = Modifier.aspectRatio(1f),
                    onThumbnailReady = onThumbnailReady,
                    hidden = entry.item.key == hiddenKey,
                )
                is PhotoGridEntry.Day -> {
                    val text = if (entry.timestamp > 0L) {
                        remember(entry.timestamp) { galleryDayLabel(entry.timestamp) }
                    } else {
                        stringResource(R.string.photo_date_unknown)
                    }
                    GalleryText(
                        text = text,
                        style = GalleryTypography.labelLarge,
                        modifier = Modifier.padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.md),
                    )
                }
            }
        }
    }
}

@Composable
internal fun rememberMediaTilesState(content: MediaTileContent): MediaTilesState {
    val list = rememberLazyListState()
    val grid = rememberLazyGridState()
    val targets = remember { MediaTileTargets() }
    val thumbnailKeys = remember { mutableMapOf<String, MemoryCache.Key>() }
    return remember(content, list, grid, targets, thumbnailKeys) {
        MediaTilesState(list, grid, content, targets, thumbnailKeys)
    }
}

@Composable
internal fun MediaTiles(
    state: MediaTilesState,
    mediaKeys: () -> List<String>,
    onRangeSelectionChange: (Set<String>) -> Unit,
    selectedKeys: Set<String>,
    onOpen: (MediaItem, MemoryCache.Key?) -> Unit,
    onSelect: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reportStartup: Boolean = false,
    hiddenKey: String? = null,
    sortField: MediaSortField = MediaSortField.Date,
) {
    val layout = state.layout
    val arrival = remember { Animatable(1f) }
    var previousLayout by remember { mutableStateOf(layout) }
    LaunchedEffect(layout) {
        if (layout != previousLayout) {
            previousLayout = layout
            arrival.snapTo(0f)
            arrival.animateTo(1f, GalleryMotion.effects())
        }
    }
    val targets = state.targets
    val ready = remember { mutableStateMapOf<String, Unit>() }
    var reported by remember { mutableStateOf(false) }
    if (reportStartup && !reported) {
        ReportDrawnWhen {
            val keys = state.visiblePhotoKeys.iterator()
            (keys.hasNext() && keys.asSequence().all(ready::containsKey)).also {
                if (it) reported = true
            }
        }
    }
    val onThumbnailReady: ((String) -> Unit)? = if (reportStartup && !reported) {
        remember(ready) { { key -> ready[key] = Unit } }
    } else null
    val rangeGesture = mediaRangeGesture(state, targets, mediaKeys, selectedKeys, onRangeSelectionChange, contentPadding)
    val animatedModifier = Modifier.fillMaxSize().graphicsLayer {
        scaleX = 0.97f + 0.03f * arrival.value
        scaleY = scaleX
    }
    val tileGap = GallerySpacing.tileGap

    Box(modifier) {
        if (layout == MediaLayout.Grid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(72.dp),
                contentPadding = contentPadding,
                state = state.gridState,
                modifier = animatedModifier.then(rangeGesture),
                horizontalArrangement = Arrangement.spacedBy(tileGap),
                verticalArrangement = Arrangement.spacedBy(tileGap),
            ) {
                state.populateGrid(this, targets, onThumbnailReady, selectedKeys, onOpen, onSelect, hiddenKey)
            }
        } else {
            BoxWithConstraints(animatedModifier) {
                val availableWidth = maxWidth
                LazyColumn(
                    modifier = Modifier.fillMaxSize().then(rangeGesture),
                    state = state.listState,
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(tileGap),
                ) {
                    items(state.rows, key = { it.first().item.key }) { row ->
                        val width = (availableWidth - tileGap * (row.size - 1)).coerceAtLeast(0.dp)
                        val ratio = row.sumOf { it.clampedAspect.toDouble() }.toFloat().coerceAtLeast(0.1f)
                        val rowHeight = (width / ratio).coerceAtMost(availableWidth)
                        Row(
                            modifier = Modifier.fillMaxWidth().height(rowHeight),
                            horizontalArrangement = Arrangement.spacedBy(tileGap),
                        ) {
                            row.forEach { tile ->
                                key(tile.item.key) {
                                    MediaTile(
                                        targets = targets,
                                        thumbnailKeys = state.thumbnailKeys,
                                        item = tile.item,
                                        selectedKeys = selectedKeys,
                                        onOpen = onOpen,
                                        onSelect = onSelect,
                                        modifier = Modifier.weight(tile.clampedAspect).fillMaxSize(),
                                        onThumbnailReady = onThumbnailReady,
                                        hidden = tile.item.key == hiddenKey,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.items.size > FAST_SCRUBBER_MIN_ITEMS) {
            MediaFastScrubber(
                state = state,
                sortField = sortField,
                contentPadding = contentPadding,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
private fun MediaFastScrubber(
    state: MediaTilesState,
    sortField: MediaSortField,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val unknownDate = stringResource(R.string.photo_date_unknown)
    val locale = LocalLocale.current.platformLocale
    val monthYearFormatter = remember(locale) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "yMMM"), locale)
    }

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val isScrolling by remember(state) {
        derivedStateOf {
            if (state.layout == MediaLayout.Grid) {
                state.gridState.isScrollInProgress
            } else {
                state.listState.isScrollInProgress
            }
        }
    }

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(isScrolling, dragging) {
        if (isScrolling || dragging) {
            visible = true
        } else {
            delay(FAST_SCRUBBER_HIDE_DELAY_MS)
            visible = false
        }
    }

    val scrollFraction by remember(state) {
        derivedStateOf {
            if (state.layout == MediaLayout.Grid) {
                val total = state.grid.size
                val visibleCount = state.gridState.layoutInfo.visibleItemsInfo.size
                val maxIndex = (total - visibleCount).coerceAtLeast(1)
                (state.gridState.firstVisibleItemIndex.toFloat() / maxIndex).coerceIn(0f, 1f)
            } else {
                val total = state.rows.size
                val visibleCount = state.listState.layoutInfo.visibleItemsInfo.size
                val maxIndex = (total - visibleCount).coerceAtLeast(1)
                (state.listState.firstVisibleItemIndex.toFloat() / maxIndex).coerceIn(0f, 1f)
            }
        }
    }

    val activeFraction = if (dragging) dragFraction else scrollFraction

    val currentItem by remember(state) {
        derivedStateOf {
            if (state.layout == MediaLayout.Grid) {
                val start = state.gridState.firstVisibleItemIndex
                val forward = (start until state.grid.size)
                    .firstNotNullOfOrNull { (state.grid.getOrNull(it) as? PhotoGridEntry.Photo)?.item }
                forward ?: (start downTo 0)
                    .firstNotNullOfOrNull { (state.grid.getOrNull(it) as? PhotoGridEntry.Photo)?.item }
            } else {
                val start = state.listState.firstVisibleItemIndex
                state.rows.getOrNull(start)?.firstOrNull()?.item
            }
        }
    }

    val label = remember(currentItem?.key, sortField, unknownDate, monthYearFormatter) {
        val item = currentItem ?: return@remember ""
        scrubberLabel(item, sortField, monthYearFormatter, unknownDate)
    }

    var lastHapticLabel by remember { mutableStateOf("") }
    LaunchedEffect(dragging, label) {
        if (dragging && label.isNotEmpty() && label != lastHapticLabel) {
            lastHapticLabel = label
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (!dragging) {
            lastHapticLabel = ""
        }
    }

    val scrubberAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = GalleryMotion.effects(),
        label = "Scrubber visibility",
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (dragging) 8.dp else 4.dp,
        animationSpec = GalleryMotion.spatial(),
        label = "Scrubber thumb width",
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (dragging) 52.dp else 44.dp,
        animationSpec = GalleryMotion.spatial(),
        label = "Scrubber thumb height",
    )

    if (scrubberAlpha <= 0.01f && !visible && !dragging) return

    val topPad = contentPadding.calculateTopPadding() + GallerySpacing.sm
    val bottomPad = contentPadding.calculateBottomPadding() + GallerySpacing.sm
    val colors = GalleryTheme.colors

    BoxWithConstraints(
        modifier
            .fillMaxHeight()
            .padding(top = topPad, bottom = bottomPad)
            .graphicsLayer { alpha = scrubberAlpha },
    ) {
        val trackHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val thumbHeightPx = with(density) { thumbHeight.toPx() }
        val usableTrackPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val thumbOffsetY = (activeFraction * usableTrackPx).roundToInt()

        fun scrubTo(yPx: Float) {
            val fraction = ((yPx - thumbHeightPx / 2f) / usableTrackPx).coerceIn(0f, 1f)
            dragFraction = fraction
            if (state.layout == MediaLayout.Grid) {
                val total = state.grid.size
                if (total > 0) {
                    val visibleCount = state.gridState.layoutInfo.visibleItemsInfo.size
                    val maxIndex = (total - visibleCount).coerceAtLeast(0)
                    val targetIndex = (fraction * maxIndex).roundToInt().coerceIn(0, total - 1)
                    scope.launch { state.gridState.scrollToItem(targetIndex) }
                }
            } else {
                val total = state.rows.size
                if (total > 0) {
                    val visibleCount = state.listState.layoutInfo.visibleItemsInfo.size
                    val maxIndex = (total - visibleCount).coerceAtLeast(0)
                    val targetIndex = (fraction * maxIndex).roundToInt().coerceIn(0, total - 1)
                    scope.launch { state.listState.scrollToItem(targetIndex) }
                }
            }
        }

        AnimatedVisibility(
            visible = dragging && label.isNotEmpty(),
            enter = fadeIn(GalleryMotion.effects()),
            exit = fadeOut(GalleryMotion.effects()),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, thumbOffsetY) }
                .padding(end = 36.dp),
        ) {
            Box(
                Modifier
                    .galleryPill(GalleryShapes.pill)
                    .padding(horizontal = GallerySpacing.md, vertical = GallerySpacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                GalleryText(
                    text = label,
                    color = colors.onSurface,
                    style = GalleryTypography.labelLarge,
                    maxLines = 1,
                )
            }
        }

        Box(
            Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .width(GallerySizes.touchTarget)
                .pointerInput(state, usableTrackPx, thumbHeightPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val thumbCenter = activeFraction * usableTrackPx + thumbHeightPx / 2f
                        val hitMargin = 40.dp.toPx()
                        if (kotlin.math.abs(down.position.y - thumbCenter) > hitMargin && !dragging) {
                            return@awaitEachGesture
                        }
                        down.consume()
                        dragging = true
                        scrubTo(down.position.y)
                        try {
                            do {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.pressed) {
                                    scrubTo(change.position.y)
                                    change.consume()
                                }
                            } while (change.pressed)
                        } finally {
                            dragging = false
                        }
                    }
                },
        ) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, thumbOffsetY) }
                    .padding(end = GallerySpacing.xs)
                    .size(width = thumbWidth, height = thumbHeight)
                    .clip(GalleryShapes.pill)
                    .background(if (dragging) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.72f)),
            )
        }
    }
}

private fun scrubberLabel(
    item: MediaItem,
    sortField: MediaSortField,
    monthYearFormatter: SimpleDateFormat,
    unknownDate: String,
): String = when (sortField) {
    MediaSortField.Date -> if (item.dateMillis > 0L) monthYearFormatter.format(Date(item.dateMillis)) else unknownDate
    MediaSortField.Name -> item.displayName.trimStart().firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() }?.toString() ?: "#"
    MediaSortField.Size -> when {
        item.sizeBytes < 0L -> "—"
        item.sizeBytes < 1_000_000L -> "< 1 MB"
        item.sizeBytes < 10_000_000L -> "1–10 MB"
        item.sizeBytes < 100_000_000L -> "10–100 MB"
        else -> "> 100 MB"
    }
}

@Composable
private fun MediaTile(
    targets: MediaTileTargets,
    thumbnailKeys: MutableMap<String, MemoryCache.Key>,
    item: MediaItem,
    selectedKeys: Set<String>,
    onOpen: (MediaItem, MemoryCache.Key?) -> Unit,
    onSelect: (MediaItem) -> Unit,
    modifier: Modifier,
    onThumbnailReady: ((String) -> Unit)?,
    hidden: Boolean = false,
) {
    val isSelected = item.key in selectedKeys
    val thumbnail = remember(item.key) { mutableStateOf(thumbnailKeys[item.key]) }
    val shape = RectangleShape
    val selectionLabel = stringResource(R.string.select_item)
    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .clip(shape)
            .then(if (selectedKeys.isEmpty()) Modifier else Modifier.semantics { selected = isSelected })
            .then(targets.track(item.key))
            .semantics {
                onLongClick(selectionLabel) {
                    if (!isSelected) onSelect(item)
                    true
                }
            }
            .clickable { if (selectedKeys.isEmpty()) onOpen(item, thumbnail.value) else onSelect(item) },
    ) {
        val onImageReady = galleryImageReady()
        AsyncImage(
            model = rememberMediaImageModel(item, thumbnail = true),
            onSuccess = { result ->
                val cacheKey = result.result.memoryCacheKey
                thumbnail.value = cacheKey
                if (cacheKey != null) thumbnailKeys[item.key] = cacheKey
                onImageReady?.invoke(result)
                onThumbnailReady?.invoke(item.key)
            },
            onError = { onThumbnailReady?.invoke(item.key) },
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().background(GalleryTheme.colors.surfaceContainerHigh),
        )
        if (item.isVideo) {
            GalleryBadge(
                text = item.durationLabel,
                modifier = Modifier.align(Alignment.BottomEnd).padding(GallerySpacing.xs),
            )
        }
        if (isSelected) {
            val colors = GalleryTheme.colors
            Box(
                Modifier.matchParentSize()
                    .background(colors.surface.copy(alpha = 0.20f))
                    .border(2.dp, colors.primary, shape),
            )
            Box(
                Modifier.align(Alignment.TopEnd)
                    .padding(GallerySpacing.sm)
                    .size(24.dp)
                    .background(colors.primary, CircleShape)
                    .border(1.5.dp, colors.selectionRing, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                GalleryIcon(
                    imageVector = GalleryIcons.Check,
                    contentDescription = null,
                    size = GallerySizes.iconSmall,
                    tint = colors.onPrimary,
                )
            }
        }
    }
}

internal fun galleryDayLabel(timestamp: Long): String {
    val calendar = Calendar.getInstance()
    val currentYear = calendar.get(Calendar.YEAR)
    calendar.timeInMillis = timestamp
    val locale = Locale.getDefault()
    val fields = if (calendar.get(Calendar.YEAR) == currentYear) "MMMd" else "yMMMd"
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, fields), locale).format(Date(timestamp))
}
