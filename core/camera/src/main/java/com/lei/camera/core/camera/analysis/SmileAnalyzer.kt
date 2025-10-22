package com.lei.camera.core.camera.analysis

import android.graphics.RectF
import android.os.SystemClock
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

data class FaceDetectionResult(
    val boundingBox: RectF,
    val smilingProbability: Float,
    val isSmiling: Boolean
)

data class FaceDetectionEvent(
    val faces: List<FaceDetectionResult>,
    val frameSize: Size,
    val isFrontCamera: Boolean
)

class SmileAnalyzer(
    private val resultExecutor: Executor,
    private val isFrontCamera: () -> Boolean,
    private val onResults: (FaceDetectionEvent) -> Unit,
    private val onSmile: () -> Unit,
    private val smileProbabilityThreshold: Float = 0.8f,
    private val consecutiveFrameThreshold: Int = 3,
    private val smileCooldownMillis: Long = 2_000L
) : ImageAnalysis.Analyzer {

    private val detector: FaceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
    )
    private val processing = AtomicBoolean(false)
    private var smileFrameCounter = 0
    private var lastSmileTimestamp = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (!processing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            processing.set(false)
            imageProxy.close()
            return
        }

        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)
        val (frameWidth, frameHeight) = frameDimensions(imageProxy, rotationDegrees)

        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val frontCamera = isFrontCamera()
                val preparedFaces = faces.map { face ->
                    val boundingBox = adjustBoundingBox(
                        face = face,
                        frameWidth = frameWidth,
                        frameHeight = frameHeight,
                        mirror = frontCamera
                    )
                    val probability = face.smilingProbability ?: -1f
                    FaceDetectionResult(
                        boundingBox = boundingBox,
                        smilingProbability = probability,
                        isSmiling = probability >= smileProbabilityThreshold
                    )
                }

                resultExecutor.execute {
                    onResults(
                        FaceDetectionEvent(
                            faces = preparedFaces,
                            frameSize = Size(frameWidth, frameHeight),
                            isFrontCamera = frontCamera
                        )
                    )
                }

                evaluateSmileTrigger(preparedFaces, frontCamera)
            }
            .addOnFailureListener {
                resultExecutor.execute {
                    onResults(
                        FaceDetectionEvent(
                            faces = emptyList(),
                            frameSize = Size(frameWidth, frameHeight),
                            isFrontCamera = isFrontCamera()
                        )
                    )
                }
            }
            .addOnCompleteListener {
                processing.set(false)
                imageProxy.close()
            }
    }

    fun stop() {
        detector.close()
        processing.set(false)
    }

    private fun evaluateSmileTrigger(
        faces: List<FaceDetectionResult>,
        isFrontCamera: Boolean
    ) {
        if (!isFrontCamera) {
            smileFrameCounter = 0
            return
        }

        val hasSmilingFace = faces.any { it.smilingProbability >= smileProbabilityThreshold }
        if (hasSmilingFace) {
            smileFrameCounter++
            val now = SystemClock.elapsedRealtime()
            if (smileFrameCounter >= consecutiveFrameThreshold && now - lastSmileTimestamp >= smileCooldownMillis) {
                lastSmileTimestamp = now
                smileFrameCounter = 0
                resultExecutor.execute { onSmile() }
            }
        } else {
            smileFrameCounter = 0
        }
    }

    private fun adjustBoundingBox(
        face: Face,
        frameWidth: Int,
        frameHeight: Int,
        mirror: Boolean
    ): RectF {
        val rect = RectF(face.boundingBox)
        if (mirror) {
            val mirroredLeft = frameWidth - rect.right
            val mirroredRight = frameWidth - rect.left
            rect.left = mirroredLeft
            rect.right = mirroredRight
        }
        rect.left = rect.left.coerceIn(0f, frameWidth.toFloat())
        rect.top = rect.top.coerceIn(0f, frameHeight.toFloat())
        rect.right = rect.right.coerceIn(0f, frameWidth.toFloat())
        rect.bottom = rect.bottom.coerceIn(0f, frameHeight.toFloat())
        return rect
    }

    private fun frameDimensions(imageProxy: ImageProxy, rotation: Int): Pair<Int, Int> {
        return if (rotation == 0 || rotation == 180) {
            imageProxy.width to imageProxy.height
        } else {
            imageProxy.height to imageProxy.width
        }
    }
}
