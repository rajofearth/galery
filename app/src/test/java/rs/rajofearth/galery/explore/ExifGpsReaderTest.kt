package rs.rajofearth.galery.explore

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExifGpsReaderTest {
    @Test
    fun parsesLittleEndianJpegGpsNorthWest() {
        val jpeg = buildTestJpegExif(
            littleEndian = true,
            latRef = "N",
            latDms = intArrayOf(37, 46, 30),
            lonRef = "W",
            lonDms = intArrayOf(122, 25, 10),
            description = "Golden Gate Bridge",
        )

        val metadata = readExifMetadata(ByteArrayInputStream(jpeg))
        val gps = metadata.gps
        assertNotNull(gps)
        assertEquals(37.775, gps!!.lat, 0.001)
        assertEquals(-122.4194, gps.lon, 0.001)
        assertEquals("Golden Gate Bridge", metadata.description)
    }

    @Test
    fun parsesBigEndianJpegGpsSouthEast() {
        val jpeg = buildTestJpegExif(
            littleEndian = false,
            latRef = "S",
            latDms = intArrayOf(33, 52, 8),
            lonRef = "E",
            lonDms = intArrayOf(151, 12, 33),
        )

        val gps = parseExifGps(jpeg)
        assertNotNull(gps)
        assertEquals(-33.8689, gps!!.lat, 0.001)
        assertEquals(151.2092, gps.lon, 0.001)
    }

    @Test
    fun rejectsMalformedAndNonJpegPayloadsSafely() {
        assertNull(parseExifGps(byteArrayOf()))
        assertNull(parseExifGps("not a jpeg".toByteArray()))
        assertNull(parseExifGps(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0x00, 0x04)))
    }

    @Test
    fun quantizesNearbyPointsIntoSamePlaceCell() {
        val cellA = placeCellKey(37.7749, -122.4194)
        val cellB = placeCellKey(37.7801, -122.4112)
        val cellFar = placeCellKey(34.0522, -118.2437)

        assertEquals(cellA, cellB)
        assertNotEquals(cellA, cellFar)
    }

    @Test
    fun resolvesGazetteerPlaceOrCoordinateLabel() {
        val gazetteer = listOf(
            GazetteerEntry("San Francisco", 37.7749, -122.4194),
            GazetteerEntry("Tokyo", 35.6762, 139.6503),
        )

        assertEquals(
            "San Francisco",
            resolvePlaceLabel(placeCellKey(37.78, -122.42), 37.78, -122.42, gazetteer),
        )
        assertEquals(
            "37.78\u00B0 N, 122.42\u00B0 W",
            resolvePlaceLabel(placeCellKey(37.78, -122.42), 37.78, -122.42, emptyList()),
        )
        assertEquals(
            "33.87\u00B0 S, 151.21\u00B0 E",
            resolvePlaceLabel(placeCellKey(-33.87, 151.21), -33.87, 151.21, gazetteer),
        )
    }

    private fun buildTestJpegExif(
        littleEndian: Boolean,
        latRef: String,
        latDms: IntArray,
        lonRef: String,
        lonDms: IntArray,
        description: String? = null,
    ): ByteArray {
        val tiff = ByteArrayOutputStream()
        fun writeU16(v: Int) {
            if (littleEndian) {
                tiff.write(v and 0xFF)
                tiff.write((v ushr 8) and 0xFF)
            } else {
                tiff.write((v ushr 8) and 0xFF)
                tiff.write(v and 0xFF)
            }
        }
        fun writeU32(v: Int) {
            if (littleEndian) {
                tiff.write(v and 0xFF)
                tiff.write((v ushr 8) and 0xFF)
                tiff.write((v ushr 16) and 0xFF)
                tiff.write((v ushr 24) and 0xFF)
            } else {
                tiff.write((v ushr 24) and 0xFF)
                tiff.write((v ushr 16) and 0xFF)
                tiff.write((v ushr 8) and 0xFF)
                tiff.write(v and 0xFF)
            }
        }
        fun writeEntry(tag: Int, type: Int, count: Int, valueOrOffset: Int) {
            writeU16(tag)
            writeU16(type)
            writeU32(count)
            writeU32(valueOrOffset)
        }
        fun writeInlineAscii2(tag: Int, ref: String) {
            writeU16(tag)
            writeU16(2)
            writeU32(2)
            tiff.write(ref[0].code)
            tiff.write(0)
            tiff.write(0)
            tiff.write(0)
        }

        // TIFF header (8 bytes)
        if (littleEndian) {
            tiff.write('I'.code)
            tiff.write('I'.code)
        } else {
            tiff.write('M'.code)
            tiff.write('M'.code)
        }
        writeU16(42)
        writeU32(8) // IFD0 offset

        val descBytes = description?.let { (it + "\u0000").toByteArray(Charsets.UTF_8) }
        val ifd0Count = if (descBytes != null) 2 else 1
        val ifd0Size = 2 + ifd0Count * 12 + 4
        val descOffset = 8 + ifd0Size
        val gpsIfdOffset = descOffset + (descBytes?.size ?: 0)
        val gpsIfdSize = 2 + 4 * 12 + 4
        val latValuesOffset = gpsIfdOffset + gpsIfdSize
        val lonValuesOffset = latValuesOffset + 24

        // IFD0
        writeU16(ifd0Count)
        if (descBytes != null) {
            writeEntry(0x010E, 2, descBytes.size, descOffset)
        }
        writeEntry(0x8825, 4, 1, gpsIfdOffset)
        writeU32(0) // next IFD

        if (descBytes != null) tiff.write(descBytes)

        // GPS IFD
        writeU16(4)
        writeInlineAscii2(0x0001, latRef)
        writeEntry(0x0002, 5, 3, latValuesOffset)
        writeInlineAscii2(0x0003, lonRef)
        writeEntry(0x0004, 5, 3, lonValuesOffset)
        writeU32(0)

        // Latitude rationals (deg, min, sec)
        for (v in latDms) {
            writeU32(v)
            writeU32(1)
        }
        // Longitude rationals (deg, min, sec)
        for (v in lonDms) {
            writeU32(v)
            writeU32(1)
        }

        val tiffBytes = tiff.toByteArray()
        val app1PayloadLen = 6 + tiffBytes.size
        val segmentLen = app1PayloadLen + 2

        val jpeg = ByteArrayOutputStream()
        jpeg.write(0xFF)
        jpeg.write(0xD8) // SOI
        jpeg.write(0xFF)
        jpeg.write(0xE1) // APP1
        jpeg.write((segmentLen ushr 8) and 0xFF)
        jpeg.write(segmentLen and 0xFF)
        jpeg.write("Exif\u0000\u0000".toByteArray(Charsets.US_ASCII))
        jpeg.write(tiffBytes)
        jpeg.write(0xFF)
        jpeg.write(0xD9) // EOI
        return jpeg.toByteArray()
    }
}
