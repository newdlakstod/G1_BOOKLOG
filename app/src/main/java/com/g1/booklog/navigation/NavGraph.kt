package com.g1.booklog.navigation

import com.g1.booklog.data.model.OWN_SENTENCES
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.BookIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.g1.booklog.ui.screens.*
import com.g1.booklog.ui.viewmodel.AuthState
import com.g1.booklog.ui.viewmodel.AuthViewModel
import com.g1.booklog.ui.viewmodel.BookViewModel
import com.g1.booklog.ui.viewmodel.FriendViewModel

private const val NO_BOOK = -1L

/** 위젯에서 들어온 책 찍기 요청. 책을 찾지 못했으면 [bookId]가 null */
class CaptureRequest(val bookId: Long?)

sealed class Screen(val route: String) {
    object Home         : Screen("home")
    object Library      : Screen("library")
    object Calendar     : Screen("calendar")
    object Stats        : Screen("stats")
    object Note         : Screen("note")
    object BookSearch   : Screen("book_search")
    object Capture      : Screen("capture?book={book}") {
        /** 책을 정하지 않으면 [NO_BOOK] */
        fun createRoute(bookId: Long? = null) = "capture?book=${bookId ?: NO_BOOK}"
    }
    object Sentences    : Screen("sentences")
    object AddBook      : Screen("add_book")
    object Profile      : Screen("profile")
    object Friends      : Screen("friends")
    object FriendLibrary : Screen("friend_library")
    object EditBook     : Screen("edit_book/{bookId}") {
        fun createRoute(bookId: Long) = "edit_book/$bookId"
    }
    object BookDetail   : Screen("book_detail/{bookId}") {
        fun createRoute(bookId: Long) = "book_detail/$bookId"
    }
}

private val topLevelRoutes = setOf(
    Screen.Home.route,
    Screen.Library.route,
    Screen.Calendar.route,
    Screen.Stats.route,
    Screen.Note.route
)

