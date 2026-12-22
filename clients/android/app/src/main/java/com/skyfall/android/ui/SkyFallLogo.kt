package com.skyfall.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import com.skyfall.android.theme.SkyFallBlue
import com.skyfall.android.theme.SkyFallCyan

@Composable
fun SkyFallLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val outer = Path().apply {
            moveTo(w * 0.12f, h * 0.22f)
            lineTo(w * 0.50f, h * 0.84f)
            lineTo(w * 0.88f, h * 0.22f)
            lineTo(w * 0.70f, h * 0.22f)
            lineTo(w * 0.50f, h * 0.55f)
            lineTo(w * 0.30f, h * 0.22f)
            close()
        }
        drawPath(path = outer, color = SkyFallBlue)

        val inner = Path().apply {
            moveTo(w * 0.34f, h * 0.18f)
            lineTo(w * 0.50f, h * 0.43f)
            lineTo(w * 0.66f, h * 0.18f)
            lineTo(w * 0.55f, h * 0.18f)
            lineTo(w * 0.50f, h * 0.27f)
            lineTo(w * 0.45f, h * 0.18f)
            close()
        }
        drawPath(path = inner, color = SkyFallCyan)
    }
}
