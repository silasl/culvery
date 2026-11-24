package uk.co.siland.culvery.di

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.ByteArrayOutputStream
import java.time.Duration
import java.time.Instant
import javax.inject.Singleton
import uk.co.siland.culvery.capability.shopping.SAMPLE_RECIPES
import uk.co.siland.culvery.capability.shopping.SAMPLE_TRAYBAKE_PHOTO
import uk.co.siland.culvery.capability.shopping.SampleRecipeReader
import uk.co.siland.culvery.capability.shopping.SampleShoppingProvider
import uk.co.siland.culvery.capability.shopping.ShoppingProvider
import uk.co.siland.culvery.capability.shopping.sampleHouseholdPages
import uk.co.siland.culvery.capability.shopping.recipes.RecipePageReader
import uk.co.siland.culvery.capability.shopping.recipes.RecipeSource
import uk.co.siland.culvery.core.plugin.WallClock

/** Debug builds only: a shopping list in memory, so the walkthrough needs no Google account (10 §4.10). */
@Module
@InstallIn(SingletonComponent::class)
object SampleShoppingModule {
    /** Ticked on different days, so Butter is learned three times and Bananas twice. */
    private val HISTORY = listOf("Butter" to 2L, "Bananas" to 4L, "Bin bags" to 6L, "Tea bags" to 8L, "Butter" to 9L, "Bananas" to 11L, "Butter" to 16L)

    @Provides
    @Singleton
    fun sample(clock: WallClock): SampleShoppingProvider {
        val provider = SampleShoppingProvider(open = listOf("Milk", "Bread", "Eggs"), clock = clock)
        val now = clock.nowMillis()
        HISTORY.forEach { (text, daysAgo) -> provider.tickedOn(text, Instant.ofEpochMilli(now).minus(Duration.ofDays(daysAgo))) }
        SAMPLE_RECIPES.forEach { (title, note) -> provider.recipeFromAPhone(title, note) }
        return provider
    }

    @Provides
    @IntoSet
    fun asProvider(sample: SampleShoppingProvider): ShoppingProvider = sample

    @Provides
    @IntoSet
    fun asRecipeSource(sample: SampleShoppingProvider): RecipeSource = sample

    /** Answers the sample's unreadable recipe itself, before the web reader (readers go by class name), so it is never fetched. */
    @Provides
    @IntoSet
    fun asPageReader(): RecipePageReader = SampleRecipeReader(sampleHouseholdPages(), DrawnPhotos())
}

/** Holds one picture, drawn the first time it is asked for so start-up draws nothing. */
private class DrawnPhotos : HashMap<String, ByteArray>() {
    private val traybake by lazy { warmGradientJpeg() }

    override fun get(key: String): ByteArray? = if (key == SAMPLE_TRAYBAKE_PHOTO) traybake else super.get(key)
}

private fun warmGradientJpeg(): ByteArray {
    val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
    val paint = Paint().apply { shader = LinearGradient(0f, 0f, 640f, 480f, 0xFFF2B35A.toInt(), 0xFFC4572B.toInt(), Shader.TileMode.CLAMP) }
    Canvas(bitmap).drawRect(0f, 0f, 640f, 480f, paint)
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}
