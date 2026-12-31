package com.g1.booklog.ui.screens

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
    onCapture: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    var sortOrder by remember { mutableStateOf(NoteSortOrder.UPDATED) }
    var showSortMenu by remember { mutableStateOf(false) }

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
        if (noteBooks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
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
            val entrance = rememberEntrance()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(noteBooks, key = { _, book -> book.id }) { index, book ->
                    NoteCard(book, onClick = { onBookClick(book.id) }, modifier = Modifier.riseIn(entrance, index))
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
