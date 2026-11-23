package uk.co.siland.culvery.capability.shopping

import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import uk.co.siland.culvery.capability.shopping.recipes.RECIPES_ALREADY
import uk.co.siland.culvery.capability.shopping.recipes.RecipeFiles
import uk.co.siland.culvery.capability.shopping.recipes.RecipeSource
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStore
import uk.co.siland.culvery.capability.shopping.recipes.recipesAdded
import uk.co.siland.culvery.core.access.AccessControl
import uk.co.siland.culvery.core.access.mayManageConnections
import uk.co.siland.culvery.core.plugin.AccountUse
import uk.co.siland.culvery.core.plugin.ApplicationScope
import uk.co.siland.culvery.core.plugin.Connection
import uk.co.siland.culvery.core.plugin.Toaster
import uk.co.siland.culvery.core.plugin.UnreachableException
import uk.co.siland.culvery.core.plugin.WallClock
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
    private val sync: ShoppingSync,
    private val lock: ShoppingLock,
    private val loop: ShoppingDrainLoop,
    private val learning: ShoppingLearning,
    private val access: AccessControl,
    private val toaster: Toaster,
    private val clock: WallClock,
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

    /**
     * Makes the Recipes list again (it was deleted where it lives) and clears the tablet's copy. The shopping list's own
     * health and queue are left as they are. False if the PIN was refused or the list could not be made.
     */
    suspend fun remakeRecipes(): Boolean {
        if (!mayConnect()) return false
        val stored = store.connectionNow() ?: return false
        val provider = providers.forConnection(stored.connection) ?: return false
        val source = recipeSources.firstOrNull { it.providerId == stored.connection.providerId } ?: return false
        return attempt({
            val entries = source.remakeRecipes(stored.connection)
            lock.withLock {
                // Merged into the connection as it stands, so a Shopping list remade meanwhile isn't put back (24 ruling 14).
                val now = store.connectionNow()?.takeIf { it.connection.id == stored.connection.id } ?: return@withLock false
                store.replaceConnection(now.connection.copy(config = now.connection.config + entries))
                recipes.saveRead(emptyList(), clock.nowMillis())
                true
            }
        }) { e ->
            Log.w(TAG, "Couldn't make the Recipes list again (${e::class.simpleName})")
            toaster.show(couldNotConnect(provider.descriptor.displayName, unreachable = e is UnreachableException), urgent = true)
            false
        }
    }

    /** Whether the tablet's recipes folder holds a recipe to add. */
    suspend fun hasRecipeFiles(): Boolean = recipeFiles.any()

    /**
     * Adds a recipe for each file whose title isn't an open recipe's (24 §5.9). The files are read and the source called
     * without the lock; each store write holds it. Null if the PIN was refused or the source failed, in which case what
     * was added stays and the failure is shown instead of a count.
     */
    suspend fun addRecipeFiles(): Int? {
        if (!mayConnect()) return null
        val stored = store.connectionNow() ?: return null
        val provider = providers.forConnection(stored.connection) ?: return null
        val source = recipeSources.firstOrNull { it.providerId == stored.connection.providerId } ?: return null
        val files = recipeFiles.read()
        return attempt({
            val known = source.recipes(stored.connection).recipes.mapTo(HashSet()) { textKey(it.title) }
            var added = 0
            for ((title, note) in files) {
                if (!known.add(textKey(title))) continue
                val task = source.addRecipe(stored.connection, title, note)
                added++
                val stillConnected = lock.withLock {
                    val now = store.connectionNow()?.takeIf { it.connection.id == stored.connection.id }
                    if (now != null) recipes.put(task)
                    now != null
                }
                if (!stillConnected) break
            }
            toaster.show(if (added == 0) RECIPES_ALREADY else recipesAdded(added))
            added
        }) { e ->
            Log.w(TAG, "Couldn't add the recipe files (${e::class.simpleName})")
            toaster.show(couldNotConnect(provider.descriptor.displayName, unreachable = e is UnreachableException), urgent = true)
            null
        }
    }

    private suspend fun replace(connection: Connection) {
        val replaced = lock.withLock {
            // Stopped since the screens opened: nothing to put back.
            val present = store.connectionNow()?.connection?.id == connection.id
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
