package com.r42914lg.facer

import android.graphics.Rect
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.collections.listOf

@Composable
fun CameraPreview(
    cameraExecutor: ExecutorService,
    detector: FaceDetector,
    analyzer: NcnnAnalyzer,
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    val inferenceExecutor = remember { Executors.newSingleThreadExecutor() }
    val inferenceRunning = remember { AtomicBoolean(false) }
    var frameSkip = 0

    var rectangleData: Triple<Int, Int, List<Rect>> by remember {
        mutableStateOf(Triple(0,0, listOf()))
    }
    var age: String by remember { mutableStateOf("") }

    fun processFrame(imageProxy: ImageProxy) {
        if (frameSkip++ % 3 != 0) {
            imageProxy.close()
            return
        }

        val width  = imageProxy.width
        val height = imageProxy.height

        val yBuffer: ByteBuffer = imageProxy.planes[0].buffer
        val yBytes = ByteArray(yBuffer.remaining())
        yBuffer.get(yBytes)

        imageProxy.close()

        val rotation = imageProxy.imageInfo.rotationDegrees
        val (rotatedBytes, rotatedWidth, rotatedHeight) = detector.rotateBitmap(yBytes, width, height, rotation)

        val raw = detector.detectFaces(rotatedBytes, rotatedWidth, rotatedHeight, rotation)
        val rects = detector.parseRects(raw, width, height, rotation)

        rectangleData = Triple(width, height, rects)

        if (rects.isNotEmpty()) {
            if (inferenceRunning.compareAndSet(false, true)) {
                inferenceExecutor.execute {
                    try {
                        val result = analyzer.analyze(
                            rotatedBytes,
                            rotatedWidth,
                            rotatedHeight,
                        )
                        age = result
                    } catch (e: Exception) {
                        e.printStackTrace()
                    } finally {
                        inferenceRunning.set(false)
                    }
                }
            }
        }
    }

    Box {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).also { previewView ->
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()

                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { analysis ->
                                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                    processFrame(imageProxy)
                                }
                            }

                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_FRONT_CAMERA,
                            preview,
                            imageAnalysis
                        )
                    }, ContextCompat.getMainExecutor(ctx))
                }
            }
        )
        FaceOverlay(
            rectangleData.first,
            rectangleData.second,
            rectangleData.third,
            age,
            modifier = Modifier.fillMaxSize(),
        )
    }
}