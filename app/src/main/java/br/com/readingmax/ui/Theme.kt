package br.com.readingmax.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.readingmax.R

val Ink = Color(0xFF283B31)
val Paper = Color(0xFFF7F2E9)
val Sage = Color(0xFFB4CBB7)
private val Leaf = Color(0xFF315D47)
private val Night = Color(0xFF19231D)
private val Cream = Color(0xFFFFFCF6)
private val Linen = Color(0xFFEAE2D4)
private val Terra = Color(0xFFA34B35)
private val DarkText = Color(0xFFF4EDE1)
private val DarkSurface = Color(0xFF24332A)
private val DarkVariant = Color(0xFF304138)

private val lightColors = lightColorScheme(
    primary = Leaf, onPrimary = Color.White,
    primaryContainer = Sage, onPrimaryContainer = Ink,
    secondary = Terra, onSecondary = Color.White,
    secondaryContainer = Linen, onSecondaryContainer = Ink,
    tertiary = Color(0xFF91631F), onTertiary = Color.White,
    background = Paper, onBackground = Ink,
    surface = Cream, onSurface = Ink, surfaceDim = Linen, surfaceBright = Cream,
    surfaceContainerLowest = Cream, surfaceContainerLow = Cream, surfaceContainer = Paper,
    surfaceContainerHigh = Linen, surfaceContainerHighest = Linen,
    surfaceVariant = Linen, onSurfaceVariant = Color(0xFF6C6358),
    outline = Color(0xFF7A7062), outlineVariant = Color(0xFFD9D1C3),
    error = Color(0xFFA13B32), inverseSurface = Ink, inverseOnSurface = Paper, inversePrimary = Sage,
)

private val darkColors = darkColorScheme(
    primary = Sage, onPrimary = Night,
    primaryContainer = DarkVariant, onPrimaryContainer = DarkText,
    secondary = Color(0xFFE9A48C), onSecondary = Night,
    secondaryContainer = DarkVariant, onSecondaryContainer = DarkText,
    tertiary = Color(0xFFE8C27A), onTertiary = Night,
    background = Night, onBackground = DarkText,
    surface = DarkSurface, onSurface = DarkText, surfaceDim = Night, surfaceBright = DarkVariant,
    surfaceContainerLowest = Night, surfaceContainerLow = DarkSurface, surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkVariant, surfaceContainerHighest = DarkVariant,
    surfaceVariant = DarkVariant, onSurfaceVariant = Color(0xFFC1B6A8),
    outline = Color(0xFFA89E91), outlineVariant = Color(0xFF455A4B),
    error = Color(0xFFFFB4A9), inverseSurface = Paper, inverseOnSurface = Ink, inversePrimary = Leaf,
)

@OptIn(ExperimentalTextApi::class)
private fun variableFont(resource: Int) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(resource, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

val Editorial = variableFont(R.font.lora)
private val sans = variableFont(R.font.sourcesans3)
private fun text(size: Int, height: Int, weight: Int, family: FontFamily = sans) =
    TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = height.sp, fontWeight = FontWeight(weight))

private val typography = Typography(
    displayLarge = text(52, 60, 600).copy(fontFeatureSettings = "tnum"),
    displayMedium = text(40, 48, 500, Editorial),
    displaySmall = text(36, 44, 500, Editorial),
    headlineLarge = text(32, 40, 500, Editorial),
    headlineMedium = text(28, 36, 500, Editorial),
    headlineSmall = text(24, 32, 500, Editorial),
    titleLarge = text(20, 28, 600, Editorial),
    titleMedium = text(18, 24, 600),
    titleSmall = text(16, 22, 600),
    bodyLarge = text(16, 24, 400),
    bodyMedium = text(14, 20, 400),
    bodySmall = text(13, 18, 400),
    labelLarge = text(16, 22, 600),
    labelMedium = text(14, 20, 600),
    labelSmall = text(12, 16, 500),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun ReadingTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) darkColors else lightColors,
        typography = typography,
        shapes = shapes,
        content = content,
    )
}
