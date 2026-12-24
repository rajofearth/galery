package rs.rajofearth.galery.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.SystemClock
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.coroutines.coroutineContext

internal const val GALERY_SOURCE_URL = "https://github.com/rajofearth/galery"

private const val LATEST_RELEASE_URL = "https://api.github.com/repos/rajofearth/galery/releases/latest"
private const val MAX_APK_BYTES = 8 * 1024 * 1024
private const val MAX_METADATA_BYTES = 128 * 1024
private const val STALE_APK_MS = 60 * 60 * 1000L

internal data class GaleryRelease(
    val version: String,
    val url: String,
    val size: Int,
    val sha256: String,
    val notes: String,
)

internal data class UpdateDownloadProgress(val bytes: Int, val bytesPerSecond: Long = 0)

class GaleryUpdateFiles : FileProvider()

internal class ReleaseUpdater(private val context: Context) {
    private val apk = File(context.cacheDir, "updates/galery.apk")
    private val pm get() = context.packageManager
    val versionName: String get() = installed().versionName.orEmpty()

    suspend fun latest(): GaleryRelease? = withContext(Dispatchers.IO) {
        connect(LATEST_RELEASE_URL) { response ->
            if (response.responseCode == 404) return@connect null
            response.requireSuccess()
            val bytes = response.inputStream.use { it.readNBytesCompat(MAX_METADATA_BYTES + 1) }
            if (bytes.size > MAX_METADATA_BYTES) throw IOException("Release metadata is too large")
            val release = JSONObject(bytes.toString(Charsets.UTF_8))
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) return@connect null
            val version = release.getString("tag_name").removePrefix("v")
            if (!isNewerRelease(version, versionName)) return@connect null
            val assets = release.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = "galery-$version.apk"
                if (asset.optString("state") != "uploaded" || asset.optString("name") != name) continue
                val url = "$GALERY_SOURCE_URL/releases/download/${release.getString("tag_name")}/$name"
                val size = asset.optLong("size")
                val sha256 = asset.optString("digest").removePrefix("sha256:")
                if (asset.optString("browser_download_url") != url ||
                    size !in 1L..MAX_APK_BYTES.toLong() || !sha256.matches(Regex("[0-9a-fA-F]{64}"))
                ) throw IOException("Invalid release asset")
                return@connect GaleryRelease(version, url, size.toInt(), sha256, release.optString("body").take(12_000))
            }
            throw IOException("Release has no Galery APK")
        }
    }

    suspend fun download(
        release: GaleryRelease,
        onProgress: (UpdateDownloadProgress) -> Unit,
        onVerifying: () -> Unit,
    ) = withContext(Dispatchers.IO) {
        var ready = false
        try {
            apk.parentFile?.mkdirs()
            val digest = MessageDigest.getInstance("SHA-256")
            val job = coroutineContext
            connect(release.url) { response ->
                response.requireSuccess()
                response.inputStream.use { input ->
                    apk.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var received = 0
                        val started = SystemClock.elapsedRealtime()
                        var lastReport = started
                        while (true) {
                            job.ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            received += count
                            if (received > release.size) throw IOException("APK is larger than advertised")
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastReport >= 250 || received == release.size) {
                                job.ensureActive()
                                onProgress(UpdateDownloadProgress(received, received * 1000L / (now - started).coerceAtLeast(1)))
                                lastReport = now
                            }
                        }
                        if (received != release.size) throw IOException("Incomplete APK")
                    }
                }
            }
            job.ensureActive()
            onVerifying()
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!hash.equals(release.sha256, ignoreCase = true)) throw IOException("APK checksum differs")
            verifyPackage(release.version)
            FileProvider.getUriForFile(context, "${context.packageName}.updates", apk).also { ready = true }
        } finally {
            if (!ready) deleteDownload()
        }
    }

    fun deleteDownload() {
        apk.delete()
    }

    fun discardStaleDownload() {
        if (!apk.isFile) return
        if (System.currentTimeMillis() - apk.lastModified() > STALE_APK_MS ||
            archiveInfo(apk.path, 0)?.versionName == versionName
        ) deleteDownload()
    }

    private fun signingFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
    }

    private fun installed(): PackageInfo {
        val flags = signingFlags()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, flags)
        }
    }

    private fun archiveInfo(path: String, flags: Int): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, flags)
        }

    private fun verifyPackage(version: String) {
        val candidate = archiveInfo(apk.path, signingFlags())
            ?: throw IOException("Unreadable APK")
        val current = installed()
        val signatures = current.signersCompat()
        if (candidate.packageName != context.packageName || candidate.versionName != version ||
            candidate.versionCodeCompat() <= current.versionCodeCompat() || signatures.isEmpty() ||
            candidate.signersCompat() != signatures
        ) throw IOException("APK does not match the installed Galery")
    }
}

private fun PackageInfo.versionCodeCompat(): Long = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    longVersionCode
} else {
    @Suppress("DEPRECATION")
    versionCode.toLong()
}

private fun PackageInfo.signersCompat(): Set<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    signingInfo?.apkContentsSigners.orEmpty().toSet()
} else {
    @Suppress("DEPRECATION")
    signatures.orEmpty().toSet()
}

internal fun isNewerRelease(candidate: String, installed: String): Boolean {
    val pattern = Regex("[0-9]+\\.[0-9]+\\.[0-9]+")
    if (!candidate.matches(pattern) || !installed.matches(pattern)) return false
    val newer = candidate.split('.').map { it.toIntOrNull() ?: return false }
    val current = installed.split('.').map { it.toIntOrNull() ?: return false }
    for (i in 0..2) if (newer[i] != current[i]) return newer[i] > current[i]
    return false
}

private suspend fun <T> connect(address: String, read: suspend (HttpsURLConnection) -> T): T {
    var next = URL(address)
    repeat(6) {
        coroutineContext.ensureActive()
        if (next.protocol != "https" || next.host !in setOf(
                "api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com",
            )
        ) throw IOException("Unexpected update host")
        val connection = next.openConnection() as HttpsURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 15000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("User-Agent", "Galery-Android")
        val cancelHandle = coroutineContext.job.invokeOnCompletion { cause ->
            if (cause != null) connection.disconnect()
        }
        try {
            if (connection.responseCode in 300..399) {
                next = URL(next, connection.getHeaderField("Location") ?: throw IOException("Missing redirect"))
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
    throw IOException("Too many update redirects")
}

private fun HttpsURLConnection.requireSuccess() {
    if (responseCode != 200) throw IOException("GitHub returned HTTP $responseCode")
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val bytes = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (bytes.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - bytes.size()))
        if (count == -1) break
        bytes.write(buffer, 0, count)
    }
    return bytes.toByteArray()
}
