package uk.co.siland.culvery.capability.shopping.ui

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The list's own source of a card's picture, run against real files. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipePhotoSourceTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun theFileSourceIsNullForAMissingFile() = runTest {
        assertThat(FileRecipePhotos.load(File(folder.root, "missing.jpg"))).isNull()
    }

    @Test
    fun theFileSourceIsNullForJunkBytes() = runTest {
        val file = folder.newFile("junk.jpg").apply { writeBytes(ByteArray(200) { (it * 7).toByte() }) }

        assertThat(FileRecipePhotos.load(file)).isNull()
    }

    @Test
    fun theFileSourceIsNullForAnEmptyFile() = runTest {
        assertThat(FileRecipePhotos.load(folder.newFile("empty.jpg"))).isNull()
    }

    @Test
    fun theFileSourceDecodesARealPicture() = runTest {
        val bitmap = Bitmap.createBitmap(40, 24, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF6B8F4E.toInt()) }
        val jpeg = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        val file = folder.newFile("real.jpg").apply { writeBytes(jpeg) }

        val image = FileRecipePhotos.load(file)!!

        assertThat(image.width).isEqualTo(40)
        assertThat(image.height).isEqualTo(24)
    }
}
