package uk.co.siland.culvery.provider.shopping_recipes_web

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import uk.co.siland.culvery.capability.shopping.recipes.PageRecipe

/** No recipe is looked for deeper than this, so a page can't nest its way to a stack overflow. */
private const val RECIPE_DEPTH_MAX = 32

internal fun recipesIn(html: String): List<PageRecipe> =
    Jsoup.parse(html).select("script[type=application/ld+json]")
        .mapNotNull { block -> jsonOrNull(block.data()) }
        .flatMap { recipeObjects(it, 0) }
        .mapNotNull { recipe(it) }

/** [text] as JSON, or null when it is broken or nested too deep to read. */
internal fun jsonOrNull(text: String): JsonElement? =
    try {
        Json.parseToJsonElement(text)
    } catch (_: SerializationException) {
        null
    } catch (_: StackOverflowError) {
        // The parser recurses once per nested array.
        null
    }

private fun recipeObjects(element: JsonElement, depth: Int): List<JsonObject> = when {
    depth >= RECIPE_DEPTH_MAX -> emptyList()
    element is JsonArray -> element.flatMap { recipeObjects(it, depth + 1) }
    element is JsonObject ->
        if (element.isRecipe()) listOf(element) else element["@graph"]?.let { recipeObjects(it, depth + 1) }.orEmpty()
    else -> emptyList()
}

private fun JsonObject.isRecipe(): Boolean = when (val type = this["@type"]) {
    is JsonPrimitive -> type.contentOrNull == "Recipe"
    is JsonArray -> type.any { (it as? JsonPrimitive)?.contentOrNull == "Recipe" }
    else -> false
}

private fun recipe(json: JsonObject): PageRecipe? {
    val ingredients = (json["recipeIngredient"] as? JsonArray).orEmpty()
        .mapNotNull { it.text() }
        .filter { it.isNotBlank() }
        .map { readLine(it) }
    if (ingredients.isEmpty()) return null
    val yieldValue = json["recipeYield"].let { if (it is JsonArray) it.firstOrNull() else it }
    return PageRecipe(json["name"].text().orEmpty(), yieldValue.text(), ingredients)
}

private fun JsonElement?.text(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.let { Parser.unescapeEntities(it, false) }
