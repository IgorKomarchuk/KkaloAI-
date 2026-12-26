package com.kkaloai.app.ui.paywall

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.kkaloai.app.R
import com.kkaloai.app.data.billing.BillingManager
import com.kkaloai.app.data.billing.PurchasableSubscription
import com.kkaloai.app.data.billing.SubscriptionAccessState
import com.kkaloai.app.data.billing.SubscriptionCatalog
import com.kkaloai.app.data.billing.SubscriptionTerms
import com.kkaloai.app.data.billing.preferredSubscription
import com.kkaloai.app.data.billing.PaywallEvents
import com.kkaloai.app.data.billing.annualSavings
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.launch

private const val MONTHLY_ID = BillingManager.MONTHLY_SKU
private const val ANNUAL_ID = BillingManager.ANNUAL_SKU

@Composable
fun PaywallScreen(
    onUnlocked: () -> Unit,
    mandatory: Boolean = false,
    viewModel: PaywallViewModel = hiltViewModel(),
    onDismiss: (() -> Unit)? = null
) {
    val catalog by viewModel.catalog.collectAsState()
    val access by viewModel.subscriptionAccess.collectAsState()
    val restoring by viewModel.restoringPurchases.collectAsState()
    val unlock by rememberUpdatedState(onUnlocked)
    val context = LocalContext.current
    val activity = context.findActivity()
    BackHandler(enabled = mandatory || onDismiss != null) {
        if (!mandatory && onDismiss != null) onDismiss() else activity?.finish()
    }
    var preferredId by rememberSaveable { mutableStateOf(ANNUAL_ID) }
    val snackbarHostState = remember { SnackbarHostState() }
    val configuration = LocalConfiguration.current
    val contactSupport = rememberContactSupport(snackbarHostState)

    val visit = rememberSaveable(saver = listSaver<PaywallEvents, Boolean>(
        save = { listOfNotNull(it.opened, it.lastCatalog) },
        restore = { PaywallEvents(it.first(), it.getOrNull(1)) }
    )) { PaywallEvents() }
    LaunchedEffect(visit) {
        if (visit.open()) {
            viewModel.open(if (mandatory) "required" else "recovery")
        } else if (viewModel.catalog.value == SubscriptionCatalog.Loading) {
            viewModel.ensurePlans()
        }
    }
    LaunchedEffect(access) {
        if (access == SubscriptionAccessState.Verified) unlock()
    }

    val errServiceMsg = stringResource(R.string.pw_err_service)
    val errOfferMsg = stringResource(R.string.pw_err_offer)
    val errPurchaseMsg = stringResource(R.string.pw_err_purchase)
    val errCancelledMsg = stringResource(R.string.pw_err_cancelled)
    val restoreNone = stringResource(R.string.pw_restore_none)
    val restoreFailed = stringResource(R.string.pw_restore_failed)
    val purchasePending = stringResource(R.string.pw_restore_pending)

    LaunchedEffect(viewModel, configuration.locales) {
        viewModel.errors.collect { err ->
            val msg = when (err) {
                BillingManager.ErrorType.SERVICE_UNAVAILABLE -> errServiceMsg
                BillingManager.ErrorType.OFFER_UNAVAILABLE -> errOfferMsg
                BillingManager.ErrorType.PURCHASE_FAILED -> errPurchaseMsg
                BillingManager.ErrorType.USER_CANCELLED -> errCancelledMsg
                BillingManager.ErrorType.RESTORE_NONE -> restoreNone
                BillingManager.ErrorType.RESTORE_FAILED -> restoreFailed
                BillingManager.ErrorType.PURCHASE_PENDING -> purchasePending
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    val plans = (catalog as? SubscriptionCatalog.Available)?.plans.orEmpty()
    val selectedId = preferredSubscription(preferredId, plans.map { it.product.productId })
    val selectedPlan = plans.firstOrNull { it.product.productId == selectedId }
    val savings = annualSavings(
        plans.firstOrNull { it.product.productId == ANNUAL_ID }?.quote(),
        plans.firstOrNull { it.product.productId == MONTHLY_ID }?.quote()
    )
    LaunchedEffect(visit, catalog, restoring) {
        // Ignore the old StateFlow value if opening the screen started a new query.
        if (catalog != viewModel.catalog.value) return@LaunchedEffect
        when (catalog) {
            SubscriptionCatalog.Loading -> visit.loading()
            SubscriptionCatalog.Unavailable -> if (visit.catalog(false)) viewModel.catalogDisplayed(false)
            is SubscriptionCatalog.Available -> if (!restoring && activity != null && selectedPlan != null &&
                visit.catalog(true)) viewModel.catalogDisplayed(true)
        }
    }
    // Short windows and large fonts need one scroll surface so every action remains reachable.
    val useFixedActions = configuration.screenHeightDp >= 560 && configuration.fontScale <= 1.25f
    val actions: @Composable () -> Unit = {
        PaywallActions(
            catalog = catalog,
            selected = selectedPlan,
            restoring = restoring,
            onRetry = { visit.loading(); viewModel.retry() },
            onPurchase = { if (activity != null && selectedPlan != null) viewModel.purchase(activity, selectedPlan) },
            onRestore = viewModel::restorePurchases,
            onSupport = contactSupport
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .then(if (useFixedActions) Modifier else Modifier.verticalScroll(rememberScrollState())),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = (if (useFixedActions) Modifier.weight(1f).verticalScroll(rememberScrollState()) else Modifier)
                    .fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(end = 36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ux_demo_bowl),
                        contentDescription = null,
                        modifier = Modifier.size(62.dp).clip(RoundedCornerShape(18.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Text(
                        stringResource(R.string.pw_meal_title),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.pw_meal_body),
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))

                if (plans.isNotEmpty()) Column(Modifier.selectableGroup()) {
                    for (id in listOf(ANNUAL_ID, MONTHLY_ID)) {
                        val plan = plans.firstOrNull { it.product.productId == id }
                        val annual = id == ANNUAL_ID
                        PlanCard(
                            title = stringResource(if (annual) R.string.pw_plan_annual else R.string.pw_plan_monthly),
                            priceLine = plan?.formattedPrice.orEmpty(),
                            sub = when {
                                plan == null -> stringResource(R.string.pw_plan_unavailable)
                                annual && savings != null -> stringResource(R.string.pw_annual_comparison, savings)
                                annual -> stringResource(R.string.pw_access_billed_annually)
                                else -> stringResource(R.string.pw_plan_monthly_sub)
                            },
                            selected = selectedId == id,
                            enabled = plan != null,
                            onClick = {
                                if (plan != null && selectedId != id) {
                                    preferredId = id
                                    viewModel.select(plan)
                                }
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        FeatureRow(stringResource(R.string.pw_access_benefit_recognition))
                        FeatureRow(stringResource(R.string.pw_access_benefit_diary))
                        FeatureRow(stringResource(R.string.pw_feature_health))
                    }
                }
            }
            actions()
        }

        // Close exits the activity without granting access.
        IconButton(
            onClick = { if (!mandatory && onDismiss != null) onDismiss() else activity?.finish() },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 8.dp, end = 12.dp)
                .size(48.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.pw_close_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
        )
    }
}

@Composable
fun SubscriptionRecoveryScreen(
    onRetry: () -> Unit,
    retryable: Boolean,
    onClose: (() -> Unit)? = null,
    viewModel: PaywallViewModel = hiltViewModel()
) {
    val access by viewModel.subscriptionAccess.collectAsState()
    var browsingPlans by rememberSaveable { mutableStateOf(false) }
    if (browsingPlans) {
        PaywallScreen(onUnlocked = {}, viewModel = viewModel, onDismiss = { browsingPlans = false })
        return
    }
    val colors = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    val contactSupport = rememberContactSupport(snackbar)
    Box(Modifier.fillMaxSize().background(colors.surface)) {
        Column(
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().navigationBarsPadding()
                .widthIn(max = 520.dp).fillMaxWidth().fillMaxHeight()
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.align(Alignment.End).size(48.dp)) {
                    Icon(Icons.Default.Close, stringResource(R.string.pw_close_cd), tint = colors.onSurface)
                }
            }
            Surface(shape = CircleShape, color = colors.primaryContainer) {
                Icon(Icons.Default.Lock, null, Modifier.padding(14.dp).size(24.dp), tint = colors.onPrimaryContainer)
            }
            Text(
                text = stringResource(if (retryable) R.string.pw_access_unavailable_title else R.string.pw_access_checking_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(if (retryable) R.string.pw_access_unavailable_body else R.string.pw_access_checking_body),
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (retryable) {
                Button(onRetry, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.pw_retry), textAlign = TextAlign.Center)
                }
                if (access.canBrowsePlans) {
                    OutlinedButton(
                        onClick = { browsingPlans = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.pw_access_view_plans), textAlign = TextAlign.Center)
                    }
                }
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            TextButton(contactSupport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.pw_contact_support), textAlign = TextAlign.Center)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@Composable
private fun PaywallActions(
    catalog: SubscriptionCatalog,
    selected: PurchasableSubscription?,
    restoring: Boolean,
    onRetry: () -> Unit,
    onPurchase: () -> Unit,
    onRestore: () -> Unit,
    onSupport: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (selected != null) {
            val period = if (selected.product.productId == ANNUAL_ID) R.string.pw_price_annual else R.string.pw_price_monthly
            val price = stringResource(period, selected.formattedPrice)
            val trial = selected.terms == SubscriptionTerms.SEVEN_DAY_TRIAL
            Text(
                stringResource(if (trial) R.string.pw_terms_trial else R.string.pw_terms_paid, price),
                color = colors.onSurface, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium
            )
            Button(onPurchase, enabled = !restoring, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(
                    if (trial) stringResource(R.string.pw_cta)
                    else stringResource(R.string.pw_subscribe_price, price),
                    textAlign = TextAlign.Center
                )
            }
        } else if (catalog == SubscriptionCatalog.Loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.pw_catalog_loading), color = colors.onSurface, textAlign = TextAlign.Center)
        } else {
            Text(stringResource(R.string.pw_catalog_unavailable), color = colors.onSurface, textAlign = TextAlign.Center)
            Button(onRetry, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.pw_retry))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onRestore, enabled = !restoring, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(if (restoring) R.string.pw_access_restoring else R.string.pw_restore),
                    textAlign = TextAlign.Center)
            }
            TextButton(onSupport, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.pw_contact_support), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun rememberContactSupport(snackbar: SnackbarHostState): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fallback = stringResource(R.string.pw_support_email_unavailable)
    return remember(context, snackbar, scope, fallback) {
        {
            try {
                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:isktrend@gmail.com")))
            } catch (_: ActivityNotFoundException) {
                scope.launch { snackbar.showSnackbar(fallback) }
            }
        }
    }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun FeatureRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PlanCard(
    title: String,
    priceLine: String,
    sub: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val borderColor = if (selected) colors.primary else colors.outline
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected, onClick = null, enabled = enabled)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                val foreground = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                Text(title, color = foreground, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(sub, color = foreground, style = MaterialTheme.typography.bodyMedium)
                if (priceLine.isNotBlank()) {
                    Text(priceLine, color = foreground, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
