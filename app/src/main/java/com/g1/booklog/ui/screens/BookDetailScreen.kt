package com.g1.booklog.ui.screens

import kotlinx.coroutines.Job
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.delay
import com.g1.booklog.ui.theme.HeroTint
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import com.g1.booklog.ui.components.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import com.g1.booklog.ui.theme.BookIcons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.Highlight
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.data.model.withStatus
import com.g1.booklog.ui.theme.StarColor
import com.g1.booklog.ui.viewmodel.BookViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailScreen(
    bookId: Long,
    viewModel: BookViewModel,
    onNavigateBack: () -> Unit,
    onEditBook: (Long) -> Unit = {},
    /** 촬영 화면이 화면 전체를 쓰는 동안 true */
    onCapturing: (Boolean) -> Unit = {}
) {
    val bookFromDb by viewModel.getBookById(bookId).collectAsState(initial = null)

    // 편집 중인 값: DB에서 처음 받아온 값으로 초기화하고, 이후 DB 변경은 무시한다.
    // 화면을 돌리거나 접고 펴서 화면이 새로 만들어져도 남도록 저장해 둔다.
    var edits by rememberSaveable { mutableStateOf<DetailEdits?>(null) }
    // 책 정보 수정 화면에 다녀오면 남겨 둔 값을 버리고 새로 읽는다
    var wentToEdit by rememberSaveable { mutableStateOf(false) }
    remember { if (wentToEdit) { edits = null; wentToEdit = false } }
    if (edits == null) bookFromDb?.let { edits = DetailEdits(it) }
    // 편집을 시작하거나 마지막으로 맞춘 때 저장돼 있던 필사
    var knownHighlights by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(bookFromDb?.highlights) {
        val stored = bookFromDb?.highlights ?: return@LaunchedEffect
        knownHighlights?.let { before -> edits = edits?.withCollected(before, stored) }
        knownHighlights = stored
    }

    val notices = remember { NoticeState() }
    val scope = rememberCoroutineScope()

    val current = edits ?: return
    val book = current.book
    fun edit(change: (DetailEdits) -> DetailEdits) { edits = edits?.let(change) }
    fun edited(): Book = (edits ?: current).toBook()

    // 저장하지 않은 내용이 있으면 바로 나가지 않고 먼저 묻는다
    var pendingLeave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val hasUnsaved by remember {
        derivedStateOf { bookFromDb?.let { edited().editableValues() != it.editableValues() } ?: false }
    }
    fun leave(go: () -> Unit) { if (hasUnsaved) pendingLeave = go else go() }

    var saving by remember { mutableStateOf<Job?>(null) }
    fun saveAndBack() {
        // 알림이 떠 있을 때 다시 눌러도 두 번 나가지 않게 한다
        saving?.cancel()
        saving = scope.launch {
            knownHighlights = edited().highlights
            viewModel.updateBook(edited()).join()
            notices.show("저장했어요", edited(), millis = 1500)
            // 알림이 떠 있는 동안 더 쓴 내용이 있으면 다시 묻는다
            leave(onNavigateBack)
        }
    }

    pendingLeave?.let { go ->
        AlertDialog(
            onDismissRequest = { pendingLeave = null },
            title = { Text("저장하지 않은 내용이 있어요") },
            text = { Text("저장하지 않고 나가면 고친 내용이 사라져요.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingLeave = null
                    // 다음 화면이 옛 내용을 읽지 않도록 저장이 끝난 뒤에 옮긴다
                    scope.launch { viewModel.updateBook(edited()).join(); go() }
                }) { Text("저장") }
            },
            dismissButton = {
                TextButton(onClick = { pendingLeave = null; go() }) { Text("저장 안 함") }
            }
        )
    }

    // 표지 검색 다이얼로그 (표지 없을 때 상세에서 붙이기)
    var showCoverDialog by remember { mutableStateOf(false) }
    val coverCandidates by viewModel.coverCandidates.collectAsState()
    val coverSearching by viewModel.coverSearching.collectAsState()
    if (showCoverDialog) {
        CoverPickerDialog(
            candidates = coverCandidates,
            loading = coverSearching,
            onPick = { url -> edit { it.copy(book = it.book.copy(coverImageUrl = url)) }; showCoverDialog = false; viewModel.clearCoverCandidates() },
            onDismiss = { showCoverDialog = false; viewModel.clearCoverCandidates() }
        )
    }

    // 사진에서 밑줄로 모으기. 상세의 편집 중인 값을 잃지 않도록 화면 이동 없이 위에 띄운다.
    val scrollState = rememberScrollState()
    var capturing by rememberSaveable { mutableStateOf(false) }
    if (capturing) {
        val latestOnCapturing by rememberUpdatedState(onCapturing)
        DisposableEffect(Unit) {
            latestOnCapturing(true)
            onDispose { latestOnCapturing(false) }
        }
        val uiState by viewModel.uiState.collectAsState()
        UnderlineCaptureScreen(
            // 지난해 책장으로 옮긴 책은 목록에 없으므로 지금 보는 책을 넣어 준다
            books = remember(uiState.allBooks, book.id) {
                (listOf(book) + uiState.allBooks.filter { it.id != book.id }).map { it.toShelfBook() } + ownSentences
            },
            startBookId = book.id,
            onCollect = { id, sentences ->
                if (id == book.id) edit { e -> e.copy(highlights = e.highlights.filter { it.text.isNotBlank() } + sentences) }
                viewModel.appendHighlights(id, sentences)
            },
            onClose = { capturing = false }
        )
        return
    }

    // 촬영 화면이 떠 있을 때는 위에서 돌아가므로 그 화면의 뒤로 가기를 가로채지 않는다
    BackHandler(enabled = hasUnsaved) { leave(onNavigateBack) }

    // 독서완료로 바꾸면 한 번 축하한다
    var lastStatus by remember { mutableStateOf(book.status) }
    var cheers by remember { mutableIntStateOf(0) }
    var burstAt by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(book.status) {
        val finished = book.status == ReadingStatus.COMPLETED && lastStatus != ReadingStatus.COMPLETED
        lastStatus = book.status
        if (finished) { cheers++; notices.show("완독을 축하해요", book) }
    }
    val entrance = rememberEntrance()

    val page = MaterialTheme.colorScheme.background
    Box(Modifier.background(Brush.verticalGradient(0f to page, 0.12f to HeroTint, 0.42f to page))) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = { leave(onNavigateBack) }) {
                        Icon(BookIcons.Back, "뒤로", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                actions = {
                    IconButton(onClick = { leave { wentToEdit = true; onEditBook(book.id) } }) {
                        Icon(BookIcons.Edit, "책 정보 수정", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { saveAndBack() }) {
                        Icon(BookIcons.Check, "수정완료", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            BookHeader(
                book = book,
                cheers = cheers,
                entrance = entrance,
                onSearchCover = {
                    viewModel.searchCovers(book.title, book.isbn)
                    showCoverDialog = true
                }
            )

            StatusSection(
                book = book,
                modifier = Modifier.riseIn(entrance, 1).onGloballyPositioned {
                    burstAt = it.positionInRoot() + Offset(it.size.width * 0.83f, it.size.height * 0.3f)
                },
                onStatusChange = { status -> edit { it.copy(book = it.book.withStatus(status)) } },
                onEndDateChange = { millis ->
                    val newStatus = if (millis != null && millis <= todayEndMillis() &&
                        book.status != ReadingStatus.COMPLETED) ReadingStatus.COMPLETED
                    else book.status
                    edit { it.copy(book = it.book.copy(endDate = millis, status = newStatus)) }
                }
            )

            RatingReviewSection(
                book = book,
                modifier = Modifier.riseIn(entrance, 2),
                reviewText = current.review,
                onReviewTextChange = { text -> edit { it.copy(review = text) } },
                onRatingChange = { rating -> edit { it.copy(book = it.book.copy(rating = rating)) } }
            )

            MemoSection(
                modifier = Modifier.riseIn(entrance, 3),
                entries = current.memos,
                onEntriesChange = { memos -> edit { it.copy(memos = memos) } }
            )

            HighlightSection(
                modifier = Modifier.riseIn(entrance, 4),
                entries = current.highlights,
                onEntriesChange = { highlights -> edit { it.copy(highlights = highlights) } },
                onCapture = { capturing = true }
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    PaperBurst(cheers, { burstAt - origin }, Modifier.onGloballyPositioned { origin = it.positionInRoot() })
    NoticePill(notices, Modifier.align(Alignment.TopCenter))
    }
}

private fun todayEndMillis(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

@Composable
private fun BookHeader(book: Book, cheers: Int, entrance: Entrance, onSearchCover: () -> Unit) {
    val nod = remember { Animatable(0f) }
    LaunchedEffect(cheers) {
        if (cheers > 0) { nod.animateTo(1f, tween(210)); nod.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        BookCover(
            book,
            Modifier
                .graphicsLayer {
                    scaleX = 1f + nod.value * 0.07f
                    scaleY = scaleX
                    rotationZ = nod.value * -2f
                }
                .flyingCover(book)
                .width(132.dp)
                .aspectRatio(COVER_RATIO),
            elevation = 10.dp
        )
        Column(modifier = Modifier.weight(1f).riseIn(entrance, 0)) {
            Text(text = book.title, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Serif)
            Spacer(Modifier.height(6.dp))
            Text(text = book.author, style = MaterialTheme.typography.bodyLarge)
            val about = listOfNotNull(
                book.publisher.ifBlank { null },
                book.publishYear?.let { "${it}년 출판" },
                book.genre.label
            )
            Text(
                text = about.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // 표지 그림이 없을 때만
            if (book.coverImageUrl.isEmpty()) {
                TextButton(onClick = onSearchCover, contentPadding = PaddingValues(end = 12.dp)) {
                    Icon(BookIcons.Photo, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("표지 검색")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusSection(
    book: Book,
    onStatusChange: (ReadingStatus) -> Unit,
    onEndDateChange: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    var showEndDatePicker by remember { mutableStateOf(false) }
    val dateFormat = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)

    val endPickerState = rememberDatePickerState(
        initialSelectedDateMillis = book.endDate ?: System.currentTimeMillis()
    )

    if (showEndDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    onEndDateChange(endPickerState.selectedDateMillis)
                    showEndDatePicker = false
                }) { Text("확인") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("취소") }
            }
        ) { DatePicker(state = endPickerState) }
    }

    Column(modifier) {
        PillTabs(ReadingStatus.entries.map { it.tab() }, book.status.ordinal, { i ->
            val status = ReadingStatus.entries[i]
            if (book.status != status) onStatusChange(status)
        })

        if (book.status == ReadingStatus.READING || book.status == ReadingStatus.COMPLETED) {
            Spacer(modifier = Modifier.height(8.dp))
            DateRow(
                label = "독서 완료일",
                dateText = book.endDate?.let { dateFormat.format(Date(it)) },
                onClick = { showEndDatePicker = true },
                onClear = {
                    onEndDateChange(null)
                    if (book.status == ReadingStatus.COMPLETED) onStatusChange(ReadingStatus.READING)
                }
            )
        }
    }
}

@Composable
private fun DateRow(
    label: String,
    dateText: String?,
    onClick: () -> Unit,
    onClear: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                BookIcons.Calendar, null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = dateText ?: "날짜 설정",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (dateText != null && onClear != null) {
                IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                    Icon(
                        BookIcons.Close, null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// ── 별점 & 한줄평 ─────────────────────────────────────────────────────────

@Composable
private fun RatingReviewSection(
    book: Book,
    reviewText: String,
    onReviewTextChange: (String) -> Unit,
    onRatingChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("별점과 한줄평", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.padding(vertical = 4.dp).offset(x = (-4).dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(5) { index ->
                    val value = (index + 1).toFloat()
                    RatingStar(index, book.rating) { onRatingChange(if (book.rating == value) 0f else value) }
                }
                if (book.rating > 0f) {
                    Text(
                        text = String.format("%.1f", book.rating),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            BasicTextField(
                value = reviewText,
                onValueChange = onReviewTextChange,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "한줄평" },
                maxLines = 3,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { inner ->
                    Box(Modifier.padding(top = 14.dp, bottom = 4.dp)) {
                        if (reviewText.isEmpty()) Text(
                            "한줄평을 남겨보세요",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        inner()
                    }
                }
            )
        }
    }
}

/** 왼쪽부터 차례로 채워지며 톡 튀는 별 */
@Composable
private fun RatingStar(index: Int, rating: Float, onClick: () -> Unit) {
    val on = index < rating
    var lit by remember { mutableStateOf(on) }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(on) {
        if (on && !lit) {
            delay(index * 60L)
            lit = true
            scale.animateTo(1.3f, tween(110))
        } else lit = on
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f))
    }
    Box(
        Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (lit) BookIcons.Star else BookIcons.StarOutline, "별점 ${index + 1}점",
            tint = StarColor,
            modifier = Modifier.size(32.dp).graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = (scale.value - 1f) * -26f
            }
        )
    }
}

// ── 메모 (항목 추가형) ────────────────────────────────────────────────────

@Composable
private fun MemoSection(
    entries: List<String>,
    onEntriesChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("메모", style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { onEntriesChange(entries + "") }) {
                Icon(BookIcons.Add, "메모 추가", modifier = Modifier.size(20.dp))
            }
        }

        if (entries.isEmpty()) {
            TextButton(
                onClick = { onEntriesChange(listOf("")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(BookIcons.Add, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("첫 메모를 남겨보세요")
            }
        } else {
            entries.forEachIndexed { index, content ->
                Spacer(modifier = Modifier.height(8.dp))
                MemoEntryCard(
                    content = content,
                    onContentChange = { newContent ->
                        onEntriesChange(entries.toMutableList().also { it[index] = newContent })
                    },
                    onDelete = {
                        onEntriesChange(entries.toMutableList().also { it.removeAt(index) })
                    }
                )
            }
        }
    }
}

// ── 필사 (하이라이트) ─────────────────────────────────────────────────────

@Composable
private fun HighlightSection(
    entries: List<Highlight>,
    onEntriesChange: (List<Highlight>) -> Unit,
    onCapture: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("필사", style = MaterialTheme.typography.titleMedium)
            Row {
                IconButton(onClick = onCapture) {
                    Icon(BookIcons.Camera, "사진에 밑줄 그어 추가", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onEntriesChange(entries + Highlight("")) }) {
                    Icon(BookIcons.Add, "필사 추가", modifier = Modifier.size(20.dp))
                }
            }
        }

        if (entries.isEmpty()) {
            TextButton(
                onClick = onCapture,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(BookIcons.Camera, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("책을 찍고 밑줄을 그어 남겨보세요")
            }
        } else {
            entries.forEachIndexed { index, entry ->
                Spacer(modifier = Modifier.height(8.dp))
                HighlightEntryCard(
                    entry = entry,
                    onChange = { newContent ->
                        onEntriesChange(entries.toMutableList().also { it[index] = newContent })
                    },
                    onDelete = {
                        onEntriesChange(entries.toMutableList().also { it.removeAt(index) })
                    }
                )
            }
        }
    }
}

@Composable
private fun HighlightEntryCard(
    entry: Highlight,
    onChange: (Highlight) -> Unit,
    onDelete: () -> Unit
) {
    val content = entry.text
    val textColor = MaterialTheme.colorScheme.onSurface
    val hintColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .quoteBar()
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            BasicTextField(
                value = content,
                onValueChange = { onChange(entry.copy(text = it)) },
                modifier = Modifier.weight(1f),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = textColor,
                    fontFamily = FontFamily.Serif,
                    lineHeight = 26.sp
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { inner ->
                    if (content.isEmpty()) {
                        Text("기억하고 싶은 구절을 입력하세요", style = MaterialTheme.typography.bodyMedium, color = hintColor)
                    }
                    inner()
                }
            )
            // 글 오른쪽에 두어 한 줄짜리 필사가 두 줄로 늘어나지 않게 한다
            PageField(
                value = entry.page?.toString().orEmpty(),
                onValueChange = { onChange(entry.copy(page = it.toIntOrNull())) },
                style = MaterialTheme.typography.labelMedium,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                background = Color.Transparent,
                hintAlpha = 0.3f
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(
                    BookIcons.Close, "삭제",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                )
            }
        }
    }
}

@Composable
private fun MemoEntryCard(
    content: String,
    onContentChange: (String) -> Unit,
    onDelete: () -> Unit
) {
    val textColor = MaterialTheme.colorScheme.onSurface
    val hintColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        BasicTextField(
            value = content,
            onValueChange = onContentChange,
            modifier = Modifier.weight(1f),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = textColor,
                lineHeight = 24.sp
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { inner ->
                if (content.isEmpty()) {
                    Text("내용을 입력하세요", style = MaterialTheme.typography.bodyMedium, color = hintColor)
                }
                inner()
            }
        )
        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
            Icon(
                BookIcons.Close, "삭제",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
            )
        }
    }
}

/** 문장을 담을 책을 고르는 목록에 쓰는 모양 */
internal fun Book.toShelfBook() =
    ShelfBook(id, title, author, coverImageUrl, reading = status == ReadingStatus.READING)
