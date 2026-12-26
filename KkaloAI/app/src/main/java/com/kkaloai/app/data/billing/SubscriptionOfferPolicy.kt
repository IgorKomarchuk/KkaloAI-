package com.kkaloai.app.data.billing

internal data class SubscriptionPricePhase(
    val period: String, val hasPrice: Boolean, val renews: Boolean, val cycles: Int = 1
)

enum class SubscriptionTerms { PAID, SEVEN_DAY_TRIAL }

internal fun preferredSubscription(preferred: String, available: List<String>): String? =
    if (preferred in available) preferred else available.firstOrNull()

/** Only show offers whose complete price schedule the paywall can disclose. */
internal fun subscriptionTerms(period: String, phases: List<SubscriptionPricePhase>): SubscriptionTerms? {
    val recurring = phases.lastOrNull() ?: return null
    if (recurring.period != period || !recurring.hasPrice || !recurring.renews) return null
    if (phases.size == 1) return SubscriptionTerms.PAID
    val introductory = phases.first()
    return if (phases.size == 2 && !introductory.hasPrice && !introductory.renews && introductory.cycles == 1 &&
        (introductory.period == "P7D" || introductory.period == "P1W")
    ) SubscriptionTerms.SEVEN_DAY_TRIAL else null
}
