package com.g1.booklog.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** 촬영 화면의 어두운 바탕 */
internal val CaptureBlack = Color(0xFF101413)

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** 어두운 단계에서는 상태 표시줄과 내비게이션 글씨를 밝게 바꾸고, 벗어나면 되돌린다. */
@Composable
internal fun DarkSystemBars(dark: Boolean) {
    val view = LocalView.current
    DisposableEffect(dark) {
        val window = view.context.activity()?.window
        if (!dark || window == null) return@DisposableEffect onDispose { }
        val bars = WindowCompat.getInsetsController(window, view)
        val status = bars.isAppearanceLightStatusBars
        val navigation = bars.isAppearanceLightNavigationBars
        @Suppress("DEPRECATION") val color = window.statusBarColor
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        @Suppress("DEPRECATION")
        window.statusBarColor = CaptureBlack.toArgb()
        onDispose {
            bars.isAppearanceLightStatusBars = status
            bars.isAppearanceLightNavigationBars = navigation
            @Suppress("DEPRECATION")
            window.statusBarColor = color
        }
    }
}

/**
 * 책을 맞추는 네 모서리 프레임. 열릴 때 안쪽에서 펼쳐지고, 가만히 숨 쉬듯 움직이다가
 * 찍는 순간([snapped]) 조여 든다.
 */
@Composable
internal fun BookFrame(snapped: Boolean, modifier: Modifier = Modifier) {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        open.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow))
    }
    val breath by rememberInfiniteTransition(label = "frame").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath"
    )
    val snap by animateFloatAsState(
        if (snapped) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "snap"
    )
    val color = if (snapped) MaterialTheme.colorScheme.primaryContainer else Color.White
    Canvas(modifier.fillMaxSize()) {
        val inset = 20.dp.toPx() + (1f - open.value) * 56.dp.toPx() +
            breath * 4.dp.toPx() * (1f - snap) + snap * 18.dp.toPx()
        val arm = 34.dp.toPx()
        val r = 16.dp.toPx()
        val l = inset; val t = inset
        val right = size.width - inset; val b = size.height - inset
        val path = Path().apply {
            moveTo(l, t + arm); lineTo(l, t + r); quadraticBezierTo(l, t, l + r, t); lineTo(l + arm, t)
            moveTo(right - arm, t); lineTo(right - r, t); quadraticBezierTo(right, t, right, t + r); lineTo(right, t + arm)
            moveTo(right, b - arm); lineTo(right, b - r); quadraticBezierTo(right, b, right - r, b); lineTo(right - arm, b)
            moveTo(l + arm, b); lineTo(l + r, b); quadraticBezierTo(l, b, l, b - r); lineTo(l, b - arm)
        }
        val alpha = open.value.coerceIn(0f, 1f)
        // 밝은 종이 위에서도 보이도록 옅은 그림자를 먼저 깐다
        drawPath(path, Color.Black.copy(alpha = 0.35f * alpha), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, color.copy(alpha = alpha), style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** 숫자가 바뀌면 위로 굴러 넘어가는 개수 */
@Composable
internal fun RollingCount(count: Int, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified) {
    AnimatedContent(
        count,
        transitionSpec = {
            val up = if (targetState > initialState) 1 else -1
            (slideInVertically { it * up } + fadeIn()) togetherWith (slideOutVertically { -it * up } + fadeOut())
        },
        label = "count"
    ) { Text("$it", style = style, color = color) }
}

/** 다 담았을 때 원이 튀어 오르고 체크가 그려진다. 끝나면 [onEnd]를 부른다. */
@Composable
internal fun SavedCheck(message: String, onEnd: () -> Unit) {
    val pop = remember { Animatable(0f) }
    val draw = remember { Animatable(0f) }
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(Unit) {
        draw.animateTo(1f, tween(380, delayMillis = 160, easing = FastOutSlowInEasing))
        kotlinx.coroutines.delay(420)
        end()
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            // 끝나기 전에 뒤의 버튼이 다시 눌리지 않게 한다
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        Arrangement.Center, Alignment.CenterHorizontally
    ) {
        Box(Modifier.scale(pop.value).size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) {
            val tick = MaterialTheme.colorScheme.onPrimary
            Canvas(Modifier.fillMaxSize()) {
                val full = Path().apply {
                    moveTo(size.width * 0.29f, size.height * 0.52f)
                    lineTo(size.width * 0.44f, size.height * 0.66f)
                    lineTo(size.width * 0.72f, size.height * 0.37f)
                }
                val part = Path()
                PathMeasure().apply { setPath(full, false) }.let { it.getSegment(0f, it.length * draw.value, part, true) }
                drawPath(part, tick, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
    }
}
