package rs.rajofearth.galery.explore

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PointF
import android.media.FaceDetector
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class FaceSample(
    val mediaKey: String,
    val descriptor: FloatArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FaceSample) return false
        return mediaKey == other.mediaKey && descriptor.contentEquals(other.descriptor)
    }

    override fun hashCode(): Int = 31 * mediaKey.hashCode() + descriptor.contentHashCode()
}

data class FaceCluster(
    val clusterId: Int,
    val mediaKeys: List<String>,
    val centroid: FloatArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FaceCluster) return false
        return clusterId == other.clusterId &&
            mediaKeys == other.mediaKeys &&
            centroid.contentEquals(other.centroid)
    }

    override fun hashCode(): Int {
        var result = clusterId
        result = 31 * result + mediaKeys.hashCode()
        result = 31 * result + centroid.contentHashCode()
        return result
    }
}

object OnDeviceFaceIndexer {
    private const val MAX_FACE_DIM = 768
    private const val MAX_FACES = 6
    private const val MIN_CONFIDENCE = 0.45f
    private const val MIN_EYES_PX = 10f
    private const val SAMPLE_DIM = 64
    private const val HOG_CELLS = 8
    private const val HOG_BINS = 8
    private const val COLOR_GRID = 4
    private const val HOG_LENGTH = HOG_CELLS * HOG_CELLS * HOG_BINS
    const val DESCRIPTOR_SIZE = HOG_LENGTH + COLOR_GRID * COLOR_GRID * 2

    fun detectAndDescribe(source: Bitmap): List<FloatArray> {
        if (source.width < 2 || source.height < 2) return emptyList()
        val prepared = toEvenRgb565(source) ?: return emptyList()
        val ownsPrepared = prepared !== source
        return try {
            val faces = arrayOfNulls<FaceDetector.Face>(MAX_FACES)
            val detector = FaceDetector(prepared.width, prepared.height, MAX_FACES)
            val found = detector.findFaces(prepared, faces)
            if (found <= 0) return emptyList()
            val midpoint = PointF()
            val facesFound = buildList {
                for (i in 0 until found) {
                    val face = faces[i] ?: continue
                    if (face.confidence() < MIN_CONFIDENCE) continue
                    val eyes = face.eyesDistance()
                    if (eyes < MIN_EYES_PX) continue
                    face.getMidPoint(midpoint)
                    val halfWidth = eyes * 1.05f
                    val left = (midpoint.x - halfWidth).roundToInt().coerceIn(0, prepared.width - 2)
                    val right = (midpoint.x + halfWidth).roundToInt().coerceIn(left + 2, prepared.width)
                    val top = (midpoint.y - eyes * 0.85f).roundToInt().coerceIn(0, prepared.height - 2)
                    val bottom = (midpoint.y + eyes * 1.65f).roundToInt().coerceIn(top + 2, prepared.height)
                    val descriptor = extractDescriptor(prepared, left, top, right, bottom)
                    if (descriptor != null) add(descriptor)
                }
            }
            facesFound
        } finally {
            if (ownsPrepared && !prepared.isRecycled) {
                prepared.recycle()
            }
        }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for (i in a.indices) {
            val av = a[i]
            val bv = b[i]
            dot += av * bv
            normA += av * av
            normB += bv * bv
        }
        val denom = sqrt(normA * normB)
        return if (denom > 1e-6f) (dot / denom).coerceIn(-1f, 1f) else 0f
    }

    /**
     * Centers each feature dimension on the indexed face mean so cosine similarity
     * measures identity differences instead of the shared "average face" direction.
     */
    fun standardizeDescriptors(descriptors: List<FloatArray>): List<FloatArray> {
        if (descriptors.isEmpty()) return emptyList()
        val dimension = descriptors[0].size
        if (dimension == 0 || descriptors.any { it.size != dimension }) {
            return descriptors.map { normalizeL2(it) ?: FloatArray(it.size) }
        }
        val count = descriptors.size
        val mean = FloatArray(dimension)
        for (descriptor in descriptors) {
            for (d in 0 until dimension) mean[d] += descriptor[d]
        }
        for (d in 0 until dimension) mean[d] /= count
        return descriptors.map { descriptor ->
            val centered = FloatArray(dimension) { d -> descriptor[d] - mean[d] }
            normalizeL2(centered) ?: normalizeL2(descriptor) ?: FloatArray(dimension)
        }
    }

