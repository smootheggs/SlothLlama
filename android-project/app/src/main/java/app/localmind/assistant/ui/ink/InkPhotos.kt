package app.localmind.assistant.ui.ink

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import app.localmind.assistant.domain.ink.InkCodec
import app.localmind.assistant.domain.ink.InkPhoto
import app.localmind.assistant.domain.ink.InkRules
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * (2.76) Photos for photo layers. A picture you pick is read (at most [MAX_SOURCE] bytes),
 * turned the right way up, scaled to [InkRules.MAX_PHOTO_SIDE] on its longer side and written
 * again as JPEG: what's kept has none of the original file's details (no place, no camera, no
 * date). Photos are decoded with Android's own image decoder, never bigger than the note's
 * file says, and kept decoded in a small cache.
 */
object InkPhotos {
    /** The most of a picked file read: a big phone photo fits, a video or a huge scan doesn't. */
    private const val MAX_SOURCE = 40 * 1024 * 1024
    private const val QUALITY = 85

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    private fun key(p: InkPhoto) = "${p.id}:${p.jpeg.size}:${p.width}x${p.height}"

    /** [p] decoded (or from the cache), or null when it can't be. */
    fun bitmap(p: InkPhoto): Bitmap? {
        val k = key(p)
        cache.get(k)?.let { return it }
        if (!InkCodec.isJpeg(p.jpeg)) return null
        val decoded = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(p.jpeg))) { decoder, info, _ ->
                // Never bigger than the note says (nor the most a photo may be).
                val side = max(info.size.width, info.size.height)
                if (side > InkRules.MAX_PHOTO_SIDE) {
                    val k2 = InkRules.MAX_PHOTO_SIDE.toFloat() / side
                    decoder.setTargetSize((info.size.width * k2).roundToInt().coerceAtLeast(1), (info.size.height * k2).roundToInt().coerceAtLeast(1))
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull() ?: return null
        cache.put(k, decoded)
        return decoded
    }

    /** Why a picked picture couldn't come in. */
    class PhotoProblem(message: String) : Exception(message)

    /** The picture at [uri] as a photo for a note: read, turned upright, scaled, written again as JPEG. Off the main thread. */
    fun fromPicker(resolver: ContentResolver, uri: Uri): InkPhoto {
        val raw = resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_SOURCE) throw PhotoProblem("That picture is too big (over ${MAX_SOURCE / 1024 / 1024} MB).")
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: throw PhotoProblem("That picture couldn't be opened.")
        val bitmap = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(raw))) { decoder, info, _ ->
                val side = max(info.size.width, info.size.height)
                if (side > InkRules.MAX_PHOTO_SIDE) {
                    val k = InkRules.MAX_PHOTO_SIDE.toFloat() / side
                    decoder.setTargetSize((info.size.width * k).roundToInt().coerceAtLeast(1), (info.size.height * k).roundToInt().coerceAtLeast(1))
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull() ?: throw PhotoProblem("That file isn't a picture SlothLlama can read.")
        try {
            // JPEG has no see-through: a picture with it goes on white.
            val opaque = if (bitmap.hasAlpha()) {
                Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { o ->
                    android.graphics.Canvas(o).apply { drawColor(WHITE); drawBitmap(bitmap, 0f, 0f, null) }
                }
            } else bitmap
            val out = ByteArrayOutputStream()
            opaque.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            val jpeg = out.toByteArray()
            if (opaque !== bitmap) opaque.recycle()
            if (jpeg.size > InkRules.MAX_PHOTO_BYTES) throw PhotoProblem("That picture is too detailed to keep in a note.")
            return InkPhoto("P" + UUID.randomUUID().toString().replace("-", "").take(12), bitmap.width, bitmap.height, jpeg)
        } finally {
            bitmap.recycle()
        }
    }

    private const val WHITE = -1
    private const val CACHE_BYTES = 64 * 1024 * 1024
}
