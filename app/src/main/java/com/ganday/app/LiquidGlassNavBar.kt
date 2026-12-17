package com.ganday.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ganday.app.liquid.lens
import com.ganday.app.liquid.vibrancy
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.highlight.BloomStroke
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.highlight.LightPosition
import top.yukonga.miuix.kmp.blur.highlight.LightSource

data class NavTab(val labelVi: String, val icon: ImageVector)

val navTabs = listOf(
    NavTab("Gần Đây", Icons.Filled.Place),
    NavTab("Thêm", Icons.Filled.Add),
    NavTab("Cài đặt", Icons.Filled.Settings),
)

private val navBarHighlight = Highlight(
    width = 1.dp,
    alpha = 1f,
    style = BloomStroke(
        color = Color.White.copy(alpha = 0.12f),
        innerBlurRadius = 2.0.dp,
        primaryLight = LightSource(
            position = LightPosition(0.5f, -0.3f, -0.05f),
            color = Color.White,
            intensity = 1f,
        ),
        secondaryLight = LightSource(
            position = LightPosition(0.5f, 0.8f, -0.5f),
            color = Color.White,
            intensity = 0.4f,
        ),
        dualPeak = true,
    ),
)

/**
 * Floating liquid-glass navigation bar.
 * Pipeline: drawBackdrop { vibrancy + blur + lens } + bloom-stroke highlight,
 * mirroring the miuix example LiquidGlassNavigationBar.
 */
@Composable
fun LiquidGlassNavBar(
    backdrop: Backdrop,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    val pillShape = RoundedCornerShape(32.dp)
    val tint = if (dark) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.28f)

    Row(
        modifier = modifier
            .dropShadow(pillShape, Shadow(radius = 12.dp, color = Color.Black, alpha = 0.25f))
            .drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                effects = {
                    padding = maxOf(padding, 40.dp.toPx())
                    vibrancy()
                    blur(6.dp.toPx(), 6.dp.toPx())
                    lens(
                        refractionHeight = 24.dp.toPx(),
                        refractionAmount = 24.dp.toPx(),
                        chromaticAberration = 0.15f,
                    )
                },
                highlight = { navBarHighlight.copy(alpha = 0.75f) },
                onDrawSurface = { drawRect(tint) },
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navTabs.forEachIndexed { index, tab ->
            val selected = index == selectedTab
            val contentColor = if (selected) {
                MaterialTheme.colorScheme.primary
            } else if (dark) {
                Color.White.copy(alpha = 0.8f)
            } else {
                Color(0xFF141A2E).copy(alpha = 0.75f)
            }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(26.dp))
                    .clickable { onSelectTab(index) }
                    .semantics {
                        role = Role.Tab
                        contentDescription = "Tab ${tab.labelVi}"
                    }
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tab.icon, contentDescription = null, tint = contentColor)
                Text(
                    text = tab.labelVi,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                )
            }
        }
    }
}