    fun clusterFaces(
        detections: List<FaceSample>,
        similarityThreshold: Float = 0.50f,
        standardize: Boolean = true,
    ): List<FaceCluster> {
        if (detections.isEmpty()) return emptyList()
        val descriptors = detections.map { it.descriptor }
        val preparedDescriptors = if (standardize) {
            standardizeDescriptors(descriptors)
        } else {
            descriptors.map { normalizeL2(it) }
        }
        val prepared = detections.mapIndexedNotNull { index, sample ->
            val unit = normalizeL2(preparedDescriptors[index] ?: return@mapIndexedNotNull null)
                ?: return@mapIndexedNotNull null
            FaceSample(sample.mediaKey, unit)
        }
        if (prepared.isEmpty()) return emptyList()

        class MutableCluster(
            val keys: LinkedHashSet<String>,
            val sum: FloatArray,
            var count: Int,
            var centroid: FloatArray,
        )

        val clusters = mutableListOf<MutableCluster>()
        for (sample in prepared) {
            val unit = sample.descriptor
            var bestIndex = -1
            var bestSim = similarityThreshold
            for (i in clusters.indices) {
                if (clusters[i].centroid.size != unit.size) continue
                val sim = dotProduct(clusters[i].centroid, unit)
                if (sim >= bestSim) {
                    bestSim = sim
                    bestIndex = i
                }
            }
            if (bestIndex >= 0) {
                val target = clusters[bestIndex]
                target.keys.add(sample.mediaKey)
                for (d in unit.indices) target.sum[d] += unit[d]
                target.count++
                target.centroid = normalizeL2(target.sum) ?: target.centroid
            } else {
                clusters.add(
                    MutableCluster(
                        keys = linkedSetOf(sample.mediaKey),
                        sum = unit.copyOf(),
                        count = 1,
                        centroid = unit,
                    ),
                )
            }
        }

        // Merge nearby centroid clusters with union-find in a few passes instead of O(k^3) rescans.
        val size = clusters.size
        if (size > 1) {
            val parent = IntArray(size) { it }
            fun find(x: Int): Int {
                var root = x
                while (parent[root] != root) root = parent[root]
                var cur = x
                while (parent[cur] != root) {
                    val next = parent[cur]
                    parent[cur] = root
                    cur = next
                }
                return root
            }
            var merged = true
            while (merged) {
                merged = false
                val sums = HashMap<Int, FloatArray>()
                for (i in 0 until size) {
                    val root = find(i)
                    val sum = sums.getOrPut(root) { FloatArray(clusters[i].sum.size) }
                    for (d in sum.indices) sum[d] += clusters[i].sum[d]
                }
                val roots = sums.keys.toList()
                val centroids = roots.associateWith { normalizeL2(sums.getValue(it)) }
                outer@ for (i in 0 until roots.size - 1) {
                    val rootA = find(roots[i])
                    val centroidA = centroids[roots[i]] ?: continue
                    for (j in i + 1 until roots.size) {
                        val rootB = find(roots[j])
                        if (rootA == rootB) continue
                        val centroidB = centroids[roots[j]] ?: continue
                        if (centroidA.size != centroidB.size) continue
                        if (dotProduct(centroidA, centroidB) >= similarityThreshold) {
                            parent[rootB] = rootA
                            merged = true
                            break@outer
                        }
                    }
                }
            }
            val grouped = LinkedHashMap<Int, MutableCluster>()
            for (i in 0 until size) {
                val root = find(i)
                val target = grouped.getOrPut(root) {
                    MutableCluster(
                        keys = linkedSetOf(),
                        sum = FloatArray(clusters[i].sum.size),
                        count = 0,
                        centroid = clusters[i].centroid,
                    )
                }
                target.keys.addAll(clusters[i].keys)
                for (d in target.sum.indices) target.sum[d] += clusters[i].sum[d]
                target.count += clusters[i].count
                target.centroid = normalizeL2(target.sum) ?: target.centroid
            }
            clusters.clear()
            clusters.addAll(grouped.values)
        }

        return clusters
            .sortedWith(compareByDescending<MutableCluster> { it.keys.size }.thenBy { it.keys.first() })
            .mapIndexed { index, cluster ->
                FaceCluster(
                    clusterId = index + 1,
                    mediaKeys = cluster.keys.toList(),
                    centroid = cluster.centroid,
                )
            }
    }

