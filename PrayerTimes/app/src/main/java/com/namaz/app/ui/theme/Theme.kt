package com.namaz.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF0F6B53),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA6F2D3),
    onPrimaryContainer = Color(0xFF002117),
    secondary = Color(0xFF8A6A1E),
    secondaryContainer = Color(0xFFFFDFA0),
    onSecondaryContainer = Color(0xFF2B1F00),
    background = Color(0xFFF7FBF7),
    surface = Color(0xFFF7FBF7),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8AD6B8),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF00513E),
    onPrimaryContainer = Color(0xFFA6F2D3),
    secondary = Color(0xFFE9C26C),
    secondaryContainer = Color(0xFF5F4B0B),
    onSecondaryContainer = Color(0xFFFFDFA0),
    background = Color(0xFF0F1512),
    surface = Color(0xFF0F1512),
)

@Composable
fun NamazTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = colors, content = content)
}
