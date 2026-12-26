package com.kkaloai.app.data.billing

import org.junit.Assert.*
import org.junit.Test

class CheckoutEventsTest {
    private val monthly = OfferQuote("kkaloai_monthly", 4990000L, "EUR", SubscriptionTerms.PAID)
    private val annual = OfferQuote("kkaloai_annual", 29990000L, "EUR", SubscriptionTerms.PAID)

    @Test fun retryAndRecreationDoNotCountAsNewPaywalls() {
        val state = PaywallEvents()
        assertTrue(state.open())
        assertFalse(state.open())
        assertTrue(state.catalog(false))
        assertFalse(state.catalog(false))
        state.loading()
        assertTrue(state.catalog(false))
        state.loading()
        assertTrue(state.catalog(true))
        val restored = PaywallEvents(state.opened, state.lastCatalog)
        assertFalse(restored.catalog(true))
        assertFalse(restored.open())
        assertTrue(PaywallEvents().open())
    }

    @Test fun comparesOnlySameCurrencyAndRoundsSavingsDown() {
        assertEquals(49, annualSavings(annual, monthly))
        assertNull(annualSavings(annual, monthly.copy(currency = "UAH")))
        assertNull(annualSavings(annual.copy(micros = 0), monthly))
        assertNull(annualSavings(annual, monthly.copy(micros = 1)))
        assertNull(annualSavings(annual, null))
        assertNull(annualSavings(monthly, annual))
        assertNull(annualSavings(annual, monthly.copy(terms = SubscriptionTerms.SEVEN_DAY_TRIAL)))
    }

    @Test fun restoredOrUnrelatedOwnershipIsNotNewCheckout() {
        val flow = CheckoutEvents()
        assertNull(flow.verified("restore", setOf(monthly.sku)))
        assertNull(flow.reported("restore", setOf(monthly.sku)))
        flow.started(annual)
        assertNull(flow.reported("other", setOf(monthly.sku)))
        assertNull(flow.verified("other", setOf(monthly.sku)))
    }

    @Test fun pendingCanCompleteOnceAfterRefreshEvenIfAnotherAttemptFailed() {
        val flow = CheckoutEvents()
        flow.started(monthly)
        assertEquals(monthly, flow.reported("pending", setOf(monthly.sku)))
        flow.started(annual)
        assertEquals(annual, flow.cancel())
        assertNull(flow.verified("other", setOf(monthly.sku)))
        assertEquals(monthly, flow.verified("pending", setOf(monthly.sku)))
        assertNull(flow.verified("pending", setOf(monthly.sku)))
    }

    @Test fun duplicateResultsAreIgnored() {
        val flow = CheckoutEvents()
        flow.started(monthly)
        assertEquals(monthly, flow.reported("new", setOf(monthly.sku)))
        assertNull(flow.reported("new", setOf(monthly.sku)))
        assertNull(flow.cancel())
        assertNull(flow.verified("new", setOf(annual.sku)))
        assertEquals(monthly, flow.verified("new", setOf(monthly.sku)))
        assertNull(flow.verified("new", setOf(monthly.sku)))
    }

    @Test fun cancellationAndTrialCannotInferRevenue() {
        val flow = CheckoutEvents()
        flow.started(annual)
        assertEquals(annual, flow.cancel())
        assertNull(flow.cancel())
        assertNull(flow.reported("old", setOf(annual.sku)))
        val trial = monthly.copy(terms = SubscriptionTerms.SEVEN_DAY_TRIAL)
        flow.started(trial)
        flow.reported("new", setOf(trial.sku))
        assertEquals(SubscriptionTerms.SEVEN_DAY_TRIAL, flow.verified("new", setOf(trial.sku))?.terms)
    }
}
