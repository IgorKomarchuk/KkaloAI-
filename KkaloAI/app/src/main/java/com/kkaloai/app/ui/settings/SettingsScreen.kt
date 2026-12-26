package com.kkaloai.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.kkaloai.app.R
import com.kkaloai.app.data.health.HealthConnectManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onPrivacyPolicy: () -> Unit,
    onReminders: () -> Unit = {},
    onInvite: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val calorieGoal by viewModel.calorieGoal.collectAsState()
    val isGlp1Mode by viewModel.isGlp1Mode.collectAsState()
    val isHormonalMode by viewModel.isHormonalMode.collectAsState()
    val useImperial by viewModel.useImperial.collectAsState()
    val darkAppearance by viewModel.darkAppearance.collectAsState()
    var draftGoal by rememberSaveable { mutableStateOf("") }
    var showGoalDialog by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val supportFallback = stringResource(R.string.ux_settings_support_fallback)
    val saveFailed = stringResource(R.string.ux_settings_save_failed)
    LaunchedEffect(viewModel, saveFailed) {
        viewModel.saveErrors.collect { snackbar.showSnackbar(saveFailed) }
    }
    fun contactSupport() {
        try { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:isktrend@gmail.com")))
        } catch (_: ActivityNotFoundException) { scope.launch { snackbar.showSnackbar(supportFallback) } }
    }

    if (showGoalDialog) {
        val valid = SettingsViewModel.validCalorieGoal(draftGoal)
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text(stringResource(R.string.daily_goal)) },
            text = {
                OutlinedTextField(
                    value = draftGoal,
                    onValueChange = { value -> if (value.length <= 6) draftGoal = value.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.set_calories_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = !valid,
                    supportingText = { Text(stringResource(R.string.ux_settings_goal_range, SettingsViewModel.MIN_CALORIE_GOAL, SettingsViewModel.MAX_CALORIE_GOAL)) }
                )
            },
            confirmButton = {
                Button(onClick = {
                    draftGoal.toIntOrNull()?.takeIf { valid }?.let { viewModel.setCalorieGoal(it); showGoalDialog = false }
                }, enabled = valid) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = { TextButton(onClick = { showGoalDialog = false }) { Text(stringResource(R.string.ux_settings_cancel)) } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings), fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back)) } }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SectionTitle(stringResource(R.string.ux_settings_daily)) }
            item {
                SettingsItem(stringResource(R.string.daily_goal), stringResource(R.string.ux_settings_goal_value, calorieGoal)) {
                    draftGoal = calorieGoal.toString(); showGoalDialog = true
                }
            }
            item { SettingsItem(stringResource(R.string.set_reminders_title), stringResource(R.string.set_reminders_sub), onReminders) }
            item {
                SettingsToggle(
                    stringResource(R.string.set_imperial_title),
                    stringResource(if (useImperial) R.string.set_imperial_on else R.string.set_imperial_off),
                    useImperial, viewModel::setUseImperial
                )
            }
            item { SectionTitle(stringResource(R.string.ux_settings_optional)) }
            item {
                SettingsToggle(stringResource(R.string.ux_settings_glp1), stringResource(R.string.ux_settings_health_context_note), isGlp1Mode, viewModel::setGlp1Mode)
            }
            item {
                SettingsToggle(stringResource(R.string.ux_settings_hormonal), stringResource(R.string.ux_settings_hormonal_note), isHormonalMode, viewModel::setHormonalMode)
            }
            item { HealthConnectionCard(viewModel, snackbar) }
            item { SectionTitle(stringResource(R.string.ux_settings_appearance_language)) }
            item {
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ux_settings_appearance), style = MaterialTheme.typography.titleMedium)
                    AppearanceChoice(stringResource(R.string.ux_settings_system), darkAppearance == null) { viewModel.setDarkAppearance(null) }
                    AppearanceChoice(stringResource(R.string.ux_settings_light), darkAppearance == false) { viewModel.setDarkAppearance(false) }
                    AppearanceChoice(stringResource(R.string.ux_settings_dark), darkAppearance == true) { viewModel.setDarkAppearance(true) }
                }
            }
            item {
                Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LanguageTag(stringResource(R.string.ux_settings_system), "")
                    LanguageTag("English", "en")
                    LanguageTag("Українська", "uk")
                }
            }
            item { SectionTitle(stringResource(R.string.ux_settings_help)) }
            item { SettingsItem(stringResource(R.string.ux_settings_support), "isktrend@gmail.com", ::contactSupport) }
            item { SettingsItem(stringResource(R.string.set_invite_title), stringResource(R.string.set_invite_sub), onInvite) }
            item { SettingsItem(stringResource(R.string.set_privacy_title), stringResource(R.string.set_privacy_sub), onPrivacyPolicy) }
        }
    }
}

