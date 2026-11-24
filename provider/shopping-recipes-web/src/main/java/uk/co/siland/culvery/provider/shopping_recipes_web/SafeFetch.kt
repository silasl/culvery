package uk.co.siland.culvery.provider.shopping_recipes_web

import android.util.Log
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import uk.co.siland.culvery.core.net.Answer
import uk.co.siland.culvery.core.net.BodyTooLarge
import uk.co.siland.culvery.core.net.await
import uk.co.siland.culvery.core.net.internetHttpClient
import uk.co.siland.culvery.core.net.withUserAgent

private const val TAG = "RecipesWeb"
private const val MAX_BYTES = 2L * 1024 * 1024
internal val PHOTO_TYPES = setOf("image/jpeg", "image/png", "image/webp")
internal const val PHOTO_MAX_BYTES = 4L * 1024 * 1024
private const val MAX_REDIRECTS = 5
private val TIME_LIMIT: Duration = Duration.ofSeconds(15)
private val REDIRECTS = setOf(301, 302, 303, 307, 308)
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36"

enum class FetchRefusal { SCHEME, PORT, USER, LITERAL_ADDRESS, PRIVATE_ADDRESS, TOO_MANY_REDIRECTS, TYPE, TOO_BIG, STATUS }

sealed interface Fetched {
    class Page(val bytes: ByteArray) : Fetched {
        val text: String get() = bytes.toString(Charsets.UTF_8)

        override fun toString() = "Page(${bytes.size} bytes)"
    }

    data class Refused(val why: FetchRefusal) : Fetched

    data object Unreachable : Fetched
}

/** What a fetch allows. Only tests loosen the defaults, to reach a server on the test machine. */
internal data class FetchRules(
    val schemes: Set<String> = setOf("https"),
    val port: Int? = 443,
    val allowLiteralHosts: Boolean = false,
    val types: Set<String> = setOf("text/html"),
    val timeLimit: Duration = TIME_LIMIT,
)

internal fun checkUrl(url: HttpUrl, rules: FetchRules): FetchRefusal? = when {
    url.scheme !in rules.schemes -> FetchRefusal.SCHEME
    url.username.isNotEmpty() || url.password.isNotEmpty() -> FetchRefusal.USER
    rules.port != null && url.port != rules.port -> FetchRefusal.PORT
    !rules.allowLiteralHosts && isLiteral(url.host) -> FetchRefusal.LITERAL_ADDRESS
    else -> null
}

private val DIGITS_AND_DOTS = Regex("""[\d.]+""")

// Wider than OkHttp's own test for a host it connects to without asking its Dns, and than inet_aton's forms.
private fun isLiteral(host: String): Boolean {
    if (':' in host || DIGITS_AND_DOTS.matches(host)) return true
    val last = host.trimEnd('.').substringAfterLast('.').lowercase()
    return last.isEmpty() || last.all { it.isDigit() } || last.startsWith("0x")
}

private class Block(spec: String) {
    private val start = InetAddress.getByName(spec.substringBefore('/')).address
    private val bits = spec.substringAfter('/').toInt()

    fun contains(address: ByteArray): Boolean = address.size == start.size &&
        (0 until bits).all { bit(address, it) == bit(start, it) }

    private fun bit(bytes: ByteArray, i: Int) = bytes[i / 8].toInt() shr (7 - i % 8) and 1
}

private val NOT_PUBLIC_V4 = listOf(
    "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16", "172.16.0.0/12", "192.0.0.0/24",
    "192.168.0.0/16", "198.18.0.0/15", "224.0.0.0/4", "240.0.0.0/4",
).map(::Block)

private val GLOBAL_V6 = Block("2000::/3")

private val NOT_PUBLIC_V6 = listOf(
    "fc00::/7", "fe80::/10", "ff00::/8", "64:ff9b::/96", "64:ff9b:1::/48", "2002::/16", "2001::/32",
).map(::Block)

