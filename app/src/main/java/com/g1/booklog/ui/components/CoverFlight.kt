package com.g1.booklog.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.Book

/** 누른 표지가 다음 화면의 같은 책 자리로 날아가게 한다 */
class CoverFlight {
    internal class Spot(var book: Book) {
        var at: LayoutCoordinates? = null

        /** 화면에서의 자리. 절반 넘게 가려져 있으면 없는 것으로 본다 */
        fun rect(): Rect? {
            val c = at?.takeIf { it.isAttached } ?: return null
            val whole = c.findRootCoordinates().localBoundingBoxOf(c, clipBounds = false)
            val seen = c.boundsInRoot()
            return whole.takeIf { it.width > 0f && seen.width * seen.height > whole.width * whole.height * 0.5f }
        }
    }

    internal class Flight(val book: Book, val from: Rect, val origin: Spot)

    internal val spots = mutableListOf<Spot>()
    internal var current by mutableStateOf<Flight?>(null)

    /** 화면을 옮기기 바로 전에 부른다. 보이는 표지가 없으면 아무 일도 하지 않는다 */
    fun depart(bookId: Long) {
        val spot = spots.lastOrNull { it.book.id == bookId }
        current = spot?.rect()?.let { Flight(spot.book, it, spot) }
    }

    internal fun target(flight: Flight): Rect? =
        spots.lastOrNull { it !== flight.origin && it.book.id == flight.book.id }?.rect()
}

val LocalCoverFlight = staticCompositionLocalOf<CoverFlight?> { null }

/** 날아가거나 날아올 수 있는 표지. 나는 동안에는 제자리의 표지를 숨긴다 */
@Composable
fun Modifier.flyingCover(book: Book): Modifier {
    val flight = LocalCoverFlight.current ?: return this
    val spot = remember { CoverFlight.Spot(book) }
    spot.book = book
    DisposableEffect(flight, spot) {
        flight.spots += spot
        onDispose { flight.spots -= spot }
    }
    return this
        .onGloballyPositioned { spot.at = it }
        .drawWithContent { if (flight.current?.book?.id != book.id) drawContent() }
}

/** 모든 화면 위에서 날아가는 표지를 그린다 */
@Composable
fun CoverFlightLayer(state: CoverFlight) {
    val flight = state.current ?: return
    val progress = remember(flight) { Animatable(0f) }
    val alpha = remember(flight) { Animatable(1f) }
    var to by remember(flight) { mutableStateOf<Rect?>(null) }

    LaunchedEffect(flight) {
        try {
            var frames = 0
            while (to == null && frames++ < 20) {
                withFrameNanos { }
                to = state.target(flight)
            }
            if (to == null) alpha.animateTo(0f, tween(120))
            else progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 260f, visibilityThreshold = 0.002f)) {
                state.target(flight)?.let { to = it }
            }
        } finally {
            if (state.current === flight) state.current = null
        }
    }

    // 큰 쪽 크기로 그려 놓고 줄여야 글자가 흐려지지 않는다
    val base = to?.takeIf { it.width > flight.from.width } ?: flight.from
    val density = LocalDensity.current
    BookCover(
        flight.book,
        Modifier
            .graphicsLayer {
                val now = to?.let { lerp(flight.from, it, progress.value) } ?: flight.from
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = now.left
                translationY = now.top
                scaleX = now.width / size.width
                scaleY = now.height / size.height
                this.alpha = alpha.value
            }
            .size(with(density) { base.width.toDp() }, with(density) { base.height.toDp() }),
        elevation = 10.dp
    )
}
