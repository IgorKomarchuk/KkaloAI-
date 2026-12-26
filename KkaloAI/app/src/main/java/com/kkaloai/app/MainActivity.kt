package com.kkaloai.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.kkaloai.app.data.auth.AuthManager
import com.kkaloai.app.data.local.UserPreferences
import com.kkaloai.app.data.model.GeminiFoodResponse
import com.kkaloai.app.data.remote.ReferralRepository
import kotlinx.coroutines.flow.first
import com.kkaloai.app.ui.dashboard.DashboardScreen
import com.kkaloai.app.ui.invite.InviteScreen
import com.kkaloai.app.ui.onboarding.OnboardingScreen
import com.kkaloai.app.ui.paywall.PaywallScreen
import com.kkaloai.app.ui.scanner.BarcodeScannerScreen
import com.kkaloai.app.ui.scanner.ConfirmResultScreen
import com.kkaloai.app.ui.scanner.ScannerScreen
import com.kkaloai.app.ui.settings.PrivacyPolicyScreen
import com.kkaloai.app.ui.settings.RemindersScreen
import com.kkaloai.app.ui.settings.SettingsScreen
import com.kkaloai.app.ui.favorites.FavoritesScreen
import com.kkaloai.app.ui.weight.WeightEntryScreen
import com.kkaloai.app.ui.theme.KkaloAiTheme
import com.kkaloai.app.data.billing.SubscriptionAccessState
import com.kkaloai.app.ui.paywall.SubscriptionRecoveryScreen
import com.kkaloai.app.ui.scanner.VoiceEntryScreen
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.remember
import com.google.gson.Gson
import com.kkaloai.app.util.FileLogger
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

