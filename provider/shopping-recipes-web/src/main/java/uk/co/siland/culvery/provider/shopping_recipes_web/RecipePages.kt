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

internal fun recipesIn(html: String): List<PageRecipe> =
    Jsoup.parse(html).select("script[type=application/ld+json]")
        .mapNotNull { block ->
            try {
                Json.parseToJsonElement(block.data())
            } catch (_: SerializationException) {
                null
            }
        }
        .flatMap { recipeObjects(it) }
        .mapNotNull { recipe(it) }

private fun recipeObjects(element: JsonElement): List<JsonObject> = when (element) {
    is JsonArray -> element.flatMap { recipeObjects(it) }
    is JsonObject -> if (element.isRecipe()) listOf(element) else element["@graph"]?.let { recipeObjects(it) }.orEmpty()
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
