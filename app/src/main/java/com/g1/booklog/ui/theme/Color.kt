package com.g1.booklog.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.g1.booklog.data.model.ReadingStatus

// 브랜드
val Forest = Color(0xFF174934)   // 로고, 주요 버튼, 활성 탭
val Sage   = Color(0xFF6B8270)   // 보조 버튼, 카테고리, 독서 통계
val Oat    = Color(0xFFD4BD94)   // 책갈피, 필사 하이라이트, 강조
val Clay   = Color(0xFFBF735C)   // 포인트. 목표를 넘긴 만큼처럼 눈에 띄어야 하는 곳에만 쓴다

// 화면
val Ivory         = Color(0xFFF5F0E7)   // 전체 배경
val Surface       = Color(0xFFFFFCF6)   // 카드, 입력창, 팝업
val Selected      = Color(0xFFE5EBE2)   // 선택된 항목
val Border        = Color(0xFFDED9CE)   // 구분선, 카드 테두리
val Ink           = Color(0xFF292D28)   // 본문, 제목
val TextSecondary = Color(0xFF6E736B)   // 날짜, 저자, 부가 정보
val Error         = Color(0xFFAB6353)   // 삭제, 오류, 경고

// 팔레트에서 끌어낸 색
val OatDeep     = Color(0xFF7D6437)   // 오트는 밝아서 글자로 읽히지 않는다. 글자에는 이 색을 쓴다
val FieldBorder = Color(0xFFBDB6A7)   // 입력창 테두리
val Track       = Color(0xFFEBE5D8)   // 막대 바탕, 표지 자리

// 어두운 화면
val ForestDark        = Color(0xFF93B8A0)
val OnForestDark      = Color(0xFF10261B)
val SageDark          = Color(0xFFAABBAD)
val BackgroundDark    = Color(0xFF171B18)
val SurfaceDark       = Color(0xFF212622)
val SelectedDark      = Color(0xFF2C4035)
val BorderDark        = Color(0xFF3A413B)
val FieldBorderDark   = Color(0xFF5A625B)
val TrackDark         = Color(0xFF2C322D)
val TextSecondaryDark = Color(0xFFACB1A7)
val ErrorDark         = Color(0xFFDE9A89)

// 읽기 상태. 밝은 화면과 어두운 화면에서 색이 달라 테마에서 가져온다
val StatusWantToRead: Color @Composable get() = MaterialTheme.colorScheme.tertiary
val StatusReading: Color    @Composable get() = MaterialTheme.colorScheme.primary
val StatusCompleted: Color  @Composable get() = MaterialTheme.colorScheme.secondary

val StarColor = Oat

// 표지가 없는 책
val CoverColors = listOf(
    Forest, Sage, OatDeep, Color(0xFF3D6B52), Color(0xFF4F5D52), Color(0xFF8A7448)
)

/** 상태 표시와 통계 칸의 바탕색과 글자색 */
class Tone(val container: Color, val content: Color)

@Composable
fun statusTone(status: ReadingStatus): Tone {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (status) {
        ReadingStatus.WANT_TO_READ -> if (dark) Tone(Color(0xFF39311F), Oat) else Tone(Color(0xFFEFE6D4), Color(0xFF6E5730))
        ReadingStatus.READING      -> Tone(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
        ReadingStatus.COMPLETED    -> if (dark) Tone(Color(0xFF2A352D), SageDark) else Tone(Color(0xFFDFE5DB), Color(0xFF3F5446))
    }
}

/** 책 상세 위쪽에 은은하게 깔리는 색 */
val HeroTint: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF262B26) else Color(0xFFEAE2D1)
