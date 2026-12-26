package com.kkaloai.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.kkaloai.app.R
import com.kkaloai.app.data.local.ActivityLevel
import com.kkaloai.app.data.local.HealthGoal
import com.kkaloai.app.data.local.Sex

private const val ONBOARDING_STEPS = 3

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    onFinish: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var portion by rememberSaveable { mutableFloatStateOf(1f) }
    var triedPortion by rememberSaveable { mutableStateOf(false) }
    var showValidation by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(step) {
        scroll.scrollTo(0)
        viewModel.onStepVisible(step)
    }
    BackHandler(enabled = step > 0 && !state.saving) { step-- }

    Scaffold(
        modifier = Modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.ux_onb_step, step + 1),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LanguagePicker(enabled = !state.saving)
                    }
                    LinearProgressIndicator(
                        progress = { (step + 1f) / ONBOARDING_STEPS },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.saveFailed) Text(
                        stringResource(R.string.ux_onb_save_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (step == 1 && showValidation && state.profile.errors().isNotEmpty()) Text(
                        stringResource(R.string.ux_onb_profile_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (step > 0) OutlinedButton(
                            onClick = { step-- },
                            enabled = !state.saving,
                            modifier = Modifier.heightIn(min = 52.dp)
                        ) { Text(stringResource(R.string.ux_onb_back)) }
                        Button(
                            onClick = {
                                if (step == 1 && state.profile.errors().isNotEmpty()) showValidation = true
                                else if (step < ONBOARDING_STEPS - 1) step++
                                else viewModel.persistChoices(onFinish)
                            },
                            enabled = !state.loading && !state.loadFailed && !state.saving,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(stringResource(when {
                                state.saving -> R.string.ux_onb_saving
                                step == ONBOARDING_STEPS - 1 -> R.string.ux_onb_choose_subscription
                                else -> R.string.ux_onb_continue
                            }))
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (state.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.ux_onb_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.loadFailed) {
                InfoCard {
                    Text(stringResource(R.string.ux_onb_load_error))
                    TextButton(onClick = viewModel::loadProfile) { Text(stringResource(R.string.ux_onb_retry)) }
                }
            }
            when (step) {
                0 -> FoodSamplePage(portion, onPortionChange = {
                    if (!triedPortion && it != portion) {
                        triedPortion = true
                        viewModel.onSampleAdjusted()
                    }
                    portion = it
                })
                1 -> ProfilePage(state.profile, showValidation, enabled = !state.loading && !state.loadFailed, update = viewModel::updateProfile)
                2 -> SummaryPage(state, onEdit = { step = 1 })
            }
        }
    }
}

@Composable
private fun LanguagePicker(enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, enabled = enabled) {
            Icon(Icons.Default.Language, contentDescription = stringResource(R.string.onb_language_cd))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((tag, name) in listOf("en" to "English", "uk" to "Українська")) {
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    open = false
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                })
            }
        }
    }
}

