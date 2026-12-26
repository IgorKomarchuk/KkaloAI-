package com.kkaloai.app.ui.dashboard

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkaloai.app.R
import com.kkaloai.app.data.local.MealEntry
import com.kkaloai.app.util.MassFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private val Forest = Color(0xFF103C30)
internal val Lime = Color(0xFFB6F57E)

@Composable
internal fun DayBalanceCard(state: DashboardState) {
    val remaining = state.calorieGoal - state.totalCalories
    val ratio = state.totalCalories.toFloat() / state.calorieGoal.coerceAtLeast(1)
    val percent = (ratio * 100).roundToInt()
    val description = stringResource(R.string.ux_goal_progress, percent)
    val currentDay = state.date == state.today
    val heading = when {
        remaining < 0 -> R.string.ux_above
        currentDay -> R.string.ux_remaining
        else -> R.string.ux_in_diary
    }
    val amount = if (currentDay || remaining < 0) abs(remaining) else state.totalCalories
    val gradient = Brush.linearGradient(listOf(Forest, Color(0xFF104C3C)))
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(gradient).padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(heading), color = Color(0xFFD3E8DE), fontSize = 14.sp)
                Text(stringResource(R.string.ux_energy, amount), color = Color.White,
                    fontSize = if (amount >= 1000) 30.sp else 35.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp)
                Text(stringResource(R.string.ux_consumed, state.totalCalories, state.calorieGoal),
                    color = Color(0xFFE4F0EA), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(96.dp).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { ratio.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxSize(),
                    color = Lime, strokeWidth = 9.dp, trackColor = Color.White.copy(alpha = .15f), strokeCap = StrokeCap.Round
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.LocalFireDepartment, null, tint = Lime, modifier = Modifier.size(21.dp))
                    Text("$percent%", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 13.dp), color = Color.White.copy(alpha = .15f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MacroMeter(R.string.dash_macro_protein, state.totalProtein, state.proteinGoalG, state.useImperial, Color(0xFFC7A6F8))
            MacroMeter(R.string.dash_macro_fats, state.totalFats, state.fatsGoalG, state.useImperial, Color(0xFFFFBB71))
            MacroMeter(R.string.dash_macro_carbs, state.totalCarbs, state.carbsGoalG, state.useImperial, Color(0xFF78DFD9))
        }
    }
}

@Composable
private fun RowScope.MacroMeter(label: Int, value: Float, goal: Int, imperial: Boolean, tint: Color) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(stringResource(label), color = Color(0xFFE2F0E8), style = MaterialTheme.typography.labelMedium)
        val current = if (imperial) "%.1f".format(value / 28.3495f) else value.roundToInt().toString()
        val target = if (imperial) MassFormatter.formatGrams(goal.toFloat(), true)
            else stringResource(R.string.ux_saved_grams, goal.toString())
        Text("$current / $target", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        LinearProgressIndicator(
            progress = { (value / goal.coerceAtLeast(1)).coerceIn(0f,1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
            color = tint, trackColor = Color.White.copy(alpha = .18f)
        )
    }
}

@Composable
internal fun DiaryRow(
    meal: MealEntry,
    onTap: () -> Unit,
    onRepeat: () -> Unit,
    onFavorite: (() -> Unit)? = null
) {
    val time = Instant.ofEpochMilli(meal.timestamp).atZone(ZoneId.systemDefault()).toLocalTime()
    val label = time.format(DateTimeFormatter.ofPattern("HH:mm"))
    val grams = meal.amountGrams?.takeIf { it.isFinite() && it > 0 }?.let {
        stringResource(R.string.ux_saved_grams, if (it % 1f == 0f) it.roundToInt().toString() else "%.1f".format(it))
    }
    Surface(shape = RoundedCornerShape(19.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(
                    role = Role.Button, onClickLabel = stringResource(R.string.ux_edit_named, meal.name), onClick = onTap
                ).padding(vertical = 12.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val icon = when (time.hour) {
                    in 5..10 -> Icons.Default.FreeBreakfast
                    in 11..15 -> Icons.Default.LunchDining
                    else -> Icons.Default.Restaurant
                }
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(13.dp)) {
                    Icon(icon, null, modifier = Modifier.padding(9.dp).size(22.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(meal.name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall)
                    Text(listOfNotNull(label, grams).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(meal.calories.toString(), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.ux_cal_unit), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (onFavorite != null) {
                IconToggleButton(checked = meal.isFavorite, onCheckedChange = { onFavorite() }) {
                    Icon(if (meal.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        stringResource(if (meal.isFavorite) R.string.ux_fav_off else R.string.ux_fav_on),
                        tint = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = onRepeat) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.ux_repeat_named, meal.name),
                    modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                        .padding(6.dp).size(21.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
internal fun WaterStrip(consumed: Int, goal: Int, onAdd: (Int) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(18.dp), color = colors.tertiaryContainer,
        contentColor = colors.onTertiaryContainer) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button) { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WaterDrop, null)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.water_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.water_amount, consumed, goal), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(progress = { (consumed.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f,1f) },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = colors.tertiary)
                    }
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, Modifier.size(21.dp))
                }
                Spacer(Modifier.width(6.dp))
                FilledTonalButton(onClick = { onAdd(250) },
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.surface, contentColor = colors.tertiary),
                    contentPadding = PaddingValues(horizontal = 12.dp)) { Text(stringResource(R.string.water_add_250)) }
            }
            if (expanded) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { onAdd(500) }) { Text(stringResource(R.string.water_add_500)) }
                TextButton(onClick = { onAdd(750) }) { Text(stringResource(R.string.water_add_750)) }
            }
        }
    }
}

