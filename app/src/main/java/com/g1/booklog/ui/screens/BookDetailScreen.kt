package com.g1.booklog.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ENTRY_SEP
import com.g1.booklog.data.model.Highlight
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.data.model.encodeHighlights
import com.g1.booklog.data.model.parseHighlights
import com.g1.booklog.data.model.withStatus
import com.g1.booklog.ui.theme.StarColor
import com.g1.booklog.ui.viewmodel.BookViewModel
import java.text.SimpleDateFormat
import java.util.*

// 메모 날짜 구분자 (비인쇄 문자 — 사용자 입력 불가)
private const val DATE_SEP  = ""

private data class MemoEntry(val date: String, val content: String)

private fun parseMemoEntries(raw: String): List<MemoEntry> {
    if (raw.isBlank()) return emptyList()
    return raw.split(ENTRY_SEP).filter { it.isNotBlank() }.map { part ->
        val idx = part.indexOf(DATE_SEP)
        if (idx >= 0) MemoEntry(part.substring(0, idx), part.substring(idx + 1))
        else MemoEntry("", part)
    }
}

private fun encodeMemos(entries: List<String>): String =
    entries.filter { it.isNotBlank() }.joinToString(ENTRY_SEP)

/** 이 화면에서 고칠 수 있는 값만 모은다. 예전 형식으로 저장된 메모와 필사도 같은 모양으로 맞춰 비교한다. */
private fun Book.editableValues(): List<Any?> = listOf(
    status, startDate, endDate, rating, coverImageUrl, review,
    encodeMemos(parseMemoEntries(memo).map { it.content }),
    encodeHighlights(parseHighlights(highlights))
)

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

    // 드래프트: DB에서 처음 받아온 값으로 초기화하고, 이후 DB 변경 무시
    var draft by remember { mutableStateOf<Book?>(null) }
    if (draft == null && bookFromDb != null) {
        draft = bookFromDb
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val book = draft ?: return

    // 별점/한줄평/메모는 별도 로컬 상태로 관리 (즉시 저장 X)
    var reviewText by remember(book.id) { mutableStateOf(book.review) }
    var memoEntries by remember(book.id) {
        mutableStateOf(parseMemoEntries(book.memo).map { it.content }.filter { it.isNotBlank() })
    }
    var highlightEntries by remember(book.id) {
        mutableStateOf(parseHighlights(book.highlights))
    }

    fun edited(): Book = (draft ?: book).copy(
        review = reviewText,
        memo = encodeMemos(memoEntries),
        highlights = encodeHighlights(highlightEntries)
    )

    // 저장하지 않은 내용이 있으면 바로 나가지 않고 먼저 묻는다
    var pendingLeave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val hasUnsaved by remember(book.id) {
        derivedStateOf { bookFromDb?.let { edited().editableValues() != it.editableValues() } ?: false }
    }
    fun leave(go: () -> Unit) { if (hasUnsaved) pendingLeave = go else go() }

    fun saveAndBack() {
        scope.launch {
            viewModel.updateBook(edited()).join()
            snackbarHostState.showSnackbar("저장됐습니다")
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
            onPick = { draft = book.copy(coverImageUrl = it); showCoverDialog = false; viewModel.clearCoverCandidates() },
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
                (listOf(book) + uiState.allBooks.filter { it.id != book.id }).map { it.toShelfBook() }
            },
            startBookId = book.id,
            onCollect = { id, sentences ->
                if (id == book.id) highlightEntries = highlightEntries.filter { it.text.isNotBlank() } + sentences
                viewModel.appendHighlights(id, sentences)
            },
            onClose = { capturing = false }
        )
        return
    }

    // 촬영 화면이 떠 있을 때는 위에서 돌아가므로 그 화면의 뒤로 가기를 가로채지 않는다
    BackHandler(enabled = hasUnsaved) { leave(onNavigateBack) }

    Scaffold(
        snackbarHost = { BookLogSnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(book.title, maxLines = 1, color = MaterialTheme.colorScheme.primary) },
                actions = {
                    IconButton(onClick = { leave { onEditBook(book.id) } }) {
                        Icon(Icons.Default.Edit, "책 정보 수정", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { saveAndBack() }) {
                        Icon(Icons.Default.Check, "수정완료", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.primary,
                    actionIconContentColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .verticalScroll(scrollState)
        ) {
            BookHeader(
                book = book,
                onSearchCover = {
                    viewModel.searchCovers(book.title, book.isbn)
                    showCoverDialog = true
                }
            )

            StatusSection(
                book = book,
                onStatusChange = { draft = book.withStatus(it) },
                onEndDateChange = { millis ->
                    val newStatus = if (millis != null && millis <= todayEndMillis() &&
                        book.status != ReadingStatus.COMPLETED) ReadingStatus.COMPLETED
                    else book.status
                    draft = book.copy(endDate = millis, status = newStatus)
                }
            )

            RatingReviewSection(
                book = book,
                reviewText = reviewText,
                onReviewTextChange = { reviewText = it },
                onRatingChange = { draft = book.copy(rating = it) }
            )

            MemoSection(
                entries = memoEntries,
                onEntriesChange = { memoEntries = it }
            )

            HighlightSection(
                entries = highlightEntries,
                onEntriesChange = { highlightEntries = it },
                onCapture = { capturing = true }
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

private fun todayEndMillis(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

@Composable
private fun BookHeader(book: Book, onSearchCover: () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (book.coverImageUrl.isNotEmpty()) {
            AsyncImage(
                model = book.coverImageUrl,
                contentDescription = book.title,
                modifier = Modifier
                    .size(100.dp, 140.dp)
                    .shadow(elevation = 10.dp, shape = RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            // 표지 없을 때만: 플레이스홀더 + 표지 검색
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BookCoverPlaceholder(
                    title = book.title,
                    modifier = Modifier
                        .size(100.dp, 140.dp)
                        .shadow(elevation = 10.dp, shape = RoundedCornerShape(10.dp))
                )
                TextButton(onClick = onSearchCover) {
                    Icon(Icons.Default.Image, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("표지 검색")
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = book.title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = book.author,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            if (book.publisher.isNotEmpty()) {
                Text(
                    text = book.publisher,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
            if (book.publishYear != null) {
                Text(
                    text = "${book.publishYear}년 출판",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
            Text(
                text = book.genre.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
    }
    HorizontalDivider()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusSection(
    book: Book,
    onStatusChange: (ReadingStatus) -> Unit,
    onEndDateChange: (Long?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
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

    Column(modifier = Modifier.padding(16.dp)) {
        Text("독서 상태", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it }
        ) {
            OutlinedTextField(
                value = book.status.label,
                onValueChange = {},
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(),
                shape = RoundedCornerShape(12.dp)
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                ReadingStatus.values().forEach { status ->
                    DropdownMenuItem(
                        text = { Text(status.label) },
                        onClick = {
                            if (book.status != status) onStatusChange(status)
                            expanded = false
                        }
                    )
                }
            }
        }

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
    HorizontalDivider()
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
                Icons.Default.CalendarToday, null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = dateText ?: "날짜 설정",
                style = MaterialTheme.typography.bodyMedium,
                color = if (dateText != null) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.primary
            )
            if (dateText != null && onClear != null) {
                IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.Close, null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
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
    onRatingChange: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text("별점 & 한줄평", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(5) { index ->
                val starValue = (index + 1).toFloat()
                Icon(
                    imageVector = if (index < book.rating) Icons.Default.Star else Icons.Default.StarOutline,
                    contentDescription = null,
                    tint = StarColor,
                    modifier = Modifier
                        .size(34.dp)
                        .clickable {
                            onRatingChange(if (book.rating == starValue) 0f else starValue)
                        }
                )
            }
            if (book.rating > 0f) {
                Text(
                    text = String.format("%.1f", book.rating),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
                IconButton(onClick = { onRatingChange(0f) }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.Close, "별점 취소",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = reviewText,
            onValueChange = onReviewTextChange,
            label = { Text("한줄평") },
            placeholder = { Text("한줄평을 남겨보세요") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3,
            shape = RoundedCornerShape(12.dp)
        )
    }
    HorizontalDivider()
}

// ── 메모 (항목 추가형) ────────────────────────────────────────────────────

@Composable
private fun MemoSection(
    entries: List<String>,
    onEntriesChange: (List<String>) -> Unit
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("메모", style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { onEntriesChange(entries + "") }) {
                Icon(Icons.Default.Add, "메모 추가", modifier = Modifier.size(20.dp))
            }
        }

        if (entries.isEmpty()) {
            TextButton(
                onClick = { onEntriesChange(listOf("")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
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
    HorizontalDivider()
}

// ── 필사 (하이라이트) ─────────────────────────────────────────────────────

@Composable
private fun HighlightSection(
    entries: List<Highlight>,
    onEntriesChange: (List<Highlight>) -> Unit,
    onCapture: () -> Unit
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("필사", style = MaterialTheme.typography.titleMedium)
            Row {
                IconButton(onClick = onCapture) {
                    Icon(Icons.Default.PhotoCamera, "사진에 밑줄 그어 추가", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onEntriesChange(entries + Highlight("")) }) {
                    Icon(Icons.Default.Add, "필사 추가", modifier = Modifier.size(20.dp))
                }
            }
        }

        if (entries.isEmpty()) {
            TextButton(
                onClick = onCapture,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PhotoCamera, null, modifier = Modifier.size(16.dp))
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
    HorizontalDivider()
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
    val accentColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(accentColor)
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            BasicTextField(
                value = content,
                onValueChange = { onChange(entry.copy(text = it)) },
                modifier = Modifier.weight(1f),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = textColor,
                    lineHeight = 22.sp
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
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                background = Color.Transparent,
                hintAlpha = 0.3f
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Default.Close, "삭제",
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
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        BasicTextField(
            value = content,
            onValueChange = onContentChange,
            modifier = Modifier.weight(1f),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = textColor,
                lineHeight = 22.sp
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
                Icons.Default.Close, "삭제",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
            )
        }
    }
}

/** 문장을 담을 책을 고르는 목록에 쓰는 모양 */
internal fun Book.toShelfBook() =
    ShelfBook(id, title, author, coverImageUrl, reading = status == ReadingStatus.READING)
