package com.g1.booklog.ui.screens

import com.g1.booklog.ui.theme.icon
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.g1.booklog.ui.theme.statusTone
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.saveable.rememberSaveable
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.TextSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.g1.booklog.ui.theme.BookIcons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.ui.theme.StarColor
import com.g1.booklog.ui.theme.StatusReading
import com.g1.booklog.ui.viewmodel.BookViewModel
import kotlin.math.absoluteValue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: BookViewModel,
    onBookClick: (Long) -> Unit,
    onAddBook: () -> Unit,
    darkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {},
    onProfile: () -> Unit = {},
    onCapture: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    var bookToDelete by remember { mutableStateOf<Book?>(null) }
    var selectedStatus by rememberSaveable { mutableStateOf(ReadingStatus.READING) }

    val displayedBooks = remember(uiState.allBooks, selectedStatus) {
        uiState.allBooks
            .filter { it.status == selectedStatus }
            .sortedByDescending { it.updatedAt }
    }

    bookToDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            title = { Text("책 삭제") },
            text = { Text("\"${book.title}\"를 삭제하시겠습니까?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteBook(book)
                    bookToDelete = null
                }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }) { Text("취소") }
            }
        )
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "지독한책장",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = onCapture) {
                        Icon(
                            imageVector = BookIcons.Camera,
                            contentDescription = "책 찍어 필사하기",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            imageVector = if (darkTheme) BookIcons.Sun else BookIcons.Moon,
                            contentDescription = if (darkTheme) "라이트 모드" else "다크 모드",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onProfile) {
                        Icon(
                            imageVector = BookIcons.Person,
                            contentDescription = "프로필",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (displayedBooks.isNotEmpty()) {
                    key(selectedStatus) {
                        CoverFlow(
                            books = displayedBooks,
                            onBookClick = onBookClick,
                            onBookLongClick = { bookToDelete = it }
                        )
                    }
                } else {
                    EmptyReadingState(status = selectedStatus, isFirstBook = uiState.allBooks.isEmpty(), onAddBook = onAddBook)
                }
            }

            PillTabs(
                tabs = listOf(uiState.wantToReadCount, uiState.readingCount, uiState.completedCount)
                    .mapIndexed { i, count -> ReadingStatus.entries[i].tab(count) },
                selected = selectedStatus.ordinal,
                onSelect = { selectedStatus = ReadingStatus.entries[it] },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .widthIn(max = 420.dp)
            )
        }
    }
}

