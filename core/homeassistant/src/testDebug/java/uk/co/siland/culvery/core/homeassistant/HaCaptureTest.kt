package uk.co.siland.culvery.core.homeassistant

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowLog
import uk.co.siland.culvery.core.net.homeHttpClient

/** 11 §8.2: off unless the log property is set; on, the shape only, of the entities asked for. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HaCaptureTest {
    @After
    fun tearDown() {
        HaCapture.keep = emptySet()
    }

    /** Fails if the capture logs without `setprop log.tag.HaCapture DEBUG`. */
    @Test
    fun offByDefault() {
        ShadowLog.clear()
        ShadowLog.setLoggable("HaCapture", Log.INFO)
        HaCapture.keep = setOf("vacuum.hoover")
        HaCapture.log(HaCall.STATES, HaFixtures.STATES)
        assertThat(ShadowLog.getLogsForTag("HaCapture")).isEmpty()
    }

    /** Fails if a switched-on capture logs other than one redacted line, labelled with the call. */
    @Test
    fun onItLogsOneRedactedLine() {
        ShadowLog.clear()
        ShadowLog.setLoggable("HaCapture", Log.DEBUG)
        HaCapture.keep = setOf("vacuum.hoover", "climate.hall")
        HaCapture.log(HaCall.STATES, HaFixtures.STATES)
        val lines = ShadowLog.getLogsForTag("HaCapture")
        assertThat(lines).hasSize(1)
        val text = lines.single().msg
        assertThat(text).startsWith("states [0] ")
        assertThat(text).contains("\"vacuum.[1]\"")
        listOf("hoover", "Hall", "alex", "latitude", "192.168").forEach { assertThat(text).doesNotContain(it) }
    }

    /** Fails if a kept power id stops being blanked when keep changes, or a dropped id is not forgotten. */
    @Test
    fun blankedReadingsStayBlankedWhileKeptAndAreForgottenWhenDropped() {
        ShadowLog.clear()
        ShadowLog.setLoggable("HaCapture", Log.DEBUG)
        val power = "sensor.lamp_current_consumption"
        val added = """{"id":1,"type":"event","event":{"a":{"$power":{"s":"182","a":{"device_class":"power"}}}}}"""
        val changed = """{"id":1,"type":"event","event":{"c":{"$power":{"+":{"s":"200"}}}}}"""
        HaCapture.keep = setOf(power)
        HaCapture.log(HaCall.SOCKET, added)
        HaCapture.log(HaCall.SOCKET, changed)
        assertThat(ShadowLog.getLogsForTag("HaCapture").last().msg).contains("\"s\":0")
        HaCapture.keep = setOf(power, "sensor.other")
        HaCapture.log(HaCall.SOCKET, changed)
        assertThat(ShadowLog.getLogsForTag("HaCapture").last().msg).contains("\"s\":0")
        HaCapture.keep = setOf("sensor.other")
        HaCapture.keep = setOf(power)
        HaCapture.log(HaCall.SOCKET, changed)
        assertThat(ShadowLog.getLogsForTag("HaCapture").last().msg).contains("\"s\":\"200\"")
    }

    /** Fails if an entity shows when none is watched. */
    @Test
    fun withNothingWatchedNoEntityShows() {
        ShadowLog.clear()
        ShadowLog.setLoggable("HaCapture", Log.DEBUG)
        HaCapture.log(HaCall.STATES, HaFixtures.STATES)
        val text = ShadowLog.getLogsForTag("HaCapture").joinToString("") { it.msg }
        assertThat(text).doesNotContain("vacuum")
        assertThat(text).doesNotContain("climate")
    }

    /** Fails if a picture's bytes, or anything of the call, reach the capture. */
    @Test
    fun aPictureCallLogsNothing() = runBlocking<Unit> {
        ShadowLog.clear()
        ShadowLog.setLoggable("HaCapture", Log.DEBUG)
        HaCapture.keep = setOf("camera.door_fluent")
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setHeader("Content-Type", "image/jpeg").setBody(Buffer().write(byteArrayOf(1, 2, 3))))
            val api = HomeAssistantClient(homeHttpClient(COMMAND_TIMEOUT_MS), { true }, capture = HaCapture::log)
            val link = HomeAssistantLink(server.url("/"), "test-token", pin = null)
            assertThat(api.picture(link, "camera.door_fluent", 5_000)).hasLength(3)
        }
        assertThat(ShadowLog.getLogsForTag("HaCapture")).isEmpty()
    }
}
