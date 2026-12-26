package com.kkaloai.app.ui.scanner

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kkaloai.app.R

@Composable
fun ScannerScreen(
    viewModel: ScannerViewModel = hiltViewModel(),
    onResultFound: (com.kkaloai.app.data.model.GeminiFoodResponse) -> Unit,
    onManual: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()
    val userHint by viewModel.userHint.collectAsState()
    var cameraFailed by remember { mutableStateOf(false) }
    var captureFailed by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.CAMERA
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasCameraPermission = granted }
    )

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(android.Manifest.permission.CAMERA)
        }
    }

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(LifecycleCameraController.IMAGE_CAPTURE)
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        }
    }

    DisposableEffect(hasCameraPermission, controller, lifecycleOwner) {
        if (hasCameraPermission) {
            runCatching { controller.bindToLifecycle(lifecycleOwner) }
                .onSuccess { cameraFailed = false }.onFailure { cameraFailed = true }
        } else {
            controller.unbind()
        }
        onDispose { controller.unbind() }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(viewModel) { onDispose { viewModel.clearInput() } }

    val voiceEmptyMsg = stringResource(R.string.scan_voice_empty)
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.takeIf { it.isNotBlank() }
            if (spoken == null) {
                Toast.makeText(context, voiceEmptyMsg, Toast.LENGTH_SHORT).show()
                return@rememberLauncherForActivityResult
            }
            viewModel.onVoiceInput(spoken)
        }
    }

    val mode by viewModel.mode.collectAsState()

    LaunchedEffect(uiState) {
        if (uiState is ScannerUiState.Success) {
            onResultFound((uiState as ScannerUiState.Success).foodResponse)
            viewModel.resetState()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (hasCameraPermission && !cameraFailed) {
            AndroidView(
                factory = {
                    PreviewView(it).apply {
                        this.controller = controller
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val ctx = LocalContext.current
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(if (cameraFailed) R.string.ux_capture_error else R.string.scan_permission_required), color = Color.White)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", ctx.packageName, null)
                        }
                        ctx.startActivity(intent)
                    }) {
                        Text(stringResource(R.string.scan_open_settings))
                    }
                    OutlinedButton(onClick = onManual) { Text(stringResource(R.string.ux_manual), color = Color.White) }
                    TextButton(onClick = {
                        runCatching { voiceLauncher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        }) }.onFailure { Toast.makeText(context, R.string.ux_voice_fail, Toast.LENGTH_SHORT).show() }
                    }) { Text(stringResource(R.string.ux_continue_voice), color = Color.White) }
                    Text(stringResource(R.string.ux_voice_note), color = Color.White, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        ScannerModeBar(
            current = mode,
            onSelect = { viewModel.setMode(it) },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        if (hasCameraPermission && !cameraFailed) ScannerHud(
            isLoading = uiState is ScannerUiState.Loading || isCapturing,
            userHint = userHint ?: "",
            onHintChange = { viewModel.updateUserHint(it) },
            onCaptureClick = {
                isCapturing = true
                capturePhoto(controller, context,
                    onError = { isCapturing = false; captureFailed = true },
                    onBitmapCaptured = { bitmap -> isCapturing = false; viewModel.onImageCaptured(bitmap) })
            },
            onVoiceClick = {
                val voicePrompt = context.getString(R.string.scan_voice_prompt)
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_PROMPT, voicePrompt)
                }
                val launched = runCatching { voiceLauncher.launch(intent) }
                if (launched.isFailure) {
                    Toast.makeText(context, R.string.scan_voice_unavailable, Toast.LENGTH_SHORT).show()
                }
            },
            onManual = onManual
        )

        if (captureFailed) AlertDialog(
            onDismissRequest = { captureFailed = false },
            title = { Text(stringResource(R.string.err_title)) },
            text = { Text(stringResource(R.string.ux_capture_error)) },
            confirmButton = { TextButton(onClick = { captureFailed = false; onManual() }) { Text(stringResource(R.string.ux_manual)) } },
            dismissButton = { TextButton(onClick = { captureFailed = false }) { Text(stringResource(R.string.err_retry)) } }
        )

        when (val s = uiState) {
            is ScannerUiState.Error -> ErrorDialog(
                error = s.error,
                onRetry = { viewModel.retryLast() },
                onDismiss = { viewModel.resetState() },
                onManual = onManual
            )
            is ScannerUiState.RecipeSuccess -> RecipeResultSheet(
                response = s.response,
                onSave = {
                    onResultFound(s.response.toFoodResponse())
                    viewModel.resetState()
                },
                onDismiss = { viewModel.resetState() }
            )
            is ScannerUiState.MenuSuccess -> MenuResultSheet(
                response = s.response,
                onDismiss = { viewModel.resetState() }
            )
            is ScannerUiState.FridgeSuccess -> FridgeResultSheet(
                response = s.response,
                onDismiss = { viewModel.resetState() }
            )
            else -> Unit
        }
    }
}

