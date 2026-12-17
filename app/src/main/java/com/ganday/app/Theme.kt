package com.ganday.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

object GanDayColors {
    val BaseDark = Color(0xFF0C1020)
    val BaseLight = Color(0xFFE8ECF7)
    val Violet = Color(0xFF7C5CFF)
    val Cyan = Color(0xFF38BDF8)
    val Magenta = Color(0xFFE879F9)
    val Amber = Color(0xFFFBBF24)
    val Accent = Color(0xFF8BE9FD)
}

fun ganDayColorScheme(dark: Boolean): ColorScheme =
    if (dark) {
        darkColorScheme(
            primary = Color(0xFF8BE9FD),
            onPrimary = Color(0xFF0C1020),
            surface = Color(0xFF141A2E),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF1B2340),
            error = Color(0xFFFF8A80),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF4A2FD0),
            onPrimary = Color.White,
            surface = Color(0xFFF4F6FD),
            onSurface = Color(0xFF141A2E),
            surfaceVariant = Color(0xFFE2E8F8),
        )
    }

/**
 * Static mesh-gradient backdrop: a few large soft color blobs over a deep base.
 * Lives inside the recorded layer so the liquid glass nav bar has texture to
 * blur and refract.
 */
@Composable
fun MeshGradientBackground(modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val base = if (dark) GanDayColors.BaseDark else GanDayColors.BaseLight
    val violet = GanDayColors.Violet.copy(alpha = if (dark) 0.55f else 0.35f)
    val cyan = GanDayColors.Cyan.copy(alpha = if (dark) 0.45f else 0.30f)
    val magenta = GanDayColors.Magenta.copy(alpha = if (dark) 0.40f else 0.25f)
    val amber = GanDayColors.Amber.copy(alpha = if (dark) 0.22f else 0.18f)

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(base)
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(violet, Color.Transparent),
                center = Offset(w * 0.15f, h * 0.12f),
                radius = w * 0.95f,
            ),
            radius = w * 0.95f,
            center = Offset(w * 0.15f, h * 0.12f),
            blendMode = BlendMode.SrcOver,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cyan, Color.Transparent),
                center = Offset(w * 0.9f, h * 0.3f),
                radius = w * 0.85f,
            ),
            radius = w * 0.85f,
            center = Offset(w * 0.9f, h * 0.3f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(magenta, Color.Transparent),
                center = Offset(w * 0.2f, h * 0.85f),
                radius = w * 0.9f,
            ),
            radius = w * 0.9f,
            center = Offset(w * 0.2f, h * 0.85f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(amber, Color.Transparent),
                center = Offset(w * 0.85f, h * 0.9f),
                radius = w * 0.7f,
            ),
            radius = w * 0.7f,
            center = Offset(w * 0.85f, h * 0.9f),
        )
    }
}
