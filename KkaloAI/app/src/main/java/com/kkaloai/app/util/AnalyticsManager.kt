package com.kkaloai.app.util

import com.kkaloai.app.data.billing.OfferQuote
import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnalyticsManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val firebaseAnalytics = FirebaseAnalytics.getInstance(context)

    // ─── ONBOARDING & ACQUISITION ──────────────────────────────────
    fun logSignUp(method: String) {
        firebaseAnalytics.logEvent(FirebaseAnalytics.Event.SIGN_UP, Bundle().apply {
            putString(FirebaseAnalytics.Param.METHOD, method)
        })
    }

    fun logOnboardingStep(step: Int, name: String) {
        firebaseAnalytics.logEvent("onboarding_step", Bundle().apply {
            putInt("step_number", step)
            putString("step_name", name)
        })
    }

    fun logOnboardingComplete(userGoal: String, dietMode: String) {
        firebaseAnalytics.logEvent("onboarding_complete", Bundle().apply {
            putString("user_goal", userGoal)
            putString("diet_mode", dietMode)
        })
        setUserProperty("onboarding_status", "complete")
        setUserProperty("user_goal", userGoal)
        setUserProperty("diet_mode", dietMode)
    }

    // ─── SCANNERS ──────────────────────────────────────────────────
    fun logScannerUsed(scannerType: String, durationMs: Long) {
        firebaseAnalytics.logEvent("scanner_used", Bundle().apply {
            putString("scanner_type", scannerType)
            putLong("scan_duration_ms", durationMs)
        })
    }

    fun logFoodRecognized(
        foodName: String,
        calories: Int,
        proteins: Float,
        carbs: Float,
        fats: Float,
        scannerType: String = "photo",
        cookingMethod: String = "unknown",
    ) {
        firebaseAnalytics.logEvent("food_recognized", Bundle().apply {
            putString("food_name", foodName)
            putInt("calories", calories)
            putDouble("proteins", proteins.toDouble())
            putDouble("carbs", carbs.toDouble())
            putDouble("fats", fats.toDouble())
            putString("scanner_type", scannerType)
            putString("cooking_method", cookingMethod)
        })
        FileLogger.d("Analytics", "Event: food_recognized ($foodName, $calories kcal)")
    }

    fun logMealSaved(
        totalCalories: Int,
        itemCount: Int,
        mealType: String = "unknown",
        isFirst: Boolean = false,
    ) {
        val bundle = Bundle().apply {
            putInt("total_calories", totalCalories)
            putInt("item_count", itemCount)
            putString("meal_type", mealType)
            putInt("session_meals_logged", itemCount)
        }
        firebaseAnalytics.logEvent("meal_saved", bundle)
        if (isFirst) firebaseAnalytics.logEvent("first_meal_saved", bundle)
        FileLogger.d("Analytics", "Event: meal_saved ($totalCalories kcal, $itemCount items)")
    }

    fun logScannerError(errorType: String, message: String, errorSource: String = "unknown") {
        firebaseAnalytics.logEvent("scanner_error", Bundle().apply {
            putString("error_type", errorType)
            putString("error_source", errorSource)
            putString("message", message.take(100))
        })
        FileLogger.e("Analytics", "Event: scanner_error ($errorType@$errorSource: $message)")
    }

    // ─── PAYWALL & MONETIZATION ────────────────────────────────────
    // Revenue belongs to the Play integration (in_app_purchase). A quote is not an order.
    internal fun checkoutEvent(
        event: String,
        plan: String? = null,
        result: String? = null,
        quote: OfferQuote? = null,
        source: String? = null
    ) {
        runCatching {
            firebaseAnalytics.logEvent(event, Bundle().apply {
                (quote?.sku ?: plan)?.let { putString("subscription_plan", it) }
                source?.let { putString("paywall_source", it) }
                result?.let { putString("outcome", it) }
                quote?.let {
                    putString("offer_terms", it.terms.name.lowercase())
                    putString("quoted_currency", it.currency)
                    putDouble("recurring_price", it.micros / 1_000_000.0)
                }
            })
        }
    }

    fun logSubscriptionCanceled(plan: String, daysActive: Int) {
        firebaseAnalytics.logEvent("subscription_canceled", Bundle().apply {
            putString("subscription_plan", plan)
            putInt("days_active", daysActive)
        })
        setUserProperty("subscription_status", "expired")
    }

    // ─── ENGAGEMENT ────────────────────────────────────────────────
    fun logVoiceLogUsed(commandLength: Int, success: Boolean) {
        firebaseAnalytics.logEvent("voice_log_used", Bundle().apply {
            putInt("voice_command_length", commandLength)
            putBoolean("success", success)
        })
    }

    fun logWaterLogged(amountMl: Int, dailyTotal: Int) {
        firebaseAnalytics.logEvent("water_logged", Bundle().apply {
            putInt("water_amount_ml", amountMl)
            putInt("daily_total_ml", dailyTotal)
        })
    }

    fun logStreakMilestone(dayCount: Int) {
        firebaseAnalytics.logEvent("streak_milestone", Bundle().apply {
            putInt("streak_day_count", dayCount)
        })
    }

    fun logAchievementUnlocked(achievementId: String) {
        firebaseAnalytics.logEvent(FirebaseAnalytics.Event.UNLOCK_ACHIEVEMENT, Bundle().apply {
            putString(FirebaseAnalytics.Param.ACHIEVEMENT_ID, achievementId)
            putString("achievement_id", achievementId)
        })
    }

    fun logWeeklyPdfViewed() {
        firebaseAnalytics.logEvent("weekly_pdf_viewed", Bundle())
    }

    fun logAiChatUsed(messageCount: Int) {
        firebaseAnalytics.logEvent("ai_chat_used", Bundle().apply {
            putInt("message_count", messageCount)
        })
    }

    fun logFriendInvited(destination: String) {
        firebaseAnalytics.logEvent("friend_invited", Bundle().apply {
            putString("share_destination", destination)
        })
        firebaseAnalytics.logEvent(FirebaseAnalytics.Event.SHARE, Bundle().apply {
            putString(FirebaseAnalytics.Param.METHOD, destination)
            putString(FirebaseAnalytics.Param.CONTENT_TYPE, "referral")
        })
    }

    // ─── HEALTH CONNECT ────────────────────────────────────────────
    fun logHealthConnectSynced(direction: String) {
        firebaseAnalytics.logEvent("health_connect_synced", Bundle().apply {
            putString("sync_direction", direction)
        })
        setUserProperty("health_connect_synced", "yes")
    }

    // ─── USER PROPERTIES (segmentation) ────────────────────────────
    fun setUserProperty(name: String, value: String) {
        firebaseAnalytics.setUserProperty(name, value.take(36))
    }

    fun setDietMode(mode: String) = setUserProperty("diet_mode", mode)
    fun setLanguage(lang: String) = setUserProperty("language", lang)
    fun setAbGroup(group: String) = setUserProperty("ab_group", group)
    fun setInstallSource(source: String) = setUserProperty("install_source", source)
}
