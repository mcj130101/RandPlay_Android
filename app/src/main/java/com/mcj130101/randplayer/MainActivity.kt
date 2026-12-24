package com.mcj130101.randplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.mcj130101.randplayer.ui.components.StreamingNotificationDialog
import com.mcj130101.randplayer.playback.AccessRequest
import com.mcj130101.randplayer.playback.PlaybackSource
import com.mcj130101.randplayer.ui.access.SourceAccessSheet
import com.mcj130101.randplayer.ui.components.LocalSnackbar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.Manifest
import androidx.annotation.StringRes
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.navArgument
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mcj130101.randplayer.domain.model.AppSettings
import com.mcj130101.randplayer.domain.model.AppTheme
import com.mcj130101.randplayer.playback.PlaybackManager
import com.mcj130101.randplayer.playback.PlayerLauncher
import com.mcj130101.randplayer.player.MiniPlayer
import com.mcj130101.randplayer.player.PlaybackService
import com.mcj130101.randplayer.player.PlayerActivity
import com.mcj130101.randplayer.player.PlayerHolder
import com.mcj130101.randplayer.ui.components.playErrorMessage
import com.mcj130101.randplayer.ui.stats.StatsScreen
import com.mcj130101.randplayer.ui.explorer.ExplorerScreen
import com.mcj130101.randplayer.ui.explorer.ExplorerViewModel
import com.mcj130101.randplayer.ui.history.HistoryScreen
import com.mcj130101.randplayer.ui.history.HistoryViewModel
import com.mcj130101.randplayer.ui.home.HomeScreen
import com.mcj130101.randplayer.ui.home.HomeViewModel
import com.mcj130101.randplayer.ui.liked.LikedScreen
import com.mcj130101.randplayer.ui.liked.LikedViewModel
import com.mcj130101.randplayer.ui.settings.SettingsScreen
import com.mcj130101.randplayer.ui.settings.SettingsViewModel
import com.mcj130101.randplayer.ui.sources.SourcesScreen
import com.mcj130101.randplayer.ui.sources.SourcesViewModel
import com.mcj130101.randplayer.ui.theme.RandPlayerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playbackManager: PlaybackManager

    @Inject
    lateinit var playerLauncher: PlayerLauncher

    @Inject
    lateinit var playerHolder: PlayerHolder

    /** Folder to open in the explorer, sent by the player's "show in folder". */
    private val exploreRequest = mutableStateOf<Pair<String, String>?>(null)

    /** Mirrors the background playback setting, for onStop. */
    private var backgroundPlayback = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readExploreRequest(intent)

        setContent {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
            val sourcesViewModel: SourcesViewModel = hiltViewModel()
            backgroundPlayback = settings.backgroundPlayback
            
            // Keeps "Offline" labels right while the app is on screen.
            val lifecycleOwner = LocalLifecycleOwner.current
            LaunchedEffect(lifecycleOwner) {
                lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { sourcesViewModel.watchSources() }
            }

            val isDarkTheme = when (settings.theme) {
                AppTheme.SYSTEM -> isSystemInDarkTheme()
                AppTheme.LIGHT -> false
                AppTheme.DARK -> true
            }

            RandPlayerTheme(
                accentColorHex = settings.accentColorHex,
                darkTheme = isDarkTheme,
                dynamicColor = settings.dynamicColor,
                amoledBlack = settings.amoledBlack
            ) {
                Box(Modifier.fillMaxSize()) {
                    MainScreen(
                        playbackManager, playerLauncher, settings,
                        exploreRequest = exploreRequest.value,
                        onExploreHandled = { exploreRequest.value = null },
                        onNotificationsAsked = settingsViewModel::markNotificationsAsked
                    )
                    val mini by playerHolder.miniPlayer.collectAsStateWithLifecycle()
                    val player = playerHolder.current
                    val info = mini
                    if (info != null && player != null) {
                        MiniPlayer(
                            player = player,
                            info = info,
                            onExpand = { expandMiniPlayer() },
                            onClose = { closeMiniPlayer() },
                            modifier = Modifier.navigationBarsPadding()
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExploreRequest(intent)
    }

    private fun readExploreRequest(intent: Intent?) {
        val source = intent?.getStringExtra(EXTRA_EXPLORE_SOURCE) ?: return
        exploreRequest.value = source to (intent.getStringExtra(EXTRA_EXPLORE_FOLDER) ?: "")
        intent.removeExtra(EXTRA_EXPLORE_SOURCE)
    }

    private fun expandMiniPlayer() {
        val info = playerHolder.miniPlayer.value ?: return
        val intent = when {
            info.videoId != null -> Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_VIDEO_ID, info.videoId)
            info.uri != null -> Intent(this, PlayerActivity::class.java)
                .setAction(Intent.ACTION_VIEW).setData(Uri.parse(info.uri)).putExtra("title", info.title)
            else -> return
        }
        // Cleared first, so this screen's onStop doesn't treat it as leaving the app.
        playerHolder.miniPlayer.value = null
        startActivity(intent)
    }

    private fun closeMiniPlayer() {
        playerHolder.miniPlayer.value = null
        stopService(Intent(this, PlaybackService::class.java))
        playerHolder.release()
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app with the mini player open: keep playing only with background playback on.
        if (playerHolder.miniPlayer.value != null && !isChangingConfigurations) {
            if (!backgroundPlayback) playerHolder.current?.pause()
        }
    }

    override fun onDestroy() {
        if (isFinishing && playerHolder.miniPlayer.value != null) {
            val keep = playerHolder.current?.isPlaying == true
            if (!keep) closeMiniPlayer()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_EXPLORE_SOURCE = "explore_source"
        const val EXTRA_EXPLORE_FOLDER = "explore_folder"
    }
}

sealed class Screen(val route: String, @StringRes val labelRes: Int, val icon: ImageVector) {
    object Home : Screen("home", R.string.tab_home, Icons.Rounded.Casino)
    object History : Screen("history", R.string.tab_history, Icons.Default.History)
    object Liked : Screen("liked", R.string.tab_liked, Icons.Default.Favorite)
    object Sources : Screen("sources", R.string.tab_sources, Icons.AutoMirrored.Filled.List)
    object Settings : Screen("settings", R.string.settings, Icons.Default.Settings)
    object Explorer : Screen("explorer/{sourceId}?folder={folder}", R.string.explorer, Icons.AutoMirrored.Filled.ListAlt)
}

@Composable
fun MainScreen(
    playbackManager: PlaybackManager,
    playerLauncher: PlayerLauncher,
    appSettings: AppSettings,
    exploreRequest: Pair<String, String>? = null,
    onExploreHandled: () -> Unit = {},
    onNotificationsAsked: () -> Unit = {}
) {
    val navController = rememberNavController()
    LaunchedEffect(exploreRequest) {
        val (sourceId, folder) = exploreRequest ?: return@LaunchedEffect
        navController.navigate("explorer/$sourceId?folder=${Uri.encode(folder)}") { launchSingleTop = true }
        onExploreHandled()
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val mainScreens = listOf(Screen.Home, Screen.History, Screen.Liked, Screen.Sources, Screen.Settings)
    val isDashboard = (currentRoute == "dashboard") || (currentRoute == null)
    // Tablets / landscape: navigation rail instead of the floating bottom capsule.
    val useRail = LocalConfiguration.current.screenWidthDp >= 600

    val pagerState = rememberPagerState { mainScreens.size }
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val currentSettings by rememberUpdatedState(appSettings)

    // A network video waiting for the answer about notifications. It plays whatever the answer is.
    var waitingForNotifications by remember { mutableStateOf<PlaybackSource?>(null) }
    fun startWaiting() {
        val source = waitingForNotifications ?: return
        waitingForNotifications = null
        scope.launch {
            val error = playerLauncher.launch(context, source, currentSettings)
            if (error != null) snackbarHostState.showSnackbar(context.playErrorMessage(error))
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { startWaiting() }
    if (waitingForNotifications != null) StreamingNotificationDialog(
        onContinue = {
            onNotificationsAsked()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else startWaiting()
        },
        onSkip = { onNotificationsAsked(); startWaiting() }
    )

    var accessRequest by remember { mutableStateOf<AccessRequest?>(null) }

    // One-shot playback events (SharedFlow: the same video twice in a row still plays twice).
    LaunchedEffect(playbackManager, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                playbackManager.events.collect { source ->
                    if (playerLauncher.shouldAskForNotifications(source, currentSettings)) {
                        waitingForNotifications = source
                        return@collect
                    }
                    val error = playerLauncher.launch(context, source, currentSettings)
                    if (error != null) snackbarHostState.showSnackbar(context.playErrorMessage(error))
                }
            }
            launch { playbackManager.accessRequests.collect { accessRequest = it } }
            launch {
                playbackManager.errors.collect { error ->
                    snackbarHostState.showSnackbar(context.playErrorMessage(error))
                }
            }
        }
    }

    // Playback that needs a sign-in or a permission first; it carries on afterwards.
    accessRequest?.let { request ->
        SourceAccessSheet(
            sourceId = request.sourceId,
            problem = request.problem,
            onResolved = {
                accessRequest = null
                scope.launch {
                    if (request.videoId != null) playbackManager.playVideo(request.videoId, request.recordHistory)
                    else playbackManager.playRandom()
                }
            },
            onDismiss = { accessRequest = null }
        )
    }

    fun selectTab(index: Int) {
        // Jump directly: animating through intermediate pages composes them all.
        if (pagerState.currentPage != index) scope.launch { pagerState.scrollToPage(index) }
    }

    // Back from any other tab returns to Home first.
    BackHandler(enabled = isDashboard && pagerState.currentPage != 0) { selectTab(0) }

    CompositionLocalProvider(LocalSnackbar provides snackbarHostState) {
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isDashboard && !useRail) {
                BottomTabs(mainScreens, pagerState.currentPage, ::selectTab)
            }
        }
    ) { innerPadding ->
        val targetBottomPadding = if (isDashboard && !useRail) innerPadding.calculateBottomPadding() else 0.dp
        val animatedBottomPadding by animateDpAsState(
            targetValue = targetBottomPadding,
            animationSpec = tween(180, easing = FastOutLinearInEasing),
            label = "bottomPadding"
        )

        Row(Modifier.fillMaxSize()) {
        if (useRail && isDashboard) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxHeight()
            ) {
                Spacer(Modifier.weight(1f))
                mainScreens.forEachIndexed { index, screen ->
                    NavigationRailItem(
                        selected = pagerState.currentPage == index,
                        onClick = { selectTab(index) },
                        icon = { Icon(screen.icon, contentDescription = stringResource(screen.labelRes)) },
                        label = { Text(stringResource(screen.labelRes)) }
                    )
                }
                Spacer(Modifier.weight(1f))
            }
        }
        NavHost(
            navController = navController, 
            startDestination = "dashboard",
            modifier = Modifier.weight(1f).padding(bottom = animatedBottomPadding),
            enterTransition = {
                fadeIn(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                slideInHorizontally(animationSpec = tween(180, easing = FastOutSlowInEasing), initialOffsetX = { it / 6 })
            },
            exitTransition = {
                fadeOut(animationSpec = tween(150, easing = FastOutLinearInEasing)) +
                slideOutHorizontally(animationSpec = tween(150, easing = FastOutLinearInEasing), targetOffsetX = { -it / 6 })
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                slideInHorizontally(animationSpec = tween(180, easing = FastOutSlowInEasing), initialOffsetX = { -it / 6 })
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(150, easing = FastOutLinearInEasing)) +
                slideOutHorizontally(animationSpec = tween(150, easing = FastOutLinearInEasing), targetOffsetX = { it / 6 })
            }
        ) {
            composable("dashboard") {
                DashboardPager(pagerState, mainScreens, navController, onOpenTab = { selectTab(mainScreens.indexOf(it)) })
            }

            composable(
                Screen.Explorer.route,
                arguments = listOf(navArgument("folder") { type = NavType.StringType; nullable = true; defaultValue = null })
            ) { backStackEntry ->
                val sourceId = backStackEntry.arguments?.getString("sourceId") ?: return@composable
                val folder = backStackEntry.arguments?.getString("folder")
                val viewModel: ExplorerViewModel = hiltViewModel()
                LaunchedEffect(sourceId, folder) {
                    viewModel.initialize(sourceId, folder)
                }
                ExplorerScreen(viewModel) { navController.popBackStack() }
            }

            composable("stats") {
                StatsScreen(viewModel = hiltViewModel(), onNavigateBack = { navController.popBackStack() })
            }
        }
        }
    }
    }
}

