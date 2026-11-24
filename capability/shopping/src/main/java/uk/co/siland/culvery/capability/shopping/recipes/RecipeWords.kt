package uk.co.siland.culvery.capability.shopping.recipes

import uk.co.siland.culvery.core.ui.plural

// The recipes' screens (24 §5.6, §5.8). [service] is the provider's name, where the spec says "Google Tasks".

const val RECIPES = "Recipes"

fun recipesHint(service: String) = "Add a recipe from your phone: put its link in the Recipes list in $service."

fun recipesEmpty(service: String) = "No recipes yet. Add one from your phone: put a recipe’s link in the Recipes list in $service."

fun recipesListGone(service: String) = "The Recipes list was deleted in $service."

const val MAKE_RECIPES_LIST = "Make a new Recipes list"
const val READING = "Reading…"
const val COULDNT_READ = "Couldn’t read"
const val CANT_REACH = "Can’t reach"
const val NOT_CHECKED = "Not checked"

/** A card's details line: the note's Serves line, or Not checked in its place when [unchecked], and how many lines are to buy; null when none. */
fun recipeDetails(serves: String?, toBuy: Int, unchecked: Boolean): String? =
    listOfNotNull(if (unchecked) NOT_CHECKED else serves, if (toBuy > 0) "$toBuy to buy" else null).joinToString(" · ").ifEmpty { null }

const val COOKING = "Cooking"
const val READY_TO_COOK = "Ready to cook"
const val COOKED = "Cooked"
const val TAKEN_OFF_COOKING = "Taken off Cooking"

/** A cooking card's state line: how many items are still to buy, or Ready to cook; Not checked leads when [unchecked]. */
fun cookingDetails(stillToBuy: Int, unchecked: Boolean): String =
    listOfNotNull(if (unchecked) NOT_CHECKED else null, if (stillToBuy > 0) "$stillToBuy still to buy" else READY_TO_COOK).joinToString(" · ")

fun notCheckedLine(service: String) = "Read from the page’s text, so it may be wrong. Check it against the recipe; change it in $service if it’s wrong."

const val MARK_AS_CHECKED = "Mark as checked"
const val MARKED_AS_CHECKED = "Marked as checked"

const val TO_BUY = "To buy"
const val TO_BUY_HINT = "tap to leave one off"
const val CUPBOARD = "Cupboard and optional"
const val CUPBOARD_HINT = "tap any you need"
const val ON_THE_LIST = "On the list"

fun addToList(n: Int) = "Add $n to the list"

fun addedFrom(n: Int, recipe: String) = "Added $n from $recipe."

const val ALREADY_ON_LIST = "Those are already on the list."

fun listFull(service: String) = "The list can’t take any more until it reaches $service."

fun couldntRead(service: String) = "Couldn’t read this page. Add the ingredients to its note in the Recipes list in $service."

fun cantReachSite(site: String) = "Can’t reach $site. Try again when the internet is back."

fun noIngredients(service: String) = "This recipe has no ingredients yet. Add them to its note in the Recipes list in $service."

const val TRY_AGAIN = "Try again"
const val CLOSE = "Close"

const val ADD_RECIPE_FILES = "Add recipes from this tablet"

fun recipesAdded(n: Int) = "Added ${plural(n.toLong(), "recipe")}."

const val RECIPES_ALREADY = "Those recipes are already in the list."
