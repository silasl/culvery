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
import uk.co.siland.culvery.capability.shopping.TICK_UNDO_MS
import uk.co.siland.culvery.capability.shopping.UNDO
import uk.co.siland.culvery.capability.shopping.recipes.ALREADY_ON_LIST
import uk.co.siland.culvery.capability.shopping.recipes.CLOSE
import uk.co.siland.culvery.capability.shopping.recipes.COOKED
import uk.co.siland.culvery.capability.shopping.recipes.CUPBOARD
import uk.co.siland.culvery.capability.shopping.recipes.CUPBOARD_HINT
import uk.co.siland.culvery.capability.shopping.recipes.MARKED_AS_CHECKED
import uk.co.siland.culvery.capability.shopping.recipes.MARK_AS_CHECKED
import uk.co.siland.culvery.capability.shopping.recipes.ON_THE_LIST
import uk.co.siland.culvery.capability.shopping.recipes.READING
import uk.co.siland.culvery.capability.shopping.recipes.RecipeDetail
import uk.co.siland.culvery.capability.shopping.recipes.RecipeIntake
import uk.co.siland.culvery.capability.shopping.recipes.RecipeLine
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStatus
import uk.co.siland.culvery.capability.shopping.recipes.RecipesView
import uk.co.siland.culvery.capability.shopping.recipes.TAKEN_OFF_COOKING
import uk.co.siland.culvery.capability.shopping.recipes.TO_BUY
import uk.co.siland.culvery.capability.shopping.recipes.TO_BUY_HINT
import uk.co.siland.culvery.capability.shopping.recipes.TRY_AGAIN
import uk.co.siland.culvery.capability.shopping.recipes.addToList
import uk.co.siland.culvery.capability.shopping.recipes.addedFrom
import uk.co.siland.culvery.capability.shopping.recipes.cantReachSite
import uk.co.siland.culvery.capability.shopping.recipes.couldntRead
import uk.co.siland.culvery.capability.shopping.recipes.listFull
import uk.co.siland.culvery.capability.shopping.recipes.needed
import uk.co.siland.culvery.capability.shopping.recipes.noIngredients
import uk.co.siland.culvery.capability.shopping.recipes.notCheckedLine
import uk.co.siland.culvery.capability.shopping.recipes.ticked
import uk.co.siland.culvery.core.plugin.ToastAction
import uk.co.siland.culvery.core.plugin.Toaster
import uk.co.siland.culvery.core.ui.ButtonSize
import uk.co.siland.culvery.core.ui.ButtonSurface
import uk.co.siland.culvery.core.ui.ButtonTone
import uk.co.siland.culvery.core.ui.ControlTokens
import uk.co.siland.culvery.core.ui.Culvery
import uk.co.siland.culvery.core.ui.HhBottomFade
import uk.co.siland.culvery.core.ui.HhButton
import uk.co.siland.culvery.core.ui.HhIcon
import uk.co.siland.culvery.core.ui.HhMessageLine
import uk.co.siland.culvery.core.ui.HhPageHeader
import uk.co.siland.culvery.core.ui.HhStatusLine
import uk.co.siland.culvery.core.ui.HhType
import uk.co.siland.culvery.core.ui.Icons
import uk.co.siland.culvery.core.ui.PageHeaderTokens

/** A recipe's screen in the tab's place (24 §5.6); [chosen] holds the keys tapped on, and a line open on the list is never ticked. */
@Composable
internal fun RecipeScreen(
    detail: RecipeDetail,
    service: String,
    chosen: Set<String>,
    onFlip: (RecipeLine) -> Unit,
    adding: Boolean,
    onAdd: () -> Unit,
    onTryAgain: () -> Unit,
    onMarkChecked: () -> Unit,
    onCooked: () -> Unit,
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
                    if (detail.cooking) HhButton(COOKED, onCooked, Modifier.testTag("recipe_cooked"), on = ButtonSurface.Bg)
                    HhButton(CLOSE, onClose, Modifier.testTag("recipe_close"), on = ButtonSurface.Bg)
                }
            },
        )
        if (detail.unchecked && (detail.status == RecipeStatus.READY || detail.status == RecipeStatus.EMPTY)) NotChecked(service, onMarkChecked)
        if (detail.status == RecipeStatus.READY) {
            val ticked = remember(detail, chosen) { detail.ticked(chosen).mapTo(HashSet()) { it.key } }
            Ingredients(detail, ticked, onFlip, Modifier.weight(1f))
            val count = ticked.size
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
private fun NotChecked(service: String, onMarkChecked: () -> Unit) {
    val c = Culvery.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ShoppingDimens.addGap),
        modifier = Modifier.fillMaxWidth().padding(bottom = ShoppingDimens.cardGap),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ControlTokens.statusGap),
            modifier = Modifier.weight(1f).testTag("recipe_not_checked").semantics(mergeDescendants = true) {},
        ) {
            HhIcon(Icons.HELP, size = ControlTokens.statusIcon, tint = c.mute)
            Text(notCheckedLine(service), style = HhType.body, color = c.mute)
        }
        HhButton(MARK_AS_CHECKED, onMarkChecked, Modifier.testTag("recipe_mark_checked"), on = ButtonSurface.Bg)
    }
}

