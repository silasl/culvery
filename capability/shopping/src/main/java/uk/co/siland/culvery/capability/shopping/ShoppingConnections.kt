package uk.co.siland.culvery.capability.shopping

import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.co.siland.culvery.capability.shopping.recipes.RECIPES_ALREADY
import uk.co.siland.culvery.capability.shopping.recipes.RecipeFiles
import uk.co.siland.culvery.capability.shopping.recipes.RecipePhotoFiles
import uk.co.siland.culvery.capability.shopping.recipes.RecipeSource
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStore
import uk.co.siland.culvery.capability.shopping.recipes.forConnection
import uk.co.siland.culvery.capability.shopping.recipes.recipesAdded
import uk.co.siland.culvery.core.access.AccessControl
import uk.co.siland.culvery.core.access.mayManageConnections
import uk.co.siland.culvery.core.plugin.AccountUse
import uk.co.siland.culvery.core.plugin.ApplicationScope
import uk.co.siland.culvery.core.plugin.Connection
import uk.co.siland.culvery.core.plugin.Toaster
import uk.co.siland.culvery.core.plugin.UnreachableException
import uk.co.siland.culvery.core.plugin.attempt
import uk.co.siland.culvery.core.plugin.couldNotConnect
import uk.co.siland.culvery.core.plugin.textKey

private const val TAG = "ShoppingConnections"

/**
 * Turning the shopping list on and off (10 §4.10, §4.11): the Admin check, and finishing what a provider's screen
 * connected. Connecting, stopping and clearing what was learned each need an Admin's fresh PIN.
 */
