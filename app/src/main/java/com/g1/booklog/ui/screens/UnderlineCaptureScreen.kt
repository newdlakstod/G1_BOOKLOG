package com.g1.booklog.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import com.g1.booklog.ui.theme.BookIcons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.booklog.data.model.Highlight
import com.g1.booklog.ocr.Collected
import com.g1.booklog.ocr.PageReader
import com.g1.booklog.ocr.PageText
import com.g1.booklog.ocr.Pt
import com.g1.booklog.ocr.plusRange
import com.g1.booklog.ui.theme.Oat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay

private sealed interface PageState {
    /** 사진을 여는 중 */
    data object Opening : PageState
    /** 사진은 열렸고, [text]는 뒤에서 읽는 동안 null이다 */
    class Open(val bitmap: Bitmap, val text: PageText? = null, /** 다 읽었지만 글자가 없다 */ val unread: Boolean = false) : PageState
    class Failed(val message: String, val canRetry: Boolean = false) : PageState
}

private enum class Stage { CAMERA, FAILED, MARK, REVIEW }

private const val LAST_BOOK = "last_book"

/** 책을 찍고, 사진 위에 손가락으로 밑줄을 그어 문장을 모으는 화면 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnderlineCaptureScreen(
    books: List<ShelfBook>,
    onCollect: (bookId: Long, sentences: List<Highlight>) -> Unit,
    onClose: () -> Unit,
    /** 책 상세에서 열었으면 그 책 */
    startBookId: Long? = null,
    /** 떠 있는 동안 위젯에서 다른 책을 눌렀으면 그 책. 이미 그은 문장이 있으면 바꾸지 않는다 */
    switchTo: Long? = null,
    onSwitched: () -> Unit = {},
    /** 책장에 없는 제목을 바로 넣고 새 id를 돌려준다. null이면 고르기만 한다. */
    onAddBook: ((String) -> Long)? = null
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("underline", Context.MODE_PRIVATE) }
    var chosenBook by rememberSaveable { mutableStateOf(startBookId) }
    // 고르지 않았으면 지난번에 담은 책, 그것도 없으면 하나뿐인 읽는 중인 책.
    // 고른 책이 목록에 없으면 엉뚱한 책에 담지 않도록 비워 두고 다시 고르게 한다
    val book = if (chosenBook != null) books.firstOrNull { it.id == chosenBook }
        else books.firstOrNull { it.id == prefs.getLong(LAST_BOOK, -1) }
        ?: books.singleOrNull { it.reading }
    var pickingBook by remember { mutableStateOf(false) }
    // null이면 촬영 화면. 갤러리에 다녀오는 동안 앱이 정리돼도 고른 사진을 이어서 연다
    var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var galleryMissing by remember { mutableStateOf(false) }

    var page by remember { mutableStateOf<PageState>(PageState.Opening) }
    var attempt by remember { mutableIntStateOf(0) }
    // 옆으로 찍힌 사진을 시계 방향으로 90도씩 돌린 횟수
    var turns by rememberSaveable { mutableIntStateOf(0) }
    var reviewing by remember { mutableStateOf(false) }
    var collected by remember(photoUri) { mutableStateOf(emptyList<Collected>()) }
    var savedCount by rememberSaveable { mutableIntStateOf(0) }
    var confirmClose by remember { mutableStateOf(false) }
    var justSaved by remember { mutableStateOf<String?>(null) }
    // 사진에서 읽은 쪽수 대신 손으로 적은 쪽수. null이면 읽은 값을 쓴다
    var typedPage by remember(photoUri) { mutableStateOf<String?>(null) }

    LaunchedEffect(switchTo) {
        if (switchTo == null) return@LaunchedEffect
        if (collected.isEmpty()) chosenBook = switchTo
        onSwitched()
    }

    fun open(uri: Uri?) {
        page = PageState.Opening
        photoUri = uri
        turns = 0
    }
    /** 사진을 돌리고 글자를 다시 읽는다. 돌리기 전의 글이 새 사진에 남지 않게 먼저 비운다 */
    fun rotate() {
        page = (page as? PageState.Open)?.let { PageState.Open(it.bitmap) } ?: return
        turns++
    }
    fun openCamera() = open(null)
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) open(uri)
    }
    fun openGallery() = try {
        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    } catch (_: ActivityNotFoundException) {
        galleryMissing = true
    }

    fun close() {
        PageReader.clearPhotos(context)
        onClose()
    }
    fun leave() {
        if (collected.isEmpty()) close() else confirmClose = true
    }
    /** 고른 책에 담는다. 책을 아직 고르지 않았으면 고르게 하고 false */
    fun collect(text: PageText): Boolean {
        val to = book
        if (to == null) { pickingBook = true; return false }
        val sentences = collected.map {
            Highlight(it.text(text).trim(), if (typedPage != null) typedPage?.toIntOrNull() else text.pageNumber(it.range.first))
        }.filter { it.text.isNotEmpty() }
        if (sentences.isNotEmpty()) onCollect(to.id, sentences)
        prefs.edit().putLong(LAST_BOOK, to.id).apply()
        savedCount += sentences.size
        return true
    }

    // 사진을 찍는 동안 인식 모델을 미리 준비한다. 실패하면 사진을 읽을 때 다시 시도한다.
    LaunchedEffect(Unit) {
        try { PageReader.prepare(context); PageReader.warmUp() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }
    DisposableEffect(Unit) { onDispose { PageReader.release() } }
    LaunchedEffect(photoUri, attempt, turns) {
        val uri = photoUri ?: return@LaunchedEffect
        // 돌리는 동안에는 보던 사진을 그대로 둔다
        if (page !is PageState.Open) page = PageState.Opening
        reviewing = false
        page = try {
            val bitmap = PageReader.load(context, uri, turns)
            // 글자를 읽는 동안에도 바로 그을 수 있게 사진부터 보여 준다
            page = PageState.Open(bitmap)
            val ready = try {
                PageReader.prepare(context); true
            } catch (e: TimeoutCancellationException) { false
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) { false }
            if (!ready) PageState.Failed("글자 인식을 준비하지 못했어요.\n인터넷 연결을 확인하고 다시 시도해 주세요.", canRetry = true)
            else {
                val text = PageReader.read(bitmap)
                // 옆으로 찍혀서 못 읽었을 수 있으니 사진을 보여 주고 돌릴 수 있게 한다
                if (text.isEmpty) PageState.Open(bitmap, unread = true)
                else PageState.Open(bitmap, text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PageState.Failed("사진을 읽지 못했어요.\n다시 찍거나 다른 사진을 골라 주세요.")
        }
    }
    BackHandler { if (justSaved == null) { if (reviewing) reviewing = false else leave() } }

    val stage = if (photoUri == null) Stage.CAMERA else when (page) {
        is PageState.Failed -> Stage.FAILED
        is PageState.Open -> if (reviewing && collected.isNotEmpty()) Stage.REVIEW else Stage.MARK
        // 사진이 열릴 때까지 촬영 화면에 그대로 머문다
        is PageState.Opening -> Stage.CAMERA
    }
    val dark = stage == Stage.CAMERA
    DarkSystemBars(dark)
    val barInk by animateColorAsState(if (dark) Color.White else MaterialTheme.colorScheme.primary, label = "ink")
    val ground by animateColorAsState(
        if (dark) CaptureBlack else MaterialTheme.colorScheme.background, label = "ground"
    )

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("그은 문장을 버릴까요?") },
            text = { Text("아직 필사에 담지 않은 문장이 ${collected.size}개 있어요.") },
            confirmButton = { TextButton(onClick = { confirmClose = false; close() }) { Text("버리기") } },
            dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("계속 고르기") } }
        )
    }

    Scaffold(
        containerColor = ground,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    val style = MaterialTheme.typography.titleMedium
                    if (stage == Stage.CAMERA && savedCount > 0) {
                        Row {
                            Text("문장 ", style = style, color = barInk)
                            RollingCount(savedCount, style, barInk)
                            Text("개 담음", style = style, color = barInk)
                        }
                    } else Text(
                        when (stage) {
                            Stage.CAMERA, Stage.FAILED -> "책 찍기"
                            Stage.MARK -> "밑줄 긋기"
                            Stage.REVIEW -> "문장 다듬기"
                        },
                        style = style,
                        color = barInk
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (reviewing) reviewing = false else leave() }) {
                        if (reviewing) Icon(BookIcons.Back, "사진으로", tint = barInk)
                        else Icon(BookIcons.Close, "닫기", tint = barInk)
                    }
                },
                actions = {
                    if (stage == Stage.MARK && collected.isEmpty()) {
                        IconButton(onClick = { openGallery() }) {
                            Icon(BookIcons.Photo, "갤러리에서 고르기", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { openCamera() }) {
                            Icon(BookIcons.Camera, "다시 찍기", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = ground)
            )
        }
    ) { padding ->
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                val between = setOf(initialState, targetState)
                when {
                    // 다듬기는 옆에서 들어오고 옆으로 나간다
                    Stage.REVIEW in between && Stage.MARK in between -> {
                        val side = if (targetState == Stage.REVIEW) 1 else -1
                        (slideInHorizontally { it / 4 * side } + fadeIn()) togetherWith
                            (slideOutHorizontally { -it / 4 * side } + fadeOut())
                    }
                    else -> fadeIn(tween(140)) togetherWith fadeOut(tween(140))
                }
            },
            label = "stage",
            modifier = Modifier.fillMaxSize().padding(padding)
        ) { shown ->
            val body = Modifier.fillMaxSize()
            // 사라지는 화면이 마지막 모습을 지키도록 그 단계의 상태를 붙잡아 둔다
            val state = remember { mutableStateOf(page) }
            if (shown == stage) state.value = page
            when (shown) {
                Stage.CAMERA -> BookCamera(
                    onPhoto = { open(it) },
                    onGallery = { openGallery() },
                    galleryMissing = galleryMissing,
                    opening = photoUri != null,
                    modifier = body
                )
                Stage.FAILED -> (state.value as? PageState.Failed)?.let { failed ->
                    Prompt(
                        message = failed.message,
                        onCamera = { openCamera() }, onGallery = { openGallery() }, modifier = body,
                        onRetry = if (failed.canRetry) ({ attempt++ }) else null
                    )
                }
                Stage.MARK -> (state.value as? PageState.Open)?.let { open ->
                    UnderlinePage(
                        bitmap = open.bitmap,
                        text = open.text,
                        unread = open.unread,
                        onRotate = { rotate() },
                        collected = collected,
                        onCollectedChange = { collected = it },
                        onNext = { reviewing = true },
                        modifier = body
                    )
                }
                Stage.REVIEW -> (state.value as? PageState.Open)?.text?.let { text ->
                    val found = collected.mapNotNull { text.pageNumber(it.range.first) }.distinct()
                    ReviewPage(
                        text = text,
                        collected = collected,
                        onCollectedChange = { collected = it; if (it.isEmpty()) reviewing = false },
                        book = book,
                        onPickBook = { pickingBook = true },
                        // 펼친 두 쪽에 나눠 그었으면 문장마다 제 쪽수를 쓰고, 칸에는 함께 보여 준다
                        page = typedPage ?: found.singleOrNull()?.toString().orEmpty(),
                        pageHint = if (typedPage == null && found.size > 1) found.joinToString("·") + "쪽" else "쪽수",
                        onPageChange = { typedPage = it },
                        onDone = { if (justSaved == null && collect(text)) justSaved = "『${book?.title}』에 담았어요" },
                        onNextPage = { if (justSaved == null && collect(text)) { reviewing = false; openCamera() } },
                        modifier = body
                    )
                }
            }
        }
    }
    if (pickingBook) BookPickerSheet(
        books = books,
        chosen = book?.id,
        onPick = { chosenBook = it; pickingBook = false },
        onDismiss = { pickingBook = false },
        onAddBook = onAddBook?.let { add -> { title -> chosenBook = add(title); pickingBook = false } }
    )
    justSaved?.let { SavedCheck(it) { close() } }
}

