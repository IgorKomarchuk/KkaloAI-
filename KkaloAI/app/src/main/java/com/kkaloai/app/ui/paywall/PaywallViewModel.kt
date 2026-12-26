package com.kkaloai.app.ui.paywall

import android.app.Activity
import androidx.lifecycle.ViewModel
import com.kkaloai.app.data.billing.BillingManager
import com.kkaloai.app.data.billing.PurchasableSubscription
import com.kkaloai.app.data.billing.SubscriptionAccessState
import com.kkaloai.app.data.billing.SubscriptionCatalog
import com.kkaloai.app.util.FileLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class PaywallViewModel @Inject constructor(
    private val billingManager: BillingManager,
    private val analytics: com.kkaloai.app.util.AnalyticsManager
) : ViewModel() {

    val catalog: StateFlow<SubscriptionCatalog> = billingManager.catalog
    val subscriptionAccess: StateFlow<SubscriptionAccessState> = billingManager.subscriptionAccess
    val restoringPurchases: StateFlow<Boolean> = billingManager.restoringPurchases
    val errors: SharedFlow<BillingManager.ErrorType> = billingManager.errors

    fun open(source: String) {
        analytics.checkoutEvent("paywall_view", source = source)
        billingManager.refreshSubscriptionCatalog()
    }

    fun ensurePlans() = billingManager.refreshSubscriptionCatalog()

    fun retry() {
        analytics.checkoutEvent("plans_retry")
        billingManager.refreshSubscriptionCatalog()
    }

    fun catalogDisplayed(ready: Boolean) {
        analytics.checkoutEvent(if (ready) "plans_loaded" else "plans_failed")
    }

    fun select(plan: PurchasableSubscription) {
        analytics.checkoutEvent("plan_selected", quote = plan.quote())
    }

    fun purchase(activity: Activity, plan: PurchasableSubscription) {
        FileLogger.d("PaywallViewModel", "Launching billing flow for ${plan.product.productId}")
        billingManager.launchBillingFlow(activity, plan)
    }

    fun restorePurchases() {
        FileLogger.d("PaywallViewModel", "Restoring purchases")
        analytics.checkoutEvent("restore_started")
        billingManager.restorePurchases(reportResult = true)
    }
}
