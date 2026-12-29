package com.g1.booklog.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.data.network.GoogleBookItem
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.ThinLibraryIcon
import com.g1.booklog.ui.viewmodel.BookViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookSearchScreen(
    viewModel: BookViewModel,
    onBookSelected: () -> Unit,
    onNavigateBack: () -> Unit,
    onAddManually: () -> Unit = {}
) {
    val results by viewModel.naverResults.collectAsState()
    val isSearching by viewModel.naverSearching.collectAsState()
    val error by viewModel.naverError.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var hasSearched by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var pendingItem by remember { mutableStateOf<GoogleBookItem?>(null) }

    pendingItem?.let { item ->
        AddSheet(
            item, viewModel,
            onConfirm = { status, cover ->
                viewModel.addBookFromSearch(item, status, cover)
                viewModel.clearNaverSearch()
                pendingItem = null
                onBookSelected()
            },
            onDismiss = { pendingItem = null }
        )
    }

    fun search() {
        if (query.isBlank()) return
        focusManager.clearFocus()
        viewModel.searchNaverBooks(query)
        hasSearched = true
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!hasSearched) { delay(350); runCatching { focus.requestFocus() } } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PaperTopBar("책 추가", onBack = { viewModel.clearNaverSearch(); onNavigateBack() }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("책 제목이나 지은이") },
                trailingIcon = {
                    IconButton(onClick = ::search, enabled = query.isNotBlank() && !isSearching) { Icon(Icons.Outlined.Search, "찾기") }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).focusRequester(focus),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )
            val failed = error?.startsWith("검색 오류") == true
            when {
                isSearching -> SearchSkeleton()
                results.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    EmptyState(
                        ThinLibraryIcon,
                        when { failed -> "검색하지 못했어요"; hasSearched -> "찾는 책이 없어요"; else -> "어떤 책을 꽂을까요?" },
                        when { failed -> "인터넷 연결을 확인하고 다시 찾아 주세요"; hasSearched -> "제목을 조금 바꿔 찾거나 직접 적어 넣을 수 있어요"; else -> "제목이나 지은이로 찾아보세요" }
                    ) {
                        if (failed) Button(onClick = ::search) { Text("다시 찾기") }
                        else OutlinedButton(onClick = onAddManually) { Text("직접 적어 넣기") }
                    }
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(100.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(results) { index, item -> ResultItem(item, Modifier.riseIn(index)) { pendingItem = item } }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        TextButton(onClick = onAddManually) { Text("찾는 책이 없나요? 직접 적어 넣기") }
                    }
                }
            }
        }
    }
}

/** 책을 찾는 동안 표지 자리가 은은하게 밝아졌다 어두워진다 */
@Composable
private fun SearchSkeleton() {
    val pulse by rememberInfiniteTransition(label = "wait").animateFloat(
        0.45f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse"
    )
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(3) {
                    Box(
                        Modifier.weight(1f).aspectRatio(0.68f).graphicsLayer { alpha = pulse }
                            .clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddSheet(item: GoogleBookItem, viewModel: BookViewModel, onConfirm: (ReadingStatus, String) -> Unit, onDismiss: () -> Unit) {
    var cover by remember { mutableStateOf(item.getThumbnail()) }
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        val candidates by viewModel.coverCandidates.collectAsState()
        val searching by viewModel.coverSearching.collectAsState()
        val close = { picking = false; viewModel.clearCoverCandidates() }
        CoverPickerDialog(candidates, searching, onPick = { cover = it; close() }, onDismiss = close)
    }
    StatusSheet("어디에 꽂을까요?", onPick = { onConfirm(it, cover) }, onDismiss = onDismiss) {
        Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BookCover(item.getTitle(), cover, Modifier.size(72.dp, 106.dp))
            Column(Modifier.weight(1f)) {
                Text(item.getTitle(), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item.getAuthor(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (cover.isBlank()) TextButton(
                    onClick = { viewModel.searchCovers(item.getTitle(), item.getIsbn13()); picking = true },
                    contentPadding = PaddingValues(0.dp)
                ) { Text("표지 찾기") }
            }
        }
    }
}

@Composable
private fun ResultItem(item: GoogleBookItem, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.pressable().fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, onClick = onClick)) {
        BookCover(item.getTitle(), item.getThumbnail(), Modifier.fillMaxWidth().aspectRatio(0.68f))
        Spacer(Modifier.height(8.dp))
        Text(item.getTitle(), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            item.getAuthor(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
