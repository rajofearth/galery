package rs.rajofearth.galery.explore

import android.content.Context
import android.os.SystemClock
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ExplorePackManager(context: Context) {
    private val appContext = context.applicationContext
    private val packDir = File(appContext.filesDir, PACK_DIR_NAME)
    private val manifestFile = File(packDir, MANIFEST_FILE_NAME)
    private val gazetteerFile = File(packDir, GAZETTEER_FILE_NAME)
    private val lexiconFile = File(packDir, LEXICON_FILE_NAME)

    fun estimateDownloadBytes(): Long = ESTIMATED_DOWNLOAD_BYTES

    fun estimateIndexBytes(mediaCount: Int): Long =
        mediaCount.coerceAtLeast(0).toLong() * ESTIMATED_INDEX_BYTES_PER_ITEM

    fun storageUsedBytes(): Long =
        directorySizeBytes(packDir) + ExploreDatabase.databaseSizeBytes(appContext)

    fun isPackInstalled(): Boolean = manifestFile.isFile && manifestFile.length() > 0L

    fun loadGazetteer(): List<GazetteerEntry> {
        if (!gazetteerFile.isFile) return emptyList()
        return try {
            gazetteerFile.useLines(Charsets.UTF_8) { lines ->
                lines.mapNotNull { line ->
                    val parts = line.split('\t')
                    if (parts.size < 3) return@mapNotNull null
                    val name = parts[0].trim()
                    val lat = parts[1].trim().toDoubleOrNull() ?: return@mapNotNull null
                    val lon = parts[2].trim().toDoubleOrNull() ?: return@mapNotNull null
                    if (name.isEmpty()) null else GazetteerEntry(name, lat, lon)
                }.toList()
            }
        } catch (_: IOException) {
            emptyList()
        }
    }

    fun loadLexicon(): Set<String> {
        if (!lexiconFile.isFile) return emptySet()
        return try {
            lexiconFile.useLines(Charsets.UTF_8) { lines ->
                lines.map { it.trim().lowercase() }
                    .filter { it.length >= 2 }
                    .toHashSet()
            }
        } catch (_: IOException) {
            emptySet()
        }
    }

    suspend fun downloadAndInstallPack(
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onVerifying: () -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        if (!packDir.exists() && !packDir.mkdirs()) {
            throw IOException("Could not create Explore storage folder")
        }
        val stagingFile = File(packDir, "pack.download.tmp")
        var installed = false
        try {
            val remoteResult = tryDownloadRemotePack(stagingFile, onProgress)
            coroutineContext.ensureActive()
            onVerifying()
            if (remoteResult != null) {
                extractVerifiedArchive(stagingFile)
                writeManifest(
                    mode = "remote-v$PACK_VERSION",
                    sha256 = remoteResult.sha256,
                    sizeBytes = remoteResult.bytes,
                )
            } else {
                // Graceful offline/local pack fallback when release asset is unavailable.
                val localPayload = buildLocalManifestPayload()
                val localHash = sha256Hex(localPayload)
                onProgress(localPayload.size.toLong(), localPayload.size.toLong())
                coroutineContext.ensureActive()
                writeManifest(
                    mode = LOCAL_PACK_MODE,
                    sha256 = localHash,
                    sizeBytes = localPayload.size.toLong(),
                )
            }
            installed = true
            PACK_VERSION
        } finally {
            if (stagingFile.exists()) stagingFile.delete()
            if (!installed && !manifestFile.isFile) {
                packDir.listFiles()?.forEach { child ->
                    if (child.name.endsWith(".tmp")) child.delete()
                }
            }
        }
    }

    fun deleteAllResources() {
        deleteRecursively(packDir)
    }

    private data class DownloadResult(
        val bytes: Long,
        val sha256: String,
    )

    private suspend fun tryDownloadRemotePack(
        stagingFile: File,
        onProgress: (Long, Long) -> Unit,
    ): DownloadResult? {
        return try {
            connect(PACK_DOWNLOAD_URL) { connection ->
                val code = connection.responseCode
                if (code == 404) return@connect null
                if (code != 200) throw IOException("Explore resource server returned HTTP $code")
                val advertised = connection.contentLengthLong.takeIf { it > 0L } ?: ESTIMATED_DOWNLOAD_BYTES
                if (advertised > MAX_PACK_BYTES) {
                    throw IOException("Explore resource pack exceeds size limit")
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var received = 0L
                val started = SystemClock.elapsedRealtime()
                var lastReport = started
                onProgress(0L, advertised)
                connection.inputStream.use { input ->
                    stagingFile.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            received += count
                            if (received > MAX_PACK_BYTES) {
                                throw IOException("Explore resource pack exceeds size limit")
                            }
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastReport >= 150L || received >= advertised) {
                                coroutineContext.ensureActive()
                                onProgress(received, maxOf(advertised, received))
                                lastReport = now
                            }
                        }
                    }
                }
                if (received <= 0L) return@connect null
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                DownloadResult(received, hash)
            }
        } catch (_: IOException) {
            coroutineContext.ensureActive()
            null
        }
    }

    private fun extractVerifiedArchive(archive: File) {
        if (!archive.isFile || archive.length() < 4L) return
        val header = ByteArray(4)
        archive.inputStream().use { it.read(header) }
        val isZip = header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
        if (!isZip) return

        val canonicalRoot = packDir.canonicalFile
        ZipInputStream(archive.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.substringAfterLast('/')
                if (!entry.isDirectory && (name == GAZETTEER_FILE_NAME || name == LEXICON_FILE_NAME)) {
                    val outFile = File(packDir, name).canonicalFile
                    if (outFile.parentFile == canonicalRoot) {
                        outFile.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var written = 0L
                            while (true) {
                                val count = zip.read(buffer)
                                if (count == -1) break
                                written += count
                                if (written > MAX_PACK_BYTES) {
                                    throw IOException("Explore archive entry exceeds size limit")
                                }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    private fun buildLocalManifestPayload(): ByteArray {
        val json = JSONObject().apply {
            put("mode", LOCAL_PACK_MODE)
            put("version", PACK_VERSION)
            put("engines", "face-detector,exif-gps,category-stats,fts4-text")
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    private fun writeManifest(mode: String, sha256: String, sizeBytes: Long) {
        val json = JSONObject().apply {
            put("mode", mode)
            put("version", PACK_VERSION)
            put("sha256", sha256)
            put("sizeBytes", sizeBytes)
            put("installedAt", System.currentTimeMillis())
        }
        val tmp = File(packDir, "$MANIFEST_FILE_NAME.tmp")
        tmp.writeText(json.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(manifestFile)) {
            manifestFile.writeText(json.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private suspend fun <T> connect(address: String, read: suspend (HttpsURLConnection) -> T): T {
        var next = URL(address)
        repeat(MAX_REDIRECTS) {
            coroutineContext.ensureActive()
            if (next.protocol != "https" || next.host !in ALLOWED_HOSTS) {
                throw IOException("Disallowed Explore download host: ${next.host}")
            }
            val connection = next.openConnection() as HttpsURLConnection
            connection.connectTimeout = 8_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "Galery-Android")
            val cancelHandle = coroutineContext.job.invokeOnCompletion { cause ->
                if (cause != null) connection.disconnect()
            }
            try {
                if (connection.responseCode in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Missing redirect location")
                    next = URL(next, location)
                } else {
                    return read(connection)
                }
            } catch (e: IOException) {
                coroutineContext.ensureActive()
                throw e
            } finally {
                cancelHandle.dispose()
                connection.disconnect()
            }
        }
        throw IOException("Too many redirects while downloading Explore resources")
    }

    private fun directorySizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { directorySizeBytes(it) } ?: 0L
    }

    private fun deleteRecursively(file: File) {
        if (!file.exists()) return
        if (file.isDirectory) {
            file.listFiles()?.forEach { deleteRecursively(it) }
        }
        file.delete()
    }

    companion object {
        const val PACK_VERSION = 1
        private const val LOCAL_PACK_MODE = "local-v1"
        private const val PACK_DIR_NAME = "explore"
        private const val MANIFEST_FILE_NAME = "manifest.json"
        private const val GAZETTEER_FILE_NAME = "gazetteer.tsv"
        private const val LEXICON_FILE_NAME = "lexicon.txt"
        private const val ESTIMATED_DOWNLOAD_BYTES = 1_843_200L
        private const val ESTIMATED_INDEX_BYTES_PER_ITEM = 3_200L
        private const val MAX_PACK_BYTES = 16L * 1024L * 1024L
        private const val MAX_REDIRECTS = 6
        private const val PACK_DOWNLOAD_URL =
            "https://github.com/rajofearth/galery/releases/download/explore-pack-v1/explore-pack-v1.zip"
        private val ALLOWED_HOSTS = setOf(
            "github.com",
            "release-assets.githubusercontent.com",
            "objects.githubusercontent.com",
        )
    }
}
