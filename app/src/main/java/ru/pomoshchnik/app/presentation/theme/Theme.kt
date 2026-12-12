package ru.pomoshchnik.app.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ru.pomoshchnik.app.domain.model.AppThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E3A5F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E3F8),
    onPrimaryContainer = Color(0xFF0A1D37),
    secondary = Color(0xFF475D77),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE5F2),
    onSecondaryContainer = Color(0xFF152538),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF181C20),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181C20),
    surfaceVariant = Color(0xFFE7ECF3),
    onSurfaceVariant = Color(0xFF424A54),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF0A2547),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFD6E3F8),
    secondary = Color(0xFFB4C6DD),
    onSecondary = Color(0xFF1F3147),
    secondaryContainer = Color(0xFF33475F),
    onSecondaryContainer = Color(0xFFDCE5F2),
    background = Color(0xFF111418),
    onBackground = Color(0xFFE2E6EC),
    surface = Color(0xFF171B20),
    onSurface = Color(0xFFE2E6EC),
    surfaceVariant = Color(0xFF252B33),
    onSurfaceVariant = Color(0xFFC2C9D2),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

@Composable
fun PomoshchnikTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        content = content
    )
}
