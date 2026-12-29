package com.g1.booklog.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.g1.booklog.ocr.Collected
import com.g1.booklog.ocr.PageReader
import com.g1.booklog.ocr.PageText
import com.g1.booklog.ocr.Pt
import com.g1.booklog.ocr.plusRange
import com.g1.booklog.ui.theme.AccentPeach
import kotlinx.coroutines.CancellationException

private sealed interface PageState {
    object Reading : PageState
    class Ready(val bitmap: Bitmap, val text: PageText) : PageState
    class Failed(val message: String) : PageState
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

    var page by remember { mutableStateOf<PageState>(PageState.Reading) }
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
    LaunchedEffect(photoUri) {
        val uri = photoUri ?: return@LaunchedEffect
        page = PageState.Reading
        page = try {
            val bitmap = PageReader.load(context, uri)
            val text = PageReader.read(bitmap)
            if (text.isEmpty) PageState.Failed("글자를 찾지 못했어요.\n밝은 곳에서 책을 펴고 다시 찍어 주세요.")
            else PageState.Ready(bitmap, text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PageState.Failed("사진을 읽지 못했어요.\n다시 찍거나 다른 사진을 골라 주세요.")
        }
    }
    BackHandler { leave() }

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
                        if (savedCount > 0) "밑줄 긋기 · ${savedCount}개 담음" else "밑줄 긋기",
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { leave() }) {
                        Icon(Icons.Default.Close, "닫기", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                actions = {
                    if (photoUri != null && collected.isEmpty()) {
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
                onCamera = { openCamera() }, onGallery = { openGallery() }, modifier = body
            )
            state is PageState.Ready -> UnderlinePage(
                bitmap = state.bitmap,
                text = state.text,
                collected = collected,
                onCollectedChange = { collected = it },
                onDone = { collect(state.text); close() },
                onNextPage = { collect(state.text); openCamera() },
                modifier = body
            )
            else -> Column(body, Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text("글자를 읽고 있어요", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Prompt(message: String, onCamera: () -> Unit, onGallery: () -> Unit, modifier: Modifier) {
    Column(modifier.padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onCamera) {
            Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("사진 찍기")
        }
        TextButton(onClick = onGallery) { Text("앨범에서 고르기") }
    }
}

/** 인식된 쪽에 밑줄을 긋고 모은 문장을 다듬는 본문. 카메라와 인식기 없이도 그릴 수 있다. */
@Composable
internal fun UnderlinePage(
    bitmap: Bitmap,
    text: PageText,
    collected: List<Collected>,
    onCollectedChange: (List<Collected>) -> Unit,
    onDone: () -> Unit,
    onNextPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = LocalContext.current.getSharedPreferences("booklog_prefs", Context.MODE_PRIVATE)
    var wholeSentence by remember { mutableStateOf(prefs.getBoolean("underline_whole_sentence", true)) }
    val listState = rememberLazyListState()
    var missed by remember { mutableStateOf(false) }

    Column(modifier.imePadding()) {
        PhotoCanvas(
            bitmap = bitmap,
            text = text,
            collected = collected,
            onStroke = { stroke ->
                val words = text.wordsUnder(stroke)
                missed = words == null
                if (words != null) {
                    val range = if (wholeSentence) text.expandToSentence(words) else words
                    onCollectedChange(collected.plusRange(text, range, joinAdjacent = !wholeSentence))
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        // 문장이 늘어도 사진이 움직이지 않도록 아래쪽 높이를 고정한다
        Column(Modifier.fillMaxWidth().height(290.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                fun choose(whole: Boolean) {
                    wholeSentence = whole
                    prefs.edit().putBoolean("underline_whole_sentence", whole).apply()
                }
                val colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                )
                FilterChip(wholeSentence, { choose(true) }, { Text("문장 전체") }, colors = colors)
                FilterChip(!wholeSentence, { choose(false) }, { Text("그은 만큼만") }, colors = colors)
            }

            if (collected.isEmpty()) {
                Text(
                    if (missed) "그 자리에서 글을 찾지 못했어요. 글자 바로 아래에 그어 주세요."
                    else "글자 아래에 손가락으로 밑줄을 그어 보세요. 두 손가락으로 확대할 수 있어요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    OutlinedButton(onClick = onNextPage, modifier = Modifier.weight(1f)) { Text("담고 더 찍기") }
                    Button(onClick = onDone, modifier = Modifier.weight(1f)) { Text("필사에 담기 ${collected.size}") }
                }
            }
        }
    }
}

/** 한 손가락은 밑줄, 두 손가락은 확대와 이동 */
@Composable
private fun PhotoCanvas(
    bitmap: Bitmap,
    text: PageText,
    collected: List<Collected>,
    onStroke: (List<Pt>) -> Unit,
    modifier: Modifier
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val currentOnStroke by rememberUpdatedState(onStroke)
    var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
    // 화면 가운데를 기준으로 한 사진 중심의 이동량
    var pan by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val stroke = remember(bitmap) { mutableStateListOf<Offset>() }

    BoxWithConstraints(modifier.clipToBounds().background(MaterialTheme.colorScheme.surfaceVariant)) {
        val view = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val fit = minOf(view.width / bitmap.width, view.height / bitmap.height)
        val scale = fit * zoom

        fun origin(z: Float, p: Offset) = Offset(
            (view.width - bitmap.width * fit * z) / 2 + p.x,
            (view.height - bitmap.height * fit * z) / 2 + p.y
        )
        /** 사진이 화면 밖으로 달아나지 않게 */
        fun clamp(z: Float, p: Offset): Offset {
            val x = ((bitmap.width * fit * z - view.width) / 2).coerceAtLeast(0f)
            val y = ((bitmap.height * fit * z - view.height) / 2).coerceAtLeast(0f)
            return Offset(p.x.coerceIn(-x, x), p.y.coerceIn(-y, y))
        }
        val shown = clamp(zoom, pan)

        Canvas(
            Modifier.fillMaxSize().pointerInput(bitmap, view) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    stroke.clear()
                    stroke += down.position
                    var transforming = false
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            transforming = true
                            stroke.clear()
                        }
                        if (transforming) {
                            val factor = event.calculateZoom()
                            val next = (zoom * factor).coerceIn(1f, 6f)
                            val centroid = event.calculateCentroid()
                            if (centroid != Offset.Unspecified) {
                                val center = Offset(view.width / 2, view.height / 2)
                                val old = clamp(zoom, pan)
                                // 손가락 사이의 지점이 그대로 있도록 확대한다
                                val kept = (centroid - center) - (centroid - center - old) * (next / zoom)
                                pan = clamp(next, kept + event.calculatePan())
                                zoom = next
                            }
                        } else {
                            event.changes.firstOrNull { it.id == down.id && it.positionChanged() }
                                ?.let { stroke += it.position }
                        }
                        event.changes.forEach { it.consume() }
                        if (event.changes.none { it.pressed }) break
                    }
                    if (!transforming && stroke.size >= 2) {
                        val o = origin(zoom, clamp(zoom, pan))
                        val s = fit * zoom
                        currentOnStroke(stroke.map { Pt((it.x - o.x) / s, (it.y - o.y) / s) })
                    }
                    stroke.clear()
                }
            }
        ) {
            val o = origin(zoom, shown)
            withTransform({ translate(o.x, o.y); scale(scale, scale, Offset.Zero) }) {
                drawImage(image)
                collected.forEach { item ->
                    text.perRow(item.range).forEach { row ->
                        val a = text.words[row.first]
                        val b = text.words[row.last]
                        val area = Path().apply {
                            moveTo(a.topLeft.x, a.topLeft.y)
                            for (i in row) text.words[i].topRight.let { lineTo(it.x, it.y) }
                            for (i in row.reversed()) text.words[i].bottomRight.let { lineTo(it.x, it.y) }
                            lineTo(a.bottomLeft.x, a.bottomLeft.y)
                            close()
                        }
                        drawPath(area, AccentPeach.copy(alpha = 0.28f))
                        val underline = Path().apply {
                            moveTo(a.bottomLeft.x, a.bottomLeft.y)
                            for (i in row) text.words[i].bottomRight.let { lineTo(it.x, it.y) }
                        }
                        val thickness = (b.bottomRight.y - b.topRight.y).coerceAtLeast(12f) * 0.12f
                        drawPath(underline, AccentPeach, style = Stroke(thickness, cap = StrokeCap.Round))
                    }
                }
            }
            if (stroke.size >= 2) {
                val path = Path().apply {
                    moveTo(stroke[0].x, stroke[0].y)
                    for (i in 1 until stroke.size) lineTo(stroke[i].x, stroke[i].y)
                }
                drawPath(
                    path, AccentPeach,
                    style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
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
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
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
