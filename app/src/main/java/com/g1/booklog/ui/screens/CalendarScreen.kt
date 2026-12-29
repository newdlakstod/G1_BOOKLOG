package com.g1.booklog.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.viewmodel.BookViewModel
import java.util.*

private val DAY_LABELS = listOf("일", "월", "화", "수", "목", "금", "토")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(viewModel: BookViewModel, onBookClick: (Long) -> Unit = {}) {
    val uiState by viewModel.uiState.collectAsState()

    val now = Calendar.getInstance()
    var displayYear  by remember { mutableIntStateOf(now.get(Calendar.YEAR))  }
    var displayMonth by remember { mutableIntStateOf(now.get(Calendar.MONTH)) }

    val todayYear  = now.get(Calendar.YEAR)
    val todayMonth = now.get(Calendar.MONTH)
    val todayDay   = now.get(Calendar.DAY_OF_MONTH)

    var selectedDayBooks by remember { mutableStateOf<List<Book>>(emptyList()) }
    var selectedDay by remember { mutableStateOf<Int?>(null) }

    // 달마다 날짜별 완독한 책
    val finished: Map<Triple<Int, Int, Int>, List<Book>> = remember(uiState.shelf) {
        uiState.shelf.filter { it.status == ReadingStatus.COMPLETED && it.endDate != null }.groupBy { book ->
            Calendar.getInstance().apply { timeInMillis = book.endDate!! }
                .let { Triple(it.get(Calendar.YEAR), it.get(Calendar.MONTH), it.get(Calendar.DAY_OF_MONTH)) }
        }
    }
    val monthCount = finished.entries.sumOf { (day, books) -> if (day.first == displayYear && day.second == displayMonth) books.size else 0 }
    fun move(step: Int) {
        val month = displayYear * 12 + displayMonth + step
        displayYear = month / 12
        displayMonth = month % 12
    }

    selectedDay?.let { day ->
        ModalBottomSheet(onDismissRequest = { selectedDay = null }, containerColor = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
                Text("${displayMonth + 1}월 ${day}일에 다 읽은 책", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                selectedDayBooks.forEach { book ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable { selectedDay = null; onBookClick(book.id) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        BookCover(book.title, book.coverImageUrl, Modifier.size(48.dp, 70.dp), corner = 4.dp, elevation = 3.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(book.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            if (book.rating > 0f) StarRatingDisplay(book.rating, starSize = 14.dp)
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PaperTopBar("달력") {
                if (displayYear != todayYear || displayMonth != todayMonth) TextButton(onClick = {
                    displayYear = todayYear; displayMonth = todayMonth
                }) { Text("이번 달") }
            }
        }
    ) { paddingValues ->
        Column(Modifier.fillMaxSize().padding(paddingValues).padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${displayYear}년 ${displayMonth + 1}월", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (monthCount > 0) "${monthCount}권 완독" else "완독한 책이 없어요",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { move(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "이전 달") }
                IconButton(onClick = { move(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "다음 달") }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                DAY_LABELS.forEachIndexed { idx, label ->
                    Text(
                        label, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                        color = if (idx == 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // 달이 넘어가는 방향으로 종이가 밀린다. 옆으로 쓸어도 넘어간다.
            var dragged by remember { mutableFloatStateOf(0f) }
            AnimatedContent(
                targetState = displayYear * 12 + displayMonth,
                modifier = Modifier.weight(1f).pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = { if (dragged > 60.dp.toPx()) move(-1) else if (dragged < -60.dp.toPx()) move(1) }
                    ) { _, amount -> dragged += amount }
                },
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(240, 60)) + slideInHorizontally(tween(340)) { it / 4 * dir }) togetherWith
                        (fadeOut(tween(140)) + slideOutHorizontally(tween(280)) { -it / 6 * dir })
                },
                label = "month"
            ) { month ->
                val year = month / 12
                val index = month % 12
                val first = Calendar.getInstance().apply { set(year, index, 1) }
                val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
                val lead = first.get(Calendar.DAY_OF_WEEK) - 1
                Column(Modifier.fillMaxSize()) {
                    List((lead + days + 6) / 7 * 7) { i -> (i - lead + 1).takeIf { it in 1..days } }.chunked(7).forEach { week ->
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            week.forEachIndexed { column, day ->
                                val books = day?.let { finished[Triple(year, index, it)] }.orEmpty()
                                DayCell(
                                    day = day, books = books,
                                    isToday = year == todayYear && index == todayMonth && day == todayDay,
                                    isSunday = column == 0,
                                    onClick = if (books.isEmpty() || day == null) null else { { selectedDayBooks = books; selectedDay = day } },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: Int?,
    books: List<Book>,
    isToday: Boolean,
    isSunday: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier
) {
    Column(
        modifier.then(if (onClick != null) Modifier.pressable().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick) else Modifier).padding(horizontal = 3.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (day == null) return@Column
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                day.toString(), style = MaterialTheme.typography.labelSmall,
                color = when {
                    isToday -> MaterialTheme.colorScheme.onPrimary
                    isSunday -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
        if (books.isNotEmpty()) Box(Modifier.weight(1f, fill = false).padding(vertical = 2.dp).aspectRatio(0.68f)) {
            BookCover(books.first().title, books.first().coverImageUrl, Modifier.fillMaxSize().riseIn(), corner = 3.dp, elevation = 3.dp)
            if (books.size > 1) Text(
                "+${books.size - 1}",
                Modifier.align(Alignment.BottomEnd).padding(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 5.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}
