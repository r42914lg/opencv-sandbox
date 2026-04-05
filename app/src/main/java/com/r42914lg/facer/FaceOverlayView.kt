package com.r42914lg.facer

import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable
fun FaceOverlay(
    frameWidth: Int,
    frameHeight: Int,
    faceRects: List<Rect>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val scaleX = size.width / frameWidth
        val scaleY = size.height / frameHeight

        for (rect in faceRects) {
            drawRect(
                color = Color.Green,
                topLeft = Offset(rect.left * scaleX, rect.top * scaleY),
                size = Size(
                    width = (rect.right - rect.left) * scaleX,
                    height = (rect.bottom - rect.top) * scaleY
                ),
                style = Stroke(width = 4f)
            )
        }
    }
}