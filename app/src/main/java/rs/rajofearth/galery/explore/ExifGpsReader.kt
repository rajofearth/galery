package rs.rajofearth.galery.explore

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPoint(
    val lat: Double,
    val lon: Double,
)

data class ExifMetadata(
    val gps: GeoPoint? = null,
    val description: String? = null,
    val userComment: String? = null,
    val xpTitle: String? = null,
)

data class GazetteerEntry(
    val name: String,
    val lat: Double,
    val lon: Double,
)

private const val MAX_EXIF_SCAN_BYTES = 131_072
private const val PLACE_CELL_DEGREES = 0.08
private const val GAZETTEER_MAX_KM = 25.0

private const val TAG_IMAGE_DESCRIPTION = 0x010E
private const val TAG_EXIF_IFD_POINTER = 0x8769
private const val TAG_GPS_IFD_POINTER = 0x8825
private const val TAG_USER_COMMENT = 0x9286
private const val TAG_XP_TITLE = 0x9C9B

private const val TAG_GPS_LAT_REF = 0x0001
private const val TAG_GPS_LAT = 0x0002
private const val TAG_GPS_LON_REF = 0x0003
private const val TAG_GPS_LON = 0x0004

fun readExifGps(stream: InputStream): GeoPoint? = readExifMetadata(stream).gps

fun readExifMetadata(stream: InputStream): ExifMetadata {
    val buffer = ByteArrayOutputStream(8192)
    val chunk = ByteArray(4096)
    var total = 0
    while (total < MAX_EXIF_SCAN_BYTES) {
        val read = stream.read(chunk, 0, minOf(chunk.size, MAX_EXIF_SCAN_BYTES - total))
        if (read <= 0) break
        buffer.write(chunk, 0, read)
        total += read
    }
    return parseExifMetadata(buffer.toByteArray())
}

fun parseExifGps(bytes: ByteArray): GeoPoint? = parseExifMetadata(bytes).gps

fun parseExifMetadata(bytes: ByteArray): ExifMetadata {
    val tiffStart = findTiffStart(bytes) ?: return ExifMetadata()
    if (tiffStart + 8 > bytes.size) return ExifMetadata()

    val littleEndian = when {
        bytes[tiffStart] == 0x49.toByte() && bytes[tiffStart + 1] == 0x49.toByte() -> true
        bytes[tiffStart] == 0x4D.toByte() && bytes[tiffStart + 1] == 0x4D.toByte() -> false
        else -> return ExifMetadata()
    }
    if (readU16(bytes, tiffStart + 2, littleEndian) != 42) return ExifMetadata()

    val ifd0Rel = readU32(bytes, tiffStart + 4, littleEndian)
    if (ifd0Rel < 8L || tiffStart + ifd0Rel > bytes.size) return ExifMetadata()

    var gpsIfdRel = -1L
    var exifIfdRel = -1L
    var description: String? = null
    var xpTitle: String? = null

    forEachIfdEntry(bytes, tiffStart, (tiffStart + ifd0Rel).toInt(), littleEndian) { tag, type, count, valueOffsetPos ->
        when (tag) {
            TAG_GPS_IFD_POINTER -> gpsIfdRel = readU32(bytes, valueOffsetPos, littleEndian)
            TAG_EXIF_IFD_POINTER -> exifIfdRel = readU32(bytes, valueOffsetPos, littleEndian)
            TAG_IMAGE_DESCRIPTION -> description = readAsciiString(bytes, tiffStart, type, count, valueOffsetPos, littleEndian)
            TAG_XP_TITLE -> xpTitle = readUtf16LeString(bytes, tiffStart, count, valueOffsetPos, littleEndian)
        }
    }

    val gps = if (gpsIfdRel in 8L until (bytes.size - tiffStart).toLong()) {
        parseGpsIfd(bytes, tiffStart, (tiffStart + gpsIfdRel).toInt(), littleEndian)
    } else {
        null
    }

    var userComment: String? = null
    if (exifIfdRel in 8L until (bytes.size - tiffStart).toLong()) {
        forEachIfdEntry(bytes, tiffStart, (tiffStart + exifIfdRel).toInt(), littleEndian) { tag, _, count, valueOffsetPos ->
            if (tag == TAG_USER_COMMENT) {
                userComment = readUserComment(bytes, tiffStart, count, valueOffsetPos, littleEndian)
            }
        }
    }

    return ExifMetadata(
        gps = gps,
        description = description,
        userComment = userComment,
        xpTitle = xpTitle,
    )
}

fun placeCellKey(lat: Double, lon: Double): String {
    val latCell = floor(lat / PLACE_CELL_DEGREES).toInt()
    val lonCell = floor(lon / PLACE_CELL_DEGREES).toInt()
    return "$latCell:$lonCell"
}

