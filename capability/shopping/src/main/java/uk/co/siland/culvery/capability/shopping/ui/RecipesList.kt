package uk.co.siland.culvery.capability.shopping.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.co.siland.culvery.capability.shopping.recipes.CANT_REACH
import uk.co.siland.culvery.capability.shopping.recipes.CLOSE
import uk.co.siland.culvery.capability.shopping.recipes.COOKING
import uk.co.siland.culvery.capability.shopping.recipes.COULDNT_READ
import uk.co.siland.culvery.capability.shopping.recipes.MAKE_RECIPES_LIST
import uk.co.siland.culvery.capability.shopping.recipes.READING
import uk.co.siland.culvery.capability.shopping.recipes.RECIPES
import uk.co.siland.culvery.capability.shopping.recipes.RecipeRow
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStatus
import uk.co.siland.culvery.capability.shopping.recipes.RecipesState
import uk.co.siland.culvery.capability.shopping.recipes.RecipesView
import uk.co.siland.culvery.capability.shopping.recipes.cookingDetails
import uk.co.siland.culvery.capability.shopping.recipes.recipeDetails
import uk.co.siland.culvery.capability.shopping.recipes.recipesEmpty
import uk.co.siland.culvery.capability.shopping.recipes.recipesHint
import uk.co.siland.culvery.capability.shopping.recipes.recipesListGone
import uk.co.siland.culvery.core.ui.ButtonSurface
import uk.co.siland.culvery.core.ui.ButtonTone
import uk.co.siland.culvery.core.ui.Culvery
import uk.co.siland.culvery.core.ui.HhBottomFade
import uk.co.siland.culvery.core.ui.HhButton
import uk.co.siland.culvery.core.ui.HhIcon
import uk.co.siland.culvery.core.ui.HhPageHeader
import uk.co.siland.culvery.core.ui.HhStatusLine
import uk.co.siland.culvery.core.ui.HhType
import uk.co.siland.culvery.core.ui.Icons
import uk.co.siland.culvery.core.ui.PageHeaderTokens
import uk.co.siland.culvery.core.ui.hhClickable
import uk.co.siland.culvery.core.ui.listRowCard