@Composable
private fun PageHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun FoodSamplePage(portion: Float, onPortionChange: (Float) -> Unit) {
    PageHeading(stringResource(R.string.demo_question), stringResource(R.string.demo_action))
    InfoCard { Text(stringResource(R.string.ux_onb_paid_notice), style = MaterialTheme.typography.bodyMedium) }
    val nutrition = OnboardingFoodSample.forPortion(portion)
    OutlinedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Image(
            painterResource(R.drawable.ux_demo_bowl),
            contentDescription = stringResource(R.string.ux_onb_demo_photo),
            modifier = Modifier.fillMaxWidth().height(132.dp),
            contentScale = ContentScale.Crop
        )
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ux_onb_demo_badge), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.ux_onb_demo_food), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.ux_onb_estimated_kcal, nutrition.calories), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MacroValue(stringResource(R.string.ux_onb_protein), nutrition.proteinG, Modifier.weight(1f))
                MacroValue(stringResource(R.string.ux_onb_carbs), nutrition.carbsG, Modifier.weight(1f))
                MacroValue(stringResource(R.string.ux_onb_fat), nutrition.fatG, Modifier.weight(1f))
            }
            Text(stringResource(R.string.ux_onb_portion, portion), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.5f to R.string.demo_half, 1f to R.string.demo_full, 2f to R.string.demo_double)
                    .forEach { (size, title) ->
                        FilterChip(
                            selected = portion == size,
                            onClick = { onPortionChange(size) },
                            label = { Text(stringResource(title)) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                    }
            }
            val sliderLabel = stringResource(R.string.ux_onb_portion_label)
            Slider(
                value = portion, onValueChange = onPortionChange,
                valueRange = 0.5f..2f, steps = 5,
                modifier = Modifier.semantics { contentDescription = sliderLabel }
            )

            Text(stringResource(R.string.ux_onb_demo_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MacroValue(label: String, grams: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.ux_onb_grams, grams), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfilePage(
    profile: OnboardingProfileDraft,
    showValidation: Boolean,
    enabled: Boolean,
    update: ((OnboardingProfileDraft) -> OnboardingProfileDraft) -> Unit
) {
    PageHeading(stringResource(R.string.ux_onb_profile_title), stringResource(R.string.ux_onb_profile_intro))
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (goal in HealthGoal.entries) {
            Choice(stringResource(goal.label()), profile.goal == goal, enabled) { update { it.copy(goal = goal) } }
        }
    }
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.ux_onb_personalize), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.ux_onb_personalize_note), style = MaterialTheme.typography.bodyMedium)
            }
            val switchLabel = stringResource(R.string.ux_onb_personalize_switch)
            Switch(
                checked = profile.personalize,
                onCheckedChange = { checked -> update { it.copy(personalize = checked) } },
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = switchLabel }
            )
        }
    }
    if (profile.personalize) {
        val errors = if (showValidation) profile.errors() else emptySet()
        NumericInput(profile.age, stringResource(R.string.ux_onb_age), ProfileField.AGE in errors,
            stringResource(R.string.ux_onb_age_error), enabled = enabled) { value -> update { it.copy(age = value) } }
        NumericInput(profile.heightCm, stringResource(R.string.ux_onb_height), ProfileField.HEIGHT in errors,
            stringResource(R.string.ux_onb_height_error), enabled = enabled) { value -> update { it.copy(heightCm = value) } }
        NumericInput(profile.weightKg, stringResource(R.string.ux_onb_weight), ProfileField.WEIGHT in errors,
            stringResource(R.string.ux_onb_weight_error), decimal = true, enabled = enabled) { value -> update { it.copy(weightKg = value) } }
        Text(stringResource(R.string.ux_onb_formula_sex), style = MaterialTheme.typography.titleSmall)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(stringResource(R.string.onb_sex_female), profile.sex == Sex.FEMALE, enabled) { update { it.copy(sex = Sex.FEMALE) } }
            Choice(stringResource(R.string.onb_sex_male), profile.sex == Sex.MALE, enabled) { update { it.copy(sex = Sex.MALE) } }
        }
        val activities = ActivityLevel.entries.map { it to stringResource(it.label()) }
        OptionMenu(stringResource(R.string.ux_onb_activity), stringResource(profile.activity.label()), activities, enabled) { selected ->
            update { it.copy(activity = selected) }
        }
        if (profile.goal != HealthGoal.MAINTAIN) {
            val rates = listOf(0.25f, 0.5f, 1f).map { it to stringResource(R.string.ux_onb_rate, it) }
            OptionMenu(stringResource(R.string.ux_onb_pace), stringResource(R.string.ux_onb_rate, profile.weeklyRateKg), rates, enabled) { selected ->
                update { it.copy(weeklyRateKg = selected) }
            }
        }
    }
    Text(stringResource(R.string.ux_onb_optional_later), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun NumericInput(
    value: String, label: String, error: Boolean, errorText: String,
    decimal: Boolean = false, enabled: Boolean, onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text ->
            if (text.length <= 8 && text.all { it.isDigit() || (decimal && (it == '.' || it == ',')) }) onChange(text)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true, enabled = enabled, isError = error,
        supportingText = if (error) { { Text(errorText) } } else null,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number)
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, enabled = enabled)
            Spacer(Modifier.width(12.dp))
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun <T> OptionMenu(label: String, selected: String, options: List<Pair<T, String>>, enabled: Boolean, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Box {
            OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(selected, Modifier.weight(1f))
                Icon(Icons.Default.ExpandMore, contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for ((value, title) in options) DropdownMenuItem(text = { Text(title) }, onClick = { open = false; onSelect(value) })
            }
        }
    }
}

@Composable
private fun SummaryPage(state: OnboardingUiState, onEdit: () -> Unit) {
    PageHeading(stringResource(R.string.ux_onb_summary_title), stringResource(R.string.ux_onb_summary_intro))
    InfoCard {
        Text(stringResource(state.profile.goal.label()), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.ux_onb_daily_target), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.ux_onb_kcal_day, state.calorieTarget), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(stringResource(if (state.profile.personalize) R.string.ux_onb_target_estimate else R.string.ux_onb_target_existing), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onEdit, enabled = !state.saving) { Text(stringResource(R.string.ux_onb_review_profile)) }
    }
    Text(stringResource(R.string.ux_onb_next_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Text(stringResource(R.string.ux_onb_next_body), style = MaterialTheme.typography.bodyLarge)
    InfoCard { Text(stringResource(R.string.ux_onb_subscription_terms), style = MaterialTheme.typography.bodyMedium) }
}

private fun HealthGoal.label(): Int = when (this) {
    HealthGoal.LOSS -> R.string.ux_onb_goal_loss
    HealthGoal.MAINTAIN -> R.string.ux_onb_goal_maintain
    HealthGoal.BULK -> R.string.ux_onb_goal_bulk
}

private fun ActivityLevel.label(): Int = when (this) {
    ActivityLevel.SEDENTARY -> R.string.onb_activity_sedentary
    ActivityLevel.LIGHT -> R.string.onb_activity_light
    ActivityLevel.MODERATE -> R.string.onb_activity_moderate
    ActivityLevel.ACTIVE -> R.string.onb_activity_active
    ActivityLevel.VERY_ACTIVE -> R.string.onb_activity_very_active
}
