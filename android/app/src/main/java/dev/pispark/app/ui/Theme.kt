package dev.pispark.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.pispark.app.R
import dev.pispark.app.servers.SERVER_COLORS

/*
 * PiSpark's own look, so the app's screens and the server's pages read as one product: its neutral ramps
 * (daylight and midnight in PiSpark's themes.css), its indigo accent, and Inter. The app follows the phone's
 * light or dark; each server's pages keep their own theme.
 */
private val Light =
    lightColorScheme(
        background = Color(0xFFFFFFFF),
        surface = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFAFAFA),
        surfaceContainer = Color(0xFFF4F4F5),
        surfaceContainerHigh = Color(0xFFF4F4F5),
        onBackground = Color(0xFF0D0D0D),
        onSurface = Color(0xFF0D0D0D),
        onSurfaceVariant = Color(0xFF6E6E77),
        outlineVariant = Color(0xFFE4E4E7),
        outline = Color(0xFFD4D4D8),
        primary = Color(0xFF4F46E5),
        onPrimary = Color(0xFFFFFFFF),
    )

private val Dark =
    darkColorScheme(
        background = Color(0xFF171717),
        surface = Color(0xFF171717),
        surfaceContainerLow = Color(0xFF1C1C1C),
        surfaceContainer = Color(0xFF212121),
        surfaceContainerHigh = Color(0xFF212121),
        onBackground = Color(0xFFF5F5F5),
        onSurface = Color(0xFFF5F5F5),
        onSurfaceVariant = Color(0xFF9B9B9B),
        outlineVariant = Color(0xFF2A2A2A),
        outline = Color(0xFF3C3C3C),
        primary = Color(0xFFA5B4FC),
        onPrimary = Color(0xFF111111),
    )

/** Amber for what waits for the person, red for what didn't work, in light and dark. Words always say the same. */
object Signal {
    val waiting @Composable get() = if (isSystemInDarkTheme()) Color(0xFFE8A23C) else Color(0xFFB26A00)
    val failed @Composable get() = if (isSystemInDarkTheme()) Color(0xFFE5737F) else Color(0xFFC62B3C)
    val reached @Composable get() = if (isSystemInDarkTheme()) Color(0xFF4CC38A) else Color(0xFF1E8A57)
}

private fun inter(weight: Int) =
    Font(R.font.inter, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

private val Inter = FontFamily(inter(400), inter(500), inter(600))

private fun style(
    size: Int,
    line: Int,
    weight: Int = 400,
    tracking: Double = 0.0,
) = TextStyle(fontFamily = Inter, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = tracking.em)

private val Type =
    Typography(
        headlineMedium = style(30, 36, 600, -0.02),
        titleLarge = style(22, 28, 600, -0.015),
        titleMedium = style(17, 24, 600, -0.01),
        bodyLarge = style(16, 22),
        bodyMedium = style(15, 21),
        bodySmall = style(13, 18),
        labelLarge = style(15, 20, 500),
        labelMedium = style(12, 16, 500, 0.02),
    )

@Composable
fun PiSparkTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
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
