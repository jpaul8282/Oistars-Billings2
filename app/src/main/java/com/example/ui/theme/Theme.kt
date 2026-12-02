package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val DarkColorScheme = darkColorScheme(
    primary = IngOrangeLight,
    onPrimary = Color(0xFF1F1004),
    primaryContainer = Color(0xFF5C2600),
    onPrimaryContainer = Color(0xFFFFDBC7),
    secondary = Color(0xFF9399EA),
    onSecondary = Color(0xFF111536),
    secondaryContainer = IngIndigoElevated,
    onSecondaryContainer = Color(0xFFE0E3FF),
    tertiary = IngTeal,
    onTertiary = Color.White,
    background = BackgroundDark,
    onBackground = Color(0xFFF3F4F8),
    surface = SurfaceDark,
    onSurface = Color(0xFFF3F4F8),
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = Color(0xFFC7CDDF),
    outline = OutlineDark,
    outlineVariant = Color(0xFF28304A)
)

private val LightColorScheme = lightColorScheme(
    primary = IngOrange,
    onPrimary = Color.White,
    primaryContainer = IngOrangeSoft,
    onPrimaryContainer = IngOrangeDark,
    secondary = IngIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9EBF8),
    onSecondaryContainer = IngIndigo,
    tertiary = IngSlateIndigo,
    onTertiary = Color.White,
    background = BackgroundLight,
    onBackground = Color(0xFF1A1D2E),
    surface = SurfaceLight,
    onSurface = Color(0xFF1A1D2E),
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = Color(0xFF555D74),
    outline = OutlineLight,
    outlineVariant = Color(0xFFE9ECF2)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
