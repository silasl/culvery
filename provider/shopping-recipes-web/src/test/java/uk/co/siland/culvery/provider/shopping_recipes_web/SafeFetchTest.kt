package uk.co.siland.culvery.provider.shopping_recipes_web

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
class SafeFetchTest {
    private val server = MockWebServer()
    private val strict = FetchRules()
    private val local = FetchRules(schemes = setOf("http"), port = null)

    @Before
    fun start() = server.start(ip("127.0.0.1"), 0)

    @After
    fun stop() = server.shutdown()

    private object FakeDns : Dns {
        override fun lookup(hostname: String): List<InetAddress> = when (hostname) {
            "localhost" -> listOf(ip("127.0.0.1"))
            "inside.example" -> listOf(ip("192.168.1.10"))
            "mixed.example" -> listOf(ip("93.184.216.34"), ip("192.168.1.10"))
            "public.example" -> listOf(ip("93.184.216.34"), ip("2606:2800:220:1::1"))
            else -> throw UnknownHostException()
        }
    }

    private fun loopbackClient(): OkHttpClient = SafeFetch.client(PublicDns(FakeDns) { it.isLoopbackAddress || isPublicAddress(it) })

    private fun fetch(client: OkHttpClient = loopbackClient()) = SafeFetch(client, local)

    private fun link(path: String = "/") = server.url(path).newBuilder().host("localhost").build().toString()

    private fun page(body: String = "<html></html>", type: String = "text/html; charset=utf-8") =
        MockResponse().setHeader("Content-Type", type).setBody(body)

    private fun redirect(to: String, code: Int = 302) = MockResponse().setResponseCode(code).setHeader("Location", to)

    private fun get(link: String = link(), fetch: SafeFetch = fetch()) = runBlocking { fetch.get(link) }

    private fun textOf(fetched: Fetched) = (fetched as Fetched.Page).text

    private fun picture(bytes: ByteArray, type: String = "image/png") =
        MockResponse().setHeader("Content-Type", type).setBody(Buffer().write(bytes))

    // URL rules

    @Test
    fun httpIsRefused() {
        assertThat(checkUrl("http://example.com/".toHttpUrl(), strict)).isEqualTo(FetchRefusal.SCHEME)
    }

    @Test
    fun anotherPortIsRefused() {
        assertThat(checkUrl("https://example.com:8443/".toHttpUrl(), strict)).isEqualTo(FetchRefusal.PORT)
    }

    @Test
    fun aUserNameIsRefused() {
        listOf("https://a@example.com/", "https://a:b@example.com/", "https://:b@example.com/").forEach {
            assertWithMessage(it).that(checkUrl(it.toHttpUrl(), strict)).isEqualTo(FetchRefusal.USER)
        }
    }

    @Test
    fun aLiteralAddressIsRefused() {
        val fetched = AtomicBoolean(false)
        val neverFetches = SafeFetch(
            SafeFetch.client(PublicDns(FakeDns)).newBuilder().addInterceptor {
                fetched.set(true)
                throw IOException()
            }.build(),
        )
        listOf(
            "https://192.168.1.10/", "https://[::1]/", "https://2130706433/", "https://127.1/", "https://0177.0.0.1/",
            "https://0x7f.0.0.1/", "https://127.0.0.1./", "https://0x7f.1./", "https://0x7f000001/", "https://%31%32%37.0.0.1/",
            "https://[::ffff:127.0.0.1]/", "https://[::ffff:7f00:1]/", "https://[64:ff9b::c0a8:10a]/",
        ).forEach { link ->
            val url = link.toHttpUrlOrNull()
            if (url != null) assertWithMessage(link).that(checkUrl(url, strict)).isEqualTo(FetchRefusal.LITERAL_ADDRESS)
            assertWithMessage(link).that(get(link, neverFetches))
                .isEqualTo(Fetched.Refused(if (url == null) FetchRefusal.SCHEME else FetchRefusal.LITERAL_ADDRESS))
        }
        assertThat(fetched.get()).isFalse()
    }

