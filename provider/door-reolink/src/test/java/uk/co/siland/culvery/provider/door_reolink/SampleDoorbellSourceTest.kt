package uk.co.siland.culvery.provider.door_reolink

import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test

/** The unit tests run the debug variant; this reads the release one, which must never carry the sample (26 §8). */
class SampleDoorbellSourceTest {
    // Unit tests run in the module's directory.
    private fun source(path: String) = File(path).readText(Charsets.UTF_8)

    @Test
    fun releaseBuildsHaveNoSampleDoorbell() {
        val release = source("src/release/java/uk/co/siland/culvery/provider/door_reolink/SampleDoorbell.kt")
        assertThat(release).contains("const val ENABLED = false")
        assertThat(release).doesNotContain("BroadcastReceiver")
        assertThat(File("src/release/AndroidManifest.xml").exists()).isFalse()
    }

    @Test
    fun theMainManifestDeclaresNoReceiver() {
        assertThat(source("src/main/AndroidManifest.xml")).doesNotContain("<receiver")
    }

    @Test
    fun theDebugReceiverAnswersOnlyToAdb() {
        val debug = source("src/debug/AndroidManifest.xml")
        assertThat(debug).contains("android.permission.DUMP")
        assertThat(debug).contains("uk.co.siland.culvery.debug.DOORBELL")
    }
}
