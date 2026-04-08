package com.trigr.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColors = darkColorScheme(
    primary = TrigrPrimary,
    onPrimary = TrigrOnPrimary,
    primaryContainer = TrigrPrimaryVariant,
    onPrimaryContainer = TrigrOnPrimary,
    secondary = TrigrPrimary,
    onSecondary = TrigrOnPrimary,
    background = TrigrBackgroundDark,
    onBackground = TrigrOnSurfaceDark,
    surface = TrigrSurfaceDark,
    onSurface = TrigrOnSurfaceDark,
    surfaceVariant = TrigrSurfaceDark,
    onSurfaceVariant = TrigrOnSurfaceDark,
    error = TrigrError,
    onError = TrigrOnPrimary,
)

private val LightColors = lightColorScheme(
    primary = TrigrPrimary,
    onPrimary = TrigrOnPrimary,
    primaryContainer = TrigrPrimaryVariant,
    onPrimaryContainer = TrigrOnPrimary,
    secondary = TrigrPrimary,
    onSecondary = TrigrOnPrimary,
    background = TrigrBackgroundLight,
    onBackground = TrigrOnSurfaceLight,
    surface = TrigrSurfaceLight,
    onSurface = TrigrOnSurfaceLight,
    surfaceVariant = TrigrSurfaceLight,
    onSurfaceVariant = TrigrOnSurfaceLight,
    error = TrigrError,
    onError = TrigrOnPrimary,
)

/**
 * Trigr theme. Defaults to dark; light scheme is supplied for completeness.
 * Pass `useDarkTheme = false` to opt into the light scheme.
 */
@Composable
fun TrigRTheme(
    useDarkTheme: Boolean = true, // default dark per spec
    content: @Composable () -> Unit,
) {
    val colors = if (useDarkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        typography = TrigrTypography,
        content = content,
    )
}
