package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MohDarkColorScheme = darkColorScheme(
    primary = MohCrimson,
    onPrimary = MohWhite,
    primaryContainer = MohCrimsonDark,
    onPrimaryContainer = MohWhite,
    secondary = MohCrimsonGlow,
    onSecondary = MohWhite,
    background = MohBlack,
    onBackground = MohWhite,
    surface = MohCardSurface,
    onSurface = MohWhite,
    surfaceVariant = MohElevatedSurface,
    onSurfaceVariant = MohSoftGray,
    outline = MohBorderGray,
    outlineVariant = MohDimGray,
    error = MohCrimsonGlow,
    onError = MohWhite,
)

private val MohShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun MohStikHaouseTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MohDarkColorScheme,
        typography = MohTypography,
        shapes = MohShapes,
        content = content,
    )
}
