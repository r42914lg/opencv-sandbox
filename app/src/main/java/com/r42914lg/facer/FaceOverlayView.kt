package com.r42914lg.facer

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

class FaceOverlayView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint().apply {
        color = Color.GREEN
        style = Paint.Style.STROKE
        strokeWidth = 4f
        isAntiAlias = true
    }

    private var faceRects: List<Rect> = emptyList()
    private var scaleX = 1f
    private var scaleY = 1f

    fun updateFaces(rects: List<Rect>, frameWidth: Int, frameHeight: Int) {
        // Scale detection coords to view size
        scaleX = width.toFloat()  / frameWidth
        scaleY = height.toFloat() / frameHeight
        faceRects = rects
        invalidate()  // trigger redraw
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (rect in faceRects) {
            canvas.drawRect(
                rect.left   * scaleX,
                rect.top    * scaleY,
                rect.right  * scaleX,
                rect.bottom * scaleY,
                paint
            )
        }
    }
}