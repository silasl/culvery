package uk.co.siland.culvery.provider.door_reolink

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** 26's copy list, word for word. */
class ReolinkWordsTest {
    @Test
    fun theStepsAreSaidAsAgreed() {
        assertThat(LINK_STEP).isEqualTo("Home Assistant linked")
        assertThat(LINK_STEP_LINE).isEqualTo("Link it in Settings › Home Assistant.")
        assertThat(FOUND_STEP).isEqualTo("Doorbell found in Home Assistant")
        assertThat(FOUND_STEP_LINE).isEqualTo("Add the Reolink doorbell to Home Assistant with its Reolink integration.")
    }

    @Test
    fun theStatusLinesAreSaidAsAgreed() {
        assertThat(CANT_FIND).isEqualTo("Culvery can’t find a Reolink doorbell in Home Assistant. Add it there, then check Settings › Door.")
        assertThat(CANT_REACH).isEqualTo("Home Assistant can’t reach the doorbell. Check its battery and its Wi-Fi.")
        assertThat(NO_PICTURE).isEqualTo("Rings show without a picture. Turn on the doorbell’s ‘Snapshots fluent’ camera in Home Assistant.")
    }

    @Test
    fun theBatteryLineCarriesTheReading() {
        assertThat(batteryLow(12)).isEqualTo("The doorbell’s battery is at 12%. Charge it.")
        assertThat(batteryLow(1)).isEqualTo("The doorbell’s battery is at 1%. Charge it.")
    }
}
