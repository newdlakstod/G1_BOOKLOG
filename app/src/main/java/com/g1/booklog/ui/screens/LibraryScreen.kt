package com.g1.booklog.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.ThinLibraryIcon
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
    val tabs = listOf("전체") + ReadingStatus.entries.map { it.label }

    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()

    var sortOrder by rememberSaveable { mutableStateOf(SortOrder.ADDED) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showStatusPicker by remember { mutableStateOf(false) }
    var pendingTabChange by remember { mutableStateOf<Int?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Pager for swipe-to-change-tab
    val pagerState = rememberPagerState(initialPage = selectedTab, pageCount = { tabs.size })

    LaunchedEffect(selectedTab) {
        if (pagerState.currentPage != selectedTab) pagerState.animateScrollToPage(selectedTab)
    }
    LaunchedEffect(pagerState.settledPage) {
        if (selectedTab != pagerState.settledPage) {
            if (isSelectionMode) {
                pendingTabChange = pagerState.settledPage
                pagerState.scrollToPage(selectedTab)
            } else {
                selectedTab = pagerState.settledPage
            }
        }
    }

    // Mutable list for drag reorder
    val booksList = remember(uiState.shelf) { uiState.shelf.toMutableStateList() }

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

    // Filtered + sorted books for normal pager view
    fun booksForPage(page: Int): List<Book> {
        val filtered = when (page) {
            1 -> uiState.shelf.filter { it.status == ReadingStatus.WANT_TO_READ }
            2 -> uiState.shelf.filter { it.status == ReadingStatus.READING }
            3 -> uiState.shelf.filter { it.status == ReadingStatus.COMPLETED }
            else -> uiState.shelf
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

    if (showDeleteConfirm) ConfirmDialog(
        "${selectedIds.size}권을 지울까요?", "모은 문장과 메모도 함께 지워지고, 되돌릴 수 없어요.", "지우기",
        onConfirm = {
            val count = selectedIds.size
            uiState.shelf.filter { it.id in selectedIds }.forEach { viewModel.deleteBook(it) }
            selectedIds = emptySet()
            showDeleteConfirm = false
            scope.launch { snackbarHostState.showSnackbar("${count}권을 지웠어요") }
        },
        onDismiss = { showDeleteConfirm = false }
    )

    pendingTabChange?.let { targetTab ->
        AlertDialog(
            onDismissRequest = { pendingTabChange = null },
            text = { Text("탭을 이동하면 선택이 해제됩니다.") },
            confirmButton = {
                TextButton(onClick = {
                    selectedIds = emptySet()
                    selectedTab = targetTab
                    scope.launch { pagerState.scrollToPage(targetTab) }
                    pendingTabChange = null
                }) { Text("이동") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTabChange = null }) { Text("취소") }
            }
        )
    }

    if (showStatusPicker) StatusSheet(
        title = "${selectedIds.size}권을 어디에 꽂을까요?",
        onPick = { status ->
            val count = selectedIds.size
            viewModel.updateStatus(uiState.shelf.filter { it.id in selectedIds }, status)
            selectedIds = emptySet()
            showStatusPicker = false
            scope.launch { snackbarHostState.showSnackbar("${count}권을 '${status.label}'로 옮겼어요") }
        },
        onDismiss = { showStatusPicker = false }
    )

    Scaffold(
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    title = { Text("${selectedIds.size}권 선택됨") },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    actions = {
                        TextButton(onClick = { selectedIds = emptySet() }) {
                            Text("취소", color = MaterialTheme.colorScheme.onPrimaryContainer)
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
                            Icon(Icons.Default.Close, "검색 닫기")
                        }
                    },
                    actions = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, "입력 지우기", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
            } else {
                PaperTopBar("서재") {
                    IconButton(onClick = { isSearchActive = true }) { Icon(Icons.Outlined.Search, "검색") }
                    SortMenu(SortOrder.entries, sortOrder, { it.label }) { sortOrder = it }
                }
            }
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = onAddBook,
                                        containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, "책 추가")
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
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
            SlidingTabs(
                tabs, selectedTab, { if (isSelectionMode && it != selectedTab) pendingTabChange = it else selectedTab = it },
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )

            if (isSelectionMode) {
                // Edit mode: grid with drag handles
                if (editModeList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(ThinLibraryIcon, "아직 꽂힌 책이 없어요")
                    }
                } else {
                    LazyVerticalGrid(
                        state = lazyGridState,
                        columns = GridCells.Adaptive(100.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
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
                                            .size(32.dp)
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
                                            Icons.Default.DragHandle, "끌어서 순서 바꾸기",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        item(span = { GridItemSpan(maxCurrentLineSpan) }) { Spacer(Modifier.height(72.dp)) }
                    }
                }
            } else {
                // Normal mode: HorizontalPager with grid per tab
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val pageBooks = booksForPage(page)
                    if (pageBooks.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (uiState.isLoading) Unit
                            else if (searchQuery.isNotBlank()) EmptyState(Icons.Outlined.Search, "찾는 책이 없어요", "'$searchQuery'와 맞는 책이 서재에 없어요")
                            else EmptyState(ThinLibraryIcon, "아직 꽂힌 책이 없어요") {
                                OutlinedButton(onClick = onAddBook) { Text("책 추가하기") }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(100.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(pageBooks, key = { _, it -> it.id }) { index, book ->
                                BookGridItem(
                                    modifier = Modifier.animateItem().riseIn(index),
                                    // 넘기는 중에는 같은 책이 두 쪽에 있을 수 있어, 멈춘 쪽의 표지만 이어 준다
                                    sharedKey = "cover-library-${book.id}".takeIf { page == pagerState.settledPage },
                                    book = book,
                                    showStatus = page == 0,
                                    isSelected = false,
                                    onClick = { onBookClick(book.id) },
                                    onLongClick = { selectedIds = setOf(book.id) }
                                )
                            }
                            item(span = { GridItemSpan(maxCurrentLineSpan) }) { Spacer(Modifier.height(72.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookGridItem(
    book: Book,
    showStatus: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    sharedKey: String? = null
) {
    val inset by animateDpAsState(if (isSelected) 8.dp else 0.dp, label = "pick")
    // 눌림은 크기로 보여 준다. 모서리를 자르면 표지 그림자까지 잘린다.
    Column(
        modifier.pressable().fillMaxWidth().combinedClickable(
            remember { MutableInteractionSource() }, null, onClick = onClick, onLongClick = onLongClick
        )
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.68f)) {
            BookCover(book.title, book.coverImageUrl, Modifier.sharedCover(sharedKey).fillMaxSize().padding(inset))
            // 모서리는 순서를 바꾸는 손잡이 자리라, 표시는 가운데에 둔다
            androidx.compose.animation.AnimatedVisibility(
                isSelected, Modifier.align(Alignment.Center), enter = scaleIn(initialScale = 0.5f) + fadeIn(), exit = scaleOut() + fadeOut()
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Check, "고름", tint = MaterialTheme.colorScheme.onPrimary) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(book.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (showStatus) StatusPill(book.status, Modifier.padding(top = 4.dp))
    }
}