@Composable
private fun HealthConnectionCard(viewModel: SettingsViewModel, snackbar: SnackbarHostState) {
    val availability by viewModel.healthAvailability.collectAsState()
    val granted by viewModel.healthPermissionsGranted.collectAsState()
    val failed by viewModel.healthCheckFailed.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val openFailed = stringResource(R.string.ux_settings_health_open_failed)
    val permissionLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        viewModel.checkHealthPermissions()
    }
    val lifecycle = context.hostLifecycle()
    DisposableEffect(lifecycle, viewModel) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.checkHealthPermissions() }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    fun showFailure() { scope.launch { snackbar.showSnackbar(openFailed) } }
    OutlinedCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.ux_settings_health_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.ux_settings_health_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (failed) {
                Text(stringResource(R.string.ux_settings_health_failed), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::checkHealthPermissions) { Text(stringResource(R.string.ux_settings_health_retry)) }
            }
            when (availability) {
                HealthConnectManager.Availability.AVAILABLE -> {
                    if (granted) {
                        Text(stringResource(R.string.ux_settings_health_connected), color = MaterialTheme.colorScheme.primary)
                        OutlinedButton(onClick = {
                            if (!context.tryOpen(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))) showFailure()
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.ux_settings_health_open)) }
                    } else {
                        Button(onClick = {
                            runCatching { permissionLauncher.launch(viewModel.healthPermissions) }.onFailure { showFailure() }
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.ux_settings_health_connect)) }
                    }
                }
                HealthConnectManager.Availability.PROVIDER_NOT_INSTALLED,
                HealthConnectManager.Availability.PROVIDER_UPDATE_NEEDED -> {
                    val update = availability == HealthConnectManager.Availability.PROVIDER_UPDATE_NEEDED
                    Text(stringResource(if (update) R.string.onb_hc_update_prompt else R.string.onb_hc_install_prompt), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = {
                        val opened = context.tryOpen(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata"))) ||
                            context.tryOpen(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")))
                        if (!opened) showFailure()
                    }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(if (update) R.string.onb_hc_update_cta else R.string.onb_hc_install_cta)) }
                }
                HealthConnectManager.Availability.UNAVAILABLE -> Text(stringResource(R.string.ux_settings_health_unavailable), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private fun Context.tryOpen(intent: Intent): Boolean = runCatching { startActivity(intent); true }.getOrDefault(false)

private fun Context.hostLifecycle(): Lifecycle? = when (this) {
    is LifecycleOwner -> lifecycle
    is ContextWrapper -> baseContext.takeUnless { it === this }?.hostLifecycle()
    else -> null
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun SettingsToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

@Composable
private fun AppearanceChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(12.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun LanguageTag(label: String, code: String) {
    val locales = AppCompatDelegate.getApplicationLocales()
    val isSelected = if (code.isEmpty()) locales.isEmpty else locales.get(0)?.language == code
    Surface(
        onClick = { AppCompatDelegate.setApplicationLocales(if (code.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(code)) },
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.heightIn(min = 48.dp).semantics { selected = isSelected }
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
fun SettingsItem(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
