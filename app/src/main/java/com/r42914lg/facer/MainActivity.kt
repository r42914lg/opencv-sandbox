package com.r42914lg.facer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.r42914lg.facer.databinding.ActivityMainBinding
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var detector: FaceDetector
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var analyzer: MoondreamAnalyzer

    private var frameSkip = 0  // process every 3rd frame

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        detector = FaceDetector(this)
        if (!detector.init()) {
            Log.e("MainActivity", "Failed to load cascade classifier")
            return
        }

        cameraExecutor = Executors.newSingleThreadExecutor()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 100)
        }

        analyzer = MoondreamAnalyzer(this)
        if (!analyzer.init()) {
            // model not present — handle download flow later
            Log.w("Moondream", "Model not loaded")
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.surfaceProvider = binding.previewView.surfaceProvider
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
                this,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageAnalysis
            )

        }, ContextCompat.getMainExecutor(this))
    }

    private fun processFrame(imageProxy: ImageProxy) {
        // Skip frames to reduce CPU load
        if (frameSkip++ % 3 != 0) {
            imageProxy.close()
            return
        }

        val width  = imageProxy.width
        val height = imageProxy.height

        // Extract Y-plane (grayscale) bytes
        val yBuffer: ByteBuffer = imageProxy.planes[0].buffer
        val yBytes = ByteArray(yBuffer.remaining())
        yBuffer.get(yBytes)

        imageProxy.close()

        val rotation = imageProxy.imageInfo.rotationDegrees
        val (rotatedBytes, rotatedWidth, rotatedHeight) = detector.rotateBitmap(yBytes, width, height, rotation)

        val raw = detector.detectFaces(rotatedBytes, rotatedWidth, rotatedHeight, rotation)
        val rects = detector.parseRects(raw, width, height, rotation)

        // Update overlay on main thread
        runOnUiThread {
            binding.overlayView.updateFaces(rects, width, height)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}