package com.kkaloai.app.util
import org.junit.Assert.*
import org.junit.Test
class SubscriptionAccessTest {
    private val protected = listOf("dashboard", "weekly_report", "planner", "scanner", "barcode", "confirm", "settings", "favorites", "weight", "invite", "reminders", "stats", "achievements", "meal_plan")
    @Test fun unpaidCannotOpenAnyFeature() { protected.forEach { assertFalse(it, SubscriptionAccess.allows(it, false)) } }
    @Test fun paidCanOpenFeatures() { protected.forEach { assertTrue(it, SubscriptionAccess.allows(it, true)) } }
    @Test fun publicScreensRemainAccessible() { listOf("onboarding", "paywall", "privacy").forEach { assertTrue(SubscriptionAccess.allows(it, false)) } }
    @Test fun unknownRoutesFailClosed() { assertFalse(SubscriptionAccess.allows("future_feature", false)) }
}
