// Samsung Now Brief silky pastel atmosphere (mint-cyan -> sky periwinkle -> soft lavender-blush).
package com.kakao.taxi.oneui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import java.util.Calendar

@Composable
fun OneUiBriefAtmosphere(
    modifier: Modifier = Modifier,
    hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    content: @Composable () -> Unit,
) {
    val c = OneUi.colors
    val hour = hourOfDay

    val base = if (c.isDark) OneUiGray.G100 else Color(0xFFEEF1F7)
    val (topLeft, midRight, bottomCenter, bottomRight) = if (c.isDark) {
        when {
            hour in 5..11 -> QuadColor(Color(0xFF0E232E), Color(0xFF142142), Color(0xFF1F162D), Color(0xFF111C33))
            hour in 12..17 -> QuadColor(Color(0xFF0C2033), Color(0xFF132447), Color(0xFF1A1630), Color(0xFF0D222B))
            else -> QuadColor(Color(0xFF191529), Color(0xFF0E1B36), Color(0xFF211428), Color(0xFF0A1926))
        }
    } else {
        when {
            // Exact Samsung Now Brief pastel glow: soft mint-green + airy sky blue + pale warm yellow
            hour in 5..11 -> QuadColor(Color(0xFFD5F2E6), Color(0xFFC8E2FA), Color(0xFFF3F2D4), Color(0xFFDCF2E8))
            hour in 12..17 -> QuadColor(Color(0xFFD2EFE6), Color(0xFFC8E3F9), Color(0xFFF1F1D6), Color(0xFFD7F0E3))
            else -> QuadColor(Color(0xFFE5DFF2), Color(0xFFCCD8F6), Color(0xFFF0E1E5), Color(0xFFE4E6F5))
        }
    }

    Box(modifier.fillMaxSize().background(base)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val rLarge = maxOf(w, h) * 0.72f
            val rMed = maxOf(w, h) * 0.62f
            drawCircle(
                brush = Brush.radialGradient(listOf(topLeft, topLeft.copy(alpha = 0f)), Offset(w * 0.12f, h * 0.12f), rLarge),
                radius = rLarge,
                center = Offset(w * 0.12f, h * 0.12f),
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(midRight, midRight.copy(alpha = 0f)), Offset(w * 0.92f, h * 0.24f), rLarge),
                radius = rLarge,
                center = Offset(w * 0.92f, h * 0.24f),
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(bottomCenter, bottomCenter.copy(alpha = 0f)), Offset(w * 0.22f, h * 0.86f), rMed),
                radius = rMed,
                center = Offset(w * 0.22f, h * 0.86f),
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(bottomRight, bottomRight.copy(alpha = 0f)), Offset(w * 0.85f, h * 0.82f), rMed),
                radius = rMed,
                center = Offset(w * 0.85f, h * 0.82f),
            )
        }
        content()
    }
}

private data class QuadColor(val a: Color, val b: Color, val c: Color, val d: Color)
