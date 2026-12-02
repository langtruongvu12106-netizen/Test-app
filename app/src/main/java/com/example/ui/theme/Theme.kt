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
import com.example.data.model.OverlayFontOption
import com.example.data.model.ThemeMode

private val FallbackDarkColorScheme = darkColorScheme(
    primary = GoogleBlueDark,
    onPrimary = Color(0xFF062E6F),
    primaryContainer = GoogleBlueDarkContainer,
    onPrimaryContainer = GoogleBlueContainer,
    secondary = GoogleTealDark,
    onSecondary = Color(0xFF003731),
    secondaryContainer = GoogleTealDarkContainer,
    onSecondaryContainer = GoogleTealContainer,
    tertiary = GoogleAmber,
    onTertiary = Color.Black,
    background = GoogleDarkBg,
    onBackground = GoogleDarkOnSurface,
    surface = GoogleDarkSurface,
    onSurface = GoogleDarkOnSurface,
    surfaceVariant = GoogleDarkSurfaceVariant,
    onSurfaceVariant = GoogleDarkOnSurfaceVariant,
    outline = GoogleDarkOutline,
    error = GoogleRedDark,
    onError = Color(0xFF601410)
)

private val FallbackLightColorScheme = lightColorScheme(
    primary = GoogleBlue,
    onPrimary = Color.White,
    primaryContainer = GoogleBlueContainer,
    onPrimaryContainer = Color(0xFF041E49),
    secondary = GoogleTeal,
    onSecondary = Color.White,
    secondaryContainer = GoogleTealContainer,
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = GoogleAmber,
    onTertiary = Color.Black,
    background = GoogleLightBg,
    onBackground = GoogleLightOnSurface,
    surface = GoogleLightSurface,
    onSurface = GoogleLightOnSurface,
    surfaceVariant = GoogleLightSurfaceVariant,
    onSurfaceVariant = GoogleLightOnSurfaceVariant,
    outline = GoogleLightOutline,
    error = GoogleRed,
    onError = Color.White
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ScreenTransTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    amoledBlack: Boolean = false,
    fontOption: OverlayFontOption = OverlayFontOption.GOOGLE_SANS,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> FallbackDarkColorScheme
        else -> FallbackLightColorScheme
    }

    val finalScheme = if (useDark && amoledBlack) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF08080A),
            surfaceContainer = Color(0xFF0E0F12),
            surfaceContainerHigh = Color(0xFF14161A),
            surfaceVariant = Color(0xFF181A1F)
        )
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = finalScheme,
        typography = buildAppTypography(fontOption),
        shapes = AppShapes,
        content = content
    )
}
