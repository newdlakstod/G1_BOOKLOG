package com.g1.booklog.ui.components

import kotlin.math.abs
import com.g1.booklog.ui.theme.icon
import com.g1.booklog.data.model.ReadingStatus
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.g1.booklog.ui.theme.Error
import com.g1.booklog.ui.theme.Forest
import com.g1.booklog.ui.theme.Oat
import com.g1.booklog.ui.theme.OatDeep
import com.g1.booklog.ui.theme.Sage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private val EaseOut = CubicBezierEasing(0.2f, 0.8f, 0.3f, 1f)
private const val RISE_MS = 380f
/** 고른 칸이 다른 칸보다 넓은 정도 */
private const val WIDE = 1.8f
private const val STEP_MS = 45f

/** 탭 한 칸. 아이콘이 있으면 고른 칸에서만 글자를 함께 보여 준다 */
class PillTab(val label: String, val icon: ImageVector? = null, val count: Int? = null)

fun ReadingStatus.tab(count: Int? = null) = PillTab(label, icon, count)

/** 고른 칸이 넓어지고 그 표시가 미끄러지는 탭 */
@Composable
fun PillTabs(tabs: List<PillTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val moving by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.8f, stiffness = 420f), label = "pill")
    val at = moving.coerceIn(0f, tabs.lastIndex.toFloat())
    BoxWithConstraints(
        modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp)
    ) {
        val unit = maxWidth / (tabs.size - 1 + WIDE)
        Box(
            Modifier
                .graphicsLayer { translationX = at * unit.toPx() }
                .width(unit * WIDE).height(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
        )
        Row(Modifier.selectableGroup()) {
            tabs.forEachIndexed { i, tab ->
                val on = i == selected
                val color by animateColorAsState(
                    if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "pillText"
                )
                val near = (1f - abs(i - at)).coerceAtLeast(0f)
                Row(
                    Modifier.width(unit * (1f + (WIDE - 1f) * near)).height(40.dp).clip(CircleShape)
                        .selectable(on, role = Role.Tab) { onSelect(i) }
                        .clearAndSetSemantics {
                            contentDescription = if (tab.count == null) tab.label else "${tab.label} ${tab.count}권"
                            this.selected = on
                            role = Role.Tab
                            onClick { onSelect(i); true }
                        },
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tab.icon?.let { Icon(it, null, tint = color, modifier = Modifier.size(20.dp)) }
                    val text = listOfNotNull(tab.label.takeIf { on || tab.icon == null }, tab.count?.toString()).joinToString(" ")
                    if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** 화면이 처음 열릴 때 항목들이 차례로 올라오게 하는 시계. 되돌아온 화면에서는 다시 움직이지 않는다 */
class Entrance internal constructor(private val scope: CoroutineScope, played: Boolean) {
    internal val clock = Animatable(if (played) END else 0f)
    internal var round by mutableIntStateOf(0)

    /** 지금부터 새로 나타나는 항목만 다시 올라오게 한다 */
    fun restart() {
        round++
        scope.launch { clock.snapTo(0f); run() }
    }

    internal suspend fun run() { clock.animateTo(END, tween((END - clock.value).toInt(), easing = LinearEasing)) }

    internal fun progress(index: Int): Float =
        EaseOut.transform(((clock.value - index.coerceAtMost(16) * STEP_MS) / RISE_MS).coerceIn(0f, 1f))

    internal companion object { const val END = 1600f }
}

@Composable
fun rememberEntrance(): Entrance {
    val scope = rememberCoroutineScope()
    var played by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { Entrance(scope, played) }
    LaunchedEffect(entrance) { played = true; entrance.run() }
    return entrance
}

/** [index]번째로 아래에서 올라온다. [from]이 음수면 위에서 내려온다 */
@Composable
fun Modifier.riseIn(entrance: Entrance, index: Int, from: Dp = 22.dp): Modifier {
    val round = remember { entrance.round }
    return graphicsLayer {
        val p = if (round == entrance.round) entrance.progress(index) else 1f
        alpha = p
        translationY = (1f - p) * from.toPx()
    }
}

/** 달라진 자리의 숫자만 굴러가는 수 */
@Composable
fun RollingNumber(value: Int, style: TextStyle, modifier: Modifier = Modifier) {
    var before by remember { mutableIntStateOf(value) }
    val up = remember(value) { (value >= before).also { before = value } }
    val digits = value.toString()
    Row(modifier.clearAndSetSemantics { contentDescription = digits }) {
        digits.forEachIndexed { i, digit ->
            key(digits.length - i) {
                AnimatedContent(
                    digit,
                    transitionSpec = {
                        val way = if (up) 1 else -1
                        val move = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.8f, stiffness = 380f)
                        (slideInVertically(move) { it * way } + fadeIn()) togetherWith
                            (slideOutVertically(move) { -it * way } + fadeOut())
                    },
                    label = "digit"
                ) { Text(it.toString(), style = style) }
            }
        }
    }
}

/** 옮겨 적은 문장 왼쪽에 세우는 책갈피 색 막대 */
fun Modifier.quoteBar(): Modifier = this
    .drawBehind { drawRect(Oat, Offset(0f, 3.dp.toPx()), Size(3.dp.toPx(), size.height - 6.dp.toPx())) }
    .padding(start = 14.dp)

private val confetti = listOf(Forest, Oat, Sage, Error, OatDeep)

/** [origin]에서 종이 조각이 한 번 터진다. [shot]이 바뀔 때마다 터지고 0이면 아무것도 없다 */
@Composable
fun PaperBurst(shot: Int, origin: () -> Offset, modifier: Modifier = Modifier) {
    if (shot == 0) return
    val time = remember(shot) { Animatable(0f) }
    LaunchedEffect(shot) { time.animateTo(1f, tween(1600, easing = LinearEasing)) }
    if (time.value >= 1f) return
    Canvas(modifier.fillMaxSize()) {
        val start = origin()
        val out = EaseOut.transform((time.value / 0.4f).coerceAtMost(1f))
        val fall = ((time.value - 0.4f) / 0.6f).coerceAtLeast(0f).let { it * it }
        repeat(42) { i ->
            val angle = i * 2.399f
            val reach = (80 + i * 37 % 140).dp.toPx()
            val x = start.x + cos(angle) * reach * 1.1f * out - 60.dp.toPx() * out
            val y = start.y + (sin(angle) * reach - 40.dp.toPx()) * out + 260.dp.toPx() * fall
            rotate(i * 47f * out + i * 63f * fall, Offset(x, y)) {
                drawRoundRect(
                    confetti[i % confetti.size], Offset(x - 4.dp.toPx(), y - 6.dp.toPx()), Size(8.dp.toPx(), 12.dp.toPx()),
                    CornerRadius(2.dp.toPx()), alpha = 1f - fall
                )
            }
        }
    }
}
