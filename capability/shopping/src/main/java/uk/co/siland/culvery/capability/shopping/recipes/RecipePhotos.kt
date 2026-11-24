package uk.co.siland.culvery.capability.shopping.recipes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Why a recipe has no photo; the name goes in the log. */
enum class PhotoMiss { NO_ADDRESS, PAGE, FETCH, DECODE, WRITE }

const val RECIPE_PHOTO_PX = 320
const val RECIPE_PHOTO_RETRY_MS = 7 * 24 * 60 * 60_000L

/** A page no reader could reach is asked for its photo again no sooner than this. */
const val RECIPE_PHOTO_UNREACHED_MS = 60 * 60_000L

/** A photo's page is read only while fewer than this many of the hour's reads are spent, so the rest are left for new recipes. */
const val RECIPE_PHOTO_READS_PER_HOUR = 7

private const val JPEG_QUALITY = 85

/** The most pixels a decode may produce, so a long thin picture cannot exhaust memory. */
const val RECIPE_PHOTO_MAX_DECODED_PIXELS = 4_000_000L

/** The most pixels a source picture may have: an interlaced PNG is held whole while it decodes, whatever the sample size. */
const val RECIPE_PHOTO_MAX_SOURCE_PIXELS = 50_000_000L

/** [bytes] as a JPEG whose short side is [RECIPE_PHOTO_PX], or the original's if that is smaller (never enlarged); null when they are not a picture, are too large to decode (see [sampleSizeFor]) or run out of memory. Not main-safe. */
internal fun scalePhoto(bytes: ByteArray): ByteArray? {
    if (bytes.isEmpty()) return null
    try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = sampleSizeFor(bounds.outWidth, bounds.outHeight) ?: return null
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val short = min(decoded.width, decoded.height)
        val scaled = if (short <= RECIPE_PHOTO_PX) {
            decoded
        } else {
            val ratio = RECIPE_PHOTO_PX.toDouble() / short
            Bitmap.createScaledBitmap(decoded, (decoded.width * ratio).roundToInt(), (decoded.height * ratio).roundToInt(), true)
        }
        val out = ByteArrayOutputStream()
        val written = scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        return if (written) out.toByteArray() else null
    } catch (_: RuntimeException) {
        return null
    } catch (_: OutOfMemoryError) {
        return null
    }
}

/** The largest power of two that leaves the short side at least [RECIPE_PHOTO_PX]; null if the source exceeds [RECIPE_PHOTO_MAX_SOURCE_PIXELS] or the decode would still exceed [RECIPE_PHOTO_MAX_DECODED_PIXELS]. */
internal fun sampleSizeFor(width: Int, height: Int): Int? {
    if (width.toLong() * height > RECIPE_PHOTO_MAX_SOURCE_PIXELS) return null
    val short = min(width, height)
    var sample = 1
    while (short / (sample * 2) >= RECIPE_PHOTO_PX) sample *= 2
    val pixels = (width / sample).toLong() * (height / sample)
    return sample.takeIf { pixels <= RECIPE_PHOTO_MAX_DECODED_PIXELS }
}

/** The scaled photos, one JPEG per recipe in the app's private files, named by the SHA-256 of the recipe's id so no name or case leaks into a path. */
@Singleton
class RecipePhotoFiles internal constructor(private val dir: File) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(File(context.filesDir, "recipe_photos"))

    /** Where [id]'s photo is or would be. */
    fun file(id: String): File = File(dir, name(id))

    /** Replaces [id]'s photo with [jpeg], so a reader never sees half a file. */
    suspend fun write(id: String, jpeg: ByteArray) {
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val target = file(id)
            val temp = File(dir, "${target.name}.tmp")
            temp.writeBytes(jpeg)
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** Deletes [id]'s photo, if it has one. */
    suspend fun delete(id: String) {
        withContext(Dispatchers.IO) { file(id).delete() }
    }

    /** Deletes every file that is not the photo of an id in [keep]. */
    suspend fun sweep(keep: Set<String>) = withContext(Dispatchers.IO) {
        val kept = keep.mapTo(HashSet(), ::name)
        dir.listFiles()?.forEach { if (it.name !in kept) it.delete() }
    }

    private val names = ConcurrentHashMap<String, String>()

    private fun name(id: String): String = names.getOrPut(id) {
        MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) } + ".jpg"
    }
}
