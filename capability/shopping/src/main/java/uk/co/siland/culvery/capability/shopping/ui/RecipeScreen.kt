package uk.co.siland.culvery.capability.shopping.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import uk.co.siland.culvery.capability.shopping.RecipeAdd
import uk.co.siland.culvery.capability.shopping.ShoppingActions
import uk.co.siland.culvery.capability.shopping.ShownItem
import uk.co.siland.culvery.capability.shopping.recipes.ALREADY_ON_LIST
import uk.co.siland.culvery.capability.shopping.recipes.CLOSE
import uk.co.siland.culvery.capability.shopping.recipes.CUPBOARD
import uk.co.siland.culvery.capability.shopping.recipes.CUPBOARD_HINT
import uk.co.siland.culvery.capability.shopping.recipes.ON_THE_LIST
import uk.co.siland.culvery.capability.shopping.recipes.READING
import uk.co.siland.culvery.capability.shopping.recipes.RecipeDetail
import uk.co.siland.culvery.capability.shopping.recipes.RecipeIntake
import uk.co.siland.culvery.capability.shopping.recipes.RecipeLine
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStatus
import uk.co.siland.culvery.capability.shopping.recipes.RecipesView
import uk.co.siland.culvery.capability.shopping.recipes.TO_BUY
import uk.co.siland.culvery.capability.shopping.recipes.TO_BUY_HINT
import uk.co.siland.culvery.capability.shopping.recipes.TRY_AGAIN
import uk.co.siland.culvery.capability.shopping.recipes.addToList
import uk.co.siland.culvery.capability.shopping.recipes.addedFrom
import uk.co.siland.culvery.capability.shopping.recipes.cantReachSite
import uk.co.siland.culvery.capability.shopping.recipes.couldntRead
import uk.co.siland.culvery.capability.shopping.recipes.listFull
import uk.co.siland.culvery.capability.shopping.recipes.noIngredients
import uk.co.siland.culvery.core.plugin.Toaster
import uk.co.siland.culvery.core.plugin.textKey
import uk.co.siland.culvery.core.ui.ButtonSize
import uk.co.siland.culvery.core.ui.ButtonSurface
import uk.co.siland.culvery.core.ui.ButtonTone
import uk.co.siland.culvery.core.ui.Culvery
import uk.co.siland.culvery.core.ui.HhBottomFade
import uk.co.siland.culvery.core.ui.HhButton
import uk.co.siland.culvery.core.ui.HhMessageLine
import uk.co.siland.culvery.core.ui.HhPageHeader
import uk.co.siland.culvery.core.ui.HhStatusLine
import uk.co.siland.culvery.core.ui.HhType
import uk.co.siland.culvery.core.ui.Icons
import uk.co.siland.culvery.core.ui.PageHeaderTokens

/**
 * A recipe's screen in the tab's place (24 §5.6): its two groups of ingredients, each row ticked to add it, and Add
 * with the count. [chosen] holds the `textKey`s ticked; a row already open on the shopping list can't be ticked and
 * isn't counted. A recipe with no ingredients says why, with Try again when it has a page to read.
 */
@Composable
internal fun RecipeScreen(
    detail: RecipeDetail,
    service: String,
    chosen: Set<String>,
    onFlip: (RecipeLine) -> Unit,
    adding: Boolean,
    onAdd: () -> Unit,
    onTryAgain: () -> Unit,
    onClose: () -> Unit,
) {
    val c = Culvery.colors
    Column(Modifier.fillMaxSize().testTag("recipe_screen")) {
        HhPageHeader(
            title = detail.title,
            subtitle = null,
            titleModifier = Modifier.testTag("recipe_title"),
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ShoppingDimens.addGap)) {
                    if (detail.serves != null) {
                        Text(detail.serves, style = PageHeaderTokens.subtitleStyle, color = c.mute, modifier = Modifier.testTag("recipe_serves"))
                    }
                    HhButton(CLOSE, onClose, Modifier.testTag("recipe_close"), on = ButtonSurface.Bg)
                }
            },
        )
        if (detail.status == RecipeStatus.READY) {
            Ingredients(detail, chosen, onFlip, Modifier.weight(1f))
            val count = (detail.toBuy + detail.cupboard).count { !it.onList && textKey(it.name) in chosen }
            Row(Modifier.fillMaxWidth().padding(top = ShoppingDimens.cardGap), horizontalArrangement = Arrangement.End) {
                HhButton(
                    addToList(count), onAdd, Modifier.testTag("recipe_add"),
                    tone = ButtonTone.Primary, size = ButtonSize.Large, enabled = count > 0 && !adding, on = ButtonSurface.Bg,
                )
            }
        } else {
            Problem(detail, service, onTryAgain)
        }
    }
}

