package com.g1.booklog.ui.screens

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.g1.booklog.ocr.Collected
import com.g1.booklog.ocr.PageReader
import com.g1.booklog.ocr.PageText
import com.g1.booklog.ocr.Pt
import com.g1.booklog.ocr.plusRange
import com.g1.booklog.ui.theme.AccentPeach
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

private sealed interface PageState {
    class Reading(val message: String) : PageState
    class Ready(val bitmap: Bitmap, val text: PageText) : PageState
    class Failed(val message: String, val canRetry: Boolean = false) : PageState
}

/** 책을 찍고, 사진 위에 손가락으로 밑줄을 그어 문장을 모으는 화면 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnderlineCaptureScreen(
    onCollect: (List<String>) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    // 카메라 앱에 다녀오는 동안 앱이 정리돼도 찍은 사진을 이어서 연다
    var pendingUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var cameraOpened by rememberSaveable { mutableStateOf(false) }
    var cameraMissing by remember { mutableStateOf(false) }

    var page by remember { mutableStateOf<PageState>(PageState.Reading("")) }
    var attempt by remember { mutableIntStateOf(0) }
    var reviewing by remember { mutableStateOf(false) }
    var collected by remember(photoUri) { mutableStateOf(emptyList<Collected>()) }
    var savedCount by rememberSaveable { mutableIntStateOf(0) }
    var confirmClose by remember { mutableStateOf(false) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) photoUri = pendingUri
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoUri = uri
    }
    fun openCamera() {
        val uri = PageReader.newPhotoUri(context)
        pendingUri = uri
        try {
            camera.launch(uri)
        } catch (_: ActivityNotFoundException) {
            cameraMissing = true
        }
    }
    fun openGallery() =
        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    fun close() {
        PageReader.clearPhotos(context)
        onClose()
    }
    fun leave() {
        if (collected.isEmpty()) close() else confirmClose = true
    }
    fun collect(text: PageText) {
        val sentences = collected.map { it.text(text).trim() }.filter { it.isNotEmpty() }
        if (sentences.isNotEmpty()) onCollect(sentences)
        savedCount += sentences.size
        collected = emptyList()
    }

    LaunchedEffect(Unit) {
        if (!cameraOpened) {
            cameraOpened = true
            openCamera()
        }
    }
    // 사진을 찍는 동안 인식 모델을 미리 준비한다. 실패하면 사진을 읽을 때 다시 시도한다.
    LaunchedEffect(Unit) {
        try { PageReader.prepare(context) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }
    LaunchedEffect(photoUri, attempt) {
        val uri = photoUri ?: return@LaunchedEffect
        page = PageState.Reading("사진을 여는 중이에요")
        reviewing = false
        page = try {
            val bitmap = PageReader.load(context, uri)
            page = PageState.Reading("글자 인식을 준비하고 있어요.\n처음 한 번은 인터넷이 필요해요.")
            val ready = try {
                PageReader.prepare(context); true
            } catch (e: TimeoutCancellationException) { false
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) { false }
            if (!ready) PageState.Failed("글자 인식을 준비하지 못했어요.\n인터넷 연결을 확인하고 다시 시도해 주세요.", canRetry = true)
            else {
                page = PageState.Reading("글자를 읽고 있어요")
                val text = PageReader.read(bitmap)
                if (text.isEmpty) PageState.Failed("글자를 찾지 못했어요.\n밝은 곳에서 책을 펴고 다시 찍어 주세요.")
                else PageState.Ready(bitmap, text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PageState.Failed("사진을 읽지 못했어요.\n다시 찍거나 다른 사진을 골라 주세요.")
        }
    }
    BackHandler { if (reviewing) reviewing = false else leave() }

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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        when {
                            reviewing -> "문장 다듬기"
                            savedCount > 0 -> "밑줄 긋기 · ${savedCount}개 담음"
                            else -> "밑줄 긋기"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (reviewing) reviewing = false else leave() }) {
                        if (reviewing) Icon(Icons.AutoMirrored.Filled.ArrowBack, "사진으로", tint = MaterialTheme.colorScheme.primary)
                        else Icon(Icons.Default.Close, "닫기", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                actions = {
                    if (photoUri != null && collected.isEmpty() && !reviewing) {
                        IconButton(onClick = { openCamera() }) {
                            Icon(Icons.Default.PhotoCamera, "다시 찍기", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        val body = Modifier.fillMaxSize().padding(padding)
        val state = page
        when {
            photoUri == null -> Prompt(
                message = if (cameraMissing) "카메라 앱을 열 수 없어요.\n찍어 둔 사진을 골라 주세요."
                    else "기억하고 싶은 쪽을 찍어 주세요.",
                onCamera = { openCamera() }, onGallery = { openGallery() }, modifier = body
            )
            state is PageState.Failed -> Prompt(
                message = state.message,
                onCamera = { openCamera() }, onGallery = { openGallery() }, modifier = body,
                onRetry = if (state.canRetry) ({ attempt++ }) else null
            )
            state is PageState.Ready && reviewing && collected.isNotEmpty() -> ReviewPage(
                text = state.text,
                collected = collected,
                onCollectedChange = { collected = it; if (it.isEmpty()) reviewing = false },
                onDone = { collect(state.text); close() },
                onNextPage = { collect(state.text); reviewing = false; openCamera() },
                modifier = body
            )
            state is PageState.Ready -> UnderlinePage(
                bitmap = state.bitmap,
                text = state.text,
                collected = collected,
                onCollectedChange = { collected = it },
                onNext = { reviewing = true },
                modifier = body
            )
            else -> Column(body, Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(
                    (state as? PageState.Reading)?.message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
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
            Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("사진 찍기")
        }
        TextButton(onClick = onGallery) { Text("앨범에서 고르기") }
    }
}

/** 사진에 밑줄을 긋는 단계. 카메라와 인식기 없이도 그릴 수 있다. */
@Composable
internal fun UnderlinePage(
    bitmap: Bitmap,
    text: PageText,
    collected: List<Collected>,
    onCollectedChange: (List<Collected>) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    var active by remember(text) { mutableStateOf<IntRange?>(null) }
    var drawing by remember(text) { mutableStateOf<IntRange?>(null) }
    var missed by remember(text) { mutableStateOf(false) }
    val history = remember(text) { mutableStateListOf<List<Collected>>() }
    val activeItem = collected.firstOrNull { it.range == active }

    fun change(new: List<Collected>) {
        if (new == collected) return
        history += collected
        onCollectedChange(new)
    }
    fun add(range: IntRange, joinAdjacent: Boolean) {
        val new = collected.plusRange(text, range, joinAdjacent)
        change(new)
        active = new.firstOrNull { range.first in it.range && range.last in it.range }?.range
    }

    Column(modifier) {
        PhotoCanvas(
            bitmap = bitmap,
            text = text,
            collected = collected,
            active = activeItem,
            onDrawing = { drawing = it },
            onUnderline = { range -> missed = range == null; if (range != null) add(range, joinAdjacent = true) },
            onTap = { word -> active = collected.firstOrNull { word != null && word in it.range }?.range },
            onResize = { item, range ->
                val glued = item.glued.filter { it in text.lineEnds(range) }.toSet() +
                    text.lineEnds(range).filter { it !in text.lineEnds(item.range) && text.guessGlued(it) }
                change(collected.map { if (it == item) Collected(range, glued) else it })
                active = range
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        // 고른 글이 바뀌어도 사진이 움직이지 않도록 높이를 고정한다
        Column(Modifier.fillMaxWidth().height(156.dp).padding(horizontal = 16.dp)) {
            val preview = drawing
            Text(
                text = when {
                    preview != null -> text.textOf(preview, text.lineEnds(preview).filter(text::guessGlued).toSet())
                    activeItem != null -> activeItem.text(text)
                    missed -> "그 자리에서 글을 찾지 못했어요. 글자 바로 아래에 그어 주세요."
                    collected.isEmpty() -> "글자 아래에 밑줄을 그어 보세요.\n두 손가락으로 확대하고 옮길 수 있어요."
                    else -> "칠해진 글을 누르면 고치거나 지울 수 있어요."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(
                    alpha = if (preview != null || activeItem != null) 1f else 0.6f
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().height(60.dp).padding(top = 10.dp)
            )
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                if (activeItem != null && preview == null) {
                    val sentence = text.expandToSentence(activeItem.range)
                    if (activeItem.edited == null && sentence != activeItem.range) {
                        TextButton(onClick = { add(sentence, joinAdjacent = false) }) { Text("문장 전체로") }
                    }
                    TextButton(onClick = { change(collected - activeItem); active = null }) { Text("지우기") }
                }
                Spacer(Modifier.weight(1f))
                if (history.isNotEmpty()) {
                    IconButton(onClick = { active = null; onCollectedChange(history.removeAt(history.lastIndex)) }) {
                        Icon(Icons.AutoMirrored.Filled.Undo, "되돌리기", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Button(
                onClick = onNext,
                enabled = collected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text(if (collected.isEmpty()) "다음" else "다음 · 문장 ${collected.size}개") }
        }
    }
}

/** 모은 문장을 읽어 보고 고친 뒤 담는 단계 */
@Composable
internal fun ReviewPage(
    text: PageText,
    collected: List<Collected>,
    onCollectedChange: (List<Collected>) -> Unit,
    onDone: () -> Unit,
    onNextPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.imePadding()) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(collected, key = { _, item -> item.range.toString() }) { index, item ->
                CollectedCard(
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
            OutlinedButton(onClick = onNextPage, modifier = Modifier.weight(1f).height(48.dp)) { Text("담고 더 찍기") }
            Button(onClick = onDone, modifier = Modifier.weight(1f).height(48.dp)) { Text("필사에 담기") }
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
    text: PageText,
    collected: List<Collected>,
    active: Collected?,
    onDrawing: (IntRange?) -> Unit,
    onUnderline: (IntRange?) -> Unit,
    onTap: (Int?) -> Unit,
    onResize: (Collected, IntRange) -> Unit,
    modifier: Modifier
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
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
        // 여백을 빼고 글이 화면에 꽉 차게 시작한다
        val area = remember(text) { text.bounds() }
        val startZoom = remember(text, view) {
            (minOf(view.width / area.width, view.height / area.height) * 0.94f / fit).coerceIn(1f, 6f)
        }
        var zoom by remember(text, view) { mutableFloatStateOf(startZoom) }
        // 화면 가운데를 기준으로 한 사진 중심의 이동량
        var pan by remember(text, view) {
            mutableStateOf(
                Offset(bitmap.width / 2f - area.center.x, bitmap.height / 2f - area.center.y) * (fit * startZoom)
            )
        }
        val stroke = remember(text) { mutableStateListOf<Offset>() }
        var picked by remember(text) { mutableStateOf<IntRange?>(null) }
        var finger by remember(text) { mutableStateOf<Offset?>(null) }
        var resizing by remember(text) { mutableStateOf(false) }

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
        fun gripAt(range: IntRange, grip: Grip) = when (grip) {
            Grip.START -> toView(text.words[range.first].topLeft)
            Grip.END -> toView(text.words[range.last].bottomRight)
        }

        Canvas(
            Modifier.fillMaxSize().pointerInput(text, view) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val item = latestActive?.takeIf { it.edited == null }
                    val grip = item?.let {
                        Grip.entries.map { g -> g to (gripAt(item.range, g) - down.position).getDistance() }
                            .minByOrNull { it.second }!!
                            .takeIf { it.second < 24.dp.toPx() }?.first
                    }
                    val grabbedAt = if (item != null && grip != null) gripAt(item.range, grip) - down.position else Offset.Zero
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
                                        finger = change.position
                                        if (item != null && grip != null) {
                                            picked = text.wordNear(toPage(change.position + grabbedAt))
                                                ?.let { resized(item, grip, it, latestCollected) } ?: picked
                                        } else {
                                            stroke += change.position
                                            picked = text.wordsUnder(stroke.map(::toPage))
                                        }
                                        latestDrawing(picked)
                                    }
                                }
                            }
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                        val result = picked
                        if (!transforming) when {
                            !moved -> latestTap(text.wordAt(toPage(down.position)))
                            item != null && grip != null -> if (result != null && result != item.range) latestResize(item, result)
                            else -> latestUnderline(result)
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
                collected.forEach { item ->
                    if (!(resizing && item == active)) {
                        drawMarks(text, item.range, AccentPeach, if (item == active) 0.42f else 0.26f)
                    }
                }
                picked?.let { drawMarks(text, it, pickColor, 0.32f) }
            }
            drawPage()

            if (active != null && active.edited == null && stroke.size < 2) {
                val range = if (resizing) picked ?: active.range else active.range
                Grip.entries.forEach { grip ->
                    val c = gripAt(range, grip)
                    drawCircle(rimColor, 9.dp.toPx(), c)
                    drawCircle(pickColor, 7.dp.toPx(), c)
                }
            }
            if (stroke.size >= 2) {
                val path = Path().apply {
                    moveTo(stroke[0].x, stroke[0].y)
                    for (i in 1 until stroke.size) lineTo(stroke[i].x, stroke[i].y)
                }
                drawPath(
                    path, pickColor.copy(alpha = 0.7f),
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

/** 고른 단어들을 줄마다 칠하고 밑줄을 긋는다. */
private fun DrawScope.drawMarks(text: PageText, range: IntRange, color: Color, alpha: Float) {
    text.perRow(range).forEach { row ->
        val a = text.words[row.first]
        val b = text.words[row.last]
        val area = Path().apply {
            moveTo(a.topLeft.x, a.topLeft.y)
            for (i in row) text.words[i].topRight.let { lineTo(it.x, it.y) }
            for (i in row.reversed()) text.words[i].bottomRight.let { lineTo(it.x, it.y) }
            lineTo(a.bottomLeft.x, a.bottomLeft.y)
            close()
        }
        drawPath(area, color.copy(alpha = alpha))
        val underline = Path().apply {
            moveTo(a.bottomLeft.x, a.bottomLeft.y)
            for (i in row) text.words[i].bottomRight.let { lineTo(it.x, it.y) }
        }
        val thickness = (b.bottomRight.y - b.topRight.y).coerceAtLeast(12f) * 0.1f
        drawPath(underline, color, style = Stroke(thickness, cap = StrokeCap.Round))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollectedCard(
    item: Collected,
    text: PageText,
    onChange: (Collected) -> Unit,
    onDelete: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(start = 12.dp, top = 4.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            BasicTextField(
                value = item.text(text),
                onValueChange = { onChange(item.copy(edited = it)) },
                modifier = Modifier.weight(1f).padding(top = 10.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Close, "빼기", Modifier.size(16.dp))
            }
        }
        // 책은 단어 중간에서도 줄이 바뀐다. 띄어쓰기가 틀린 자리를 눌러서 고친다.
        val lineEnds = if (item.edited == null) text.lineEnds(item.range) else emptyList()
        if (lineEnds.isNotEmpty()) {
            Text(
                "줄이 바뀐 곳입니다. 누르면 띄어쓰기가 바뀌어요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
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
