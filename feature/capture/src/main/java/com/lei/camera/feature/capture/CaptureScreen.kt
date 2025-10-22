package com.lei.camera.feature.capture

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.LifecycleCameraController
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lei.camera.core.camera.CameraPreview
import com.lei.camera.core.camera.rememberCameraController
import com.lei.camera.core.ui.theme.CameraAndroidTheme

private const val CAMERA_PERMISSION = Manifest.permission.CAMERA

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

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasPermission = granted }
    )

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

    if (hasPermission) {
        val controller = rememberCameraController(selector = cameraSelector)
        CaptureScreen(
            controller = controller,
            onCapture = {
                Toast.makeText(context, "TODO: 实现拍照与存储流程", Toast.LENGTH_SHORT).show()
            },
            onToggleCamera = {
                cameraSelector = if (cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
            },
            onOpenGallery = {
                Toast.makeText(context, "TODO: 打开媒体库模块", Toast.LENGTH_SHORT).show()
            },
            onOpenSettings = {
                Toast.makeText(context, "TODO: 打开相机设置模块", Toast.LENGTH_SHORT).show()
            },
            modifier = modifier
        )
    } else {
        PermissionRationale(
            onGrant = { permissionLauncher.launch(CAMERA_PERMISSION) },
            modifier = modifier
        )
    }
}

@Composable
private fun CaptureScreen(
    controller: LifecycleCameraController,
    onCapture: () -> Unit,
    onToggleCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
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

        CaptureControlsOverlay(
            onCapture = onCapture,
            onToggleCamera = onToggleCamera,
            onOpenGallery = onOpenGallery,
            onOpenSettings = onOpenSettings,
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
                text = "需要相机权限以启用取景器。",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Button(
                modifier = Modifier.padding(top = 16.dp),
                onClick = onGrant
            ) {
                Text(text = "授予相机权限")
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
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "相机设置",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenGallery) {
                Icon(
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = "打开媒体库",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }

            ShutterButton(onClick = onCapture)

            IconButton(onClick = onToggleCamera) {
                Icon(
                    imageVector = Icons.Filled.Cameraswitch,
                    contentDescription = "切换前后摄像头",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
private fun ShutterButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(84.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
            .clickable(onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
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
        Box(
            modifier = Modifier
                .size(width = 360.dp, height = 640.dp)
                .background(MaterialTheme.colorScheme.background)
        ) {
            CaptureControlsOverlay(
                onCapture = {},
                onToggleCamera = {},
                onOpenGallery = {},
                onOpenSettings = {}
            )
        }
    }
}
