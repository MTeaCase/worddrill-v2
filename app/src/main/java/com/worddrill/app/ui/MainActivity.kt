package com.worddrill.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.worddrill.app.R
import com.worddrill.app.WordDrillApp
import com.worddrill.app.di.AppContainer
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.model.ThemeMode
import com.worddrill.app.domain.model.WordFilter
import com.worddrill.app.domain.next.AppMode
import com.worddrill.app.domain.next.NextPracticeMode
import com.worddrill.app.ui.next.LocalNextEnglishUi
import com.worddrill.app.ui.next.NextLearnedScreen
import com.worddrill.app.ui.next.NextLibraryScreen
import com.worddrill.app.ui.next.NextMistakesScreen
import com.worddrill.app.ui.next.NextOnboardingSheet
import com.worddrill.app.ui.next.NextPracticeScreen
import com.worddrill.app.ui.next.NextReviewScreen
import com.worddrill.app.ui.next.NextSessionScreen
import com.worddrill.app.ui.next.NextStarredScreen
import com.worddrill.app.ui.next.NextViewModel
import com.worddrill.app.ui.practice.PracticeLaunch
import com.worddrill.app.ui.practice.PracticeSessionScreen
import com.worddrill.app.ui.practice.PracticeSessionViewModel
import com.worddrill.app.ui.components.AppConfirmSheet
import com.worddrill.app.ui.components.CustomQuizSheet
import com.worddrill.app.ui.components.WordDrillBackdrop
import com.worddrill.app.ui.components.pressScale
import com.worddrill.app.ui.screens.AchievementsScreen
import com.worddrill.app.ui.screens.ImportScreen
import com.worddrill.app.ui.screens.LearnedScreen
import com.worddrill.app.ui.screens.LibraryScreen
import com.worddrill.app.ui.screens.MineScreen
import com.worddrill.app.ui.screens.MistakesScreen
import com.worddrill.app.ui.screens.PracticeScreen
import com.worddrill.app.ui.screens.ReportScreen
import com.worddrill.app.ui.screens.ReviewScreen
import com.worddrill.app.ui.screens.UpdateFoundDialog
import com.worddrill.app.ui.screens.VocabTestScreen
import com.worddrill.app.ui.screens.WordFilterListScreen
import com.worddrill.app.ui.theme.WordDrillTheme
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import com.worddrill.app.util.ApkInstaller
import com.worddrill.app.util.TextFiles
import com.worddrill.app.util.Updater

enum class MainTab(
    val route: String,
    val label: String,
    val enLabel: String,
    val iconRes: Int,
) {
    PRACTICE("practice", "练习", "Practice", R.drawable.ic_nav_practice),
    REVIEW("review", "复习", "Review", R.drawable.ic_nav_review),
    LIBRARY("library", "词库", "Library", R.drawable.ic_nav_library),
    MINE("mine", "我的", "Me", R.drawable.ic_nav_mine),
}

private object SubRoute {
    const val SESSION = "session"
    const val NEXT_SESSION = "next_session"
    const val NEXT_MISTAKES = "next_mistakes"
    const val NEXT_LEARNED = "next_learned"
    const val NEXT_STARRED = "next_starred"
    const val MISTAKES = "mistakes"
    const val LEARNED = "learned"
    const val STARRED = "starred"
    const val BLOCKED = "blocked"
    const val REPORT = "report"
    const val ACHIEVEMENTS = "achievements"
    const val VOCAB_TEST = "vocab_test"
    const val IMPORT = "import"
}

class MainActivity : ComponentActivity() {

    private var resumeMessage by mutableStateOf<String?>(null)
    private var widgetActionSeq = 0
    private var pendingWidgetAction by mutableStateOf<Pair<Int, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WordDrillApp
        val (startRoute, sharedText) = resolveLaunch(intent)
        enqueueWidgetAction(intent)

        setContent {
            val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(app.container))
            val settings by vm.settings.collectAsStateWithLifecycle()
            val state by vm.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(resumeMessage) {
                val msg = resumeMessage ?: return@LaunchedEffect
                vm.showNotice(msg)
                resumeMessage = null
            }

