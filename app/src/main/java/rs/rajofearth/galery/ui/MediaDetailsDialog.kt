package rs.rajofearth.galery.ui

import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.util.Date
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.ui.design.GalleryCard
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography
import rs.rajofearth.galery.ui.theme.tabular

@Composable
internal fun MediaDetailsDialog(
    items: List<MediaItem>,
    favoriteKeys: Set<String>,
    frameAtDraw: () -> GlassFrame?,
    onDismiss: () -> Unit,
) {
    GallerySheet(onDismissRequest = onDismiss, frameAtDraw = frameAtDraw) {
        GalleryText(
            text = stringResource(R.string.media_details_title),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GallerySpacing.lg)
                .semantics { heading() },
            style = GalleryTypography.titleLarge,
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = GallerySpacing.lg, vertical = GallerySpacing.lg),
            verticalArrangement = Arrangement.spacedBy(GallerySpacing.xl),
        ) {
            items(items, key = { it.key }) { item ->
                MediaDetailsFields(item, item.key in favoriteKeys)
            }
        }
    }
}

@Composable
private fun MediaDetailsFields(item: MediaItem, isFavorite: Boolean) {
    val context = LocalContext.current
    val unknown = stringResource(R.string.media_details_unknown)
    val folder = item.relativePath.trimEnd('/').ifBlank {
        item.filePath?.substringBeforeLast('/', missingDelimiterValue = "").orEmpty()
    }
    val dateTaken = item.dateTaken.takeIf { it > 0L }?.let { timestamp ->
        val date = Date(timestamp)
        stringResource(
            R.string.media_details_date_time,
            DateFormat.getDateFormat(context).format(date),
            DateFormat.getTimeFormat(context).format(date),
        )
    }

    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(GallerySpacing.md)) {
            GalleryCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(GallerySpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = rememberMediaImageModel(item, thumbnail = true),
                        contentDescription = null,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(GalleryShapes.thumb),
                        contentScale = ContentScale.Crop,
                    )
                    Column(Modifier.weight(1f)) {
                        GalleryText(item.displayName.ifBlank { unknown }, style = GalleryTypography.titleMedium)
                        if (dateTaken != null) {
                            GalleryText(
                                text = dateTaken,
                                style = GalleryTypography.bodySmall.tabular(),
                                color = GalleryTheme.colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            GalleryCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(GallerySpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
                ) {
                    DetailField(R.string.media_details_folder, folder.ifBlank { unknown })
                    DetailField(R.string.media_details_path, item.filePath?.ifBlank { unknown } ?: unknown)
                    if (dateTaken == null) DetailField(R.string.media_details_date_taken, unknown, tabular = true)
                    DetailField(
                        R.string.media_details_size,
                        if (item.sizeBytes >= 0L) Formatter.formatFileSize(context, item.sizeBytes) else unknown,
                        tabular = true,
                    )
                    DetailField(
                        R.string.media_details_dimensions,
                        if (item.width > 0 && item.height > 0) {
                            stringResource(R.string.media_details_pixel_dimensions, item.width, item.height)
                        } else {
                            unknown
                        },
                        tabular = true,
                    )
                    DetailField(R.string.media_details_mime_type, item.mimeType?.ifBlank { unknown } ?: unknown)
                    DetailField(
                        R.string.media_details_favorite,
                        stringResource(if (isFavorite) R.string.media_details_yes else R.string.media_details_no),
                    )
                    if (item.isVideo) {
                        DetailField(
                            R.string.media_details_duration,
                            if (item.durationMs > 0L) item.durationLabel else unknown,
                            tabular = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailField(label: Int, value: String, tabular: Boolean = false) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.lg),
    ) {
        GalleryText(
            text = stringResource(label),
            modifier = Modifier.weight(0.36f),
            color = GalleryTheme.colors.onSurfaceVariant,
            style = GalleryTypography.bodyMedium,
        )
        GalleryText(
            text = value,
            modifier = Modifier.weight(0.64f),
            color = GalleryTheme.colors.onSurface,
            style = if (tabular) GalleryTypography.bodyMedium.tabular() else GalleryTypography.bodyMedium,
        )
    }
}
