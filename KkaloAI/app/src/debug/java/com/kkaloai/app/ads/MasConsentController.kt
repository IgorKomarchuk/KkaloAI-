package com.kkaloai.app.ads

import android.app.Activity
import com.google.android.ump.UserMessagingPlatform
import com.yodo1.mas.Yodo1Mas
import com.yodo1.mas.Yodo1MasSdkConfiguration
import com.yodo1.mas.error.Yodo1MasError
import com.yodo1.mas.helper.model.Yodo1MasAdBuildConfig

/** SDK diagnostics only. No ad is loaded and no reward is issued here. */
class MasConsentController {
    private var initializing = false
    private var initialized = false

    fun initializeForDiagnostics(activity: Activity, onResult: (String) -> Unit) {
        if (activity.isFinishing || activity.isDestroyed || initializing) return
        if (initialized) {
            onResult("MAS initialized; consent permits ad requests: ${canRequestAds(activity)}")
            return
        }
        initializing = true
        val config = Yodo1MasAdBuildConfig.Builder()
            .enableUserPrivacyDialog(true)
            .enableUserMessageingPlatform(Yodo1MasAdBuildConfig.UMPState.ENABLE)
            .build()
        Yodo1Mas.getInstance().setAdBuildConfig(config)
        // Do not hard-code affirmative GDPR/CCPA/COPPA choices.
        Yodo1Mas.getInstance().initMas(activity, "ABpl6qT05F", object : Yodo1Mas.InitListener {
            override fun onMasInitSuccessful() { }
            override fun onMasInitSuccessful(configuration: Yodo1MasSdkConfiguration) {
                initializing = false
                initialized = true
                if (!activity.isDestroyed) onResult("MAS initialized; consent permits ad requests: ${canRequestAds(activity)}")
            }
            override fun onMasInitFailed(error: Yodo1MasError) {
                initializing = false
                if (!activity.isDestroyed) onResult("MAS initialization failed; no ad requested")
            }
        })
    }

    fun canRequestAds(activity: Activity): Boolean = initialized &&
        UserMessagingPlatform.getConsentInformation(activity).canRequestAds()

    fun showPrivacyOptions(activity: Activity, onResult: (String) -> Unit) {
        if (!initialized || activity.isFinishing || activity.isDestroyed) return
        Yodo1Mas.getInstance().showUmpForExistingUser(activity) { error ->
            if (!activity.isDestroyed) onResult(if (error == null) "Privacy options completed" else "Privacy options unavailable")
        }
    }
}
