package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner

class CameraCaptureHandle {
    internal var imageCapture: ImageCapture? = null

    fun captureSingleFrame(
        executor: java.util.concurrent.Executor,
        onCaptured: (Bitmap) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture
        if (capture == null) {
            onError("Rear camera is not active yet.")
            return
        }
        capture.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val rotation = image.imageInfo.rotationDegrees
                        val rawBitmap = image.toBitmap()
                        val rotated = if (rotation != 0) {
                            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                            Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                        } else {
                            rawBitmap
                        }
                        onCaptured(rotated)
                    } catch (e: Exception) {
                        onError("Could not process camera frame: ${e.localizedMessage}")
                    } finally {
                        image.close()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    onError("Camera capture failed: ${exception.localizedMessage}")
                }
            }
        )
    }
}

/**
 * Live rear-facing CameraX preview with on-demand single-frame capture support.
 * Never fabricates video when camera is paused, unavailable, or permission is denied.
 */
@Composable
fun RearCameraPreview(
    isActive: Boolean,
    isPaused: Boolean,
    captureHandle: CameraCaptureHandle,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraError by remember { mutableStateOf<String?>(null) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(isActive, isPaused, lifecycleOwner) {
        var providerRef: ProcessCameraProvider? = null
        val mainExecutor = ContextCompat.getMainExecutor(context)

        if (!isActive || isPaused) {
            captureHandle.imageCapture = null
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                runCatching { future.get().unbindAll() }
            }, mainExecutor)
        } else {
            cameraError = null
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    providerRef = provider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    provider.unbindAll()
                    if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture
                        )
                        captureHandle.imageCapture = imageCapture
                    } else if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_FRONT_CAMERA,
                            preview,
                            imageCapture
                        )
                        captureHandle.imageCapture = imageCapture
                        cameraError = null
                    } else {
                        cameraError = "No rear camera hardware detected on this device."
                        captureHandle.imageCapture = null
                    }
                } catch (e: Exception) {
                    Log.e("RearCameraPreview", "CameraX bind error", e)
                    cameraError = "Camera unavailable: ${e.localizedMessage ?: "hardware busy"}"
                    captureHandle.imageCapture = null
                }
            }, mainExecutor)
        }

        onDispose {
            captureHandle.imageCapture = null
            runCatching { providerRef?.unbindAll() }
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .testTag("rear_camera_preview"),
        contentAlignment = Alignment.Center
    ) {
        if (isActive && !isPaused && cameraError == null) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = cameraError ?: if (isPaused) "Camera Paused" else "Camera Stopped",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}
