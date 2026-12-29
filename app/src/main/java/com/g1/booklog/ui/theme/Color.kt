package com.g1.booklog.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.g1.booklog.data.model.ReadingStatus

// 종이(베이지) 바탕에 먹색 글, 청록 잉크 하나. 글자로 쓰는 색은 바탕과 대비 4.5:1을 넘긴다.
// 정하지 않은 색은 Material 기본 보라색으로 나오므로 빠짐없이 정한다.
internal val LightColors = lightColorScheme(
    primary = Color(0xFF1F6B62),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E6E0),
    onPrimaryContainer = Color(0xFF103F39),
    inversePrimary = Color(0xFF7CCABD),
    secondary = Color(0xFF3F6078),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE6EC),
    onSecondaryContainer = Color(0xFF1F3645),
    tertiary = Color(0xFFAB463D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF7DDD6),
    onTertiaryContainer = Color(0xFF5E211B),
    background = Color(0xFFF6F2E9),
    onBackground = Color(0xFF24231F),
    surface = Color(0xFFFFFDF8),
    onSurface = Color(0xFF24231F),
    surfaceVariant = Color(0xFFECE6D9),
    onSurfaceVariant = Color(0xFF656052),
    surfaceTint = Color(0xFF1F6B62),
    surfaceBright = Color(0xFFFFFDF8),
    surfaceDim = Color(0xFFE4DECF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFDF8),
    surfaceContainer = Color(0xFFFFFDF8),
    surfaceContainerHigh = Color(0xFFFAF6ED),
    surfaceContainerHighest = Color(0xFFECE6D9),
    inverseSurface = Color(0xFF2E2D28),
    inverseOnSurface = Color(0xFFF6F2E9),
    outline = Color(0xFF8B8575),
    outlineVariant = Color(0xFFDDD6C7),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF601410),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF7CCABD),
    onPrimary = Color(0xFF07332E),
    primaryContainer = Color(0xFF23423D),
    onPrimaryContainer = Color(0xFFC6E8E1),
    inversePrimary = Color(0xFF1F6B62),
    secondary = Color(0xFF9DBFD4),
    onSecondary = Color(0xFF16303F),
    secondaryContainer = Color(0xFF2A3B47),
    onSecondaryContainer = Color(0xFFD5E5EF),
    tertiary = Color(0xFFF0A79C),
    onTertiary = Color(0xFF4E1A14),
    tertiaryContainer = Color(0xFF4B2F2B),
    onTertiaryContainer = Color(0xFFFADBD5),
    background = Color(0xFF141716),
    onBackground = Color(0xFFEFEAE0),
    surface = Color(0xFF1D2120),
    onSurface = Color(0xFFEFEAE0),
    surfaceVariant = Color(0xFF2A2F2D),
    onSurfaceVariant = Color(0xFFB4B0A5),
    surfaceTint = Color(0xFF7CCABD),
    surfaceBright = Color(0xFF343A38),
    surfaceDim = Color(0xFF101312),
    surfaceContainerLowest = Color(0xFF101312),
    surfaceContainerLow = Color(0xFF1D2120),
    surfaceContainer = Color(0xFF1D2120),
    surfaceContainerHigh = Color(0xFF242928),
    surfaceContainerHighest = Color(0xFF2A2F2D),
    inverseSurface = Color(0xFFEFEAE0),
    inverseOnSurface = Color(0xFF24231F),
    outline = Color(0xFF8D897E),
    outlineVariant = Color(0xFF363B39),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF6E2B27),
    onErrorContainer = Color(0xFFF9DEDC),
)

/** 촬영 화면의 형광펜 색 */
val AccentPeach = Color(0xFFEC8F8D)

/** 별점과 상태 표시에 쓰는 색 */
val ReadingStatus.ink: Color
    @Composable @ReadOnlyComposable get() = when (this) {
        ReadingStatus.WANT_TO_READ -> MaterialTheme.colorScheme.secondary
        ReadingStatus.READING -> MaterialTheme.colorScheme.primary
        ReadingStatus.COMPLETED -> MaterialTheme.colorScheme.tertiary
    }

val ReadingStatus.wash: Color
    @Composable @ReadOnlyComposable get() = when (this) {
        ReadingStatus.WANT_TO_READ -> MaterialTheme.colorScheme.secondaryContainer
        ReadingStatus.READING -> MaterialTheme.colorScheme.primaryContainer
        ReadingStatus.COMPLETED -> MaterialTheme.colorScheme.tertiaryContainer
    }
