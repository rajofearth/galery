package rs.rajofearth.galery.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryClassifierTest {
    @Test
    fun classifiesVideosScreenshotsPanoramasAndPortraits() {
        assertEquals(
            setOf(ExploreCategory.Videos),
            OnDeviceCategoryClassifier.classify(
                ImageSignals(isVideo = true, displayName = "VID_20260101.mp4", relativePath = "DCIM/Camera"),
            ),
        )

        val screenshot = OnDeviceCategoryClassifier.classify(
            ImageSignals(
                isVideo = false,
                displayName = "Screenshot_20260412.png",
                relativePath = "Pictures/Screenshots",
                width = 1080,
                height = 2400,
            ),
        )
        assertTrue(ExploreCategory.Screenshots in screenshot)

        val panorama = OnDeviceCategoryClassifier.classify(
            ImageSignals(
                isVideo = false,
                displayName = "PANO_001.jpg",
                relativePath = "DCIM/Camera",
                width = 6000,
                height = 2000,
            ),
        )
        assertTrue(ExploreCategory.Panoramas in panorama)

        val portrait = OnDeviceCategoryClassifier.classify(
            ImageSignals(
                isVideo = false,
                displayName = "IMG_001.jpg",
                relativePath = "DCIM/Camera",
                width = 3000,
                height = 4000,
                faceCount = 2,
            ),
        )
        assertTrue(ExploreCategory.Portraits in portrait)
    }

    @Test
    fun classifiesDocumentsNightNatureAndFoodFromPixelStats() {
        val document = OnDeviceCategoryClassifier.classify(
            ImageSignals(
                isVideo = false,
                displayName = "receipt.jpg",
                stats = PixelStats(
                    meanLuma = 0.84f,
                    brightWhiteRatio = 0.68f,
                    darkTextRatio = 0.14f,
                    edgeDensity = 0.24f,
                    skyBlueRatio = 0.0f,
                    foliageGreenRatio = 0.0f,
                    centerWarmSatRatio = 0.02f,
                ),
            ),
        )
        assertTrue(ExploreCategory.Documents in document)
        assertFalse(ExploreCategory.Food in document)

        val night = OnDeviceCategoryClassifier.classify(
            ImageSignals(
                isVideo = false,
                displayName = "city.jpg",
                stats = PixelStats(
                    meanLuma = 0.14f,
                    brightWhiteRatio = 0.01f,
                    darkTextRatio = 0.82f,
                    edgeDensity = 0.08f,
                    skyBlueRatio = 0.02f,
                    foliageGreenRatio = 0.01f,
                    centerWarmSatRatio = 0.05f,
                ),
            ),
        )
        assertTrue(ExploreCategory.Night in night)

        val nature = OnDeviceCategoryClassifier.classify(
            ImageSignals(
                isVideo = false,
                displayName = "hike.jpg",
                stats = PixelStats(
                    meanLuma = 0.56f,
                    brightWhiteRatio = 0.05f,
                    darkTextRatio = 0.04f,
                    edgeDensity = 0.12f,
                    skyBlueRatio = 0.34f,
                    foliageGreenRatio = 0.28f,
                    centerWarmSatRatio = 0.06f,
                ),
            ),
        )
        assertTrue(ExploreCategory.Nature in nature)

        val food = OnDeviceCategoryClassifier.classify(
            ImageSignals(
                isVideo = false,
                displayName = "dinner.jpg",
                stats = PixelStats(
                    meanLuma = 0.52f,
                    brightWhiteRatio = 0.08f,
                    darkTextRatio = 0.06f,
                    edgeDensity = 0.14f,
                    skyBlueRatio = 0.0f,
                    foliageGreenRatio = 0.04f,
                    centerWarmSatRatio = 0.48f,
                ),
            ),
        )
        assertTrue(ExploreCategory.Food in food)
    }

    @Test
    fun extractsMeaningfulSearchTokensAndDropsCameraNoise() {
        val text = OnDeviceTextIndexer.extractTextTokens(
            displayName = "IMG_20260412_receipt_coffee.jpg",
            relativePath = "Pictures/Receipts",
            exifMetadata = ExifMetadata(
                description = "Espresso receipt total",
                userComment = "Cafe Downtown",
            ),
        )
        val tokens = text.split(" ").toSet()
        assertTrue("espresso" in tokens)
        assertTrue("receipt" in tokens)
        assertTrue("coffee" in tokens)
        assertTrue("downtown" in tokens)
        assertTrue("receipts" in tokens)
        assertFalse("img" in tokens)
        assertFalse("20260412" in tokens)
    }
}
