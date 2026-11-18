package com.collection.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF1E3A5F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E3F7),
    onPrimaryContainer = Color(0xFF0B1E33),
    secondary = Color(0xFFB8860B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF8E7B5),
    onSecondaryContainer = Color(0xFF3D2C00),
    tertiary = Color(0xFF2E7D32),
    tertiaryContainer = Color(0xFFC8E6C9),
    onTertiaryContainer = Color(0xFF0B2E0D),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA6C8F0),
    onPrimary = Color(0xFF0B1E33),
    primaryContainer = Color(0xFF2B4A70),
    onPrimaryContainer = Color(0xFFD5E3F7),
    secondary = Color(0xFFE8C766),
    onSecondary = Color(0xFF3D2C00),
    secondaryContainer = Color(0xFF5A4300),
    onSecondaryContainer = Color(0xFFF8E7B5),
    tertiary = Color(0xFF81C784),
    tertiaryContainer = Color(0xFF1B5E20),
    onTertiaryContainer = Color(0xFFC8E6C9),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Couleurs associées à chaque collection dans les jauges. */
@Composable
fun sectionColor(index: Int): Color = when (index % 4) {
    0 -> MaterialTheme.colorScheme.primary
    1 -> MaterialTheme.colorScheme.secondary
    2 -> MaterialTheme.colorScheme.tertiary
    else -> Color(0xFF7E57C2)
}
