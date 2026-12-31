package com.g1.booklog.ui.screens

import com.g1.booklog.ui.theme.fieldColors
import com.g1.booklog.ui.theme.statusTone
import com.g1.booklog.ui.theme.Oat
import com.g1.booklog.ui.theme.CoverColors
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.StarColor
import androidx.compose.foundation.BorderStroke
import com.g1.booklog.ui.theme.TextSize
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.g1.booklog.ui.theme.BookIcons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.ui.theme.StatusCompleted
import com.g1.booklog.ui.viewmodel.BookViewModel
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.flow.flowOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: BookViewModel,
    onNavigateBack: () -> Unit = {},
    onBookClick: (Long) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val archivedYears by viewModel.archivedYears.collectAsState()

    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("booklog_prefs", Context.MODE_PRIVATE) }
    var annualGoal by remember { mutableIntStateOf(prefs.getInt("annual_goal", 12)) }

    val thisYear = Calendar.getInstance().get(Calendar.YEAR)
    var selectedYear by remember { mutableIntStateOf(thisYear) }

    val monthlyStats by remember(selectedYear) {
        viewModel.getMonthlyReadingStatsForYear(selectedYear)
    }.collectAsState(initial = emptyList())

    val archivedBooks by remember(selectedYear) {
        if (selectedYear == thisYear) flowOf(emptyList<Book>())
        else viewModel.getArchivedBooks(selectedYear)
    }.collectAsState(initial = emptyList())

    val completedThisYear = remember(uiState.allBooks, thisYear) {
        uiState.allBooks.count { book ->
            book.status == ReadingStatus.COMPLETED &&
            book.endDate != null &&
            Calendar.getInstance().apply { timeInMillis = book.endDate }
                .get(Calendar.YEAR) == thisYear
        }
    }

    val displayBooks = if (selectedYear == thisYear) {
        uiState.allBooks.filter { it.status == ReadingStatus.COMPLETED }
    } else {
        archivedBooks
    }

    val recentCompleted = remember(displayBooks) {
        displayBooks.filter { it.endDate != null }.sortedByDescending { it.endDate }.take(10)
    }

    val ratingStats = remember(displayBooks) {
        val rated = displayBooks.filter { it.rating > 0f }
        (5 downTo 1).map { stars -> stars to rated.count { it.rating.toInt() == stars } }
    }

    val entrance = rememberEntrance()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "독서 통계",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 연도 선택 (아카이브된 연도가 있을 때만 표시)
            if (archivedYears.isNotEmpty()) {
                YearSelector(
                    years = listOf(thisYear) + archivedYears,
                    selectedYear = selectedYear,
                    onYearSelect = { selectedYear = it }
                )
            }

            if (selectedYear == thisYear) {
                AnnualGoalCard(
                    year = thisYear,
                    completedThisYear = completedThisYear,
                    goal = annualGoal,
                    onGoalChange = { newGoal ->
                        annualGoal = newGoal
                        prefs.edit().putInt("annual_goal", newGoal).apply()
                    },
                    modifier = Modifier.riseIn(entrance, 0)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(uiState.wantToReadCount, uiState.readingCount, uiState.completedCount).forEachIndexed { i, count ->
                        StatusTile(count, ReadingStatus.entries[i], Modifier.weight(1f).riseIn(entrance, i + 1))
                    }
                }
            } else {
                ArchivedYearSummaryCard(year = selectedYear, completedCount = archivedBooks.size)
            }

            if (monthlyStats.isNotEmpty()) {
                MonthlyBooksCard(monthlyStats, selectedYear == thisYear, entrance, Modifier.riseIn(entrance, 4))
            }

            if (selectedYear == thisYear) {
                RatingDistributionCard(stats = ratingStats)

                if (recentCompleted.isNotEmpty()) {
                    RecentCompletedCard(
                        books = recentCompleted,
                        onBookClick = onBookClick,
                        onDeleteBook = { viewModel.deleteBook(it) }
                    )
                }
            } else {
                if (displayBooks.isNotEmpty()) {
                    CompletedGridCard(
                        books = displayBooks.sortedByDescending { it.endDate ?: it.createdAt },
                        onBookClick = onBookClick,
                        onDeleteBook = { viewModel.deleteBook(it) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

// ── 연도 선택 ─────────────────────────────────────────────────────────────

@Composable
private fun YearSelector(
    years: List<Int>,
    selectedYear: Int,
    onYearSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        years.forEach { year ->
            FilterChip(
                selected = year == selectedYear,
                onClick = { onYearSelect(year) },
                label = { Text("${year}년") }
            )
        }
    }
}

// ── 아카이브 연도 요약 ─────────────────────────────────────────────────────

@Composable
private fun ArchivedYearSummaryCard(year: Int, completedCount: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${year}년 독서 기록",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = completedCount.toString(),
                    fontSize = TextSize.Number,
                    fontWeight = FontWeight.Bold,
                    color = StatusCompleted,
                    lineHeight = 38.sp
                )
                Text(
                    text = "권 완독",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
    }
}

// ── 전체 현황 ─────────────────────────────────────────────────────────────

@Composable
private fun StatusTile(count: Int, status: ReadingStatus, modifier: Modifier = Modifier) {
    val tone = statusTone(status)
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(tone.container)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(count.toString(), style = MaterialTheme.typography.headlineLarge, color = tone.content)
        Text(status.label, style = MaterialTheme.typography.labelMedium, color = tone.content, maxLines = 1)
    }
}

// ── 연간 목표 ─────────────────────────────────────────────────────────────

@Composable
private fun AnnualGoalCard(
    year: Int,
    completedThisYear: Int,
    goal: Int,
    onGoalChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val rate = if (goal > 0) (completedThisYear.toFloat() / goal).coerceIn(0f, 1f) else 0f
    // 처음 열릴 때 0에서 차오른다
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val shown by animateFloatAsState(
        if (started) rate else 0f, tween(900, easing = CubicBezierEasing(0.3f, 1f, 0.4f, 1f)), label = "goal"
    )
    var typing by rememberSaveable { mutableStateOf(false) }
    if (typing) GoalDialog(goal, onDone = { onGoalChange(it); typing = false }, onDismiss = { typing = false })

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val track = MaterialTheme.colorScheme.surfaceVariant
            val fill = MaterialTheme.colorScheme.primary
            Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val width = 11.dp.toPx()
                    val at = Offset(width / 2, width / 2)
                    val arc = Size(size.width - width, size.height - width)
                    drawArc(track, 0f, 360f, false, at, arc, style = Stroke(width))
                    if (shown > 0f) drawArc(fill, -90f, 360f * shown, false, at, arc, style = Stroke(width, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${(shown * 100 + 0.01f).toInt()}%",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${completedThisYear}권 달성",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${year}년 독서 목표",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilledTonalIconButton(onClick = { onGoalChange(goal - 1) }, enabled = goal > 1, modifier = Modifier.size(40.dp)) {
                        Icon(BookIcons.Remove, "목표 줄이기")
                    }
                    // 숫자를 누르면 직접 적을 수 있다
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClickLabel = "목표 직접 적기") { typing = true }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RollingNumber(goal, MaterialTheme.typography.headlineMedium)
                        Text(" 권", style = MaterialTheme.typography.bodyMedium)
                    }
                    FilledTonalIconButton(onClick = { onGoalChange(goal + 1) }, enabled = goal < 999, modifier = Modifier.size(40.dp)) {
                        Icon(BookIcons.Add, "목표 늘리기")
                    }
                }
                Text(
                    if (goal > completedThisYear) "목표까지 ${goal - completedThisYear}권 남았어요" else "올해 목표를 이뤘어요",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun GoalDialog(goal: Int, onDone: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(goal.toString()) }
    val number = text.toIntOrNull()?.takeIf { it >= 1 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("독서 목표") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(3) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                suffix = { Text("권") },
                colors = fieldColors(),
                shape = RoundedCornerShape(12.dp)
            )
        },
        confirmButton = { TextButton(onClick = { number?.let(onDone) }, enabled = number != null) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
    )
}

