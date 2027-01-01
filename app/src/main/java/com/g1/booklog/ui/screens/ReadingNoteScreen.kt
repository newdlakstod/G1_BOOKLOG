package com.g1.booklog.ui.screens

import com.g1.booklog.R
import androidx.compose.ui.res.painterResource
import com.g1.booklog.data.model.Sentence
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.lazy.itemsIndexed
import com.g1.booklog.ui.components.*
import androidx.compose.foundation.BorderStroke
import com.g1.booklog.ui.theme.BookIcons
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.parseHighlights
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.ui.viewmodel.BookViewModel
import java.text.SimpleDateFormat
import java.util.*

enum class NoteSortOrder(val label: String) {
    UPDATED("수정한 시간순"),
    END_DATE_DESC("독서완료일 내림차순"),
    END_DATE_ASC("독서완료일 오름차순"),
    RATING("평점순")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingNoteScreen(
    viewModel: BookViewModel,
    onBookClick: (Long) -> Unit,
    onCapture: () -> Unit = {},
    onSentences: () -> Unit = {},
    onCaptureSentence: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val sentences by viewModel.sentences.collectAsState()
    var sortOrder by remember { mutableStateOf(NoteSortOrder.UPDATED) }
    var showSortMenu by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    if (writing) SentenceDialog(
        Sentence(text = ""), onSave = { viewModel.saveSentence(it); writing = false },
        onDelete = {}, onDismiss = { writing = false }
    )

    val noteBooks = remember(uiState.allBooks, sortOrder) {
        val filtered = uiState.allBooks.filter { it.rating > 0f || it.review.isNotBlank() || it.highlights.isNotBlank() }
        when (sortOrder) {
            NoteSortOrder.UPDATED       -> filtered.sortedByDescending { it.updatedAt }
            NoteSortOrder.END_DATE_DESC -> filtered.sortedByDescending { it.endDate ?: Long.MIN_VALUE }
            NoteSortOrder.END_DATE_ASC  -> filtered.sortedBy { it.endDate ?: Long.MAX_VALUE }
            NoteSortOrder.RATING        -> filtered.sortedByDescending { it.rating }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "독서노트",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = onCapture) {
                        Icon(BookIcons.Camera, "책 찍어 필사하기", tint = MaterialTheme.colorScheme.primary)
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(BookIcons.Sort, "정렬", tint = MaterialTheme.colorScheme.primary)
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            NoteSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (sortOrder == order) {
                                                Icon(
                                                    BookIcons.Check, null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            } else {
                                                Spacer(Modifier.size(14.dp))
                                            }
                                            Text(order.label, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    },
                                    onClick = {
                                        sortOrder = order
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        val entrance = rememberEntrance()
        Column(Modifier.fillMaxSize().padding(paddingValues)) {
        // 책 노트와 따로, 정렬이나 스크롤과 상관없이 늘 맨 위에 둔다
        SentencesCard(
            sentences, onOpen = onSentences, onCapture = onCaptureSentence,
            onWrite = { writing = true },
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp).riseIn(entrance, 0)
        )
        if (noteBooks.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "아직 작성된 노트가 없어요",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "책 상세에서 별점, 한줄평, 필사를 남겨보세요",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(noteBooks, key = { _, book -> book.id }) { index, book ->
                    NoteCard(book, onClick = { onBookClick(book.id) }, modifier = Modifier.riseIn(entrance, index + 1))
                }
            }
        }
        }
    }
}

/** 나만의 문장 모으기. 누르면 모은 문장을 보고, 아래 단추로 바로 찍거나 적는다 */
@Composable
private fun SentencesCard(
    sentences: List<Sentence>,
    onOpen: () -> Unit,
    onCapture: () -> Unit,
    onWrite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(R.drawable.quote_mark), null, tint = ink, modifier = Modifier.size(34.dp))
                Column(Modifier.weight(1f)) {
                    Text("나만의 문장 모으기", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ink)
                    Text(
                        sentences.firstOrNull()?.text ?: "책이 아니어도 마음에 남은 글을 모아 보세요",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = if (sentences.isEmpty()) FontFamily.Default else FontFamily.Serif,
                        color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (sentences.isNotEmpty()) Text("${sentences.size}개", style = MaterialTheme.typography.labelMedium, color = ink)
            }
            Row {
                TextButton(onClick = onCapture) {
                    Icon(BookIcons.Camera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("찍기")
                }
                TextButton(onClick = onWrite) {
                    Icon(BookIcons.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("적기")
                }
            }
        }
    }
}

/** 남긴 문장이 가장 먼저 보이는 카드. 한줄평이 없으면 첫 필사를 보여 준다 */
@Composable
private fun NoteCard(book: Book, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dateFormat = remember { SimpleDateFormat("yyyy.MM.dd", Locale.KOREA) }
    val highlights = remember(book.highlights) { parseHighlights(book.highlights) }
    val quote = book.review.ifBlank { highlights.firstOrNull()?.text.orEmpty() }

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            BookCover(book, Modifier.flyingCover(book).width(76.dp).aspectRatio(COVER_RATIO), elevation = 4.dp)

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (book.rating > 0f) StarRatingDisplay(rating = book.rating)
                }
                if (book.author.isNotBlank()) {
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (quote.isNotBlank()) {
                    Text(
                        text = quote,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Serif,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp).quoteBar()
                    )
                }

                val dateLabel = when {
                    book.status == ReadingStatus.COMPLETED && book.endDate != null ->
                        "완독 ${dateFormat.format(Date(book.endDate))}"
                    else -> dateFormat.format(Date(book.updatedAt))
                }
                Text(
                    text = if (highlights.isEmpty()) dateLabel else "$dateLabel · 필사 ${highlights.size}개",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}
