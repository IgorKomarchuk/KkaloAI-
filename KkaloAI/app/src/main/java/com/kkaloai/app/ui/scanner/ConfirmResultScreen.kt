package com.kkaloai.app.ui.scanner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.kkaloai.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.kkaloai.app.data.model.FoodRecognitionResult
import com.kkaloai.app.data.model.GeminiFoodResponse
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmResultScreen(
    response: GeminiFoodResponse,
    onConfirmed: (GeminiFoodResponse) -> Unit,
    onCancel: () -> Unit,
    viewModel: ConfirmResultViewModel = hiltViewModel(),
    targetEpochDay: Long? = null,
    onSavedIds: (List<Int>) -> Unit = {}
) {
    val isSaving by viewModel.isSaving.collectAsState()
    val saveFailed by viewModel.saveFailed.collectAsState()
    val edits = remember(response) {
        mutableStateListOf<Pair<Int, PortionAdjustment>>().apply {
            addAll(response.items.mapIndexed { index, item -> index to PortionAdjustment(item) })
        }
    }
    val adjustedItems = edits.mapNotNull { (_, edit) -> if (edit.isValid) edit.result() else null }
    val total = adjustedItems.sumOf { it.calories.toLong() }
    val valid = edits.isNotEmpty() && adjustedItems.size == edits.size && total <= Int.MAX_VALUE
    val totalCalories = total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.confirm_results), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onCancel, enabled = !isSaving) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.portion_back))
                    }
                }
            )
        }
    ) { scaffoldPadding ->
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(scaffoldPadding)
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.total_calories),
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "$totalCalories kcal",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        Text(
            text = stringResource(R.string.portion_review_hint),
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (edits.isEmpty()) item { Text(stringResource(R.string.portion_empty)) }
            itemsIndexed(edits, key = { _, pair -> pair.first }) { index, (_, edit) ->
                EditableFoodResultItem(edit, !isSaving,
                    onChange = { replacement -> edits[index] = edits[index].first to replacement },
                    onRemove = { edits.removeAt(index) })
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                enabled = !isSaving,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.retake))
            }
            Button(
                onClick = {
                    val finalResponse = response.copy(items = adjustedItems, totalCalories = totalCalories)
                    viewModel.saveMeal(finalResponse, targetEpochDay) { ids ->
                        onSavedIds(ids)
                        onConfirmed(finalResponse)
                    }
                },
                enabled = valid && !isSaving,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.confirm_save))
            }
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        if (saveFailed) Text(stringResource(R.string.meal_save_error), color = MaterialTheme.colorScheme.error)
        if (!valid && edits.isNotEmpty()) Text(stringResource(R.string.portion_invalid), color = MaterialTheme.colorScheme.error)

        // Viral Mechanism: visual share card (PNG → TikTok/Reels/Shorts)
        val context = LocalContext.current
        Button(
            onClick = {
                val mainMeal = adjustedItems.firstOrNull()?.name.orEmpty()
                val totalP = adjustedItems.sumOf { it.proteins.toDouble() }.toInt()
                val totalC = adjustedItems.sumOf { it.carbs.toDouble() }.toInt()
                val totalF = adjustedItems.sumOf { it.fats.toDouble() }.toInt()
                com.kkaloai.app.util.SharingUtils.shareMealCard(
                    context = context,
                    mealName = mainMeal,
                    calories = totalCalories,
                    proteinG = totalP,
                    carbsG = totalC,
                    fatsG = totalF
                )
                viewModel.onShared()
            },
            enabled = valid && !isSaving,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.portion_share))
        }
    }
    } // end Scaffold content
}

@Composable
private fun EditableFoodResultItem(edit: PortionAdjustment, enabled: Boolean, onChange: (PortionAdjustment) -> Unit, onRemove: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = edit.name, onValueChange = { onChange(edit.copy(name = it)) },
                    label = { Text(stringResource(R.string.portion_food_name)) },
                    enabled = enabled, isError = edit.name.isBlank() || edit.name.trim().length > 200,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRemove, enabled = enabled) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.portion_remove, edit.name))
                }
            }
            OutlinedTextField(
                value = edit.quantity, onValueChange = { onChange(edit.copy(quantity = it)) },
                label = { Text(stringResource(if (edit.hasWeight) R.string.portion_grams else R.string.portion_percent)) },
                supportingText = { Text(stringResource(if (edit.hasWeight) R.string.portion_weight_basis else R.string.portion_unknown_weight)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                enabled = enabled, singleLine = true, isError = !edit.isValid, modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((multiplier, label) in listOf(.5f to "½", 1f to "1", 1.5f to "1½", 2f to "2")) {
                    val shortcut = edit.withMultiplier(multiplier)
                    val selected = edit.quantity.replace(',', '.').toFloatOrNull()?.let {
                        kotlin.math.abs(it - shortcut.quantity.toFloat()) < .001f
                    } == true
                    val description = stringResource(R.string.portion_shortcut_description, label)
                    FilterChip(
                        selected = selected, enabled = enabled, onClick = { onChange(shortcut) },
                        label = { Text(label) }, modifier = Modifier.weight(1f).semantics { contentDescription = description }
                    )
                }
            }
            if (edit.isValid) {
                val item = edit.result()
                Text(stringResource(R.string.portion_nutrients, item.calories, item.proteins.roundToInt(), item.carbs.roundToInt(), item.fats.roundToInt()),
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
fun FoodResultItem(item: FoodRecognitionResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                item.cookingMethod?.let {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.extraSmall,
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = it,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                Text(
                    text = "${item.calories} kcal • P: ${item.proteins.roundToInt()}g • C: ${item.carbs.roundToInt()}g • F: ${item.fats.roundToInt()}g",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