fun resolvePlaceLabel(
    cellKey: String,
    lat: Double,
    lon: Double,
    gazetteer: List<GazetteerEntry> = emptyList(),
): String {
    if (gazetteer.isNotEmpty()) {
        var nearest: GazetteerEntry? = null
        var bestKm = GAZETTEER_MAX_KM
        for (entry in gazetteer) {
            val km = haversineKm(lat, lon, entry.lat, entry.lon)
            if (km <= bestKm) {
                bestKm = km
                nearest = entry
            }
        }
        if (nearest != null) return nearest.name
    }
    val latHemisphere = if (lat >= 0.0) "N" else "S"
    val lonHemisphere = if (lon >= 0.0) "E" else "W"
    return String.format(
        Locale.US,
        "%.2f\u00B0 %s, %.2f\u00B0 %s",
        abs(lat),
        latHemisphere,
        abs(lon),
        lonHemisphere,
    )
}

private fun parseGpsIfd(
    bytes: ByteArray,
    tiffStart: Int,
    ifdOffset: Int,
    littleEndian: Boolean,
): GeoPoint? {
    var latRef: String? = null
    var lonRef: String? = null
    var latValues: DoubleArray? = null
    var lonValues: DoubleArray? = null

    forEachIfdEntry(bytes, tiffStart, ifdOffset, littleEndian) { tag, type, count, valueOffsetPos ->
        when (tag) {
            TAG_GPS_LAT_REF -> latRef = readAsciiString(bytes, tiffStart, type, count, valueOffsetPos, littleEndian)
            TAG_GPS_LON_REF -> lonRef = readAsciiString(bytes, tiffStart, type, count, valueOffsetPos, littleEndian)
            TAG_GPS_LAT -> latValues = readRationalTriple(bytes, tiffStart, type, count, valueOffsetPos, littleEndian)
            TAG_GPS_LON -> lonValues = readRationalTriple(bytes, tiffStart, type, count, valueOffsetPos, littleEndian)
        }
    }

    val latDms = latValues ?: return null
    val lonDms = lonValues ?: return null
    val rawLat = latDms[0] + latDms[1] / 60.0 + latDms[2] / 3600.0
    val rawLon = lonDms[0] + lonDms[1] / 60.0 + lonDms[2] / 3600.0
    val lat = if (latRef?.startsWith("S", ignoreCase = true) == true) -rawLat else rawLat
    val lon = if (lonRef?.startsWith("W", ignoreCase = true) == true) -rawLon else rawLon

    if (!lat.isFinite() || !lon.isFinite()) return null
    if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) return null
    return GeoPoint(lat, lon)
}

private fun findTiffStart(bytes: ByteArray): Int? {
    if (bytes.size < 8) return null
    if (hasExifHeader(bytes, 0)) return 6
    if ((bytes[0] == 0x49.toByte() && bytes[1] == 0x49.toByte()) ||
        (bytes[0] == 0x4D.toByte() && bytes[1] == 0x4D.toByte())
    ) {
        return 0
    }
    if ((bytes[0].toInt() and 0xFF) != 0xFF || (bytes[1].toInt() and 0xFF) != 0xD8) return null

    var pos = 2
    while (pos + 1 < bytes.size) {
        if ((bytes[pos].toInt() and 0xFF) != 0xFF) return null
        while (pos < bytes.size && (bytes[pos].toInt() and 0xFF) == 0xFF) pos++
        if (pos >= bytes.size) return null
        val marker = bytes[pos++].toInt() and 0xFF
        if (marker == 0xDA || marker == 0xD9) return null
        if (marker == 0x01 || marker in 0xD0..0xD8) continue
        if (pos + 2 > bytes.size) return null
        val segmentLength = readU16(bytes, pos, littleEndian = false)
        if (segmentLength < 2) return null
        val payloadStart = pos + 2
        val nextPos = pos + segmentLength
        if (marker == 0xE1 && payloadStart + 6 <= bytes.size && hasExifHeader(bytes, payloadStart)) {
            return payloadStart + 6
        }
        if (nextPos > bytes.size) return null
        pos = nextPos
    }
    return null
}

private fun hasExifHeader(bytes: ByteArray, offset: Int): Boolean {
    if (offset + 6 > bytes.size) return false
    return bytes[offset] == 'E'.code.toByte() &&
        bytes[offset + 1] == 'x'.code.toByte() &&
        bytes[offset + 2] == 'i'.code.toByte() &&
        bytes[offset + 3] == 'f'.code.toByte() &&
        bytes[offset + 4] == 0.toByte() &&
        bytes[offset + 5] == 0.toByte()
}

private inline fun forEachIfdEntry(
    bytes: ByteArray,
    tiffStart: Int,
    ifdOffset: Int,
    littleEndian: Boolean,
    action: (tag: Int, type: Int, count: Int, valueOffsetPos: Int) -> Unit,
) {
    if (ifdOffset < tiffStart || ifdOffset + 2 > bytes.size) return
    val entryCount = readU16(bytes, ifdOffset, littleEndian)
    var pos = ifdOffset + 2
    for (i in 0 until entryCount) {
        if (pos + 12 > bytes.size) break
        val tag = readU16(bytes, pos, littleEndian)
        val type = readU16(bytes, pos + 2, littleEndian)
        val countLong = readU32(bytes, pos + 4, littleEndian)
        if (countLong in 0L..65_536L) {
            action(tag, type, countLong.toInt(), pos + 8)
        }
        pos += 12
    }
}

