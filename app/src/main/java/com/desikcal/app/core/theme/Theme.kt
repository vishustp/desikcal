package com.desikcal.app.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Warm Indian wellness palette: saffron/terracotta primary, fresh herb green secondary, turmeric tertiary
val SaffronPrimary = Color(0xFFC75B12)
val SaffronOnPrimary = Color(0xFFFFFFFF)
val SaffronPrimaryContainer = Color(0xFFFFDBC7)
val SaffronOnPrimaryContainer = Color(0xFF3A1600)

val HerbGreenSecondary = Color(0xFF2E6B3E)
val HerbGreenOnSecondary = Color(0xFFFFFFFF)
val HerbGreenSecondaryContainer = Color(0xFFB1F0BA)
val HerbGreenOnSecondaryContainer = Color(0xFF07210D)

val TurmericTertiary = Color(0xFF8C5D00)
val TurmericOnTertiary = Color(0xFFFFFFFF)
val TurmericTertiaryContainer = Color(0xFFFFDEA8)
val TurmericOnTertiaryContainer = Color(0xFF2D1B00)

val WarmError = Color(0xFFBA1A1A)
val WarmOnError = Color(0xFFFFFFFF)
val WarmErrorContainer = Color(0xFFFFDAD6)
val WarmOnErrorContainer = Color(0xFF410002)

val LightBackground = Color(0xFFFFFBF7)
val LightOnBackground = Color(0xFF201A16)
val LightSurface = Color(0xFFFFFBF7)
val LightOnSurface = Color(0xFF201A16)
val LightSurfaceVariant = Color(0xFFF3E6DC)
val LightOnSurfaceVariant = Color(0xFF52443A)
val LightOutline = Color(0xFF857468)
val LightOutlineVariant = Color(0xFFD7C3B5)

// Dark mode palette
val DarkSaffronPrimary = Color(0xFFFFB689)
val DarkSaffronOnPrimary = Color(0xFF552100)
val DarkSaffronPrimaryContainer = Color(0xFF7A3200)
val DarkSaffronOnPrimaryContainer = Color(0xFFFFDBC7)

val DarkHerbGreenSecondary = Color(0xFF96D49F)
val DarkHerbGreenOnSecondary = Color(0xFF003916)
val DarkHerbGreenSecondaryContainer = Color(0xFF135228)
val DarkHerbGreenOnSecondaryContainer = Color(0xFFB1F0BA)

val DarkTurmericTertiary = Color(0xFFFFBA49)
val DarkTurmericOnTertiary = Color(0xFF4A2F00)
val DarkTurmericTertiaryContainer = Color(0xFF6B4500)
val DarkTurmericOnTertiaryContainer = Color(0xFFFFDEA8)

val DarkError = Color(0xFFFFB4AB)
val DarkOnError = Color(0xFF690005)
val DarkErrorContainer = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

val DarkBackground = Color(0xFF18120E)
val DarkOnBackground = Color(0xFFEDE0D8)
val DarkSurface = Color(0xFF18120E)
val DarkOnSurface = Color(0xFFEDE0D8)
val DarkSurfaceVariant = Color(0xFF52443A)
val DarkOnSurfaceVariant = Color(0xFFD7C3B5)
val DarkOutline = Color(0xFF9F8E81)
val DarkOutlineVariant = Color(0xFF52443A)

object DesiKcalColors {
    val Protein = Color(0xFF2E6B3E)
    val Carbs = Color(0xFFC75B12)
    val Fat = Color(0xFFB57C00)
    val Fiber = Color(0xFF1D7A7A)
    val OverTarget = Color(0xFFBA1A1A)
}

private val DesiKcalLightColorScheme = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = SaffronOnPrimary,
    primaryContainer = SaffronPrimaryContainer,
    onPrimaryContainer = SaffronOnPrimaryContainer,
    secondary = HerbGreenSecondary,
    onSecondary = HerbGreenOnSecondary,
    secondaryContainer = HerbGreenSecondaryContainer,
    onSecondaryContainer = HerbGreenOnSecondaryContainer,
    tertiary = TurmericTertiary,
    onTertiary = TurmericOnTertiary,
    tertiaryContainer = TurmericTertiaryContainer,
    onTertiaryContainer = TurmericOnTertiaryContainer,
    error = WarmError,
    onError = WarmOnError,
    errorContainer = WarmErrorContainer,
    onErrorContainer = WarmOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

private val DesiKcalDarkColorScheme = darkColorScheme(
    primary = DarkSaffronPrimary,
    onPrimary = DarkSaffronOnPrimary,
    primaryContainer = DarkSaffronPrimaryContainer,
    onPrimaryContainer = DarkSaffronOnPrimaryContainer,
    secondary = DarkHerbGreenSecondary,
    onSecondary = DarkHerbGreenOnSecondary,
    secondaryContainer = DarkHerbGreenSecondaryContainer,
    onSecondaryContainer = DarkHerbGreenOnSecondaryContainer,
    tertiary = DarkTurmericTertiary,
    onTertiary = DarkTurmericOnTertiary,
    tertiaryContainer = DarkTurmericTertiaryContainer,
    onTertiaryContainer = DarkTurmericOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

private val DesiKcalTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun DesiKcalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        DesiKcalDarkColorScheme
    } else {
        DesiKcalLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DesiKcalTypography,
        content = content
    )
}
