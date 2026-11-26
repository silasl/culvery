package uk.co.siland.culvery.provider.door_reolink

import uk.co.siland.culvery.capability.door.DoorKind
import uk.co.siland.culvery.capability.door.DoorNotice
import uk.co.siland.culvery.core.homeassistant.Heard

internal enum class ReolinkEvent { RING, MOTION }

/** The Door tab's notice for this event at [now]. */
internal fun ReolinkEvent.notice(now: Long): DoorNotice {
    val (key, kind) = when (this) {
        ReolinkEvent.RING -> "reolink.ring" to DoorKind.RING
        ReolinkEvent.MOTION -> "reolink.motion" to DoorKind.MOTION
    }
    return DoorNotice(key, now, kind, device = "", whenMillis = now)
}

/**
 * Turns consecutive socket messages into events (26 §5.3). An entity that was `on` in the last message seen records
 * nothing again, so a reopened socket still showing it `on` never doubles an event; what was `on` is forgotten when a
 * different doorbell (another visitor entity) is found or [reset] says the link went.
 */
internal class ReolinkEvents {
    private var seenVisitor: String? = null
    private var visitorWasOn = false
    private var movementWasOn = false

    @Synchronized
    fun reset() {
        seenVisitor = null
        visitorWasOn = false
        movementWasOn = false
    }

    @Synchronized
    fun heard(doorbell: ReolinkDoorbell, heard: Heard): List<ReolinkEvent> {
        if (doorbell.visitor != seenVisitor) {
            reset()
            seenVisitor = doorbell.visitor
        }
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
