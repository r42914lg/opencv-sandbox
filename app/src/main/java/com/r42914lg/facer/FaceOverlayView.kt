package com.r42914lg.facer

import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp

@Composable
fun FaceOverlay(
    frameWidth: Int,
    frameHeight: Int,
    faceRects: List<Rect>,
    age: String,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = modifier) {
            val scaleX = size.width / frameWidth
            val scaleY = size.height / frameHeight

            for (rect in faceRects) {
                val left = rect.left * scaleX
                val top = rect.top * scaleY
                val width = (rect.right - rect.left) * scaleX
                val height = (rect.bottom - rect.top) * scaleY

                drawRect(
                    color = Color.Green,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    style = Stroke(width = 4f)
                )

                if (age.isNotEmpty()) {
                    val textLayoutResult = textMeasurer.measure(
                        text = age,
                        style = TextStyle(
                            color = Color.Green,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    drawText(
                        textLayoutResult = textLayoutResult,
                        topLeft = Offset(
                            x = left + (width - textLayoutResult.size.width) / 2f,
                            y = top + (height - textLayoutResult.size.height) / 2f
                        )
                    )
                }
            }
        }
    }
}