@Composable
private fun Prompt(
    message: String,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    modifier: Modifier,
    onRetry: (() -> Unit)? = null
) {
    Column(modifier.padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        if (onRetry != null) {
            Button(onClick = onRetry) { Text("다시 시도") }
            return@Column
        }
        Button(onClick = onCamera) {
            Icon(BookIcons.Camera, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("다시 찍기")
        }
        TextButton(onClick = onGallery) { Text("갤러리에서 고르기") }
    }
}

/** 사진에 밑줄을 긋는 단계. 카메라와 인식기 없이도 그릴 수 있다. */
@Composable
internal fun UnderlinePage(
    bitmap: Bitmap,
    /** 아직 읽는 중이면 null. 그동안 그은 선은 기억해 두었다가 글이 읽히면 문장으로 바꾼다. */
    text: PageText?,
    collected: List<Collected>,
    onCollectedChange: (List<Collected>) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    /** 사진에서 글자를 하나도 찾지 못했다 */
    unread: Boolean = false,
    onRotate: () -> Unit = {}
) {
    var active by remember(bitmap) { mutableStateOf<IntRange?>(null) }
    var drawing by remember(bitmap) { mutableStateOf<IntRange?>(null) }
    var missed by remember(bitmap) { mutableStateOf(false) }
    val waiting = remember(bitmap) { mutableStateListOf<List<Pt>>() }
    val history = remember(bitmap) { mutableStateListOf<List<Collected>>() }
    val activeItem = collected.firstOrNull { it.range == active }

    fun change(new: List<Collected>) {
        if (new == collected) return
        history += collected
        onCollectedChange(new)
    }
    fun add(range: IntRange, joinAdjacent: Boolean) {
        val new = collected.plusRange(text ?: return, range, joinAdjacent)
        change(new)
        active = new.firstOrNull { range.first in it.range && range.last in it.range }?.range
    }

    LaunchedEffect(text) {
        if (text == null || waiting.isEmpty()) return@LaunchedEffect
        val picked = waiting.mapNotNull(text::wordsUnder)
        waiting.clear()
        missed = picked.isEmpty()
        if (picked.isEmpty()) return@LaunchedEffect
        val new = picked.fold(collected) { all, range -> all.plusRange(text, range, joinAdjacent = true) }
        change(new)
        active = new.firstOrNull { picked.last().first in it.range }?.range
    }
    // 보통은 금방 끝난다. 모델을 처음 내려받는 때처럼 오래 걸릴 때만 까닭을 알린다
    var slow by remember(bitmap) { mutableStateOf(false) }
    LaunchedEffect(text == null && !unread) {
        slow = false
        if (text == null && !unread) { delay(3000); slow = true }
    }

    Column(modifier) {
        PhotoCanvas(
            bitmap = bitmap,
            text = text,
            collected = collected,
            active = activeItem,
            waiting = waiting,
            onDrawing = { drawing = it },
            onUnderline = { range -> missed = range == null; if (range != null) add(range, joinAdjacent = true) },
            onTap = { word -> active = collected.firstOrNull { word != null && word in it.range }?.range },
            onResize = resize@{ item, range ->
                if (text == null) return@resize
                val glued = item.glued.filter { it in text.lineEnds(range) }.toSet() +
                    text.lineEnds(range).filter { it !in text.lineEnds(item.range) && text.guessGlued(it) }
                change(collected.map { if (it == item) Collected(range, glued) else it })
                active = range
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        // 고른 글이 바뀌어도 사진이 움직이지 않도록 높이를 고정한다
        Column(
            Modifier.fillMaxWidth().height(172.dp)
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 20.dp)
        ) {
            val preview = drawing
            val quoting = text != null && (preview != null || activeItem != null)
            Text(
                text = when {
                    unread -> "글자를 찾지 못했어요. 옆으로 찍혔다면 사진을 돌리고, 아니면 밝은 곳에서 다시 찍어 주세요."
                    text == null -> when {
                        slow -> "글자를 읽고 있어요. 처음 한 번은 인터넷으로 준비하느라 조금 걸려요."
                        waiting.isEmpty() -> "글자 아래에 밑줄을 그어 보세요.\n두 손가락으로 확대하고 옮길 수 있어요."
                        else -> "그은 자리의 글을 곧 보여 드릴게요. 이어서 그어도 돼요."
                    }
                    preview != null -> text.textOf(preview, text.lineEnds(preview).filter(text::guessGlued).toSet())
                    activeItem != null -> activeItem.text(text)
                    missed -> "그 자리에서 글을 찾지 못했어요. 글자 바로 아래에 그어 주세요."
                    collected.isEmpty() -> "글자 아래에 밑줄을 그어 보세요.\n두 손가락으로 확대하고 옮길 수 있어요."
                    else -> "칠해진 글을 누르면 고치거나 지울 수 있어요."
                },
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = if (quoting) FontFamily.Serif else FontFamily.Default
                ),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (quoting) 1f else 0.65f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().height(66.dp).padding(top = 14.dp)
            )
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                // 문장을 모은 뒤에 돌리면 그은 자리를 잃으므로 긋기 전에만 보인다
                if (collected.isEmpty() && preview == null) TextButton(onClick = onRotate) {
                    Icon(BookIcons.Rotate, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("사진 돌리기")
                }
                if (text != null && activeItem != null && preview == null) {
                    val sentence = text.expandToSentence(activeItem.range)
                    if (activeItem.edited == null && sentence != activeItem.range) {
                        TextButton(onClick = { add(sentence, joinAdjacent = false) }) { Text("문장 전체로") }
                    }
                    TextButton(onClick = { change(collected - activeItem); active = null }) { Text("지우기") }
                }
                Spacer(Modifier.weight(1f))
                if (history.isNotEmpty()) {
                    IconButton(onClick = { active = null; onCollectedChange(history.removeAt(history.lastIndex)) }) {
                        Icon(BookIcons.Undo, "되돌리기", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Button(
                onClick = onNext,
                enabled = collected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("다음")
                if (collected.isNotEmpty()) {
                    Text(" · 문장 ")
                    RollingCount(collected.size)
                    Text("개")
                }
            }
        }
    }
}

/** 모은 문장을 읽어 보고 고친 뒤 담는 단계 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReviewPage(
    text: PageText,
    collected: List<Collected>,
    onCollectedChange: (List<Collected>) -> Unit,
    book: ShelfBook?,
    onPickBook: () -> Unit,
    page: String,
    pageHint: String,
    onPageChange: (String) -> Unit,
    onDone: () -> Unit,
    onNextPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)
                .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
                .clickable(onClickLabel = "책 고르기", onClick = onPickBook)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (book != null) ShelfCover(book, Modifier.size(32.dp, 46.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    book?.title ?: "책 고르기",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (book == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (book == null) "어느 책의 문장인지 골라 주세요" else "눌러서 책 바꾸기",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PageField(page, onPageChange, MaterialTheme.typography.bodyMedium, placeholder = pageHint)
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(collected, key = { _, item -> item.range.toString() }) { index, item ->
                // 카드가 차례로 떠오른다
                val rise = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    rise.animateTo(1f, tween(360, delayMillis = 60 * index.coerceAtMost(6), easing = FastOutSlowInEasing))
                }
                CollectedCard(
                    modifier = Modifier.animateItemPlacement().graphicsLayer {
                        alpha = rise.value
                        translationY = (1f - rise.value) * 28.dp.toPx()
                    },
                    item = item,
                    text = text,
                    onChange = { new -> onCollectedChange(collected.toMutableList().also { it[index] = new }) },
                    onDelete = { onCollectedChange(collected - item) }
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onNextPage, modifier = Modifier.weight(1f).height(52.dp)) { Text("담고 더 찍기") }
            Button(onClick = onDone, modifier = Modifier.weight(1f).height(52.dp)) { Text("필사에 담기") }
        }
    }
}

private enum class Grip { START, END }

/**
 * 한 손가락으로 밑줄을 긋거나 고른 글의 양 끝을 끌고, 두 손가락으로 확대하고 옮긴다.
 * 손끝에 가려지는 글은 돋보기로 보여 준다.
 */
@Composable
private fun PhotoCanvas(
    bitmap: Bitmap,
    text: PageText?,
    collected: List<Collected>,
    active: Collected?,
    waiting: MutableList<List<Pt>>,
    onDrawing: (IntRange?) -> Unit,
    onUnderline: (IntRange?) -> Unit,
    onTap: (Int?) -> Unit,
    onResize: (Collected, IntRange) -> Unit,
    modifier: Modifier
) {
    val haptic = LocalHapticFeedback.current
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val latestText by rememberUpdatedState(text)
    val latestCollected by rememberUpdatedState(collected)
    val latestActive by rememberUpdatedState(active)
    val latestDrawing by rememberUpdatedState(onDrawing)
    val latestUnderline by rememberUpdatedState(onUnderline)
    val latestTap by rememberUpdatedState(onTap)
    val latestResize by rememberUpdatedState(onResize)
    val pickColor = MaterialTheme.colorScheme.primary
    val rimColor = MaterialTheme.colorScheme.background

    BoxWithConstraints(modifier.clipToBounds().background(MaterialTheme.colorScheme.surfaceVariant)) {
        val view = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val fit = minOf(view.width / bitmap.width, view.height / bitmap.height)
        // 여백을 빼고 글이 화면에 꽉 차는 배율
        fun zoomTo(area: Rect) =
            (minOf(view.width / area.width, view.height / area.height) * 0.94f / fit).coerceIn(1f, 6f)
        fun panTo(area: Rect, z: Float) =
            Offset(bitmap.width / 2f - area.center.x, bitmap.height / 2f - area.center.y) * (fit * z)
        val start = remember(bitmap, view) { text?.bounds() }
        var zoom by remember(bitmap, view) { mutableFloatStateOf(start?.let(::zoomTo) ?: 1f) }
        // 화면 가운데를 기준으로 한 사진 중심의 이동량
        var pan by remember(bitmap, view) {
            mutableStateOf(start?.let { panTo(it, zoomTo(it)) } ?: Offset.Zero)
        }
        var touched by remember(bitmap) { mutableStateOf(false) }
        // 글을 찾으면 글에 맞춰 다가간다. 이미 긋고 있으면 사진을 움직이지 않는다
        LaunchedEffect(text, view) {
            if (text == null || start != null || touched) return@LaunchedEffect
            val z = zoomTo(text.bounds())
            val p = panTo(text.bounds(), z)
            animate(0f, 1f, animationSpec = tween(220, easing = FastOutSlowInEasing)) { t, _ ->
                if (!touched) {
                    zoom = 1f + (z - 1f) * t
                    pan = p * t
                }
            }
        }
        // 글을 찾기 전에 그은 줄은, 글을 찾으면 형광펜이 왼쪽에서 오른쪽으로 칠해진다.
        // 글 위에 그은 줄은 긋는 동안 이미 칠해졌으므로 다시 칠하지 않는다
        var painted by remember(bitmap) { mutableStateOf(false) }
        val inkOf = active?.range
        val ink = remember(bitmap) { Animatable(1f) }
        var inked by remember(bitmap) { mutableStateOf(collected.map { it.range }) }
        LaunchedEffect(inkOf) {
            if (inkOf != null && inkOf !in inked && !painted) {
                ink.snapTo(0f)
                inked = collected.map { it.range }
                ink.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
            } else inked = collected.map { it.range }
            painted = false
        }
        val gripPop = remember(bitmap) { Animatable(1f) }
        LaunchedEffect(inkOf) {
            if (inkOf != null) {
                gripPop.snapTo(0f)
                gripPop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
            }
        }
        val stroke = remember(bitmap) { mutableStateListOf<Offset>() }
        var picked by remember(bitmap) { mutableStateOf<IntRange?>(null) }
        var finger by remember(bitmap) { mutableStateOf<Offset?>(null) }
        var resizing by remember(bitmap) { mutableStateOf(false) }

        /** 사진이 화면 밖으로 달아나지 않게 */
        fun clamp(z: Float, p: Offset): Offset {
            val x = ((bitmap.width * fit * z - view.width) / 2).coerceAtLeast(0f)
            val y = ((bitmap.height * fit * z - view.height) / 2).coerceAtLeast(0f)
            return Offset(p.x.coerceIn(-x, x), p.y.coerceIn(-y, y))
        }
        fun origin(): Offset {
            val p = clamp(zoom, pan)
            return Offset(
                (view.width - bitmap.width * fit * zoom) / 2 + p.x,
                (view.height - bitmap.height * fit * zoom) / 2 + p.y
            )
        }
        fun toPage(o: Offset) = origin().let { Pt((o.x - it.x) / (fit * zoom), (o.y - it.y) / (fit * zoom)) }
        fun toView(p: Pt) = origin().let { Offset(p.x * fit * zoom + it.x, p.y * fit * zoom + it.y) }
        // 시작 손잡이는 위, 끝 손잡이는 아래에 두어 다음 줄에 긋는 밑줄과 겹치지 않게 한다
        fun gripAt(words: PageText, range: IntRange, grip: Grip) = when (grip) {
            Grip.START -> toView(words.words[range.first].topLeft)
            Grip.END -> toView(words.words[range.last].bottomRight)
        }

        Canvas(
            Modifier.fillMaxSize().pointerInput(bitmap, view) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    touched = true
                    val known = latestText
                    val item = latestActive?.takeIf { it.edited == null && known != null }
                    val grip = if (known == null) null else item?.let {
                        Grip.entries.map { g -> g to (gripAt(known, item.range, g) - down.position).getDistance() }
                            .minByOrNull { it.second }!!
                            .takeIf { it.second < 24.dp.toPx() }?.first
                    }
                    val grabbedAt = if (known != null && item != null && grip != null) gripAt(known, item.range, grip) - down.position else Offset.Zero
                    var transforming = false
                    var moved = false
                    stroke.clear()
                    stroke += down.position
                    resizing = grip != null

                    fun reset() {
                        stroke.clear(); picked = null; finger = null; resizing = false
                        latestDrawing(null)
                    }
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (!transforming && event.changes.count { it.pressed } >= 2) {
                                transforming = true
                                reset()
                            }
                            if (transforming) {
                                val next = (zoom * event.calculateZoom()).coerceIn(1f, 8f)
                                val centroid = event.calculateCentroid()
                                if (centroid != Offset.Unspecified) {
                                    val fromCenter = centroid - Offset(view.width / 2, view.height / 2)
                                    // 손가락 사이의 지점이 그대로 있도록 확대한다
                                    val kept = fromCenter - (fromCenter - clamp(zoom, pan)) * (next / zoom)
                                    pan = clamp(next, kept + event.calculatePan())
                                    zoom = next
                                }
                            } else {
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change != null && change.positionChanged()) {
                                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                    if (moved) {
                                        val before = picked
                                        finger = change.position
                                        if (item != null && grip != null) {
                                            picked = latestText?.wordNear(toPage(change.position + grabbedAt))
                                                ?.let { resized(item, grip, it, latestCollected) } ?: picked
                                        } else {
                                            stroke += change.position
                                            picked = latestText?.wordsUnder(stroke.map(::toPage))
                                        }
                                        // 단어가 하나 더 잡힐 때마다 손끝에 알린다
                                        if (picked != before && picked != null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        latestDrawing(picked)
                                    }
                                }
                            }
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                        val result = picked
                        val words = latestText
                        painted = !transforming && moved && words != null
                        if (!transforming) when {
                            words == null -> if (moved) waiting += stroke.map(::toPage)
                            !moved -> latestTap(words.wordAt(toPage(down.position)))
                            item != null && grip != null -> if (result != null && result != item.range) latestResize(item, result)
                            else -> latestUnderline(words.wordsUnder(stroke.map(::toPage)))
                        }
                    } finally {
                        reset()
                    }
                }
            }
        ) {
            val o = origin()
            val scale = fit * zoom
            fun DrawScope.drawPage() = withTransform({ translate(o.x, o.y); scale(scale, scale, Offset.Zero) }) {
                drawImage(image)
                waiting.forEach { drawPath(pathOf(it), Oat, style = Stroke(3.dp.toPx() / scale, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                if (text != null) collected.forEach { item ->
                    if (!(resizing && item == active)) drawMarks(
                        text, item.range, Oat,
                        alpha = if (item == active) 0.42f else 0.26f,
                        progress = if (item == active) ink.value else 1f
                    )
                }
                if (text != null) picked?.let { drawMarks(text, it, Oat, 0.42f) }
            }
            drawPage()

            if (text != null && active != null && active.edited == null && stroke.size < 2) {
                val range = if (resizing) picked ?: active.range else active.range
                Grip.entries.forEach { grip ->
                    val c = gripAt(text, range, grip)
                    drawCircle(rimColor, 5.5.dp.toPx() * gripPop.value, c)
                    drawCircle(pickColor, 4.dp.toPx() * gripPop.value, c)
                }
            }
            // 글을 아직 못 찾았을 때만 손가락이 지나간 자리를 보여 준다. 찾은 뒤에는 고른 글이 바로 칠해진다
            if (text == null && stroke.size >= 2) {
                val path = Path().apply {
                    moveTo(stroke[0].x, stroke[0].y)
                    for (i in 1 until stroke.size) lineTo(stroke[i].x, stroke[i].y)
                }
                drawPath(
                    path, Oat,
                    style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            finger?.let { f ->
                val r = 54.dp.toPx()
                val gap = 96.dp.toPx()
                val c = Offset(
                    f.x.coerceIn(r + 8.dp.toPx(), (size.width - r - 8.dp.toPx()).coerceAtLeast(r + 8.dp.toPx())),
                    if (f.y - gap - r > 0f) f.y - gap else f.y + gap
                )
                drawCircle(pickColor, r + 2.dp.toPx(), c)
                clipPath(Path().apply { addOval(Rect(c, r)) }) {
                    withTransform({ translate(c.x - f.x, c.y - f.y); scale(1.6f, 1.6f, f) }) { drawPage() }
                }
            }
        }
    }
}

/** 손잡이를 [word]까지 끌었을 때의 범위. 다른 문장을 넘어가지 않는다. */
private fun resized(item: Collected, grip: Grip, word: Int, all: List<Collected>): IntRange {
    val others = all.filter { it != item }.map { it.range }
    return when (grip) {
        Grip.START -> {
            val min = others.filter { it.last < item.range.first }.maxOfOrNull { it.last + 1 } ?: 0
            word.coerceIn(min, item.range.last)..item.range.last
        }
        Grip.END -> {
            val max = others.filter { it.first > item.range.last }.minOfOrNull { it.first - 1 } ?: Int.MAX_VALUE
            item.range.first..word.coerceIn(item.range.first, max)
        }
    }
}

private fun PageText.bounds(): Rect {
    val points = words.flatMap { listOf(it.topLeft, it.topRight, it.bottomRight, it.bottomLeft) }
    return Rect(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })
}

/** 한 줄에 놓인 단어들을 감싸는 면 */
private fun rowArea(text: PageText, row: IntRange) = Path().apply {
    val a = text.words[row.first]
    moveTo(a.topLeft.x, a.topLeft.y)
    for (i in row) text.words[i].topRight.let { lineTo(it.x, it.y) }
    for (i in row.reversed()) text.words[i].bottomRight.let { lineTo(it.x, it.y) }
    lineTo(a.bottomLeft.x, a.bottomLeft.y)
    close()
}

private fun pathOf(points: List<Pt>) = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
}

/** 고른 단어들을 줄마다 칠하고 밑줄을 긋는다. [progress]만큼만 왼쪽부터, 윗줄부터 칠한다. */
private fun DrawScope.drawMarks(text: PageText, range: IntRange, color: Color, alpha: Float, progress: Float = 1f) {
    val rows = text.perRow(range)
    rows.forEachIndexed { n, row ->
        val part = (progress * rows.size - n).coerceIn(0f, 1f)
        if (part == 0f) return@forEachIndexed
        val a = text.words[row.first]
        val b = text.words[row.last]
        val underline = Path().apply {
            moveTo(a.bottomLeft.x, a.bottomLeft.y)
            for (i in row) text.words[i].bottomRight.let { lineTo(it.x, it.y) }
        }
        val thickness = (b.bottomRight.y - b.topRight.y).coerceAtLeast(12f) * 0.1f
        val left = minOf(a.topLeft.x, a.bottomLeft.x) - thickness
        val right = maxOf(b.topRight.x, b.bottomRight.x) + thickness
        clipRect(left, -1e6f, left + (right - left) * part, 1e6f) {
            drawPath(rowArea(text, row), color.copy(alpha = alpha))
            drawPath(underline, color, style = Stroke(thickness, cap = StrokeCap.Round))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollectedCard(
    item: Collected,
    text: PageText,
    onChange: (Collected) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind { drawRect(Oat, size = Size(4.dp.toPx(), size.height)) }
            .padding(start = 20.dp, top = 10.dp, end = 4.dp, bottom = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            BasicTextField(
                value = item.text(text),
                onValueChange = { onChange(item.copy(edited = it)) },
                modifier = Modifier.weight(1f).padding(top = 10.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = FontFamily.Serif,
                    lineHeight = 27.sp
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(BookIcons.Close, "빼기", Modifier.size(16.dp))
            }
        }
        // 책은 단어 중간에서도 줄이 바뀐다. 띄어쓰기가 틀린 자리를 눌러서 고친다.
        val lineEnds = if (item.edited == null) text.lineEnds(item.range) else emptyList()
        if (lineEnds.isNotEmpty()) {
            Text(
                "줄이 바뀐 곳입니다. 누르면 띄어쓰기가 바뀌어요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                lineEnds.forEach { i ->
                    val glued = i in item.glued
                    AssistChip(
                        onClick = {
                            onChange(item.copy(glued = if (glued) item.glued - i else item.glued + i))
                        },
                        label = { Text(text.textOf(i..i + 1, if (glued) setOf(i) else emptySet())) }
                    )
                }
            }
        }
    }
}