@Singleton
class ShoppingConnections @Inject constructor(
    private val store: ShoppingStore,
    private val providers: Set<@JvmSuppressWildcards ShoppingProvider>,
    private val recipeSources: Set<@JvmSuppressWildcards RecipeSource>,
    private val recipes: RecipeStore,
    private val recipeFiles: RecipeFiles,
    private val photoFiles: RecipePhotoFiles,
    private val sync: ShoppingSync,
    private val lock: ShoppingLock,
    private val loop: ShoppingDrainLoop,
    private val learning: ShoppingLearning,
    private val access: AccessControl,
    private val toaster: Toaster,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /** The one provider Settings offers: the debug sample when one is bound, else the first (10 §5, ruling 24). */
    val offered: ShoppingProvider? = providers.firstOrNull { !it.descriptor.userConnectable } ?: providers.firstOrNull()

    /** connections.manage: an Admin's fresh PIN every time. */
    suspend fun mayConnect(): Boolean = access.mayManageConnections()

    /**
     * Stores what the provider's screen connected, on the application scope so leaving Settings can't cancel it, then
     * reads the list once, which seeds the favourites. The check waits for the lock to be free: it takes the lock itself.
     */
    fun connected(connection: Connection) {
        scope.launch {
            lock.withLock {
                store.connect(connection)
                sync.connectionChanged()
            }
            deletePhotos()
            readAfterConnecting()
        }
    }

    // A failed first read is made again by the next check.
    private suspend fun readAfterConnecting() {
        attempt({ sync.check() }) { e -> Log.w(TAG, "The first read after connecting failed (${e::class.simpleName})") }
    }

    /** The permission is given again for the same connection: the queue is untouched and drains. */
    fun reallowed(connection: Connection) {
        scope.launch { replace(connection) }
    }

    /** Makes the list again (it was deleted where it lives), keeping what is queued. False if the PIN was refused or Google could not be reached. */
    suspend fun remakeList(): Boolean {
        if (!mayConnect()) return false
        val stored = store.connectionNow() ?: return false
        val provider = providers.forConnection(stored.connection) ?: return false
        return attempt({
            replace(provider.remakeList(stored.connection))
            true
        }) { e ->
            Log.w(TAG, "Couldn't make the list again (${e::class.simpleName})")
            toaster.show(couldNotConnect(provider.descriptor.displayName, unreachable = e is UnreachableException), urgent = true)
            false
        }
    }

    /** Makes the Recipes list again and clears the tablet's copy, leaving the shopping list's health and queue; false if refused or failed. */
    suspend fun remakeRecipes(): Boolean {
        if (!mayConnect()) return false
        return withRecipeSource(false, { e -> Log.w(TAG, "Couldn't make the Recipes list again (${e::class.simpleName})") }) { stored, source ->
            val entries = source.remakeRecipes(stored.connection)
            val remade = lock.withLock {
                val now = store.connectionNow(stored.connection.id) ?: return@withLock false
                store.mergeConfig(now, entries)
                recipes.saveRead(emptyList())
                true
            }
            if (remade) deletePhotos()
            remade
        }
    }

    /** Whether the tablet's recipes folder holds a recipe to add. */
    suspend fun hasRecipeFiles(): Boolean = recipeFiles.any()

    /** Adds a recipe for each file whose title isn't an open recipe's (24 §5.9); the count, or null if refused or failed, keeping what was added. */
    suspend fun addRecipeFiles(): Int? {
        if (access.authorise(ShoppingPermissions.ADD_RECIPES) == null) return null
        return withRecipeSource(null, { e -> Log.w(TAG, "Couldn't add the recipe files (${e::class.simpleName})") }) { stored, source ->
            val files = recipeFiles.read()
            val read = source.recipes(stored.connection)
            // The read may have found or made the list: the adds need its entries.
            val conn = lock.withLock { store.connectionNow(stored.connection.id)?.let { store.mergeConfig(it, read.config) } }
                ?: return@withRecipeSource null
            val known = read.recipes.mapTo(HashSet()) { textKey(it.title) }
            var added = 0
            for ((title, note) in files) {
                if (!known.add(textKey(title))) continue
                val task = source.addRecipe(conn, title, note)
                added++
                val stillConnected = lock.withLock { store.connectionNow(stored.connection.id)?.also { recipes.put(task) } != null }
                if (!stillConnected) break
            }
            toaster.show(if (added == 0) RECIPES_ALREADY else recipesAdded(added))
            added
        }
    }

    /** [block] with the connection and its recipe source; else [orElse], after [logFailure] and a toast if it threw. */
    private suspend inline fun <T> withRecipeSource(
        orElse: T,
        logFailure: (Exception) -> Unit,
        block: (StoredShopping, RecipeSource) -> T,
    ): T {
        val stored = store.connectionNow() ?: return orElse
        val provider = providers.forConnection(stored.connection) ?: return orElse
        val source = recipeSources.forConnection(stored.connection) ?: return orElse
        return attempt({ block(stored, source) }) { e ->
            logFailure(e)
            toaster.show(couldNotConnect(provider.descriptor.displayName, unreachable = e is UnreachableException), urgent = true)
            orElse
        }
    }

    private suspend fun replace(connection: Connection) {
        val replaced = lock.withLock {
            // Stopped since the screens opened: nothing to put back.
            val present = store.connectionNow(connection.id) != null
            if (present) {
                store.replaceConnection(connection)
                sync.connectionChanged()
                store.setHealth(ShoppingHealth.OK)
                // What waited out a backoff for the missing permission or list can go now.
                store.makeQueueDue()
            }
            present
        }
        if (replaced) loop.wake()
    }

    // Run to the end even if the caller is cancelled: the rows are already gone, so nothing later would delete the files.
    private suspend fun deletePhotos() = withContext(NonCancellable) { photoFiles.sweep(emptySet()) }

    /** How many unsent changes stopping would lose. */
    suspend fun queued(): Int = store.queueNow().size

    /** The connection, the last read and the queue go; what was learned stays. */
    suspend fun stop(): Boolean {
        if (!mayConnect()) return false
        val service = store.connectionNow()?.let { stored ->
            providers.forConnection(stored.connection)?.descriptor?.displayName ?: stored.connection.label
        }
        lock.withLock {
            store.stop()
            sync.connectionChanged()
        }
        deletePhotos()
        if (service != null) toaster.show("Stopped using $service.")
        return true
    }

    suspend fun forget(item: Learned): Boolean {
        if (access.authorise(ShoppingPermissions.SUGGESTIONS, label = "Forget ${item.text}") == null) return false
        learning.forget(item.key)
        toaster.show("Forgot ${item.text}.")
        return true
    }

    suspend fun clearSuggestions(): Boolean {
        if (access.authorise(ShoppingPermissions.SUGGESTIONS) == null) return false
        learning.clear()
        toaster.show("Suggestions cleared.")
        return true
    }
}

/** Shopping uses the account its stored connection names (10 §4.10). */
class ShoppingAccountUse @Inject constructor(private val store: ShoppingStore) : AccountUse {
    override suspend fun uses(account: String): Boolean =
        store.connectionNow()?.connection?.config?.get(SHOPPING_CONFIG_ACCOUNT)?.equals(account, ignoreCase = true) == true
}