internal fun isPublicAddress(address: InetAddress): Boolean {
    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
        address.isSiteLocalAddress || address.isMulticastAddress
    ) {
        return false
    }
    val bytes = address.address
    return when (bytes.size) {
        4 -> NOT_PUBLIC_V4.none { it.contains(bytes) }
        16 -> embeddedV4(bytes)?.let { v4 -> NOT_PUBLIC_V4.none { it.contains(v4) } }
            ?: (GLOBAL_V6.contains(bytes) && NOT_PUBLIC_V6.none { it.contains(bytes) })
        else -> false
    }
}

/** The IPv4 address inside an IPv4-mapped (`::ffff:a.b.c.d`) or IPv4-compatible (`::a.b.c.d`) address. */
private fun embeddedV4(bytes: ByteArray): ByteArray? {
    if ((0 until 10).any { bytes[it] != 0.toByte() }) return null
    val mapped = bytes[10] == 0xff.toByte() && bytes[11] == 0xff.toByte()
    val compatible = bytes[10] == 0.toByte() && bytes[11] == 0.toByte()
    return if (mapped || compatible) bytes.copyOfRange(12, 16) else null
}

/** A name that resolves to an address the fetch may not reach; an [UnknownHostException] so OkHttp passes it through. */
internal class NotPublic : UnknownHostException()

/** Every address OkHttp connects to for a name comes from here, so each one is checked. */
internal class PublicDns(
    private val delegate: Dns = Dns.SYSTEM,
    private val allowed: (InetAddress) -> Boolean = ::isPublicAddress,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> =
        delegate.lookup(hostname).also { addresses -> if (!addresses.all(allowed)) throw NotPublic() }
}

/** The one fetch of a link a person supplied (spec 5.3): it never reaches the tablet or the home network. */
@Singleton
internal class SafeFetch(private val client: OkHttpClient, private val rules: FetchRules = FetchRules()) {
    @Inject
    constructor() : this(client())

    private val one = Mutex()

    suspend fun get(link: String, types: Set<String> = rules.types, maxBytes: Long = MAX_BYTES): Fetched = one.withLock {
        try {
            withTimeout(rules.timeLimit.toMillis()) { follow(link, types, maxBytes) }
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "fetch failed (${e::class.simpleName})")
            Fetched.Unreachable
        }
    }

    private suspend fun follow(link: String, types: Set<String>, maxBytes: Long): Fetched {
        var url = link.toHttpUrlOrNull() ?: return refused(FetchRefusal.SCHEME)
        repeat(MAX_REDIRECTS + 1) {
            checkUrl(url, rules)?.let { return refused(it) }
            val request = Request.Builder().url(url).header("Accept", types.joinToString(", ")).build()
            val answer = try {
                client.newCall(request).await(maxBytes)
            } catch (e: NotPublic) {
                return refused(FetchRefusal.PRIVATE_ADDRESS)
            } catch (e: BodyTooLarge) {
                return refused(FetchRefusal.TOO_BIG)
            } catch (e: IOException) {
                Log.w(TAG, "fetch failed (${e::class.simpleName})")
                return Fetched.Unreachable
            }
            when (answer.code) {
                in REDIRECTS -> {
                    val location = answer.headers["Location"] ?: return refused(FetchRefusal.STATUS)
                    url = url.resolve(location) ?: return refused(FetchRefusal.SCHEME)
                }
                in 200..299 -> return if (typeOf(answer) in types) Fetched.Page(answer.bytes) else refused(FetchRefusal.TYPE)
                else -> return refused(FetchRefusal.STATUS)
            }
        }
        return refused(FetchRefusal.TOO_MANY_REDIRECTS)
    }

    private fun typeOf(answer: Answer): String? = answer.headers["Content-Type"]?.substringBefore(';')?.trim()?.lowercase()

    private fun refused(why: FetchRefusal): Fetched {
        Log.w(TAG, "fetch refused (${why.name})")
        return Fetched.Refused(why)
    }

    companion object {
        fun client(dns: Dns = PublicDns()): OkHttpClient = internetHttpClient()
            .followRedirects(false)
            .followSslRedirects(false)
            .proxy(Proxy.NO_PROXY)
            .callTimeout(TIME_LIMIT)
            .dns(dns)
            .cookieJar(CookieJar.NO_COOKIES)
            .cache(null)
            .withUserAgent(USER_AGENT)
            .build()
    }
}