            val isDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                )
            }

            WordDrillTheme(
                themeMode = settings.themeMode,
                colorPalette = settings.colorPalette,
            ) {
                WordDrillShell(
                    activity = this,
                    container = app.container,
                    startRoute = startRoute,
                    initialSharedText = sharedText,
                    pendingWidgetAction = pendingWidgetAction,
                    onConsumeWidgetAction = { pendingWidgetAction = null },
                    vm = vm,
                    state = state,
                    settings = settings,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        enqueueWidgetAction(intent)
    }

    private fun enqueueWidgetAction(intent: Intent?) {
        val action = intent?.getStringExtra(EXTRA_WIDGET_ACTION)?.takeIf { it.isNotBlank() } ?: return
        intent.removeExtra(EXTRA_WIDGET_ACTION)
        widgetActionSeq += 1
        pendingWidgetAction = widgetActionSeq to action
    }

    override fun onStart() {
        super.onStart()
        if (!Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) {
            (application as WordDrillApp).container.cloudSyncManager.onForeground()
        }
    }

    override fun onStop() {
        if (!Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) {
            (application as WordDrillApp).container.cloudSyncManager.onBackground()
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        val result = ApkInstaller.onActivityResume(this)
        if (result is ApkInstaller.InstallResult.Failed) {
            resumeMessage = result.message
        }
    }

    private fun resolveLaunch(intent: Intent?): Pair<String, String?> {
        if (intent == null) return MainTab.PRACTICE.route to null
        if (intent.action == Intent.ACTION_SEND) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) return SubRoute.IMPORT to shared
        }
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            val uri: Uri? = intent.data
            if (uri != null) {
                val text = runCatching { TextFiles.read(this, uri) }.getOrNull()
                if (!text.isNullOrBlank()) return SubRoute.IMPORT to text
            }
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_REVIEW, false)) return MainTab.REVIEW.route to null
        val explicit = intent.getStringExtra(EXTRA_OPEN_ROUTE)
        if (explicit != null && MainTab.entries.any { it.route == explicit }) return explicit to null

        val target = intent.component?.className.orEmpty()
        val route = when {
            target.endsWith("DictionaryActivity") -> MainTab.LIBRARY.route
            target.endsWith("ReportActivity") -> SubRoute.REPORT
            target.endsWith("ImportActivity") -> SubRoute.IMPORT
            else -> MainTab.PRACTICE.route
        }
        return route to null
    }

    companion object {
        const val EXTRA_OPEN_REVIEW = "open_review"
        const val EXTRA_OPEN_ROUTE = "open_route"
        const val EXTRA_WIDGET_ACTION = "widget_action"
        const val WIDGET_ACTION_DAILY_PACK = "daily_pack"
        const val WIDGET_ACTION_HOME = "home"
        const val WIDGET_ACTION_FLASHCARD = "flashcard"
    }
}

