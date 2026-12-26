package com.kkaloai.app.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.kkaloai.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.kkaloai.app.data.local.MealEntry
import com.kkaloai.app.util.MassFormatter

private enum class HomeTab(val title: Int, val icon: ImageVector) {
    TODAY(R.string.ux_today, Icons.Default.Home),
    DIARY(R.string.ux_diary, Icons.AutoMirrored.Filled.MenuBook),
    PROGRESS(R.string.stats_title, Icons.Default.BarChart)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onSnapClick: (Long?) -> Unit,
    onVoiceClick: (Long?) -> Unit,
    onBarcodeClick: (Long?) -> Unit,
    onSettingsClick: () -> Unit,
    onFavoritesClick: (Long?) -> Unit,
    onWeightClick: () -> Unit,
    onWeeklyReportClick: () -> Unit,
    onPlannerClick: () -> Unit,
    onStatsClick: () -> Unit,
    onAchievementsClick: () -> Unit,
    onMealPlanClick: () -> Unit,
    dark: Boolean,
    onToggleTheme: () -> Unit,
    savedEntries: IntArray?,
    manualRequested: Boolean,
    onRequestsHandled: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val recent by viewModel.recentMeals.collectAsState()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var tab by rememberSaveable { mutableStateOf(HomeTab.TODAY) }
    var addOpen by rememberSaveable { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Int?>(null) }
    var copying by rememberSaveable { mutableStateOf(false) }
    val editing = (if (copying) recent else state.meals).firstOrNull { it.id == editingId }
    var showManual by rememberSaveable { mutableStateOf(false) }
    val selectedDay = state.date.takeUnless { it == state.today }?.toEpochDay()
    fun switchTo(next: HomeTab) {
        if (next == HomeTab.TODAY ||
            next == HomeTab.PROGRESS && state.date.isBefore(state.today.minusDays(6))) {
            viewModel.selectDate(LocalDate.now())
        }
        tab = next
        scope.launch { list.scrollToItem(0) }
    }
    BackHandler(tab != HomeTab.TODAY && !addOpen && !showManual && editing == null) {
        switchTo(HomeTab.TODAY)
    }

