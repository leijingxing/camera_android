package com.lei.camera_android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.lei.camera.core.ui.theme.CameraAndroidTheme
import com.lei.camera.feature.capture.CaptureRoute

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CameraAndroidTheme {
                CaptureRoute(
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
