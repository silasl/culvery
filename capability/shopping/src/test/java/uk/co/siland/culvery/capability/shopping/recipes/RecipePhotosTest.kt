package uk.co.siland.culvery.capability.shopping.recipes

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipePhotosTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFF336699.toInt())
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun sizeOf(jpeg: ByteArray): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        assertThat(bounds.outMimeType).isEqualTo("image/jpeg")
        return bounds.outWidth to bounds.outHeight
    }

    private fun files() = RecipePhotoFiles(File(folder.root, "photos"))

    @Test
    fun aWidePictureIsScaledToA320ShortSide() {
        val (width, height) = sizeOf(scalePhoto(png(1600, 900))!!)
        assertThat(height).isEqualTo(320)
        assertThat(width).isIn(568..570)
    }

    @Test
    fun aSmallPictureIsNotEnlarged() {
        assertThat(sizeOf(scalePhoto(png(200, 150))!!)).isEqualTo(200 to 150)
    }

    @Test
    fun aVeryLargePictureIsSampledDown() {
        assertThat(sampleSizeFor(7000, 7000)).isAtLeast(8)
        assertThat(sizeOf(scalePhoto(png(7000, 7000))!!)).isEqualTo(320 to 320)
    }

    @Test
    fun aLongThinPictureOverThePixelBudgetIsNull() {
        assertThat(sampleSizeFor(30000, 400)).isNull()
        val bitmap = Bitmap.createBitmap(30000, 400, Bitmap.Config.ALPHA_8)
        val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        assertThat(scalePhoto(bytes)).isNull()
    }

    @Test
    fun aLargePictureWithinTheBudgetAfterSamplingIsScaled() {
        assertThat(sampleSizeFor(6000, 4000)).isEqualTo(8)
        assertThat(sizeOf(scalePhoto(png(6000, 4000))!!)).isEqualTo(480 to 320)
    }

    @Test
    fun aSourceOverTheSourceBudgetIsNull() {
        assertThat(sampleSizeFor(20_000, 20_000)).isNull()
        assertThat(sampleSizeFor(6000, 4000)).isNotNull()
    }

    @Test
    fun theSampleSizeLeavesTheShortSideAtLeast320() {
        assertThat(sampleSizeFor(1600, 900)).isEqualTo(2)
        assertThat(sampleSizeFor(640, 640)).isEqualTo(2)
        assertThat(sampleSizeFor(639, 900)).isEqualTo(1)
        assertThat(sampleSizeFor(200, 150)).isEqualTo(1)
    }

    @Test
    fun bytesThatAreNotAPictureAreNull() {
        assertThat(scalePhoto("<html>not a picture</html>".toByteArray())).isNull()
    }

    @Test
    fun emptyBytesAreNull() {
        assertThat(scalePhoto(ByteArray(0))).isNull()
    }

    @Test
    fun writeThenFileHoldsTheBytes() = runTest {
        val photos = files()
        photos.write("recipe-1", byteArrayOf(1, 2, 3))
        assertThat(photos.file("recipe-1").readBytes()).isEqualTo(byteArrayOf(1, 2, 3))
        assertThat(photos.file("recipe-1").name).matches("[0-9a-f]{64}\\.jpg")
        assertThat(photos.file("recipe-1").parentFile!!.list()!!.toList()).containsExactly(photos.file("recipe-1").name)
    }

    @Test
    fun writingAgainReplacesTheFile() = runTest {
        val photos = files()
        photos.write("recipe-1", byteArrayOf(1))
        photos.write("recipe-1", byteArrayOf(2, 2))
        assertThat(photos.file("recipe-1").readBytes()).isEqualTo(byteArrayOf(2, 2))
    }

    @Test
    fun sweepDeletesFilesNotKept() = runTest {
        val photos = files()
        photos.write("a", byteArrayOf(1))
        photos.write("b", byteArrayOf(1))
        photos.sweep(emptySet())
        assertThat(photos.file("a").exists()).isFalse()
        assertThat(photos.file("b").exists()).isFalse()
    }

    @Test
    fun sweepLeavesKeptFiles() = runTest {
        val photos = files()
        photos.write("a", byteArrayOf(1))
        photos.write("b", byteArrayOf(1))
        photos.sweep(setOf("a"))
        assertThat(photos.file("a").exists()).isTrue()
        assertThat(photos.file("b").exists()).isFalse()
    }

    @Test
    fun deleteRemovesOnlyThatPhoto() = runTest {
        val photos = files()
        photos.write("a", byteArrayOf(1))
        photos.write("b", byteArrayOf(1))
        photos.delete("a")
        photos.delete("c")
        assertThat(photos.file("a").exists()).isFalse()
        assertThat(photos.file("b").exists()).isTrue()
    }

    @Test
    fun sweepWithNoFolderIsHarmless() = runTest {
        files().sweep(emptySet())
    }

    @Test
    fun twoIdsThatDifferOnlyByCaseGetTwoFiles() = runTest {
        val photos = files()
        photos.write("Abc", byteArrayOf(1))
        photos.write("abc", byteArrayOf(2))
        assertThat(photos.file("Abc").name).isNotEqualTo(photos.file("abc").name)
        assertThat(photos.file("Abc").readBytes()).isEqualTo(byteArrayOf(1))
        assertThat(photos.file("abc").readBytes()).isEqualTo(byteArrayOf(2))
    }
}
