package com.g1.booklog.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.g1.booklog.ui.theme.BookSerif

private val clothColors = listOf(
    Color(0xFF2F6F66), Color(0xFF3F6078), Color(0xFF7A3E38),
    Color(0xFF4A4E69), Color(0xFF6B6137), Color(0xFF2C4A52)
)

private fun clothOf(title: String) = clothColors[title.hashCode().and(0x7FFFFFFF) % clothColors.size]

/** 책 표지. 책등 쪽에 옅은 그늘을 넣어 종이책처럼 보이게 하고, 표지가 없으면 제목으로 표지를 만든다. */
@Composable
fun BookCover(
    title: String,
    url: String,
    modifier: Modifier = Modifier,
    corner: Dp = 6.dp,
    elevation: Dp = 6.dp
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .shadow(elevation, shape)
            .clip(shape)
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.16f),
                        0.035f to Color.White.copy(alpha = 0.12f),
                        0.06f to Color.Black.copy(alpha = 0.12f),
                        0.10f to Color.Transparent
                    )
                )
            }
    ) {
        ClothCover(title)
        if (url.isNotEmpty()) AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(url)
                // 작은 표지에서 큰 표지로 넘어갈 때 비어 보이지 않게 먼저 받은 그림을 깔아 둔다
                .memoryCacheKey(url).placeholderMemoryCacheKey(url).build(),
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun ClothCover(title: String) {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(clothOf(title)).clearAndSetSemantics { contentDescription = title }
    ) {
        val size = with(LocalDensity.current) { (maxWidth * 0.135f).toSp() }
        val inset = maxWidth * 0.14f
        if (maxWidth < 56.dp) Text(
            title.take(1),
            Modifier.align(Alignment.Center),
            color = Color.White,
            style = TextStyle(fontFamily = BookSerif, fontWeight = FontWeight.Bold, fontSize = size * 2.6f)
        ) else {
            Text(
                title,
                Modifier.padding(start = inset, end = inset * 0.6f, top = inset),
                color = Color.White,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = BookSerif, fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size * 1.35f)
            )
            Box(
                Modifier.align(Alignment.BottomStart).padding(start = inset, bottom = inset)
                    .size(maxWidth * 0.2f, 1.5.dp).background(Color.White.copy(alpha = 0.7f))
            )
        }
    }
}

private val tints = mutableStateMapOf<String, Color>()

/** 표지에서 뽑은 대표색. 색이 나오기 전이나 표지가 없으면 제목으로 정한 색을 준다. */
@Composable
fun coverTint(title: String, url: String): Color {
    val context = LocalContext.current
    LaunchedEffect(url) {
        if (url.isEmpty() || url in tints) return@LaunchedEffect
        val result = context.imageLoader.execute(
            ImageRequest.Builder(context).data(url).size(48).allowHardware(false).build()
        )
        (result.drawable as? BitmapDrawable)?.bitmap?.let { tints[url] = it.mainColor() }
    }
    return tints[url] ?: clothOf(title)
}

/** 선명한 점에 무게를 더 주어 평균한 색 */
private fun Bitmap.mainColor(): Color {
    val small = Bitmap.createScaledBitmap(this, 12, 12, true)
    val hsv = FloatArray(3)
    var r = 0f; var g = 0f; var b = 0f; var sum = 0f
    for (x in 0 until 12) for (y in 0 until 12) {
        val c = small.getPixel(x, y)
        android.graphics.Color.colorToHSV(c, hsv)
        val w = 0.08f + hsv[1] * hsv[2]
        r += android.graphics.Color.red(c) * w
        g += android.graphics.Color.green(c) * w
        b += android.graphics.Color.blue(c) * w
        sum += w * 255f
    }
    // 검은 표지의 색이 바탕에 번지면 때 묻은 듯 보여, 밝기와 선명함을 조금 올린다
    android.graphics.Color.colorToHSV(Color(r / sum, g / sum, b / sum).toArgb(), hsv)
    if (hsv[1] > 0.08f) hsv[1] = hsv[1].coerceAtLeast(0.32f)
    hsv[2] = hsv[2].coerceAtLeast(0.62f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}
