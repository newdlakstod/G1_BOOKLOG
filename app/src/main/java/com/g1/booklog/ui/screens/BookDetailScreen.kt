package com.g1.booklog.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.g1.booklog.data.model.*
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.QuoteStyle
import com.g1.booklog.ui.viewmodel.BookViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

// 메모 날짜 구분자 (예전 메모에 남아 있을 수 있다)
private const val DATE_SEP = "\u0002"

private fun parseMemos(raw: String): List<String> =
    raw.split(ENTRY_SEP).map { it.substringAfter(DATE_SEP) }.filter { it.isNotBlank() }

private fun encodeMemos(memos: List<String>) = memos.filter { it.isNotBlank() }.joinToString(ENTRY_SEP)

/** 아래에서 올라오는 편집 창이 다루는 대상. index가 null이면 새로 쓰는 것이다. */
private sealed interface Editing {
    data class Quote(val index: Int?, val value: Highlight) : Editing
    data class Memo(val index: Int?, val value: String) : Editing
}

/** 책 상세. 고친 내용은 저장 버튼 없이 바로 저장한다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailScreen(
    bookId: Long,
    viewModel: BookViewModel,
    onNavigateBack: () -> Unit,
    from: String = "",
    onEditBook: (Long) -> Unit = {}
) {
    val stored by remember(bookId) { viewModel.getBookById(bookId) }.collectAsState(initial = null)
    // 처음 받은 값에서 시작하고, 이후로는 이 화면이 가진 값이 기준이다
    var draft by remember { mutableStateOf<Book?>(null) }
    var saved by remember { mutableStateOf<Book?>(null) }
    if (draft == null && stored != null) { draft = stored; saved = stored }
    var justSaved by remember { mutableIntStateOf(0) }
    val book = draft ?: return

    fun flush(): Job? {
        val now = draft ?: return null
        if (now == saved) return null
        saved = now
        return viewModel.updateBook(now)
    }
    fun change(edit: Book.() -> Book) { draft = draft?.edit() }

    // 잠깐 멈추면 저장하고, 화면을 떠나거나 앱을 내릴 때는 바로 저장한다
    LaunchedEffect(book) { if (book != saved) { delay(500); flush(); justSaved++ } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { flush() }
    DisposableEffect(Unit) { onDispose { flush() } }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    var editing by remember { mutableStateOf<Editing?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showCovers by remember { mutableStateOf(false) }
    var capturing by rememberSaveable { mutableStateOf(false) }

    if (capturing) {
        val uiState by viewModel.uiState.collectAsState()
        UnderlineCaptureScreen(
            books = remember(uiState.shelf, book.id) {
                (listOf(book) + uiState.shelf.filter { it.id != book.id }).map { it.toShelfBook() }
            },
            startBookId = book.id,
            onCollect = { id, sentences ->
                if (id == book.id) {
                    change { copy(highlights = encodeHighlights(parseHighlights(highlights) + sentences)) }
                    flush()
                } else viewModel.appendHighlights(id, sentences)
            },
            onClose = { capturing = false }
        )
        return
    }

    if (showCovers) {
        val candidates by viewModel.coverCandidates.collectAsState()
        val searching by viewModel.coverSearching.collectAsState()
        val close = { showCovers = false; viewModel.clearCoverCandidates() }
        CoverPickerDialog(candidates, searching, onPick = { url -> change { copy(coverImageUrl = url) }; close() }, onDismiss = close)
    }
    if (confirmDelete) ConfirmDialog(
        "이 책을 지울까요?", "'${book.title}'에 남긴 문장과 메모도 함께 지워지고, 되돌릴 수 없어요.", "지우기",
        onConfirm = { saved = draft; viewModel.deleteBook(book); onNavigateBack() },
        onDismiss = { confirmDelete = false }
    )

    val quotes = remember(book.highlights) { parseHighlights(book.highlights) }
    val memos = remember(book.memo) { parseMemos(book.memo) }
    fun setQuotes(list: List<Highlight>) = change { copy(highlights = encodeHighlights(list)) }
    fun setMemos(list: List<String>) = change { copy(memo = encodeMemos(list)) }
    /** 지운 뒤 잠깐 되돌릴 수 있게 한다 */
    fun undoable(message: String, before: Book.() -> Book) = scope.launch {
        snackbar.currentSnackbarData?.dismiss()
        if (snackbar.showSnackbar(message, "되돌리기", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) change(before)
    }

    when (val e = editing) {
        is Editing.Quote -> WritingSheet(
            title = if (e.index == null) "문장 쓰기" else "문장 다듬기",
            hint = "기억하고 싶은 문장", style = QuoteStyle, start = e.value.text, startPage = e.value.page, withPage = true,
            onDelete = e.index?.let { i ->
                { val before = book.highlights; setQuotes(quotes.filterIndexed { k, _ -> k != i }); undoable("문장을 지웠어요") { copy(highlights = before) } }
            },
            onDone = { text, page ->
                val new = Highlight(text, page)
                setQuotes(if (e.index == null) quotes + new else quotes.toMutableList().also { it[e.index] = new })
            },
            onDismiss = { editing = null }
        )
        is Editing.Memo -> WritingSheet(
            title = if (e.index == null) "메모 쓰기" else "메모 고치기",
            hint = "떠오른 생각", style = MaterialTheme.typography.bodyLarge, start = e.value, startPage = null, withPage = false,
            onDelete = e.index?.let { i ->
                { val before = book.memo; setMemos(memos.filterIndexed { k, _ -> k != i }); undoable("메모를 지웠어요") { copy(memo = before) } }
            },
            onDone = { text, _ -> setMemos(if (e.index == null) memos + text else memos.toMutableList().also { it[e.index] = text }) },
            onDismiss = { editing = null }
        )
        null -> Unit
    }

    val ground = MaterialTheme.colorScheme.background
    val tint by animateColorAsState(coverTint(book.title, book.coverImageUrl), tween(500), label = "tint")
    val fadeAt = with(LocalDensity.current) { 220.dp.toPx() }
    val scrolled by remember { derivedStateOf { ((scroll.value - fadeAt) / (fadeAt * 0.4f)).coerceIn(0f, 1f) } }

    Scaffold(
        containerColor = ground,
        snackbarHost = { BookLogSnackbarHost(snackbar) },
        topBar = {
            PaperTopBar(book.title, onNavigateBack, ground.copy(alpha = scrolled), titleAlpha = scrolled) {
                SavedMark(justSaved)
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "더보기") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("책 정보 수정") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                        onClick = { menu = false; scope.launch { flush()?.join(); onEditBook(book.id) } }
                    )
                    DropdownMenuItem(
                        text = { Text("표지 바꾸기") },
                        leadingIcon = { Icon(Icons.Outlined.Image, null) },
                        onClick = { menu = false; viewModel.searchCovers(book.title, book.isbn); showCovers = true }
                    )
                    DropdownMenuItem(
                        text = { Text("책 지우기", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; confirmDelete = true }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(0f to tint.copy(alpha = 0.42f), 1f to tint.copy(alpha = 0f)))
                    .padding(top = padding.calculateTopPadding() + 8.dp, start = 28.dp, end = 28.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BookCover(
                    book.title, book.coverImageUrl,
                    Modifier.sharedCover("cover-$from-${book.id}".takeIf { from.isNotEmpty() }).width(148.dp).aspectRatio(0.68f),
                    corner = 8.dp, elevation = 16.dp
                )
                Spacer(Modifier.height(22.dp))
                Text(book.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(book.author, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                val facts = listOfNotNull(
                    book.publisher.ifBlank { null }, book.publishYear?.toString(),
                    book.genre.label.takeIf { book.genre != BookGenre.OTHER }
                )
                if (facts.isNotEmpty()) Text(
                    facts.joinToString(" · "), Modifier.padding(top = 2.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusTabs(book.status, { next -> change { withStatus(next) } }, Modifier.riseIn(0))
                AnimatedContent(
                    book.status, label = "status",
                    transitionSpec = { (fadeIn(tween(220, 80)) togetherWith fadeOut(tween(100))).using(SizeTransform(clip = false)) }
                ) { status ->
                    when (status) {
                        ReadingStatus.WANT_TO_READ -> Spacer(Modifier.fillMaxWidth())
                        ReadingStatus.READING -> ProgressCard(book.currentPage, book.totalPages, Modifier.riseIn(1)) { page, total ->
                            change { copy(currentPage = page, totalPages = total) }
                        }
                        ReadingStatus.COMPLETED -> EndDateCard(book.endDate, Modifier.riseIn(1)) { change { copy(endDate = it) } }
                    }
                }

                PaperCard(Modifier.riseIn(2)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        StarRatingInput(book.rating, { change { copy(rating = it) } })
                        Spacer(Modifier.height(8.dp))
                        PlainField(
                            book.review, { change { copy(review = it) } }, "한 줄로 남긴다면",
                            QuoteStyle.copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth()
                        )
                    }
                }

                SectionTitle("모은 문장", Modifier.padding(top = 12.dp).riseIn(3)) {
                    IconButton(onClick = { editing = Editing.Quote(null, Highlight("")) }) { Icon(Icons.Outlined.Edit, "문장 직접 쓰기") }
                    Button(
                        onClick = { capturing = true },
                        colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("찍어서 담기")
                    }
                }
                if (quotes.isEmpty()) Hint("책을 찍고 밑줄을 그으면 문장이 여기에 모여요.")
                quotes.forEachIndexed { index, quote ->
                    QuoteCard(quote.text, Modifier.riseIn(3 + index), onClick = { editing = Editing.Quote(index, quote) }) {
                        Text(
                            quote.page?.let { "${it}쪽" } ?: "쪽수 적기",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                SectionTitle("메모", Modifier.padding(top = 12.dp).riseIn(4)) {
                    IconButton(onClick = { editing = Editing.Memo(null, "") }) { Icon(Icons.Outlined.Add, "메모 쓰기") }
                }
                if (memos.isEmpty()) Hint("읽다가 떠오른 생각을 적어 두세요.")
                memos.forEachIndexed { index, memo ->
                    PaperCard(Modifier.riseIn(4 + index), onClick = { editing = Editing.Memo(index, memo) }, padding = 16.dp) {
                        Text(memo, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(24.dp + padding.calculateBottomPadding()))
            }
        }
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** 저장될 때마다 잠깐 나타났다 사라지는 표시 */
@Composable
private fun SavedMark(count: Int) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(count) { if (count > 0) { show = true; delay(1400); show = false } }
    AnimatedVisibility(show, enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Text("저장됨", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** 어디까지 읽었는지. 막대를 끌거나 숫자를 눌러 적는다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProgressCard(page: Int, total: Int?, modifier: Modifier, onChange: (page: Int, total: Int?) -> Unit) {
    val all = total ?: 0
    PaperCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("여기까지 읽었어요", style = MaterialTheme.typography.titleSmall)
                if (all > 0) Text(
                    "${(page * 100 / all).coerceIn(0, 100)}% · ${(all - page).coerceAtLeast(0)}쪽 남음",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PageField(
                if (page > 0) page.toString() else "",
                { text -> onChange((text.toIntOrNull() ?: 0).let { if (all > 0) it.coerceAtMost(all) else it }, total) },
                MaterialTheme.typography.titleMedium
            )
            if (all > 0) Text(" / $all", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (all > 0) Slider(
            value = page.toFloat().coerceIn(0f, all.toFloat()),
            onValueChange = { onChange(Math.round(it), total) },
            valueRange = 0f..all.toFloat(),
            modifier = Modifier.padding(top = 4.dp),
            thumb = {
                Box(
                    Modifier.size(22.dp).shadow(3.dp, CircleShape).background(MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(7.dp).background(MaterialTheme.colorScheme.onPrimary, CircleShape)
                )
            },
            track = {
                val read = (page.toFloat() / all).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(read).background(MaterialTheme.colorScheme.primary))
                }
            }
        ) else Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "전체 쪽수를 적으면 진행률이 보여요", Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // 한 글자 칠 때마다 막대로 바뀌지 않도록 다 적은 뒤에 넘긴다
            var typed by remember { mutableStateOf("") }
            PageField(typed, { typed = it }, MaterialTheme.typography.titleMedium, placeholder = "전체")
            TextButton(onClick = { typed.toIntOrNull()?.takeIf { it > 0 }?.let { onChange(page.coerceAtMost(it), it) } }, enabled = typed.isNotEmpty()) { Text("확인") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EndDateCard(endDate: Long?, modifier: Modifier, onChange: (Long) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        val state = rememberDatePickerState(initialSelectedDateMillis = endDate ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let(onChange); picking = false }) { Text("확인") } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("취소") } }
        ) { DatePicker(state) }
    }
    PaperCard(modifier, onClick = { picking = true }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.CalendarToday, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.tertiary)
            Text("다 읽은 날", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(
                endDate?.let { SimpleDateFormat("yyyy년 M월 d일", Locale.KOREA).format(Date(it)) } ?: "날짜 정하기",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 테두리 없이 종이에 바로 쓰는 듯한 입력 칸 */
@Composable
private fun PlainField(value: String, onChange: (String) -> Unit, hint: String, style: TextStyle, modifier: Modifier = Modifier) {
    BasicTextField(
        value, onChange, modifier,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { inner ->
            Box(contentAlignment = if (style.textAlign == TextAlign.Center) Alignment.Center else Alignment.TopStart) {
                if (value.isEmpty()) Text(hint, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                inner()
            }
        }
    )
}

/** 문장과 메모를 쓰는 창. 닫으면 쓴 글이 그대로 저장된다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WritingSheet(
    title: String, hint: String, style: TextStyle, start: String, startPage: Int?, withPage: Boolean,
    onDelete: (() -> Unit)?, onDone: (String, Int?) -> Unit, onDismiss: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf(start) }
    var page by rememberSaveable { mutableStateOf(startPage?.toString().orEmpty()) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    fun finish() {
        val changed = text != start || page.toIntOrNull() != startPage
        if (changed && text.isNotBlank()) onDone(text.trim(), page.toIntOrNull())
        onDismiss()
    }
    ModalBottomSheet(onDismissRequest = ::finish, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 24.dp).padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (withPage) PageField(page, { page = it }, MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(16.dp))
            PlainField(
                text, { text = it }, hint, style,
                Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 320.dp).focusRequester(focus)
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) TextButton(onClick = { onDismiss(); onDelete() }) { Text("지우기", color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.weight(1f))
                Button(onClick = { scope.launch { sheet.hide(); finish() } }) { Text("완료") }
            }
        }
    }
    LaunchedEffect(Unit) { if (start.isEmpty()) { delay(300); runCatching { focus.requestFocus() } } }
}

/** 문장을 담을 책을 고르는 목록에 쓰는 모양 */
internal fun Book.toShelfBook() =
    ShelfBook(id, title, author, coverImageUrl, reading = status == ReadingStatus.READING)
