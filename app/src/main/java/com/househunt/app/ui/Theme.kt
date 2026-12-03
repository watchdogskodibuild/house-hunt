package com.househunt.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.househunt.app.R

/*
 * "Blueprint & key" palette: architect's ink blue for structure, a brass key tone for the things
 * you love (favorites, stars, the hole in the price tag), on cool drafting-paper grey.
 */
object Palette {
    val Ink = Color(0xFF1F3A5F)
    val InkDeep = Color(0xFF142740)
    val InkSoft = Color(0xFFDCE6F2)
    val Brass = Color(0xFFC9971C)
    val BrassSoft = Color(0xFFF6E7BE)
    val Paper = Color(0xFFF1F4F7)
    val Text = Color(0xFF17212B)
    val Muted = Color(0xFF5C6875)
    val Heart = Color(0xFFD64560)
}

private val LightColors = lightColorScheme(
    primary = Palette.Ink,
    onPrimary = Color.White,
    primaryContainer = Palette.InkSoft,
    onPrimaryContainer = Palette.InkDeep,
    secondary = Color(0xFF3D5A73),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EAF1),
    onSecondaryContainer = Palette.InkDeep,
    tertiary = Palette.Brass,
    onTertiary = Color.White,
    tertiaryContainer = Palette.BrassSoft,
    onTertiaryContainer = Color(0xFF4A3600),
    background = Palette.Paper,
    onBackground = Palette.Text,
    surface = Palette.Paper,
    onSurface = Palette.Text,
    surfaceVariant = Color(0xFFE2E8EE),
    onSurfaceVariant = Palette.Muted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEAEFF4),
    surfaceContainerHighest = Color(0xFFE2E8EE),
    outline = Color(0xFF8C98A5),
    outlineVariant = Color(0xFFD3DBE3),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA9C7EE),
    onPrimary = Color(0xFF0D2440),
    primaryContainer = Color(0xFF26456D),
    onPrimaryContainer = Color(0xFFD6E5F8),
    secondary = Color(0xFFB4C8DB),
    secondaryContainer = Color(0xFF2B3D50),
    onSecondaryContainer = Color(0xFFD7E4F1),
    tertiary = Color(0xFFE7BE5A),
    onTertiary = Color(0xFF3A2A00),
    tertiaryContainer = Color(0xFF5A4410),
    onTertiaryContainer = Color(0xFFF6E7BE),
    background = Color(0xFF0F1822),
    onBackground = Color(0xFFE3E9EF),
    surface = Color(0xFF0F1822),
    onSurface = Color(0xFFE3E9EF),
    surfaceVariant = Color(0xFF26313D),
    onSurfaceVariant = Color(0xFFA9B5C1),
    surfaceContainerLowest = Color(0xFF0B131B),
    surfaceContainerLow = Color(0xFF141E29),
    surfaceContainer = Color(0xFF18232F),
    surfaceContainerHigh = Color(0xFF212D3A),
    surfaceContainerHighest = Color(0xFF2A3744),
    outline = Color(0xFF75828F),
    outlineVariant = Color(0xFF34414E),
)

@OptIn(ExperimentalTextApi::class)
private fun rubik(weight: Int) = Font(
    R.font.rubik,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Rubik: drawn for Hebrew and Latin together, with sturdy, slightly rounded numerals for prices. */
val Rubik = FontFamily(rubik(400), rubik(500), rubik(600), rubik(700), rubik(800))

private val Base = Typography()

private fun TextStyle.rubik() = copy(fontFamily = Rubik)

private val AppTypography = Typography(
    displayLarge = Base.displayLarge.rubik(),
    displayMedium = Base.displayMedium.rubik(),
    displaySmall = Base.displaySmall.rubik(),
    headlineLarge = Base.headlineLarge.rubik().copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = Base.headlineMedium.rubik().copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = Base.headlineSmall.rubik().copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Base.titleLarge.rubik().copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.rubik().copy(fontWeight = FontWeight.SemiBold),
    titleSmall = Base.titleSmall.rubik().copy(fontWeight = FontWeight.Medium),
    bodyLarge = Base.bodyLarge.rubik().copy(lineHeight = 24.sp),
    bodyMedium = Base.bodyMedium.rubik().copy(lineHeight = 21.sp),
    bodySmall = Base.bodySmall.rubik(),
    labelLarge = Base.labelLarge.rubik().copy(fontWeight = FontWeight.Medium),
    labelMedium = Base.labelMedium.rubik(),
    labelSmall = Base.labelSmall.rubik().copy(fontWeight = FontWeight.Medium),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun HouseHuntTheme(content: @Composable () -> Unit) {
    // The app is in Hebrew, so it always lays out right-to-left, whatever the phone's language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** Card surfaces: white on light, slightly raised on dark. */
val cardColor: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerLowest.let {
        if (isSystemInDarkThemeSafe()) MaterialTheme.colorScheme.surfaceContainer else it
    }

@Composable
@ReadOnlyComposable
private fun isSystemInDarkThemeSafe(): Boolean = MaterialTheme.colorScheme.background.luminanceBelowHalf()

private fun Color.luminanceBelowHalf(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f
