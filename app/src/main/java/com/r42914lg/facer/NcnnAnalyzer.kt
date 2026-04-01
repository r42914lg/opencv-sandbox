package com.r42914lg.facer

import android.content.Context
import java.io.File
import java.io.FileOutputStream

class NcnnAnalyzer(private val context: Context) {

    private external fun initModels(
        ageGenderParam: String,
        ageGenderBin: String,
    ): Boolean

    private external fun analyzeImage(
        yBytes: ByteArray,
        width: Int,
        height: Int
    ): String

    private var initialized = false

    fun init(): Boolean {
        val modelsDir = File(context.cacheDir, "ncnn_models").also { it.mkdirs() }

        val files = listOf(
            "age_gender.param",
            "age_gender.bin",
        )

        for (name in files) {
            val dest = File(modelsDir, name)
            if (!dest.exists()) {
                context.assets.open("models/$name").use { input ->
                    FileOutputStream(dest).use { input.copyTo(it) }
                }
            }
        }

        initialized = initModels(
            File(modelsDir, "age_gender.param").absolutePath,
            File(modelsDir, "age_gender.bin").absolutePath,
        )
        return initialized
    }

    fun analyze(yBytes: ByteArray, width: Int, height: Int): String {
        if (!initialized) return ""
        return analyzeImage(yBytes, width, height)
    }

    companion object {
        init { System.loadLibrary("facer") }
    }
}