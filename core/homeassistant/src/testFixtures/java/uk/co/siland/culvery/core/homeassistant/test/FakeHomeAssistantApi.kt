package uk.co.siland.culvery.core.homeassistant.test

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import okhttp3.HttpUrl
import uk.co.siland.culvery.core.homeassistant.EntityState
import uk.co.siland.culvery.core.homeassistant.HaProblem
import uk.co.siland.culvery.core.homeassistant.HomeAssistantApi
import uk.co.siland.culvery.core.homeassistant.HomeAssistantException
import uk.co.siland.culvery.core.homeassistant.HomeAssistantLink
import uk.co.siland.culvery.core.homeassistant.RegistryEntry

/** Home Assistant in memory: [states] answers the reads, [socket] feeds every open follow, and each call is recorded. */
class FakeHomeAssistantApi : HomeAssistantApi {
    val states: MutableMap<String, EntityState> = mutableMapOf()

    private val _calls = mutableListOf<String>()

    /** `"certificate"`, `"check"`, `"states"`, `"state vacuum.hoover"`, `"picture camera.door"`, `"service vacuum/start vacuum.hoover"`, `"… preset_mode=eco"`. */
    val calls: List<String> get() = _calls

    private val _checked = mutableListOf<HomeAssistantLink>()

    /** The link each [check] was given, in order. */
    val checked: List<HomeAssistantLink> get() = _checked

    private val _follows = mutableListOf<Set<String>>()

    /** The ids each socket opened for, in order. */
    val follows: List<Set<String>> get() = _follows

    private val _cancelled = mutableListOf<Set<String>>()

    /** The ids of each socket its collector closed, in order. */
    val cancelled: List<Set<String>> get() = _cancelled

    /** How many open sockets were closed by their collector. */
    val cancels: Int get() = _cancelled.size

    /** The next call of any kind fails with this. */
    var failNext: HaProblem? = null

    /** Every call fails with this until cleared. */
    var failAll: HaProblem? = null

    /** Runs as a service call succeeds; may throw. */
    var onService: (domain: String, service: String, entityId: String, data: Map<String, String>) -> Unit = { _, _, _, _ -> }

    /** What [registry] returns, unless [registryProblem] is set. */
    var registry: List<RegistryEntry> = emptyList()

    /** [registry] fails with this when set. */
    var registryProblem: HaProblem? = null

    /** What [picture] returns for each camera; one with no entry has no picture. */
    val pictures: MutableMap<String, ByteArray?> = mutableMapOf()

    /** [picture] fails with this when set. */
    var pictureProblem: HaProblem? = null

    /** What every open follow emits, whatever ids it follows. */
    val socket = MutableSharedFlow<Map<String, EntityState?>>(extraBufferCapacity = 16)

    /** What [certificate] returns: the pin of the certificate Home Assistant presents. */
    var certificate: String = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8="

    /** When set, [check] waits for it. */
    var gate: CompletableDeferred<Unit>? = null

    private class Open(val ids: Set<String>, val drop: CompletableDeferred<HaProblem> = CompletableDeferred())

    private val open = mutableListOf<Open>()

    /** Ends the open follow for [ids], or the one opened last when [ids] is null, with [problem], as a socket that closes or is refused. */
    fun dropSocket(problem: HaProblem, ids: Set<String>? = null) {
        val socket = if (ids == null) open.lastOrNull() else open.lastOrNull { it.ids == ids }
        checkNotNull(socket) { "No socket is open" }.drop.complete(problem)
    }

    override suspend fun certificate(base: HttpUrl): String {
        _calls += "certificate"
        failIfAsked()
        return certificate
    }

    override suspend fun check(link: HomeAssistantLink) {
        _calls += "check"
        _checked += link
        gate?.await()
        failIfAsked()
    }

    override suspend fun states(link: HomeAssistantLink): List<EntityState> {
        _calls += "states"
        failIfAsked()
        return states.values.toList()
    }

    override suspend fun state(link: HomeAssistantLink, entityId: String): EntityState? {
        _calls += "state $entityId"
        failIfAsked()
        return states[entityId]
    }

    override suspend fun callService(link: HomeAssistantLink, domain: String, service: String, entityId: String, data: Map<String, String>) {
        _calls += (listOf("service $domain/$service $entityId") + data.map { (k, v) -> "$k=$v" }).joinToString(" ")
        failIfAsked()
        onService(domain, service, entityId, data)
    }

    override suspend fun picture(link: HomeAssistantLink, entityId: String, timeoutMs: Long): ByteArray? {
        _calls += "picture $entityId"
        failIfAsked()
        pictureProblem?.let { throw HomeAssistantException(it) }
        return pictures[entityId]
    }

    override suspend fun registry(link: HomeAssistantLink): List<RegistryEntry> {
        _calls += "registry"
        failIfAsked()
        registryProblem?.let { throw HomeAssistantException(it) }
        return registry
    }

    override fun follow(link: HomeAssistantLink, entityIds: Set<String>): Flow<Map<String, EntityState?>> = channelFlow {
        _follows += entityIds
        val mine = Open(entityIds).also { open += it }
        launch { socket.collect { send(it) } }
        val problem = try {
            mine.drop.await()
        } catch (e: CancellationException) {
            _cancelled += entityIds
            throw e
        } finally {
            open -= mine
        }
        throw HomeAssistantException(problem)
    }

    private fun failIfAsked() {
        val problem = failNext ?: failAll ?: return
        failNext = null
        throw HomeAssistantException(problem)
    }
}
