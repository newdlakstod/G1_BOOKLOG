package com.g1.booklog.ui.screens

import com.g1.booklog.ui.theme.TextSize
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.ui.theme.StatusCompleted
import com.g1.booklog.ui.theme.StatusReading
import com.g1.booklog.ui.theme.StatusWantToRead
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
                StatusSummaryCard(
                    wantToRead = uiState.wantToReadCount,
                    reading = uiState.readingCount,
                    completed = uiState.completedCount
                )

                AnnualGoalCard(
                    year = thisYear,
                    completedThisYear = completedThisYear,
                    goal = annualGoal,
                    onGoalChange = { newGoal ->
                        annualGoal = newGoal
                        prefs.edit().putInt("annual_goal", newGoal).apply()
                    }
                )
            } else {
                ArchivedYearSummaryCard(year = selectedYear, completedCount = archivedBooks.size)
            }

            if (monthlyStats.isNotEmpty()) {
                MonthlyBarCard(stats = monthlyStats, isCurrentYear = selectedYear == thisYear)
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
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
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
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
    }
}

// ── 전체 현황 ─────────────────────────────────────────────────────────────

@Composable
private fun StatusSummaryCard(wantToRead: Int, reading: Int, completed: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatusStatItem(count = wantToRead, label = "독서예정", color = StatusWantToRead)
            StatDivider()
            StatusStatItem(count = reading,    label = "독서중",   color = StatusReading)
            StatDivider()
            StatusStatItem(count = completed,  label = "독서완료", color = StatusCompleted)
        }
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(40.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    )
}

@Composable
private fun StatusStatItem(count: Int, label: String, color: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = count.toString(),
            fontSize = TextSize.Number,
            fontWeight = FontWeight.Bold,
            color = color,
            lineHeight = 38.sp
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            letterSpacing = 0.5.sp
        )
    }
}

// ── 연간 목표 ─────────────────────────────────────────────────────────────

@Composable
private fun AnnualGoalCard(
    year: Int,
    completedThisYear: Int,
    goal: Int,
    onGoalChange: (Int) -> Unit
) {
    val rate = if (goal > 0) (completedThisYear.toFloat() / goal).coerceIn(0f, 1f) else 0f
    val percent = (rate * 100).toInt()
    var goalText by remember(goal) { mutableStateOf(goal.toString()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${year}년 독서 목표",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (goal > 1) {
                                onGoalChange(goal - 1)
                                goalText = (goal - 1).toString()
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Remove, null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                    OutlinedTextField(
                        value = goalText,
                        onValueChange = { text ->
                            goalText = text.filter { it.isDigit() }.take(3)
                            val parsed = goalText.toIntOrNull()
                            if (parsed != null && parsed >= 1) onGoalChange(parsed)
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        suffix = { Text("권") },
                        modifier = Modifier.width(80.dp),
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    )
                    IconButton(
                        onClick = {
                            onGoalChange(goal + 1)
                            goalText = (goal + 1).toString()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Add, null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "${completedThisYear}권 달성",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${percent}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(rate)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "목표까지 ${(goal - completedThisYear).coerceAtLeast(0)}권 남았어요",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
        }
    }
}

// ── 월별 롤리팝 차트 (1월~12월) ──────────────────────────────────────────

@Composable
private fun MonthlyBarCard(stats: List<Pair<String, Int>>, isCurrentYear: Boolean = true) {
    val maxCount = stats.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val accentColor = Color(0xFF537D96)
    val currentMonth = if (isCurrentYear) Calendar.getInstance().get(Calendar.MONTH) + 1 else -1

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        val allEmpty = stats.all { it.second == 0 }

        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "월별 독서량",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    letterSpacing = 0.5.sp
                )
                if (!allEmpty) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            "완독 권수",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (allEmpty) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "아직 완독한 책이 없어요",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                }
            } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                stats.forEachIndexed { idx, (_, count) ->
                    val isCurrentMonth = (idx + 1) == currentMonth
                    val fraction = if (count > 0) count.toFloat() / maxCount else 0f
                    val circleSize = if (count > 0) {
                        18.dp
                    } else 5.dp
                    val stemHeight = (fraction * 60).dp
                    val dotColor = if (count > 0) {
                        if (isCurrentMonth) accentColor else accentColor.copy(alpha = 0.5f)
                    } else accentColor.copy(alpha = 0.13f)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(110.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        // Circle with count inside
                        Box(
                            modifier = Modifier
                                .size(circleSize)
                                .clip(CircleShape)
                                .background(dotColor),
                            contentAlignment = Alignment.Center
                        ) {
                            if (count > 0) {
                                Text(
                                    text = count.toString(),
                                    color = Color.White,
                                    fontSize = TextSize.Caption,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                        // Stem
                        if (stemHeight > 0.dp) {
                            Box(
                                modifier = Modifier
                                    .width(1.5.dp)
                                    .height(stemHeight)
                                    .background(dotColor)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        // Month label
                        Text(
                            text = "${idx + 1}",
                            fontSize = TextSize.Caption,
                            fontWeight = if (isCurrentMonth) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrentMonth) accentColor
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                        )
                    }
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
    val starColor = Color(0xFFEC8F8D)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        val allEmpty = stats.all { it.second == 0 }

        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "별점 분포",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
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
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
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
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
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
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "최근 완독",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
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
                    if (book.coverImageUrl.isNotEmpty()) {
                        AsyncImage(
                            model = book.coverImageUrl,
                            contentDescription = book.title,
                            modifier = Modifier
                                .size(34.dp, 48.dp)
                                .shadow(3.dp, RoundedCornerShape(4.dp))
                                .clip(RoundedCornerShape(4.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        BookCoverPlaceholder(
                            title = book.title,
                            modifier = Modifier
                                .size(34.dp, 48.dp)
                                .shadow(3.dp, RoundedCornerShape(4.dp))
                        )
                    }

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
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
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
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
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
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "완독 리스트",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(14.dp))

            val rows = books.chunked(5)
            rows.forEach { rowBooks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowBooks.forEach { book ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(4.dp))
                                .combinedClickable(
                                    onClick = { onBookClick(book.id) },
                                    onLongClick = { bookToDelete = book }
                                )
                        ) {
                            if (book.coverImageUrl.isNotEmpty()) {
                                AsyncImage(
                                    model = book.coverImageUrl,
                                    contentDescription = book.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                BookCoverPlaceholder(
                                    title = book.title,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                    repeat(5 - rowBooks.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}