    LaunchedEffect(savedEntries, manualRequested) {
        if (savedEntries != null) {
            viewModel.offerUndoForSaved(savedEntries.toList())
            list.scrollToItem(0)
        }
        if (manualRequested) showManual = true
        if (savedEntries != null || manualRequested) onRequestsHandled()
    }
    LaunchedEffect(viewModel) {
        viewModel.notices.collectLatest { notice ->
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = context.getString(notice.label),
                actionLabel = notice.undo?.let { context.getString(R.string.ux_undo) },
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(notice)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.achievementUnlocks.collect { definition ->
            snackbar.showSnackbar(context.getString(R.string.ach_unlocked_toast, definition.emoji + " " + context.getString(definition.titleRes)))
        }
    }
    fun repeat(meal: MealEntry) {
        addOpen = false
        viewModel.saveEntry(meal, editing = false, targetEpochDay = selectedDay)
    }

    if (addOpen) {
        AddFoodSheet(
            recent = recent,
            onDismiss = { addOpen = false },
            onPhoto = { addOpen = false; onSnapClick(selectedDay) },
            onVoice = { addOpen = false; onVoiceClick(selectedDay) },
            onBarcode = { addOpen = false; onBarcodeClick(selectedDay) },
            onManual = { addOpen = false; showManual = true },
            onRepeat = ::repeat,
            onCustomize = { addOpen = false; copying = true; editingId = it.id },
            onFavorites = { addOpen = false; onFavoritesClick(selectedDay) }
        )
    }
    if (showManual || editing != null) {
        val original = editing
        fun dismissEditor() {
            showManual = false
            editingId = null
            copying = false
        }
        DiaryEditor(
            original = original, copyAsNew = copying,
            onDismiss = ::dismissEditor,
            onSave = { entry ->
                viewModel.saveEntry(entry, original != null && !copying, selectedDay)
                dismissEditor()
            },
            onDelete = {
                if (original != null) viewModel.deleteEntry(original)
                dismissEditor()
            }
        )
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
                Button(
                    onClick = { addOpen = true },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).heightIn(min = 54.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB6F57E), contentColor = Color(0xFF153828))
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    val label = if (selectedDay == null) stringResource(R.string.ux_add)
                        else stringResource(R.string.ux_add_day, state.date.format(DateTimeFormatter.ofPattern("d MMM", locale)))
                    Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.background,
                    windowInsets = WindowInsets(0, 0, 0, 0), tonalElevation = 0.dp
                ) {
                    HomeTab.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = tab == destination,
                            onClick = { switchTo(destination) },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = { Text(stringResource(destination.title), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(tab.title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                        val date = state.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
                        Text(date.replaceFirstChar { it.titlecase(locale) }, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    IconButton(onClick = onToggleTheme) {
                        Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, stringResource(R.string.ux_toggle_theme))
                    }
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Default.Tune, stringResource(R.string.settings))
                    }
                    Box {
                        IconButton(onClick = { showMore = true }) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.dash_more_cd))
                        }
                        DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                            val options = listOf(
                                R.string.dash_favorites_cd to { onFavoritesClick(selectedDay) },
                                R.string.dash_planner_cd to onPlannerClick,
                                R.string.dash_mealplan_cd to onMealPlanClick,
                                R.string.dash_achievements_cd to onAchievementsClick,
                                R.string.ux_report to onWeeklyReportClick,
                                R.string.dash_refresh_cd to viewModel::refreshBiofeedback
                            )
                            options.forEach { (label, action) ->
                                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { showMore = false; action() })
                            }
                        }
                    }
                }
            }
            if (tab == HomeTab.DIARY) {
                item { DiaryDatePicker(state.date, state.today, viewModel::selectDate) }
            }
            if (tab == HomeTab.PROGRESS) {
                item { WeekSummary(state, viewModel::selectDate) }
                item {
                    TextButton(onClick = { switchTo(HomeTab.DIARY) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.ux_to_entries))
                    }
                }
                item { WeeklyReportBanner(onWeeklyReportClick) }
                item { OutlinedButton(onClick = onStatsClick, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ux_details))
                } }
                item { OutlinedButton(onClick = onAchievementsClick, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.dash_achievements_cd))
                } }
                if (state.currentStreak > 0) item {
                    TextButton(onClick = { com.kkaloai.app.util.SharingUtils.shareStreakCard(context, state.currentStreak) }) {
                        Icon(Icons.Default.LocalFireDepartment, null)
                        Text(stringResource(R.string.ux_share_run) + " · " + state.currentStreak)
                    }
                }
            } else {
                item { DayBalanceCard(state) }
                if (state.showCarbFocus) item {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(16.dp)) {
                        val fat = MassFormatter.formatGrams(state.totalFats, state.useImperial)
                        val carbs = MassFormatter.formatGrams(state.totalCarbs, state.useImperial)
                        Text(stringResource(R.string.dash_macro_carbs) + " " + carbs + "  ·  " +
                            stringResource(R.string.dash_macro_fats) + " " + fat,
                            modifier = Modifier.fillMaxWidth().padding(14.dp), fontWeight = FontWeight.SemiBold)
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.ux_my_meals), Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { if (tab == HomeTab.TODAY) switchTo(HomeTab.DIARY) else onFavoritesClick(selectedDay) }) {
                            Text(stringResource(if (tab == HomeTab.TODAY) R.string.ux_diary else R.string.dash_favorites_cd))
                            Icon(Icons.Default.ChevronRight, null, Modifier.size(18.dp))
                        }
                    }
                }
                if (state.meals.isEmpty()) {
                    item { Text(stringResource(R.string.ux_no_meals), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    items(state.meals, key = { "meal-" + it.id }) { meal ->
                        DiaryRow(
                            meal = meal,
                            onTap = { copying = false; editingId = meal.id },
                            onRepeat = { repeat(meal) },
                            onFavorite = { viewModel.toggleFavorite(meal.id, !meal.isFavorite) }
                        )
                    }
                }
                item { WaterStrip(state.waterMl, state.waterGoalMl) { viewModel.addWater(it, selectedDay) } }
                if (tab == HomeTab.TODAY && state.date == state.today) {
                    if (state.plannedMeals.isNotEmpty()) {
                        item { Text(stringResource(R.string.dash_planned_today), style = MaterialTheme.typography.titleLarge) }
                        items(state.plannedMeals, key = { "planned-" + it.id }) { meal ->
                            PlannedMealItem(meal, state.useImperial) { viewModel.markPlannedEaten(meal.id) }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onPlannerClick, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.dash_planner_cd)) }
                            OutlinedButton(onClick = onMealPlanClick, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.dash_mealplan_cd)) }
                        }
                    }
                    item { BiofeedbackRow(state, onWeightClick) }
                    if (state.isGlp1Mode) item { Glp1CompanionCard() }
                    item { DailyCheckinCard(state.todayBiofeedback, state.isGlp1Mode, viewModel::saveDailyCheckin) }
                    item {
                        val pct = if (state.calorieGoal > 0) ((state.totalCalories.toLong() * 100) / state.calorieGoal).toInt() else 0
                        DailyMissionCard(progressPct = pct)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BiofeedbackRow(state: DashboardState, onWeightClick: () -> Unit = {}) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        maxItemsInEachRow = 3
    ) {
        BioCard(stringResource(R.string.steps), "${state.steps}", Icons.AutoMirrored.Filled.DirectionsWalk, Modifier.weight(1f))
        BioCard(stringResource(R.string.burned), "${state.burnedCalories} kcal", Icons.Default.LocalFireDepartment, Modifier.weight(1f))
        val weightText = state.currentWeightKg?.let {
            if (state.useImperial) stringResource(R.string.ux_weight_lb, it * 2.2046226f)
            else stringResource(R.string.ux_weight_kg, it)
        } ?: "—"
        BioCard(
            stringResource(R.string.weight),
            weightText,
            Icons.Default.MonitorWeight,
            Modifier.weight(1f).clickable(onClick = onWeightClick)
        )
    }
}

@Composable
fun BioCard(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Glp1CompanionCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.MedicalServices, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(modifier = Modifier.width(12.dp))
                Text(stringResource(R.string.glp1_companion), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(stringResource(R.string.protein_target), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun PlannedMealItem(
    meal: MealEntry,
    useImperial: Boolean,
    onEaten: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(meal.name, fontWeight = FontWeight.Bold)
                val p = MassFormatter.formatGrams(meal.proteins, useImperial)
                val c = MassFormatter.formatGrams(meal.carbs, useImperial)
                val f = MassFormatter.formatGrams(meal.fats, useImperial)
                Text(
                    stringResource(R.string.ux_energy, meal.calories) + " · " +
                        stringResource(R.string.dash_macro_protein) + " $p · " +
                        stringResource(R.string.dash_macro_carbs) + " $c · " +
                        stringResource(R.string.dash_macro_fats) + " $f",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = onEaten) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.dash_ate_it))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyReportBanner(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        Row(
            modifier = Modifier.padding(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.weekly_analysis),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Text(
                    stringResource(R.string.weekly_analysis_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                )
            }
            Icon(
                Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}
