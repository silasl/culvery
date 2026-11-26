package uk.co.siland.culvery.provider.door_ring

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Ring's words: the app and notification-access steps, the check's line, and the first two of 5 §6's messages. */
class RingWordsTest {
    @Test
    fun theStepsSayWhatToDo() {
        assertThat(appStep("Ring")).isEqualTo("Ring app installed and signed in")
        assertThat(ACCESS_STEP).isEqualTo("Allow notification access")
        assertThat(ACCESS_STEP_LINE).isEqualTo("Opens Android’s notification access, where you allow Culvery.")
        assertThat(OPEN_NOTIFICATION_ACCESS).isEqualTo("open notification access")
    }

    @Test
    fun theCheckExplainsItself() {
        assertThat(checkNotifications("Ring")).isEqualTo("Check Ring’s notifications")
        assertThat(CAPTURE_LINE).isEqualTo("Writes each notification’s details to the tablet’s log for 30 minutes, so Culvery can learn to read them.")
    }

    @Test
    fun whenAndroidsScreenCantBeOpenedItSaysWhereToGo() {
        assertThat(NOTIFICATION_ACCESS_MISSING).isEqualTo(
            "Culvery can’t open notification access. Choose Settings › App settings › Tablet lock › Use other apps, then allow Culvery in the tablet’s Settings › Notifications.",
        )
    }

    @Test
    fun theStatusLinesNameTheService() {
        assertThat(accessOff("Ring")).isEqualTo("Culvery can’t see Ring’s notifications. Allow notification access in Settings › Door.")
        assertThat(appMissing("Ring")).isEqualTo("The Ring app isn’t on this tablet. Install it and sign in, then check Settings › Door.")
    }
}
