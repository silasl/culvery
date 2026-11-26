package uk.co.siland.culvery.provider.door_reolink

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import uk.co.siland.culvery.core.homeassistant.Heard
import uk.co.siland.culvery.core.homeassistant.test.entityState

/** 26 §5.3: events come from consecutive messages, never from a latest value. */
class ReolinkEventsTest {
    private val bell = ReolinkDoorbell(
        visitor = "binary_sensor.visitor",
        motion = "binary_sensor.motion",
        person = "binary_sensor.person",
        camera = "camera.snapshots",
        battery = "sensor.battery",
    )
    private val events = ReolinkEvents()

    private fun message(
        visitor: String? = "off",
        motion: String? = "off",
        person: String? = "off",
        battery: String? = "80",
        opened: Boolean = false,
    ): List<ReolinkEvent> {
        val states = mapOf(bell.visitor to visitor, bell.motion!! to motion, bell.person!! to person, bell.battery!! to battery)
            .mapValues { (id, state) -> state?.let { entityState(id, it) } }
        return events.heard(bell, Heard(states, opened))
    }

    @Test
    fun offOnOffIsOneRing() {
        assertThat(message("off")).isEmpty()
        assertThat(message("on")).containsExactly(ReolinkEvent.RING)
        assertThat(message("off")).isEmpty()
    }

    @Test
    fun onThenOnIsOneRing() {
        message("off")
        assertThat(message("on")).containsExactly(ReolinkEvent.RING)
        assertThat(message("on")).isEmpty()
    }

    @Test
    fun twoPressesAreTwoRings() {
        message("off")
        assertThat(message("on")).containsExactly(ReolinkEvent.RING)
        message("off")
        assertThat(message("on")).containsExactly(ReolinkEvent.RING)
    }

    @Test
    fun unavailableToOnIsARing() {
        message("unavailable")
        assertThat(message("on")).containsExactly(ReolinkEvent.RING)
    }

    @Test
    fun aReopenShowingOffRecordsNothing() {
        message("on")
        assertThat(message("off", opened = true)).isEmpty()
        assertThat(message("off")).isEmpty()
    }

    @Test
    fun aReopenStillOnFromBeforeRecordsNothing() {
        message("off")
        message("on")
        assertThat(message("on", opened = true)).isEmpty()
        assertThat(message("on")).isEmpty()
    }

    @Test
    fun aReopenStillOnForRingAndMovementRecordsNothing() {
        message("on", motion = "on")
        assertThat(message("on", motion = "on", opened = true)).isEmpty()
    }

    @Test
    fun aReopenOnlyRecordsWhatWasNotOnBefore() {
        message("on")
        assertThat(message("on", motion = "on", opened = true)).containsExactly(ReolinkEvent.MOTION)
    }

    @Test
    fun theFirstMessageShowingOnIsARing() {
        assertThat(message("on", opened = true)).containsExactly(ReolinkEvent.RING)
    }

    @Test
    fun theFirstMessageShowingMovementIsMovement() {
        assertThat(message("off", person = "on", opened = true)).containsExactly(ReolinkEvent.MOTION)
    }

    @Test
    fun personJoiningMotionIsOneMovement() {
        message()
        assertThat(message(motion = "on")).containsExactly(ReolinkEvent.MOTION)
        assertThat(message(motion = "on", person = "on")).isEmpty()
        assertThat(message(person = "on")).isEmpty()
    }

    @Test
    fun movementAgainAfterBothAreOffIsASecond() {
        message()
        assertThat(message(motion = "on")).containsExactly(ReolinkEvent.MOTION)
        message()
        assertThat(message(person = "on")).containsExactly(ReolinkEvent.MOTION)
    }

    @Test
    fun aRingDuringMovementIsItsOwnEvent() {
        message()
        message(motion = "on")
        assertThat(message("on", motion = "on")).containsExactly(ReolinkEvent.RING)
    }

    @Test
    fun aBatteryChangeAloneRecordsNothing() {
        message()
        assertThat(message(battery = "79")).isEmpty()
        assertThat(message(battery = null)).isEmpty()
    }

    @Test
    fun aMissingEntityCountsAsNotOn() {
        message("on")
        assertThat(message(null)).isEmpty()
        assertThat(message("on")).containsExactly(ReolinkEvent.RING)
    }

    @Test
    fun aDifferentDoorbellStartsFromNothingOn() {
        message("on")
        val other = bell.copy(visitor = "binary_sensor.other_visitor")
        val states = mapOf(other.visitor to entityState(other.visitor, "on"))
        assertThat(events.heard(other, Heard(states, opened = false))).containsExactly(ReolinkEvent.RING)
    }

    @Test
    fun aDoorbellThatOnlyGainsACameraKeepsItsFlags() {
        val bare = bell.copy(camera = null, battery = null)
        val states = mapOf(bell.visitor to entityState(bell.visitor, "on"), bell.motion!! to entityState(bell.motion!!, "on"))
        assertThat(events.heard(bare, Heard(states, opened = false))).containsExactly(ReolinkEvent.RING, ReolinkEvent.MOTION)
        assertThat(events.heard(bell, Heard(states, opened = false))).isEmpty()
    }

    @Test
    fun resetForgetsWhatWasOn() {
        message("on")
        events.reset()
        assertThat(message("on")).containsExactly(ReolinkEvent.RING)
    }
}
