package com.g1.booklog.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.data.model.parseHighlights
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.BookSerif
import com.g1.booklog.ui.theme.ThinNoteIcon
import com.g1.booklog.ui.viewmodel.BookViewModel
import java.text.SimpleDateFormat
import java.util.*

enum class NoteSortOrder(val label: String) {
    UPDATED("수정한 시간순"),
    END_DATE_DESC("독서완료일 내림차순"),
    END_DATE_ASC("독서완료일 오름차순"),
    RATING("평점순")
}

@Composable
fun ReadingNoteScreen(
    viewModel: BookViewModel,
    onBookClick: (Long) -> Unit,
    onCapture: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sortOrder by rememberSaveable { mutableStateOf(NoteSortOrder.UPDATED) }

    val books = remember(uiState.shelf, sortOrder) {
        when (sortOrder) {
            NoteSortOrder.UPDATED -> uiState.shelf.sortedByDescending { it.updatedAt }
            NoteSortOrder.END_DATE_DESC -> uiState.shelf.sortedByDescending { it.endDate ?: Long.MIN_VALUE }
            NoteSortOrder.END_DATE_ASC -> uiState.shelf.sortedBy { it.endDate ?: Long.MAX_VALUE }
            NoteSortOrder.RATING -> uiState.shelf.sortedByDescending { it.rating }
        }
    }
    val quotes = remember(books) { books.flatMap { b -> parseHighlights(b.highlights).asReversed().map { b to it } } }
    val noted = remember(books) { books.filter { it.rating > 0f || it.review.isNotBlank() || it.highlights.isNotBlank() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PaperTopBar("독서노트") {
                SortMenu(NoteSortOrder.entries, sortOrder, { it.label }) { sortOrder = it }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCapture,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) { Icon(Icons.Outlined.PhotoCamera, "책 찍고 문장 담기") }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SlidingTabs(
                listOf("문장 ${quotes.size}", "책 ${noted.size}"), tab, { tab = it },
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            if (!uiState.isLoading) AnimatedContent(
                tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(240, 60)) + slideInHorizontally(tween(320)) { it / 10 * dir }) togetherWith fadeOut(tween(100))
                },
                label = "notes"
            ) { shown ->
                val empty = if (shown == 0) quotes.isEmpty() else noted.isEmpty()
                if (empty) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (shown == 0) EmptyState(ThinNoteIcon, "아직 모은 문장이 없어요", "책을 찍고 밑줄을 그으면 여기에 모여요") {
                        Button(onClick = onCapture) { Text("책 찍기") }
                    } else EmptyState(ThinNoteIcon, "아직 남긴 기록이 없어요", "책을 열어 별점이나 한줄평을 남겨 보세요")
                } else LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (shown == 0) itemsIndexed(quotes) { index, (book, quote) ->
                        QuoteCard(quote.text, Modifier.riseIn(index), onClick = { onBookClick(book.id) }) { QuoteSource(book, quote.page) }
                    } else itemsIndexed(noted, key = { _, b -> b.id }) { index, book ->
                        NoteCard(book, Modifier.animateItem().riseIn(index)) { onBookClick(book.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteCard(book: Book, modifier: Modifier, onClick: () -> Unit) {
    val dateFormat = remember { SimpleDateFormat("yyyy.MM.dd", Locale.KOREA) }
    PaperCard(modifier, onClick, padding = 16.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BookCover(book.title, book.coverImageUrl, Modifier.size(64.dp, 94.dp), corner = 4.dp, elevation = 4.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (book.rating > 0f) StarRatingDisplay(book.rating)
                if (book.review.isNotBlank()) Text(
                    book.review, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = BookSerif),
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                val count = remember(book.highlights) { parseHighlights(book.highlights).size }
                val date = if (book.status == ReadingStatus.COMPLETED && book.endDate != null)
                    "${dateFormat.format(Date(book.endDate))} 완독" else dateFormat.format(Date(book.updatedAt))
                Text(
                    listOfNotNull(date, "문장 ${count}개".takeIf { count > 0 }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
