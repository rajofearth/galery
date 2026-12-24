package rs.rajofearth.galery.ui.design

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

internal object GallerySpacing {
    val tileGap = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

internal object GalleryShapes {
    val badge = RoundedCornerShape(4.dp)
    val thumb = RoundedCornerShape(8.dp)
    val tileCover = RoundedCornerShape(12.dp)
    val cover = RoundedCornerShape(16.dp)
    val panel = RoundedCornerShape(20.dp)
    val sheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val pill = CircleShape
}

internal object GallerySizes {
    val iconSmall = 16.dp
    val icon = 20.dp
    val iconLarge = 28.dp
    val visualButton = 40.dp
    val touchTarget = 48.dp
    val dock = 56.dp
    val railWidth = 80.dp
    val sheetMaxWidth = 560.dp
    val editorMaxWidth = 640.dp
    val viewerBarMaxWidth = 440.dp
}

internal object GalleryMotion {
    const val detentThreshold = 0.03f

    fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 460f)
    fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 620f)
}
