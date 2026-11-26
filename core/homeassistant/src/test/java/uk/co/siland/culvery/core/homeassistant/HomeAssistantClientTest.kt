package uk.co.siland.culvery.core.homeassistant

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowLog
import uk.co.siland.culvery.core.net.homeHttpClient

@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HomeAssistantClientTest {
    private val server = MockWebServer()
    private val captured = mutableListOf<Pair<HaCall, String>>()
    private lateinit var link: HomeAssistantLink
    private lateinit var api: HomeAssistantClient

    @Before
    fun setUp() {
        server.start()
        link = HomeAssistantLink(server.url("/"), "test-token", pin = null)
        api = HomeAssistantClient(homeHttpClient(COMMAND_TIMEOUT_MS), { true }) { what, text -> captured += what to text }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun answer(code: Int, body: String = "") = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    private suspend fun problemOf(block: suspend () -> Unit): HaProblem {
        try {
            block()
        } catch (e: HomeAssistantException) {
            assertThat(e.cause).isNull()
            return e.problem
        }
        throw AssertionError("nothing failed")
    }

    @Test
    fun everyCallCarriesTheBearerToken() = runBlocking<Unit> {
        answer(200, HaFixtures.API)
        answer(200, HaFixtures.STATES)
        answer(200, """{"entity_id":"vacuum.hoover","state":"docked","attributes":{}}""")
        answer(200, "[]")
        api.check(link)
        api.states(link)
        api.state(link, "vacuum.hoover")
        api.callService(link, "vacuum", "start", "vacuum.hoover")
        repeat(4) { assertThat(server.takeRequest().getHeader("Authorization")).isEqualTo("Bearer test-token") }
    }

    @Test
    fun checkAcceptsHomeAssistant() = runBlocking<Unit> {
        answer(200, HaFixtures.API)
        api.check(link)
        assertThat(server.takeRequest().path).isEqualTo("/api/")
        answer(200, """{"message":"Hello"}""")
        assertThat(problemOf { api.check(link) }).isEqualTo(HaProblem.NOT_HOME_ASSISTANT)
        answer(404, "Not found")
        assertThat(problemOf { api.check(link) }).isEqualTo(HaProblem.NOT_HOME_ASSISTANT)
        answer(200, "<html>router</html>")
        assertThat(problemOf { api.check(link) }).isEqualTo(HaProblem.NOT_HOME_ASSISTANT)
    }

    @Test
    fun statesAreReadFromTheFixture() = runBlocking<Unit> {
        answer(200, HaFixtures.STATES)
        val states = api.states(link)
        assertThat(server.takeRequest().path).isEqualTo("/api/states")
        assertThat(states.first { it.entityId == "vacuum.hoover" }.state).isEqualTo("docked")
        assertThat(captured.map { it.first }).containsExactly(HaCall.STATES)
    }

    @Test
    fun aRefusedTokenIsTokenRefused() = runBlocking<Unit> {
        repeat(3) { answer(401) }
        assertThat(problemOf { api.check(link) }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(problemOf { api.states(link) }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(problemOf { api.callService(link, "vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.TOKEN_REFUSED)
    }

    @Test
    fun aForbiddenIsNotTokenRefused() = runBlocking<Unit> {
        repeat(3) { answer(403) }
        assertThat(problemOf { api.check(link) }).isEqualTo(HaProblem.BLOCKED)
        assertThat(problemOf { api.states(link) }).isEqualTo(HaProblem.BLOCKED)
        assertThat(problemOf { api.callService(link, "vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.BLOCKED)
    }

    @Test
    fun aServiceCallSendsItsPathAndBody() = runBlocking<Unit> {
        answer(200, "[]")
        api.callService(link, "vacuum", "start", "vacuum.hoover")
        val start = server.takeRequest()
        assertThat(start.method).isEqualTo("POST")
        assertThat(start.path).isEqualTo("/api/services/vacuum/start")
        assertThat(start.body.readUtf8()).isEqualTo("""{"entity_id":"vacuum.hoover"}""")
        answer(200, "[]")
        api.callService(link, "climate", "set_preset_mode", "climate.hall", mapOf("preset_mode" to "eco"))
        val preset = server.takeRequest()
        assertThat(preset.path).isEqualTo("/api/services/climate/set_preset_mode")
        assertThat(preset.body.readUtf8()).isEqualTo("""{"entity_id":"climate.hall","preset_mode":"eco"}""")
    }

    @Test
    fun aMissingEntityIsNull() = runBlocking<Unit> {
        answer(404, """{"message":"Entity not found."}""")
        assertThat(api.state(link, "vacuum.hoover")).isNull()
        assertThat(server.takeRequest().path).isEqualTo("/api/states/vacuum.hoover")
    }

    @Test
    fun noAnswerInTimeIsUnreachable() = runBlocking<Unit> {
        val quick = HomeAssistantClient(homeHttpClient(100), { true }) { _, _ -> }
        server.enqueue(MockResponse().setBody("[]").setBodyDelay(1, TimeUnit.SECONDS))
        assertThat(problemOf { quick.states(link) }).isEqualTo(HaProblem.UNREACHABLE)
    }

    @Test
    fun theClientTheInjectorBuildsGivesCallsFiveSeconds() {
        val built = HomeAssistantClient(ApplicationProvider.getApplicationContext<Context>())
        assertThat(built.http.callTimeoutMillis).isEqualTo(5_000)
        assertThat(built.http.readTimeoutMillis).isEqualTo(5_000)
        assertThat(built.http.followRedirects).isFalse()
    }

    @Test
    fun offlineIsOffline() = runBlocking<Unit> {
        val offline = HomeAssistantClient(homeHttpClient(COMMAND_TIMEOUT_MS), { false }) { _, _ -> }
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertThat(problemOf { offline.check(link) }).isEqualTo(HaProblem.OFFLINE)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertThat(problemOf { api.check(link) }).isEqualTo(HaProblem.UNREACHABLE)
    }

    @Test
    fun aServiceHomeAssistantRefusesIsRefused() = runBlocking<Unit> {
        answer(400)
        answer(500)
        answer(500)
        assertThat(problemOf { api.callService(link, "vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.REFUSED)
        assertThat(problemOf { api.callService(link, "vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.REFUSED)
        assertThat(problemOf { api.states(link) }).isEqualTo(HaProblem.UNREACHABLE)
    }

    @Test
    fun anUnreadableAnswerIsUnreachable() = runBlocking<Unit> {
        answer(200, "<html>")
        assertThat(problemOf { api.states(link) }).isEqualTo(HaProblem.UNREACHABLE)
    }

    @Test
    fun cancellingTheCallerCancelsTheCall() = runBlocking<Unit> {
        val patient = homeHttpClient(30_000)
        val held = HomeAssistantClient(patient, { true }) { _, _ -> }
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val call = scope.launch { held.states(link) }
        withTimeout(5_000) { while (patient.dispatcher.runningCallsCount() == 0) delay(10) }
        call.cancel()
        withTimeout(1_000) { call.join() }
        withTimeout(1_000) { while (patient.dispatcher.runningCallsCount() > 0) delay(10) }
    }

    /** Fails if a token OkHttp can't put in a header crashes the call, or anything reaches the server. */
    @Test
    fun aTokenThatCantBeAHeaderIsAProblemNotACrash() = runBlocking<Unit> {
        val odd = HomeAssistantLink(link.baseUrl, "abc\u200Bdef", pin = null)
        assertThat(problemOf { api.check(odd) }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(problemOf { api.states(odd) }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun nothingPersonalReachesTheLog() = runBlocking<Unit> {
        ShadowLog.clear()
        answer(401)
        answer(403)
        answer(500)
        assertThat(problemOf { api.check(link) }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(problemOf { api.states(link) }).isEqualTo(HaProblem.BLOCKED)
        assertThat(problemOf { api.states(link) }).isEqualTo(HaProblem.UNREACHABLE)
        val quick = HomeAssistantClient(homeHttpClient(100), { true }) { _, _ -> }
        server.enqueue(MockResponse().setBody("[]").setBodyDelay(1, TimeUnit.SECONDS))
        assertThat(problemOf { quick.callService(link, "vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.UNREACHABLE)
        val logs = ShadowLog.getLogs().filter { it.tag == "HomeAssistantClient" }
        assertThat(logs).hasSize(4)
        logs.forEach { log ->
            val text = "${log.msg} ${log.throwable}"
            listOf("192.168", "127.0.0.1", "test-token", "hoover", "localhost").forEach { assertWithMessage(text).that(text).doesNotContain(it) }
        }
    }

    private val bridgePin = pinOf(TestCerts.leaf("bridge"))

    /** A server on [keystore]'s certificate; a link to it pinned to `bridge`'s key. */
    private fun tlsServer(keystore: String, port: Int = 0): MockWebServer = MockWebServer().apply {
        useHttps(TestCerts.serverSocketFactory(keystore), false)
        start(port)
    }

    private fun MockWebServer.pinned() = HomeAssistantLink(url("/"), "test-token", bridgePin)

    @Test
    fun everyCallUsesThePinnedClient() = runBlocking<Unit> {
        tlsServer("bridge").use { tls ->
            listOf(HaFixtures.API, HaFixtures.STATES, """{"entity_id":"vacuum.hoover","state":"docked","attributes":{}}""", "[]")
                .forEach { tls.enqueue(MockResponse().setBody(it)) }
            val pinned = tls.pinned()
            api.check(pinned)
            api.states(pinned)
            assertThat(api.state(pinned, "vacuum.hoover")?.state).isEqualTo("docked")
            api.callService(pinned, "vacuum", "start", "vacuum.hoover")
            repeat(4) { assertThat(tls.takeRequest().getHeader("Authorization")).isEqualTo("Bearer test-token") }
            assertThat(api.pinnedHttp(bridgePin).connectionPool).isNotSameInstanceAs(api.http.connectionPool)
        }
    }

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())

    private fun picture(type: String, body: ByteArray, code: Int = 200) =
        server.enqueue(MockResponse().setResponseCode(code).setHeader("Content-Type", type).setBody(Buffer().write(body)))

    @Test
    fun aPictureComesBackAsItsBytes() = runBlocking<Unit> {
        picture("image/jpeg", jpeg)
        assertThat(api.picture(link, "camera.door_fluent", 5_000)).isEqualTo(jpeg)
        assertThat(server.takeRequest().path).isEqualTo("/api/camera_proxy/camera.door_fluent")
    }

    @Test
    fun aPngIsAPicture() = runBlocking<Unit> {
        picture("image/png", byteArrayOf(1, 2, 3, 4))
        assertThat(api.picture(link, "camera.door_fluent", 5_000)).isEqualTo(byteArrayOf(1, 2, 3, 4))
    }

    @Test
    fun htmlIsNoPicture() = runBlocking<Unit> {
        picture("text/html; charset=utf-8", "<html>login</html>".toByteArray())
        assertThat(api.picture(link, "camera.door_fluent", 5_000)).isNull()
    }

    @Test
    fun aPictureOverFourMegabytesIsNoPicture() = runBlocking<Unit> {
        picture("image/jpeg", ByteArray(MAX_PICTURE_BYTES.toInt() + 1))
        assertThat(api.picture(link, "camera.door_fluent", 5_000)).isNull()
    }

    @Test
    fun aMissingCameraIsNoPicture() = runBlocking<Unit> {
        answer(404, "Not found")
        assertThat(api.picture(link, "camera.door_fluent", 5_000)).isNull()
    }

    @Test
    fun aPictureCarriesTheToken() = runBlocking<Unit> {
        picture("image/jpeg", jpeg)
        api.picture(link, "camera.door_fluent", 5_000)
        assertThat(server.takeRequest().getHeader("Authorization")).isEqualTo("Bearer test-token")
    }

    @Test
    fun aRefusedTokenOnAPictureIsTokenRefused() = runBlocking<Unit> {
        answer(401)
        assertThat(problemOf { api.picture(link, "camera.door_fluent", 5_000) }).isEqualTo(HaProblem.TOKEN_REFUSED)
    }

    @Test
    fun aSlowPictureWaitsItsOwnTimeout() = runBlocking<Unit> {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "image/jpeg").setBody(Buffer().write(jpeg)).setBodyDelay(6, TimeUnit.SECONDS),
        )
        assertThat(api.picture(link, "camera.door_fluent", 10_000)).isEqualTo(jpeg)
    }

    @Test
    fun aPictureGoesThroughThePinnedClient() = runBlocking<Unit> {
        tlsServer("bridge").use { tls ->
            tls.enqueue(MockResponse().setHeader("Content-Type", "image/jpeg").setBody(Buffer().write(jpeg)))
            assertThat(api.picture(tls.pinned(), "camera.door_fluent", 5_000)).isEqualTo(jpeg)
            assertThat(tls.takeRequest().getHeader("Authorization")).isEqualTo("Bearer test-token")
        }
        tlsServer("other").use { tls ->
            assertThat(problemOf { api.picture(tls.pinned(), "camera.door_fluent", 5_000) }).isEqualTo(HaProblem.CERTIFICATE_CHANGED)
            assertThat(tls.requestCount).isEqualTo(0)
        }
    }

    @Test
    fun aPictureIsNeverCaptured() = runBlocking<Unit> {
        picture("image/jpeg", jpeg)
        api.picture(link, "camera.door_fluent", 5_000)
        assertThat(captured).isEmpty()
    }

    @Test
    fun aChangedKeyIsCertificateChangedOverRest() = runBlocking<Unit> {
        ShadowLog.clear()
        tlsServer("other").use { tls ->
            val pinned = tls.pinned()
            assertThat(problemOf { api.check(pinned) }).isEqualTo(HaProblem.CERTIFICATE_CHANGED)
            assertThat(problemOf { api.states(pinned) }).isEqualTo(HaProblem.CERTIFICATE_CHANGED)
            assertThat(problemOf { api.state(pinned, "vacuum.hoover") }).isEqualTo(HaProblem.CERTIFICATE_CHANGED)
            assertThat(problemOf { api.callService(pinned, "vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.CERTIFICATE_CHANGED)
            assertThat(tls.requestCount).isEqualTo(0)
        }
        ShadowLog.getLogs().forEach { assertThat("${it.msg} ${it.throwable}").doesNotContain(bridgePin) }
    }

    @Test
    fun aPinnedLinkWithAnHttpBaseSendsNothing() = runBlocking<Unit> {
        val pinned = HomeAssistantLink(server.url("/"), "test-token", bridgePin)
        assertThat(problemOf { api.check(pinned) }).isEqualTo(HaProblem.NOT_LINKED)
        assertThat(problemOf { api.states(pinned) }).isEqualTo(HaProblem.NOT_LINKED)
        assertThat(problemOf { api.state(pinned, "vacuum.hoover") }).isEqualTo(HaProblem.NOT_LINKED)
        assertThat(problemOf { api.callService(pinned, "vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.NOT_LINKED)
        assertThat(problemOf { api.registry(pinned) }).isEqualTo(HaProblem.NOT_LINKED)
        assertThat(problemOf { api.follow(pinned, setOf("vacuum.hoover")).collect {} }).isEqualTo(HaProblem.NOT_LINKED)
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun aPinnedCallNeverReusesTheProbesConnection() = runBlocking<Unit> {
        val first = tlsServer("bridge")
        val port = first.port
        val pinned = first.pinned()
        first.use { tls ->
            tls.enqueue(MockResponse().setBody(HaFixtures.AUTH_PROVIDERS))
            assertThat(api.certificate(tls.url("/"))).isEqualTo(bridgePin)
            assertThat(api.probeClient(HomeAssistantTrust.capturing()).connectionPool).isSameInstanceAs(api.probeHttp.connectionPool)
            assertThat(api.probeHttp.connectionPool.connectionCount()).isEqualTo(0)
        }
        tlsServer("other", port).use { tls ->
            assertThat(problemOf { api.check(pinned) }).isEqualTo(HaProblem.CERTIFICATE_CHANGED)
            assertThat(tls.requestCount).isEqualTo(0)
        }
        assertThat(api.pinnedHttp(bridgePin).connectionPool).isNotSameInstanceAs(api.probeHttp.connectionPool)
    }

    /** Regression guard: closing the read's TLS connection on the caller's (main) thread crashed the app on the tablet. */
    @Test
    fun theCertificateReadClosesItsConnectionOnTheIoDispatcher() = runBlocking<Unit> {
        val pool = Executors.newSingleThreadExecutor()
        val io = object : CoroutineDispatcher() {
            val inner = pool.asCoroutineDispatcher()
            var dispatched = 0

            override fun dispatch(context: CoroutineContext, block: Runnable) {
                dispatched++
                inner.dispatch(context, block)
            }
        }
        val probing = HomeAssistantClient(homeHttpClient(COMMAND_TIMEOUT_MS), { true }, io = io) { _, _ -> }
        try {
            tlsServer("bridge").use { tls ->
                tls.enqueue(MockResponse().setBody(HaFixtures.AUTH_PROVIDERS))
                assertThat(probing.certificate(tls.url("/"))).isEqualTo(bridgePin)
            }
            assertThat(io.dispatched).isAtLeast(1)
            assertThat(probing.probeHttp.connectionPool.connectionCount()).isEqualTo(0)
        } finally {
            pool.shutdown()
        }
    }

    @Test
    fun theCertificateReadSendsNoTokenOrCookie() = runBlocking<Unit> {
        tlsServer("other").use { tls ->
            repeat(2) { tls.enqueue(MockResponse().setBody(HaFixtures.AUTH_PROVIDERS).addHeader("Set-Cookie", "session=abc; Path=/")) }
            repeat(2) { assertThat(api.certificate(tls.url("/"))).isEqualTo(pinOf(TestCerts.leaf("other"))) }
            repeat(2) {
                val read = tls.takeRequest()
                assertThat(read.method).isEqualTo("GET")
                assertThat(read.path).isEqualTo("/auth/providers")
                assertThat(read.getHeader("Authorization")).isNull()
                assertThat(read.getHeader("Cookie")).isNull()
            }
        }
    }

    @Test
    fun theCertificateReadNeedsHomeAssistantsAnswer() = runBlocking<Unit> {
        tlsServer("bridge").use { tls ->
            tls.enqueue(MockResponse().setBody("""[{"name":"Home Assistant Local","id":null,"type":"homeassistant"}]"""))
            assertThat(api.certificate(tls.url("/"))).isEqualTo(bridgePin)
            listOf(
                MockResponse().setBody("""{"message":"API running."}"""),
                MockResponse().setBody("""{"providers":[]}"""),
                MockResponse().setBody("[]"),
                MockResponse().setBody("<html>router</html>"),
                MockResponse().setResponseCode(404).setBody(HaFixtures.AUTH_PROVIDERS),
                MockResponse().setResponseCode(401).setBody(HaFixtures.AUTH_PROVIDERS),
                MockResponse().setResponseCode(500),
            ).forEach { answer ->
                tls.enqueue(answer)
                assertThat(problemOf { api.certificate(tls.url("/")) }).isEqualTo(HaProblem.NOT_HOME_ASSISTANT)
            }
            tls.enqueue(MockResponse().setResponseCode(403))
            assertThat(problemOf { api.certificate(tls.url("/")) }).isEqualTo(HaProblem.BLOCKED)
        }
    }
}