    @Test
    fun aNameEndingInDigitsIsALiteral() {
        assertThat(checkUrl("https://example.123/".toHttpUrl(), strict)).isEqualTo(FetchRefusal.LITERAL_ADDRESS)
        assertThat(checkUrl("https://example.0x1f/".toHttpUrl(), strict)).isEqualTo(FetchRefusal.LITERAL_ADDRESS)
    }

    @Test
    fun aPlainHttpsLinkPasses() {
        assertThat(checkUrl("https://example.com/recipes/turnip-bake".toHttpUrl(), strict)).isNull()
        assertThat(checkUrl("https://example.com:443/".toHttpUrl(), strict)).isNull()
    }

    @Test
    fun anUnparseableLinkIsRefused() {
        assertThat(get("not a link", SafeFetch(loopbackClient()))).isEqualTo(Fetched.Refused(FetchRefusal.SCHEME))
        assertThat(get("ftp://example.com/", SafeFetch(loopbackClient()))).isEqualTo(Fetched.Refused(FetchRefusal.SCHEME))
    }

    // Addresses

    @Test
    fun privateFamiliesAreNotPublic() {
        listOf(
            "127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.10", "169.254.1.1", "100.64.0.1", "0.0.0.0", "224.0.0.1",
            "::1", "fe80::1", "fd00::1", "64:ff9b::c0a8:10a",
            "0.1.2.3", "100.127.255.255", "172.31.255.255", "192.0.0.1", "198.18.0.1", "198.19.255.255", "240.0.0.1",
            "255.255.255.255", "::", "fc00::1", "ff02::1", "64:ff9b:1::1", "2002:c0a8:10a::1", "2001:0:4136:e378::1",
            "100::1", "4000::1",
        ).forEach { assertWithMessage(it).that(isPublicAddress(ip(it))).isFalse() }
    }

    @Test
    fun aPublicAddressIsPublic() {
        listOf("93.184.216.34", "2606:2800:220:1::1").forEach { assertWithMessage(it).that(isPublicAddress(ip(it))).isTrue() }
    }

    @Test
    fun aMappedAddressIsJudgedByItsIPv4Range() {
        fun v6(vararg tail: Int, mapped: Boolean): InetAddress {
            val bytes = ByteArray(16)
            if (mapped) bytes.fill(0xff.toByte(), 10, 12)
            tail.forEachIndexed { i, b -> bytes[12 + i] = b.toByte() }
            return Inet6Address.getByAddress(null, bytes, -1)
        }
        assertThat(isPublicAddress(v6(192, 168, 1, 10, mapped = true))).isFalse()
        assertThat(isPublicAddress(v6(127, 0, 0, 1, mapped = true))).isFalse()
        assertThat(isPublicAddress(v6(127, 0, 0, 1, mapped = false))).isFalse()
        assertThat(isPublicAddress(v6(93, 184, 216, 34, mapped = true))).isTrue()
    }

    // Dns

    @Test
    fun aNameWithAnyPrivateAddressIsRefused() {
        assertThrows(NotPublic::class.java) { PublicDns(FakeDns).lookup("mixed.example") }
        assertThrows(NotPublic::class.java) { PublicDns(FakeDns).lookup("localhost") }
    }

    @Test
    fun aNameWithOnlyPublicAddressesResolves() {
        assertThat(PublicDns(FakeDns).lookup("public.example")).containsExactly(ip("93.184.216.34"), ip("2606:2800:220:1::1"))
    }

    @Test
    fun aNameThatDoesNotExistIsUnreachableNotPrivate() {
        val e = assertThrows(UnknownHostException::class.java) { PublicDns(FakeDns).lookup("nowhere.example") }
        assertThat(e).isNotInstanceOf(NotPublic::class.java)
        assertThat(get("http://nowhere.example/")).isEqualTo(Fetched.Unreachable)
    }

    // The loop

