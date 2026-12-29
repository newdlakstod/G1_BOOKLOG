package com.g1.booklog.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.data.model.parseHighlights
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.ThinLibraryIcon
import com.g1.booklog.ui.viewmodel.BookViewModel
import java.util.Calendar
import kotlin.math.absoluteValue

@Composable
fun HomeScreen(
    viewModel: BookViewModel,
    onBookClick: (Long) -> Unit,
    onQuoteClick: (Long) -> Unit,
    onAddBook: () -> Unit,
    onProfile: () -> Unit = {},
    onCapture: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    var status by rememberSaveable { mutableStateOf(ReadingStatus.READING) }
    val books = remember(uiState.allBooks, status) {
        uiState.allBooks.filter { it.status == status }.sortedByDescending { it.updatedAt }
    }
    var centered by remember { mutableStateOf<Book?>(null) }
    val focus = centered?.takeIf { c -> books.any { it.id == c.id } } ?: books.firstOrNull()

    // 가운데 온 책의 색이 화면 위쪽에 은은하게 번진다
    val ground = MaterialTheme.colorScheme.background
    val glow by animateColorAsState(
        focus?.let { coverTint(it.title, it.coverImageUrl) } ?: ground, tween(600), label = "glow"
    )

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(0f to glow.copy(alpha = 0.34f), 0.62f to glow.copy(alpha = 0f))
        )
    ) {
        Column(Modifier.fillMaxSize()) {
            PaperTopBar("지독한책장", containerColor = Color.Transparent) {
                IconButton(onClick = onAddBook) { Icon(Icons.Outlined.Add, "책 추가") }
                IconButton(onClick = onProfile) { Icon(Icons.Outlined.PersonOutline, "프로필") }
            }
            when {
                uiState.isLoading -> Unit
                uiState.shelf.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        ThinLibraryIcon, "첫 책을 꽂아 볼까요?",
                        "읽고 있는 책을 넣으면\n밑줄 그은 문장을 차곡차곡 모을 수 있어요"
                    ) { Button(onClick = onAddBook, Modifier.height(52.dp)) { Text("첫 책 추가하기") } }
                }
                else -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    StatusTabs(
                        status, { status = it },
                        Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        counts = listOf(uiState.wantToReadCount, uiState.readingCount, uiState.completedCount)
                    )
                    AnimatedContent(
                        targetState = status,
                        transitionSpec = {
                            val dir = if (targetState > initialState) 1 else -1
                            (fadeIn(tween(260, 80)) + slideInHorizontally(tween(360)) { it / 6 * dir }) togetherWith
                                (fadeOut(tween(120)) + slideOutHorizontally(tween(240)) { -it / 8 * dir })
                        },
                        label = "shelf"
                    ) { shown ->
                        val mine = if (shown == status) books else remember { uiState.allBooks.filter { it.status == shown }.sortedByDescending { it.updatedAt } }
                        if (mine.isEmpty()) EmptyShelf(shown, onAddBook)
                        else BookCarousel(mine, shared = shown == status, onCenter = { if (shown == status) centered = it }, onBookClick)
                    }
                    Spacer(Modifier.height(20.dp))
                    CaptureButton(onCapture)
                    Spacer(Modifier.height(20.dp))
                    TodayQuote(uiState.shelf, onQuoteClick)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun BookCarousel(
    books: List<Book>,
    shared: Boolean,
    onCenter: (Book) -> Unit,
    onBookClick: (Long) -> Unit
) {
    val pager = rememberPagerState { books.size }
    val current = books[pager.currentPage.coerceIn(books.indices)]
    LaunchedEffect(current.id) { onCenter(current) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // 넓은 화면에서 표지가 과하게 커지지 않도록 상한을 둔다
            val width = minOf(maxWidth * 0.5f, 220.dp)
            HorizontalPager(
                state = pager,
                pageSize = PageSize.Fixed(width),
                contentPadding = PaddingValues(horizontal = (maxWidth - width) / 2),
                pageSpacing = 8.dp,
                key = { books[it].id },
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                val book = books[page]
                Box(
                    Modifier
                        .padding(vertical = 24.dp)
                        // 옆에 있는 책은 책꽂이에서 비스듬히 선 것처럼 돌아선다
                        .graphicsLayer {
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            val away = offset.absoluteValue.coerceIn(0f, 1f)
                            val s = lerp(1f, 0.82f, away)
                            scaleX = s; scaleY = s
                            rotationY = offset.coerceIn(-1f, 1f) * 32f
                            cameraDistance = 14f * density
                            alpha = lerp(1f, 0.75f, away)
                        }
                        .pressable()
                ) {
                    BookCover(
                        book.title, book.coverImageUrl,
                        Modifier
                            .sharedCover("cover-home-${book.id}".takeIf { shared })
                            .fillMaxWidth().aspectRatio(0.68f)
                            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "열기") { onBookClick(book.id) },
                        corner = 8.dp, elevation = 14.dp
                    )
                }
            }
        }
        AnimatedContent(
            targetState = current,
            contentKey = { it.id },
            transitionSpec = { (fadeIn(tween(220, 60)) + slideInVertically(tween(260)) { it / 5 }) togetherWith fadeOut(tween(100)) },
            label = "title"
        ) { book ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(book.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                    val total = book.totalPages ?: 0
                    when {
                        book.status == ReadingStatus.READING && total > 0 && book.currentPage > 0 -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProgressLine(book.currentPage.toFloat() / total, Modifier.width(120.dp))
                            Text("${book.currentPage} / ${total}쪽", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        book.status == ReadingStatus.COMPLETED && book.rating > 0f -> StarRatingDisplay(book.rating)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // 점은 여덟 권까지만. 더 많으면 숫자로 보여 준다.
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            if (books.size > 8) Text(
                "${pager.currentPage + 1} / ${books.size}",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            ) else if (books.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(books.size) { index ->
                    val on = index == pager.currentPage
                    val w by animateDpAsState(if (on) 18.dp else 6.dp, label = "dot")
                    Box(
                        Modifier.size(w, 6.dp).clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    val grown by growTo(fraction.coerceIn(0f, 1f))
    Box(modifier.height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(grown).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
private fun EmptyShelf(status: ReadingStatus, onAddBook: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(380.dp), contentAlignment = Alignment.Center) {
        EmptyState(
            ThinLibraryIcon,
            when (status) {
                ReadingStatus.WANT_TO_READ -> "다음에 읽을 책이 없어요"
                ReadingStatus.READING -> "지금 읽는 책이 없어요"
                ReadingStatus.COMPLETED -> "올해 다 읽은 책이 아직 없어요"
            }
        ) { OutlinedButton(onClick = onAddBook) { Text("책 추가하기") } }
    }
}

@Composable
private fun CaptureButton(onCapture: () -> Unit) {
    Button(
        onClick = onCapture,
        modifier = Modifier.padding(horizontal = 20.dp).pressable().widthIn(max = 480.dp).fillMaxWidth().height(56.dp),
        shape = MaterialTheme.shapes.large
    ) {
        Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text("책 찍고 문장 담기", style = MaterialTheme.typography.titleMedium)
    }
}

/** 모아 둔 문장 가운데 하나를 날마다 바꿔 보여 준다. 책을 덮은 뒤에도 다시 만나도록. */
@Composable
private fun TodayQuote(shelf: List<Book>, onClick: (Long) -> Unit) {
    val quotes = remember(shelf) { shelf.sortedBy { it.id }.flatMap { b -> parseHighlights(b.highlights).map { b to it } } }
    if (quotes.isEmpty()) return
    val now = Calendar.getInstance()
    val (book, quote) = quotes[(now.get(Calendar.YEAR) * 366 + now.get(Calendar.DAY_OF_YEAR)) % quotes.size]
    Column(Modifier.padding(horizontal = 20.dp).widthIn(max = 480.dp).riseIn(2)) {
        Text("오늘 다시 읽는 문장", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        QuoteCard(quote.text, onClick = { onClick(book.id) }, maxLines = 5) { QuoteSource(book, quote.page) }
    }
}

/** 문장이 온 책과 쪽수 */
@Composable
internal fun RowScope.QuoteSource(book: Book, page: Int?) {
    BookCover(book.title, book.coverImageUrl, Modifier.size(24.dp, 35.dp), corner = 3.dp, elevation = 1.dp)
    Text(
        listOfNotNull(book.title, page?.let { "${it}쪽" }).joinToString(" · "),
        Modifier.weight(1f),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis
    )
}
