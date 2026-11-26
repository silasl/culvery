package uk.co.siland.culvery.provider.door_reolink

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import uk.co.siland.culvery.core.homeassistant.RegistryEntry

/** 26 §5.1, ruling 6: the doorbell is found from the registry's rows and the entities' device classes, in one pure function. */
class ReolinkDoorbellTest {
    private val device = "doorbell-device"

    private fun entry(id: String, key: String? = null, device: String? = this.device, platform: String = "reolink", category: String? = null) =
        RegistryEntry(id, platform, device, category, key)

    private val visitor = "binary_sensor.reolink_video_doorbell_visitor"
    private val person = "binary_sensor.reolink_video_doorbell_person"
    private val motion = "binary_sensor.reolink_video_doorbell_motion"
    private val fluent = "camera.reolink_video_doorbell_snapshots_fluent"
    private val battery = "sensor.reolink_video_doorbell_battery"

    private val household = listOf(
        entry(visitor, "visitor"),
        entry(person, "person"),
        entry("binary_sensor.reolink_video_doorbell_pet", "pet"),
        entry(motion),
        entry("binary_sensor.reolink_video_doorbell_sleep_status", "sleep"),
        entry(fluent, "snapshots_sub"),
        entry(battery),
        entry("switch.reolink_video_doorbell_floodlight", category = "config"),
        entry("switch.garden_plug", platform = "tplink", device = "plug-device"),
    )

    private val classes = mapOf(
        motion to "motion",
        person to "motion",
        "binary_sensor.reolink_video_doorbell_pet" to "motion",
        battery to "battery",
    )

    @Test
    fun theHouseholdsDoorbellIsFoundWhole() {
        val found = findDoorbell(household, classes)
        assertThat(found).isEqualTo(ReolinkDoorbell(visitor, motion, person, fluent, battery))
        assertThat(found!!.followed).containsExactly(visitor, motion, person, battery)
    }

    @Test
    fun noReolinkIsNoDoorbell() {
        assertThat(findDoorbell(household.filter { it.platform != "reolink" }, classes)).isNull()
        assertThat(doorbellCount(household.filter { it.platform != "reolink" })).isEqualTo(0)
    }

    @Test
    fun aReolinkCameraWithNoVisitorIsNoDoorbell() {
        val entries = listOf(entry(fluent, "snapshots_sub"), entry(motion))
        assertThat(findDoorbell(entries, classes)).isNull()
        assertThat(doorbellCount(entries)).isEqualTo(0)
    }

    @Test
    fun twoDoorbellsGiveTheFirstByIdAndCountTwo() {
        val back = "binary_sensor.back_door_visitor"
        val entries = listOf(
            entry(visitor, "visitor", device = "front"),
            entry(back, "visitor", device = "back"),
            entry("camera.back_door_snapshots_sub", "snapshots_sub", device = "back"),
        )
        assertThat(doorbellCount(entries)).isEqualTo(2)
        assertThat(findDoorbell(entries, emptyMap())!!.visitor).isEqualTo(back)
        assertThat(findDoorbell(entries.reversed(), emptyMap())!!.visitor).isEqualTo(back)
        assertThat(findDoorbell(entries, emptyMap())!!.camera).isEqualTo("camera.back_door_snapshots_sub")
    }

    @Test
    fun noSnapshotsCameraIsNoCamera() {
        val entries = household.filter { it.entityId != fluent } + entry("camera.reolink_video_doorbell_fluent", "sub")
        assertThat(findDoorbell(entries, classes)!!.camera).isNull()
    }

    @Test
    fun snapshotsClearIsUsedWhenFluentIsMissing() {
        val clear = "camera.reolink_video_doorbell_snapshots_clear"
        val entries = household.filter { it.entityId != fluent } + entry(clear, "snapshots_main")
        assertThat(findDoorbell(entries, classes)!!.camera).isEqualTo(clear)
        assertThat(findDoorbell(entries + entry(fluent, "snapshots_sub"), classes)!!.camera).isEqualTo(fluent)
    }

    @Test
    fun anotherDevicesEntitiesAreNotTaken() {
        val other = listOf(
            entry("binary_sensor.porch_person", "person", device = "porch"),
            entry("binary_sensor.porch_motion", device = "porch"),
            entry("camera.porch_snapshots_sub", "snapshots_sub", device = "porch"),
            entry("sensor.porch_battery", device = "porch"),
        )
        val porchClasses = classes + mapOf("binary_sensor.porch_motion" to "motion", "sensor.porch_battery" to "battery")
        val bell = findDoorbell(listOf(entry(visitor, "visitor")) + other, porchClasses)
        assertThat(bell).isEqualTo(ReolinkDoorbell(visitor, null, null, null, null))
    }

    @Test
    fun petIsNotMotion() {
        assertThat(findDoorbell(household.filter { it.entityId != motion }, classes)!!.motion).isNull()
        assertThat(findDoorbell(household, classes - motion)!!.motion).isNull()
    }

    @Test
    fun toStringNamesNoEntity() {
        val text = findDoorbell(household, classes).toString()
        assertThat(text).doesNotContain("reolink")
        assertThat(text).doesNotContain(".")
        assertThat(ReolinkDoorbell(visitor, null, null, null, null).toString()).isNotEqualTo(text)
    }
}
