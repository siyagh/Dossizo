package com.siyagh.dossizo.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.siyagh.dossizo.data.AppPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class OfferMessage { PURCHASED, PENDING, FAILED, RESTORED, NOTHING_TO_RESTORE, STORE_UNAVAILABLE }

data class OfferState(
    val price: String? = null,
    val loading: Boolean = false,
    val message: OfferMessage? = null,
)

class BillingRepository(
    context: Context,
    private val preferences: AppPreferences,
    private val scope: CoroutineScope,
) {
    private val _entitlements = MutableStateFlow<Entitlements?>(null)

    /** Null tant que le dernier état connu n'a pas été lu. */
    val entitlements: StateFlow<Entitlements?> = _entitlements.asStateFlow()

    private val _offer = MutableStateFlow(OfferState())
    val offer: StateFlow<OfferState> = _offer.asStateFlow()

    private var product: ProductDetails? = null
    private val refreshLock = Mutex()
    private val firstRefresh = CompletableDeferred<Unit>()

    private val purchasesListener = PurchasesUpdatedListener { result, purchases -> onPurchases(result, purchases) }

    private val client = BillingClient.newBuilder(context)
        .setListener(purchasesListener)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    init {
        scope.launch { _entitlements.value = preferences.entitlements() }
    }

    /** Attend la première réponse de Google Play, sans bloquer l'application si elle tarde. */
    suspend fun awaitFirstCheck() {
        withTimeoutOrNull(FIRST_CHECK_TIMEOUT_MS) { firstRefresh.await() }
        entitlements.first { it != null }
    }

    /** Relit les achats. Renvoie faux si Google Play est injoignable : l'état connu est alors conservé. */
    suspend fun refresh(): Boolean = refreshLock.withLock {
        val previous = entitlements.first { it != null }!!
        val owned = if (connect()) queryPurchases() else null
        apply(EntitlementResolver.resolve(previous, owned))
        owned?.let { acknowledge(it) }
        firstRefresh.complete(Unit)
        owned != null
    }

    suspend fun loadOffer() {
        _offer.update { it.copy(loading = true, message = null) }
        product = if (connect()) queryProduct() else null
        val price = product?.oneTimePurchaseOfferDetails?.formattedPrice
        _offer.update {
            it.copy(
                price = price,
                loading = false,
                message = if (price == null) OfferMessage.STORE_UNAVAILABLE else it.message,
            )
        }
    }

    suspend fun restore() {
        _offer.update { it.copy(loading = true, message = null) }
        val reached = refresh()
        val message = when {
            !reached -> OfferMessage.STORE_UNAVAILABLE
            entitlements.value?.adsRemoved == true -> OfferMessage.RESTORED
            entitlements.value?.pending?.isNotEmpty() == true -> OfferMessage.PENDING
            else -> OfferMessage.NOTHING_TO_RESTORE
        }
        _offer.update { it.copy(loading = false, message = message) }
    }

    fun buy(activity: Activity) {
        val details = product ?: return
        _offer.update { it.copy(message = null) }
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).build()
        val result = client.launchBillingFlow(
            activity,
            BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(productParams)).build(),
        )
        if (result.responseCode != BillingResponseCode.OK) onPurchases(result, null)
    }

    private fun onPurchases(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingResponseCode.OK, BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch {
                refresh()
                val pending = purchases.orEmpty().any { it.purchaseState == Purchase.PurchaseState.PENDING }
                val message = when {
                    entitlements.value?.adsRemoved == true -> OfferMessage.PURCHASED
                    pending || entitlements.value?.pending?.isNotEmpty() == true -> OfferMessage.PENDING
                    else -> OfferMessage.FAILED
                }
                _offer.update { it.copy(message = message) }
            }
            BillingResponseCode.USER_CANCELED -> Unit
            else -> _offer.update { it.copy(message = OfferMessage.FAILED) }
        }
    }

    private suspend fun apply(value: Entitlements) {
        if (value == _entitlements.value) return
        _entitlements.value = value
        preferences.setEntitlements(value)
    }

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return withTimeoutOrNull(CONNECTION_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                client.startConnection(object : BillingClientStateListener {
                    override fun onBillingSetupFinished(result: BillingResult) {
                        if (continuation.isActive) continuation.resume(result.responseCode == BillingResponseCode.OK)
                    }

                    override fun onBillingServiceDisconnected() {
                        if (continuation.isActive) continuation.resume(false)
                    }
                })
            }
        } ?: false
    }

    private suspend fun queryPurchases(): List<OwnedProduct>? = suspendCancellableCoroutine { continuation ->
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            val owned = purchases.map { it.toOwnedProduct() }.takeIf { result.responseCode == BillingResponseCode.OK }
            if (continuation.isActive) continuation.resume(owned)
        }
    }

    private suspend fun queryProduct(): ProductDetails? = suspendCancellableCoroutine { continuation ->
        val wanted = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(Entitlement.REMOVE_ADS.productId)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(wanted)).build()
        client.queryProductDetailsAsync(params) { _, result ->
            if (continuation.isActive) continuation.resume(result.productDetailsList.firstOrNull())
        }
    }

    /** Un échec n'est pas définitif : l'accusé de réception est retenté à la prochaine vérification. */
    private fun acknowledge(owned: List<OwnedProduct>) {
        EntitlementResolver.toAcknowledge(owned).forEach { purchase ->
            val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.token).build()
            client.acknowledgePurchase(params) { }
        }
    }

    private fun Purchase.toOwnedProduct() = OwnedProduct(
        productIds = productsList.map { it.productId },
        status = when (purchaseState) {
            Purchase.PurchaseState.PURCHASED -> PurchaseStatus.PURCHASED
            Purchase.PurchaseState.PENDING -> PurchaseStatus.PENDING
            else -> PurchaseStatus.OTHER
        },
        acknowledged = isAcknowledged,
        token = purchaseToken,
    )

    private companion object {
        const val FIRST_CHECK_TIMEOUT_MS = 4_000L
        const val CONNECTION_TIMEOUT_MS = 8_000L
    }
}
