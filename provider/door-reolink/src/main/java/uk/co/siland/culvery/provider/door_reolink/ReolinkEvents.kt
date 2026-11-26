package uk.co.siland.culvery.provider.door_reolink

import uk.co.siland.culvery.core.homeassistant.Heard

internal enum class ReolinkEvent { RING, MOTION }

/**
 * Turns consecutive socket messages into events (26 §5.3). Not thread-safe: one collector. An entity that was `on` in
 * the last message seen records nothing again, so a reopened socket still showing it `on` never doubles an event.
 */
internal class ReolinkEvents {
    private var visitorWasOn = false
    private var movementWasOn = false

    fun heard(doorbell: ReolinkDoorbell, heard: Heard): List<ReolinkEvent> {
        fun on(id: String?) = id != null && heard.states[id]?.state == "on"
        val visitorOn = on(doorbell.visitor)
        val movementOn = on(doorbell.motion) || on(doorbell.person)
        val events = buildList {
            if (visitorOn && !visitorWasOn) add(ReolinkEvent.RING)
            if (movementOn && !movementWasOn) add(ReolinkEvent.MOTION)
        }
        visitorWasOn = visitorOn
        movementWasOn = movementOn
        return events
    }
}