@Composable
private fun WordDrillShell(
    activity: ComponentActivity,
    container: AppContainer,
    startRoute: String,
    initialSharedText: String?,
    pendingWidgetAction: Pair<Int, String>?,
    onConsumeWidgetAction: () -> Unit,
    vm: MainViewModel,
    state: MainUiState,
    settings: com.worddrill.app.data.prefs.SettingsSnapshot,
) {
    val navController = rememberNavController()
    val nextVm: NextViewModel = viewModel(factory = NextViewModel.Factory(container))
    val nextState by nextVm.uiState.collectAsStateWithLifecycle()
    val backStack by navController.currentBackStackEntryAsState()
    val mainTabRoutes = remember { MainTab.entries.map { it.route }.toSet() }
    val currentRoute = backStack?.destination?.route ?: startRoute
    var previousRoute by remember { mutableStateOf(currentRoute) }
    val snackbarHostState = remember { SnackbarHostState() }
    val rootScope = rememberCoroutineScope()
    val p = WordDrillThemeTokens.palette

    fun showUndoSnackbar(message: String, actionLabel: String, onAction: () -> Unit) {
        rootScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onAction()
        }
    }

    LaunchedEffect(currentRoute) {
        if (previousRoute != currentRoute && previousRoute !in mainTabRoutes && currentRoute in mainTabRoutes) {
            vm.refreshAll()
            if (settings.appMode == AppMode.NEXT) nextVm.refresh()
        }
        previousRoute = currentRoute
    }

    LaunchedEffect(settings.appMode, settings.nextSelectedBook, settings.nextSkipMastered) {
        if (settings.appMode == AppMode.NEXT) {
            nextVm.refresh()
        }
    }

    var pendingLaunch by remember { mutableStateOf<PracticeLaunch?>(null) }
    var pendingLaunchSeq by remember { mutableStateOf(0) }
    var updateInfo by remember { mutableStateOf<Updater.UpdateInfo?>(null) }
    var showInstallPermDialog by remember { mutableStateOf(false) }
    var showCustomQuizSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) {
            container.autoBackup.maybeRunAsync(container.appScope)
        }
        if (Updater.shouldAutoCheck(activity)) {
            Updater.check(activity).onSuccess { info ->
                val current = Updater.appVersionCode(activity)
                if (info != null && info.versionCode > current && !Updater.isSkipped(activity, info.versionCode)) {
                    updateInfo = info
                }
            }
        }
    }

    val remoteChangeSeq by container.cloudSyncManager.remoteChangeSeq.collectAsStateWithLifecycle()
    var lastConsumedRemoteSeq by rememberSaveable { mutableIntStateOf(remoteChangeSeq) }
    LaunchedEffect(remoteChangeSeq) {
        if (remoteChangeSeq > lastConsumedRemoteSeq) {
            lastConsumedRemoteSeq = remoteChangeSeq
            vm.refreshAll()
            if (settings.appMode == AppMode.NEXT) nextVm.refresh()
        }
    }

    LaunchedEffect(state.noticeMessage) {
        val msg = state.noticeMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.consumeNotice()
    }

    fun navigateTab(tab: MainTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    DisposableEffect(container.ttsManager) {
        container.ttsManager.defaultErrorListener = { msg -> vm.showNotice(msg) }
        onDispose { container.ttsManager.defaultErrorListener = null }
    }

    LaunchedEffect(settings.ttsEnabled, settings.offlineTtsEnabled) {
        if (settings.ttsEnabled || settings.offlineTtsEnabled) {
            container.ttsManager.warmUp()
        }
    }

    fun switchAppMode(target: AppMode) {
        if (settings.appMode == target) return
        container.settingsStore.setAppMode(target)
        val en = target == AppMode.NEXT && settings.nextEnglishUi
        if (target == AppMode.NEXT) {
            vm.showNotice(if (en) "Switched to Next Mode" else "已切换至 Next 模式")
        } else {
            vm.refreshAll()
            vm.showNotice("已切换至标准模式")
        }
    }

    fun launchNextPractice(mode: NextPracticeMode, onlySenseId: String? = null) {
        rootScope.launch {
            val en = settings.nextEnglishUi
            val limit = settings.nextSessionSize
            val cards = nextVm.startSession(mode = mode, onlySenseId = onlySenseId, limit = limit) ?: return@launch
            if (cards.isEmpty()) {
                vm.showNotice(
                    when {
                        mode == NextPracticeMode.DUE -> if (en) "No senses due right now" else "当前没有到期的义项"
                        mode == NextPracticeMode.MISTAKES -> if (en) "No mistakes to retry" else "当前没有可重练的错题"
                        nextState.meaningCefrLevels.isNotEmpty() ->
                            if (en) "No available senses match current filters (check CEFR range or Skip Mastered)" else "当前筛选条件下暂无可练习的义项（可调整 CEFR 范围或已掌握过滤）"
                        else -> if (en) "No senses available to drill" else "当前没有可练习的义项"
                    },
                )
                return@launch
            }
            navController.navigate(SubRoute.NEXT_SESSION) {
                launchSingleTop = true
            }
        }
    }

    fun launchPractice(launch: PracticeLaunch, resetToHomeFirst: Boolean = false) {
        pendingLaunch = launch
        pendingLaunchSeq += 1
        navController.navigate(SubRoute.SESSION) {
            if (resetToHomeFirst) {
                popUpTo(MainTab.PRACTICE.route) { inclusive = false }
            }
            launchSingleTop = true
        }
    }

    fun wordModeFor(mode: PracticeMode): PracticeMode = when {
        mode == PracticeMode.PHRASE_FLASHCARD -> PracticeMode.FLASHCARD
        mode.isPhraseMode -> PracticeMode.EN_ZH
        else -> mode
    }

    LaunchedEffect(pendingWidgetAction, state.loading, nextState.loading, settings.appMode) {
        val (_, action) = pendingWidgetAction ?: return@LaunchedEffect
        if (settings.appMode == AppMode.NEXT) {
            if (nextState.loading) return@LaunchedEffect
            onConsumeWidgetAction()
            if (nextState.errorMessage != null || nextState.catalog == null) {
                navigateTab(MainTab.PRACTICE)
                vm.showNotice(
                    nextState.errorMessage
                        ?: if (settings.nextEnglishUi) "Next dictionary is not ready yet" else "Next 词库尚未就绪",
                )
                return@LaunchedEffect
            }
            when (action) {
                MainActivity.WIDGET_ACTION_DAILY_PACK -> launchNextPractice(NextPracticeMode.TODAY)
                MainActivity.WIDGET_ACTION_FLASHCARD -> launchNextPractice(NextPracticeMode.SPECIAL_FLASH)
                MainActivity.WIDGET_ACTION_HOME -> navigateTab(MainTab.PRACTICE)
            }
            return@LaunchedEffect
        }
        if (state.loading) return@LaunchedEffect
        onConsumeWidgetAction()
        val targetBookId = state.selectedBook?.id ?: 1L
        when (action) {
            MainActivity.WIDGET_ACTION_DAILY_PACK -> {
                if (!state.dailyPack.isEmpty) {
                    launchPractice(
                        PracticeLaunch.DailyPackLaunch(targetBookId, wordModeFor(state.selectedMode)),
                        resetToHomeFirst = true,
                    )
                } else {
                    navigateTab(MainTab.PRACTICE)
                    vm.showNotice("今日学习包已完成")
                }
            }

            MainActivity.WIDGET_ACTION_FLASHCARD -> {
                val maxOrd = (state.selectedBook?.wordCount ?: 20).coerceAtLeast(1)
                vm.selectMode(PracticeMode.FLASHCARD)
                launchPractice(
                    PracticeLaunch.Standard(
                        bookId = targetBookId,
                        mode = PracticeMode.FLASHCARD,
                        count = 20,
                        startOrd = 1,
                        endOrd = maxOrd,
                        allowRepeat = false,
                    ),
                    resetToHomeFirst = true,
                )
            }

            MainActivity.WIDGET_ACTION_HOME -> {
                navigateTab(MainTab.PRACTICE)
            }
        }
    }

    val isMainTab = MainTab.entries.any { it.route == currentRoute }
    val bookId = state.selectedBook?.id ?: 1L
    val isNextEnglishUi = settings.appMode == AppMode.NEXT && settings.nextEnglishUi

    CompositionLocalProvider(LocalNextEnglishUi provides isNextEnglishUi) {
    WordDrillBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = RoundedCornerShape(16.dp),
                            containerColor = p.textPrimary,
                            contentColor = p.surface,
                            actionColor = p.brandSoft,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                },
                bottomBar = {
                    if (isMainTab && !useRail) {
                        FloatingGlassDock(
                            currentRoute = currentRoute,
                            onSelectTab = ::navigateTab,
                        )
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                ) {
                    if (isMainTab && useRail) {
                        NavigationRail(
                            containerColor = p.glassDialog.copy(alpha = 0.90f),
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(tab.iconRes),
                                            contentDescription = tab.label,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (isNextEnglishUi) tab.enLabel else tab.label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = p.brand,
                                        selectedTextColor = p.brand,
                                        indicatorColor = p.brandContainer.copy(alpha = 0.75f),
                                        unselectedIconColor = p.textSecondary,
                                        unselectedTextColor = p.textSecondary,
                                    ),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = startRoute,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 840.dp),
                            enterTransition = {
                                if (targetState.destination.route in mainTabRoutes && initialState.destination.route in mainTabRoutes) {
                                    fadeIn(tween(150))
                                } else {
                                    slideInHorizontally(tween(220)) { it / 8 } + fadeIn(tween(180))
                                }
                            },
                            exitTransition = {
                                if (targetState.destination.route in mainTabRoutes && initialState.destination.route in mainTabRoutes) {
                                    fadeOut(tween(110))
                                } else {
                                    fadeOut(tween(160))
                                }
                            },
                            popEnterTransition = {
                                if (targetState.destination.route in mainTabRoutes && initialState.destination.route in mainTabRoutes) {
                                    fadeIn(tween(150))
                                } else {
                                    fadeIn(tween(180))
                                }
                            },
                            popExitTransition = {
                                if (targetState.destination.route in mainTabRoutes && initialState.destination.route in mainTabRoutes) {
                                    fadeOut(tween(110))
                                } else {
                                    slideOutHorizontally(tween(200)) { it / 8 } + fadeOut(tween(160))
                                }
                            },
                        ) {
                            composable(MainTab.PRACTICE.route) {
                                if (settings.appMode == AppMode.NEXT) {
                                    NextPracticeScreen(
                                        state = nextState,
                                        sessionSize = settings.nextSessionSize,
                                        onSelectSessionSize = { container.settingsStore.setNextSessionSize(it) },
                                        onSelectBook = nextVm::selectBook,
                                        onSwitchToStandard = { switchAppMode(AppMode.STANDARD) },
                                        onRetryLoad = nextVm::refresh,
                                        onStartPractice = { mode -> launchNextPractice(mode) },
                                        onOpenReview = { navigateTab(MainTab.REVIEW) },
                                    )
                                } else {
                                    PracticeScreen(
                                        container = container,
                                        state = state,
                                        settings = settings,
                                        onSelectBook = vm::selectBook,
                                        onSelectMode = vm::selectMode,
                                        onPracticeOrderChange = { container.settingsStore.setPracticeOrder(it) },
                                        onSaveFeaturedModes = { container.settingsStore.setFeaturedModes(it) },
                                        onStartDailyPack = {
                                            launchPractice(PracticeLaunch.DailyPackLaunch(bookId, wordModeFor(state.selectedMode)))
                                        },
                                        onSwitchToNext = { switchAppMode(AppMode.NEXT) },
                                        onStartPractice = { count, startOrd, endOrd, allowRepeat, order, startLetter, collocationCategory, phraseScope, phraseStatusFilter ->
                                            launchPractice(
                                                PracticeLaunch.Standard(
                                                    bookId = bookId,
                                                    mode = state.selectedMode,
                                                    count = count,
                                                    startOrd = startOrd,
                                                    endOrd = endOrd,
                                                    allowRepeat = allowRepeat,
                                                    order = order,
                                                    startLetter = startLetter,
                                                    collocationCategory = collocationCategory,
                                                    phraseScope = phraseScope,
                                                    phraseStatusFilter = phraseStatusFilter,
                                                ),
                                            )
                                        },
                                    )
                                }
                            }

                            composable(MainTab.REVIEW.route) {
                                if (settings.appMode == AppMode.NEXT) {
                                    NextReviewScreen(
                                        state = nextState,
                                        keepMistakesPermanently = settings.keepMistakesPermanently,
                                        onSwitchToStandard = { switchAppMode(AppMode.STANDARD) },
                                        onRetryLoad = nextVm::refresh,
                                        onStartDue = { launchNextPractice(NextPracticeMode.DUE) },
                                        onOpenMistakes = { navController.navigate(SubRoute.NEXT_MISTAKES) },
                                        onOpenLearned = { navController.navigate(SubRoute.NEXT_LEARNED) },
                                        onOpenStarred = { navController.navigate(SubRoute.NEXT_STARRED) },
                                    )
                                } else {
                                    ReviewScreen(
                                        state = state,
                                        onStartDueReview = {
                                            launchPractice(
                                                PracticeLaunch.DueReview(
                                                    bookId = bookId,
                                                    mode = wordModeFor(state.selectedMode),
                                                ),
                                            )
                                        },
                                        onOpenCustomQuiz = { showCustomQuizSheet = true },
                                        onOpenMistakes = { navController.navigate(SubRoute.MISTAKES) },
                                        onOpenLearned = { navController.navigate(SubRoute.LEARNED) },
                                        onOpenStarred = { navController.navigate(SubRoute.STARRED) },
                                        onOpenBlocked = { navController.navigate(SubRoute.BLOCKED) },
                                        onOpenReport = { navController.navigate(SubRoute.REPORT) },
                                        onOpenAchievements = { navController.navigate(SubRoute.ACHIEVEMENTS) },
                                        onOpenVocabTest = { navController.navigate(SubRoute.VOCAB_TEST) },
                                    )
                                }
                            }

                            composable(MainTab.LIBRARY.route) {
                                if (settings.appMode == AppMode.NEXT) {
                                    NextLibraryScreen(
                                        state = nextState,
                                        accent = settings.accent,
                                        tts = container.ttsManager,
                                        onSelectBook = nextVm::selectBook,
                                        onSearchChange = nextVm::updateQuery,
                                        onFilterChange = nextVm::updateFilter,
                                        onLibraryCefrChange = nextVm::setLibraryCefrLevels,
                                        onToggleFavorite = nextVm::toggleFavorite,
                                        onSetManualLevel = nextVm::setManualLevel,
                                        onSwitchToStandard = { switchAppMode(AppMode.STANDARD) },
                                        onRetryLoad = nextVm::refresh,
                                    )
                                } else {
                                    LibraryScreen(
                                        container = container,
                                        state = state,
                                        settings = settings,
                                        onSelectBook = vm::selectBook,
                                        onSearchChange = vm::updateSearchQuery,
                                        onToggleStar = vm::toggleStar,
                                        onOpenImport = { navController.navigate(SubRoute.IMPORT) },
                                        onOpenCustomQuiz = { showCustomQuizSheet = true },
                                        onPracticeWord = { wordId ->
                                            launchPractice(PracticeLaunch.SpecificWords(longArrayOf(wordId), wordModeFor(state.selectedMode)))
                                        },
                                        onRefreshAll = vm::refreshAll,
                                        onNotice = vm::showNotice,
                                    )
                                }
                            }

                            composable(MainTab.MINE.route) {
                                MineScreen(
                                    container = container,
                                    state = state,
                                    nextState = nextState,
                                    settings = settings,
                                    onSetAppMode = ::switchAppMode,
                                    onSetAccent = vm::setAccent,
                                    onSetTheme = vm::setThemeMode,
                                    onSetColorPalette = vm::setColorPalette,
                                    onSetDailyGoal = vm::setDailyGoal,
                                    onRefreshAll = {
                                        vm.refreshAll()
                                        if (settings.appMode == AppMode.NEXT) nextVm.refresh()
                                    },
                                    onRefreshNext = nextVm::refresh,
                                    onNotice = vm::showNotice,
                                    onShowUpdate = { info -> updateInfo = info },
                                )
                            }

                            composable(SubRoute.NEXT_SESSION) {
                                val catalog = nextState.catalog
                                var lastSession by remember { mutableStateOf(nextState.activeSession) }
                                if (nextState.activeSession != null) {
                                    lastSession = nextState.activeSession
                                }
                                val session = lastSession
                                val exitNextSession = {
                                    nextVm.clearActiveSession()
                                    nextVm.refresh()
                                    navController.popBackStack(SubRoute.NEXT_SESSION, inclusive = true)
                                    Unit
                                }
                                BackHandler(onBack = exitNextSession)
                                if (catalog != null && session != null) {
                                    NextSessionScreen(
                                        mode = session.mode,
                                        cards = session.cards,
                                        catalog = catalog,
                                        lookupCatalogs = nextState.lookupCatalogs.ifEmpty { listOf(catalog) },
                                        flashMastery = settings.nextFlashMastery,
                                        keepMistakesPermanently = settings.keepMistakesPermanently,
                                        responseTimerEnabled = settings.nextResponseTimerEnabled,
                                        accent = settings.accent,
                                        favorites = nextState.snapshot.favorites,
                                        progressMap = nextState.snapshot.progress,
                                        tts = container.ttsManager,
                                        nextRepo = container.nextRepository,
                                        onToggleFavorite = nextVm::toggleFavorite,
                                        onSetManualLevel = nextVm::setManualLevel,
                                        onPlayAgain = {
                                            rootScope.launch {
                                                val nextRound = nextVm.startSession(
                                                    mode = session.mode,
                                                    onlySenseId = session.onlySenseId,
                                                    limit = settings.nextSessionSize,
                                                ) ?: return@launch
                                                nextVm.refresh()
                                                if (nextRound.isEmpty()) {
                                                    nextVm.clearActiveSession()
                                                    navController.popBackStack(SubRoute.NEXT_SESSION, inclusive = true)
                                                    vm.showNotice(
                                                        if (settings.nextEnglishUi) "All available senses in this round are done" else "本轮可练义项已全部完成",
                                                    )
                                                }
                                            }
                                        },
                                        onRetryWrongCards = { wrongCards ->
                                            nextVm.startRetrySession(session.mode, wrongCards)
                                        },
                                        onBack = exitNextSession,
                                    )
                                } else {
                                    LaunchedEffect(Unit) {
                                        navController.popBackStack(SubRoute.NEXT_SESSION, inclusive = true)
                                    }
                                }
                            }

                            composable(SubRoute.SESSION) {
                                val sessionVm: PracticeSessionViewModel =
                                    viewModel(factory = PracticeSessionViewModel.Factory(container))
                                LaunchedEffect(pendingLaunchSeq) {
                                    pendingLaunch?.let { sessionVm.start(it) }
                                }
                                PracticeSessionScreen(
                                    vm = sessionVm,
                                    onBack = {
                                        if (!navController.popBackStack()) {
                                            navController.navigate(MainTab.PRACTICE.route) {
                                                popUpTo(0) { inclusive = true }
                                            }
                                        }
                                    },
                                    onRetryWrong = { wrongIds ->
                                        val lastMode = when (val cur = pendingLaunch) {
                                            is PracticeLaunch.Standard -> cur.mode
                                            is PracticeLaunch.DailyPackLaunch -> cur.mode
                                            is PracticeLaunch.DueReview -> cur.mode
                                            is PracticeLaunch.SpecificWords -> cur.mode
                                            is PracticeLaunch.SpecificPhrases -> cur.mode
                                            null -> state.selectedMode
                                        }
                                        val retryMode = if (lastMode.isPhraseMode || lastMode == PracticeMode.RARE_MEANING) {
                                            PracticeMode.EN_ZH
                                        } else {
                                            lastMode
                                        }
                                        pendingLaunch = PracticeLaunch.SpecificWords(wrongIds, retryMode)
                                        pendingLaunchSeq += 1
                                    },
                                    onRetryWrongPhrases = { phraseKeys ->
                                        val lastMode = when (val cur = pendingLaunch) {
                                            is PracticeLaunch.Standard -> cur.mode
                                            is PracticeLaunch.DailyPackLaunch -> cur.mode
                                            is PracticeLaunch.DueReview -> cur.mode
                                            is PracticeLaunch.SpecificWords -> cur.mode
                                            is PracticeLaunch.SpecificPhrases -> cur.mode
                                            null -> PracticeMode.COLLOCATION
                                        }
                                        val retryMode = if (lastMode.isPhraseMode) lastMode else PracticeMode.COLLOCATION
                                        pendingLaunch = PracticeLaunch.SpecificPhrases(phraseKeys, retryMode)
                                        pendingLaunchSeq += 1
                                    },
                                )
                            }

                            composable(SubRoute.NEXT_MISTAKES) {
                                NextMistakesScreen(
                                    state = nextState,
                                    keepMistakesPermanently = settings.keepMistakesPermanently,
                                    accent = settings.accent,
                                    tts = container.ttsManager,
                                    onBack = { navController.popBackStack(SubRoute.NEXT_MISTAKES, inclusive = true) },
                                    onRetryAll = { launchNextPractice(NextPracticeMode.MISTAKES) },
                                    onRetryMistake = { senseId -> launchNextPractice(NextPracticeMode.MISTAKES, onlySenseId = senseId) },
                                    onRemoveMistake = { sense ->
                                        val en = settings.nextEnglishUi
                                        nextVm.removeMistake(sense.id) { prev ->
                                            if (prev == null) return@removeMistake
                                            showUndoSnackbar(
                                                message = if (en) "Removed \"${sense.word}\"" else "已移出「${sense.word}」",
                                                actionLabel = if (en) "Undo" else "撤销",
                                            ) {
                                                nextVm.restoreMistake(prev)
                                            }
                                        }
                                    },
                                    onClearAll = { ids ->
                                        val en = settings.nextEnglishUi
                                        nextVm.clearMistakes(ids) { prevRows ->
                                            if (prevRows.isEmpty()) return@clearMistakes
                                            showUndoSnackbar(
                                                message = if (en) "Cleared ${prevRows.size} mistake(s)" else "已清空 ${prevRows.size} 条错题",
                                                actionLabel = if (en) "Undo" else "撤销",
                                            ) {
                                                nextVm.restoreMistakes(prevRows)
                                            }
                                        }
                                    },
                                    onToggleFavorite = nextVm::toggleFavorite,
                                    onSetManualLevel = nextVm::setManualLevel,
                                )
                            }

                            composable(SubRoute.NEXT_LEARNED) {
                                NextLearnedScreen(
                                    state = nextState,
                                    accent = settings.accent,
                                    tts = container.ttsManager,
                                    onBack = { navController.popBackStack(SubRoute.NEXT_LEARNED, inclusive = true) },
                                    onToggleFavorite = nextVm::toggleFavorite,
                                    onSetManualLevel = nextVm::setManualLevel,
                                )
                            }

                            composable(SubRoute.NEXT_STARRED) {
                                NextStarredScreen(
                                    state = nextState,
                                    accent = settings.accent,
                                    tts = container.ttsManager,
                                    onBack = { navController.popBackStack(SubRoute.NEXT_STARRED, inclusive = true) },
                                    onToggleFavorite = nextVm::toggleFavorite,
                                    onSetManualLevel = nextVm::setManualLevel,
                                )
                            }

                            composable(SubRoute.MISTAKES) {
                                MistakesScreen(
                                    container = container,
                                    bookId = bookId,
                                    keepMistakesPermanently = settings.keepMistakesPermanently,
                                    onBack = { navController.popBackStack() },
                                    onPracticeWords = { ids ->
                                        launchPractice(PracticeLaunch.SpecificWords(ids, PracticeMode.EN_ZH))
                                    },
                                    onNotice = vm::showNotice,
                                    onUndoableNotice = ::showUndoSnackbar,
                                )
                            }

                            composable(SubRoute.LEARNED) {
                                LearnedScreen(
                                    container = container,
                                    bookId = bookId,
                                    onBack = { navController.popBackStack() },
                                    onNotice = vm::showNotice,
                                )
                            }

                            composable(SubRoute.STARRED) {
                                WordFilterListScreen(
                                    title = "星标词汇",
                                    filter = WordFilter.STARRED,
                                    container = container,
                                    bookId = bookId,
                                    onBack = { navController.popBackStack() },
                                    onPracticeWords = { ids ->
                                        launchPractice(PracticeLaunch.SpecificWords(ids, wordModeFor(state.selectedMode)))
                                    },
                                )
                            }

                            composable(SubRoute.BLOCKED) {
                                WordFilterListScreen(
                                    title = "已屏蔽单词",
                                    filter = WordFilter.BLOCKED,
                                    container = container,
                                    bookId = bookId,
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(SubRoute.REPORT) {
                                ReportScreen(
                                    container = container,
                                    bookId = bookId,
                                    onBack = {
                                        if (!navController.popBackStack()) {
                                            navController.navigate(MainTab.PRACTICE.route) {
                                                popUpTo(0) { inclusive = true }
                                            }
                                        }
                                    },
                                )
                            }

                            composable(SubRoute.ACHIEVEMENTS) {
                                AchievementsScreen(
                                    container = container,
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(SubRoute.VOCAB_TEST) {
                                VocabTestScreen(
                                    container = container,
                                    bookId = bookId,
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(SubRoute.IMPORT) {
                                ImportScreen(
                                    container = container,
                                    books = state.books,
                                    initialSharedText = initialSharedText,
                                    onBack = {
                                        if (!navController.popBackStack()) {
                                            navController.navigate(MainTab.PRACTICE.route) {
                                                popUpTo(0) { inclusive = true }
                                            }
                                        }
                                    },
                                    onImported = { importedBookId, msg ->
                                        container.settingsStore.setSelectedBookId(importedBookId)
                                        vm.refreshAll()
                                        vm.showNotice(msg)
                                        if (!navController.popBackStack()) {
                                            navController.navigate(MainTab.PRACTICE.route) {
                                                popUpTo(0) { inclusive = true }
                                            }
                                        }
                                    },
                                    onNotice = vm::showNotice,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomQuizSheet) {
        CustomQuizSheet(
            container = container,
            selectedBook = state.selectedBook,
            defaultMode = state.selectedMode,
            defaultOrder = settings.practiceOrder,
            ttsEnabled = settings.ttsEnabled,
            onDismiss = { showCustomQuizSheet = false },
            onLaunch = { wordIds, mode, preserveOrder ->
                launchPractice(PracticeLaunch.SpecificWords(wordIds, mode, preserveOrder = preserveOrder))
            },
        )
    }

    updateInfo?.let { info ->
        UpdateFoundDialog(
            info = info,
            onDismiss = { updateInfo = null },
            onNeedInstallPermission = { showInstallPermDialog = true },
            onNotice = vm::showNotice,
        )
    }

    if (settings.appMode == AppMode.NEXT && !settings.nextOnboardingDone) {
        NextOnboardingSheet(
            initialFlashMastery = settings.nextFlashMastery,
            initialSkipMastered = settings.nextSkipMastered,
            initialCefrLevels = settings.nextMeaningCefrLevels,
            initialEnglishUi = settings.nextEnglishUi,
            cefrWordCounts = nextState.cefrWordCounts,
            onSkip = {
                container.settingsStore.setNextOnboardingDone(true)
            },
            onComplete = { flashMastery, skipMastered, cefrLevels, englishUi ->
                container.settingsStore.setNextFlashMastery(flashMastery)
                container.settingsStore.setNextSkipMastered(skipMastered)
                nextVm.setMeaningCefrLevels(cefrLevels)
                container.settingsStore.setNextEnglishUi(englishUi)
                container.settingsStore.setNextOnboardingDone(true)
                nextVm.refresh()
            },
        )
    }

    if (showInstallPermDialog) {
        val en = isNextEnglishUi
        AppConfirmSheet(
            title = if (en) "Install Unknown Apps Permission" else "需要「安装未知应用」权限",
            message = if (en) {
                "Android 8.0+ requires permission to install app updates. Return here after granting to continue."
            } else {
                "Android 8.0 及以上需允许本应用安装应用，才能完成自动更新。授权后返回会自动继续安装。"
            },
            confirmLabel = if (en) "Open Settings" else "去设置",
            onDismiss = {
                ApkInstaller.cancelPending()
                showInstallPermDialog = false
            },
            onConfirm = {
                showInstallPermDialog = false
                if (!ApkInstaller.openUnknownSourcesSettings(activity)) {
                    vm.showNotice(
                        if (en) "Cannot open system settings. Please enable Install Unknown Apps manually." else "无法打开系统设置，请手动开启「安装未知应用」",
                    )
                }
            },
        )
    }
    }
}

/** 悬浮磨砂玻璃胶囊底部 Dock：居中圆角玻璃底座 + 柔光选中胶囊 + 弹性图标反馈。 */
@Composable
private fun FloatingGlassDock(
    currentRoute: String,
    onSelectTab: (MainTab) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .height(64.dp),
            shape = RoundedCornerShape(32.dp),
            color = p.glassDialog.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, p.glassStroke),
            shadowElevation = 10.dp,
        ) {
            val tabs = MainTab.entries
            val selectedIdx = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
            val animatedIdx by animateFloatAsState(
                targetValue = selectedIdx.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "dockIndicatorSlide",
            )
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                val slotWidth = maxWidth / tabs.size
                Box(
                    modifier = Modifier
                        .width(slotWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = animatedIdx * slotWidth.toPx()
                        }
                        .clip(RoundedCornerShape(26.dp))
                        .background(p.brandContainer.copy(alpha = 0.92f)),
                )
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        val interactionSource = remember { MutableInteractionSource() }
                        val contentTint by animateColorAsState(
                            targetValue = if (selected) p.brand else p.textSecondary,
                            animationSpec = tween(180),
                            label = "dockTint",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.12f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "dockIconScale",
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pressScale(interactionSource, 0.93f)
                                .clip(RoundedCornerShape(26.dp))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = { onSelectTab(tab) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    painter = painterResource(tab.iconRes),
                                    contentDescription = tab.label,
                                    tint = contentTint,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        },
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (en) tab.enLabel else tab.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = contentTint,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
