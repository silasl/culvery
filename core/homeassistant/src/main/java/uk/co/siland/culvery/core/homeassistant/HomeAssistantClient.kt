package uk.co.siland.culvery.core.homeassistant

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.ConnectionPool
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import uk.co.siland.culvery.core.net.AndroidNetwork
import uk.co.siland.culvery.core.net.Answer
import uk.co.siland.culvery.core.net.BodyTooLarge
import uk.co.siland.culvery.core.net.await
import uk.co.siland.culvery.core.net.homeHttpClient

/** A REST call gives up after this (11 §4.3). */
const val COMMAND_TIMEOUT_MS = 5_000L

/** The socket pings this often, so a NAS that vanishes is noticed. */
const val PING_MS = 30_000L

/** A whole `GET /api/states` runs to some hundreds of KB; past this isn't Home Assistant's answer. */
const val MAX_ANSWER_BYTES = 4_000_000L

/** A picture may be this long (26 §5.4). */
const val MAX_PICTURE_BYTES = 4_000_000L

/** Frames the socket may have waiting for the collector; a fuller queue ends the socket. */
internal const val SOCKET_QUEUE = 256

/** A longer message ends the socket. OkHttp holds a whole message before handing it over, so this bounds the queue and the parsing, not the read. */
internal const val MAX_SOCKET_MESSAGE_CHARS = 4_000_000

private const val POLICY_VIOLATION = 1008
private const val MESSAGE_TOO_BIG = 1009

private const val TAG = "HomeAssistantClient"
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val SUBSCRIPTION_ID = 1
private const val NORMAL_CLOSURE = 1000
private val PICTURE_TYPES = setOf("image/jpeg", "image/png")
private val JSON_TYPE = "application/json".toMediaType()

/** Why a call to Home Assistant failed (11 §6). */
enum class HaProblem { UNREACHABLE, OFFLINE, TOKEN_REFUSED, BLOCKED, NOT_HOME_ASSISTANT, REFUSED, NOT_LINKED, CERTIFICATE_CHANGED }

/** A failed call. The message is the problem alone and there is never a cause: either could quote the address or the token. */
class HomeAssistantException(val problem: HaProblem) : Exception("Home Assistant: ${problem.name}")

interface HomeAssistantApi {
    /**
     * The pin of the certificate an https [base] presents, read with one `GET /auth/providers` that carries no token or
     * cookie. A 403 is [HaProblem.BLOCKED]; any other answer but a 2xx with Home Assistant's list of login providers is
     * [HaProblem.NOT_HOME_ASSISTANT]. A failed connection is unreachable, offline or [HaProblem.CERTIFICATE_CHANGED].
     */
    suspend fun certificate(base: HttpUrl): String

    /** `GET /api/`: returns when it answers as Home Assistant and takes the token. */
    suspend fun check(link: HomeAssistantLink)

    suspend fun states(link: HomeAssistantLink): List<EntityState>

    /** `GET /api/states/<id>`; null on 404. */
    suspend fun state(link: HomeAssistantLink, entityId: String): EntityState?

    /** `POST /api/services/<domain>/<service>` with `entity_id` and [data] in the body. */
    suspend fun callService(
        link: HomeAssistantLink,
        domain: String,
        service: String,
        entityId: String,
        data: Map<String, String> = emptyMap(),
    )

    /**
     * `GET /api/camera_proxy/<entityId>`, waiting up to [timeoutMs]. The bytes of a JPEG or PNG; null on 404, on any other
     * content type and on a longer body. Never captured.
     */
    suspend fun picture(link: HomeAssistantLink, entityId: String, timeoutMs: Long): ByteArray?

    /** The entity registry as Home Assistant lists it for display (12 §4.1), read over its own short socket. */
    suspend fun registry(link: HomeAssistantLink): List<RegistryEntry>

    /**
     * One socket: auth, `subscribe_entities` for [entityIds], then the followed entities after each event, a missing one
     * null. Ends by throwing [HomeAssistantException] when the socket closes.
     */
    fun follow(link: HomeAssistantLink, entityIds: Set<String>): Flow<Map<String, EntityState?>>
}

