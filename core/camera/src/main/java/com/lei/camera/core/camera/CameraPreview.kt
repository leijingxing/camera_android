package com.lei.camera.core.camera

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.CameraController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Remembers a [LifecycleCameraController] with the default back camera.
 */
@Composable
fun rememberCameraController(
    selector: CameraSelector = CameraSelector.DEFAULT_BACK_CAMERA,
    context: Context = LocalContext.current
): LifecycleCameraController {
    return remember(selector, context) {
        LifecycleCameraController(context).apply {
            cameraSelector = selector
            setEnabledUseCases(
                CameraController.IMAGE_CAPTURE or
                    CameraController.VIDEO_CAPTURE or
                    CameraController.IMAGE_ANALYSIS
            )
        }
    }
}

/**
 * Basic camera preview that binds the remembered [LifecycleCameraController] to the current lifecycle owner.
 */
@Composable
fun CameraPreview(
    controller: LifecycleCameraController,
    modifier: Modifier = Modifier,
    scaleType: PreviewView.ScaleType = PreviewView.ScaleType.FILL_CENTER
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(controller, lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose {
            controller.unbind()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            PreviewView(context).apply {
                this.controller = controller
                this.scaleType = scaleType
            }
        },
        update = { previewView ->
            if (previewView.controller !== controller) {
                previewView.controller = controller
            }
            previewView.scaleType = scaleType
        }
    )
}
