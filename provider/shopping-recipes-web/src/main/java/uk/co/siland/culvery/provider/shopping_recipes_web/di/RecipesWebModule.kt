package uk.co.siland.culvery.provider.shopping_recipes_web.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import uk.co.siland.culvery.capability.shopping.recipes.RecipePageReader
import uk.co.siland.culvery.provider.shopping_recipes_web.WebRecipeReader

@Module
@InstallIn(SingletonComponent::class)
abstract class RecipesWebModule {
    @Binds
    @IntoSet
    abstract fun reader(impl: WebRecipeReader): RecipePageReader
}
