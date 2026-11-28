package com.santhoshveer.fitnotes.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.santhoshveer.fitnotes.model.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0E6E6E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5EFEF),
    onPrimaryContainer = Color(0xFF062A2A),
    secondary = Color(0xFF476467),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCEBEB),
    onSecondaryContainer = Color(0xFF0E2528),
    tertiary = Color(0xFF436094),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDDE6F8),
    onTertiaryContainer = Color(0xFF0D2144),
    background = Color(0xFFF6FAFA),
    onBackground = Color(0xFF161E1E),
    surface = Color(0xFFF6FAFA),
    onSurface = Color(0xFF161E1E),
    surfaceVariant = Color(0xFFDCE7E7),
    onSurfaceVariant = Color(0xFF435151),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF5F5),
    surfaceContainer = Color(0xFFE8F0F0),
    surfaceContainerHigh = Color(0xFFE0EAEA),
    surfaceContainerHighest = Color(0xFFD7E3E3),
    outline = Color(0xFF6F7E7E),
    outlineVariant = Color(0xFFC0CECE),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE0DD),
    onErrorContainer = Color(0xFF410002)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF5DD8D5),
    onPrimary = Color(0xFF003737),
    primaryContainer = Color(0xFF0D4E4E),
    onPrimaryContainer = Color(0xFFA8F2F0),
    secondary = Color(0xFFA9CCD0),
    onSecondary = Color(0xFF123438),
    secondaryContainer = Color(0xFF284A4E),
    onSecondaryContainer = Color(0xFFD0E9EC),
    tertiary = Color(0xFFB3C7F8),
    onTertiary = Color(0xFF0A2E6A),
    tertiaryContainer = Color(0xFF214380),
    onTertiaryContainer = Color(0xFFDDE6FA),
    background = Color(0xFF0E1516),
    onBackground = Color(0xFFE3ECEC),
    surface = Color(0xFF0E1516),
    onSurface = Color(0xFFE3ECEC),
    surfaceVariant = Color(0xFF3A4949),
    onSurfaceVariant = Color(0xFFC1D2D1),
    surfaceContainerLowest = Color(0xFF090F10),
    surfaceContainerLow = Color(0xFF151E1F),
    surfaceContainer = Color(0xFF1B2526),
    surfaceContainerHigh = Color(0xFF243031),
    surfaceContainerHighest = Color(0xFF2F3C3E),
    outline = Color(0xFF8B9E9E),
    outlineVariant = Color(0xFF3E4E4F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private fun ColorScheme.toAmoled(): ColorScheme = copy(
    background = Color(0xFF000000),
    onBackground = Color(0xFFF3F7F7),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF3F7F7),
    onSurfaceVariant = Color(0xFFC7D3D3),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF101415),
    surfaceContainer = Color(0xFF161C1D),
    surfaceContainerHigh = Color(0xFF1F2728),
    surfaceContainerHighest = Color(0xFF2A3436),
    outline = Color(0xFF93A3A3),
    outlineVariant = Color(0xFF3A4546)
)

private fun ColorScheme.softenLightDynamic(): ColorScheme {
    val calmCanvas = lerp(background, Color(0xFFF8F9FA), 0.45f)
    val calmLow = lerp(surfaceContainerLow, Color(0xFFF1F3F5), 0.45f)
    val calmMid = lerp(surfaceContainer, Color(0xFFEAEEF0), 0.42f)
    val calmHigh = lerp(surfaceContainerHigh, Color(0xFFE3E7EA), 0.40f)
    val calmHighest = lerp(surfaceContainerHighest, Color(0xFFDBE0E4), 0.38f)

    return copy(
        primary = lerp(primary, Color(0xFF2F3B40), 0.14f),
        primaryContainer = lerp(primaryContainer, calmHigh, 0.48f),
        onPrimaryContainer = lerp(onPrimaryContainer, onSurface, 0.22f),
        secondary = lerp(secondary, Color(0xFF455055), 0.16f),
        secondaryContainer = lerp(secondaryContainer, calmHigh, 0.45f),
        onSecondaryContainer = lerp(onSecondaryContainer, onSurface, 0.20f),
        tertiary = lerp(tertiary, Color(0xFF3E4C59), 0.16f),
        tertiaryContainer = lerp(tertiaryContainer, calmHigh, 0.48f),
        onTertiaryContainer = lerp(onTertiaryContainer, onSurface, 0.22f),
        background = calmCanvas,
        surface = calmCanvas,
        surfaceContainerLow = calmLow,
        surfaceContainer = calmMid,
        surfaceContainerHigh = calmHigh,
        surfaceContainerHighest = calmHighest,
        outlineVariant = lerp(outlineVariant, calmHighest, 0.30f)
    )
}

@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(durationMillis = 240, easing = FastOutSlowInEasing)
    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "onPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "primaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "onPrimaryContainer")
    val secondary by animateColorAsState(target.secondary, spec, label = "secondary")
    val onSecondary by animateColorAsState(target.onSecondary, spec, label = "onSecondary")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "secondaryContainer")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "onSecondaryContainer")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "tertiary")
    val onTertiary by animateColorAsState(target.onTertiary, spec, label = "onTertiary")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "tertiaryContainer")
    val onTertiaryContainer by animateColorAsState(target.onTertiaryContainer, spec, label = "onTertiaryContainer")
    val background by animateColorAsState(target.background, spec, label = "background")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "onBackground")
    val surface by animateColorAsState(target.surface, spec, label = "surface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "onSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "surfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "onSurfaceVariant")
    val surfaceContainerLowest by animateColorAsState(target.surfaceContainerLowest, spec, label = "surfaceContainerLowest")
    val surfaceContainerLow by animateColorAsState(target.surfaceContainerLow, spec, label = "surfaceContainerLow")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec, label = "surfaceContainer")
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, spec, label = "surfaceContainerHigh")
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, spec, label = "surfaceContainerHighest")
    val outline by animateColorAsState(target.outline, spec, label = "outline")
    val outlineVariant by animateColorAsState(target.outlineVariant, spec, label = "outlineVariant")

    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outline = outline,
        outlineVariant = outlineVariant
    )
}

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

private val ExpressiveTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun FitNotesTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }

    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context).softenLightDynamic()
            }
        }
        isDark -> DarkColorScheme
        else -> LightColorScheme
    }

    val targetScheme = if (themeMode == ThemeMode.AMOLED) baseScheme.toAmoled() else baseScheme
    val animatedScheme = animateColorScheme(targetScheme)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    MaterialTheme(
        colorScheme = animatedScheme,
        shapes = ExpressiveShapes,
        typography = ExpressiveTypography,
        content = content
    )
}
