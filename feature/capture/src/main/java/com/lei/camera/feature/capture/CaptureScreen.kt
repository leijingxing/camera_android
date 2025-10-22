package com.lei.camera.feature.capture

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lei.camera.core.camera.CameraPreview
import com.lei.camera.core.camera.analysis.FaceDetectionEvent
import com.lei.camera.core.camera.analysis.FaceDetectionResult
import com.lei.camera.core.camera.analysis.SmileAnalyzer
import com.lei.camera.core.camera.rememberCameraController
import com.lei.camera.core.ui.theme.CameraAndroidTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

private const val CAMERA_PERMISSION = Manifest.permission.CAMERA

data class FaceDetectionUiState(
    val faces: List<FaceUiModel>,
    val frameSize: Size?,
    val isFrontCamera: Boolean
) {
    companion object {
        val Empty = FaceDetectionUiState(emptyList(), null, false)
    }
}

data class FaceUiModel(
    val boundingBox: RectF,
    val smilingProbability: Float,
    val isSmiling: Boolean
)

private fun FaceDetectionEvent.toUiState(): FaceDetectionUiState =
    FaceDetectionUiState(
        faces = faces.map { it.toUiModel() },
        frameSize = frameSize,
        isFrontCamera = isFrontCamera
    )

private fun FaceDetectionResult.toUiModel(): FaceUiModel =
    FaceUiModel(
        boundingBox = boundingBox,
        smilingProbability = smilingProbability,
        isSmiling = isSmiling
    )