@Composable
private fun ScannerModeBar(
    current: ScannerMode,
    onSelect: (ScannerMode) -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.layout.Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 8.dp)
            .background(
                Color.Black.copy(alpha = 0.45f),
                androidx.compose.foundation.shape.RoundedCornerShape(50)
            )
            .horizontalScroll(rememberScrollState())
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ScannerMode.values().forEach { m ->
            val selected = m == current
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                color = if (selected) Color(0xFFD4AF37) else Color.Transparent,
                modifier = Modifier
                    .padding(2.dp)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(m) })
            ) {
                Text(
                    text = stringResource(when (m) {
                        ScannerMode.FOOD -> R.string.scanner_mode_food
                        ScannerMode.RECIPE -> R.string.scanner_mode_recipe
                        ScannerMode.MENU -> R.string.scanner_mode_menu
                        ScannerMode.FRIDGE -> R.string.scanner_mode_fridge
                    }),
                    color = if (selected) Color.Black else Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun RecipeResultSheet(
    response: com.kkaloai.app.data.model.RecipeScanResponse,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(response.recipeName) },
        text = {
            androidx.compose.foundation.layout.Column {
                Text(stringResource(R.string.scanner_recipe_total, response.servings, response.totalCalories))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.scanner_recipe_serving, response.perServing.calories, response.perServing.proteins.toInt(), response.perServing.carbs.toInt(), response.perServing.fats.toInt()))
                Spacer(Modifier.height(8.dp))
                Text(response.summary, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onSave) { Text(stringResource(R.string.scanner_review_serving)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.ux_close)) }
        }
    )
}


private fun com.kkaloai.app.data.model.RecipeScanResponse.toFoodResponse(): com.kkaloai.app.data.model.GeminiFoodResponse {
    val serving = perServing.copy(name = recipeName.ifBlank { perServing.name })
    return com.kkaloai.app.data.model.GeminiFoodResponse(
        items = listOf(serving),
        totalCalories = serving.calories,
        summary = summary
    )
}
@Composable
private fun MenuResultSheet(
    response: com.kkaloai.app.data.model.MenuScanResponse,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.scanner_menu_title, response.items.size)) },
        text = {
            LazyColumn {
                items(response.items) { item ->
                    val color = when {
                        item.healthScore >= 8 -> Color(0xFF2ECC71)
                        item.healthScore >= 5 -> Color(0xFFF1C40F)
                        else -> Color(0xFFE74C3C)
                    }
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier.size(10.dp).background(color, androidx.compose.foundation.shape.RoundedCornerShape(50))
                        )
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.bodyMedium)
                            Text(stringResource(R.string.scanner_menu_score, item.estimatedCalories, item.healthScore), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.ux_close)) }
        }
    )
}

@Composable
private fun FridgeResultSheet(
    response: com.kkaloai.app.data.model.FridgeScanResponse,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.scanner_fridge_title, response.suggestions.size)) },
        text = {
            LazyColumn {
                items(response.suggestions) { s ->
                    androidx.compose.foundation.layout.Column(Modifier.padding(vertical = 6.dp)) {
                        Text(s.name, style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.scanner_fridge_item, s.estimatedKcalPerServing, s.whyGoodForUser), style = MaterialTheme.typography.labelSmall)
                        if (s.ingredientsMissing.isNotEmpty()) {
                            Text(stringResource(R.string.scanner_missing, s.ingredientsMissing.joinToString()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.ux_close)) }
        }
    )
}

@Composable
fun ScannerHud(
    isLoading: Boolean,
    userHint: String,
    onHintChange: (String) -> Unit,
    onCaptureClick: () -> Unit,
    onVoiceClick: () -> Unit = {},
    onManual: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        if (!isLoading) {
            Text(stringResource(R.string.ux_scan_note), color = Color.White, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.background(Color.Black.copy(alpha = .6f)).padding(8.dp))
            Text(stringResource(R.string.ux_voice_note), color = Color.White, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.background(Color.Black.copy(alpha = .6f)).padding(8.dp))
            TextField(
                value = userHint,
                onValueChange = onHintChange,
                placeholder = { Text(stringResource(R.string.scan_hint_placeholder), color = MaterialTheme.colorScheme.onSurfaceVariant) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                shape = MaterialTheme.shapes.medium
            )
        }
        TextButton(onClick = onManual) { Text(stringResource(R.string.ux_manual), color = Color.White) }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(bottom = 20.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    IconButton(
                        onClick = onVoiceClick,
                        modifier = Modifier
                            .size(56.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = stringResource(R.string.scan_voice_cd),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(
                        onClick = onCaptureClick,
                        modifier = Modifier
                            .size(80.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoCamera,
                            contentDescription = stringResource(R.string.scan_capture_cd),
                            tint = Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ErrorDialog(
    error: com.kkaloai.app.util.ScannerError,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onManual: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.err_title)) },
        text = { Text(stringResource(error.messageRes)) },
        confirmButton = {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.err_retry))
            }
        },
        dismissButton = {
            Column {
                TextButton(onClick = onManual) { Text(stringResource(R.string.ux_manual)) }
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.err_dismiss))
            }
            }
        }
    )
}

private fun capturePhoto(
    controller: LifecycleCameraController,
    context: android.content.Context,
    onError: () -> Unit,
    onBitmapCaptured: (Bitmap) -> Unit
) {
    val mainExecutor = ContextCompat.getMainExecutor(context)
    try { controller.takePicture(
        mainExecutor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    val bitmap = image.toBitmap()
                    val rotatedBitmap = rotateBitmap(bitmap, image.imageInfo.rotationDegrees)
                    onBitmapCaptured(rotatedBitmap)
                } catch (_: Exception) { onError() }
                finally { image.close() }
            }

            override fun onError(exception: ImageCaptureException) {
                onError()
            }
        }
    ) } catch (_: Exception) { onError() }
}

private fun rotateBitmap(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
