package com.kkaloai.app.ui.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kkaloai.app.R
import com.kkaloai.app.data.local.MealEntry
import com.kkaloai.app.util.DiaryInput
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddFoodSheet(
    recent: List<MealEntry>,
    onDismiss: () -> Unit,
    onPhoto: () -> Unit,
    onVoice: () -> Unit,
    onBarcode: () -> Unit,
    onManual: () -> Unit,
    onRepeat: (MealEntry) -> Unit,
    onCustomize: (MealEntry) -> Unit,
    onFavorites: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetTitle(stringResource(R.string.ux_add), onDismiss)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MethodCard(R.string.ux_camera, Icons.Default.PhotoCamera, onPhoto, true)
                MethodCard(R.string.ux_voice, Icons.Default.Mic, onVoice)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MethodCard(R.string.ux_barcode, Icons.Default.QrCodeScanner, onBarcode)
                MethodCard(R.string.ux_manual, Icons.Default.Edit, onManual)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ux_again), Modifier.weight(1f),
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onFavorites) { Text(stringResource(R.string.dash_favorites_cd)) }
            }
            if (recent.isNotEmpty()) {
                Text(stringResource(R.string.ux_repeat_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (meal in recent) {
                    DiaryRow(meal, onTap = { onCustomize(meal) }, onRepeat = { onRepeat(meal) })
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(title: String, onDismiss: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.ux_close)) }
    }
}

@Composable
private fun RowScope.MethodCard(label: Int, icon: ImageVector, onClick: () -> Unit, main: Boolean = false) {
    Surface(
        modifier = Modifier.weight(1f), onClick = onClick, shape = RoundedCornerShape(19.dp),
        color = if (main) Color(0xFF103F32) else MaterialTheme.colorScheme.surface,
        contentColor = if (main) Color.White else MaterialTheme.colorScheme.onSurface
    ) {
        Column(Modifier.heightIn(min = 98.dp).padding(15.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Icon(icon, null, tint = if (main) Lime else MaterialTheme.colorScheme.primary, modifier = Modifier.size(27.dp))
            Text(stringResource(label), fontWeight = FontWeight.Bold)
        }
    }
}

private fun displayAmount(value: Float): String =
    if (value % 1f == 0f) value.roundToInt().toString() else "%.2f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DiaryEditor(
    original: MealEntry?,
    copyAsNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (MealEntry) -> Unit,
    onDelete: () -> Unit
) {
    var name by rememberSaveable(original?.id) { mutableStateOf(original?.name.orEmpty()) }
    var kcal by rememberSaveable(original?.id) { mutableStateOf(original?.calories?.toString().orEmpty()) }
    var protein by rememberSaveable(original?.id) { mutableStateOf(original?.proteins?.let(::displayAmount).orEmpty()) }
    var fat by rememberSaveable(original?.id) { mutableStateOf(original?.fats?.let(::displayAmount).orEmpty()) }
    var carbs by rememberSaveable(original?.id) { mutableStateOf(original?.carbs?.let(::displayAmount).orEmpty()) }
    val basis = original?.amountGrams?.takeIf { it.isFinite() && it > 0 }
    var grams by rememberSaveable(original?.id) { mutableStateOf(basis?.let(::displayAmount).orEmpty()) }
    var percent by rememberSaveable(original?.id) { mutableStateOf("100") }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    val isExisting = original != null && !copyAsNew

    fun scale(factor: Float) {
        if (original == null || !factor.isFinite() || factor <= 0) return
        kcal = (original.calories * factor).roundToInt().toString()
        protein = displayAmount(original.proteins * factor)
        carbs = displayAmount(original.carbs * factor)
        fat = displayAmount(original.fats * factor)
    }
    val valid = DiaryInput.valid(name, kcal, listOf(protein, fat, carbs), grams) &&
        (original == null || if (basis == null) DiaryInput.number(percent)?.let { it > 0 && it <= 10000f } == true
         else grams.isNotBlank())

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp).padding(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val title = when {
                isExisting -> R.string.ux_edit
                copyAsNew -> R.string.ux_again
                else -> R.string.ux_manual_title
            }
            SheetTitle(stringResource(title), onDismiss)
            Text(stringResource(when {
                original == null -> R.string.ux_manual_help
                basis != null -> R.string.ux_portion_hint
                else -> R.string.ux_portion_unknown
            }), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(name, { name = it.take(200) }, label = { Text(stringResource(R.string.ux_dish)) },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (original != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((index, multiplier) in listOf(0.5f, 1f, 1.5f, 2f).withIndex()) {
                        OutlinedButton(onClick = {
                            if (basis != null) grams = displayAmount(basis * multiplier)
                            else percent = displayAmount(multiplier * 100)
                            scale(multiplier)
                        }, contentPadding = PaddingValues(horizontal = 13.dp)) {
                            Text(listOf("½×", "1×", "1½×", "2×")[index])
                        }
                    }
                }
            }
            if (original != null && basis == null) {
                DiaryNumber(percent, stringResource(R.string.ux_portion) + " (%)") { raw ->
                    percent = raw
                    DiaryInput.number(raw)?.takeIf { it in 0f..10000f }?.let { scale(it / 100f) }
                }
            } else {
                val label = if (original == null) stringResource(R.string.ux_quantity)
                    else stringResource(R.string.ux_grams, stringResource(R.string.ux_portion))
                DiaryNumber(grams, label) { raw ->
                    grams = raw
                    if (basis != null) DiaryInput.number(raw)?.takeIf { it <= 100000f }?.let { scale(it / basis) }
                }
            }
            DiaryNumber(kcal, stringResource(R.string.ux_kcal_field), integer = true) { kcal = it }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DiaryNumber(protein, stringResource(R.string.ux_grams, stringResource(R.string.dash_macro_protein)),
                    Modifier.weight(1f).widthIn(min = 90.dp)) { protein = it }
                DiaryNumber(fat, stringResource(R.string.ux_grams, stringResource(R.string.dash_macro_fats)),
                    Modifier.weight(1f).widthIn(min = 90.dp)) { fat = it }
                DiaryNumber(carbs, stringResource(R.string.ux_grams, stringResource(R.string.dash_macro_carbs)),
                    Modifier.weight(1f).widthIn(min = 90.dp)) { carbs = it }
            }
            if (showErrors && !valid) Text(stringResource(R.string.ux_manual_check), color = MaterialTheme.colorScheme.error)
            Button(
                onClick = {
                    if (!valid) {
                        showErrors = true
                    } else {
                        onSave((original ?: MealEntry()).copy(
                            name = name.trim(), calories = kcal.toInt(),
                            proteins = DiaryInput.number(protein) ?: 0f, fats = DiaryInput.number(fat) ?: 0f,
                            carbs = DiaryInput.number(carbs) ?: 0f, amountGrams = DiaryInput.number(grams)
                        ))
                    }
                },
                shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
            ) { Text(stringResource(if (isExisting) R.string.common_save else R.string.ux_add_diary)) }
            if (isExisting) TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ux_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun DiaryNumber(value: String, title: String, modifier: Modifier = Modifier.fillMaxWidth(),
    integer: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(value, { onChange(it.take(12)) }, modifier = modifier, label = { Text(title) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal))
}
