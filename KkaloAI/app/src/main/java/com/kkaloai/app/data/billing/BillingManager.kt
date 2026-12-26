package com.kkaloai.app.data.billing

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import com.android.billingclient.api.*
import com.kkaloai.app.util.AnalyticsManager
import com.kkaloai.app.util.FileLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class PurchasableSubscription(
    val product: ProductDetails,
    val offerToken: String,
    val formattedPrice: String,
    val terms: SubscriptionTerms,
    val priceMicros: Long,
    val priceCurrency: String
) {
    internal fun quote() = OfferQuote(product.productId, priceMicros, priceCurrency, terms)
}

sealed interface SubscriptionCatalog {
    data object Loading : SubscriptionCatalog
    data object Unavailable : SubscriptionCatalog
    data class Available(val plans: List<PurchasableSubscription>) : SubscriptionCatalog
}

@Singleton
class BillingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val analyticsManager: AnalyticsManager
) : PurchasesUpdatedListener {

    enum class ErrorType {
        SERVICE_UNAVAILABLE, OFFER_UNAVAILABLE, PURCHASE_FAILED, USER_CANCELLED,
        RESTORE_NONE, RESTORE_FAILED, PURCHASE_PENDING
    }

    private val billingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val _catalog = MutableStateFlow<SubscriptionCatalog>(SubscriptionCatalog.Loading)
    val catalog: StateFlow<SubscriptionCatalog> = _catalog
    private val connectionOutcome = MutableStateFlow<Boolean?>(null)
    private var catalogJob: Job? = null
    private var entitlementJob: Job? = null
    private var entitlementLeaseJob: Job? = null
    private var reportRestoreResult = false
    private var recheckAfterPurchase = false
    private val checkout = CheckoutEvents()

    @Volatile private var accessDecision = SubscriptionAccessDecision(SubscriptionAccessState.Checking)
    private val _subscriptionAccess = MutableStateFlow(accessDecision.state)
    val subscriptionAccess: StateFlow<SubscriptionAccessState> = _subscriptionAccess
    private val _restoringPurchases = MutableStateFlow(false)
    val restoringPurchases: StateFlow<Boolean> = _restoringPurchases

    private val _isSubscribed = MutableStateFlow(false)
    val isSubscribed: StateFlow<Boolean> = _isSubscribed

    private val _isPremiumPlus = MutableStateFlow(false)
    val isPremiumPlus: StateFlow<Boolean> = _isPremiumPlus

    private val _isLifetime = MutableStateFlow(false)
    val isLifetime: StateFlow<Boolean> = _isLifetime

    private val _errors = MutableSharedFlow<ErrorType>(extraBufferCapacity = 4)
    val errors: SharedFlow<ErrorType> = _errors.asSharedFlow()

    @Volatile private var subscriptionToken: String? = null
    fun confirmedPurchaseToken(): String? = subscriptionToken.takeIf { hasConfirmedSubscription() }

    init {
        refreshEntitlements()
    }

    private fun startConnection() {
        if (billingClient.isReady || billingClient.connectionState == BillingClient.ConnectionState.CONNECTING) return
        connectionOutcome.value = null
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                scope.launch {
                    val ready = billingResult.responseCode == BillingClient.BillingResponseCode.OK
                    connectionOutcome.value = ready
                    if (ready) {
                        if (subscriptionAccess.value == SubscriptionAccessState.RetryableFailure) {
                            requestOwnershipCheck()
                        }
                    } else {
                        FileLogger.e("BillingManager", "Setup failed: ${billingResult.responseCode} ${billingResult.debugMessage}")
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                // Billing 8+ reconnects automatically when the next API call is made.
                FileLogger.d("BillingManager", "Service disconnected; automatic reconnect enabled")
            }
        })
    }

    fun refreshSubscriptionCatalog() {
        if (catalogJob?.isActive == true) return
        _catalog.value = SubscriptionCatalog.Loading
        catalogJob = scope.launch {
            var plans = withTimeoutOrNull(6_000) { querySubscriptions() }.orEmpty()
            if (plans.isEmpty()) {
                delay(400)
                plans = withTimeoutOrNull(6_000) { querySubscriptions() }.orEmpty()
            }
            _catalog.value = if (plans.isEmpty()) SubscriptionCatalog.Unavailable else SubscriptionCatalog.Available(plans)
        }
    }

    private suspend fun querySubscriptions(): List<PurchasableSubscription> {
        if (!awaitPlayConnection()) return emptyList()
        val products = listOf(ANNUAL_SKU, MONTHLY_SKU).map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        return suspendCancellableCoroutine { continuation ->
            billingClient.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(products).build()
            ) { result, detailsResult ->
                if (!continuation.isActive) return@queryProductDetailsAsync
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    FileLogger.e("BillingManager", "Subscription catalog failed: ${result.responseCode}")
                    continuation.resume(emptyList())
                    return@queryProductDetailsAsync
                }
                detailsResult.unfetchedProductList.forEach { product ->
                    FileLogger.e("BillingManager", "Subscription ${product.productId} not fetched: ${product.statusCode}")
                }
                val plans = listOf(ANNUAL_SKU to "P1Y", MONTHLY_SKU to "P1M").mapNotNull { (sku, period) ->
                    detailsResult.productDetailsList.firstOrNull { it.productId == sku }?.toSubscription(period)
                }
                continuation.resume(plans)
            }
        }
    }

    private fun ProductDetails.toSubscription(period: String): PurchasableSubscription? {
        val available = subscriptionOfferDetails.orEmpty().mapNotNull { offer ->
            if (offer.offerToken.isBlank()) return@mapNotNull null
            val phases = offer.pricingPhases.pricingPhaseList
            val terms = subscriptionTerms(period, phases.map {
                SubscriptionPricePhase(
                    period = it.billingPeriod,
                    hasPrice = it.priceAmountMicros > 0,
                    renews = it.recurrenceMode == ProductDetails.RecurrenceMode.INFINITE_RECURRING,
                    cycles = if (it.recurrenceMode == ProductDetails.RecurrenceMode.NON_RECURRING) 1 else it.billingCycleCount
                )
            }) ?: return@mapNotNull null
            val price = phases.last().formattedPrice.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            PurchasableSubscription(
                this, offer.offerToken, price, terms,
                phases.last().priceAmountMicros, phases.last().priceCurrencyCode
            )
        }
        return available.firstOrNull { it.terms == SubscriptionTerms.SEVEN_DAY_TRIAL } ?: available.firstOrNull()
    }

    private suspend fun awaitPlayConnection(): Boolean {
        if (billingClient.isReady) return true
        startConnection()
        return billingClient.isReady || connectionOutcome.filterNotNull().first()
    }

    private data class OwnedProducts(
        val purchases: List<Purchase> = emptyList(),
        val complete: Boolean = false,
        val pending: Boolean = false
    )

    private suspend fun queryOwnedProducts(type: String, eligibleProducts: Set<String>): OwnedProducts {
        val params = QueryPurchasesParams.newBuilder().setProductType(type).build()
        val purchases = withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine<List<Purchase>?> { continuation ->
                billingClient.queryPurchasesAsync(params) { result, found ->
                    if (!continuation.isActive) return@queryPurchasesAsync
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        continuation.resume(found)
                    } else {
                        FileLogger.e("BillingManager", "Purchase verification failed: ${result.responseCode}")
                        continuation.resume(null)
                    }
                }
            }
        } ?: return OwnedProducts()
        val eligible = purchases.filter { purchase -> purchase.products.any { it in eligibleProducts } }
        val purchased = eligible.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        val acknowledged = purchased.filter { it.isAcknowledged || acknowledge(it) }
        return OwnedProducts(
            purchases = acknowledged,
            complete = purchased.size == acknowledged.size,
            pending = eligible.any { it.purchaseState == Purchase.PurchaseState.PENDING }
        )
    }

    private suspend fun acknowledge(purchase: Purchase): Boolean = withTimeoutOrNull(4_000L) {
        suspendCancellableCoroutine { continuation ->
            val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
            billingClient.acknowledgePurchase(params) { result ->
                if (!continuation.isActive) return@acknowledgePurchase
                val succeeded = result.responseCode == BillingClient.BillingResponseCode.OK
                if (!succeeded) FileLogger.e("BillingManager", "Purchase acknowledgment failed: ${result.responseCode}")
                continuation.resume(succeeded)
            }
        }
    } ?: false

    private fun requestOwnershipCheck(reportResult: Boolean = false, purchaseChanged: Boolean = false) {
        reportRestoreResult = reportRestoreResult || reportResult
        if (reportResult) _restoringPurchases.value = true
        if (entitlementJob?.isActive == true) {
            recheckAfterPurchase = recheckAfterPurchase || purchaseChanged
            return
        }
        entitlementJob = scope.launch {
            do {
                recheckAfterPurchase = false
                setAccessDecision(accessDecision.beginCheck(SystemClock.elapsedRealtime()))
                val owned = withTimeoutOrNull(12_000L) { readOwnership() } ?: OwnedProducts()
                if (!recheckAfterPurchase) applyOwnership(owned)
            } while (recheckAfterPurchase)
        }
    }

    private suspend fun readOwnership(): OwnedProducts = coroutineScope {
        if (withTimeoutOrNull(5_000L) { awaitPlayConnection() } != true) return@coroutineScope OwnedProducts()
        val subscriptions = async {
            withTimeoutOrNull(6_000L) {
                queryOwnedProducts(BillingClient.ProductType.SUBS, PREMIUM_SKUS + PREMIUM_PLUS_SKUS + FAMILY_SKU)
            } ?: OwnedProducts()
        }
        val lifetime = async {
            withTimeoutOrNull(6_000L) { queryOwnedProducts(BillingClient.ProductType.INAPP, setOf(LIFETIME_SKU)) }
                ?: OwnedProducts()
        }
        val subs = subscriptions.await()
        val oneTime = lifetime.await()
        OwnedProducts(subs.purchases + oneTime.purchases, subs.complete && oneTime.complete, subs.pending || oneTime.pending)
    }

    private fun applyOwnership(owned: OwnedProducts) {
        val result = when {
            owned.purchases.isNotEmpty() -> EntitlementCheck.Owned
            owned.complete -> EntitlementCheck.NotOwned
            else -> EntitlementCheck.Unavailable
        }
        if (result == EntitlementCheck.Owned) {
            subscriptionToken = owned.purchases.firstOrNull { purchase -> purchase.products.any { it in PREMIUM_SKUS } }?.purchaseToken
            val lifetime = owned.purchases.any { LIFETIME_SKU in it.products }
            _isLifetime.value = lifetime
            _isPremiumPlus.value = lifetime || owned.purchases.any { purchase -> purchase.products.any { it in PREMIUM_PLUS_SKUS } }
            owned.purchases.forEach(::logPurchase)
        }
        val decision = accessDecision.complete(result, SystemClock.elapsedRealtime())
        setAccessDecision(decision)
        if (result == EntitlementCheck.Owned) scheduleLeaseRefresh(decision)

        if (reportRestoreResult) {
            reportRestoreResult = false
            analyticsManager.checkoutEvent("restore_result", result = if (owned.pending && result == EntitlementCheck.NotOwned)
                "pending" else result.name.lowercase())
            _restoringPurchases.value = false
            when (result) {
                EntitlementCheck.Unavailable -> _errors.tryEmit(ErrorType.RESTORE_FAILED)
                EntitlementCheck.NotOwned -> _errors.tryEmit(if (owned.pending) ErrorType.PURCHASE_PENDING else ErrorType.RESTORE_NONE)
                EntitlementCheck.Owned -> Unit
            }
        }
    }

    private fun setAccessDecision(decision: SubscriptionAccessDecision) {
        accessDecision = decision
        if (decision.state != SubscriptionAccessState.Verified) {
            entitlementLeaseJob?.cancel()
            subscriptionToken = null
            _isPremiumPlus.value = false
            _isLifetime.value = false
        }
        _isSubscribed.value = decision.state == SubscriptionAccessState.Verified
        _subscriptionAccess.value = decision.state
    }

    private fun scheduleLeaseRefresh(decision: SubscriptionAccessDecision) {
        entitlementLeaseJob?.cancel()
        entitlementLeaseJob = scope.launch {
            val refreshAt = decision.verifiedUntilMs - 60_000L
            delay((refreshAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            requestOwnershipCheck()
            delay((decision.verifiedUntilMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            if (accessDecision == decision) {
                entitlementLeaseJob = null
                setAccessDecision(decision.complete(EntitlementCheck.Unavailable, SystemClock.elapsedRealtime()))
            }
        }
    }

    companion object {
        const val MONTHLY_SKU = "kkaloai_monthly"
        const val ANNUAL_SKU = "kkaloai_annual"
        val PREMIUM_SKUS = setOf(MONTHLY_SKU, ANNUAL_SKU)
        val PREMIUM_PLUS_SKUS = setOf("kkaloai_premium_plus_monthly", "kkaloai_premium_plus_annual")
        const val FAMILY_SKU = "kkaloai_family_monthly"
        const val LIFETIME_SKU = "kkaloai_lifetime"
    }

    fun refreshEntitlements() = restorePurchases()

    fun hasConfirmedSubscription(): Boolean = accessDecision.hasVerifiedAccess(SystemClock.elapsedRealtime())

    fun restorePurchases(reportResult: Boolean = false) {
        scope.launch { requestOwnershipCheck(reportResult) }
    }

    fun launchBillingFlow(activity: Activity, subscription: PurchasableSubscription) {
        val plans = (_catalog.value as? SubscriptionCatalog.Available)?.plans.orEmpty()
        if (subscription !in plans) {
            analyticsManager.checkoutEvent("billing_result", result = "stale_offer")
            _errors.tryEmit(ErrorType.OFFER_UNAVAILABLE)
            return
        }
        if (!billingClient.isReady) {
            analyticsManager.checkoutEvent("billing_result", result = "not_ready")
            FileLogger.e("BillingManager", "launchBillingFlow called but client not ready")
            _errors.tryEmit(ErrorType.SERVICE_UNAVAILABLE)
            refreshSubscriptionCatalog()
            return
        }
        val product = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(subscription.product)
            .setOfferToken(subscription.offerToken)
            .build()
        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(product))
            .build()

        val quote = subscription.quote()
        checkout.started(quote)
        val result = billingClient.launchBillingFlow(activity, billingFlowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            val failed = checkout.cancel()
            val outcome = if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED)
                "already_owned" else "launch_failed"
            if (failed != null) analyticsManager.checkoutEvent("billing_result", result = outcome, quote = failed)
            FileLogger.e("BillingManager", "launchBillingFlow failed: ${result.responseCode} ${result.debugMessage}")
            if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
                restorePurchases(reportResult = true)
            } else {
                _errors.tryEmit(ErrorType.PURCHASE_FAILED)
                refreshSubscriptionCatalog()
            }
        } else {
            analyticsManager.checkoutEvent("billing_flow_started", quote = quote)
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            val failed = checkout.cancel() ?: return
            val outcome = when (billingResult.responseCode) {
                BillingClient.BillingResponseCode.USER_CANCELED -> "cancelled"
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> "already_owned"
                else -> "failed"
            }
            analyticsManager.checkoutEvent("billing_result", result = outcome, quote = failed)
        }
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                scope.launch {
                    val reported = purchases.orEmpty()
                    for (purchase in reported) {
                        val quote = checkout.reported(purchase.purchaseToken, purchase.products.toSet()) ?: continue
                        val outcome = when (purchase.purchaseState) {
                            Purchase.PurchaseState.PURCHASED -> "purchased"
                            Purchase.PurchaseState.PENDING -> "pending"
                            else -> "unknown"
                        }
                        analyticsManager.checkoutEvent("billing_result", result = outcome, quote = quote)
                    }
                    if (reported.isEmpty()) checkout.cancel()?.let {
                        analyticsManager.checkoutEvent("billing_result", result = "empty", quote = it)
                    }
                    if (reported.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
                        _errors.tryEmit(ErrorType.PURCHASE_PENDING)
                    }
                    requestOwnershipCheck(purchaseChanged = true)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _errors.tryEmit(ErrorType.USER_CANCELLED)
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                scope.launch { restorePurchases(reportResult = true) }
            }
            else -> {
                FileLogger.e("BillingManager", "onPurchasesUpdated error: ${billingResult.responseCode} ${billingResult.debugMessage}")
                _errors.tryEmit(ErrorType.PURCHASE_FAILED)
            }
        }
    }

    private fun logPurchase(purchase: Purchase) {
        // Reconciled with acknowledged ownership. No token, order ID, inferred charge or renewal.
        val quote = checkout.verified(purchase.purchaseToken, purchase.products.toSet()) ?: return
        analyticsManager.checkoutEvent("checkout_access_granted", quote = quote)
    }
}
