package uk.co.siland.culvery.capability.shopping.recipes

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributes
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val RECIPE_FILES_MAX = 100
const val RECIPE_FILE_MAX_BYTES = 16 * 1024

/** The starter recipes: text files in the tablet's `recipes` folder (24 §5.9). A file is read as data and never named or quoted anywhere. */
class RecipeFiles(private val folder: () -> File?, private val io: CoroutineDispatcher) {
    @Inject
    constructor(@ApplicationContext context: Context) :
        this({ context.getExternalFilesDir(null)?.resolve("recipes") }, Dispatchers.IO)

    /** Each readable `*.txt` file by name as its title and note; a file with no title, a note over [NOTE_MAX_CHARS], or that can't be read, is left out. */
    suspend fun read(): List<Pair<String, String>> = withContext(io) { files().mapNotNull(::readOne) }

    suspend fun any(): Boolean = withContext(io) { files().any { readOne(it) != null } }

    private fun files(): List<File> {
        val dir = folder()?.takeIf { it.isDirectory } ?: return emptyList()
        val names = try {
            dir.list { _, name -> name.endsWith(".txt") }?.sorted()?.take(RECIPE_FILES_MAX).orEmpty()
        } catch (_: SecurityException) {
            return emptyList()
        }
        return names.map { File(dir, it) }
    }

    private fun readOne(file: File): Pair<String, String>? = try {
        val path = file.toPath()
        val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        if (attributes.isRegularFile && attributes.size() <= RECIPE_FILE_MAX_BYTES) {
            // One byte more than the limit, in case the file grew since its size was read.
            val bytes = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS).use { it.readAtMost(RECIPE_FILE_MAX_BYTES + 1) }
            if (bytes.size <= RECIPE_FILE_MAX_BYTES) titleAndNote(decode(bytes))?.takeIf { it.second.length <= NOTE_MAX_CHARS } else null
        } else {
            null
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}

// InputStream.readNBytes needs API 33; minSdk is 29.
private fun InputStream.readAtMost(limit: Int): ByteArray {
    val buffer = ByteArray(limit)
    var filled = 0
    while (filled < limit) {
        val got = read(buffer, filled, limit - filled)
        if (got < 0) break
        filled += got
    }
    return buffer.copyOf(filled)
}

// Malformed UTF-8 throws CharacterCodingException, an IOException.
private fun decode(bytes: ByteArray): String =
    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")

private fun titleAndNote(text: String): Pair<String, String>? {
    val lines = text.lines()
    val at = lines.indexOfFirst { it.isNotBlank() }
    if (at < 0) return null
    return lines[at].trim() to lines.drop(at + 1).joinToString("\n").trim()
}
