package uk.co.siland.culvery.capability.shopping

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import uk.co.siland.culvery.capability.shopping.recipes.PageRead

class SampleRecipesTest {
    @Test
    fun theSampleTraybakeHasAPhotoAddress() = runTest {
        val link = SAMPLE_RECIPES.first().second.lines().first()

        val read = SampleRecipeReader(sampleHouseholdPages()).read(link)

        val recipe = (read as PageRead.Found).recipes.single()
        assertThat(recipe.name).isEqualTo(SAMPLE_RECIPES.first().first)
        assertThat(recipe.ingredients).isNotEmpty()
        assertThat(recipe.photo).isEqualTo("https://example.com/photos/chicken-traybake.jpg")
    }
}
