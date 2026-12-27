package com.siyagh.dossizo

import com.siyagh.dossizo.ads.AdHistory
import com.siyagh.dossizo.ads.AdPolicy
import com.siyagh.dossizo.billing.Entitlement
import com.siyagh.dossizo.billing.EntitlementResolver
import com.siyagh.dossizo.billing.Entitlements
import com.siyagh.dossizo.billing.OwnedProduct
import com.siyagh.dossizo.billing.PurchaseStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonetizationTest {
    private val start = 1_800_000_000_000L
    private val minute = 60_000L
    private val day = 20_000L

    private fun afterOperations(count: Int, from: AdHistory = AdHistory()) =
        (1..count).fold(from) { history, _ -> AdPolicy.onOperationCompleted(history) }

    @Test
    fun `aucune publicite a la premiere operation`() {
        assertFalse(AdPolicy.canShow(AdHistory(), start, day))
        assertFalse(AdPolicy.canShow(afterOperations(1), start, day))
        assertTrue(AdPolicy.canShow(afterOperations(2), start, day))
    }

    @Test
    fun `une publicite au plus toutes les deux operations`() {
        val shown = AdPolicy.onAdShown(afterOperations(2), start, day)
        val later = start + 60 * minute
        assertFalse(AdPolicy.canShow(shown, later, day))
        assertFalse(AdPolicy.canShow(afterOperations(1, shown), later, day))
        assertTrue(AdPolicy.canShow(afterOperations(2, shown), later, day))
    }

    @Test
    fun `trois minutes d'ecart`() {
        val history = afterOperations(5, AdPolicy.onAdShown(afterOperations(2), start, day))
        assertFalse(AdPolicy.canShow(history, start + 3 * minute - 1, day))
        assertTrue(AdPolicy.canShow(history, start + 3 * minute, day))
    }

    @Test
    fun `quatre par jour puis remise a zero le lendemain`() {
        var history = AdHistory()
        var now = start
        repeat(4) {
            history = afterOperations(2, history)
            assertTrue(AdPolicy.canShow(history, now, day))
            history = AdPolicy.onAdShown(history, now, day)
            now += 10 * minute
        }
        history = afterOperations(2, history)
        assertFalse(AdPolicy.canShow(history, now, day))
        assertTrue(AdPolicy.canShow(history, now, day + 1))
        assertEquals(1, AdPolicy.onAdShown(history, now, day + 1).adsToday)
    }

    @Test
    fun `une horloge reculee ne bloque ni ne debloque`() {
        val history = afterOperations(2, AdPolicy.onAdShown(afterOperations(2), start, day))
        val earlier = start - 1000 * minute
        assertFalse(AdPolicy.canShow(history, earlier, day))
        val repaired = AdPolicy.repairClock(history, earlier)
        assertFalse(AdPolicy.canShow(repaired, earlier, day))
        assertTrue(AdPolicy.canShow(repaired, earlier + 3 * minute, day))
    }

    @Test
    fun `aucun prechargement inutile`() {
        assertFalse(AdPolicy.shouldPreload(AdHistory(), start, day))
        assertTrue(AdPolicy.shouldPreload(afterOperations(1), start, day))
        val capped = afterOperations(1).copy(adsToday = 4, day = day)
        assertFalse(AdPolicy.shouldPreload(capped, start, day))
    }

    private fun owned(status: PurchaseStatus, acknowledged: Boolean = false, id: String = "remove_ads") =
        OwnedProduct(listOf(id), status, acknowledged, "token")

    private val active = Entitlements(active = setOf(Entitlement.REMOVE_ADS))

    @Test
    fun `un achat confirme retire les publicites`() {
        assertTrue(EntitlementResolver.resolve(Entitlements(), listOf(owned(PurchaseStatus.PURCHASED))).adsRemoved)
    }

    @Test
    fun `un achat en attente ne donne pas encore le droit`() {
        val result = EntitlementResolver.resolve(Entitlements(), listOf(owned(PurchaseStatus.PENDING)))
        assertFalse(result.adsRemoved)
        assertEquals(setOf(Entitlement.REMOVE_ADS), result.pending)
    }

    @Test
    fun `hors connexion le dernier etat connu est garde`() {
        assertEquals(active, EntitlementResolver.resolve(active, null))
        assertEquals(Entitlements(), EntitlementResolver.resolve(Entitlements(), null))
    }

    @Test
    fun `un achat rembourse perd son droit`() {
        assertFalse(EntitlementResolver.resolve(active, emptyList()).adsRemoved)
    }

    @Test
    fun `un produit inconnu est ignore`() {
        val result = EntitlementResolver.resolve(Entitlements(), listOf(owned(PurchaseStatus.PURCHASED, id = "autre")))
        assertEquals(Entitlements(), result)
    }

    @Test
    fun `seuls les achats confirmes et non accuses sont accuses`() {
        val fresh = owned(PurchaseStatus.PURCHASED)
        val list = listOf(fresh, owned(PurchaseStatus.PURCHASED, acknowledged = true), owned(PurchaseStatus.PENDING))
        assertEquals(listOf(fresh), EntitlementResolver.toAcknowledge(list))
    }
}
