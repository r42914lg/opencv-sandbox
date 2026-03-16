package com.r42914lg.facer

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import androidx.core.graphics.createBitmap

class FaceDetector(private val context: Context) {

    companion object {
        init { System.loadLibrary("facer") }
    }

    private external fun initClassifierFromPath(cascadePath: String): Boolean
    external fun detectFaces(yuvData: ByteArray, width: Int, height: Int, rotation: Int): IntArray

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

    fun parseRects(
        raw: IntArray,
        origWidth: Int,
        origHeight: Int,
        degrees: Int
    ): List<android.graphics.Rect> {
        val rects = mutableListOf<android.graphics.Rect>()
        var i = 0
        while (i + 3 < raw.size) {
            val rx = raw[i];   val ry = raw[i + 1]
            val rw = raw[i + 2]; val rh = raw[i + 3]
            i += 4

            val (left, top, right, bottom) = when (degrees) {
                90  -> listOf(ry, origHeight - rx - rw, ry + rh, origHeight - rx)
                180 -> listOf(origWidth - rx - rw, origHeight - ry - rh, origWidth - rx, origHeight - ry)
                270 -> listOf(origWidth - ry - rh, rx, origWidth - ry, rx + rw)
                else -> listOf(rx, ry, rx + rw, ry + rh)
            }

            // Mirror X for front camera
            val mirroredLeft  = origWidth - right
            val mirroredRight = origWidth - left

            rects.add(android.graphics.Rect(mirroredLeft, top, mirroredRight, bottom))
        }
        return rects
    }

    fun rotateBitmap(src: ByteArray, width: Int, height: Int, degrees: Int): Triple<ByteArray, Int, Int> {
        if (degrees == 0) return Triple(src, width, height)

        val mat = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }

        val bmp = createBitmap(width, height, Bitmap.Config.ALPHA_8).also {
            val buf = ByteBuffer.wrap(src)
            it.copyPixelsFromBuffer(buf)
        }

        val rotated = Bitmap.createBitmap(bmp, 0, 0, width, height, mat, false)
        bmp.recycle()

        val outBytes = ByteArray(rotated.byteCount)
        rotated.copyPixelsToBuffer(ByteBuffer.wrap(outBytes))
        rotated.recycle()

        val newWidth  = if (degrees % 180 != 0) height else width
        val newHeight = if (degrees % 180 != 0) width  else height

        return Triple(outBytes, newWidth, newHeight)
    }
}