@Composable
fun BookLogNavGraph(
    navController: NavHostController,
    viewModel: BookViewModel,
    authViewModel: AuthViewModel,
    friendViewModel: FriendViewModel,
    darkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {},
    /** 위젯에서 들어와 책 찍기 화면을 바로 열어야 한다 */
    captureRequest: CaptureRequest? = null,
    onCaptureOpened: () -> Unit = {}
) {
    val authState by authViewModel.authState.collectAsState()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    when (authState) {
        is AuthState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        is AuthState.Unauthenticated -> {
            LoginScreen(authViewModel = authViewModel, bookViewModel = viewModel)
        }
        is AuthState.Authenticated -> {
            val isCompact = LocalConfiguration.current.screenWidthDp < 600
            val navigate: (String) -> Unit = { route ->
                navController.navigate(route) {
                    popUpTo(Screen.Home.route) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            // 촬영 화면은 상태 표시줄 뒤까지 어둡게 채운다
            var capturingInDetail by remember { mutableStateOf(false) }
            var captureSwitch by remember { mutableStateOf<Long?>(null) }
            val fullScreen = capturingInDetail || currentRoute == Screen.Capture.route
            // 누른 표지가 책 상세의 표지 자리로 날아간다
            val flight = remember { CoverFlight() }
            val openBook: (Long) -> Unit = {
                flight.depart(it)
                navController.navigate(Screen.BookDetail.createRoute(it))
            }
            CompositionLocalProvider(LocalCoverFlight provides flight) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (!isCompact && currentRoute in topLevelRoutes) {
                    NavigationRailBar(currentRoute = currentRoute, onNavigate = navigate)
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        if (isCompact && currentRoute in topLevelRoutes) {
                            BottomNavBar(currentRoute = currentRoute, onNavigate = navigate)
                        }
                    }
                ) { innerPadding ->
                Box(
                    // 이미 넣은 시스템 바 여백을 안쪽 화면이 또 넣지 않도록 소비 처리한다
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (fullScreen) Modifier
                            else Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
                        )
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Screen.Home.route,
                        enterTransition = { fadeIn(tween(220)) },
                        exitTransition = { fadeOut(tween(180)) }
                    ) {
                        composable(Screen.Home.route) {
                            HomeScreen(
                                viewModel = viewModel,
                                onBookClick = openBook,
                                onAddBook   = { navController.navigate(Screen.BookSearch.route) },
                                darkTheme   = darkTheme,
                                onToggleTheme = onToggleTheme,
                                onProfile   = { navController.navigate(Screen.Profile.route) },
                                onCapture   = { navController.navigate(Screen.Capture.createRoute()) }
                            )
                        }

                        composable(Screen.Library.route) {
                            LibraryScreen(
                                viewModel = viewModel,
                                onBookClick = openBook,
                                onAddBook   = { navController.navigate(Screen.BookSearch.route) }
                            )
                        }

                        composable(Screen.Calendar.route) {
                            CalendarScreen(viewModel = viewModel)
                        }

                        composable(Screen.Stats.route) {
                            StatsScreen(
                                viewModel = viewModel,
                                onBookClick = openBook
                            )
                        }

                        composable(Screen.Note.route) {
                            ReadingNoteScreen(
                                viewModel = viewModel,
                                onCapture = { navController.navigate(Screen.Capture.createRoute()) },
                                onBookClick = openBook,
                                onSentences = { navController.navigate(Screen.Sentences.route) },
                                onCaptureSentence = { navController.navigate(Screen.Capture.createRoute(OWN_SENTENCES)) }
                            )
                        }

                        composable(Screen.Sentences.route) {
                            SentencesScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onCapture = { navController.navigate(Screen.Capture.createRoute(OWN_SENTENCES)) }
                            )
                        }

                        composable(
                            route = Screen.Capture.route,
                            arguments = listOf(navArgument("book") { type = NavType.LongType; defaultValue = NO_BOOK })
                        ) { entry ->
                            val uiState by viewModel.uiState.collectAsState()
                            UnderlineCaptureScreen(
                                books = remember(uiState.allBooks) { uiState.allBooks.map { it.toShelfBook() } + ownSentences },
                                startBookId = entry.arguments?.getLong("book")?.takeIf { it != NO_BOOK },
                                switchTo = captureSwitch,
                                onSwitched = { captureSwitch = null },
                                onCollect = { id, sentences -> viewModel.appendHighlights(id, sentences) },
                                onClose = { navController.popBackStack(Screen.Capture.route, inclusive = true) }
                            )
                        }

                        composable(Screen.BookSearch.route) {
                            BookSearchScreen(
                                viewModel = viewModel,
                                onBookSelected = { navController.popBackStack() },
                                onNavigateBack = { navController.popBackStack() },
                                onAddManually  = { navController.navigate(Screen.AddBook.route) }
                            )
                        }

                        composable(Screen.AddBook.route) {
                            AddBookScreen(
                                viewModel = viewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(Screen.Profile.route) {
                            ProfileScreen(
                                authViewModel  = authViewModel,
                                bookViewModel  = viewModel,
                                friendViewModel = friendViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onFriendClick  = { friend ->
                                    friendViewModel.selectFriend(friend)
                                    navController.navigate(Screen.FriendLibrary.route)
                                }
                            )
                        }

                        composable(Screen.Friends.route) {
                            FriendScreen(
                                friendViewModel = friendViewModel,
                                onFriendClick   = { friend ->
                                    friendViewModel.selectFriend(friend)
                                    navController.navigate(Screen.FriendLibrary.route)
                                },
                                onNavigateBack  = { navController.popBackStack() }
                            )
                        }

                        composable(Screen.FriendLibrary.route) {
                            FriendLibraryScreen(
                                friendViewModel = friendViewModel,
                                bookViewModel   = viewModel,
                                onNavigateBack  = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = Screen.EditBook.route,
                            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
                        ) { backStackEntry ->
                            val bookId = backStackEntry.arguments?.getLong("bookId") ?: return@composable
                            EditBookScreen(
                                bookId = bookId,
                                viewModel = viewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = Screen.BookDetail.route,
                            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
                        ) { backStackEntry ->
                            val bookId = backStackEntry.arguments?.getLong("bookId") ?: return@composable
                            val close = {
                                flight.depart(bookId)
                                navController.popBackStack()
                                Unit
                            }
                            // 화면 안에서 먼저 처리할 일이 있으면 그쪽의 뒤로 가기가 우선한다
                            BackHandler(onBack = close)
                            BookDetailScreen(
                                bookId = bookId,
                                viewModel = viewModel,
                                onNavigateBack = close,
                                onCapturing = { capturingInDetail = it },
                                onEditBook = { navController.navigate(Screen.EditBook.createRoute(it)) }
                            )
                        }
                    }
                }
            }
            }
            CoverFlightLayer(flight)
            LaunchedEffect(captureRequest) {
                val book = (captureRequest ?: return@LaunchedEffect).bookId
                val now = navController.currentBackStackEntry
                when {
                    now?.destination?.route == Screen.Capture.route -> captureSwitch = book
                    // 책 상세에서 같은 책을 찍는 중이면 그은 문장을 잃지 않게 그대로 둔다
                    capturingInDetail && (book == null || book == now?.arguments?.getLong("bookId")) -> {}
                    else -> navController.navigate(Screen.Capture.createRoute(book))
                }
                onCaptureOpened()
            }
            }
        }
    }
}

