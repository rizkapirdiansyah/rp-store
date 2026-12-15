package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RpShopDarkColorScheme = darkColorScheme(
    primary = BrandCoral,
    onPrimary = Color.White,
    primaryContainer = BrandCoralMuted,
    onPrimaryContainer = BrandCoralSoft,
    secondary = BrandNavySoft,
    onSecondary = BrandNavy,
    secondaryContainer = BrandNavyElevated,
    onSecondaryContainer = BrandNavySoft,
    tertiary = BrandAmber,
    onTertiary = BrandNavy,
    tertiaryContainer = Color(0xFF452E05),
    onTertiaryContainer = BrandAmberSoft,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = BrandRose,
    onError = Color.White
)

private val RpShopLightColorScheme = lightColorScheme(
    primary = BrandCoral,
    onPrimary = Color.White,
    primaryContainer = BrandCoralSoft,
    onPrimaryContainer = BrandCoralDark,
    secondary = BrandNavy,
    onSecondary = Color.White,
    secondaryContainer = BrandNavySoft,
    onSecondaryContainer = BrandNavy,
    tertiary = BrandAmber,
    onTertiary = BrandNavy,
    tertiaryContainer = BrandAmberSoft,
    onTertiaryContainer = Color(0xFF78350F),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = BrandRose,
    onError = Color.White
)

val RpShopShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RpShopTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RpShopDarkColorScheme else RpShopLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RpShopTypography,
        shapes = RpShopShapes,
        content = content
    )
}
