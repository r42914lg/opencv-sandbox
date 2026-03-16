package com.r42914lg.facer

import android.content.Context
import java.io.File

class MoondreamAnalyzer(private val context: Context) {

    companion object {
        init { System.loadLibrary("facer") } // same .so as face detector
    }

    private external fun initModel(modelPath: String): Boolean
    private external fun analyzeImage(
        yBytes: ByteArray,
        width: Int,
        height: Int,
        prompt: String
    ): String

    private var initialized = false

    fun init(): Boolean {
        val modelFile = File(getExternalFilesDir(), "moondream2.gguf")
        if (!modelFile.exists()) return false
        initialized = initModel(modelFile.absolutePath)
        return initialized
    }

    fun analyze(yBytes: ByteArray, width: Int, height: Int, prompt: String): String {
        if (!initialized) return ""
        return analyzeImage(yBytes, width, height, prompt)
    }

    private fun getExternalFilesDir(): File {
        return context.getExternalFilesDir(null)
            ?: context.filesDir
    }
}