/**
 * Home Assistant's REST and WebSocket APIs (11 §4.2, §4.3). Every failure is a [HomeAssistantException] and logs the call
 * and its outcome only (11 §6). [http] follows no redirect and retries nothing. A link with a pin goes through
 * [pinnedHttp], which trusts only that key; one with a pin and an http base is refused before anything is sent.
 */
class HomeAssistantClient internal constructor(
    internal val http: OkHttpClient,
    private val online: () -> Boolean,
    private val registryTimeoutMs: Long = COMMAND_TIMEOUT_MS,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val capture: (HaCall, String) -> Unit,
) : HomeAssistantApi {
    @Inject
    constructor(@ApplicationContext context: Context) :
        this(homeHttpClient(COMMAND_TIMEOUT_MS), AndroidNetwork(context)::online, capture = HaCapture::log)

    /** The base of each certificate read, with a pool of its own that is emptied after every read. */
    internal val probeHttp: OkHttpClient = http.newBuilder().connectionPool(ConnectionPool()).build()

    private class Clients(val rest: OkHttpClient, val socket: OkHttpClient)

    private fun OkHttpClient.withSocketPing() = newBuilder().pingInterval(Duration.ofMillis(PING_MS)).build()

    private val unpinned = Clients(http, http.withSocketPing())

    private val pinned = ConcurrentHashMap<String, Clients>()

    /** The client for links pinned to [pin]: only that key is trusted, over a pool of its own. */
    internal fun pinnedHttp(pin: String): OkHttpClient = clientsFor(pin).rest

    private fun clientsFor(pin: String): Clients = pinned.computeIfAbsent(pin) {
        val trust = HomeAssistantTrust.pinned(pin)
        val rest = http.newBuilder()
            .connectionPool(ConnectionPool())
            .sslSocketFactory(HomeAssistantTrust.socketFactory(trust), trust)
            .hostnameVerifier(HomeAssistantTrust.anyHostname)
            .build()
        Clients(rest, rest.withSocketPing())
    }

    private fun clientsFor(link: HomeAssistantLink): Clients {
        val pin = link.pin ?: return unpinned
        if (!link.baseUrl.isHttps) throw HomeAssistantException(HaProblem.NOT_LINKED)
        return clientsFor(pin)
    }

    override suspend fun certificate(base: HttpUrl): String {
        require(base.isHttps) { "Only an https address has a certificate" }
        val seen = HomeAssistantTrust.capturing()
        val url = base.newBuilder().addPathSegment("auth").addPathSegment("providers").build()
        try {
            val answer = send(HaCall.CERTIFICATE, probeClient(seen), Request.Builder().url(url))
            val providers = withContext(Dispatchers.Default) { HaJson.authProviders(answer.text) }
            if (!providers) refuse(HaCall.CERTIFICATE, answer, HaProblem.NOT_HOME_ASSISTANT)
        } finally {
            // Closing a TLS connection writes to it, which Android refuses on the main thread.
            withContext(NonCancellable + io) { probeHttp.connectionPool.evictAll() }
        }
        return seen.pin ?: run {
            val what = HaCall.CERTIFICATE
            Log.w(TAG, "${what.label} failed (no certificate)")
            throw HomeAssistantException(HaProblem.UNREACHABLE)
        }
    }

    /** A client for one certificate read: [seen] decides trust, over [probeHttp]'s pool. */
    internal fun probeClient(seen: X509TrustManager): OkHttpClient = probeHttp.newBuilder()
        .sslSocketFactory(HomeAssistantTrust.socketFactory(seen), seen)
        .hostnameVerifier(HomeAssistantTrust.anyHostname)
        .build()

    override suspend fun check(link: HomeAssistantLink) {
        val answer = send(HaCall.CHECK, link, request(link, "api", ""))
        val running = answer.code != HTTP_NOT_FOUND && withContext(Dispatchers.Default) { HaJson.apiRunning(answer.text) }
        if (!running) refuse(HaCall.CHECK, answer, HaProblem.NOT_HOME_ASSISTANT)
    }

    override suspend fun states(link: HomeAssistantLink): List<EntityState> =
        read(HaCall.STATES, send(HaCall.STATES, link, request(link, "api", "states")), HaJson::states)

    override suspend fun state(link: HomeAssistantLink, entityId: String): EntityState? {
        val answer = send(HaCall.STATE, link, request(link, "api", "states", entityId), missingIsNull = true)
        return if (answer.code == HTTP_NOT_FOUND) null else read(HaCall.STATE, answer, HaJson::state)
    }

    override suspend fun picture(link: HomeAssistantLink, entityId: String, timeoutMs: Long): ByteArray? {
        val patient = clientsFor(link).rest.newBuilder()
            .callTimeout(Duration.ofMillis(timeoutMs))
            .readTimeout(Duration.ofMillis(timeoutMs))
            .writeTimeout(Duration.ofMillis(timeoutMs))
            .build()
        val answer = try {
            send(HaCall.PICTURE, patient, request(link, "api", "camera_proxy", entityId), missingIsNull = true, maxBytes = MAX_PICTURE_BYTES)
        } catch (e: BodyTooLarge) {
            return null
        }
        val type = answer.headers["Content-Type"]?.substringBefore(';')?.trim()?.lowercase()
        return answer.bytes.takeIf { answer.code != HTTP_NOT_FOUND && type in PICTURE_TYPES }
    }

    override suspend fun callService(link: HomeAssistantLink, domain: String, service: String, entityId: String, data: Map<String, String>) {
        val body = buildJsonObject {
            put("entity_id", entityId)
            data.forEach { (name, value) -> put(name, value) }
        }
        send(HaCall.SERVICE, link, request(link, "api", "services", domain, service).post(body.toString().toRequestBody(JSON_TYPE)))
    }

    override suspend fun registry(link: HomeAssistantLink): List<RegistryEntry> {
        val what = HaCall.REGISTRY
        val inbox = Channel<Frame>(SOCKET_QUEUE)
        val socket = clientsFor(link).socket.newWebSocket(request(link, "api", "websocket").build(), listener(inbox))
        try {
            return withTimeoutOrNull(registryTimeoutMs) {
                var entries: List<RegistryEntry>? = null
                for (frame in inbox) {
                    if (frame is Frame.Ended) socketEnded(frame)
                    when (val message = socketMessage((frame as Frame.Text).text)) {
                        SocketMessage.AuthRequired -> socket.send(authMessage(link).toString())
                        SocketMessage.AuthOk -> socket.send(registryMessage().toString())
                        SocketMessage.AuthInvalid -> socketFailure(HaProblem.TOKEN_REFUSED)
                        is SocketMessage.Result -> {
                            if (!message.success) socketFailure(HaProblem.REFUSED)
                            entries = withContext(Dispatchers.Default) {
                                try {
                                    HaJson.registry(frame.text)
                                } catch (e: HaJsonException) {
                                    Log.w(TAG, "${what.label} failed (${e::class.simpleName})")
                                    throw HomeAssistantException(HaProblem.UNREACHABLE)
                                }
                            }
                            break
                        }
                        else -> Unit
                    }
                }
                entries
            } ?: run {
                Log.w(TAG, "${what.label} timed out")
                throw HomeAssistantException(unreachableOrOffline())
            }
        } finally {
            socket.close(NORMAL_CLOSURE, null)
        }
    }

    override fun follow(link: HomeAssistantLink, entityIds: Set<String>): Flow<Map<String, EntityState?>> = flow {
        val inbox = Channel<Frame>(SOCKET_QUEUE)
        val socket = clientsFor(link).socket.newWebSocket(request(link, "api", "websocket").build(), listener(inbox))
        val current = mutableMapOf<String, EntityState>()
        try {
            for (frame in inbox) {
                if (frame is Frame.Ended) socketEnded(frame)
                val text = (frame as Frame.Text).text
                capture(HaCall.SOCKET, text)
                val entities = when (val message = socketMessage(text)) {
                    SocketMessage.AuthRequired -> {
                        socket.send(authMessage(link).toString())
                        null
                    }
                    SocketMessage.AuthOk -> {
                        socket.send(subscribeMessage(entityIds).toString())
                        null
                    }
                    SocketMessage.AuthInvalid -> socketFailure(HaProblem.TOKEN_REFUSED)
                    is SocketMessage.Result -> if (message.success) null else socketFailure(HaProblem.REFUSED)
                    is SocketMessage.Entities -> message
                    SocketMessage.Other -> null
                }
                if (entities != null) {
                    current.putAll(entities.added.filterKeys { it in entityIds })
                    entities.changed.forEach { (id, change) -> current[id]?.let { current[id] = it.apply(change) } }
                    current.keys.removeAll(entities.removed)
                    emit(entityIds.associateWith { current[it] })
                }
            }
        } finally {
            socket.close(NORMAL_CLOSURE, null)
        }
    }

    private sealed interface Frame {
        class Text(val text: String) : Frame

        /** How the socket ended: an HTTP or close [code], or the [error] that broke it. Logged only if the collector is still there. */
        class Ended(val problem: HaProblem, val code: Int?, val error: Throwable?) : Frame
    }

    /** Hands the socket's messages and its end to the collector, which owns all the state. */
    private fun listener(inbox: Channel<Frame>) = object : WebSocketListener() {
        private val dropped = AtomicBoolean(false)

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (dropped.get()) return
            if (text.length > MAX_SOCKET_MESSAGE_CHARS) {
                Log.w(TAG, "socket message too large")
                dropSocket(webSocket, MESSAGE_TOO_BIG)
            } else if (inbox.trySend(Frame.Text(text)).isFailure) {
                dropSocket(webSocket, POLICY_VIOLATION)
            }
        }

        /** Queues the end after the frames already waiting; with no room it closes the inbox, so the collector still throws once it has drained. */
        private fun end(problem: HaProblem, code: Int?, error: Throwable?) {
            if (inbox.trySend(Frame.Ended(problem, code, error)).isFailure) inbox.close(HomeAssistantException(problem))
        }

        /** Only the first drop acts: a second `close` would fail and cancel the connection before the close frame goes out. */
        private fun dropSocket(webSocket: WebSocket, code: Int) {
            if (!dropped.compareAndSet(false, true)) return
            end(HaProblem.UNREACHABLE, null, null)
            if (!webSocket.close(code, null)) webSocket.cancel()
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            end(unreachableOrOffline(), code, null)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            val problem = when (response?.code) {
                HTTP_UNAUTHORIZED -> HaProblem.TOKEN_REFUSED
                HTTP_FORBIDDEN -> HaProblem.BLOCKED
                else -> failureProblem(t)
            }
            end(problem, response?.code, t)
        }
    }

    private fun socketEnded(frame: Frame.Ended): Nothing {
        val what = HaCall.SOCKET
        val error = frame.error
        if (frame.code != null) {
            Log.w(TAG, "${what.label} ended (${frame.code})")
        } else if (error != null) {
            Log.w(TAG, "${what.label} failed (${error::class.simpleName})")
        }
        throw HomeAssistantException(frame.problem)
    }

    private fun authMessage(link: HomeAssistantLink): JsonObject = buildJsonObject {
        put("type", "auth")
        put("access_token", link.token)
    }

    private fun subscribeMessage(entityIds: Set<String>): JsonObject = buildJsonObject {
        put("id", SUBSCRIPTION_ID)
        put("type", "subscribe_entities")
        put("entity_ids", buildJsonArray { entityIds.forEach { add(JsonPrimitive(it)) } })
    }

    private fun registryMessage(): JsonObject = buildJsonObject {
        put("id", SUBSCRIPTION_ID)
        put("type", "config/entity_registry/list_for_display")
    }

    private fun socketMessage(text: String): SocketMessage = try {
        HaJson.socket(text)
    } catch (e: HaJsonException) {
        val what = HaCall.SOCKET
        Log.w(TAG, "${what.label} failed (${e::class.simpleName})")
        throw HomeAssistantException(HaProblem.UNREACHABLE)
    }

    private fun socketFailure(problem: HaProblem): Nothing {
        val what = HaCall.SOCKET
        Log.w(TAG, "${what.label} refused by Home Assistant")
        throw HomeAssistantException(problem)
    }

    private fun unreachableOrOffline() = if (online()) HaProblem.UNREACHABLE else HaProblem.OFFLINE

    /** OkHttp wraps the trust manager's refusal, so it is looked for down the causes. */
    private fun failureProblem(e: Throwable) =
        if (generateSequence(e) { it.cause }.any { it is CertificateChanged }) HaProblem.CERTIFICATE_CHANGED else unreachableOrOffline()

    /** The URL under the link's base, with the token; an empty last segment is a trailing slash. */
    private fun request(link: HomeAssistantLink, vararg segments: String): Request.Builder {
        // The base's own path is "/", one empty segment, which the first added segment replaces.
        val url = link.baseUrl.newBuilder().apply { segments.forEach(::addPathSegment) }.build()
        return try {
            Request.Builder().url(url).header("Authorization", "Bearer ${link.token}")
        } catch (e: IllegalArgumentException) {
            // OkHttp refuses a header character; Check stops such a token, so only a future path gets here.
            throw HomeAssistantException(HaProblem.TOKEN_REFUSED)
        }
    }

    private suspend fun send(what: HaCall, link: HomeAssistantLink, builder: Request.Builder, missingIsNull: Boolean = false): Answer =
        send(what, clientsFor(link).rest, builder, missingIsNull)

    private suspend fun send(
        what: HaCall,
        client: OkHttpClient,
        builder: Request.Builder,
        missingIsNull: Boolean = false,
        maxBytes: Long? = null,
    ): Answer {
        val answer = try {
            client.newCall(builder.build()).await(maxBytes ?: MAX_ANSWER_BYTES)
        } catch (e: IOException) {
            // A caller that sets its own limit says what a longer body means.
            if (e is BodyTooLarge && maxBytes != null) throw e
            Log.w(TAG, "${what.label} failed (${e::class.simpleName})")
            throw HomeAssistantException(failureProblem(e))
        }
        if (what != HaCall.PICTURE) capture(what, answer.text)
        when {
            answer.code in 200..299 -> Unit
            // No token was sent, so only an IP ban's 403 says more than "not Home Assistant".
            what == HaCall.CERTIFICATE && answer.code != HTTP_FORBIDDEN -> refuse(what, answer, HaProblem.NOT_HOME_ASSISTANT)
            answer.code == HTTP_UNAUTHORIZED -> refuse(what, answer, HaProblem.TOKEN_REFUSED)
            answer.code == HTTP_FORBIDDEN -> refuse(what, answer, HaProblem.BLOCKED)
            answer.code == HTTP_NOT_FOUND && (missingIsNull || what == HaCall.CHECK) -> Unit
            what == HaCall.SERVICE -> refuse(what, answer, HaProblem.REFUSED)
            else -> refuse(what, answer, HaProblem.UNREACHABLE)
        }
        return answer
    }

    private suspend fun <T> read(what: HaCall, answer: Answer, parse: (String) -> T): T = withContext(Dispatchers.Default) {
        try {
            parse(answer.text)
        } catch (e: HaJsonException) {
            Log.w(TAG, "${what.label} failed (${e::class.simpleName})")
            throw HomeAssistantException(HaProblem.UNREACHABLE)
        }
    }

    private fun refuse(what: HaCall, answer: Answer, problem: HaProblem): Nothing {
        Log.w(TAG, "${what.label} failed (${answer.code})")
        throw HomeAssistantException(problem)
    }
}
