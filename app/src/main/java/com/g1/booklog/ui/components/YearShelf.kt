package com.g1.booklog.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.g1.booklog.ui.theme.Clay
import com.g1.booklog.ui.theme.CoverColors
import com.g1.booklog.ui.theme.Oat
import kotlin.math.sin
import kotlin.random.Random

private const val SHELF_HEIGHT = 76f
private const val THICKEST = 11f
private const val THINNEST = 3f
private const val LEAN = 8f

/** 책장에 꽂힌 책등 하나. 길이는 모두 dp */
internal data class Spine(val x: Float, val width: Float, val height: Float, val lean: Float, val color: Int, val bands: Int)

/**
 * 한 달치 책을 [room] 너비에 꽂는다. 높이, 두께, 색은 제각각이지만 [seed]가 같으면 늘 같은 모양이다.
 * 많이 읽은 달은 책이 얇아지고, 가장 얇게 해도 다 못 꽂으면 꽂을 수 있는 만큼만 그린다.
 */
internal fun shelve(count: Int, room: Float, seed: Int): List<Spine> {
    val shown = count.coerceIn(0, (room / THINNEST).toInt())
    if (shown == 0) return emptyList()
    val random = Random(seed)
    val most = (room / shown).coerceAtMost(THICKEST)
    val widths = List(shown) { (most * (0.8f + random.nextFloat() * 0.2f)).coerceAtLeast(minOf(most, THINNEST)) }
    val heights = List(shown) { SHELF_HEIGHT * (0.74f + random.nextFloat() * 0.24f) }
    // 자리가 남으면 가끔 마지막 책이 옆 책에 기댄다
    val slip = heights.last() * sin(Math.toRadians(LEAN.toDouble())).toFloat()
    val leans = shown > 1 && widths.sum() + slip <= room && random.nextFloat() < 0.5f
    var x = (room - widths.sum() - if (leans) slip else 0f) / 2
    var color = -1
    return List(shown) { i ->
        // 같은 색이 나란히 서지 않게 한다
        color = if (color < 0) random.nextInt(CoverColors.size) else (color + 1 + random.nextInt(CoverColors.size - 1)) % CoverColors.size
        val last = leans && i == shown - 1
        if (last) x += slip
        Spine(x, widths[i], heights[i], if (last) LEAN else 0f, color, random.nextInt(3)).also { x += widths[i] }
    }
}

/** 한 해 동안 읽은 책이 달마다 꽂힌 두 칸짜리 책장. [month]는 이번 달(0부터), 지난해면 -1 */
@Composable
fun YearShelf(counts: List<Int>, year: Int, month: Int, entrance: Entrance, modifier: Modifier = Modifier) {
    Column(modifier) {
        counts.chunked(6).forEachIndexed { row, half ->
            Row(Modifier.fillMaxWidth().padding(top = if (row == 0) 4.dp else 14.dp)) {
                half.forEachIndexed { i, count ->
                    val index = row * 6 + i
                    val now = index == month
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.fillMaxWidth().height(SHELF_HEIGHT.dp)) {
                            val side = 3f
                            shelve(count, size.width / density - side * 2, year * 12 + index).forEachIndexed { n, spine ->
                                val p = entrance.progress(4 + index / 2 + n)
                                if (p <= 0f) return@forEachIndexed
                                val w = spine.width.dp.toPx()
                                val h = spine.height.dp.toPx()
                                val left = (side + spine.x).dp.toPx()
                                val top = size.height - h - (1f - p) * 36.dp.toPx()
                                val gap = minOf(1.dp.toPx(), w * 0.2f)
                                rotate(-spine.lean, Offset(left, top + h)) {
                                    drawRoundRect(
                                        if (now) Clay else CoverColors[spine.color],
                                        Offset(left, top), Size(w - gap, h), CornerRadius(minOf(2.dp.toPx(), w / 4)), alpha = p
                                    )
                                    // 책등의 띠. 모양은 책마다 다르다
                                    val lines = when (spine.bands) {
                                        0 -> listOf(0.1f, 0.88f)
                                        1 -> listOf(0.12f, 0.17f)
                                        else -> listOf(0.24f)
                                    }
                                    lines.forEach {
                                        drawRect(Oat, Offset(left, top + h * it), Size(w - gap, 1.2.dp.toPx()), alpha = p)
                                    }
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(5.dp).background(Oat))
                        Text(
                            "${index + 1}월",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (now) FontWeight.Bold else FontWeight.Normal,
                            color = if (now) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(
                            if (count > 0) "${count}권" else "",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
