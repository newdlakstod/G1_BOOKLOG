package com.g1.booklog.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.Book
import com.g1.booklog.ui.theme.Forest
import com.g1.booklog.ui.theme.Ivory
import com.g1.booklog.ui.theme.Oat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class Notice(val text: String, val book: Book?)

@Stable
class NoticeState {
    var current by mutableStateOf<Notice?>(null)
        private set

    /** 알림을 띄우고 사라질 때까지 기다린다. 앞선 알림이 있으면 바로 바꿔 띄운다 */
    suspend fun show(text: String, book: Book? = null, millis: Long = 2200) {
        val mine = Notice(text, book)
        current = mine
        try { delay(millis) } finally { if (current === mine) current = null }
    }
}

/** 위에서 작은 원으로 내려와 알약으로 펼쳐지는 알림. 화면을 덮는 Box의 위쪽 가운데에 둔다 */
@Composable
fun NoticePill(state: NoticeState, modifier: Modifier = Modifier) {
    val current = state.current
    // 사라지는 동안에도 내용을 보여 주려고 따로 들고 있는다
    var shown by remember { mutableStateOf<Notice?>(null) }
    val drop = remember { Animatable(0f) }
    val open = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    LaunchedEffect(current) {
        if (current == null) {
            open.animateTo(0f, tween(180))
            drop.animateTo(0f, tween(160))
            shown = null
        } else {
            shown = current
            check.snapTo(0f)
            launch { drop.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 500f)) }
            launch { delay(110); open.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 380f)) }
            delay(300)
            check.animateTo(1f, tween(260))
        }
    }
    val notice = shown ?: return
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Row(
        modifier
            .statusBarsPadding()
            .padding(top = 8.dp)
            .graphicsLayer {
                translationY = (drop.value - 1f) * 72.dp.toPx()
                alpha = drop.value.coerceIn(0f, 1f)
            }
            .clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = notice.text
            }
            .clip(CircleShape)
            .background(if (light) Forest else MaterialTheme.colorScheme.primaryContainer)
            // 높이만 한 원에서 내용 너비까지 가운데를 기준으로 펼쳐진다
            .layout { measurable, constraints ->
                val content = measurable.measure(constraints)
                val width = (content.height + (content.width - content.height) * open.value).toInt()
                    .coerceIn(content.height.coerceAtMost(constraints.maxWidth), constraints.maxWidth)
                layout(width, content.height) { content.place((width - content.width) / 2, 0) }
            }
            .graphicsLayer { alpha = open.value.coerceIn(0f, 1f) }
            .height(48.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        notice.book?.let { BookCover(it, Modifier.width(22.dp).aspectRatio(COVER_RATIO), elevation = 0.dp) }
        Column(Modifier.widthIn(max = 220.dp)) {
            Text(notice.text, style = MaterialTheme.typography.labelLarge, color = Ivory, maxLines = 1, overflow = TextOverflow.Ellipsis)
            notice.book?.let {
                Text(
                    it.title, style = MaterialTheme.typography.labelSmall, color = Ivory.copy(alpha = 0.8f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp)
                )
            }
        }
        Canvas(Modifier.size(18.dp)) {
            val a = Offset(size.width * 0.12f, size.height * 0.54f)
            val b = Offset(size.width * 0.4f, size.height * 0.8f)
            val c = Offset(size.width * 0.9f, size.height * 0.24f)
            val first = (check.value / 0.4f).coerceIn(0f, 1f)
            val second = ((check.value - 0.4f) / 0.6f).coerceIn(0f, 1f)
            if (first > 0f) drawLine(Oat, a, a + (b - a) * first, 2.dp.toPx(), StrokeCap.Round)
            if (second > 0f) drawLine(Oat, b, b + (c - b) * second, 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
