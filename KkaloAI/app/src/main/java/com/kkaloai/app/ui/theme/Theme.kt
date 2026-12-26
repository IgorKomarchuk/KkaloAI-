package com.kkaloai.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFB6F57E),
    onPrimary = Color(0xFF103C30),
    primaryContainer = Color(0xFF214536),
    onPrimaryContainer = Color(0xFFDBF8E6),
    secondary = Color(0xFF92DBBD),
    secondaryContainer = Color(0xFF223E33),
    onSecondaryContainer = Color(0xFFDBF4E7),
    tertiary = Color(0xFF91D3F5),
    tertiaryContainer = Color(0xFF19313E),
    onTertiaryContainer = Color(0xFFAAE4FF),
    background = Color(0xFF0E1915),
    onBackground = Color(0xFFF3FAF6),
    surface = Color(0xFF1C2B25),
    onSurface = Color(0xFFF3FAF6),
    surfaceVariant = Color(0xFF293D34),
    onSurfaceVariant = Color(0xFFB9CEC3),
    surfaceContainer = Color(0xFF1C2B25),
    surfaceContainerLow = Color(0xFF172620),
    surfaceContainerHigh = Color(0xFF263B31),
    surfaceContainerHighest = Color(0xFF2B4138),
    outlineVariant = Color(0xFF385247)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF087454),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDAF4E5),
    onPrimaryContainer = Color(0xFF104C3C),
    secondary = Color(0xFF225946),
    secondaryContainer = Color(0xFFE2F3E8),
    onSecondaryContainer = Color(0xFF103F32),
    tertiary = Color(0xFF166490),
    tertiaryContainer = Color(0xFFE4F2FB),
    onTertiaryContainer = Color(0xFF155578),
    background = Color(0xFFF6F8F4),
    onBackground = Color(0xFF152C24),
    surface = Color.White,
    onSurface = Color(0xFF152C24),
    surfaceVariant = Color(0xFFEAF1EB),
    onSurfaceVariant = Color(0xFF4C6459),
    surfaceContainer = Color(0xFFF1F5EF),
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color(0xFFECF3ED),
    surfaceContainerHighest = Color(0xFFEAF1EB),
    outlineVariant = Color(0xFFDDE7DF)
)

@Composable
fun KkaloAiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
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
        content = content
    )
}