@Composable
private fun Ingredients(detail: RecipeDetail, chosen: Set<String>, onFlip: (RecipeLine) -> Unit, modifier: Modifier) {
    val c = Culvery.colors
    val scroll = rememberScrollState()
    Box(modifier.fillMaxWidth().clip(card()).background(c.surf)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(ShoppingDimens.groupGap),
            modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(ShoppingDimens.cardPaddingH, ShoppingDimens.cardPaddingV),
        ) {
            if (detail.toBuy.isNotEmpty()) Group(TO_BUY, TO_BUY_HINT, detail.toBuy, "recipe_buy_", chosen, onFlip)
            if (detail.cupboard.isNotEmpty()) Group(CUPBOARD, CUPBOARD_HINT, detail.cupboard, "recipe_cupboard_", chosen, onFlip)
        }
        if (scroll.canScrollForward) HhBottomFade(c.surf, ShoppingDimens.listFade, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Group(head: String, hint: String, lines: List<RecipeLine>, tagPrefix: String, chosen: Set<String>, onFlip: (RecipeLine) -> Unit) {
    val c = Culvery.colors
    Column(verticalArrangement = Arrangement.spacedBy(ShoppingDimens.groupHeadGap)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ShoppingDimens.addGap)) {
            Text(head, style = HhType.cardTitle, color = c.ink, modifier = Modifier.weight(1f).semantics { heading() })
            Text(hint, style = HhType.body, color = c.mute)
        }
        DownThenAcross(lines, keyOf = { textKey(it.name) }, modifier = Modifier.fillMaxWidth()) { index, line ->
            val key = textKey(line.name)
            TickRow(
                ShownItem(key, line.name, ticked = !line.onList && key in chosen, queued = false),
                ShoppingDimens.itemHeight, ShoppingDimens.circleGap, ShoppingDimens.itemName, "$tagPrefix$index",
                onTick = { onFlip(line) },
                modifier = Modifier.clip(RoundedCornerShape(ShoppingDimens.itemRadius)),
                detail = if (line.onList) ON_THE_LIST else line.amount.ifEmpty { null },
                enabled = !line.onList,
                strike = false,
                stateWords = if (line.onList) ON_THE_LIST else null,
            )
        }
    }
}

@Composable
private fun Problem(detail: RecipeDetail, service: String, onTryAgain: () -> Unit) {
    val c = Culvery.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(ShoppingDimens.addCardGap),
        modifier = Modifier.fillMaxWidth().clip(card()).background(c.surf).padding(ShoppingDimens.cardPaddingH, ShoppingDimens.cardPaddingV),
    ) {
        when (detail.status) {
            RecipeStatus.READING -> HhMessageLine(READING, HhType.body, c.mute, "recipe_problem")
            RecipeStatus.EMPTY -> HhMessageLine(noIngredients(service), HhType.body, c.ink, "recipe_problem")
            RecipeStatus.UNREADABLE, RecipeStatus.CANT_REACH -> {
                val site = detail.site
                val line = if (detail.status == RecipeStatus.CANT_REACH && site != null) cantReachSite(site) else couldntRead(service)
                HhStatusLine(line, "recipe_problem", icon = Icons.WARNING)
                HhButton(TRY_AGAIN, onTryAgain, Modifier.testTag("recipe_try_again"), on = ButtonSurface.Surf)
            }
            RecipeStatus.READY -> Unit
        }
    }
}

/**
 * A recipe's screen as the tab's host shows it, until the recipe goes ([onGone]). To buy starts ticked. Add queues the
 * ticked names in the recipe's order on [scope], which outlives the screen, then closes it and says what was added; a
 * full queue keeps the screen. A second tap while the first add runs does nothing.
 */
@Composable
internal fun RecipeScreenHost(
    id: String,
    recipes: RecipesView,
    actions: ShoppingActions,
    intake: RecipeIntake,
    toaster: Toaster,
    service: String,
    scope: CoroutineScope,
    onGone: () -> Unit,
    onClose: () -> Unit,
) {
    var detail by remember(id) { mutableStateOf<RecipeDetail?>(null) }
    var chosen by remember(id) { mutableStateOf<Set<String>?>(null) }
    var adding by remember(id) { mutableStateOf(false) }
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(id) {
        recipes.detail(id).collect { next ->
            if (next == null) gone() else detail = next
        }
    }
    val shown = detail ?: return
    val picked = chosen ?: shown.toBuy.mapTo(HashSet()) { textKey(it.name) }
    RecipeScreen(
        shown, service, picked,
        onFlip = { line ->
            val key = textKey(line.name)
            chosen = if (key in picked) picked - key else picked + key
        },
        adding = adding,
        onAdd = {
            if (adding) return@RecipeScreen
            val names = (shown.toBuy + shown.cupboard).filter { !it.onList && textKey(it.name) in picked }.map { it.name }
            adding = true
            scope.launch {
                when (val result = actions.addFromRecipe(names)) {
                    is RecipeAdd.Added -> {
                        toaster.show(if (result.count == 0) ALREADY_ON_LIST else addedFrom(result.count, shown.title))
                        onClose()
                    }
                    RecipeAdd.Full -> {
                        toaster.show(listFull(service), urgent = true)
                        adding = false
                    }
                }
            }
        },
        onTryAgain = { scope.launch { intake.tryAgain(id) } },
        onClose = onClose,
    )
}
