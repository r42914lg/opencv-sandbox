package com.r42914lg.facer

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private lateinit var detector: FaceDetector
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var analyzer: NcnnAnalyzer


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        detector = FaceDetector(this)
        if (!detector.init()) {
            Log.e("MainActivity", "Failed to load cascade classifier")
            return
        }

        cameraExecutor = Executors.newSingleThreadExecutor()
        analyzer = NcnnAnalyzer(this)
        analyzer.init()

        setContent {
            Box {
                CameraScreen(cameraExecutor, detector, analyzer)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}