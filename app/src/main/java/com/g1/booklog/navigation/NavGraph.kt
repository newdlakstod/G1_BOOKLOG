package com.g1.booklog.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.*
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.g1.booklog.ui.components.LocalScreenScope
import com.g1.booklog.ui.components.LocalSharedScope
import com.g1.booklog.ui.screens.*
import com.g1.booklog.ui.theme.*
import com.g1.booklog.ui.viewmodel.AuthState
import com.g1.booklog.ui.viewmodel.AuthViewModel
import com.g1.booklog.ui.viewmodel.BookViewModel
import com.g1.booklog.ui.viewmodel.FriendViewModel

sealed class Screen(val route: String) {
    object Home         : Screen("home")
    object Library      : Screen("library")
    object Calendar     : Screen("calendar")
    object Stats        : Screen("stats")
    object Note         : Screen("note")
    object BookSearch   : Screen("book_search")
    object Capture      : Screen("capture")
    object AddBook      : Screen("add_book")
    object Profile      : Screen("profile")
    object Friends      : Screen("friends")
    object FriendLibrary : Screen("friend_library")
    object EditBook     : Screen("edit_book/{bookId}") {
        fun createRoute(bookId: Long) = "edit_book/$bookId"
    }
    /** from은 표지가 어느 화면에서 날아오는지 가리킨다 */
    object BookDetail   : Screen("book_detail/{bookId}?from={from}") {
        fun createRoute(bookId: Long, from: String = "") = "book_detail/$bookId?from=$from"
    }
}

private class Tab(val screen: Screen, val label: String, val icon: ImageVector)

private val tabs by lazy {
    listOf(
        Tab(Screen.Home, "홈", ThinHomeIcon),
        Tab(Screen.Library, "서재", ThinLibraryIcon),
        Tab(Screen.Note, "노트", ThinNoteIcon),
        Tab(Screen.Calendar, "달력", ThinCalendarIcon),
        Tab(Screen.Stats, "통계", ThinStatsIcon)
    )
}

