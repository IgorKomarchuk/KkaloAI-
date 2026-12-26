package com.kkaloai.app.data.billing

enum class SubscriptionAccessState(val canBrowsePlans: Boolean) {
    Checking(false),
    Verified(false),
    NotSubscribed(true),
    RetryableFailure(true)
}

internal enum class EntitlementCheck { Owned, NotOwned, Unavailable }

internal const val VERIFIED_ACCESS_WINDOW_MS = 5 * 60 * 1_000L

internal data class SubscriptionAccessDecision(
    val state: SubscriptionAccessState,
    val verifiedUntilMs: Long = 0L
) {
    fun hasVerifiedAccess(nowMs: Long): Boolean =
        state == SubscriptionAccessState.Verified && nowMs < verifiedUntilMs

    fun beginCheck(nowMs: Long): SubscriptionAccessDecision =
        if (hasVerifiedAccess(nowMs) || state == SubscriptionAccessState.NotSubscribed) this
        else SubscriptionAccessDecision(SubscriptionAccessState.Checking)

    fun complete(check: EntitlementCheck, nowMs: Long): SubscriptionAccessDecision = when (check) {
        EntitlementCheck.Owned -> SubscriptionAccessDecision(
            SubscriptionAccessState.Verified,
            nowMs + VERIFIED_ACCESS_WINDOW_MS
        )
        EntitlementCheck.NotOwned -> SubscriptionAccessDecision(SubscriptionAccessState.NotSubscribed)
        EntitlementCheck.Unavailable -> if (hasVerifiedAccess(nowMs)) this
            else SubscriptionAccessDecision(SubscriptionAccessState.RetryableFailure)
    }
}
