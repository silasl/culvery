package uk.co.siland.culvery.provider.shopping_recipes_web

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.net.InetAddress
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog
import uk.co.siland.culvery.capability.shopping.recipes.PageFailure
import uk.co.siland.culvery.capability.shopping.recipes.PageRead

@RunWith(RobolectricTestRunner::class)
class WebRecipeReaderTest {
    private val server = MockWebServer()
    private val local = FetchRules(schemes = setOf("http"), port = null)

    @Before
    fun start() = server.start(InetAddress.getByName("127.0.0.1"), 0)

    @After
    fun stop() = server.shutdown()

    private object LoopbackDns : Dns {
        override fun lookup(hostname: String) = listOf(InetAddress.getByName("127.0.0.1"))
    }

    private fun reader() = WebRecipeReader(SafeFetch(SafeFetch.client(PublicDns(LoopbackDns) { true }), local))

    private fun link() = server.url("/secret-path").newBuilder().host("localhost").build().toString()

    private fun read(link: String = link()) = runBlocking { reader().read(link) }

    private fun resource(name: String) = checkNotNull(javaClass.getResource(name)).readText()

    private fun page(body: String, type: String = "text/html") =
        MockResponse().setHeader("Content-Type", type).setBody(body)

    @Test
    fun aPageWithARecipeIsFound() {
        server.enqueue(page(resource("/pages/two.html")))

        val read = read() as PageRead.Found

        assertThat(read.recipes).hasSize(2)
    }

    @Test
    fun aPageWithoutIsNoRecipe() {
        server.enqueue(page(resource("/pages/none.html")))

        assertThat(read()).isEqualTo(PageRead.Failed(PageFailure.NO_RECIPE))
    }

    @Test
    fun anUnreachableSiteIsCantReach() {
        val link = link()
        server.shutdown()

        assertThat(read(link)).isEqualTo(PageRead.Failed(PageFailure.CANT_REACH))
    }

    @Test
    fun aRefusedFetchIsRefused() {
        server.enqueue(page("plain words", type = "text/plain"))

        assertThat(read()).isEqualTo(PageRead.Failed(PageFailure.REFUSED))
    }

    @Test
    fun aGoustoLinkIsReadFromGoustosService() {
        val strict = FetchRules()
        val toServer = SafeFetch.client(PublicDns(LoopbackDns) { true }).newBuilder().addInterceptor { chain ->
            val asked = chain.request()
            assertThat(asked.url.host).isEqualTo("production-api.gousto.co.uk")
            assertThat(asked.url.encodedPath).isEqualTo("/cmsreadbroker/v1/recipe/parsnip-crumble")
            chain.proceed(asked.newBuilder().url(server.url("/answer")).build())
        }.build()
        server.enqueue(page(resource("/gousto/recipe.json"), type = "application/json"))

        val read = runBlocking {
            WebRecipeReader(SafeFetch(toServer, strict)).read("https://www.gousto.co.uk/cookbook/parsnip-crumble")
        }

        assertThat((read as PageRead.Found).recipes.single().serves).isEqualTo("4")
    }

    private fun photo(address: String = link(), reader: WebRecipeReader = reader()) = runBlocking { reader.photo(address) }

    private fun picture(type: String = "image/png") =
        MockResponse().setHeader("Content-Type", type).setBody(Buffer().write(byteArrayOf(1, 2, 3)))

    @Test
    fun photoReturnsTheBytes() {
        server.enqueue(picture())

        assertThat(photo()).isEqualTo(byteArrayOf(1, 2, 3))
    }

    @Test
    fun photoIsNullWhenRefused() {
        server.enqueue(picture(type = "text/html"))

        assertThat(photo()).isNull()
    }

    @Test
    fun photoIsNullWhenUnreachable() {
        val address = link()
        server.shutdown()

        assertThat(photo(address)).isNull()
    }

    @Test
    fun photoOfAPrivateAddressIsNull() {
        server.enqueue(picture())
        val publicOnly = WebRecipeReader(SafeFetch(SafeFetch.client(PublicDns(LoopbackDns)), local))

        assertThat(photo(reader = publicOnly)).isNull()
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun noLogLineCarriesALinkOrAHost() {
        server.enqueue(page("plain words", type = "text/plain"))
        read()
        val gone = link()
        server.shutdown()
        read(gone)

        val lines = ShadowLog.getLogsForTag("RecipesWeb")
        assertThat(lines).hasSize(2)
        lines.forEach { line ->
            val text = "${line.msg} ${line.throwable}"
            listOf("localhost", "127.0.0.1", "secret-path", server.port.toString(), "http").forEach {
                assertWithMessage(text).that(text).doesNotContain(it)
            }
        }
    }
}