    @Test
    fun aPageIsFetched() {
        server.enqueue(page("<html>turnip</html>"))
        assertThat(textOf(get())).isEqualTo("<html>turnip</html>")
    }

    @Test
    fun aRedirectIsFollowed() {
        server.enqueue(redirect("/1", 301))
        server.enqueue(redirect("2", 302))
        server.enqueue(redirect(link("/3"), 303))
        server.enqueue(redirect("/4", 307))
        server.enqueue(redirect("/5", 308))
        server.enqueue(page("<html>five</html>"))
        assertThat(textOf(get())).isEqualTo("<html>five</html>")
        assertThat((1..6).map { server.takeRequest().path }).containsExactly("/", "/1", "/2", "/3", "/4", "/5").inOrder()
    }

    @Test
    fun sixRedirectsAreRefused() {
        repeat(6) { server.enqueue(redirect("/again")) }
        server.enqueue(page())
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.TOO_MANY_REDIRECTS))
        assertThat(server.requestCount).isEqualTo(6)
    }

    @Test
    fun aRedirectToAPrivateHostIsRefused() {
        server.enqueue(redirect("http://192.168.1.10/"))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.LITERAL_ADDRESS))
        assertThat(server.requestCount).isEqualTo(1)
    }

    @Test
    fun aRedirectToANameThatResolvesPrivateIsRefused() {
        server.enqueue(redirect("http://inside.example:${server.port}/"))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.PRIVATE_ADDRESS))
        assertThat(server.requestCount).isEqualTo(1)
    }

    @Test
    fun aRedirectWithAUserNameIsRefused() {
        server.enqueue(redirect("http://a@localhost:${server.port}/"))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.USER))
        assertThat(server.requestCount).isEqualTo(1)
    }

    @Test
    fun aRedirectThatIsNotAWebLinkIsRefused() {
        server.enqueue(redirect("ftp://localhost/"))
        server.enqueue(redirect("https://localhost:${server.port}/"))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.SCHEME))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.SCHEME))
        assertThat(server.requestCount).isEqualTo(2)
    }

    @Test
    fun aRedirectWithoutALocationIsRefused() {
        server.enqueue(MockResponse().setResponseCode(302))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.STATUS))
    }

    @Test
    fun theWrongTypeIsRefused() {
        server.enqueue(page(type = "application/pdf"))
        server.enqueue(MockResponse().setBody("<html></html>").removeHeader("Content-Type"))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.TYPE))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.TYPE))
    }

    @Test
    fun anAllowedTypeIsReadWhateverItsCase() {
        server.enqueue(page("{}", type = "Application/JSON ; charset=utf-8"))
        assertThat(textOf(runBlocking { fetch().get(link(), setOf("application/json")) })).isEqualTo("{}")
    }

    @Test
    fun aPictureComesBackAsItsBytes() {
        server.enqueue(picture(byteArrayOf(1, 2, 3)))
        val fetched = runBlocking { fetch().get(link(), PHOTO_TYPES, PHOTO_MAX_BYTES) }
        assertThat((fetched as Fetched.Page).bytes).isEqualTo(byteArrayOf(1, 2, 3))
    }

    @Test
    fun aPictureOverFourMegabytesIsRefused() {
        server.enqueue(picture(ByteArray(4 * 1024 * 1024 + 1)))
        assertThat(runBlocking { fetch().get(link(), PHOTO_TYPES, PHOTO_MAX_BYTES) }).isEqualTo(Fetched.Refused(FetchRefusal.TOO_BIG))
    }

    @Test
    fun aPageIsStillCappedAtTwoMegabytes() {
        server.enqueue(page("x".repeat(3 * 1024 * 1024)))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.TOO_BIG))
    }

    @Test
    fun aPictureServedAsHtmlIsRefused() {
        server.enqueue(picture(byteArrayOf(1, 2, 3), type = "text/html"))
        assertThat(runBlocking { fetch().get(link(), PHOTO_TYPES, PHOTO_MAX_BYTES) }).isEqualTo(Fetched.Refused(FetchRefusal.TYPE))
    }

    @Test
    fun aBodyOverTwoMegabytesIsRefused() {
        server.enqueue(page("x".repeat(2 * 1024 * 1024 + 1)))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.TOO_BIG))
    }

    @Test
    fun aSlowAnswerIsUnreachable() {
        server.enqueue(page().setBodyDelay(2, TimeUnit.SECONDS))
        val impatient = loopbackClient().newBuilder().callTimeout(Duration.ofMillis(200)).build()
        assertThat(get(fetch = fetch(impatient))).isEqualTo(Fetched.Unreachable)
    }

    @Test
    fun aFetchThatTakesTooLongOverallIsUnreachable() {
        repeat(4) { server.enqueue(redirect("/again").setHeadersDelay(150, TimeUnit.MILLISECONDS)) }
        server.enqueue(page())
        val fetch = SafeFetch(loopbackClient(), local.copy(timeLimit = Duration.ofMillis(400)))
        assertThat(get(fetch = fetch)).isEqualTo(Fetched.Unreachable)
        assertThat(server.requestCount).isLessThan(5)
    }

    @Test
    fun aCancelledFetchStaysCancelled() = runBlocking {
        server.enqueue(page().setHeadersDelay(1, TimeUnit.SECONDS))
        val fetching = async(Dispatchers.Default) { fetch().get(link()) }
        assertThat(server.takeRequest(5, TimeUnit.SECONDS)).isNotNull()
        fetching.cancelAndJoin()
        assertThat(fetching.isCancelled).isTrue()
        assertThrows(CancellationException::class.java) { runBlocking { fetching.await() } }
        Unit
    }

    @Test
    fun a403IsRefused() {
        server.enqueue(page().setResponseCode(403))
        assertThat(get()).isEqualTo(Fetched.Refused(FetchRefusal.STATUS))
    }

    @Test
    fun noCookieIsSentBack() {
        server.enqueue(redirect("/next").setHeader("Set-Cookie", "session=abc; Path=/"))
        server.enqueue(page())
        assertThat(get()).isInstanceOf(Fetched.Page::class.java)
        server.takeRequest()
        assertThat(server.takeRequest().getHeader("Cookie")).isNull()
    }

    @Test
    fun theRequestCarriesNothingOfTheHouse() {
        server.enqueue(page())
        get()
        val request = server.takeRequest()
        assertThat(request.method).isEqualTo("GET")
        assertThat(request.headers.names().map { it.lowercase() })
            .containsExactly("host", "connection", "accept-encoding", "user-agent", "accept")
        assertThat(request.getHeader("User-Agent"))
            .isEqualTo("Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36")
    }

    @Test
    fun theRealClientIsLockedDown() {
        val client = SafeFetch.client()
        assertThat(client.followRedirects).isFalse()
        assertThat(client.followSslRedirects).isFalse()
        assertThat(client.proxy).isEqualTo(Proxy.NO_PROXY)
        assertThat(client.callTimeoutMillis).isEqualTo(15_000)
        assertThat(client.cookieJar).isEqualTo(CookieJar.NO_COOKIES)
        assertThat(client.cache).isNull()
        assertThat(client.dns).isInstanceOf(PublicDns::class.java)
        assertThrows(NotPublic::class.java) { client.dns.lookup("localhost") }
    }

    @Test
    fun aRefusalLogsOnlyItsReason() {
        server.enqueue(redirect("http://inside.example:${server.port}/"))
        get()
        assertThat(ShadowLog.getLogsForTag("RecipesWeb").map { it.msg }).containsExactly("fetch refused (PRIVATE_ADDRESS)")
    }

    @Test
    fun aPagePrintsOnlyItsLength() {
        assertThat(Fetched.Page("<html>turnip</html>".toByteArray()).toString()).doesNotContain("turnip")
    }
}

private fun ip(literal: String): InetAddress = InetAddress.getByName(literal)
