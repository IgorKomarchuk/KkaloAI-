package com.kkaloai.app.data.remote

import com.google.firebase.firestore.FirebaseFirestore
import com.kkaloai.app.data.auth.AuthManager
import com.kkaloai.app.data.local.UserPreferences
import com.kkaloai.app.util.AchievementEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReferralRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val authManager: AuthManager,
    private val userPreferences: UserPreferences,
    private val achievementEngine: AchievementEngine
) {
    suspend fun ensureCode(): String {
        val uid = authManager.getUserId() ?: authManager.signInAnonymously().getOrNull()?.uid ?: return ""
        var code = userPreferences.myReferralCode.first() ?: generateCode()
        repeat(3) {
            val candidate = code
            val registered = firestore.runTransaction { tx ->
                val ref = firestore.collection("referralCodes").document(candidate)
                val existing = tx.get(ref)
                if (existing.exists()) existing.getString("uid") == uid
                else { tx.set(ref, mapOf("uid" to uid)); true }
            }.await()
            if (registered) {
                userPreferences.setReferralCode(candidate)
                return candidate
            }
            code = generateCode()
        }
        error("Could not register referral code")
    }

    suspend fun refreshCount() {
        val uid = authManager.getUserId() ?: return
        val count = firestore.collection("referralClaims").whereEqualTo("inviterUid", uid).get().await().size()
        userPreferences.setReferralCount(count)
    }

    suspend fun claimInvite(code: String) {
        val normalized = code.uppercase().trim()
        if (!normalized.matches(Regex("[A-Z0-9]{6}"))) return
        val uid = authManager.getUserId() ?: authManager.signInAnonymously().getOrNull()?.uid ?: return
        val accepted = firestore.runTransaction { tx ->
            val claimRef = firestore.collection("referralClaims").document(uid)
            val existing = tx.get(claimRef)
            val codeDoc = tx.get(firestore.collection("referralCodes").document(normalized))
            val inviter = codeDoc.getString("uid")
            when {
                existing.exists() -> existing.getString("code") == normalized
                inviter == null || inviter == uid -> false
                else -> { tx.set(claimRef, mapOf("code" to normalized, "inviterUid" to inviter)); true }
            }
        }.await()
        if (accepted) {
            userPreferences.setReferredBy(normalized)
            achievementEngine.onInviteClaimed()
        }
    }
    private fun generateCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = java.security.SecureRandom()
        return (1..6).map { chars[random.nextInt(chars.length)] }.joinToString("")
    }
}
