package uk.co.siland.culvery.core.homeassistant

import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import uk.co.siland.culvery.core.plugin.ApplicationScope
import uk.co.siland.culvery.core.plugin.ScreenLit
import uk.co.siland.culvery.core.plugin.Startable
import uk.co.siland.culvery.core.plugin.WallClock
import uk.co.siland.culvery.core.plugin.polling
import uk.co.siland.culvery.core.plugin.retryWithBackoff

/** After a command, Home Assistant is read this often to see it take (11 §6). */
const val CONFIRM_EVERY_MS = 5_000L

/** A command that hasn't shown by then didn't take (11 §6). */
const val CONFIRM_FOR_MS = 30_000L

private const val TAG = "HomeAssistant"

/** The problems that are the link's, not one device's or Check's. */
private val LINK_PROBLEMS = setOf(HaProblem.UNREACHABLE, HaProblem.OFFLINE, HaProblem.TOKEN_REFUSED, HaProblem.BLOCKED, HaProblem.CERTIFICATE_CHANGED)

/** A REST call that met these while a socket is live is a busy NAS, not a lost one: the socket's ping would know. */
private val PASSING_PROBLEMS = setOf(HaProblem.UNREACHABLE, HaProblem.OFFLINE)

private class SocketEnded : Exception("The Home Assistant socket ended")

/** What a socket follows, and for which link; a new generation reopens it. */
private data class Follow(val link: HomeAssistantLink, val generation: Int, val ids: Set<String>)

/** One socket message about the always-followed entities: each as the message left it, a missing one null. [opened] marks the full read as a socket opens. */
class Heard(val states: Map<String, EntityState?>, val opened: Boolean) {
    override fun toString() = "Heard(${states.size} entities, opened=$opened)"
}

/** One message of the open socket, and whether it is the first since the socket opened. */
private data class Message(val states: Map<String, EntityState?>, val opened: Boolean)

/**
 * The one way to Home Assistant (11 §4.3): its entities as last read, the link's [problem], one socket following what
 * screens [watch], open only while a link is saved and the screen is lit, and one of its own for what [listen] follows,
 * open whatever the screen shows. After a refused token nothing but [check] reaches Home Assistant, which can ban an
 * address after failed logins, until a Check of the saved link succeeds.
 */