object Routes {
    const val ONBOARDING = "onboarding"
    const val PAYWALL = "paywall"
    const val DASHBOARD = "dashboard"
    const val SCANNER = "scanner"
    const val VOICE = "voice"
    const val BARCODE = "barcode"
    const val CONFIRM = "confirm"
    const val SETTINGS = "settings"
    const val PRIVACY = "privacy"
    const val FAVORITES = "favorites"
    const val WEIGHT = "weight"
    const val PLANNER = "planner"
    const val WEEKLY_REPORT = "weekly_report"
    const val INVITE = "invite"
    const val REMINDERS = "reminders"
    const val STATS = "stats"
    const val ACHIEVEMENTS = "achievements"
    const val MEAL_PLAN = "meal_plan"
}

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var authManager: AuthManager

    @Inject
    lateinit var referralRepository: ReferralRepository

    @Inject
    lateinit var userPreferences: UserPreferences

    @Inject lateinit var billingManager: com.kkaloai.app.data.billing.BillingManager

    private val masConsentController = com.kkaloai.app.ads.MasConsentController()

    override fun onResume() {
        super.onResume()
        billingManager.refreshEntitlements()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (BuildConfig.DEBUG && intent.getBooleanExtra("mas_consent_diagnostic", false)) {
            masConsentController.initializeForDiagnostics(this) { status ->
                FileLogger.d("MasDiagnostic", status)
                if (!isFinishing && !isDestroyed) {
                    android.app.AlertDialog.Builder(this)
                        .setTitle("MAS consent diagnostic")
                        .setMessage(status + "\nNo ads loaded. No AI reward granted.")
                        .setPositiveButton("Close", null)
                        .setNeutralButton("Privacy options") { _, _ ->
                            masConsentController.showPrivacyOptions(this) { result ->
                                FileLogger.d("MasDiagnostic", result)
                            }
                        }.show()
                }
            }
        }
        FileLogger.d("MainActivity", "onCreate started")

        com.kkaloai.app.util.InAppUpdateManager.attach(this)

        val initialOnboardingDone = runBlocking { userPreferences.onboardingComplete.first() }
        FileLogger.d("MainActivity", "onboardingComplete=$initialOnboardingDone")

        lifecycleScope.launch {
            if (!authManager.isUserLoggedIn()) {
                authManager.signInAnonymously()
            }
            extractReferralCodeFromIntent(intent)?.let { code ->
                runCatching { referralRepository.claimInvite(code) }
            }
        }

        val workRequest = androidx.work.PeriodicWorkRequestBuilder<com.kkaloai.app.worker.WeeklyReportWorker>(
            7, java.util.concurrent.TimeUnit.DAYS
        ).build()

        androidx.work.WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "WeeklyReportWorker",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )

        setContent {
            val appearance by userPreferences.darkAppearance.collectAsState(initial = null)
            val dark = appearance ?: isSystemInDarkTheme()
            KkaloAiTheme(darkTheme = dark) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val gson = remember { Gson() }
                    var resultJson by rememberSaveable { mutableStateOf<String?>(null) }
                    var scanDay by rememberSaveable { mutableStateOf<Long?>(null) }
                    var savedEntries by rememberSaveable { mutableStateOf<IntArray?>(null) }
                    var manualRequested by rememberSaveable { mutableStateOf(false) }

                    fun openMealSource(route: String, day: Long?) {
                        scanDay = day
                        navController.navigate(route) { launchSingleTop = true }
                    }

                    fun showResult(response: GeminiFoodResponse) {
                        resultJson = gson.toJson(response)
                        navController.navigate(Routes.CONFIRM) { launchSingleTop = true }
                    }

                    fun manualFallback() {
                        manualRequested = true
                        navController.popBackStack(Routes.DASHBOARD, false)
                    }

                    NavHost(
                        navController = navController,
                        startDestination = if (initialOnboardingDone) Routes.DASHBOARD else Routes.ONBOARDING
                    ) {
                        composable(Routes.ONBOARDING) {
                            LaunchedEffect(Unit) { FileLogger.d("Navigation", "Navigated to ONBOARDING") }
                            OnboardingScreen(
                                onFinish = {
                                    FileLogger.d("Navigation", "Finish Onboarding -> PAYWALL")
                                    navController.navigate(Routes.PAYWALL) {
                                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                                    }
                                }
                            )
                        }

                        subscriptionScreen(Routes.PAYWALL, billingManager) {
                            LaunchedEffect(Unit) {
                                navController.navigate(Routes.DASHBOARD) {
                                    popUpTo(Routes.PAYWALL) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        }

                        subscriptionScreen(Routes.DASHBOARD, billingManager) {
                            DashboardScreen(
                                onSnapClick = { openMealSource(Routes.SCANNER, it) },
                                onBarcodeClick = { openMealSource(Routes.BARCODE, it) },
                                onVoiceClick = { openMealSource(Routes.VOICE, it) },
                                dark = dark,
                                onToggleTheme = { lifecycleScope.launch { userPreferences.setDarkAppearance(!dark) } },
                                savedEntries = savedEntries,
                                manualRequested = manualRequested,
                                onRequestsHandled = {
                                    savedEntries = null
                                    manualRequested = false
                                    resultJson = null
                                    scanDay = null
                                },
                                onFavoritesClick = { openMealSource(Routes.FAVORITES, it) },
                                onWeightClick = {
                                    navController.navigate(Routes.WEIGHT)
                                },
                                onSettingsClick = {
                                    FileLogger.d("Navigation", "SettingsClick -> SETTINGS")
                                    navController.navigate(Routes.SETTINGS)
                                },
                                onPlannerClick = {
                                    navController.navigate(Routes.PLANNER)
                                },
                                onStatsClick = {
                                    navController.navigate(Routes.STATS)
                                },
                                onAchievementsClick = {
                                    navController.navigate(Routes.ACHIEVEMENTS)
                                },
                                onMealPlanClick = {
                                    navController.navigate(Routes.MEAL_PLAN)
                                },
                                onWeeklyReportClick = {
                                    navController.navigate(Routes.WEEKLY_REPORT)
                                }
                            )
                        }

                        subscriptionScreen(Routes.WEEKLY_REPORT, billingManager) {
                            com.kkaloai.app.ui.dashboard.WeeklyReportScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        subscriptionScreen(Routes.PLANNER, billingManager) {
                            com.kkaloai.app.ui.planner.PlannerScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        subscriptionScreen(Routes.SCANNER, billingManager) {
                            ScannerScreen(onResultFound = ::showResult, onManual = ::manualFallback)
                        }

                        subscriptionScreen(Routes.VOICE, billingManager) {
                            VoiceEntryScreen(
                                onResultFound = ::showResult,
                                onBack = { navController.popBackStack() },
                                onManual = ::manualFallback
                            )
                        }

                        subscriptionScreen(Routes.BARCODE, billingManager) {
                            BarcodeScannerScreen(
                                onResultFound = ::showResult,
                                onBack = { navController.popBackStack() },
                                onManual = ::manualFallback
                            )
                        }

                        subscriptionScreen(Routes.CONFIRM, billingManager) {
                            val result = remember(resultJson) {
                                resultJson?.let { runCatching { gson.fromJson(it, GeminiFoodResponse::class.java) }.getOrNull() }
                            }
                            if (result == null) {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            } else {
                                ConfirmResultScreen(
                                    response = result,
                                    targetEpochDay = scanDay,
                                    onSavedIds = { savedEntries = it.toIntArray() },
                                    onConfirmed = {
                                        navController.popBackStack(Routes.DASHBOARD, false)
                                    },
                                    onCancel = { navController.popBackStack() }
                                )
                            }
                        }

                        subscriptionScreen(Routes.SETTINGS, billingManager) {
                            SettingsScreen(
                                onBack = { navController.popBackStack() },
                                onPrivacyPolicy = { navController.navigate(Routes.PRIVACY) },
                                onReminders = { navController.navigate(Routes.REMINDERS) },
                                onInvite = { navController.navigate(Routes.INVITE) }
                            )
                        }

                        composable(Routes.PRIVACY) {
                            PrivacyPolicyScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        subscriptionScreen(Routes.FAVORITES, billingManager) {
                            FavoritesScreen(
                                onBack = { navController.popBackStack() },
                                targetEpochDay = scanDay,
                                onSavedIds = {
                                    savedEntries = it.toIntArray()
                                    navController.popBackStack(Routes.DASHBOARD, false)
                                }
                            )
                        }

                        subscriptionScreen(Routes.WEIGHT, billingManager) {
                            WeightEntryScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        subscriptionScreen(Routes.INVITE, billingManager) {
                            InviteScreen(onBack = { navController.popBackStack() })
                        }

                        subscriptionScreen(Routes.REMINDERS, billingManager) {
                            RemindersScreen(onBack = { navController.popBackStack() })
                        }

                        subscriptionScreen(Routes.STATS, billingManager) {
                            com.kkaloai.app.ui.stats.StatsScreen(onBack = { navController.popBackStack() })
                        }

                        subscriptionScreen(Routes.ACHIEVEMENTS, billingManager) {
                            com.kkaloai.app.ui.achievements.AchievementsScreen(onBack = { navController.popBackStack() })
                        }

                        subscriptionScreen(Routes.MEAL_PLAN, billingManager) {
                            com.kkaloai.app.ui.mealplan.MealPlanScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        extractReferralCodeFromIntent(intent)?.let { code ->
            lifecycleScope.launch { runCatching { referralRepository.claimInvite(code) } }
        }
    }

    private fun extractReferralCodeFromIntent(intent: android.content.Intent?): String? {
        val data = intent?.data ?: return null
        if (data.host != "kkaloai.com") return null
        val segs = data.pathSegments
        return if (segs.size >= 2 && segs[0] == "invite") segs[1] else null
    }
}

private fun androidx.navigation.NavGraphBuilder.subscriptionScreen(
    route: String,
    billing: com.kkaloai.app.data.billing.BillingManager,
    content: @androidx.compose.runtime.Composable () -> Unit
) {
    composable(route) {
        val access by billing.subscriptionAccess.collectAsState()
        when (access) {
            SubscriptionAccessState.Verified -> content()
            SubscriptionAccessState.NotSubscribed -> PaywallScreen(mandatory = true, onUnlocked = {})
            SubscriptionAccessState.Checking, SubscriptionAccessState.RetryableFailure ->
                SubscriptionRecoveryScreen(
                    onRetry = billing::refreshEntitlements,
                    retryable = access == SubscriptionAccessState.RetryableFailure
                )
        }
    }
}