private val BarHeight = 68.dp

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun BookLogNavGraph(
    navController: NavHostController,
    viewModel: BookViewModel,
    authViewModel: AuthViewModel,
    friendViewModel: FriendViewModel,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeMode: (ThemeMode) -> Unit = {}
) {
    val authState by authViewModel.authState.collectAsState()
    // Surface가 글자색까지 정해 준다. 배경만 칠하면 어두운 화면에서 글자가 검게 나온다.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (authState) {
            is AuthState.Loading -> Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is AuthState.Unauthenticated -> LoginScreen(authViewModel = authViewModel, bookViewModel = viewModel)
            is AuthState.Authenticated ->
                MainContent(navController, viewModel, authViewModel, friendViewModel, themeMode, onThemeMode)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MainContent(
    nav: NavHostController,
    viewModel: BookViewModel,
    authViewModel: AuthViewModel,
    friendViewModel: FriendViewModel,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit
) {
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val atTop = route == null || tabs.any { it.screen.route == route }
    val compact = LocalConfiguration.current.screenWidthDp < 600
    val toTab: (String) -> Unit = { to ->
        nav.navigate(to) {
            popUpTo(Screen.Home.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val back: () -> Unit = { nav.popBackStack() }
    val openBook: (Long, String) -> Unit = { id, from -> nav.navigate(Screen.BookDetail.createRoute(id, from)) }

    Row(Modifier.fillMaxSize()) {
        if (!compact && atTop) SideBar(route, toTab)
        Box(Modifier.weight(1f)) {
            SharedTransitionLayout {
                CompositionLocalProvider(LocalSharedScope provides this) {
                    NavHost(
                        navController = nav,
                        startDestination = Screen.Home.route,
                        enterTransition = { if (betweenTabs()) tabEnter(tabDirection()) else pushEnter },
                        exitTransition = { if (betweenTabs()) tabExit else pushExit },
                        popEnterTransition = { if (betweenTabs()) tabEnter(tabDirection()) else popEnter },
                        popExitTransition = { if (betweenTabs()) tabExit else popExit }
                    ) {
                        fun top(screen: Screen, content: @Composable () -> Unit) = page(screen.route) {
                            val bar = if (compact) BarHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
                            Box(
                                Modifier.padding(bottom = bar)
                                    .then(if (compact) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)
                            ) { content() }
                        }

                        top(Screen.Home) {
                            HomeScreen(
                                viewModel = viewModel,
                                onBookClick = { openBook(it, "home") },
                                onQuoteClick = { openBook(it, "") },
                                onAddBook = { nav.navigate(Screen.BookSearch.route) },
                                onProfile = { nav.navigate(Screen.Profile.route) },
                                onCapture = { nav.navigate(Screen.Capture.route) }
                            )
                        }
                        top(Screen.Library) {
                            LibraryScreen(
                                viewModel = viewModel,
                                onBookClick = { openBook(it, "library") },
                                onAddBook = { nav.navigate(Screen.BookSearch.route) }
                            )
                        }
                        top(Screen.Calendar) { CalendarScreen(viewModel, onBookClick = { openBook(it, "") }) }
                        top(Screen.Stats) { StatsScreen(viewModel, onBookClick = { openBook(it, "") }) }
                        top(Screen.Note) {
                            ReadingNoteScreen(
                                viewModel = viewModel,
                                onCapture = { nav.navigate(Screen.Capture.route) },
                                onBookClick = { openBook(it, "") }
                            )
                        }

                        page(Screen.Capture.route) {
                            val uiState by viewModel.uiState.collectAsState()
                            UnderlineCaptureScreen(
                                books = remember(uiState.shelf) { uiState.shelf.map { it.toShelfBook() } },
                                onCollect = { id, sentences -> viewModel.appendHighlights(id, sentences) },
                                onClose = { nav.popBackStack(Screen.Capture.route, inclusive = true) }
                            )
                        }
                        page(Screen.BookSearch.route) {
                            BookSearchScreen(
                                viewModel = viewModel,
                                onBookSelected = back,
                                onNavigateBack = back,
                                onAddManually = { nav.navigate(Screen.AddBook.route) }
                            )
                        }
                        page(Screen.AddBook.route) {
                            AddBookScreen(
                                viewModel = viewModel,
                                onNavigateBack = back,
                                // 검색에서 넘어왔으므로 저장하면 검색 화면까지 닫는다
                                onSaved = { nav.popBackStack(Screen.BookSearch.route, inclusive = true) }
                            )
                        }
                        page(Screen.Profile.route) {
                            ProfileScreen(
                                authViewModel = authViewModel,
                                bookViewModel = viewModel,
                                friendViewModel = friendViewModel,
                                themeMode = themeMode,
                                onThemeMode = onThemeMode,
                                onNavigateBack = back,
                                onFriendClick = { friend ->
                                    friendViewModel.selectFriend(friend)
                                    nav.navigate(Screen.FriendLibrary.route)
                                }
                            )
                        }
                        page(Screen.Friends.route) {
                            FriendScreen(
                                friendViewModel = friendViewModel,
                                onFriendClick = { friend ->
                                    friendViewModel.selectFriend(friend)
                                    nav.navigate(Screen.FriendLibrary.route)
                                },
                                onNavigateBack = back
                            )
                        }
                        page(Screen.FriendLibrary.route) { FriendLibraryScreen(friendViewModel, viewModel, back) }

                        val bookArg = listOf(navArgument("bookId") { type = NavType.LongType })
                        page(Screen.EditBook.route, bookArg) { entry ->
                            EditBookScreen(entry.arguments!!.getLong("bookId"), viewModel, back)
                        }
                        page(
                            Screen.BookDetail.route,
                            bookArg + navArgument("from") { type = NavType.StringType; defaultValue = "" }
                        ) { entry ->
                            BookDetailScreen(
                                bookId = entry.arguments!!.getLong("bookId"),
                                from = entry.arguments?.getString("from").orEmpty(),
                                viewModel = viewModel,
                                onNavigateBack = back,
                                onEditBook = { nav.navigate(Screen.EditBook.createRoute(it)) }
                            )
                        }
                    }
                }
            }
            if (compact) androidx.compose.animation.AnimatedVisibility(
                visible = atTop,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(260)) { it } + fadeIn(tween(260)),
                exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(200))
            ) { BottomBar(route, toTab) }
        }
    }
}

private fun NavGraphBuilder.page(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit
) = composable(route, arguments) { entry ->
    CompositionLocalProvider(LocalScreenScope provides this) { content(entry) }
}

// ── 화면 전환 ─────────────────────────────────────────────────────────────

private typealias Move = AnimatedContentTransitionScope<NavBackStackEntry>

private fun NavBackStackEntry.tabIndex() = tabs.indexOfFirst { it.screen.route == destination.route }
private fun Move.betweenTabs() = initialState.tabIndex() >= 0 && targetState.tabIndex() >= 0
private fun Move.tabDirection() = if (targetState.tabIndex() >= initialState.tabIndex()) 1 else -1

private fun tabEnter(direction: Int) =
    fadeIn(tween(240, 60)) + slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it / 14 * direction }
private val tabExit = fadeOut(tween(90))

private val pushEnter = fadeIn(tween(280)) + slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it / 16 }
private val pushExit = fadeOut(tween(220))
private val popEnter = fadeIn(tween(280))
private val popExit = fadeOut(tween(200)) + slideOutVertically(tween(280, easing = FastOutSlowInEasing)) { it / 16 }

// ── 하단 메뉴 ─────────────────────────────────────────────────────────────

@Composable
private fun BottomBar(route: String?, onNavigate: (String) -> Unit) {
    // 상세로 넘어가며 사라지는 동안에는 마지막 칸을 그대로 둔다
    var current by remember { mutableIntStateOf(0) }
    val found = tabs.indexOfFirst { it.screen.route == route }
    if (found >= 0) current = found
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        BoxWithConstraints(Modifier.navigationBarsPadding().fillMaxWidth().height(BarHeight - 1.dp)) {
            val cell = maxWidth / tabs.size
            val x by animateDpAsState(cell * current, spring(dampingRatio = 0.75f, stiffness = 380f), label = "tab")
            Box(
                Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(cell).padding(top = 8.dp),
                contentAlignment = Alignment.TopCenter
            ) { Box(Modifier.size(56.dp, 30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer)) }
            Row(Modifier.fillMaxSize().selectableGroup()) {
                tabs.forEachIndexed { index, tab ->
                    val color by animateColorAsState(
                        if (index == current) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "tabInk"
                    )
                    Column(
                        Modifier.weight(1f).fillMaxHeight().selectable(
                            selected = index == current,
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onNavigate(tab.screen.route) }.padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(tab.icon, null, Modifier.size(22.dp), tint = color)
                        Spacer(Modifier.height(6.dp))
                        Text(tab.label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SideBar(route: String?, onNavigate: (String) -> Unit) {
    NavigationRail(containerColor = MaterialTheme.colorScheme.background) {
        Spacer(Modifier.weight(1f))
        tabs.forEach { tab ->
            NavigationRailItem(
                selected = tab.screen.route == route,
                onClick = { onNavigate(tab.screen.route) },
                icon = { Icon(tab.icon, null) },
                label = { Text(tab.label) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
        Spacer(Modifier.weight(1f))
    }
}