/** The Recipes list in the tab's place (24 §5.6); [onMakeList] asks for an Admin's PIN. */
@Composable
internal fun RecipesList(state: RecipesState, service: String, onOpen: (RecipeRow) -> Unit, onMakeList: () -> Unit, onClose: () -> Unit) {
    val c = Culvery.colors
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().testTag("recipes_list")) {
        HhPageHeader(
            title = RECIPES,
            subtitle = null,
            under = if (state.listGone || state.rows.isEmpty()) {
                null
            } else {
                { Text(recipesHint(service), style = PageHeaderTokens.subtitleStyle, color = c.mute, modifier = Modifier.testTag("recipes_hint")) }
            },
            trailing = { HhButton(CLOSE, onClose, Modifier.testTag("recipes_close"), on = ButtonSurface.Bg) },
        )
        if (state.listGone) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ShoppingDimens.addGap),
                modifier = Modifier.fillMaxWidth().padding(bottom = ShoppingDimens.cardGap),
            ) {
                HhStatusLine(recipesListGone(service), "recipes_gone", icon = Icons.WARNING, modifier = Modifier.weight(1f, fill = false))
                HhButton(MAKE_RECIPES_LIST, onMakeList, Modifier.testTag("recipes_make_list"), tone = ButtonTone.Primary, on = ButtonSurface.Bg)
            }
        }
        if (state.rows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().clip(card()).background(c.surf)) {
                Text(
                    recipesEmpty(service), style = HhType.body, color = c.mute,
                    modifier = Modifier.padding(ShoppingDimens.cardPaddingH, ShoppingDimens.cardPaddingV).testTag("recipes_empty"),
                )
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                DownThenAcross(
                    state.rows,
                    keyOf = { it.id },
                    modifier = Modifier.fillMaxSize().verticalScroll(scroll),
                ) { index, row -> RecipeCard(row, index, "recipe_row_$index") { onOpen(row) } }
                if (scroll.canScrollForward) HhBottomFade(c.bg, ShoppingDimens.listFade, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun RecipeCard(row: RecipeRow, index: Int, tag: String, onOpen: () -> Unit) {
    val c = Culvery.colors
    val side = ShoppingDimens.recipeCardHeight
    Row(
        modifier = Modifier
            .padding(bottom = ShoppingDimens.recipeCardGap)
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .listRowCard(c, minHeight = 0.dp)
            .testTag(tag)
            .hhClickable(onOpen),
    ) {
        RecipePhoto(row.photo, index, Modifier.width(side).fillMaxHeight())
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = side)
                .padding(horizontal = ShoppingDimens.recipeWordsPaddingH, vertical = ShoppingDimens.recipeWordsPaddingV),
        ) {
            val stillToBuy = row.stillToBuy?.takeIf { row.status == RecipeStatus.READY }
            if (stillToBuy != null) CookingTag("recipe_cooking_$index")
            Text(
                row.title, style = HhType.body.copy(fontSize = ShoppingDimens.recipeName, fontWeight = FontWeight.W600), color = c.ink,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            when (row.status) {
                RecipeStatus.READING -> Text(READING, style = HhType.secondary, color = c.mute, maxLines = 1)
                RecipeStatus.UNREADABLE, RecipeStatus.CANT_REACH -> Row(verticalAlignment = Alignment.CenterVertically) {
                    HhIcon(Icons.WARNING, size = ShoppingDimens.warning, tint = c.danger)
                    val words = if (row.status == RecipeStatus.UNREADABLE) COULDNT_READ else CANT_REACH
                    Text(words, style = HhType.secondary, color = c.danger, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
                }
                RecipeStatus.READY, RecipeStatus.EMPTY -> if (stillToBuy != null) {
                    CookingState(stillToBuy, row.unchecked, "recipe_state_$index")
                } else {
                    recipeDetails(row.serves, row.toBuy, row.unchecked)?.let { details ->
                        if (row.unchecked) {
                            NotCheckedDetails(details)
                        } else {
                            Text(details, style = HhType.secondary, color = c.mute, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            // The site is for the eye; TalkBack reads the name and the details.
            if (stillToBuy == null) row.site?.let {
                Text(
                    it, style = HhType.label.copy(fontWeight = FontWeight.W400), color = c.mute, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

@Composable
private fun CookingTag(tag: String) {
    val c = Culvery.colors
    Text(
        COOKING, style = HhType.label.copy(fontSize = ShoppingDimens.cookingTagText, fontWeight = FontWeight.W700), color = c.accent, maxLines = 1,
        modifier = Modifier
            .padding(bottom = ShoppingDimens.cookingTagGap)
            .clip(CircleShape)
            .background(c.accentSoft)
            .padding(ShoppingDimens.cookingTagPaddingH, ShoppingDimens.cookingTagPaddingV)
            .testTag(tag),
    )
}

/** How many items are still to buy, or Ready to cook in `accent` with a tick; Not checked takes the mark and `mute` of the other details lines. */
@Composable
private fun CookingState(stillToBuy: Int, unchecked: Boolean, tag: String) {
    val c = Culvery.colors
    val words = cookingDetails(stillToBuy, unchecked)
    when {
        unchecked -> NotCheckedDetails(words, Modifier.testTag(tag))
        stillToBuy > 0 -> Text(words, style = HhType.secondary, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag(tag))
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            HhIcon(Icons.CHECK, size = ShoppingDimens.warning, tint = c.accent, modifier = Modifier.padding(end = 4.dp))
            Text(words, style = HhType.secondary, color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag(tag))
        }
    }
}

/** The mark and [details] on two lines at most; one line centres on the mark as the other details lines do, and a second wraps under the first. */
@Composable
private fun NotCheckedDetails(details: String, textModifier: Modifier = Modifier) {
    val c = Culvery.colors
    val density = LocalDensity.current
    // The words' first line once they wrap; null while they fit on one.
    var firstLine by remember(details) { mutableStateOf<Dp?>(null) }
    val wrapped = firstLine
    Row(verticalAlignment = if (wrapped == null) Alignment.CenterVertically else Alignment.Top) {
        val mark = Modifier.padding(end = 4.dp)
        if (wrapped == null) {
            HhIcon(Icons.HELP, size = ShoppingDimens.warning, tint = c.mute, modifier = mark)
        } else {
            Box(contentAlignment = Alignment.Center, modifier = mark.heightIn(min = wrapped)) {
                HhIcon(Icons.HELP, size = ShoppingDimens.warning, tint = c.mute)
            }
        }
        Text(
            details, style = HhType.secondary, color = c.mute, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = textModifier,
            onTextLayout = { layout ->
                firstLine = if (layout.lineCount > 1) with(density) { (layout.getLineBottom(0) - layout.getLineTop(0)).toDp() } else null
            },
        )
    }
}

/** The recipe's kept picture cropped to fill the card's height, or a bowl on `surf2` when it has none or its file can't be drawn. Decorative: the name says which. */
@Composable
private fun RecipePhoto(file: File?, index: Int, modifier: Modifier) {
    val c = Culvery.colors
    val source = LocalRecipePhotoSource.current
    val image by produceState<ImageBitmap?>(null, file, source) { value = file?.let { source.load(it) } }
    Box(contentAlignment = Alignment.Center, modifier = modifier.background(c.surf2)) {
        val shown = image
        if (shown != null) {
            Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().testTag("recipe_photo_$index"))
        } else {
            HhIcon(Icons.SOUP_KITCHEN, size = ShoppingDimens.recipeBowl, tint = c.mute)
        }
    }
}

/** Where the list gets a card's picture; a test supplies its own. */
internal fun interface RecipePhotoSource {
    suspend fun load(file: File): ImageBitmap?
}

internal val LocalRecipePhotoSource = staticCompositionLocalOf<RecipePhotoSource> { FileRecipePhotos }

/** Decoded off the main thread each time a card is drawn (no cache); null when the file is missing or isn't a picture. */
internal val FileRecipePhotos = RecipePhotoSource { file ->
    withContext(Dispatchers.IO) {
        try {
            BitmapFactory.decodeFile(file.path)?.asImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }
}

/** The list as the tab's host shows it; nothing until the tablet's copy answers. */
@Composable
internal fun RecipesListHost(recipes: RecipesView, service: String, onOpen: (RecipeRow) -> Unit, onMakeList: () -> Unit, onClose: () -> Unit) {
    val state by recipes.state.collectAsStateWithLifecycle(null)
    RecipesList(state ?: return, service, onOpen, onMakeList, onClose)
}
