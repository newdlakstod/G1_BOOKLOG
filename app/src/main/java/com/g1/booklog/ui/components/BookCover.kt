package com.g1.booklog.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.g1.booklog.data.model.Book
import com.g1.booklog.ui.theme.CoverColors
import com.g1.booklog.ui.theme.Surface

/** 표지의 가로 ÷ 세로 */
const val COVER_RATIO = 0.67f

/** 책등 쪽은 각지고 펼치는 쪽은 둥글다 */
val CoverShape = RoundedCornerShape(topStart = 3.dp, topEnd = 8.dp, bottomEnd = 8.dp, bottomStart = 3.dp)

/** 책 한 권의 표지. 그림이 있으면 그림을, 없으면 제목과 저자를 넣은 표지를 그린다 */
@Composable
fun BookCover(book: Book, modifier: Modifier = Modifier, elevation: Dp = 6.dp) {
    val framed = modifier.shadow(elevation, CoverShape).clip(CoverShape)
    if (book.coverImageUrl.isEmpty()) {
        BookCoverPlaceholder(book.title, framed, book.author)
        return
    }
    val context = LocalContext.current
    val request = remember(book.coverImageUrl) {
        // 같은 열쇠를 써서, 다른 크기로 이미 읽은 표지가 있으면 그것부터 보여 준다
        ImageRequest.Builder(context).data(book.coverImageUrl)
            .memoryCacheKey(book.coverImageUrl).placeholderMemoryCacheKey(book.coverImageUrl).build()
    }
    AsyncImage(request, contentDescription = book.title, modifier = framed, contentScale = ContentScale.Crop)
}

private val betweenHangul = Regex("(?<=[가-힣])(?=[가-힣])")

/** 그림이 없는 책의 표지. 글자도 그림의 일부라 표지 크기에 맞춰 커지고 작아진다 */
@Composable
fun BookCoverPlaceholder(title: String, modifier: Modifier = Modifier, author: String = "") {
    val color = CoverColors[title.hashCode().and(0x7FFFFFFF) % CoverColors.size]
    val measurer = rememberTextMeasurer()
    // 낱말 가운데에서 줄이 바뀌지 않게 한다
    val words = remember(title) { title.replace(betweenHangul, "\u2060") }
    Box(
        modifier
            .clip(CoverShape)
            .background(color)
            .semantics { contentDescription = title }
            .drawWithCache {
                val w = size.width
                val h = size.height
                val line = h * 0.74f
                val spine = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.08f),
                    0.45f to Color.White.copy(alpha = 0.2f),
                    1f to Color.Black.copy(alpha = 0.2f),
                    endX = w * 0.07f
                )
                val showText = w >= 56.dp.toPx()
                val fontPx = w * 0.1f + 4.dp.toPx()
                val left = w * 0.14f
                val textWidth = (w * 0.78f).toInt().coerceAtLeast(1)
                fun style(px: Float, weight: FontWeight) = TextStyle(
                    color = Surface, fontFamily = FontFamily.Serif, fontWeight = weight,
                    fontSize = px.toSp(), lineHeight = (px * 1.35f).toSp()
                )
                val titleText = if (showText) measurer.measure(
                    words, style(fontPx, FontWeight.SemiBold), TextOverflow.Ellipsis,
                    maxLines = ((line - left) / (fontPx * 1.35f)).toInt().coerceIn(1, 5),
                    constraints = Constraints(maxWidth = textWidth)
                ) else null
                val authorText = if (showText && author.isNotBlank()) measurer.measure(
                    author, style(maxOf(fontPx * 0.68f, 9.dp.toPx()), FontWeight.Normal), TextOverflow.Ellipsis,
                    maxLines = 1, constraints = Constraints(maxWidth = textWidth)
                ) else null
                onDrawBehind {
                    drawRect(spine, size = Size(w * 0.07f, h))
                    drawRect(Surface.copy(alpha = 0.4f), Offset(left, line), Size(w * 0.78f, 1.dp.toPx()))
                    titleText?.let { drawText(it, topLeft = Offset(left, w * 0.12f)) }
                    authorText?.let { drawText(it, topLeft = Offset(left, (line + h - it.size.height) / 2)) }
                }
            }
    )
}

