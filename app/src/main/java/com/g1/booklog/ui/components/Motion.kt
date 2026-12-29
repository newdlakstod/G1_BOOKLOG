package com.g1.booklog.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

/** 화면 사이를 옮겨 다니는 표지에 필요한 범위. 화면 전환 밖에서는 null이다. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalScreenScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** [key]가 같은 표지끼리 화면이 바뀔 때 이어져 움직인다. null이면 아무 일도 하지 않는다. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedCover(key: String?): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val screen = LocalScreenScope.current ?: return this
    if (key == null) return this
    return with(shared) {
        this@sharedCover.sharedElement(
            rememberSharedContentState(key),
            screen,
            boundsTransform = { _: Rect, _: Rect -> spring(dampingRatio = 0.82f, stiffness = 320f) }
        )
    }
}

/** 처음 나타날 때 아래에서 차례로 떠오른다. 다시 돌아왔을 때는 되풀이하지 않는다. */
fun Modifier.riseIn(index: Int = 0): Modifier = composed {
    var played by rememberSaveable { mutableStateOf(false) }
    val rise = remember { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!played) {
            played = true
            val wait = if (index < 10) 40 * index else 0
            rise.animateTo(1f, tween(420, delayMillis = wait, easing = FastOutSlowInEasing))
        }
    }
    graphicsLayer {
        alpha = rise.value
        translationY = (1f - rise.value) * 24.dp.toPx()
    }
}

/** 누르는 동안 살짝 눌려 들어간다. */
fun Modifier.pressable(): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (pressed) 0.96f else 1f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "press"
    )
    graphicsLayer { scaleX = scale; scaleY = scale }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            pressed = true
            waitForUpOrCancellation()
            pressed = false
        }
    }
}

/** 화면에 들어오면 0에서 [target]까지 자란다. */
@Composable
fun growTo(target: Float, delayMillis: Int = 0): State<Float> {
    var shown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    return animateFloatAsState(
        if (shown) target else 0f,
        tween(800, delayMillis, FastOutSlowInEasing), label = "grow"
    )
}

/** 0부터 세어 올라가는 숫자 */
@Composable
fun CountUp(value: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val shown by growTo(value.toFloat())
    Text(Math.round(shown).toString(), modifier, style = style, color = color)
}
