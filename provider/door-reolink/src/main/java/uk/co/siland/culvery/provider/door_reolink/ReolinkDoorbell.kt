package uk.co.siland.culvery.provider.door_reolink

import uk.co.siland.culvery.core.homeassistant.RegistryEntry
import uk.co.siland.culvery.core.homeassistant.domain

private const val PLATFORM = "reolink"

/** The doorbell's entities in Home Assistant; toString says which are present, never an id. */
internal data class ReolinkDoorbell(
    val visitor: String,
    val motion: String?,
    val person: String?,
    val camera: String?,
    val battery: String?,
) {
    /** What the socket follows for it. */
    val followed: Set<String> = setOfNotNull(visitor, motion, person, battery)

    override fun toString() = "ReolinkDoorbell(motion=${motion != null}, person=${person != null}, camera=${camera != null}, battery=${battery != null})"
}

private fun visitors(entries: List<RegistryEntry>) =
    entries.filter { it.platform == PLATFORM && it.domain == "binary_sensor" && it.translationKey == "visitor" }.sortedBy { it.entityId }

/** The first Reolink doorbell's visitor id, or null when there is none. */
internal fun firstVisitor(entries: List<RegistryEntry>): String? = visitors(entries).firstOrNull()?.entityId

/** The first Reolink doorbell by its visitor's id, or null; [classes] gives each entity's `device_class` (ruling 6). */
internal fun findDoorbell(entries: List<RegistryEntry>, classes: Map<String, String>): ReolinkDoorbell? {
    val visitor = visitors(entries).firstOrNull() ?: return null
    val device = visitor.deviceId
    val siblings = entries
        .filter { it.platform == PLATFORM && device != null && it.deviceId == device }
        .sortedBy { it.entityId }

    fun first(domain: String, matches: (RegistryEntry) -> Boolean) = siblings.firstOrNull { it.domain == domain && matches(it) }?.entityId

    fun camera(key: String) = first("camera") { it.translationKey == key }

    return ReolinkDoorbell(
        visitor = visitor.entityId,
        motion = first("binary_sensor") { it.translationKey == null && classes[it.entityId] == "motion" },
        person = first("binary_sensor") { it.translationKey == "person" },
        camera = camera("snapshots_sub") ?: camera("snapshots_main"),
        battery = first("sensor") { classes[it.entityId] == "battery" },
    )
}

/** How many Reolink doorbells [entries] hold, for the log. */
internal fun doorbellCount(entries: List<RegistryEntry>): Int = visitors(entries).size

/** Each kind of Reolink row as `domain:translation key`, once; the integration's constants, never the household's ids. */
internal fun rowKinds(entries: List<RegistryEntry>): List<String> =
    entries.filter { it.platform == PLATFORM }.map { "${it.domain}:${it.translationKey}" }.distinct().sorted()
