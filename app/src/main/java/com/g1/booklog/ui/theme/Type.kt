package com.g1.booklog.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** 앱에서 쓰는 글자 크기는 이 다섯 가지뿐이다. 화면에서 숫자로 직접 적지 않는다. */
object TextSize {
    /** 날짜, 상태 표시 같은 보조 글 */
    val Caption = 12.sp
    /** 지은이, 단추, 설명 */
    val Small = 14.sp
    /** 본문과 항목 제목 */
    val Body = 16.sp
    /** 화면과 책 제목 */
    val Title = 20.sp
    /** 통계의 큰 숫자 */
    val Number = 30.sp
}

private fun style(size: TextUnit, line: Int, weight: FontWeight) =
    TextStyle(fontFamily = FontFamily.Default, fontWeight = weight, fontSize = size, lineHeight = line.sp)

// 정하지 않은 항목은 Material 기본 크기로 나오므로 모두 적는다
val Typography = Typography(
    displayLarge = style(TextSize.Number, 38, FontWeight.Bold),
    displayMedium = style(TextSize.Number, 38, FontWeight.Bold),
    displaySmall = style(TextSize.Number, 38, FontWeight.Bold),
    headlineLarge = style(TextSize.Number, 38, FontWeight.Bold),
    headlineMedium = style(TextSize.Title, 28, FontWeight.Bold),
    headlineSmall = style(TextSize.Title, 28, FontWeight.SemiBold),
    titleLarge = style(TextSize.Title, 28, FontWeight.SemiBold),
    titleMedium = style(TextSize.Body, 24, FontWeight.SemiBold),
    titleSmall = style(TextSize.Body, 24, FontWeight.Medium),
    bodyLarge = style(TextSize.Body, 24, FontWeight.Normal),
    bodyMedium = style(TextSize.Body, 24, FontWeight.Normal),
    bodySmall = style(TextSize.Small, 20, FontWeight.Normal),
    labelLarge = style(TextSize.Small, 20, FontWeight.Medium),
    labelMedium = style(TextSize.Small, 20, FontWeight.Medium),
    labelSmall = style(TextSize.Caption, 16, FontWeight.Medium)
)