@Composable
private fun Ingredients(detail: RecipeDetail, ticked: Set<String>, onFlip: (RecipeLine) -> Unit, modifier: Modifier) {
    val c = Culvery.colors
    val scroll = rememberScrollState()
    Box(modifier.fillMaxWidth().clip(card()).background(c.surf)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(ShoppingDimens.groupGap),
            modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(ShoppingDimens.cardPaddingH, ShoppingDimens.cardPaddingV),
        ) {
            if (detail.toBuy.isNotEmpty()) Group(TO_BUY, TO_BUY_HINT, detail.toBuy, "recipe_buy_", ticked, onFlip)
            if (detail.cupboard.isNotEmpty()) Group(CUPBOARD, CUPBOARD_HINT, detail.cupboard, "recipe_cupboard_", ticked, onFlip)
        }
        if (scroll.canScrollForward) HhBottomFade(c.surf, ShoppingDimens.listFade, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Group(head: String, hint: String, lines: List<RecipeLine>, tagPrefix: String, ticked: Set<String>, onFlip: (RecipeLine) -> Unit) {
    val c = Culvery.colors
    Column(verticalArrangement = Arrangement.spacedBy(ShoppingDimens.groupHeadGap)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ShoppingDimens.addGap)) {
            Text(head, style = HhType.cardTitle, color = c.ink, modifier = Modifier.weight(1f).semantics { heading() })
            Text(hint, style = HhType.body, color = c.mute)
        }
        DownThenAcross(lines, keyOf = { it.key }, modifier = Modifier.fillMaxWidth()) { index, line ->
            TickRow(
                ShownItem(line.key, line.name, ticked = line.key in ticked, queued = false),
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

/** The host's recipe screen until the recipe goes; To buy starts ticked, and Add runs on [scope], which outlives the screen, then [onAdded]. */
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
    onAdded: () -> Unit,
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
    val toBuy = remember(shown.toBuy) { shown.toBuy.mapTo(HashSet()) { it.key } }
    val picked = chosen ?: toBuy
    RecipeScreen(
        shown, service, picked,
        onFlip = { line -> chosen = if (line.key in picked) picked - line.key else picked + line.key },
        adding = adding,
        onAdd = {
            if (adding) return@RecipeScreen
            val ticked = shown.ticked(picked)
            val names = ticked.map { it.name }
            val needs = shown.needed(picked)
            adding = true
            scope.launch {
                when (val result = actions.addFromRecipe(names)) {
                    is RecipeAdd.Added -> {
                        recipes.cook(id, needs)
                        toaster.show(if (result.count == 0) ALREADY_ON_LIST else addedFrom(result.count, shown.title))
                        onAdded()
                    }
                    RecipeAdd.Full -> {
                        toaster.show(listFull(service), urgent = true)
                        adding = false
                    }
                }
            }
        },
        onTryAgain = { scope.launch { intake.tryAgain(id) } },
        onMarkChecked = {
            scope.launch {
                recipes.markChecked(id)
                toaster.show(MARKED_AS_CHECKED)
            }
        },
        onCooked = {
            scope.launch {
                val row = recipes.cooked(id) ?: return@launch
                toaster.show(TAKEN_OFF_COOKING, action = ToastAction(UNDO, TICK_UNDO_MS) { scope.launch { recipes.restoreCooking(row) } })
            }
        },
        onClose = onClose,
    )
}
