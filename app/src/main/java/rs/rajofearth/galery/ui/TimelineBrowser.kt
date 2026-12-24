package rs.rajofearth.galery.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryMotion
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography
import java.text.SimpleDateFormat
import java.util.Calendar

@Composable
internal fun TimelineBrowser(
    items: List<MediaItem>,
    contentPadding: PaddingValues,
    onJumpToDay: (MediaItem) -> Unit,
    onClose: () -> Unit,
) {
    val backdrop = rememberGlassBackdrop()
    val locale = LocalLocale.current.platformLocale
    val index by produceState(initialValue = TimelineIndex(), items) {
        value = withContext(Dispatchers.Default) { buildTimelineIndex(items) { ensureActive() } }
    }
    var viewingYears by rememberSaveable { mutableStateOf(true) }
    var selectedYear by rememberSaveable { mutableStateOf<Int?>(null) }
    val yearsState = rememberLazyListState()
    val monthsState = rememberLazyListState()
    val months = selectedYear?.let { index.monthsByYear[it] } ?: index.months
    val visiblePeriods = if (viewingYears) index.years else months
    val scrollState = if (viewingYears) yearsState else monthsState
    val layoutDirection = LocalLayoutDirection.current
    val navPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val undated = stringResource(R.string.timeline_undated)
    val monthFormatter = remember(locale) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "yMMMM"), locale)
    }
    val yearFormatter = remember(locale) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "y"), locale)
    }

    fun showMonths(year: Int) {
        selectedYear = year
        monthsState.requestScrollToItem(0)
        viewingYears = false
    }

    Box(Modifier.fillMaxSize()) {
        if (items.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = GallerySpacing.xl),
                contentAlignment = Alignment.Center,
            ) {
                GalleryText(
                    text = stringResource(R.string.timeline_empty),
                    color = GalleryTheme.colors.onSurfaceVariant,
                    style = GalleryTypography.bodyLarge,
                )
            }
        } else {
            AnimatedContent(
                targetState = viewingYears,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = GallerySizes.sheetMaxWidth)
                    .fillMaxSize()
                    .glassBackdropSource(backdrop),
                transitionSpec = { fadeIn(GalleryMotion.effects()) togetherWith fadeOut(GalleryMotion.effects()) },
                label = "Timeline periods",
            ) { years ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = if (years) yearsState else monthsState,
                    verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
                    contentPadding = PaddingValues(
                        start = contentPadding.calculateStartPadding(layoutDirection) + GallerySpacing.lg,
                        top = contentPadding.calculateTopPadding() + GallerySpacing.xs,
                        end = contentPadding.calculateEndPadding(layoutDirection) + GallerySpacing.lg,
                        bottom = maxOf(
                            navPadding + GallerySizes.dock + GallerySpacing.sm * 2,
                            contentPadding.calculateBottomPadding(),
                        ),
                    ),
                ) {
                    items(if (years) index.years else months, key = { it.key }) { period ->
                        val label = remember(period.key, years, locale, undated) {
                            when {
                                period.year == UnknownYear -> undated
                                years -> yearFormatter.format(period.anchor.dateMillis)
                                else -> monthFormatter.format(period.anchor.dateMillis)
                            }
                        }
                        PeriodCover(period, label, years) {
                            if (years && period.year != UnknownYear) showMonths(period.year)
                            else onJumpToDay(period.anchor)
                        }
                    }
                }
            }
        }
        CompositionLocalProvider(LocalGalleryGlass provides backdrop) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GalleryIconButton(
                    GalleryIcons.Close,
                    stringResource(R.string.timeline_close),
                    onClose,
                    Modifier.galleryPill(),
                    size = GallerySizes.dock,
                )
                GalleryTabs(
                    listOf(
                        stringResource(R.string.timeline_years),
                        stringResource(R.string.timeline_months),
                        stringResource(R.string.timeline_days),
                    ),
                    if (viewingYears) 0 else 1,
                    horizontalPadding = GallerySpacing.md,
                    onSelect = { destination ->
                        when (destination) {
                            0 -> viewingYears = true
                            1 -> if (viewingYears) {
                                val year = visiblePeriods.getOrNull(scrollState.firstVisibleItemIndex)?.year
                                if (year == null || year == UnknownYear) {
                                    selectedYear = null
                                    monthsState.requestScrollToItem(0)
                                    viewingYears = false
                                } else showMonths(year)
                            }
                            2 -> {
                                val anchor = visiblePeriods.getOrNull(scrollState.firstVisibleItemIndex)?.anchor
                                    ?: items.firstOrNull()
                                if (anchor != null) onJumpToDay(anchor) else onClose()
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PeriodCover(period: TimelinePeriod, label: String, yearCover: Boolean, onClick: () -> Unit) {
    val colors = GalleryTheme.colors
    val shape = GalleryShapes.cover
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(if (yearCover) 1.10f else 1.55f)
            .clip(shape)
            .background(colors.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        AsyncImage(
            model = rememberMediaImageModel(period.cover, thumbnail = true),
            onSuccess = galleryImageReady(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, colors.mediaScrim)),
                )
                .padding(start = GallerySpacing.lg, end = GallerySpacing.lg, top = 36.dp, bottom = GallerySpacing.lg),
        ) {
            GalleryText(
                text = label,
                color = colors.onMedia,
                style = if (yearCover) GalleryTypography.periodYear else GalleryTypography.periodMonth,
            )
        }
    }
}

private const val UnknownYear = -1

private data class TimelinePeriod(
    val key: Int,
    val year: Int,
    val anchor: MediaItem,
    val cover: MediaItem,
)

private data class TimelineIndex(
    val years: List<TimelinePeriod> = emptyList(),
    val months: List<TimelinePeriod> = emptyList(),
    val monthsByYear: Map<Int, List<TimelinePeriod>> = emptyMap(),
)

private class PeriodItems(initial: MediaItem) {
    var newest: MediaItem = initial
        private set
    private var newestPhoto: MediaItem? = initial.takeUnless { it.isVideo }

    fun add(item: MediaItem) {
        if (item.dateMillis > newest.dateMillis) newest = item
        if (!item.isVideo && item.dateMillis > (newestPhoto?.dateMillis ?: Long.MIN_VALUE)) newestPhoto = item
    }

    fun period(key: Int, year: Int) = TimelinePeriod(key, year, newest, newestPhoto ?: newest)
}

private fun buildTimelineIndex(items: List<MediaItem>, checkActive: () -> Unit): TimelineIndex {
    val calendar = Calendar.getInstance()
    val years = mutableMapOf<Int, PeriodItems>()
    val months = mutableMapOf<Int, PeriodItems>()
    for (item in items) {
        checkActive()
        val timestamp = item.dateMillis
        val year: Int
        val month: Int
        if (timestamp > 0L) {
            calendar.timeInMillis = timestamp
            year = calendar.get(Calendar.YEAR)
            month = year * 12 + calendar.get(Calendar.MONTH)
        } else {
            year = UnknownYear
            month = UnknownYear
        }
        years.getOrPut(year) { PeriodItems(item) }.add(item)
        months.getOrPut(month) { PeriodItems(item) }.add(item)
    }
    val monthPeriods = months.toSortedMap(reverseOrder()).map { (key, period) ->
        period.period(key, if (key == UnknownYear) UnknownYear else key / 12)
    }
    return TimelineIndex(
        years = years.toSortedMap(reverseOrder()).map { (key, period) -> period.period(key, key) },
        months = monthPeriods,
        monthsByYear = monthPeriods.groupBy { it.year },
    )
}
