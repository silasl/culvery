package uk.co.siland.culvery.capability.shopping.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uk.co.siland.culvery.capability.shopping.recipes.CANT_REACH
import uk.co.siland.culvery.capability.shopping.recipes.CLOSE
import uk.co.siland.culvery.capability.shopping.recipes.COULDNT_READ
import uk.co.siland.culvery.capability.shopping.recipes.MAKE_RECIPES_LIST
import uk.co.siland.culvery.capability.shopping.recipes.READING
import uk.co.siland.culvery.capability.shopping.recipes.RECIPES
import uk.co.siland.culvery.capability.shopping.recipes.RecipeRow
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStatus
import uk.co.siland.culvery.capability.shopping.recipes.RecipesState
import uk.co.siland.culvery.capability.shopping.recipes.RecipesView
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
        Box(Modifier.weight(1f).fillMaxWidth().clip(card()).background(c.surf)) {
            if (state.rows.isEmpty()) {
                Text(
                    recipesEmpty(service), style = HhType.body, color = c.mute,
                    modifier = Modifier.padding(ShoppingDimens.cardPaddingH, ShoppingDimens.cardPaddingV).testTag("recipes_empty"),
                )
            }
            DownThenAcross(
                state.rows,
                keyOf = { it.id },
                modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(ShoppingDimens.cardPaddingH, ShoppingDimens.cardPaddingV),
            ) { index, row -> RecipeListRow(row, "recipe_row_$index") { onOpen(row) } }
            if (scroll.canScrollForward) HhBottomFade(c.surf, ShoppingDimens.listFade, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun RecipeListRow(row: RecipeRow, tag: String, onOpen: () -> Unit) {
    val c = Culvery.colors
    val style = HhType.body.copy(fontSize = ShoppingDimens.itemName)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ShoppingDimens.circleGap),
        modifier = Modifier
            .fillMaxWidth()
            .height(ShoppingDimens.itemHeight)
            .clip(RoundedCornerShape(ShoppingDimens.itemRadius))
            .testTag(tag)
            .hhClickable(onOpen),
    ) {
        Text(row.title, style = style, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        when (row.status) {
            RecipeStatus.READING -> Text(READING, style = style, color = c.mute, maxLines = 1)
            RecipeStatus.UNREADABLE, RecipeStatus.CANT_REACH -> {
                HhIcon(Icons.WARNING, size = ShoppingDimens.warning, tint = c.danger)
                val words = if (row.status == RecipeStatus.UNREADABLE) COULDNT_READ else CANT_REACH
                Text(words, style = style, color = c.danger, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RecipeStatus.READY, RecipeStatus.EMPTY -> Unit
        }
    }
}

/** The list as the tab's host shows it; nothing until the tablet's copy answers. */
@Composable
internal fun RecipesListHost(recipes: RecipesView, service: String, onOpen: (RecipeRow) -> Unit, onMakeList: () -> Unit, onClose: () -> Unit) {
    val state by recipes.state.collectAsStateWithLifecycle(null)
    RecipesList(state ?: return, service, onOpen, onMakeList, onClose)
}
