package com.r42914lg.facer

import android.content.Context
import java.io.File
import java.io.FileOutputStream

class FaceDetector(private val context: Context) {

    companion object {
        init { System.loadLibrary("facer") }
    }

    private external fun initClassifierFromPath(cascadePath: String): Boolean
    external fun detectFaces(yuvData: ByteArray, width: Int, height: Int): IntArray

    // CascadeClassifier needs a real file path — copy asset to cache dir
    fun init(): Boolean {
        val cascadeFile = File(context.cacheDir, "haarcascade_frontalface_default.xml")

        if (!cascadeFile.exists()) {
            context.assets.open("haarcascade_frontalface_default.xml").use { input ->
                FileOutputStream(cascadeFile).use { output ->
                    input.copyTo(output)
                }
            }
        }

        return initClassifierFromPath(cascadeFile.absolutePath)
    }

    // Parse flat int[] into list of Rects
    fun parseRects(raw: IntArray): List<android.graphics.Rect> {
        val rects = mutableListOf<android.graphics.Rect>()
        var i = 0
        while (i + 3 < raw.size) {
            rects.add(android.graphics.Rect(
                raw[i],                  // left
                raw[i + 1],              // top
                raw[i] + raw[i + 2],     // right  (x + w)
                raw[i + 1] + raw[i + 3]  // bottom (y + h)
            ))
            i += 4
        }
        return rects
    }
}