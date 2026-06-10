package com.example.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SophisticatedDarkColorScheme = darkColorScheme(
    primary = NeonCyan,                  // Lavender (#D0BCFF)
    onPrimary = DeepPurpleBtnText,       // Deep Purple (#381E72)
    secondary = AccentGreen,             // Very light violet (#E8DEF8)
    onSecondary = DeepPurpleBtnText,     // Deep Purple (#381E72)
    tertiary = RoyalBlue,                // Deep violet (#381E72)
    onTertiary = SmoothTextPrimary,
    background = MidnightBg,             // Charcoal (#1C1B1F)
    onBackground = SmoothTextPrimary,    // Off-white (#E6E1E5)
    surface = MidnightSurface,           // Dark gray-purple (#2B2930)
    onSurface = SmoothTextPrimary,
    surfaceVariant = MidnightSurfaceVariant, // Purple-gray border/divider (#49454F)
    onSurfaceVariant = SmoothTextSecondary,  // (#938F99)
    error = CrimsonError,                // Muted red (#F2B8B5)
    onError = DeepPurpleBtnText
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Forced immersive dark theme for premium viewing
    dynamicColor: Boolean = false, // Handcrafted sophisticated design
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SophisticatedDarkColorScheme,
        typography = Typography,
        content = content
    )
}
