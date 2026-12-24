package rs.rajofearth.galery.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerTransitionTest {
    @Test
    fun `computeFittedRect fits landscape image inside portrait container`() {
        val rect = computeFittedRect(Size(400f, 800f), aspectRatio = 2f)

        assertEquals(0f, rect.left, 0.001f)
        assertEquals(300f, rect.top, 0.001f)
        assertEquals(400f, rect.right, 0.001f)
        assertEquals(500f, rect.bottom, 0.001f)
    }

    @Test
    fun `computeFittedRect fits portrait image inside landscape container`() {
        val rect = computeFittedRect(Size(800f, 400f), aspectRatio = 0.5f)

        assertEquals(300f, rect.left, 0.001f)
        assertEquals(0f, rect.top, 0.001f)
        assertEquals(500f, rect.right, 0.001f)
        assertEquals(400f, rect.bottom, 0.001f)
    }

    @Test
    fun `computeFittedRect centers square image in portrait and landscape containers`() {
        val portrait = computeFittedRect(Size(400f, 800f), aspectRatio = 1f)
        assertEquals(Rect(0f, 200f, 400f, 600f), portrait)

        val landscape = computeFittedRect(Size(800f, 400f), aspectRatio = 1f)
        assertEquals(Rect(200f, 0f, 600f, 400f), landscape)

        val square = computeFittedRect(Size(500f, 500f), aspectRatio = 1f)
        assertEquals(Rect(0f, 0f, 500f, 500f), square)
    }

    @Test
    fun `computeFittedRect guards zero container and invalid aspect ratio`() {
        assertEquals(Rect.Zero, computeFittedRect(Size.Zero, 1.5f))
        assertEquals(Rect(0f, 200f, 400f, 600f), computeFittedRect(Size(400f, 800f), -2f))
        assertEquals(Rect(0f, 200f, 400f, 600f), computeFittedRect(Size(400f, 800f), Float.NaN))
    }

    @Test
    fun `interpolateCropToFit transitions square tile to landscape photo seamlessly`() {
        val source = Rect(0f, 0f, 100f, 100f)
        val target = computeFittedRect(Size(400f, 800f), aspectRatio = 2f) // Rect(0, 300, 400, 500)

        val start = interpolateCropToFit(source, target, aspectRatio = 2f, fraction = 0f)
        assertEquals(source, start.clipRect)
        assertEquals(2f, start.imageScale, 0.001f)
        assertEquals(Offset.Zero, start.imageOffset)

        val mid = interpolateCropToFit(source, target, aspectRatio = 2f, fraction = 0.5f)
        assertEquals(Rect(0f, 150f, 250f, 300f), mid.clipRect)
        assertEquals(1.2f, mid.imageScale, 0.001f)
        assertEquals(Offset.Zero, mid.imageOffset)

        val end = interpolateCropToFit(source, target, aspectRatio = 2f, fraction = 1f)
        assertEquals(target, end.clipRect)
        assertEquals(1f, end.imageScale, 0.001f)
        assertEquals(Offset.Zero, end.imageOffset)
    }

    @Test
    fun `interpolateCropToFit transitions landscape tile to portrait photo without gaps`() {
        val source = Rect(20f, 40f, 220f, 140f) // 200x100 (aspect 2.0)
        val target = computeFittedRect(Size(400f, 800f), aspectRatio = 0.5f) // Rect(0, 0, 400, 800)

        val start = interpolateCropToFit(source, target, aspectRatio = 0.5f, fraction = 0f)
        assertEquals(source, start.clipRect)
        assertEquals(4f, start.imageScale, 0.001f)
        assertEquals(Offset.Zero, start.imageOffset)

        val mid = interpolateCropToFit(source, target, aspectRatio = 0.5f, fraction = 0.5f)
        assertEquals(Rect(10f, 20f, 310f, 470f), mid.clipRect) // 300x450
        val midFitted = computeFittedRect(mid.clipRect.size, 0.5f) // 225x450
        val renderedWidth = midFitted.width * mid.imageScale
        val renderedHeight = midFitted.height * mid.imageScale
        assertTrue("Rendered width must cover clip width", renderedWidth >= mid.clipRect.width - 0.01f)
        assertTrue("Rendered height must cover clip height", renderedHeight >= mid.clipRect.height - 0.01f)
        assertEquals(0.5f, renderedWidth / renderedHeight, 0.001f)

        val end = interpolateCropToFit(source, target, aspectRatio = 0.5f, fraction = 1f)
        assertEquals(target, end.clipRect)
        assertEquals(1f, end.imageScale, 0.001f)
        assertEquals(Offset.Zero, end.imageOffset)
    }

    @Test
    fun `interpolateCropToFit clamps fraction outside unit interval`() {
        val source = Rect(0f, 0f, 100f, 100f)
        val target = Rect(0f, 200f, 400f, 400f)

        val below = interpolateCropToFit(source, target, aspectRatio = 2f, fraction = -0.5f)
        val atZero = interpolateCropToFit(source, target, aspectRatio = 2f, fraction = 0f)
        assertEquals(atZero, below)

        val above = interpolateCropToFit(source, target, aspectRatio = 2f, fraction = 1.5f)
        val atOne = interpolateCropToFit(source, target, aspectRatio = 2f, fraction = 1f)
        assertEquals(atOne, above)
    }
}
