package rs.rajofearth.galery.data

import android.app.ActivityManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal suspend fun loadEditablePhoto(context: Context, uri: Uri, maxEdge: Int): Bitmap {
    val request = ImageRequest.Builder(context)
        .data(uri)
        .size(maxEdge, maxEdge)
        .scale(Scale.FIT)
        .precision(Precision.INEXACT)
        .allowHardware(false)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .build()
    return when (val result = context.imageLoader.execute(request)) {
        is SuccessResult -> withContext(Dispatchers.Default) { result.image.toBitmap() }
        is ErrorResult -> throw IOException("Could not decode photo", result.throwable)
    }
}

internal fun Canvas.drawEditedPhoto(
    bitmap: Bitmap,
    edit: PhotoEdit,
    crop: PhotoCrop,
    frame: RectF,
    paint: Paint,
) {
    val checkpoint = save()
    translate(frame.centerX(), frame.centerY())
    scale(frame.width() / crop.width, frame.height() / crop.height)
    rotate(edit.angle)
    translate(-crop.roomX * edit.panX, -crop.roomY * edit.panY)
    if (edit.flipped) scale(-1f, 1f)
    rotate(edit.turns * 90f)
    translate(-bitmap.width / 2f, -bitmap.height / 2f)
    drawBitmap(bitmap, null, RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()), paint)
    restoreToCount(checkpoint)
}

internal enum class PhotoCopyFormat(
    val mimeType: String,
    val extension: String,
    val bitmapFormat: Bitmap.CompressFormat,
) {
    Jpeg("image/jpeg", "jpg", Bitmap.CompressFormat.JPEG),
    Png("image/png", "png", Bitmap.CompressFormat.PNG);

    companion object {
        fun forBitmap(bitmap: Bitmap) = if (bitmap.hasAlpha()) Png else Jpeg
    }
}

internal fun photoCopyName(displayName: String, format: PhotoCopyFormat): String {
    val stem = displayName.substringBeforeLast('.').replace('/', '_').replace('\\', '_').take(100).ifBlank { "Photo" }
    return "$stem-edited.${format.extension}"
}

internal suspend fun savePhotoCopy(
    context: Context,
    source: Uri,
    displayName: String,
    edit: PhotoEdit,
    format: PhotoCopyFormat,
    document: Uri?,
): Uri = withContext(Dispatchers.IO) {
    var staging: File? = null
    var committed = false
    try {
        val encoded = File.createTempFile("galery-edit-", ".tmp", context.cacheDir)
        staging = encoded
        val memory = context.getSystemService(ActivityManager::class.java)
        val edge = when {
            memory?.isLowRamDevice != false -> 2048
            memory.memoryClass >= 256 -> 4096
            else -> 3072
        }
        val bitmap = loadEditablePhoto(context, source, edge)
        val output = try {
            val crop = edit.crop(bitmap.width, bitmap.height)
            val width = crop.width.roundToInt().coerceAtLeast(1)
            val height = crop.height.roundToInt().coerceAtLeast(1)
            val rendered = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                Canvas(rendered).drawEditedPhoto(
                    bitmap, edit, crop, RectF(0f, 0f, width.toFloat(), height.toFloat()),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
                )
            } catch (t: Throwable) {
                rendered.recycle()
                throw t
            }
            rendered
        } finally {
            bitmap.recycle()
        }
        try {
            encoded.outputStream().buffered().use {
                if (!output.compress(format.bitmapFormat, 96, it)) throw IOException("Could not encode photo")
            }
        } finally {
            output.recycle()
        }
        coroutineContext.ensureActive()
        val uri = if (document != null) {
            writePhotoCopy(context, document, encoded)
            coroutineContext.ensureActive()
            document
        } else {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) throw IOException("No destination selected")
            publishPhotoCopy(context, photoCopyName(displayName, format), format, encoded)
        }
        committed = true
        uri
    } finally {
        staging?.delete()
        if (document != null && !committed) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, document) }
                .onFailure { Log.w("GaleryEdit", "Could not remove unfinished document", it) }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.Q)
private suspend fun publishPhotoCopy(context: Context, name: String, format: PhotoCopyFormat, staging: File): Uri {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Galery")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val uri = resolver.insert(collection, values) ?: throw IOException("Could not create a photo copy")
    var published = false
    try {
        writePhotoCopy(context, uri, staging)
        coroutineContext.ensureActive()
        val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        if (resolver.update(uri, ready, null, null) != 1) throw IOException("Could not publish the photo copy")
        published = true
        return uri
    } finally {
        if (!published) {
            runCatching { resolver.delete(uri, null, null) }
                .onFailure { Log.w("GaleryEdit", "Could not remove unfinished photo", it) }
        }
    }
}

private suspend fun writePhotoCopy(context: Context, uri: Uri, staging: File) {
    val output = context.contentResolver.openOutputStream(uri, "w") ?: throw IOException("No output stream")
    output.use { destination ->
        staging.inputStream().use { source ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                coroutineContext.ensureActive()
                val count = source.read(buffer)
                if (count < 0) break
                destination.write(buffer, 0, count)
            }
        }
    }
}
