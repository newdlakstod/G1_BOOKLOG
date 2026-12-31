package com.g1.booklog.ui.screens

import com.g1.booklog.ui.theme.icon
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.saveable.rememberSaveable
import com.g1.booklog.ui.components.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.g1.booklog.ui.theme.BookIcons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.data.model.withStatus
import com.g1.booklog.ui.viewmodel.BookViewModel

enum class SortOrder(val label: String) {
    ADDED("추가순"),
    TITLE("책제목 가나다순"),
    RATING("별점순"),
    DATE_COMPLETE_ASC("독서완료일 오름차순"),
    DATE_COMPLETE_DESC("독서완료일 내림차순")
}

private fun List<Book>.applySortOrder(order: SortOrder): List<Book> = when (order) {
    SortOrder.ADDED -> this
    SortOrder.TITLE -> sortedBy { it.title }
    SortOrder.RATING -> sortedByDescending { it.rating }
    SortOrder.DATE_COMPLETE_ASC -> sortedBy { it.endDate ?: Long.MAX_VALUE }
    SortOrder.DATE_COMPLETE_DESC -> sortedByDescending { it.endDate ?: Long.MIN_VALUE }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    viewModel: BookViewModel,
    onBookClick: (Long) -> Unit,
    onAddBook: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val tabs = remember { listOf(PillTab("전체")) + ReadingStatus.entries.map { it.tab() } }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()

    var sortOrder by rememberSaveable { mutableStateOf(SortOrder.ADDED) }
    var showSortMenu by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showStatusPicker by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val gridState = rememberLazyGridState()
    val entrance = rememberEntrance()
    // 옆으로 밀면 탭이 바뀐다. 미는 동안 목록이 손가락을 조금 따라온다
    val pull = remember { Animatable(0f) }
    fun selectTab(tab: Int) {
        if (tab == selectedTab || tab !in tabs.indices) return
        entrance.restart()
        selectedTab = tab
        scope.launch { gridState.scrollToItem(0) }
    }

    // Mutable list for drag reorder
    val booksList = remember(uiState.allBooks) { uiState.allBooks.toMutableStateList() }

    // Grid drag state (edit mode only)
    val lazyGridState = rememberLazyGridState()
    val gridDragDropState = rememberGridDragDropState(lazyGridState)

    gridDragDropState.onSwap = { fromIdx, toIdx ->
        if (selectedTab == 0) {
            booksList.add(toIdx, booksList.removeAt(fromIdx))
        } else {
            val filteredGlobalIndices = booksList.indices.filter { i ->
                when (selectedTab) {
                    1 -> booksList[i].status == ReadingStatus.WANT_TO_READ
                    2 -> booksList[i].status == ReadingStatus.READING
                    3 -> booksList[i].status == ReadingStatus.COMPLETED
                    else -> true
                }
            }
            val fromGlobal = filteredGlobalIndices.getOrNull(fromIdx)
            val toGlobal = filteredGlobalIndices.getOrNull(toIdx)
            if (fromGlobal != null && toGlobal != null && fromGlobal != toGlobal) {
                booksList.add(toGlobal, booksList.removeAt(fromGlobal))
            }
        }
    }

    fun matchesSearch(book: Book, query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase()
        return book.title.lowercase().contains(q) ||
                book.author.lowercase().contains(q) ||
                book.publisher.lowercase().contains(q)
    }

    // 지금 탭에 보일 책
    fun booksForPage(page: Int): List<Book> {
        val filtered = when (page) {
            1 -> uiState.allBooks.filter { it.status == ReadingStatus.WANT_TO_READ }
            2 -> uiState.allBooks.filter { it.status == ReadingStatus.READING }
            3 -> uiState.allBooks.filter { it.status == ReadingStatus.COMPLETED }
            else -> uiState.allBooks
        }
        return filtered.filter { matchesSearch(it, searchQuery) }.applySortOrder(sortOrder)
    }

    // Filtered books from mutable list for edit mode grid
    val editModeList: List<Book> = when (selectedTab) {
        1 -> booksList.filter { it.status == ReadingStatus.WANT_TO_READ }
        2 -> booksList.filter { it.status == ReadingStatus.READING }
        3 -> booksList.filter { it.status == ReadingStatus.COMPLETED }
        else -> booksList
    }

    BackHandler(enabled = isSelectionMode) { selectedIds = emptySet() }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("선택 삭제") },
            text = { Text("선택한 ${selectedIds.size}권을 삭제하시겠습니까?") },
            confirmButton = {
                TextButton(onClick = {
                    val count = selectedIds.size
                    uiState.allBooks.filter { it.id in selectedIds }.forEach { viewModel.deleteBook(it) }
                    selectedIds = emptySet()
                    showDeleteConfirm = false
                    scope.launch { snackbarHostState.showSnackbar("${count}권이 삭제됐습니다") }
                }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("취소") }
            }
        )
    }

    if (showStatusPicker) {
        AlertDialog(
            onDismissRequest = { showStatusPicker = false },
            title = { Text("독서 상태 변경") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReadingStatus.entries.forEach { status ->
                        TextButton(
                            onClick = {
                                val count = selectedIds.size
                                uiState.allBooks.filter { it.id in selectedIds }.forEach {
                                    viewModel.updateBook(it.withStatus(status))
                                }
                                selectedIds = emptySet()
                                showStatusPicker = false
                                scope.launch { snackbarHostState.showSnackbar("${count}권의 상태가 변경됐습니다") }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(status.icon, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(status.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showStatusPicker = false }) { Text("취소") }
            }
        )
    }

    Scaffold(
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    title = { Text("${selectedIds.size}권 선택됨") },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    actions = {
                        TextButton(onClick = { selectedIds = emptySet() }) {
                            Text("취소", color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                )
            } else if (isSearchActive) {
                TopAppBar(
                    title = {
                        TextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("제목, 작가, 출판사 검색") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            isSearchActive = false
                            searchQuery = ""
                            focusManager.clearFocus()
                        }) {
                            Icon(BookIcons.Close, "검색 닫기")
                        }
                    },
                    actions = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(BookIcons.Close, "입력 지우기", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
            } else {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            "서재",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        IconButton(onClick = { isSearchActive = true }) {
                            Icon(BookIcons.Search, "검색", tint = MaterialTheme.colorScheme.primary)
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(BookIcons.Sort, "정렬", tint = MaterialTheme.colorScheme.primary)
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                SortOrder.values().forEach { order ->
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
                                            scope.launch { gridState.scrollToItem(0) }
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
            }
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = onAddBook,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(BookIcons.Add, "책 추가")
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Surface(tonalElevation = 8.dp, shadowElevation = 8.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showStatusPicker = true },
                            modifier = Modifier.weight(1f)
                        ) { Text("상태 변경") }
                        Button(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) { Text("삭제") }
                    }
                }
            }
        },
        snackbarHost = { BookLogSnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            PillTabs(tabs, selectedTab, ::selectTab, Modifier.padding(horizontal = 14.dp, vertical = 4.dp))

            if (isSelectionMode) {
                // Edit mode: grid with drag handles
                if (editModeList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "등록된 책이 없습니다",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        state = lazyGridState,
                        columns = GridCells.Adaptive(100.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(editModeList, key = { _, book -> book.id }) { index, book ->
                            val isDragging = gridDragDropState.draggingItemIndex == index
                            val isSelected = book.id in selectedIds
                            val currentIndex by rememberUpdatedState(index)

                            Box(
                                modifier = if (isDragging) {
                                    Modifier.zIndex(1f).graphicsLayer {
                                        translationX = gridDragDropState.draggingItemOffset.x
                                        translationY = gridDragDropState.draggingItemOffset.y
                                        scaleX = 1.06f
                                        scaleY = 1.06f
                                        shadowElevation = 16f
                                    }
                                } else Modifier
                            ) {
                                BookGridItem(
                                    book = book,
                                    showStatus = selectedTab == 0,
                                    isSelected = isSelected,
                                    onClick = {
                                        selectedIds = if (isSelected) selectedIds - book.id
                                        else selectedIds + book.id
                                    },
                                    onLongClick = {
                                        selectedIds = if (isSelected) selectedIds - book.id
                                        else selectedIds + book.id
                                    }
                                )
                                // Drag handle — visible only in edit mode
                                if (sortOrder == SortOrder.ADDED) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(3.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.38f))
                                            .pointerInput(Unit) {
                                                detectDragGestures(
                                                    onDragStart = { gridDragDropState.startDrag(currentIndex) },
                                                    onDrag = { change, offset ->
                                                        change.consume()
                                                        gridDragDropState.onDrag(offset)
                                                    },
                                                    onDragEnd = {
                                                        viewModel.updateBooksOrder(booksList.toList())
                                                        gridDragDropState.endDrag()
                                                    },
                                                    onDragCancel = { gridDragDropState.endDrag() }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            BookIcons.Drag, null,
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                        item(span = { GridItemSpan(maxCurrentLineSpan) }) { Spacer(Modifier.height(72.dp)) }
                    }
                }
            } else {
                // 책마다 자리를 기억해, 탭이나 정렬을 바꾸면 남은 책이 새 자리로 미끄러진다
                val pageBooks = booksForPage(selectedTab)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(selectedTab) {
                            var moved = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { moved = 0f },
                                onDragCancel = { scope.launch { pull.animateTo(0f) } },
                                onDragEnd = {
                                    scope.launch { pull.animateTo(0f) }
                                    if (moved < -56.dp.toPx()) selectTab(selectedTab + 1)
                                    else if (moved > 56.dp.toPx()) selectTab(selectedTab - 1)
                                }
                            ) { change, amount ->
                                change.consume()
                                moved += amount
                                scope.launch { pull.snapTo(moved * 0.3f) }
                            }
                        }
                        .graphicsLayer { translationX = pull.value },
                    contentAlignment = Alignment.Center
                ) {
                    if (pageBooks.isEmpty()) {
                        Text(
                            if (searchQuery.isNotBlank()) "\"$searchQuery\" 검색 결과가 없습니다"
                            else "등록된 책이 없습니다",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(100.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(pageBooks, key = { _, book -> book.id }) { index, book ->
                                Box(Modifier.animateItemPlacement(spring(dampingRatio = 0.8f, stiffness = 300f)).riseIn(entrance, index)) {
                                    BookGridItem(
                                        book = book,
                                        showStatus = selectedTab == 0,
                                        isSelected = false,
                                        onClick = { onBookClick(book.id) },
                                        onLongClick = { selectedIds = setOf(book.id) }
                                    )
                                }
                            }
                            item(span = { GridItemSpan(maxCurrentLineSpan) }) { Spacer(Modifier.height(72.dp)) }
                        }
                    }
                }
            }
        }
    }
}
