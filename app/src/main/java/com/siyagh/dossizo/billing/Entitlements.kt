package com.siyagh.dossizo.billing

/** Un droit correspond à un produit Google Play. Un nouveau produit s'ajoute ici. */
enum class Entitlement(val productId: String) {
    REMOVE_ADS("remove_ads"),
}

data class Entitlements(
    val active: Set<Entitlement> = emptySet(),
    val pending: Set<Entitlement> = emptySet(),
) {
    val adsRemoved: Boolean get() = Entitlement.REMOVE_ADS in active
}

enum class PurchaseStatus { PURCHASED, PENDING, OTHER }

data class OwnedProduct(
    val productIds: List<String>,
    val status: PurchaseStatus,
    val acknowledged: Boolean,
    val token: String,
)

object EntitlementResolver {
    /**
     * [owned] vaut null si Google Play n'a pas répondu : le dernier état connu est conservé.
     * Une liste vide est une vraie réponse : un achat remboursé perd alors son droit.
     */
    fun resolve(previous: Entitlements, owned: List<OwnedProduct>?): Entitlements {
        if (owned == null) return previous
        return Entitlements(
            active = owned.entitlementsWith(PurchaseStatus.PURCHASED),
            pending = owned.entitlementsWith(PurchaseStatus.PENDING),
        )
    }

    fun toAcknowledge(owned: List<OwnedProduct>): List<OwnedProduct> =
        owned.filter { it.status == PurchaseStatus.PURCHASED && !it.acknowledged }

    private fun List<OwnedProduct>.entitlementsWith(status: PurchaseStatus): Set<Entitlement> =
        filter { it.status == status }
            .flatMap { it.productIds }
            .mapNotNull { id -> Entitlement.entries.find { it.productId == id } }
            .toSet()
}
