package com.example.ui.theme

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

private val CosmicDarkColorScheme = darkColorScheme(
    primary = EmeraldBrightRef,
    onPrimary = Color.White,
    primaryContainer = TealMutedRef,
    onPrimaryContainer = Color.White,
    secondary = EmeraldGlowRef,
    onSecondary = Color.White,
    background = Color(0xFF0F172A), // Slate-900 for dark mode background
    onBackground = Color(0xFFF8FAFC), // Slate-50 for dark mode text
    surface = Color(0xFF1E293B), // Slate-800 for dark mode surface
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF334155), // Slate-700
    onSurfaceVariant = Color(0xFF94A3B8), // Slate-400
    error = CoralRedRef,
    onError = Color.White,
    outline = Color(0xFF475569)
)

private val CosmicLightColorScheme = lightColorScheme(
    primary = EmeraldBrightRef,
    onPrimary = Color.White,
    primaryContainer = SpaceCardRef,
    onPrimaryContainer = TextLightRef,
    secondary = EmeraldGlowRef,
    onSecondary = Color.White,
    background = SpaceDarkRef,
    onBackground = TextLightRef,
    surface = SpaceSurfaceRef,
    onSurface = TextLightRef,
    surfaceVariant = SpaceCardRef,
    onSurfaceVariant = TextGrayRef,
    error = CoralRedRef,
    onError = Color.White,
    outline = SpaceCardRef
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false, // Force "Bold Typography" high-contrast light theme by default
    dynamicColor: Boolean = false, // Disable dynamic colors to keep our custom theme intentional and cohesive
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) CosmicDarkColorScheme else CosmicLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
