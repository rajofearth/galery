package rs.rajofearth.galery.data

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEditTest {
    @Test
    fun originalCropFollowsQuarterTurn() {
        val crop = PhotoEdit().rotated().crop(600, 400)
        assertEquals(400f, crop.width, 0.001f)
        assertEquals(600f, crop.height, 0.001f)
    }

    @Test
    fun rotatedAdvancesClockwiseWhenNotFlippedAndResetsPan() {
        val start = PhotoEdit(turns = 0, flipped = false, panX = 0.5f, panY = -0.25f)
        val first = start.rotated()
        assertEquals(1, first.turns)
        assertEquals(0f, first.panX, 0f)
        assertEquals(0f, first.panY, 0f)
        assertEquals(2, first.rotated().turns)
        assertEquals(3, first.rotated().rotated().turns)
        assertEquals(0, first.rotated().rotated().rotated().turns)
    }

    @Test
    fun rotatedReversesTurnDirectionWhenFlippedAndResetsPan() {
        val start = PhotoEdit(turns = 0, flipped = true, panX = 0.4f, panY = 0.6f)
        val first = start.rotated()
        assertEquals(3, first.turns)
        assertEquals(0f, first.panX, 0f)
        assertEquals(0f, first.panY, 0f)
        assertEquals(2, first.rotated().turns)
        assertEquals(1, first.rotated().rotated().turns)
        assertEquals(0, first.rotated().rotated().rotated().turns)
    }

    @Test
    fun straightenAndPanKeepTheWholeCropInsideTheRotatedSource() {
        for (ratio in CropRatio.entries) {
            for (turns in 0..3) {
                for (angle in listOf(-45f, -12f, 0f, 18f, 45f)) {
                    val edit = PhotoEdit(ratio, freeAspect = 1.23f, turns = turns, angle = angle, zoom = 2.2f,
                        panX = 1f, panY = -1f)
                    val crop = edit.crop(4608, 3072)
                    val orientedWidth = if (turns % 2 == 0) 4608 else 3072
                    val orientedHeight = if (turns % 2 == 0) 3072 else 4608
                    for (x in listOf(-crop.width / 2, crop.width / 2)) {
                        for (y in listOf(-crop.height / 2, crop.height / 2)) {
                            val sourceX = crop.cos * x + crop.sin * y + crop.roomX
                            val sourceY = -crop.sin * x + crop.cos * y - crop.roomY
                            assertTrue(abs(sourceX) <= orientedWidth / 2f + 0.001f)
                            assertTrue(abs(sourceY) <= orientedHeight / 2f + 0.001f)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun remoteDragClampsToTheImageAndZoomRemainsBounded() {
        val moved = PhotoEdit().move(1000, 600, 350f, 10000f, -10000f, 15f)
        assertEquals(8f, moved.zoom, 0f)
        assertEquals(-1f, moved.panX, 0f)
        assertEquals(1f, moved.panY, 0f)
        assertEquals(1f, moved.move(1000, 600, 350f, 0f, 0f, 0.01f).zoom, 0f)
    }

    @Test
    fun offCenterPinchKeepsThePointUnderTheFingers() {
        val moved = PhotoEdit().move(800, 800, 400f, 0f, 0f, 2f, focusX = 80f, focusY = -40f)
        val crop = moved.crop(800, 800)
        assertEquals(80f, crop.roomX * moved.panX, 0.001f)
        assertEquals(-40f, crop.roomY * moved.panY, 0.001f)
    }
}
