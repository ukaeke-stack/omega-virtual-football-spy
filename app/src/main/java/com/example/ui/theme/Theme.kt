package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val OmegaDarkColorScheme = darkColorScheme(
    primary = OmegaCyan,
    onPrimary = OmegaNavyBackground,
    primaryContainer = OmegaCyanContainer,
    onPrimaryContainer = OmegaCyan,
    secondary = OmegaCobalt,
    onSecondary = OmegaTextPrimary,
    secondaryContainer = OmegaCobaltContainer,
    onSecondaryContainer = OmegaTextPrimary,
    tertiary = OmegaSuccess,
    onTertiary = OmegaNavyBackground,
    tertiaryContainer = OmegaSuccessContainer,
    onTertiaryContainer = OmegaSuccess,
    background = OmegaNavyBackground,
    onBackground = OmegaTextPrimary,
    surface = OmegaSurface,
    onSurface = OmegaTextPrimary,
    surfaceVariant = OmegaSurfaceElevated,
    onSurfaceVariant = OmegaTextSecondary,
    surfaceContainerLowest = OmegaNavyBackground,
    surfaceContainerLow = OmegaSurface,
    surfaceContainer = OmegaSurfaceElevated,
    surfaceContainerHigh = OmegaSurfaceContainerHigh,
    surfaceContainerHighest = OmegaSurfaceOutline,
    outline = OmegaSurfaceOutline,
    outlineVariant = OmegaSurfaceOutlineSubtle,
    error = OmegaError,
    onError = OmegaTextPrimary,
    errorContainer = OmegaErrorContainer,
    onErrorContainer = OmegaError
)

val OmegaShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun OmegaSpyTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = OmegaDarkColorScheme,
        typography = OmegaTypography,
        shapes = OmegaShapes,
        content = content
    )
}
