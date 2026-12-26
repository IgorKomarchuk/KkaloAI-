package com.kkaloai.app.data.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubscriptionOfferPolicyTest {
    private val monthly = SubscriptionPricePhase("P1M", hasPrice = true, renews = true)
    private val annual = SubscriptionPricePhase("P1Y", hasPrice = true, renews = true)
    private val trial = SubscriptionPricePhase("P7D", hasPrice = false, renews = false)

    @Test fun `monthly remains selectable when the default annual plan is missing`() {
        assertEquals("monthly", preferredSubscription("annual", listOf("monthly")))
    }

    @Test fun `a valid user selection remains selected`() {
        assertEquals("monthly", preferredSubscription("monthly", listOf("annual", "monthly")))
    }

    @Test fun `an empty catalog has no purchase selection`() {
        assertNull(preferredSubscription("annual", emptyList()))
    }

    @Test fun `regular renewal never advertises a trial`() {
        assertEquals(SubscriptionTerms.PAID, subscriptionTerms("P1M", listOf(monthly)))
    }

    @Test fun `an eligible single seven day free phase can be advertised`() {
        assertEquals(SubscriptionTerms.SEVEN_DAY_TRIAL, subscriptionTerms("P1Y", listOf(trial, annual)))
        assertEquals(SubscriptionTerms.SEVEN_DAY_TRIAL, subscriptionTerms("P1Y", listOf(trial.copy(period = "P1W"), annual)))
    }

    @Test fun `unknown offers and mismatched renewal periods are never sold with incorrect copy`() {
        assertNull(subscriptionTerms("P1M", listOf(annual)))
        assertNull(subscriptionTerms("P1M", listOf(trial.copy(period = "P14D"), monthly)))
        assertNull(subscriptionTerms("P1M", listOf(trial.copy(cycles = 2), monthly)))
        assertNull(subscriptionTerms("P1M", listOf(monthly.copy(renews = false), monthly)))
        assertNull(subscriptionTerms("P1M", emptyList()))
    }
}
