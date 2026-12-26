package com.kkaloai.app.util
object SubscriptionAccess {
    private val publicRoutes = setOf("onboarding", "paywall", "privacy")
    fun allows(route: String, confirmedSubscription: Boolean): Boolean = confirmedSubscription || route in publicRoutes
}
