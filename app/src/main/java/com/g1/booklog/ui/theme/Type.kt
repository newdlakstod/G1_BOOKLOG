package com.g1.booklog.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import com.g1.booklog.R

/** 책 제목과 모은 문장에 쓰는 명조. 한글 2,350자만 담아 용량을 줄였고, 없는 글자는 휴대폰 글꼴로 나온다. */
val BookSerif = FontFamily(
    Font(R.font.gowun_batang_regular, FontWeight.Normal),
    Font(R.font.gowun_batang_bold, FontWeight.Bold)
)

private fun serif(size: Int, line: Int, weight: FontWeight = FontWeight.Bold) =
    TextStyle(fontFamily = BookSerif, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = (-0.2).sp)

private fun sans(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontFamily = FontFamily.Default, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

val Typography = Typography(
    displayLarge = serif(44, 52),
    displayMedium = serif(36, 44),
    displaySmall = serif(30, 38),
    headlineLarge = serif(28, 36),
    headlineMedium = serif(24, 32),
    headlineSmall = serif(21, 29),
    titleLarge = serif(20, 28),
    titleMedium = sans(16, 24, FontWeight.SemiBold),
    titleSmall = sans(14, 20, FontWeight.SemiBold),
    bodyLarge = sans(16, 24, FontWeight.Normal),
    bodyMedium = sans(14, 21, FontWeight.Normal),
    bodySmall = sans(13, 18, FontWeight.Normal),
    labelLarge = sans(14, 20, FontWeight.SemiBold),
    labelMedium = sans(13, 18, FontWeight.Medium),
    labelSmall = sans(12, 16, FontWeight.Medium)
)

/** 모은 문장을 읽는 글씨 */
val QuoteStyle = serif(17, 29, FontWeight.Normal).copy(
    // 낱말 가운데서 줄이 끊기지 않게 한다 (지원하는 Android에서만)
    lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase)
)
