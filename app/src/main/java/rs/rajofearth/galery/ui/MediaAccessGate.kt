package rs.rajofearth.galery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import rs.rajofearth.galery.R
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryPillAction
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.design.GalleryTextButton
import rs.rajofearth.galery.ui.theme.GalleryIcon
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography

@Composable
fun MediaAccessGate(
    state: MediaAccessState,
    onRequestAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    partialAccess: Boolean = false,
    content: @Composable () -> Unit,
) {
    when (state) {
        MediaAccessState.Granted -> content()

        MediaAccessState.RequestFirstTime,
        MediaAccessState.Denied,
        -> MediaAccessScreen(
            denied = state == MediaAccessState.Denied,
            partialAccess = partialAccess,
            onRequestAccess = onRequestAccess,
            onOpenSettings = onOpenSettings,
        )
    }
}

@Composable
private fun MediaAccessScreen(
    denied: Boolean,
    partialAccess: Boolean,
    onRequestAccess: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GalleryTheme.colors.surface)
            .safeDrawingPadding()
            .padding(horizontal = GallerySpacing.xl)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .padding(vertical = GallerySpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(64.dp)
                    .background(GalleryTheme.colors.surfaceContainer, GalleryShapes.pill),
                contentAlignment = Alignment.Center,
            ) {
                GalleryIcon(
                    imageVector = GalleryIcons.PhotoLibraryOutlined,
                    contentDescription = null,
                    size = GallerySizes.iconLarge,
                    tint = GalleryTheme.colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(GallerySpacing.lg))
            GalleryText(
                text = stringResource(R.string.media_access_title),
                modifier = Modifier.semantics { heading() },
                style = GalleryTypography.headlineSmall,
                color = GalleryTheme.colors.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(GallerySpacing.sm))
            GalleryText(
                text = stringResource(
                    if (partialAccess) R.string.media_access_partial_explanation else R.string.media_access_explanation,
                ),
                style = GalleryTypography.bodyMedium,
                color = GalleryTheme.colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(GallerySpacing.xl))
            GalleryPillAction(
                label = stringResource(if (denied) R.string.media_access_retry else R.string.media_access_grant),
                modifier = Modifier.fillMaxWidth(),
                primary = true,
                onClick = onRequestAccess,
            )
            Spacer(Modifier.height(GallerySpacing.xs))
            GalleryTextButton(
                label = stringResource(R.string.media_access_open_settings),
                onClick = onOpenSettings,
                color = GalleryTheme.colors.onSurfaceVariant,
            )
        }
    }
}
