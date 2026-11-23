package uk.co.siland.culvery.provider.shopping_recipes_web

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import uk.co.siland.culvery.capability.shopping.recipes.Aside
import uk.co.siland.culvery.capability.shopping.recipes.PageRecipe
import uk.co.siland.culvery.capability.shopping.recipes.ReadIngredient

internal const val GOUSTO_RECIPE_URL = "https://production-api.gousto.co.uk/cmsreadbroker/v1/recipe/"

private val GOUSTO_HOSTS = setOf("gousto.co.uk", "www.gousto.co.uk")
private const val PREFERRED_PORTIONS = 4
private val TRAILING_COUNT = Regex("""\s+x\d+$""")
private val BRACKET = Regex("""\(([^)]+)\)""")

internal fun goustoSlug(link: String): String? {
    val url = link.toHttpUrlOrNull() ?: return null
    if (url.host !in GOUSTO_HOSTS || url.pathSegments.firstOrNull() != "cookbook") return null
    return url.pathSegments.last().takeIf { it.isNotBlank() && url.pathSegments.size > 1 }
}

internal fun goustoRecipe(json: String): PageRecipe? {
    val entry = try {
        (Json.parseToJsonElement(json).obj("data")?.obj("entry"))
    } catch (e: SerializationException) {
        null
    } ?: return null
    val title = entry.text("title")?.takeIf { it.isNotBlank() } ?: return null
    val (size, portions) = entry.list("portion_sizes").filterIsInstance<JsonObject>()
        .mapNotNull { size -> size.int("portions")?.let { size to it } }
        .let { sizes -> sizes.firstOrNull { it.second == PREFERRED_PORTIONS } ?: sizes.maxByOrNull { it.second } }
        ?: return null
    val labels = entry.list("ingredients").filterIsInstance<JsonObject>().associateBy { it.text("gousto_uuid") }
    val bought = size.list("ingredients_skus").filterIsInstance<JsonObject>().mapNotNull { sku ->
        val ingredient = labels[sku.text("id")] ?: return@mapNotNull null
        val name = ingredient.text("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val bracket = ingredient.text("label")?.let { BRACKET.find(it.replace(TRAILING_COUNT, ""))?.groupValues?.get(1)?.trim() }
        val inBox = sku.obj("quantities")?.int("in_box") ?: 1
        ReadIngredient(name.replaceFirstChar { it.uppercase() }, amount(bracket, inBox))
    }
    val basics = entry.list("basics").filterIsInstance<JsonObject>().mapNotNull { it.text("title")?.trim() }
        .filter { it.isNotEmpty() && !it.equals("water", ignoreCase = true) }
        .map { ReadIngredient(it, "", Aside.BASIC) }
    if (bought.isEmpty() && basics.isEmpty()) return null
    return PageRecipe(title, portions.toString(), bought + basics)
}

private fun amount(bracket: String?, inBox: Int): String = when {
    bracket != null && inBox == 1 -> bracket
    bracket != null -> "$inBox x $bracket"
    inBox == 1 -> ""
    else -> inBox.toString()
}

private fun JsonObject.obj(key: String) = this[key] as? JsonObject

private fun JsonObject.list(key: String): JsonArray = this[key] as? JsonArray ?: JsonArray(emptyList())

private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private fun JsonObject.int(key: String) = (this[key] as? JsonPrimitive)?.intOrNull

private fun JsonElement.obj(key: String) = (this as? JsonObject)?.obj(key)
