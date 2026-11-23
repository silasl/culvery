package uk.co.siland.culvery.capability.shopping.recipes

import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecipeFilesTest {
    @get:Rule val folder = TemporaryFolder()

    private fun files(dir: File? = folder.root) = RecipeFiles({ dir }, Dispatchers.Unconfined)

    private fun write(name: String, text: String) = folder.newFile(name).also { it.writeText(text) }

    @Test
    fun aFileGivesItsTitleAndNote() = runTest {
        write("a.txt", "\n  Lentil pie  \nServes 4\n\nLentils (200g)\r\nCarrots (2)\n")

        assertThat(files().read()).containsExactly("Lentil pie" to "Serves 4\n\nLentils (200g)\nCarrots (2)")
        assertThat(files().any()).isTrue()
    }

    @Test
    fun aFileWithNoTitleIsSkipped() = runTest {
        write("blank.txt", " \n\n  \n")
        write("empty.txt", "")
        write("ok.txt", "Soup\nLeeks")

        assertThat(files().read().map { it.first }).containsExactly("Soup")
    }

    @Test
    fun noFolderIsEmpty() = runTest {
        assertThat(files(null).read()).isEmpty()
        assertThat(files(null).any()).isFalse()
        assertThat(files(File(folder.root, "missing")).read()).isEmpty()
    }

    @Test
    fun anOversizedFileIsSkipped() = runTest {
        write("big.txt", "Pie\n" + "x".repeat(RECIPE_FILE_MAX_BYTES))
        write("fits.txt", "Pie\n" + "x".repeat(NOTE_MAX_CHARS))

        assertThat(files().read().map { it.first }).containsExactly("Pie")
        assertThat(files().read().single().second).hasLength(NOTE_MAX_CHARS)
    }

    @Test
    fun aNoteJustOverTheLimitIsSkippedAndOneAtTheLimitIsRead() = runTest {
        write("over.txt", "Over\n" + "x".repeat(NOTE_MAX_CHARS + 1))
        write("at.txt", "At\n" + "x".repeat(NOTE_MAX_CHARS))

        val read = files().read()

        assertThat(read.map { it.first }).containsExactly("At")
        assertThat(read.single().second).hasLength(NOTE_MAX_CHARS)
    }

    @Test
    fun filesComeInNameOrderAndOnlyTxtFilesAreRead() = runTest {
        write("b.txt", "Second")
        write("a.txt", "First")
        write("c.md", "Not a recipe")
        folder.newFolder("sub.txt").resolve("x.txt").writeText("Nested")

        assertThat(files().read().map { it.first }).containsExactly("First", "Second").inOrder()
    }

    @Test
    fun aFileThatIsNotUtf8IsSkipped() = runTest {
        folder.newFile("bad.txt").writeBytes(byteArrayOf(0x50, 0xC3.toByte(), 0x28))
        write("good.txt", "Fine")

        assertThat(files().read().map { it.first }).containsExactly("Fine")
    }

    @Test
    fun atMostAHundredFilesAreRead() = runTest {
        repeat(RECIPE_FILES_MAX + 5) { write("r%03d.txt".format(it), "Dish $it") }

        val read = files().read()

        assertThat(read).hasSize(RECIPE_FILES_MAX)
        assertThat(read.last().first).isEqualTo("Dish ${RECIPE_FILES_MAX - 1}")
    }
}
