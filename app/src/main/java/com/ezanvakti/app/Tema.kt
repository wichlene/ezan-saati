package com.ezanvakti.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Acik = lightColorScheme(
    primary = Color(0xFF00695C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF00695C),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFB8860B),
    secondaryContainer = Color(0xFFFFF3D6),
    onSecondaryContainer = Color(0xFF3D2E00),
    background = Color(0xFFF4F7F6),
    surface = Color(0xFFF4F7F6),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceVariant = Color(0xFFE3ECEA),
)

private val Koyu = darkColorScheme(
    primary = Color(0xFF7FD3C5),
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF0B4F45),
    onPrimaryContainer = Color(0xFFDDF5F0),
    secondary = Color(0xFFFFCF66),
    secondaryContainer = Color(0xFF3A3018),
    onSecondaryContainer = Color(0xFFFFE9B5),
    background = Color(0xFF0F1514),
    surface = Color(0xFF0F1514),
    surfaceContainer = Color(0xFF1A2120),
    surfaceContainerHigh = Color(0xFF1A2120),
    surfaceVariant = Color(0xFF26302E),
)

@Composable
fun Tema(icerik: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Koyu else Acik, content = icerik)
}
