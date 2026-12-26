package com.kkaloai.app.ui.scanner

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.kkaloai.app.R
import com.kkaloai.app.data.model.GeminiFoodResponse

/** Uses the device's speech recognizer activity; this route never requests camera access. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceEntryScreen(
    onResultFound: (GeminiFoodResponse) -> Unit,
    onBack: () -> Unit,
    onManual: () -> Unit,
    viewModel: ScannerViewModel = hiltViewModel()
) {
    var transcript by rememberSaveable { mutableStateOf("") }
    var recognitionFailed by rememberSaveable { mutableStateOf(false) }
    val state by viewModel.uiState.collectAsState()
    val loading = state is ScannerUiState.Loading
    val prompt = stringResource(R.string.scan_voice_prompt)
    val recognizer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
            recognitionFailed = text.isNullOrBlank()
            if (!text.isNullOrBlank()) transcript = text.take(4_000)
        }
    }
    LaunchedEffect(state) {
        (state as? ScannerUiState.Success)?.let {
            onResultFound(it.foodResponse)
            viewModel.clearInput()
        }
    }
    DisposableEffect(viewModel) { onDispose { viewModel.clearInput() } }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.scanner_voice_title)) }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
            }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.ux_voice_note), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = transcript, onValueChange = { transcript = it.take(4_000); recognitionFailed = false },
                label = { Text(stringResource(R.string.ux_spoken_hint)) },
                enabled = !loading, minLines = 3, modifier = Modifier.fillMaxWidth()
            )
            if (recognitionFailed) Text(stringResource(R.string.ux_voice_fail), color = MaterialTheme.colorScheme.error)
            (state as? ScannerUiState.Error)?.let { Text(stringResource(it.error.messageRes), color = MaterialTheme.colorScheme.error) }
            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.ux_analyzing))
            }
            OutlinedButton(enabled = !loading, modifier = Modifier.fillMaxWidth(), onClick = {
                recognitionFailed = false
                runCatching {
                    recognizer.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
                    })
                }.onFailure { recognitionFailed = true }
            }) {
                Icon(Icons.Default.Mic, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ux_listen))
            }
            Button(enabled = transcript.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth(),
                onClick = { viewModel.onVoiceInput(transcript) }) {
                Text(stringResource(if (state is ScannerUiState.Error) R.string.err_retry else R.string.ux_analyze))
            }
            TextButton(enabled = transcript.isNotEmpty() || loading, onClick = {
                viewModel.clearInput(); transcript = ""; recognitionFailed = false
            }) { Text(stringResource(R.string.scanner_clear)) }
            OutlinedButton(onClick = { viewModel.clearInput(); onManual() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ux_manual))
            }
        }
    }
}
