package com.kkaloai.app.data.billing

/** The price shown in Play, never proof of a payment. */
internal data class OfferQuote(
    val sku: String,
    val micros: Long,
    val currency: String,
    val terms: SubscriptionTerms
)

internal fun annualSavings(annual: OfferQuote?, monthly: OfferQuote?): Int? {
    if (annual == null || monthly == null ||
        annual.sku != "kkaloai_annual" || monthly.sku != "kkaloai_monthly" ||
        annual.terms != SubscriptionTerms.PAID || monthly.terms != SubscriptionTerms.PAID ||
        annual.currency.isBlank() || annual.currency != monthly.currency ||
        annual.micros <= 0 || monthly.micros !in 1..Long.MAX_VALUE / 1200
    ) return null
    val fullYear = monthly.micros * 12
    if (annual.micros >= fullYear) return null
    return ((fullYear - annual.micros) * 100 / fullYear).toInt().takeIf { it in 1..99 }
}

/** One instance per visit. Retries are new catalog attempts, not new visits. */
internal class PaywallEvents(open: Boolean = false, catalogState: Boolean? = null) {
    var opened = open
        private set
    var lastCatalog = catalogState
        private set
    fun open(): Boolean {
        if (opened) return false
        opened = true
        return true
    }
    fun loading() { lastCatalog = null }
    fun catalog(ready: Boolean): Boolean {
        if (lastCatalog == ready) return false
        lastCatalog = ready
        return true
    }
}

/** Main-thread only. Never infer a checkout from an ownership refresh or restore. */
internal class CheckoutEvents {
    private var started: OfferQuote? = null
    // Memory only. Used for matching a pending Play purchase to its later entitlement.
    private val awaitingAccess = mutableMapOf<String, OfferQuote>()
    fun started(quote: OfferQuote) { started = quote }

    fun cancel(): OfferQuote? = started.also { started = null }

    fun reported(token: String, skus: Set<String>): OfferQuote? {
        if (token.isBlank() || token in awaitingAccess) return null
        val quote = started?.takeIf { it.sku in skus } ?: return null
        awaitingAccess[token] = quote
        started = null
        return quote
    }

    fun verified(token: String, skus: Set<String>): OfferQuote? {
        val matching = awaitingAccess[token]?.takeIf { it.sku in skus } ?: return null
        awaitingAccess.remove(token)
        return matching
    }
}
