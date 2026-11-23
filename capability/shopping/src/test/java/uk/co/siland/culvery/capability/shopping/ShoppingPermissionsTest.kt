package uk.co.siland.culvery.capability.shopping

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import uk.co.siland.culvery.core.access.CorePermissionSource
import uk.co.siland.culvery.core.access.PermissionRegistry
import uk.co.siland.culvery.core.access.PinReason
import uk.co.siland.culvery.core.access.pinReasonText
import uk.co.siland.culvery.core.household.Role

class ShoppingPermissionsTest {
    private val registry = PermissionRegistry(setOf(CorePermissionSource(), ShoppingPermissionSource()))

    /** An Admin's action that the signed-in session covers, so opening Settings is PIN enough. Fails if the id, label, role or freshPin differs. */
    @Test
    fun addingRecipesIsAnAdminsAndNeedsNoFreshPin() {
        assertThat(ShoppingPermissions.ADD_RECIPES).isEqualTo("shopping.recipes.add")
        assertThat(Role.entries.filter { registry.isGranted(it, ShoppingPermissions.ADD_RECIPES) }).containsExactly(Role.ADMIN)
        val def = registry.require(ShoppingPermissions.ADD_RECIPES)
        assertThat(pinReasonText(PinReason.Generic, def.label)).isEqualTo("Enter your PIN to add recipes.")
        assertThat(def.freshPin).isFalse()
    }

    @Test
    fun clearingSuggestionsStillTakesAFreshPin() {
        assertThat(registry.require(ShoppingPermissions.SUGGESTIONS).freshPin).isTrue()
    }
}