@Singleton
class HomeAssistant(
    private val api: HomeAssistantApi,
    private val saved: Flow<HomeAssistantLink?>,
    private val lit: StateFlow<Boolean>,
    private val clock: WallClock,
    private val scope: CoroutineScope,
) : Startable {
    @Inject
    constructor(
        api: HomeAssistantApi,
        settings: HomeAssistantSettings,
        lit: ScreenLit,
        clock: WallClock,
        @ApplicationScope scope: CoroutineScope,
    ) : this(api, settings.link, lit.lit, clock, scope)

    // Guards the link against the cache and the problem, so nothing read under an old link lands after a new one.
    private val lock = Any()

    private val _link = MutableStateFlow<HomeAssistantLink?>(null)
    val link: StateFlow<HomeAssistantLink?> = _link.asStateFlow()

    private val _entities = MutableStateFlow<Map<String, EntityState?>>(emptyMap())

    /** Each entity as last read; a null value is one Home Assistant doesn't have. */
    val entities: StateFlow<Map<String, EntityState?>> = _entities.asStateFlow()

    private val _problem = MutableStateFlow<HaProblem?>(null)

    /** What is wrong with the link: unreachable, offline, a refused token or a blocked tablet (11 §6). */
    val problem: StateFlow<HaProblem?> = _problem.asStateFlow()

    private val generation = MutableStateFlow(0)

    /** What the watched socket has reported since it opened; empty while none is. Guarded by [lock]. */
    private var liveIds: Set<String> = emptySet()

    /** Whether the listening socket has delivered a message since it last opened. Guarded by [lock]. */
    private var listenLive = false

    private val _liveSince = MutableStateFlow<Long?>(null)

    /** When the watched socket reported its first event; null while it is not live (12 §6). */
    val liveSince: StateFlow<Long?> = _liveSince.asStateFlow()

    private val listened = MutableStateFlow<Set<String>>(emptySet())

    /** Where [listen]'s collector takes the listening socket's messages from; guarded by [lock]. */
    private var heard: Channel<Heard>? = null

    private val watchers = MutableStateFlow<Map<Int, Set<String>>>(emptyMap())
    private val nextWatcher = AtomicInteger()

    /** How many screens watch, for their tests. */
    internal val watching: Int get() = watchers.value.size

    /** The link in use, or else the saved one, which is there before [start] has collected the store. */
    suspend fun savedLink(): HomeAssistantLink? = _link.value ?: saved.first()

    /** `GET /api/` with [link]. When [link] is the saved one, success clears the problem and reopens both sockets. */
    suspend fun check(link: HomeAssistantLink) {
        api.check(link)
        synchronized(lock) {
            if (link == _link.value) {
                generation.update { it + 1 }
                _problem.value = null
            }
        }
    }

    /** The pin of the certificate [base] presents, read without the token; a failure is not the link's problem. */
    suspend fun certificate(base: HttpUrl): String = api.certificate(base)

    /** One entity, null when Home Assistant has none by that id. */
    suspend fun read(entityId: String): EntityState? = calling { link ->
        api.state(link, entityId).also { state -> cache(link) { it + (entityId to state) } }
    }

    /** [entityId] as it is now: from the cache while the open socket reports it, else read. */
    suspend fun current(entityId: String): EntityState? {
        val entities = _entities.value
        val live = synchronized(lock) { entityId in liveIds }
        return if (live && entityId in entities) entities[entityId] else read(entityId)
    }

    /** The entity registry, read over its own socket. */
    suspend fun registry(): List<RegistryEntry> = calling { link -> api.registry(link) }

    /** Every entity; one cached but no longer listed is cached as gone. */
    suspend fun states(): List<EntityState> = calling { link ->
        api.states(link).also { states ->
            cache(link) { old -> old.mapValues { null } + states.associateBy { it.entityId } }
        }
    }

    suspend fun call(domain: String, service: String, entityId: String, data: Map<String, String> = emptyMap()) = calling { link ->
        api.callService(link, domain, service, entityId, data)
    }

    /**
     * Waits until [done] holds for [entityId], reading it every [CONFIRM_EVERY_MS] and counting what the socket
     * brings. Only a state seen after the wait began counts. Returns the state that satisfied it, null when
     * [timeoutMs] pass first; a failed read is ridden out, and thrown at the timeout only if no read succeeded.
     */
    suspend fun awaitEntity(entityId: String, timeoutMs: Long, done: (EntityState) -> Boolean): EntityState? {
        // A socket change or a read builds a new instance; an unrelated update carries this one along.
        val before = _entities.value[entityId]
        var readOnce = false
        var failure: HomeAssistantException? = null
        val matched = withTimeoutOrNull(timeoutMs) {
            channelFlow {
                launch {
                    while (true) {
                        delay(CONFIRM_EVERY_MS)
                        val state = try {
                            read(entityId).also { readOnce = true }
                        } catch (e: HomeAssistantException) {
                            failure = e
                            null
                        }
                        state?.let { send(it) }
                    }
                }
                _entities.collect { entities -> entities[entityId]?.takeIf { it !== before }?.let { send(it) } }
            }.first(done)
        }
        if (matched == null && !readOnce) failure?.let { throw it }
        return matched
    }

    /**
     * Follows [ids] whatever the screen shows, and gives every socket message about them, in order, none dropped however
     * slow the collector. For one collector; collecting again replaces the ids.
     */
    fun listen(ids: Flow<Set<String>>): Flow<Heard> = flow {
        val queue = Channel<Heard>(Channel.UNLIMITED)
        synchronized(lock) { heard = queue }
        try {
            coroutineScope {
                launch { ids.collect { listened.value = it } }
                for (message in queue) emit(message)
            }
        } finally {
            synchronized(lock) {
                if (heard === queue) {
                    heard = null
                    listened.value = emptySet()
                }
            }
            queue.close()
        }
    }

    /** A camera entity's picture now; null when Home Assistant has none to give. */
    suspend fun picture(entityId: String, timeoutMs: Long): ByteArray? = calling { link -> api.picture(link, entityId, timeoutMs) }

    /** A screen follows [ids] while it shows; call the result when it goes. */
    fun watch(ids: Flow<Set<String>>): () -> Unit {
        val key = nextWatcher.getAndIncrement()
        watchers.update { it + (key to emptySet()) }
        val job = scope.launch { ids.collect { set -> watchers.update { if (key in it) it + (key to set) else it } } }
        val stopped = AtomicBoolean(false)
        return {
            if (stopped.compareAndSet(false, true)) {
                job.cancel()
                watchers.update { it - key }
            }
        }
    }

    /** Records a link problem; a refused token stays until a Check or a new link, whatever fails after it. */
    internal fun failed(problem: HaProblem) {
        if (problem in LINK_PROBLEMS) _problem.update { if (it == HaProblem.TOKEN_REFUSED) it else problem }
    }

    override fun start() {
        scope.launch {
            saved.collect { new ->
                synchronized(lock) {
                    if (new != _link.value) {
                        _link.value = new
                        _entities.value = emptyMap()
                        _problem.value = null
                    }
                }
            }
        }
        val union = watchers.map { it.values.flatten().toSet() }.distinctUntilChanged()
        scope.launch { combine(union, listened) { watched, always -> watched + always }.collect { HaCapture.keep = it } }
        val refused = _problem.map { it == HaProblem.TOKEN_REFUSED }.distinctUntilChanged()
        scope.launch {
            combine(_link, generation, lit, union, refused) { link, gen, isLit, ids, isRefused ->
                link?.takeIf { isLit && ids.isNotEmpty() && !isRefused }?.let { Follow(it, gen, ids) }
            }
                .distinctUntilChanged()
                .collectLatest { follow ->
                    if (follow != null) {
                        polling(TAG) { following(follow) }
                    }
                }
        }
        scope.launch {
            combine(_link, generation, listened, refused) { link, gen, ids, isRefused ->
                link?.takeIf { ids.isNotEmpty() && !isRefused }?.let { Follow(it, gen, ids) }
            }
                .distinctUntilChanged()
                .collectLatest { follow ->
                    if (follow != null) {
                        polling(TAG) { listening(follow) }
                    }
                }
        }
    }

    /** The socket for [follow], reopened with backoff, [dropped] running as it closes; its first message after each open is marked. */
    private fun socket(follow: Follow, dropped: () -> Unit): Flow<Message> = flow {
        var opened = true
        emitAll(
            api.follow(follow.link, follow.ids).map { states -> Message(states, opened).also { opened = false } }.catch { e ->
                // Retrying would send the refused token again; a Check or a new link restarts this.
                if (e is HomeAssistantException && e.problem == HaProblem.TOKEN_REFUSED) {
                    record(follow.link, e.problem)
                    awaitCancellation()
                }
                throw e
            },
        )
        throw SocketEnded()
    }
        .retryWithBackoff { e ->
            dropped()
            // A refused subscription (too old a Home Assistant) would otherwise retry for ever behind Checking.
            if (e is HomeAssistantException) record(follow.link, if (e.problem == HaProblem.REFUSED) HaProblem.UNREACHABLE else e.problem)
            Log.w(TAG, "The socket dropped (${e::class.simpleName}); reopening")
        }

    /** The watched socket; its first event after each open is the full read (11 §4.3). */
    private suspend fun following(follow: Follow) = try {
        socket(follow, ::socketClosed).collect { (states, _) ->
            synchronized(lock) {
                if (follow.link == _link.value) {
                    _entities.update { it + states }
                    if (liveIds.isEmpty()) _liveSince.value = clock.nowMillis()
                    liveIds = follow.ids
                    cleared()
                }
            }
        }
    } finally {
        socketClosed()
    }

    /** The listening socket: every message goes to [listen]'s collector as it came. */
    private suspend fun listening(follow: Follow) = try {
        socket(follow, ::listenClosed).collect { (states, opened) ->
            synchronized(lock) {
                if (follow.link == _link.value) {
                    listenLive = true
                    cleared()
                    heard?.trySend(Heard(follow.ids.associateWith { states[it] }, opened))
                }
            }
        }
    } finally {
        listenClosed()
    }

    private fun listenClosed() = synchronized(lock) { listenLive = false }

    private fun socketClosed() = synchronized(lock) {
        liveIds = emptySet()
        _liveSince.value = null
    }

    private suspend fun <T> calling(block: suspend (HomeAssistantLink) -> T): T {
        val link = savedLink() ?: throw HomeAssistantException(HaProblem.NOT_LINKED)
        if (_problem.value == HaProblem.TOKEN_REFUSED) throw HomeAssistantException(HaProblem.TOKEN_REFUSED)
        val result = try {
            block(link)
        } catch (e: HomeAssistantException) {
            record(link, e.problem, fromRest = true)
            throw e
        }
        synchronized(lock) { if (link == _link.value) cleared() }
        return result
    }

    private fun record(link: HomeAssistantLink, problem: HaProblem, fromRest: Boolean = false) = synchronized(lock) {
        val passing = fromRest && (liveIds.isNotEmpty() || listenLive) && problem in PASSING_PROBLEMS
        if (link == _link.value && !passing) failed(problem)
    }

    /** A refused token stays until a Check: a call that raced it doesn't clear it. */
    private fun cleared() = _problem.update { if (it == HaProblem.TOKEN_REFUSED) it else null }

    private fun cache(link: HomeAssistantLink, change: (Map<String, EntityState?>) -> Map<String, EntityState?>) = synchronized(lock) {
        if (link == _link.value) _entities.update(change)
    }
}