    fun encodeDescriptor(descriptor: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(descriptor.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (value in descriptor) buffer.putFloat(value)
        return buffer.array()
    }

    fun decodeDescriptor(bytes: ByteArray): FloatArray {
        val count = bytes.size / 4
        if (count <= 0) return FloatArray(0)
        val buffer = ByteBuffer.wrap(bytes, 0, count * 4).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(count) { buffer.float }
    }

    private fun toEvenRgb565(source: Bitmap): Bitmap? {
        val maxSide = max(source.width, source.height)
        val scale = if (maxSide > MAX_FACE_DIM) MAX_FACE_DIM.toFloat() / maxSide else 1f
        val targetW = ((source.width * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
        val targetH = ((source.height * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
        if (source.config == Bitmap.Config.RGB_565 && source.width == targetW && source.height == targetH) {
            return source
        }
        val out = createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)
        canvas.drawBitmap(
            source,
            android.graphics.Rect(0, 0, source.width, source.height),
            android.graphics.Rect(0, 0, targetW, targetH),
            null,
        )
        return out
    }

    private fun extractDescriptor(
        bitmap: Bitmap,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): FloatArray? {
        val width = right - left
        val height = bottom - top
        if (width < 4 || height < 4) return null

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, left, top, width, height)
        val cropLuma = FloatArray(width * height)
        val cropCb = FloatArray(width * height)
        val cropCr = FloatArray(width * height)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            cropLuma[i] = y
            cropCb[i] = (b - y) * 0.564f
            cropCr[i] = (r - y) * 0.713f
        }

        val luma = FloatArray(SAMPLE_DIM * SAMPLE_DIM)
        for (ty in 0 until SAMPLE_DIM) {
            val fy = ((ty + 0.5f) * height / SAMPLE_DIM - 0.5f).coerceIn(0f, (height - 1).toFloat())
            val y0 = floor(fy).toInt().coerceIn(0, height - 1)
            val y1 = (y0 + 1).coerceAtMost(height - 1)
            val wy = fy - y0
            for (tx in 0 until SAMPLE_DIM) {
                val fx = ((tx + 0.5f) * width / SAMPLE_DIM - 0.5f).coerceIn(0f, (width - 1).toFloat())
                val x0 = floor(fx).toInt().coerceIn(0, width - 1)
                val x1 = (x0 + 1).coerceAtMost(width - 1)
                val wx = fx - x0
                val topLeft = cropLuma[y0 * width + x0]
                val topRight = cropLuma[y0 * width + x1]
                val bottomLeft = cropLuma[y1 * width + x0]
                val bottomRight = cropLuma[y1 * width + x1]
                val upper = topLeft + (topRight - topLeft) * wx
                val lower = bottomLeft + (bottomRight - bottomLeft) * wx
                luma[ty * SAMPLE_DIM + tx] = upper + (lower - upper) * wy
            }
        }

        val descriptor = FloatArray(DESCRIPTOR_SIZE)
        for (y in 1 until SAMPLE_DIM - 1) {
            val row = y * SAMPLE_DIM
            for (x in 1 until SAMPLE_DIM - 1) {
                val gx = luma[row + x + 1] - luma[row + x - 1]
                val gy = luma[row + SAMPLE_DIM + x] - luma[row - SAMPLE_DIM + x]
                val magnitude = sqrt(gx * gx + gy * gy)
                if (magnitude <= 1e-5f) continue
                var angle = atan2(gy, gx)
                if (angle < 0f) angle += PI.toFloat()
                if (angle >= PI.toFloat()) angle -= PI.toFloat()
                val bin = (angle / PI.toFloat() * HOG_BINS).toInt().coerceIn(0, HOG_BINS - 1)
                val cellX = (x * HOG_CELLS / SAMPLE_DIM).coerceIn(0, HOG_CELLS - 1)
                val cellY = (y * HOG_CELLS / SAMPLE_DIM).coerceIn(0, HOG_CELLS - 1)
                val index = (cellY * HOG_CELLS + cellX) * HOG_BINS + bin
                descriptor[index] += magnitude
            }
        }

        // Per-cell L2 normalization keeps the descriptor robust to lighting and contrast.
        for (cell in 0 until HOG_CELLS * HOG_CELLS) {
            val base = cell * HOG_BINS
            var sumSq = 0f
            for (b in 0 until HOG_BINS) {
                val v = descriptor[base + b]
                sumSq += v * v
            }
            if (sumSq > 1e-8f) {
                val inv = 1f / sqrt(sumSq)
                for (b in 0 until HOG_BINS) descriptor[base + b] *= inv
            }
        }

        var meanCb = 0f
        var meanCr = 0f
        for (i in cropLuma.indices) {
            meanCb += cropCb[i]
            meanCr += cropCr[i]
        }
        val invCount = 1f / cropLuma.size
        meanCb *= invCount
        meanCr *= invCount
        var colorIndex = HOG_LENGTH
        for (gy in 0 until COLOR_GRID) {
            val yStart = gy * height / COLOR_GRID
            val yEnd = max(yStart + 1, (gy + 1) * height / COLOR_GRID)
            for (gx in 0 until COLOR_GRID) {
                val xStart = gx * width / COLOR_GRID
                val xEnd = max(xStart + 1, (gx + 1) * width / COLOR_GRID)
                var cb = 0f
                var cr = 0f
                var samples = 0
                for (y in yStart until yEnd) {
                    val offset = y * width
                    for (x in xStart until xEnd) {
                        cb += cropCb[offset + x]
                        cr += cropCr[offset + x]
                        samples++
                    }
                }
                val inv = if (samples > 0) 1f / samples else 0f
                descriptor[colorIndex++] = (cb * inv - meanCb) * COLOR_WEIGHT
                descriptor[colorIndex++] = (cr * inv - meanCr) * COLOR_WEIGHT
            }
        }
        return normalizeL2(descriptor)
    }

    private const val COLOR_WEIGHT = 0.35f

    private fun normalizeL2(values: FloatArray): FloatArray? {
        if (values.isEmpty()) return null
        var sumSq = 0f
        for (v in values) sumSq += v * v
        val norm = sqrt(sumSq)
        if (norm <= 1e-6f || !norm.isFinite()) return null
        return FloatArray(values.size) { values[it] / norm }
    }

    private fun dotProduct(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }
}

enum class ExploreCategory(val id: String) {
    Screenshots("screenshots"),
    Documents("documents"),
    Portraits("portraits"),
    Nature("nature"),
    Food("food"),
    Night("night"),
    Panoramas("panoramas"),
    Videos("videos");

    val label: String get() = name

    companion object {
        fun fromId(id: String): ExploreCategory? = entries.firstOrNull {
            it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true)
        }
    }
}

data class PixelStats(
    val meanLuma: Float,
    val brightWhiteRatio: Float,
    val darkTextRatio: Float,
    val edgeDensity: Float,
    val skyBlueRatio: Float,
    val foliageGreenRatio: Float,
    val centerWarmSatRatio: Float,
)

data class ImageSignals(
    val isVideo: Boolean,
    val displayName: String,
    val relativePath: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val faceCount: Int = 0,
    val stats: PixelStats? = null,
)

object OnDeviceCategoryClassifier {
    private const val SAMPLE_GRID = 48

