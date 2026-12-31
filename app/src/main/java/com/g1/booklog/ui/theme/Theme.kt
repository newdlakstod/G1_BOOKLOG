package com.g1.booklog.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary                = Forest,
    onPrimary              = Surface,
    primaryContainer       = Selected,
    onPrimaryContainer     = Forest,
    secondary              = Sage,
    onSecondary            = Surface,
    secondaryContainer     = Selected,
    onSecondaryContainer   = Forest,
    tertiary               = OatDeep,
    onTertiary             = Surface,
    background             = Ivory,
    onBackground           = Ink,
    surface                = Surface,
    onSurface              = Ink,
    surfaceVariant         = Track,
    onSurfaceVariant       = TextSecondary,
    surfaceTint            = Surface,
    surfaceContainerLowest = Surface,
    surfaceContainerLow    = Surface,
    surfaceContainer       = Surface,
    surfaceContainerHigh   = Surface,
    surfaceContainerHighest= Track,
    outline                = FieldBorder,
    outlineVariant         = Border,
    error                  = Error,
    onError                = Surface
)

private val DarkColorScheme = darkColorScheme(
    primary                = ForestDark,
    onPrimary              = OnForestDark,
    primaryContainer       = SelectedDark,
    onPrimaryContainer     = Ivory,
    secondary              = SageDark,
    onSecondary            = OnForestDark,
    secondaryContainer     = SelectedDark,
    onSecondaryContainer   = Ivory,
    tertiary               = Oat,
    onTertiary             = OnForestDark,
    background             = BackgroundDark,
    onBackground           = Ivory,
    surface                = SurfaceDark,
    onSurface              = Ivory,
    surfaceVariant         = TrackDark,
    onSurfaceVariant       = TextSecondaryDark,
    surfaceTint            = SurfaceDark,
    surfaceContainerLowest = SurfaceDark,
    surfaceContainerLow    = SurfaceDark,
    surfaceContainer       = SurfaceDark,
    surfaceContainerHigh   = SurfaceDark,
    surfaceContainerHighest= TrackDark,
    outline                = FieldBorderDark,
    outlineVariant         = BorderDark,
    error                  = ErrorDark,
    onError                = OnForestDark
)

/** 입력창 바탕을 카드와 같은 색으로 둔다 */
@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    errorContainerColor = MaterialTheme.colorScheme.surface
)

@Composable
fun BookLogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
