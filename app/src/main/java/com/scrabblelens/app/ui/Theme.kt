package com.scrabblelens.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Dark = darkColorScheme(
    primary = Color(0xFFF6C453), onPrimary = Color(0xFF3A2900),
    primaryContainer = Color(0xFF274D4B), onPrimaryContainer = Color(0xFFD5EFEC),
    secondaryContainer = Color(0xFF274D4B), onSecondaryContainer = Color(0xFFD5EFEC),
    background = Color(0xFF12201F), onBackground = Color(0xFFE6EEEC),
    surface = Color(0xFF12201F), onSurface = Color(0xFFE6EEEC),
    surfaceVariant = Color(0xFF223634), onSurfaceVariant = Color(0xFFB4C7C4),
    surfaceContainer = Color(0xFF1A2C2A), surfaceContainerHigh = Color(0xFF213533),
    surfaceContainerHighest = Color(0xFF2A403D), surfaceContainerLow = Color(0xFF172725),
)

private val Light = lightColorScheme(
    primary = Color(0xFF1F5E5C), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE7E4), onPrimaryContainer = Color(0xFF0B3231),
    secondaryContainer = Color(0xFFCDE7E4), onSecondaryContainer = Color(0xFF0B3231),
    background = Color(0xFFF6F9F8), onBackground = Color(0xFF17201F),
    surface = Color(0xFFF6F9F8), onSurface = Color(0xFF17201F),
    surfaceVariant = Color(0xFFDDE7E5), onSurfaceVariant = Color(0xFF435452),
    surfaceContainer = Color(0xFFEAF1EF), surfaceContainerHigh = Color(0xFFE3ECEA),
    surfaceContainerHighest = Color(0xFFDCE7E4), surfaceContainerLow = Color(0xFFF0F5F4),
)

/** Colors of the drawn board, the same in both themes. */
object BoardColors {
    val square = Color(0xFF3F7F80)
    val line = Color(0xFFDCE9E6)
    val doubleLetter = Color(0xFF2C2B4B)
    val tripleLetter = Color(0xFFD0315F)
    val doubleWord = Color(0xFFEDAE3F)
    val tripleWord = Color(0xFF9DB52F)
    val tile = Color(0xFFF7EFE2)
    val newTile = Color(0xFFFFDF8E)
    val doubt = Color(0xFFFFB199)
    val ink = Color(0xFF2B2523)
    val blankInk = Color(0xFFB0304F)
}

@Composable
fun ScrabbleLensTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