@Composable
fun CaptureRoute(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var cameraSelector by remember { mutableStateOf(CameraSelector.DEFAULT_BACK_CAMERA) }
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, CAMERA_PERMISSION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var faceUiState by remember { mutableStateOf(FaceDetectionUiState.Empty) }
    var lastSmileToastTimestamp by remember { mutableStateOf(0L) }
    var isCapturing by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasPermission = granted }
    )

    val pickMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val message = if (uri != null) "Image selected." else "No image selected."
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = ContextCompat.checkSelfPermission(context, CAMERA_PERMISSION) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
            try {
                if (!analysisExecutor.awaitTermination(500, TimeUnit.MILLISECONDS)) {
                    analysisExecutor.shutdownNow()
                }
            } catch (_: InterruptedException) {
                analysisExecutor.shutdownNow()
                Thread.currentThread().interrupt()
            }
        }
    }

    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

    if (hasPermission) {
        val controller = rememberCameraController(selector = cameraSelector)

        val capturePhoto: (Boolean) -> Unit = { triggeredBySmile ->
            if (isCapturing)
            isCapturing = true

            val outputOptions = createImageOutputOptions(context)
            controller.takePicture(
                outputOptions,
                analysisExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onError(exception: ImageCaptureException) {
                        mainExecutor.execute {
                            isCapturing = false
                            val reason = exception.message ?: "unknown"
                            Toast.makeText(
                                context,
                                "Capture failed: $reason",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        mainExecutor.execute {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                outputFileResults.savedUri?.let { uri ->
                                    val values = ContentValues().apply {
                                        put(MediaStore.Images.Media.IS_PENDING, 0)
                                    }
                                    context.contentResolver.update(uri, values, null, null)
                                }
                            }
                            isCapturing = false
                            val baseMessage = if (triggeredBySmile) {
                                "Smile shutter captured!"
                            } else {
                                "Photo saved."
                            }
                            val detail = outputFileResults.savedUri?.let { "\n$it" }.orEmpty()
                            Toast.makeText(
                                context,
                                baseMessage + detail,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }

        val triggerManualCapture: () -> Unit = { capturePhoto(false) }

        val triggerSmileCapture = {
            val now = SystemClock.elapsedRealtime()
            if (now - lastSmileToastTimestamp > 1_200L) {
                Toast.makeText(context, "Smile detected!", Toast.LENGTH_SHORT).show()
                lastSmileToastTimestamp = now
            }
            capturePhoto(true)
        }

        val smileAnalyzer = remember(cameraSelector) {
            SmileAnalyzer(
                resultExecutor = mainExecutor,
                isFrontCamera = { cameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA },
                onResults = { event -> faceUiState = event.toUiState() },
                onSmile = triggerSmileCapture
            )
        }

        DisposableEffect(controller, smileAnalyzer) {
            controller.setImageAnalysisAnalyzer(analysisExecutor, smileAnalyzer)
            onDispose {
                controller.clearImageAnalysisAnalyzer()
                smileAnalyzer.stop()
                faceUiState = FaceDetectionUiState.Empty
            }
        }

        CaptureScreen(
            controller = controller,
            detectionState = faceUiState,
            onManualCapture = triggerManualCapture,
            onToggleCamera = {
                cameraSelector = if (cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                faceUiState = FaceDetectionUiState.Empty
            },
            onOpenGallery = {
                pickMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onOpenSettings = {
                Toast.makeText(context, "TODO: open settings", Toast.LENGTH_SHORT).show()
            },
            smileEnabled = faceUiState.isFrontCamera,
            capturing = isCapturing,
            modifier = modifier
        )
    } else {
        faceUiState = FaceDetectionUiState.Empty
        PermissionRationale(
            onGrant = { permissionLauncher.launch(CAMERA_PERMISSION) },
            modifier = modifier
        )
    }
}

@Composable
private fun CaptureScreen(
    controller: LifecycleCameraController,
    detectionState: FaceDetectionUiState,
    onManualCapture: () -> Unit,
    onToggleCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
    smileEnabled: Boolean,
    capturing: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CameraPreview(
            controller = controller,
            modifier = Modifier.fillMaxSize()
        )

        FaceDetectionOverlay(
            state = detectionState,
            modifier = Modifier.fillMaxSize()
        )

        CaptureControlsOverlay(
            onCapture = onManualCapture,
            onToggleCamera = onToggleCamera,
            onOpenGallery = onOpenGallery,
            onOpenSettings = onOpenSettings,
            smileEnabled = smileEnabled,
            capturing = capturing,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun PermissionRationale(
    onGrant: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Camera permission is required for the viewfinder.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Button(
                modifier = Modifier.padding(top = 16.dp),
                onClick = onGrant
            ) {
                Text(text = "Grant camera permission")
            }
        }
    }
}

@Composable
private fun FaceDetectionOverlay(
    state: FaceDetectionUiState,
    modifier: Modifier = Modifier
) {
    val frameSize = state.frameSize ?: return
    if (state.faces.isEmpty()) return

    val transition = rememberInfiniteTransition(label = "smilePulse")
    val pulse by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 600,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "smilePulseValue"
    )
    val effectivePulse = if (state.faces.any { it.isSmiling }) pulse else 1f
    val frameStrokeColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
    val smileRingColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)

    Canvas(modifier = modifier) {
        val frameWidth = frameSize.width.toFloat()
        val frameHeight = frameSize.height.toFloat()
        val scale = max(size.width / frameWidth, size.height / frameHeight)
        val scaledWidth = frameWidth * scale
        val scaledHeight = frameHeight * scale
        val dx = (scaledWidth - size.width) / 2f
        val dy = (scaledHeight - size.height) / 2f

        state.faces.forEach { face ->
            val left = face.boundingBox.left * scale - dx
            val top = face.boundingBox.top * scale - dy
            val width = face.boundingBox.width() * scale
            val height = face.boundingBox.height() * scale
            if (width <= 0f || height <= 0f) return@forEach

            val clampedLeft = left.coerceIn(-width, size.width)
            val clampedTop = top.coerceIn(-height, size.height)
            val rectWidth = min(width, size.width - clampedLeft)
            val rectHeight = min(height, size.height - clampedTop)

            drawRoundRect(
                color = frameStrokeColor,
                topLeft = Offset(clampedLeft, clampedTop),
                size = ComposeSize(rectWidth, rectHeight),
                cornerRadius = CornerRadius(min(rectWidth, rectHeight) * 0.18f),
                style = Stroke(width = 4f)
            )

            if (face.isSmiling) {
                val centerX = clampedLeft + rectWidth / 2f
                val centerY = clampedTop + rectHeight / 2f
                val radius = max(rectWidth, rectHeight) / 2f * effectivePulse
                drawCircle(
                    color = smileRingColor,
                    radius = radius,
                    center = Offset(centerX, centerY),
                    style = Stroke(width = 6f)
                )
            }
        }
    }
}

@Composable
private fun CaptureControlsOverlay(
    onCapture: () -> Unit,
    onToggleCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
    smileEnabled: Boolean,
    capturing: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            if (smileEnabled) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                    tonalElevation = 2.dp
                ) {
                    Text(
                        text = "Smile shutter active",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (capturing) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 4.dp, top = 4.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                    tonalElevation = 2.dp
                ) {
                    Text(
                        text = "Saving...",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Camera settings",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenGallery) {
                Icon(
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = "Open gallery",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }

            ShutterButton(
                onClick = onCapture,
                enabled = !capturing
            )

            IconButton(onClick = onToggleCamera) {
                Icon(
                    imageVector = Icons.Filled.Cameraswitch,
                    contentDescription = "Toggle camera",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
private fun ShutterButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val containerColor = if (enabled) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.25f)
    }
    val coreColor = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
    }

    Box(
        modifier = modifier
            .size(84.dp)
            .clip(CircleShape)
            .background(containerColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(coreColor)
        )

        if (!enabled) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

@Preview
@Composable
private fun PermissionRationalePreview() {
    CameraAndroidTheme {
        PermissionRationale(onGrant = {})
    }
}

@Preview
@Composable
private fun CaptureControlsPreview() {
    CameraAndroidTheme {
        CaptureControlsOverlay(
            onCapture = {},
            onToggleCamera = {},
            onOpenGallery = {},
            onOpenSettings = {},
            smileEnabled = true,
            capturing = false,
            modifier = Modifier
                .size(width = 360.dp, height = 640.dp)
        )
    }
}

@Preview
@Composable
private fun FaceDetectionOverlayPreview() {
    CameraAndroidTheme {
        FaceDetectionOverlay(
            state = FaceDetectionUiState(
                faces = listOf(
                    FaceUiModel(
                        boundingBox = RectF(120f, 200f, 340f, 520f),
                        smilingProbability = 0.92f,
                        isSmiling = true
                    )
                ),
                frameSize = Size(480, 640),
                isFrontCamera = true
            ),
            modifier = Modifier
                .size(width = 360.dp, height = 640.dp)
        )
    }
}

private fun createImageOutputOptions(context: Context): ImageCapture.OutputFileOptions {
    val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    val contentValues = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_$name")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.MediaColumns.DATE_TAKEN, System.currentTimeMillis())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/CameraAndroid")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
    return ImageCapture.OutputFileOptions.Builder(
        context.contentResolver,
        collection,
        contentValues
    ).build()
}
