package rs.rajofearth.galery.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceClusteringTest {
    @Test
    fun groupsSimilarFacesWithoutAssigningIdentities() {
        val personA1 = makeDescriptor(0, 1.0f, 0.05f)
        val personA2 = makeDescriptor(0, 0.96f, 0.08f)
        val personA3 = makeDescriptor(0, 0.94f, 0.04f)
        val personB1 = makeDescriptor(32, 1.0f, 0.02f)
        val personB2 = makeDescriptor(32, 0.95f, 0.06f)

        val clusters = OnDeviceFaceIndexer.clusterFaces(
            detections = listOf(
                FaceSample("media/1", personA1),
                FaceSample("media/2", personB1),
                FaceSample("media/3", personA2),
                FaceSample("media/4", personB2),
                FaceSample("media/5", personA3),
            ),
            similarityThreshold = 0.84f,
        )

        assertEquals(2, clusters.size)
        assertEquals(1, clusters[0].clusterId)
        assertEquals(listOf("media/1", "media/3", "media/5"), clusters[0].mediaKeys)
        assertEquals(2, clusters[1].clusterId)
        assertEquals(listOf("media/2", "media/4"), clusters[1].mediaKeys)
    }

    @Test
    fun deduplicatesRepeatedMediaKeysInSameCluster() {
        val descriptor = makeDescriptor(8, 1.0f, 0.01f)
        val clusters = OnDeviceFaceIndexer.clusterFaces(
            listOf(
                FaceSample("media/10", descriptor),
                FaceSample("media/10", descriptor),
                FaceSample("media/11", descriptor),
            ),
        )

        assertEquals(1, clusters.size)
        assertEquals(listOf("media/10", "media/11"), clusters[0].mediaKeys)
    }

    @Test
    fun encodesAndDecodesDescriptorsLosslessly() {
        val original = FloatArray(OnDeviceFaceIndexer.DESCRIPTOR_SIZE) { (it - 32) / 64f }
        val encoded = OnDeviceFaceIndexer.encodeDescriptor(original)
        val decoded = OnDeviceFaceIndexer.decodeDescriptor(encoded)

        assertEquals(original.size * 4, encoded.size)
        assertEquals(original.size, decoded.size)
        for (i in original.indices) {
            assertEquals(original[i], decoded[i], 1e-6f)
        }
    }

    @Test
    fun cosineSimilarityHandlesZeroAndIdenticalVectors() {
        val v = makeDescriptor(4, 1f, 0f)
        val zero = FloatArray(OnDeviceFaceIndexer.DESCRIPTOR_SIZE)
        assertEquals(1f, OnDeviceFaceIndexer.cosineSimilarity(v, v), 1e-4f)
        assertEquals(0f, OnDeviceFaceIndexer.cosineSimilarity(v, zero), 1e-6f)
        assertTrue(OnDeviceFaceIndexer.clusterFaces(listOf(FaceSample("media/0", zero))).isEmpty())
    }

    private fun makeDescriptor(offset: Int, primary: Float, jitter: Float): FloatArray {
        val arr = FloatArray(OnDeviceFaceIndexer.DESCRIPTOR_SIZE)
        for (i in 0 until 8) {
            arr[(offset + i) % arr.size] = primary + if (i % 2 == 0) jitter else -jitter
        }
        return arr
    }
}