/**
 * Floating tab bar. The open tab shows its name and takes the room it needs; the others share the
 * rest evenly as plain icons, without tiles of their own, so five tabs don't look crammed.
 */
@Composable
private fun BottomTabs(tabs: List<Screen>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = colors.surfaceContainerHigh,
            shape = CircleShape,
            shadowElevation = 8.dp,
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().height(60.dp)
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { index, screen ->
                    val open = index == selected
                    val label = stringResource(screen.labelRes)
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .then(if (open) Modifier else Modifier.weight(1f))
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(if (open) colors.primary else Color.Transparent)
                            .selectable(selected = open, role = Role.Tab, onClick = { onSelect(index) })
                            .padding(horizontal = if (open) 16.dp else 0.dp)
                    ) {
                        Icon(
                            screen.icon,
                            // The open tab's name is already there as text.
                            contentDescription = if (open) null else label,
                            tint = if (open) colors.onPrimary else colors.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        if (open) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardPager(
    pagerState: PagerState,
    mainScreens: List<Screen>,
    navController: androidx.navigation.NavHostController,
    onOpenTab: (Screen) -> Unit,
    homeViewModel: HomeViewModel = hiltViewModel(),
    historyViewModel: HistoryViewModel = hiltViewModel(),
    likedViewModel: LikedViewModel = hiltViewModel(),
    sourcesViewModel: SourcesViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1
    ) { page ->
        when (mainScreens[page]) {
            Screen.Home -> {
                HomeScreen(
                    viewModel = homeViewModel,
                    settingsViewModel = settingsViewModel,
                    onNavigateToSettings = { onOpenTab(Screen.Settings) },
                    onOpenStats = { navController.navigate("stats") },
                    onOpenSources = { onOpenTab(Screen.Sources) }
                )
            }
            Screen.History -> {
                HistoryScreen(historyViewModel)
            }
            Screen.Liked -> {
                LikedScreen(likedViewModel)
            }
            Screen.Sources -> {
                SourcesScreen(
                    viewModel = sourcesViewModel,
                    onBrowse = { sourceId -> navController.navigate("explorer/$sourceId") }
                )
            }
            Screen.Settings -> {
                SettingsScreen(viewModel = settingsViewModel, onOpenStats = { navController.navigate("stats") })
            }
            else -> Box(Modifier.fillMaxSize())
        }
    }
}