/** 고른 탭은 안쪽이 옅게 채워지고 살짝 커진다 */
@Composable
private fun NavIcon(off: ImageVector, on: ImageVector, selected: Boolean) {
    val scale by animateFloatAsState(if (selected) 1.1f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "navIcon")
    Icon(if (selected) on else off, null, Modifier.scale(scale))
}

@Composable
private fun BottomNavBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.primary
    ) {
        val itemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer
        )
        NavigationBarItem(
            selected = currentRoute == Screen.Home.route,
            onClick = { onNavigate(Screen.Home.route) },
            icon = { NavIcon(BookIcons.Home, BookIcons.HomeOn, currentRoute == Screen.Home.route) },
            colors = itemColors
        )
        NavigationBarItem(
            selected = currentRoute == Screen.Library.route,
            onClick = { onNavigate(Screen.Library.route) },
            icon = { NavIcon(BookIcons.Library, BookIcons.LibraryOn, currentRoute == Screen.Library.route) },
            colors = itemColors
        )
        NavigationBarItem(
            selected = currentRoute == Screen.Calendar.route,
            onClick = { onNavigate(Screen.Calendar.route) },
            icon = { NavIcon(BookIcons.Calendar, BookIcons.CalendarOn, currentRoute == Screen.Calendar.route) },
            colors = itemColors
        )
        NavigationBarItem(
            selected = currentRoute == Screen.Stats.route,
            onClick = { onNavigate(Screen.Stats.route) },
            icon = { NavIcon(BookIcons.Stats, BookIcons.StatsOn, currentRoute == Screen.Stats.route) },
            colors = itemColors
        )
        NavigationBarItem(
            selected = currentRoute == Screen.Note.route,
            onClick = { onNavigate(Screen.Note.route) },
            icon = { NavIcon(BookIcons.Note, BookIcons.NoteOn, currentRoute == Screen.Note.route) },
            colors = itemColors
        )
    }
}

@Composable
private fun NavigationRailBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.primary
    ) {
        val itemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer
        )
        Spacer(Modifier.weight(1f))
        NavigationRailItem(
            selected = currentRoute == Screen.Home.route,
            onClick = { onNavigate(Screen.Home.route) },
            icon = { NavIcon(BookIcons.Home, BookIcons.HomeOn, currentRoute == Screen.Home.route) },
            colors = itemColors
        )
        NavigationRailItem(
            selected = currentRoute == Screen.Library.route,
            onClick = { onNavigate(Screen.Library.route) },
            icon = { NavIcon(BookIcons.Library, BookIcons.LibraryOn, currentRoute == Screen.Library.route) },
            colors = itemColors
        )
        NavigationRailItem(
            selected = currentRoute == Screen.Calendar.route,
            onClick = { onNavigate(Screen.Calendar.route) },
            icon = { NavIcon(BookIcons.Calendar, BookIcons.CalendarOn, currentRoute == Screen.Calendar.route) },
            colors = itemColors
        )
        NavigationRailItem(
            selected = currentRoute == Screen.Stats.route,
            onClick = { onNavigate(Screen.Stats.route) },
            icon = { NavIcon(BookIcons.Stats, BookIcons.StatsOn, currentRoute == Screen.Stats.route) },
            colors = itemColors
        )
        NavigationRailItem(
            selected = currentRoute == Screen.Note.route,
            onClick = { onNavigate(Screen.Note.route) },
            icon = { NavIcon(BookIcons.Note, BookIcons.NoteOn, currentRoute == Screen.Note.route) },
            colors = itemColors
        )
        Spacer(Modifier.weight(1f))
    }
}
