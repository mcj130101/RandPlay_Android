package com.mcj130101.randplayer.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF1E1E1E),
    onPrimaryContainer = TokenDarkForeground,
    secondary = TokenDarkForeground,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF1A1A1A),
    onSecondaryContainer = TokenDarkForeground,
    tertiary = BrandSuccess,
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF1A1A1A),
    onTertiaryContainer = BrandSuccess,
    background = TokenDarkBackground,
    onBackground = TokenDarkForeground,
    surface = TokenDarkSurface,
    onSurface = TokenDarkForeground,
    surfaceVariant = Color(0xFF141414),
    onSurfaceVariant = TokenDarkMuted,
    surfaceContainerLow = Color(0xFF080808),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF262626),
    outline = TokenDarkBorder,
    outlineVariant = Color(0xFF222222),
    error = BrandDanger,
    onError = Color.White,
    errorContainer = Color(0xFF3D1F1F),
    onErrorContainer = BrandDanger
)

private val LightColorScheme = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEEEEEE),
    onPrimaryContainer = TokenLightForeground,
    secondary = TokenLightForeground,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0F0F0),
    onSecondaryContainer = TokenLightForeground,
    tertiary = BrandSuccess,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE6F8F3),
    onTertiaryContainer = BrandSuccess,
    background = TokenLightBackground,
    onBackground = TokenLightForeground,
    surface = TokenLightSurface,
    onSurface = TokenLightForeground,
    surfaceVariant = Color(0xFFF2F2F2),
    onSurfaceVariant = TokenLightMuted,
    surfaceContainerLow = Color(0xFFFBFBFB),
    surfaceContainer = Color(0xFFF5F5F5),
    surfaceContainerHigh = Color(0xFFEFEFEF),
    surfaceContainerHighest = Color(0xFFE5E5E5),
    outline = TokenLightBorder,
    outlineVariant = Color(0xFFF0F0F0),
    error = BrandDanger,
    onError = Color.White,
    errorContainer = Color(0xFFFFEBEE),
    onErrorContainer = BrandDanger
)

/** Softer dark variant for users who don't want pure black. */
private val SoftDarkColorScheme = DarkColorScheme.copy(
    background = Color(0xFF121212),
    surface = Color(0xFF181818),
    surfaceContainerLow = Color(0xFF161616),
    surfaceContainer = Color(0xFF1C1C1C),
    surfaceContainerHigh = Color(0xFF232323),
    surfaceContainerHighest = Color(0xFF2C2C2C)
)

@Composable
fun RandPlayerTheme(
    accentColorHex: String = "#3B82F6",
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    amoledBlack: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) {
                val dyn = dynamicDarkColorScheme(context)
                if (amoledBlack) dyn.copy(background = Color.Black, surface = Color(0xFF0A0A0A)) else dyn
            } else dynamicLightColorScheme(context)
        }
        darkTheme -> if (amoledBlack) DarkColorScheme else SoftDarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            // Edge-to-edge: bars are transparent; only the icon contrast needs setting.
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val accent = remember(accentColorHex) {
        runCatching { Color(android.graphics.Color.parseColor(accentColorHex)) }.getOrDefault(Color(0xFF3B82F6))
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            LocalAccentColor provides accent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorScheme.background)
            ) {
                content()
            }
        }
    }
}

/** User-chosen accent (widget, player seek bar, highlights). */
val LocalAccentColor = staticCompositionLocalOf { Color(0xFF3B82F6) }
