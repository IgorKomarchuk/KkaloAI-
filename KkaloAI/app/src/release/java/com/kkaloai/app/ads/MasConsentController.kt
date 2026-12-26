package com.kkaloai.app.ads

import android.app.Activity

/** Release has no advertising SDK until verified rewarded access is implemented. */
class MasConsentController {
    fun initializeForDiagnostics(activity: Activity, onResult: (String) -> Unit) {
        if (!activity.isFinishing && !activity.isDestroyed) onResult("MAS diagnostics are available in debug builds only")
    }
    fun showPrivacyOptions(activity: Activity, onResult: (String) -> Unit) {
        if (!activity.isFinishing && !activity.isDestroyed) onResult("No advertising SDK is included in this release")
    }
}