    fun computePixelStats(bitmap: Bitmap): PixelStats {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) {
            return PixelStats(0f, 0f, 0f, 0f, 0f, 0f, 0f)
        }
        val cols = min(w, SAMPLE_GRID)
        val rows = min(h, SAMPLE_GRID)
        val stepX = max(1, w / cols)
        val stepY = max(1, h / rows)
        val sampledW = (w + stepX - 1) / stepX
        val sampledH = (h + stepY - 1) / stepY

        val rowBuffer = IntArray(w)
        val lumaGrid = FloatArray(sampledW * sampledH)

        var total = 0
        var lumaSum = 0f
        var brightWhite = 0
        var darkText = 0
        var upperTotal = 0
        var skyBlue = 0
        var foliageGreen = 0
        var centerTotal = 0
        var centerWarmSat = 0

        val xMinCenter = sampledW / 4
        val xMaxCenter = (sampledW * 3) / 4
        val yMinCenter = sampledH / 4
        val yMaxCenter = (sampledH * 3) / 4

        var sy = 0
        var y = 0
        while (y < h && sy < sampledH) {
            bitmap.getPixels(rowBuffer, 0, w, 0, y, w, 1)
            var sx = 0
            var x = 0
            while (x < w && sx < sampledW) {
                val c = rowBuffer[x]
                val r = ((c ushr 16) and 0xFF) / 255f
                val g = ((c ushr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val chroma = maxC - minC
                val sat = if (maxC > 1e-4f) chroma / maxC else 0f
                val luma = 0.299f * r + 0.587f * g + 0.114f * b

                lumaGrid[sy * sampledW + sx] = luma
                lumaSum += luma
                total++

                if (luma >= 0.82f && chroma <= 0.14f) brightWhite++
                if (luma <= 0.25f) darkText++
                if (sy < sampledH / 2) {
                    upperTotal++
                    if (b > r + 0.10f && b >= g && luma > 0.30f) skyBlue++
                }
                if (g > r + 0.05f && g > b + 0.06f && luma in 0.12f..0.82f) {
                    foliageGreen++
                }
                if (sx in xMinCenter until xMaxCenter && sy in yMinCenter until yMaxCenter) {
                    centerTotal++
                    if (r >= g && r > b + 0.12f && sat >= 0.30f) centerWarmSat++
                }

                x += stepX
                sx++
            }
            y += stepY
            sy++
        }

        var edgeHits = 0
        var edgePairs = 0
        for (row in 0 until sampledH) {
            val base = row * sampledW
            for (col in 0 until sampledW) {
                val cur = lumaGrid[base + col]
                if (col + 1 < sampledW) {
                    edgePairs++
                    if (abs(cur - lumaGrid[base + col + 1]) >= 0.22f) edgeHits++
                }
                if (row + 1 < sampledH) {
                    edgePairs++
                    if (abs(cur - lumaGrid[base + sampledW + col]) >= 0.22f) edgeHits++
                }
            }
        }

        val invTotal = if (total > 0) 1f / total else 0f
        return PixelStats(
            meanLuma = lumaSum * invTotal,
            brightWhiteRatio = brightWhite * invTotal,
            darkTextRatio = darkText * invTotal,
            edgeDensity = if (edgePairs > 0) edgeHits.toFloat() / edgePairs else 0f,
            skyBlueRatio = if (upperTotal > 0) skyBlue.toFloat() / upperTotal else 0f,
            foliageGreenRatio = foliageGreen * invTotal,
            centerWarmSatRatio = if (centerTotal > 0) centerWarmSat.toFloat() / centerTotal else 0f,
        )
    }

    fun classify(signals: ImageSignals): Set<ExploreCategory> {
        val result = linkedSetOf<ExploreCategory>()
        if (signals.isVideo) {
            result.add(ExploreCategory.Videos)
            return result
        }

        val lowerName = signals.displayName.lowercase(Locale.US)
        val lowerPath = signals.relativePath.lowercase(Locale.US)
        val isScreenshot = lowerPath.contains("screenshot") ||
            lowerName.startsWith("screenshot") ||
            lowerName.contains("_screenshot")
        if (isScreenshot) {
            result.add(ExploreCategory.Screenshots)
        }

        if (signals.width > 0 && signals.height > 0) {
            val aspect = signals.width.toFloat() / signals.height.toFloat()
            if (aspect >= 2.2f) {
                result.add(ExploreCategory.Panoramas)
            }
        }

        if (signals.faceCount > 0) {
            result.add(ExploreCategory.Portraits)
        }

        val stats = signals.stats ?: return result
        val isDocument = !isScreenshot &&
            stats.brightWhiteRatio >= 0.48f &&
            stats.darkTextRatio >= 0.03f &&
            stats.edgeDensity >= 0.10f
        if (isDocument) {
            result.add(ExploreCategory.Documents)
        }

        if (!isScreenshot && stats.meanLuma <= 0.20f) {
            result.add(ExploreCategory.Night)
        }

        if (!isDocument && (
                stats.foliageGreenRatio >= 0.18f ||
                    (stats.skyBlueRatio >= 0.16f && stats.foliageGreenRatio >= 0.08f) ||
                    (stats.skyBlueRatio >= 0.30f && stats.meanLuma > 0.25f)
                )
        ) {
            result.add(ExploreCategory.Nature)
        }

        if (!isDocument && !isScreenshot && signals.faceCount == 0 &&
            stats.centerWarmSatRatio >= 0.42f &&
            stats.meanLuma in 0.24f..0.85f
        ) {
            result.add(ExploreCategory.Food)
        }

        return result
    }
}

object OnDeviceTextIndexer {
    private val TOKEN_REGEX = Regex("[\\p{L}\\p{N}]{2,}")
    private val PURE_LONG_DIGITS = Regex("\\d{6,}")
    private val NOISE_TOKENS = setOf(
        "img", "pxl", "dsc", "dscn", "vid", "mvimg", "wa", "dcim", "camera",
        "pictures", "movies", "download", "downloads", "screenshots", "screenshot",
        "jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "mp4", "mov", "mkv", "avi",
        "emulated", "storage", "primary",
    )

