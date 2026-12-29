package com.g1.booklog.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.ink
import com.g1.booklog.ui.viewmodel.BookViewModel
import java.text.SimpleDateFormat
import java.util.*

private fun yearOf(millis: Long) = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR)
private fun monthOf(millis: Long) = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.MONTH)

@Composable
fun StatsScreen(viewModel: BookViewModel, onBookClick: (Long) -> Unit = {}) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("booklog_prefs", Context.MODE_PRIVATE) }
    var goal by remember { mutableIntStateOf(prefs.getInt("annual_goal", 12)) }

    val thisYear = Calendar.getInstance().get(Calendar.YEAR)
    var year by rememberSaveable { mutableIntStateOf(thisYear) }
    val done = remember(uiState.shelf) { uiState.shelf.filter { it.status == ReadingStatus.COMPLETED } }
    // 완료일이 비어 있던 예전 책은 보관된 해, 그것도 없으면 올해로 센다
    fun Book.doneYear() = endDate?.let(::yearOf) ?: archivedYear ?: thisYear
    val years = remember(done) { (done.map { it.doneYear() } + thisYear).distinct().sortedDescending() }
    val books = remember(done, year) { done.filter { it.doneYear() == year }.sortedByDescending { it.endDate ?: it.createdAt } }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { PaperTopBar("통계") }) { padding ->
        if (!uiState.isLoading) Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (years.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                years.forEach { y ->
                    FilterChip(
                        y == year, { year = y }, { Text("${y}년") }, shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
            // 해가 바뀌면 숫자와 막대가 처음부터 다시 자란다
            key(year) {
                if (year == thisYear) {
                    GoalCard(books.size, goal) { goal = it; prefs.edit().putInt("annual_goal", it).apply() }
                    PaperCard(Modifier.riseIn(1)) {
                        Row(Modifier.fillMaxWidth()) {
                            StatusCount(ReadingStatus.WANT_TO_READ, uiState.wantToReadCount)
                            StatusCount(ReadingStatus.READING, uiState.readingCount)
                            StatusCount(ReadingStatus.COMPLETED, books.size)
                        }
                    }
                } else PaperCard(Modifier.riseIn(0)) {
                    Text("${year}년에 다 읽은 책", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.Bottom) {
                        CountUp(books.size, MaterialTheme.typography.displayLarge, MaterialTheme.colorScheme.primary)
                        Text("권", Modifier.padding(start = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge)
                    }
                }
                MonthlyCard(books, if (year == thisYear) Calendar.getInstance().get(Calendar.MONTH) else -1)
                RatingCard(books)
                if (books.isNotEmpty()) FinishedCard(books, onBookClick)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun GoalCard(done: Int, goal: Int, onGoal: (Int) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    if (editing) GoalDialog(goal, { onGoal(it); editing = false }) { editing = false }
    PaperCard(Modifier.riseIn(0)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            val sweep by growTo((done.toFloat() / goal).coerceIn(0f, 1f))
            val track = MaterialTheme.colorScheme.surfaceVariant
            val ring = MaterialTheme.colorScheme.primary
            Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 11.dp.toPx()
                    val box = Size(size.width - w, size.height - w)
                    drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
                    if (sweep > 0f) drawArc(ring, -90f, 360f * sweep, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CountUp(done, MaterialTheme.typography.displaySmall, MaterialTheme.colorScheme.onSurface)
                    Text("/ ${goal}권", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f)) {
                Text("올해 목표", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (done >= goal) "목표를 이뤘어요" else "${goal - done}권만 더\n읽으면 돼요",
                    style = MaterialTheme.typography.headlineSmall
                )
                TextButton(onClick = { editing = true }, contentPadding = PaddingValues(0.dp)) { Text("목표 바꾸기") }
            }
        }
    }
}

@Composable
private fun GoalDialog(start: Int, onDone: (Int) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableIntStateOf(start) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("올해 몇 권 읽을까요?", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
                OutlinedIconButton(onClick = { value-- }, enabled = value > 1) { Icon(Icons.Outlined.Remove, "한 권 줄이기") }
                PageField(
                    value.toString(), { value = (it.toIntOrNull() ?: 1).coerceIn(1, 999) }, MaterialTheme.typography.headlineMedium,
                    Modifier.padding(horizontal = 16.dp), unit = "권"
                )
                OutlinedIconButton(onClick = { value++ }, enabled = value < 999) { Icon(Icons.Outlined.Add, "한 권 늘리기") }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(value) }) { Text("정하기") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
    )
}

@Composable
private fun RowScope.StatusCount(status: ReadingStatus, count: Int) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        CountUp(count, MaterialTheme.typography.displaySmall, status.ink)
        Text(status.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CardLabel(text: String) =
    Text(text, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun MonthlyCard(books: List<Book>, currentMonth: Int) {
    val counts = remember(books) { books.mapNotNull { it.endDate }.groupingBy(::monthOf).eachCount().let { m -> List(12) { m[it] ?: 0 } } }
    val most = counts.max().coerceAtLeast(1)
    PaperCard(Modifier.riseIn(2)) {
        CardLabel("달마다 읽은 책")
        if (counts.all { it == 0 }) Text("한 권을 다 읽으면 여기에 막대가 자라요", style = MaterialTheme.typography.bodyMedium)
        else Row(Modifier.fillMaxWidth().height(148.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            counts.forEachIndexed { month, count ->
                val grown by growTo(count.toFloat() / most, 35 * month)
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Bottom, Alignment.CenterHorizontally) {
                    if (count > 0) Text(count.toString(), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier.fillMaxWidth().height(4.dp + 92.dp * grown)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                            .background(if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${month + 1}", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                        color = if (month == currentMonth) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun RatingCard(books: List<Book>) {
    val counts = remember(books) { (5 downTo 1).map { stars -> stars to books.count { it.rating.toInt() == stars } } }
    val most = counts.maxOf { it.second }
    if (most == 0) return
    PaperCard(Modifier.riseIn(3)) {
        CardLabel("별점")
        counts.forEach { (stars, count) ->
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$stars", Modifier.width(12.dp), style = MaterialTheme.typography.labelMedium)
                Icon(Icons.Rounded.Star, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(10.dp))
                val grown by growTo(count.toFloat() / most, 60 * (5 - stars))
                Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(grown).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
                }
                Text("$count", Modifier.width(28.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun FinishedCard(books: List<Book>, onBookClick: (Long) -> Unit) {
    val format = remember { SimpleDateFormat("M월 d일", Locale.KOREA) }
    PaperCard(Modifier.riseIn(4), padding = 0.dp) {
        Box(Modifier.padding(start = 20.dp, top = 20.dp)) { CardLabel("다 읽은 책") }
        books.forEach { book ->
            Row(
                Modifier.fillMaxWidth().clickable { onBookClick(book.id) }.padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BookCover(book.title, book.coverImageUrl, Modifier.size(38.dp, 56.dp), corner = 3.dp, elevation = 2.dp)
                Column(Modifier.weight(1f)) {
                    Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(book.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                book.endDate?.let {
                    Text(format.format(Date(it)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