/** 표지를 옆으로 넘기면 양옆 책이 입체로 돌아간다 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CoverFlow(
    books: List<Book>,
    onBookClick: (Long) -> Unit,
    onBookLongClick: (Book) -> Unit
) {
    // 처음 열릴 때만 한 권 옆에서 미끄러져 들어온다
    var entered by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState(if (books.size > 1 && !entered) 1 else 0)
    LaunchedEffect(Unit) { if (!entered) { entered = true; listState.animateScrollToItem(0) } }

    /** 가운데에서 몇 권만큼 떨어져 있는지. 왼쪽이 음수 */
    fun distance(index: Int): Float {
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return 2f
        val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
        return (item.offset + item.size / 2f - center) / item.size
    }
    val centeredIndex by remember {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.minByOrNull { distance(it.index).absoluteValue }?.index ?: 0
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // 아래 글을 먼저 배치하고 남은 높이만 표지에 쓴다
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
            // 넓은 화면(폴더블 펼침·가로)에서는 상한을, 낮은 화면에서는 남은 높이를 넘지 않게 한다
            val coverWidth = minOf(maxWidth - 160.dp, 240.dp, (maxHeight - 16.dp) * COVER_RATIO)
            // 옆 책이 가운데 책 뒤로 조금 들어가도록 칸을 표지보다 좁게 잡는다
            val slot = coverWidth * 0.86f
            LazyRow(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(listState),
                contentPadding = PaddingValues(horizontal = (maxWidth - slot) / 2),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(books, key = { _, book -> book.id }) { index, book ->
                    Box(
                        modifier = Modifier
                            .zIndex(-(index - centeredIndex).absoluteValue.toFloat())
                            .width(slot)
                            .height(coverWidth / COVER_RATIO + 16.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        BookCover(
                            book,
                            Modifier
                                .requiredWidth(coverWidth)
                                .aspectRatio(COVER_RATIO)
                                .graphicsLayer {
                                    val d = distance(index)
                                    val away = d.absoluteValue.coerceAtMost(1.6f)
                                    rotationY = -d.coerceIn(-1f, 1f) * 38f
                                    cameraDistance = 9f * density
                                    scaleX = 1f - away * 0.1f
                                    scaleY = scaleX
                                }
                                .drawWithContent {
                                    drawContent()
                                    val shade = distance(index).absoluteValue.coerceAtMost(1f) * 0.22f
                                    if (shade > 0.01f) drawRect(Color.Black, alpha = shade)
                                }
                                .flyingCover(book)
                                .combinedClickable(
                                    onClick = { onBookClick(book.id) },
                                    onLongClick = { onBookLongClick(book) }
                                ),
                            elevation = 12.dp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        // 책을 넘길 때 제목 줄 수에 따라 표지 크기가 바뀌지 않도록 높이를 고정한다
        val titleStyle = MaterialTheme.typography.titleMedium
        val authorStyle = MaterialTheme.typography.bodySmall
        val textHeight = with(LocalDensity.current) {
            titleStyle.lineHeight.toDp() * 2 + authorStyle.lineHeight.toDp() + 4.dp
        }
        AnimatedContent(
            targetState = books.getOrNull(centeredIndex),
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 10 }) togetherWith fadeOut(tween(90))
            },
            contentKey = { it?.id },
            modifier = Modifier.fillMaxWidth().heightIn(min = textHeight).padding(horizontal = 24.dp),
            label = "centeredBook"
        ) { book ->
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = book?.title.orEmpty(),
                    style = titleStyle,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = book?.author.orEmpty(),
                    style = authorStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** 빈 책 세 권이 펼쳐지며 첫 책을 넣어 달라고 알린다 */
@Composable
private fun EmptyBooks() {
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { opened = true }
    val open by animateFloatAsState(
        if (opened) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 120f), label = "emptyBooks"
    )
    val line = MaterialTheme.colorScheme.outline
    Box(Modifier.size(240.dp, 176.dp), contentAlignment = Alignment.Center) {
        listOf(
            Triple(-16f, (-44).dp, statusTone(ReadingStatus.COMPLETED).container),
            Triple(14f, 44.dp, statusTone(ReadingStatus.WANT_TO_READ).container),
            Triple(0f, 0.dp, MaterialTheme.colorScheme.surface)
        ).forEach { (angle, x, color) ->
            Box(
                Modifier
                    .graphicsLayer { translationX = x.toPx() * open; rotationZ = angle * open }
                    .size(104.dp, 148.dp)
                    .shadow(4.dp, CoverShape)
                    .background(color, CoverShape)
                    .border(1.5.dp, line, CoverShape)
                    .padding(start = 11.dp)
            ) { Box(Modifier.width(1.dp).fillMaxHeight().background(line)) }
        }
        Box(
            Modifier
                .graphicsLayer { scaleX = open; scaleY = open }
                .size(44.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(BookIcons.Add, null, tint = MaterialTheme.colorScheme.onPrimary) }
    }
}

@Composable
private fun EmptyReadingState(status: ReadingStatus, isFirstBook: Boolean, onAddBook: () -> Unit) {
    if (isFirstBook) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            EmptyBooks()
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "지독한책장에 오신 걸 환영해요",
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Serif,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "첫 번째 책을 추가하고\n나만의 독서 기록을 시작해보세요",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onAddBook,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(BookIcons.Add, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("첫 책 추가하기")
            }
        }
    } else {
        val message = when (status) {
            ReadingStatus.WANT_TO_READ -> "독서예정 책이 없어요"
            ReadingStatus.READING      -> "독서중인 책이 없어요"
            ReadingStatus.COMPLETED    -> "완독한 책이 없어요"
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = status.icon,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onAddBook) { Text("책 추가하기") }
        }
    }
}

// ── 공유 컴포저블 (LibraryScreen 등에서 사용) ────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookGridItem(
    book: Book,
    showStatus: Boolean = true,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box {
            BookCover(book, Modifier.flyingCover(book).fillMaxWidth().aspectRatio(COVER_RATIO))
            if (showStatus) StatusMark(book.status, Modifier.align(Alignment.BottomEnd).padding(5.dp))
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(CoverShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        BookIcons.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = book.title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookCard(
    book: Book,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean = false
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(16.dp),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected)
                MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BookCover(book, Modifier.width(60.dp).aspectRatio(COVER_RATIO))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(text = book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(status = book.status)
                    if (book.status == ReadingStatus.READING && book.totalPages != null && book.totalPages > 0) {
                        Text(text = "${book.currentPage}/${book.totalPages}p", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (book.status == ReadingStatus.COMPLETED && book.rating > 0f) StarRatingDisplay(rating = book.rating)
                if (book.status == ReadingStatus.READING && book.totalPages != null && book.totalPages > 0) {
                    LinearProgressIndicator(
                        progress = { (book.currentPage.toFloat() / book.totalPages).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = StatusReading
                    )
                }
            }
        }
    }
}

/** 표지 모서리에 붙는 독서 상태 */
@Composable
private fun StatusMark(status: ReadingStatus, modifier: Modifier = Modifier) {
    val tone = statusTone(status)
    Box(
        modifier
            .size(26.dp)
            .background(tone.container, CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.background, CircleShape),
        contentAlignment = Alignment.Center
    ) { Icon(status.icon, status.label, tint = tone.content, modifier = Modifier.size(15.dp)) }
}

@Composable
fun StatusPill(status: ReadingStatus) {
    val tone = statusTone(status)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(tone.container)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(text = status.label, fontSize = TextSize.Caption, color = tone.content, lineHeight = 16.sp)
    }
}

@Composable
fun StatusBadge(status: ReadingStatus) = StatusPill(status = status)

@Composable
fun StarRatingDisplay(rating: Float, maxStars: Int = 5, starSize: androidx.compose.ui.unit.Dp = 14.dp) {
    Row(Modifier.semantics { contentDescription = "별점 ${rating}점" }) {
        repeat(maxStars) { index ->
            Icon(
                imageVector = when {
                    index < rating.toInt() -> BookIcons.Star
                    index < rating         -> BookIcons.StarHalf
                    else                   -> BookIcons.StarOutline
                },
                contentDescription = null,
                tint = StarColor,
                modifier = Modifier.size(starSize)
            )
        }
    }
}

@Composable
fun BookLogSnackbarHost(hostState: SnackbarHostState) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    SnackbarHost(hostState = hostState) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(50.dp),
            containerColor = if (isLight)
                MaterialTheme.colorScheme.primaryContainer
            else
                MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (isLight)
                MaterialTheme.colorScheme.onPrimaryContainer
            else
                MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}