private fun readRationalTriple(
    bytes: ByteArray,
    tiffStart: Int,
    type: Int,
    count: Int,
    valueOffsetPos: Int,
    littleEndian: Boolean,
): DoubleArray? {
    if ((type != 5 && type != 10) || count < 3) return null
    val rel = readU32(bytes, valueOffsetPos, littleEndian)
    if (rel > Int.MAX_VALUE) return null
    val start = tiffStart + rel.toInt()
    if (start < tiffStart || start + 24 > bytes.size) return null
    val signed = type == 10
    val result = DoubleArray(3)
    for (i in 0 until 3) {
        val offset = start + i * 8
        val num = if (signed) readS32(bytes, offset, littleEndian).toDouble() else readU32(bytes, offset, littleEndian).toDouble()
        val den = if (signed) readS32(bytes, offset + 4, littleEndian).toDouble() else readU32(bytes, offset + 4, littleEndian).toDouble()
        if (den == 0.0) return null
        result[i] = num / den
    }
    return result
}

private fun readAsciiString(
    bytes: ByteArray,
    tiffStart: Int,
    type: Int,
    count: Int,
    valueOffsetPos: Int,
    littleEndian: Boolean,
): String? {
    if (type != 2 || count <= 0) return null
    val start = if (count <= 4) {
        valueOffsetPos
    } else {
        val rel = readU32(bytes, valueOffsetPos, littleEndian)
        if (rel > Int.MAX_VALUE) return null
        tiffStart + rel.toInt()
    }
    if (start < 0 || start >= bytes.size) return null
    val end = minOf(bytes.size, start + count)
    val raw = String(bytes, start, end - start, Charsets.UTF_8)
    return raw.substringBefore('\u0000').trim().ifEmpty { null }
}

private fun readUtf16LeString(
    bytes: ByteArray,
    tiffStart: Int,
    count: Int,
    valueOffsetPos: Int,
    littleEndian: Boolean,
): String? {
    if (count < 2) return null
    val start = if (count <= 4) {
        valueOffsetPos
    } else {
        val rel = readU32(bytes, valueOffsetPos, littleEndian)
        if (rel > Int.MAX_VALUE) return null
        tiffStart + rel.toInt()
    }
    if (start < 0 || start >= bytes.size) return null
    val length = minOf(count, bytes.size - start) and 1.inv()
    if (length <= 0) return null
    return String(bytes, start, length, Charset.forName("UTF-16LE"))
        .substringBefore('\u0000')
        .trim()
        .ifEmpty { null }
}

private fun readUserComment(
    bytes: ByteArray,
    tiffStart: Int,
    count: Int,
    valueOffsetPos: Int,
    littleEndian: Boolean,
): String? {
    if (count <= 8) return null
    val rel = readU32(bytes, valueOffsetPos, littleEndian)
    if (rel > Int.MAX_VALUE) return null
    val start = tiffStart + rel.toInt()
    if (start < tiffStart || start + 8 >= bytes.size) return null
    val length = minOf(count, bytes.size - start)
    val prefix = String(bytes, start, 8, Charsets.US_ASCII)
    val payloadStart = start + 8
    val payloadLen = length - 8
    val text = when {
        prefix.startsWith("UNICODE") -> String(
            bytes,
            payloadStart,
            payloadLen and 1.inv(),
            Charset.forName(if (littleEndian) "UTF-16LE" else "UTF-16BE"),
        )
        else -> String(bytes, payloadStart, payloadLen, Charsets.UTF_8)
    }
    return text.replace("\u0000", "").trim().ifEmpty { null }
}

private fun readU16(bytes: ByteArray, offset: Int, littleEndian: Boolean): Int {
    val b0 = bytes[offset].toInt() and 0xFF
    val b1 = bytes[offset + 1].toInt() and 0xFF
    return if (littleEndian) b0 or (b1 shl 8) else (b0 shl 8) or b1
}

private fun readU32(bytes: ByteArray, offset: Int, littleEndian: Boolean): Long {
    val b0 = (bytes[offset].toInt() and 0xFF).toLong()
    val b1 = (bytes[offset + 1].toInt() and 0xFF).toLong()
    val b2 = (bytes[offset + 2].toInt() and 0xFF).toLong()
    val b3 = (bytes[offset + 3].toInt() and 0xFF).toLong()
    return if (littleEndian) {
        b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    } else {
        (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }
}

private fun readS32(bytes: ByteArray, offset: Int, littleEndian: Boolean): Int =
    readU32(bytes, offset, littleEndian).toInt()

private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2.0) * sin(dLon / 2.0)
    return 2.0 * r * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
}
