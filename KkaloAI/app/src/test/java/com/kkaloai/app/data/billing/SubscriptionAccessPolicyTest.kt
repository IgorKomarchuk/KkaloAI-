package com.kkaloai.app.data.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionAccessPolicyTest {
    @Test fun coldStartAndTransientFailureNeverUnlockAccess() {
        val initial = SubscriptionAccessDecision(SubscriptionAccessState.Checking)
        assertFalse(initial.hasVerifiedAccess(10L))
        val failed = initial.complete(EntitlementCheck.Unavailable, 10L)
        assertEquals(SubscriptionAccessState.RetryableFailure, failed.state)
        assertFalse(failed.hasVerifiedAccess(10L))
    }

    @Test fun failedOwnershipCheckStillAllowsBrowsingPlansWithoutGrantingAccess() {
        val initial = SubscriptionAccessDecision(SubscriptionAccessState.Checking)
        val failed = initial.complete(EntitlementCheck.Unavailable, 10L)

        assertFalse(initial.state.canBrowsePlans)
        assertTrue(failed.state.canBrowsePlans)
        assertFalse(failed.hasVerifiedAccess(10L))
    }

    @Test fun recheckAndTransientErrorKeepOnlyUnexpiredVerifiedAccess() {
        val verified = SubscriptionAccessDecision(SubscriptionAccessState.Checking)
            .complete(EntitlementCheck.Owned, 1_000L)
        assertEquals(verified, verified.beginCheck(1_500L))
        assertEquals(verified, verified.complete(EntitlementCheck.Unavailable, 1_500L))
        assertTrue(verified.hasVerifiedAccess(verified.verifiedUntilMs - 1L))
        assertFalse(verified.hasVerifiedAccess(verified.verifiedUntilMs))
        assertEquals(SubscriptionAccessState.RetryableFailure,
            verified.complete(EntitlementCheck.Unavailable, verified.verifiedUntilMs).state)
    }

    @Test fun definitiveAbsenceImmediatelyRevokesVerifiedAccess() {
        val verified = SubscriptionAccessDecision(SubscriptionAccessState.Checking)
            .complete(EntitlementCheck.Owned, 1_000L)
        val absent = verified.complete(EntitlementCheck.NotOwned, 1_500L)
        assertEquals(SubscriptionAccessState.NotSubscribed, absent.state)
        assertEquals(0L, absent.verifiedUntilMs)
        assertFalse(absent.hasVerifiedAccess(1_500L))
    }

    @Test fun successfulRecheckRenewsAccessUsingTheLatestVerificationTime() {
        val verified = SubscriptionAccessDecision(SubscriptionAccessState.Checking)
            .complete(EntitlementCheck.Owned, 1_000L)
        val renewed = verified.complete(EntitlementCheck.Owned, 2_000L)
        assertEquals(verified.verifiedUntilMs + 1_000L, renewed.verifiedUntilMs)
    }
}
