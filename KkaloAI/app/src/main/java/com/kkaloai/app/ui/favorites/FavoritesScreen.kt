package com.kkaloai.app.ui.favorites

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.kkaloai.app.R
import com.kkaloai.app.data.local.MealEntry
import com.kkaloai.app.util.MassFormatter
import kotlinx.coroutines.flow.collect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    onBack: () -> Unit,
    viewModel: FavoritesViewModel = hiltViewModel(),
    targetEpochDay: Long? = null,
    onSavedIds: (List<Int>) -> Unit = {}
) {
    val favorites by viewModel.favorites.collectAsState()
    val useImperial by viewModel.useImperial.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val targetDate = targetEpochDay?.let(java.time.LocalDate::ofEpochDay) ?: java.time.LocalDate.now()

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbar.showSnackbar(context.getString(message))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.fav_title), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.favorite_target_date,
                            targetDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", locale))),
                            style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (favorites.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.StarBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.fav_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(favorites) { meal ->
                    FavoriteItem(
                        meal = meal,
                        useImperial = useImperial,
                        enabled = !isSaving,
                        onRelog = {
                            viewModel.relogMeal(meal, targetEpochDay, onSavedIds)
                        },
                        onRemove = { viewModel.unfavorite(meal.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteItem(
    meal: MealEntry,
    useImperial: Boolean,
    onRelog: () -> Unit,
    onRemove: () -> Unit,
    enabled: Boolean = true
) {
    var showConfirmRemove by remember { mutableStateOf(false) }

    if (showConfirmRemove) {
        AlertDialog(
            onDismissRequest = { showConfirmRemove = false },
            title = { Text(stringResource(R.string.fav_remove_title)) },
            text = { Text(stringResource(R.string.fav_remove_confirm, meal.name)) },
            confirmButton = {
                TextButton(onClick = { showConfirmRemove = false; onRemove() }) {
                    Text(stringResource(R.string.fav_remove_confirm_btn), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRemove = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(meal.name, fontWeight = FontWeight.Bold)
                val p = MassFormatter.formatGrams(meal.proteins, useImperial)
                val c = MassFormatter.formatGrams(meal.carbs, useImperial)
                val f = MassFormatter.formatGrams(meal.fats, useImperial)
                Text(
                    "${meal.calories} kcal • P: $p • C: $c • F: $f",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { showConfirmRemove = true }, enabled = enabled) {
                Icon(Icons.Default.Star, contentDescription = stringResource(R.string.fav_remove_cd), tint = Color(0xFFFFC107))
            }
            FilledIconButton(onClick = onRelog, enabled = enabled) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.favorite_add_diary))
            }
        }
    }
}
