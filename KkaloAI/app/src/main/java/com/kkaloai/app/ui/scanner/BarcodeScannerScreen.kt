package com.kkaloai.app.ui.scanner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.kkaloai.app.R
import com.kkaloai.app.data.model.GeminiFoodResponse

@Composable
fun BarcodeScannerScreen(
    onResultFound: (GeminiFoodResponse) -> Unit,
    onBack: () -> Unit,
    viewModel: BarcodeScannerViewModel = hiltViewModel(),
    onManual: () -> Unit = {}
) {
    val context = LocalContext.current
    val scanState by viewModel.scanState.collectAsState()
    var attempt by remember { mutableStateOf(0) }
    var scanFailure by remember { mutableStateOf(false) }
    var scanInFlight by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) {
            scanFailure = false
            scanInFlight = true
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(
                    Barcode.FORMAT_EAN_13,
                    Barcode.FORMAT_EAN_8,
                    Barcode.FORMAT_UPC_A,
                    Barcode.FORMAT_UPC_E
                )
                .build()
            try { GmsBarcodeScanning.getClient(context, options).startScan()
                .addOnSuccessListener { barcode ->
                    scanInFlight = false
                    val raw = barcode.rawValue
                    if (raw.isNullOrBlank()) scanFailure = true else viewModel.onBarcodeScanned(raw)
                }
                .addOnFailureListener { scanInFlight = false; scanFailure = true }
                .addOnCanceledListener { scanInFlight = false; onBack() }
            } catch (_: Exception) { scanInFlight = false; scanFailure = true }
    }

    LaunchedEffect(scanState) {
        val s = scanState
        if (s is ScannerUiState.Success) {
            onResultFound(s.foodResponse)
            viewModel.resetState()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.scanner_barcode_note), style = MaterialTheme.typography.bodySmall)
        if (scanFailure) {
            Text(stringResource(R.string.ux_barcode_error), color = MaterialTheme.colorScheme.error)
            Button(onClick = { attempt++ }) { Text(stringResource(R.string.err_retry)) }
        } else when (val s = scanState) {
            is ScannerUiState.Loading -> CircularProgressIndicator()
            is ScannerUiState.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = stringResource(s.error.messageRes),
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(16.dp))
                    Row {
                        OutlinedButton(onClick = onBack) {
                            Text(stringResource(R.string.common_back))
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = { viewModel.retryLast() }) {
                            Text(stringResource(R.string.err_retry))
                        }
                    }
                }
            }
            else -> {
                Text(stringResource(R.string.scanner_barcode_scanning))
                if (scanInFlight) CircularProgressIndicator()
                else Button(onClick = { attempt++ }) { Text(stringResource(R.string.err_retry)) }
            }
        }
        OutlinedButton(onClick = onManual, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ux_manual)) }
        TextButton(onClick = onBack) { Text(stringResource(R.string.common_back)) }
        }
    }
}
