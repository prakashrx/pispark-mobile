package io.github.prakashrx.pispark.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Dark system-bar icons on a light [background], light ones on a dark one. Each screen states its own. */
@Composable
fun SystemBarIcons(background: Color) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    val light = background.luminance() > 0.5f
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}
