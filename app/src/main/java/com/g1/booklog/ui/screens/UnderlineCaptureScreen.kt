package com.g1.booklog.ui.screens

import android.content.ActivityNotFoundException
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
import androidx.compose.animation.core.LinearEasing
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
import com.g1.booklog.ocr.Collected
import com.g1.booklog.ocr.PageReader
import com.g1.booklog.ocr.PageText
import com.g1.booklog.ocr.Pt
import com.g1.booklog.ocr.plusRange
import com.g1.booklog.ui.theme.AccentPeach
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private sealed interface PageState {
    class Reading(val message: String, val bitmap: Bitmap? = null) : PageState
    class Ready(val bitmap: Bitmap, val text: PageText) : PageState
    class Failed(val message: String, val canRetry: Boolean = false) : PageState
}

private enum class Stage { CAMERA, READING, FAILED, MARK, REVIEW }

/** 책을 찍고, 사진 위에 손가락으로 밑줄을 그어 문장을 모으는 화면 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnderlineCaptureScreen(
    onCollect: (List<String>) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    // null이면 촬영 화면. 갤러리에 다녀오는 동안 앱이 정리돼도 고른 사진을 이어서 연다
    var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var galleryMissing by remember { mutableStateOf(false) }

    var page by remember { mutableStateOf<PageState>(PageState.Reading("")) }
    var attempt by remember { mutableIntStateOf(0) }
    var reviewing by remember { mutableStateOf(false) }
    var collected by remember(photoUri) { mutableStateOf(emptyList<Collected>()) }
    var savedCount by rememberSaveable { mutableIntStateOf(0) }
    var confirmClose by remember { mutableStateOf(false) }
    var justSaved by remember { mutableStateOf<Int?>(null) }
    // 사진이 글에 맞춰 다가가는 첫 움직임은 사진마다 한 번만 보여 준다
    var introduced by remember(photoUri) { mutableStateOf(false) }

    fun open(uri: Uri?) {
        page = PageState.Reading("")
        photoUri = uri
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
    fun collect(text: PageText): Int {
        val sentences = collected.map { it.text(text).trim() }.filter { it.isNotEmpty() }
        if (sentences.isNotEmpty()) onCollect(sentences)
        savedCount += sentences.size
        return sentences.size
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
            page = PageState.Reading("글자 인식을 준비하고 있어요.\n처음 한 번은 인터넷이 필요해요.", bitmap)
            val ready = try {
                PageReader.prepare(context); true
            } catch (e: TimeoutCancellationException) { false
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) { false }
            if (!ready) PageState.Failed("글자 인식을 준비하지 못했어요.\n인터넷 연결을 확인하고 다시 시도해 주세요.", canRetry = true)
            else {
                page = PageState.Reading("글자를 읽고 있어요", bitmap)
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
    BackHandler { if (justSaved == null) { if (reviewing) reviewing = false else leave() } }

    val stage = if (photoUri == null) Stage.CAMERA else when (page) {
        is PageState.Failed -> Stage.FAILED
        is PageState.Ready -> if (reviewing && collected.isNotEmpty()) Stage.REVIEW else Stage.MARK
        is PageState.Reading -> Stage.READING
    }
    val dark = stage == Stage.CAMERA || stage == Stage.READING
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
                            Stage.CAMERA, Stage.READING, Stage.FAILED -> "책 찍기"
                            Stage.MARK -> "밑줄 긋기"
                            Stage.REVIEW -> "문장 다듬기"
                        },
                        style = style,
                        color = barInk
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (reviewing) reviewing = false else leave() }) {
                        if (reviewing) Icon(Icons.AutoMirrored.Filled.ArrowBack, "사진으로", tint = barInk)
                        else Icon(Icons.Default.Close, "닫기", tint = barInk)
                    }
                },
                actions = {
                    if (stage == Stage.MARK && collected.isEmpty()) {
                        IconButton(onClick = { openGallery() }) {
                            Icon(Icons.Default.PhotoLibrary, "갤러리에서 고르기", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { openCamera() }) {
                            Icon(Icons.Default.PhotoCamera, "다시 찍기", tint = MaterialTheme.colorScheme.primary)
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
                    else -> fadeIn(tween(260)) togetherWith fadeOut(tween(200))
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
                    modifier = body
                )
                Stage.READING -> (state.value as? PageState.Reading)?.let { ReadingPage(it.bitmap, it.message, body) }
                Stage.FAILED -> (state.value as? PageState.Failed)?.let { failed ->
                    Prompt(
                        message = failed.message,
                        onCamera = { openCamera() }, onGallery = { openGallery() }, modifier = body,
                        onRetry = if (failed.canRetry) ({ attempt++ }) else null
                    )
                }
                Stage.MARK -> (state.value as? PageState.Ready)?.let { ready ->
                    UnderlinePage(
                        bitmap = ready.bitmap,
                        text = ready.text,
                        collected = collected,
                        onCollectedChange = { collected = it },
                        onNext = { reviewing = true },
                        modifier = body,
                        introduce = !introduced,
                        onIntroduced = { introduced = true }
                    )
                }
                Stage.REVIEW -> (state.value as? PageState.Ready)?.let { ready ->
                    ReviewPage(
                        text = ready.text,
                        collected = collected,
                        onCollectedChange = { collected = it; if (it.isEmpty()) reviewing = false },
                        onDone = { if (justSaved == null) justSaved = collect(ready.text) },
                        onNextPage = { if (justSaved == null) { collect(ready.text); reviewing = false; openCamera() } },
                        modifier = body
                    )
                }
            }
        }
    }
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
            Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp))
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
    text: PageText,
    collected: List<Collected>,
    onCollectedChange: (List<Collected>) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    introduce: Boolean = false,
    onIntroduced: () -> Unit = {}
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
            introduce = introduce,
            onIntroduced = onIntroduced,
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        // 고른 글이 바뀌어도 사진이 움직이지 않도록 높이를 고정한다
        Column(
            Modifier.fillMaxWidth().height(172.dp)
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 20.dp)
        ) {
            val preview = drawing
            val quoting = preview != null || activeItem != null
            Text(
                text = when {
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
    text: PageText,
    collected: List<Collected>,
    active: Collected?,
    onDrawing: (IntRange?) -> Unit,
    onUnderline: (IntRange?) -> Unit,
    onTap: (Int?) -> Unit,
    onResize: (Collected, IntRange) -> Unit,
    introduce: Boolean,
    onIntroduced: () -> Unit,
    modifier: Modifier
) {
    val haptic = LocalHapticFeedback.current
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
        val startPan = Offset(bitmap.width / 2f - area.center.x, bitmap.height / 2f - area.center.y) * (fit * startZoom)
        var zoom by remember(text, view) { mutableFloatStateOf(if (introduce) 1f else startZoom) }
        // 화면 가운데를 기준으로 한 사진 중심의 이동량
        var pan by remember(text, view) {
            mutableStateOf(if (introduce) Offset.Zero else startPan)
        }
        var touched by remember(text) { mutableStateOf(false) }
        // 찾은 글줄이 위에서부터 한 번 빛나 어디를 읽었는지 알려 준다
        val reveal = remember(text) { Animatable(if (introduce) 0f else 1f) }
        LaunchedEffect(text, view) {
            if (!introduce) return@LaunchedEffect
            launch { reveal.animateTo(1f, tween(1100, easing = LinearEasing)); onIntroduced() }
            animate(0f, 1f, animationSpec = tween(620, easing = FastOutSlowInEasing)) { t, _ ->
                if (!touched) {
                    zoom = 1f + (startZoom - 1f) * t
                    pan = startPan * t
                }
            }
        }
        // 방금 고른 글에 형광펜이 왼쪽에서 오른쪽으로 칠해진다
        val inkOf = active?.range
        val ink = remember(text) { Animatable(1f) }
        var inked by remember(text) { mutableStateOf(collected.map { it.range }) }
        LaunchedEffect(inkOf) {
            if (inkOf != null && inkOf !in inked) {
                ink.snapTo(0f)
                inked = collected.map { it.range }
                ink.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
            } else inked = collected.map { it.range }
        }
        val gripPop = remember(text) { Animatable(1f) }
        LaunchedEffect(inkOf) {
            if (inkOf != null) {
                gripPop.snapTo(0f)
                gripPop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
            }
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
                    touched = true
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
                                        val before = picked
                                        finger = change.position
                                        if (item != null && grip != null) {
                                            picked = text.wordNear(toPage(change.position + grabbedAt))
                                                ?.let { resized(item, grip, it, latestCollected) } ?: picked
                                        } else {
                                            stroke += change.position
                                            picked = text.wordsUnder(stroke.map(::toPage))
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
                if (reveal.value < 1f) drawReveal(text, reveal.value, pickColor)
                collected.forEach { item ->
                    if (!(resizing && item == active)) drawMarks(
                        text, item.range, AccentPeach,
                        alpha = if (item == active) 0.42f else 0.26f,
                        progress = if (item == active) ink.value else 1f
                    )
                }
                picked?.let { drawMarks(text, it, pickColor, 0.32f) }
            }
            drawPage()

            if (active != null && active.edited == null && stroke.size < 2) {
                val range = if (resizing) picked ?: active.range else active.range
                Grip.entries.forEach { grip ->
                    val c = gripAt(range, grip)
                    drawCircle(rimColor, 9.dp.toPx() * gripPop.value, c)
                    drawCircle(pickColor, 7.dp.toPx() * gripPop.value, c)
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

/** 한 줄에 놓인 단어들을 감싸는 면 */
private fun rowArea(text: PageText, row: IntRange) = Path().apply {
    val a = text.words[row.first]
    moveTo(a.topLeft.x, a.topLeft.y)
    for (i in row) text.words[i].topRight.let { lineTo(it.x, it.y) }
    for (i in row.reversed()) text.words[i].bottomRight.let { lineTo(it.x, it.y) }
    lineTo(a.bottomLeft.x, a.bottomLeft.y)
    close()
}

/** 찾은 줄이 위에서 아래로 차례로 켜졌다 꺼진다. */
private fun DrawScope.drawReveal(text: PageText, progress: Float, color: Color) {
    val rows = text.perRow(text.words.indices)
    rows.forEachIndexed { i, row ->
        val start = 0.6f * i / rows.size
        val t = ((progress - start) / 0.4f).coerceIn(0f, 1f)
        val glow = sin(t * PI.toFloat())
        if (glow > 0.01f) drawPath(rowArea(text, row), color.copy(alpha = 0.3f * glow))
    }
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
            .drawBehind { drawRect(AccentPeach, size = Size(4.dp.toPx(), size.height)) }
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