    fun extractSearchableText(
        bitmap: Bitmap?,
        displayName: String,
        relativePath: String,
        exifMetadata: ExifMetadata?,
        lexicon: Set<String> = emptySet(),
    ): String {
        return extractTextTokens(
            displayName = displayName,
            relativePath = relativePath,
            exifMetadata = exifMetadata,
            lexicon = lexicon,
        )
    }

    fun extractTextTokens(
        displayName: String,
        relativePath: String,
        exifMetadata: ExifMetadata?,
        extraText: String = "",
        lexicon: Set<String> = emptySet(),
    ): String {
        val tokens = LinkedHashSet<String>()
        fun collect(raw: String?, filterNoise: Boolean) {
            if (raw.isNullOrBlank()) return
            for (match in TOKEN_REGEX.findAll(raw)) {
                val word = match.value.lowercase(Locale.US)
                if (PURE_LONG_DIGITS.matches(word)) continue
                if (filterNoise && word in NOISE_TOKENS) continue
                tokens.add(word)
            }
        }

        collect(exifMetadata?.description, filterNoise = false)
        collect(exifMetadata?.userComment, filterNoise = false)
        collect(exifMetadata?.xpTitle, filterNoise = false)
        collect(extraText, filterNoise = false)

        val baseName = displayName.substringBeforeLast('.')
        collect(baseName, filterNoise = true)
        val leafFolder = relativePath.trim('/').substringAfterLast('/', "")
        collect(leafFolder, filterNoise = true)

        // When an offline lexicon is installed, keep only lexicon words from extra text.
        if (lexicon.isNotEmpty() && extraText.isNotBlank()) {
            val extraMatches = TOKEN_REGEX.findAll(extraText)
                .map { it.value.lowercase(Locale.US) }
                .filter { it in lexicon }
                .toList()
            tokens.addAll(extraMatches)
        }

        return tokens.joinToString(" ")
    }
}
