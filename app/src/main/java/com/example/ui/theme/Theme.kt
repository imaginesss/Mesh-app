package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MeshDarkColorScheme = darkColorScheme(
    primary = MeshHighlight,
    onPrimary = MeshBackground,
    primaryContainer = MeshPrimaryContainer,
    onPrimaryContainer = MeshHighlight,
    secondary = MeshAccent,
    onSecondary = MeshTextPrimary,
    secondaryContainer = MeshSurfaceElevated,
    onSecondaryContainer = MeshTextPrimary,
    tertiary = MeshSuccess,
    onTertiary = MeshBackground,
    tertiaryContainer = MeshSuccessContainer,
    onTertiaryContainer = MeshSuccess,
    error = MeshError,
    onError = MeshBackground,
    errorContainer = MeshErrorContainer,
    onErrorContainer = MeshError,
    background = MeshBackground,
    onBackground = MeshTextPrimary,
    surface = MeshSurface,
    onSurface = MeshTextPrimary,
    surfaceVariant = MeshSurfaceElevated,
    onSurfaceVariant = MeshTextSecondary,
    surfaceContainerLowest = MeshBackground,
    surfaceContainerLow = MeshSurface,
    surfaceContainer = MeshSurface,
    surfaceContainerHigh = MeshSurfaceElevated,
    surfaceContainerHighest = MeshSurfaceHighest,
    outline = MeshBorder,
    outlineVariant = MeshBorder,
)

val MeshShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun MeshTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MeshDarkColorScheme,
        typography = MeshTypography,
        shapes = MeshShapes,
        content = content
    )
}