@Composable
internal fun DiaryDatePicker(date: LocalDate, today: LocalDate, onSelect: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var picking by rememberSaveable { mutableStateOf(false) }
    if (picking) DisposableEffect(date, today) {
        val picker = DatePickerDialog(context, { _, y, m, d ->
            onSelect(LocalDate.of(y, m + 1, d).coerceAtMost(today))
        }, date.year, date.monthValue - 1, date.dayOfMonth)
        picker.datePicker.maxDate = System.currentTimeMillis()
        picker.setOnDismissListener { picking = false }
        picker.show()
        onDispose { picker.setOnDismissListener(null); picker.dismiss() }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onSelect(date.minusDays(1)) }) {
            Icon(Icons.Default.ChevronLeft, stringResource(R.string.ux_prev_day))
        }
        OutlinedButton(onClick = { picking = true }) {
            Icon(Icons.Default.CalendarMonth, contentDescription = stringResource(R.string.ux_other_day))
            Spacer(Modifier.width(6.dp))
            Text(date.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale)))
        }
        IconButton(enabled = date < today, onClick = { onSelect(date.plusDays(1)) }) {
            Icon(Icons.Default.ChevronRight, stringResource(R.string.ux_next_day))
        }
    }
    if (date != today) {
        TextButton(onClick = { onSelect(today) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.ux_go_today))
        }
    }
}

@Composable
internal fun WeekSummary(state: DashboardState, onSelect: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val dates = (6 downTo 0).map { state.today.minusDays(it.toLong()) }
    val calories = dates.map { state.weekCalories[it] ?: 0 }
    val peak = calories.maxOrNull()?.coerceAtLeast(1) ?: 1
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.ux_week), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.stats_avg_kcal, calories.average().roundToInt()),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            val scroll = rememberScrollState()
            LaunchedEffect(scroll.maxValue) {
                if (scroll.maxValue != Int.MAX_VALUE) scroll.scrollTo(scroll.maxValue)
            }
            Row(Modifier.selectableGroup().fillMaxWidth().horizontalScroll(scroll),
                verticalAlignment = Alignment.Bottom) {
                dates.forEachIndexed { i, date ->
                    val selected = date == state.date
                    val name = date.format(DateTimeFormatter.ofPattern("d MMMM", locale))
                    val info = name + ", " + stringResource(R.string.ux_energy, calories[i])
                    Column(Modifier.width(48.dp).height(168.dp).selectable(selected, role = Role.RadioButton) { onSelect(date) }
                        .semantics { contentDescription = info }, horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom) {
                        Box(Modifier.width(26.dp).height((6 + calories[i].toFloat() / peak * 106).dp).clip(RoundedCornerShape(8.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer))
                        Spacer(Modifier.height(5.dp))
                        Text(date.format(DateTimeFormatter.ofPattern("EE", locale)), fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            Text(state.date.format(DateTimeFormatter.ofPattern("d MMMM", locale)) + " · " +
                stringResource(R.string.ux_energy, state.totalCalories), modifier = Modifier.padding(top = 14.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
