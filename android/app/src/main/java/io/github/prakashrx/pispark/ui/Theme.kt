package io.github.prakashrx.pispark.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.prakashrx.pispark.servers.SERVER_COLORS

private val Light = lightColorScheme(background = Color.White, surface = Color.White)
private val Dark = darkColorScheme(background = Color(0xFF141414), surface = Color(0xFF141414))

/** Quiet, following the phone's light or dark setting. */
@Composable
fun PiSparkTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** The colours servers take turns with, readable on light and dark. */
private val serverColors =
    listOf(
        Color(0xFF5FB760),
        Color(0xFF4F8FE0),
        Color(0xFFE08A3C),
        Color(0xFFB66FD8),
        Color(0xFFD95C6F),
        Color(0xFF3DB3A8),
    ).also { check(it.size == SERVER_COLORS) }

fun serverColor(index: Int): Color = serverColors[index.mod(SERVER_COLORS)]
