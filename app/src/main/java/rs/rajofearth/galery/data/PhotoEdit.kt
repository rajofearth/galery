package rs.rajofearth.galery.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal enum class CropRatio(val aspect: Float?) {
    Original(null), Free(null), Square(1f), FourThree(4f / 3), ThreeTwo(3f / 2),
    Wide(16f / 9), Portrait(9f / 16),
}

internal data class PhotoEdit(
    val ratio: CropRatio = CropRatio.Original,
    val freeAspect: Float? = null,
    val turns: Int = 0,
    val flipped: Boolean = false,
    val angle: Float = 0f,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
) {
    fun rotated() = copy(turns = (turns + if (flipped) 3 else 1) % 4, panX = 0f, panY = 0f)

    fun crop(width: Int, height: Int): PhotoCrop {
        val orientedWidth = (if (turns % 2 == 0) width else height).toFloat()
        val orientedHeight = (if (turns % 2 == 0) height else width).toFloat()
        val aspect = (if (ratio == CropRatio.Free) freeAspect else ratio.aspect)
            ?: (orientedWidth / orientedHeight)
        val radians = Math.toRadians(angle.toDouble())
        val c = cos(radians).toFloat()
        val s = sin(radians).toFloat()
        val xExtent = abs(c) * aspect + abs(s)
        val yExtent = abs(s) * aspect + abs(c)
        val cropHeight = min(orientedWidth / xExtent, orientedHeight / yExtent) / zoom
        return PhotoCrop(
            width = cropHeight * aspect,
            height = cropHeight,
            roomX = ((orientedWidth - cropHeight * xExtent) / 2f).coerceAtLeast(0f),
            roomY = ((orientedHeight - cropHeight * yExtent) / 2f).coerceAtLeast(0f),
            cos = c,
            sin = s,
        )
    }

    fun move(
        width: Int, height: Int, frameWidth: Float, dx: Float, dy: Float, zoomBy: Float,
        focusX: Float = 0f, focusY: Float = 0f,
    ): PhotoEdit {
        val before = crop(width, height)
        val next = copy(zoom = (zoom * zoomBy).coerceIn(1f, 8f))
        val after = next.crop(width, height)
        val beforeScale = before.width / frameWidth
        val afterScale = after.width / frameWidth
        val shiftX = focusX * (beforeScale - afterScale) - dx * afterScale
        val shiftY = focusY * (beforeScale - afterScale) - dy * afterScale
        val centerX = before.roomX * panX + shiftX * before.cos + shiftY * before.sin
        val centerY = before.roomY * panY - shiftX * before.sin + shiftY * before.cos
        return next.copy(
            panX = if (after.roomX > 0f) (centerX / after.roomX).coerceIn(-1f, 1f) else 0f,
            panY = if (after.roomY > 0f) (centerY / after.roomY).coerceIn(-1f, 1f) else 0f,
        )
    }
}

internal data class PhotoCrop(
    val width: Float,
    val height: Float,
    val roomX: Float,
    val roomY: Float,
    val cos: Float,
    val sin: Float,
)