// ── 월별 독서량: 읽은 만큼 책이 쌓인다 (1월~12월) ─────────────────────────

@Composable
private fun MonthlyBooksCard(
    stats: List<Pair<String, Int>>,
    isCurrentYear: Boolean,
    entrance: Entrance,
    modifier: Modifier = Modifier
) {
    val month = if (isCurrentYear) Calendar.getInstance().get(Calendar.MONTH) else -1
    val most = stats.maxOfOrNull { it.second } ?: 0
    // 많이 읽은 달이 있으면 책을 얇게 해서 한 칸에 모두 쌓는다
    val step = (96f / most.coerceAtLeast(1)).coerceAtMost(20f)
    val gap = if (step > 6f) 2f else 0.5f

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "월별 독서량",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (most > 0) Text(
                    if (month >= 0) "${month + 1}월 ${stats.getOrNull(month)?.second ?: 0}권" else "모두 ${stats.sumOf { it.second }}권",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (most == 0) {
                Text(
                    "아직 완독한 책이 없어요",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp)
                )
                return@Column
            }
            Spacer(modifier = Modifier.height(8.dp))
            val summary = stats.mapIndexedNotNull { i, (_, n) -> if (n > 0) "${i + 1}월 ${n}권" else null }.joinToString(", ")
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = summary },
                verticalAlignment = Alignment.Bottom
            ) {
                stats.forEachIndexed { idx, (_, count) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (count > 0) Text(
                            count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        for (i in count - 1 downTo 0) {
                            Box(
                                Modifier
                                    .riseIn(entrance, 9 + i.coerceAtMost(6), from = (-60).dp)
                                    .padding(start = 2.dp, end = 2.dp, bottom = gap.dp)
                                    .fillMaxWidth()
                                    .height((step - gap).dp)
                                    .clip(RoundedCornerShape((step / 7).dp))
                                    .background(CoverColors[(idx * 2 + i) % CoverColors.size])
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(4.dp).background(Oat))
                        Text(
                            "${idx + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (idx == month) FontWeight.Bold else FontWeight.Normal,
                            color = if (idx == month) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

// ── 별점 분포 ─────────────────────────────────────────────────────────────

@Composable
private fun RatingDistributionCard(stats: List<Pair<Int, Int>>) {
    val maxCount = stats.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val starColor = StarColor

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        val allEmpty = stats.all { it.second == 0 }

        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "별점 분포",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(14.dp))
            if (allEmpty) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "아직 별점을 매긴 책이 없어요",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else stats.forEach { (stars, count) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "★".repeat(stars),
                        fontSize = TextSize.Caption,
                        color = starColor,
                        modifier = Modifier.width(64.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(starColor.copy(alpha = 0.12f))
                    ) {
                        val fraction = if (maxCount > 0) count.toFloat() / maxCount else 0f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(starColor)
                        )
                    }
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(20.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                }
            }
        }
    }
}

// ── 최근 완독 리스트 ───────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentCompletedCard(
    books: List<Book>,
    onBookClick: (Long) -> Unit = {},
    onDeleteBook: (Book) -> Unit = {}
) {
    val dateFormat = remember { SimpleDateFormat("yyyy.MM.dd", Locale.KOREA) }
    var bookToDelete by remember { mutableStateOf<Book?>(null) }

    bookToDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            title = { Text("책 삭제") },
            text = {
                Text(
                    "「${book.title}」을(를) 삭제할까요?\n삭제된 책은 복구할 수 없습니다.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteBook(book)
                    bookToDelete = null
                }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }) { Text("취소") }
            }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "최근 완독",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(14.dp))

            books.forEachIndexed { index, book ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { onBookClick(book.id) },
                            onLongClick = { bookToDelete = book }
                        )
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 책 표지 썸네일
                    BookCover(book, Modifier.flyingCover(book).width(38.dp).aspectRatio(COVER_RATIO), elevation = 3.dp)

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (book.author.isNotBlank()) {
                            Text(
                                text = book.author,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (book.rating > 0f) {
                            StarRatingDisplay(rating = book.rating, starSize = 12.dp)
                        }
                    }

                    book.endDate?.let { date ->
                        Text(
                            text = dateFormat.format(Date(date)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = TextSize.Caption
                        )
                    }
                }

                if (index < books.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                        thickness = 1.dp
                    )
                }
            }
        }
    }
}

// ── 완독 리스트 그리드 (아카이브 연도용) ─────────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompletedGridCard(
    books: List<Book>,
    onBookClick: (Long) -> Unit = {},
    onDeleteBook: (Book) -> Unit = {}
) {
    var bookToDelete by remember { mutableStateOf<Book?>(null) }

    bookToDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            title = { Text("책 삭제") },
            text = {
                Text(
                    "「${book.title}」을(를) 삭제할까요?\n삭제된 책은 복구할 수 없습니다.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteBook(book)
                    bookToDelete = null
                }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }) { Text("취소") }
            }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "완독 리스트",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(14.dp))

            val rows = books.chunked(5)
            rows.forEach { rowBooks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowBooks.forEach { book ->
                        BookCover(
                            book,
                            Modifier
                                .flyingCover(book)
                                .weight(1f)
                                .aspectRatio(COVER_RATIO)
                                .combinedClickable(
                                    onClick = { onBookClick(book.id) },
                                    onLongClick = { bookToDelete = book }
                                ),
                            elevation = 3.dp
                        )
                    }
                    repeat(5 - rowBooks.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
