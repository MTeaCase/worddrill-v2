package com.worddrill.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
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
import com.worddrill.app.domain.model.ThemeMode
import com.worddrill.app.ui.components.WordDrillBackdrop
import com.worddrill.app.ui.screens.LibraryScreen
import com.worddrill.app.ui.screens.MineScreen
import com.worddrill.app.ui.screens.PracticeScreen
import com.worddrill.app.ui.screens.ReviewScreen
import com.worddrill.app.ui.theme.WordDrillTheme
import com.worddrill.app.ui.theme.WordDrillThemeTokens

enum class MainTab(
    val route: String,
    val label: String,
    val iconRes: Int,
) {
    PRACTICE("practice", "练习", R.drawable.ic_nav_practice),
    REVIEW("review", "复习", R.drawable.ic_nav_review),
    LIBRARY("library", "词库", R.drawable.ic_nav_library),
    MINE("mine", "我的", R.drawable.ic_nav_mine),
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WordDrillApp
        val startRoute = resolveStartRoute(intent)

        setContent {
            val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(app.container))
            val settings by vm.settings.collectAsStateWithLifecycle()
            val state by vm.uiState.collectAsStateWithLifecycle()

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

            WordDrillTheme(themeMode = settings.themeMode) {
                WordDrillShell(
                    startRoute = startRoute,
                    vm = vm,
                    state = state,
                    settings = settings,
                )
            }
        }
    }

    private fun resolveStartRoute(intent: Intent?): String {
        if (intent == null) return MainTab.PRACTICE.route
        if (intent.getBooleanExtra(EXTRA_OPEN_REVIEW, false)) return MainTab.REVIEW.route
        val explicit = intent.getStringExtra(EXTRA_OPEN_ROUTE)
        if (explicit != null && MainTab.entries.any { it.route == explicit }) return explicit

        val target = intent.component?.className.orEmpty()
        return when {
            target.endsWith("DictionaryActivity") -> MainTab.LIBRARY.route
            target.endsWith("ReportActivity") -> MainTab.REVIEW.route
            else -> MainTab.PRACTICE.route
        }
    }

    companion object {
        const val EXTRA_OPEN_REVIEW = "open_review"
        const val EXTRA_OPEN_ROUTE = "open_route"
    }
}

@Composable
private fun WordDrillShell(
    startRoute: String,
    vm: MainViewModel,
    state: MainUiState,
    settings: com.worddrill.app.data.prefs.SettingsSnapshot,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: startRoute
    val snackbarHostState = remember { SnackbarHostState() }
    val p = WordDrillThemeTokens.palette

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

    WordDrillBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = p.glassCard,
                            tonalElevation = 0.dp,
                        ) {
                            MainTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentRoute == tab.route,
                                    onClick = { navigateTab(tab) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(tab.iconRes),
                                            contentDescription = tab.label,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    },
                                    label = { Text(tab.label, fontSize = 11.sp) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = p.brand,
                                        selectedTextColor = p.brand,
                                        indicatorColor = p.brandSoft,
                                        unselectedIconColor = p.textSecondary,
                                        unselectedTextColor = p.textSecondary,
                                    ),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = p.glassCard,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            MainTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = currentRoute == tab.route,
                                    onClick = { navigateTab(tab) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(tab.iconRes),
                                            contentDescription = tab.label,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    },
                                    label = { Text(tab.label, fontSize = 11.sp) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = p.brand,
                                        selectedTextColor = p.brand,
                                        indicatorColor = p.brandSoft,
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
                        ) {
                            composable(MainTab.PRACTICE.route) {
                                PracticeScreen(
                                    state = state,
                                    settings = settings,
                                    onSelectBook = vm::selectBook,
                                    onSelectMode = vm::selectMode,
                                    onStartDailyPack = {
                                        vm.showNotice("M1 里程碑将接入今日学习包答题引擎（共 ${state.dailyPack.total} 词）")
                                    },
                                    onStartPractice = {
                                        vm.showNotice("M1 里程碑将接入「${state.selectedMode.label}」答题引擎")
                                    },
                                )
                            }
                            composable(MainTab.REVIEW.route) {
                                ReviewScreen(
                                    state = state,
                                    onActionClick = vm::showNotice,
                                )
                            }
                            composable(MainTab.LIBRARY.route) {
                                LibraryScreen(
                                    state = state,
                                    settings = settings,
                                    onSelectBook = vm::selectBook,
                                    onSearchChange = vm::updateSearchQuery,
                                    onToggleStar = vm::toggleStar,
                                )
                            }
                            composable(MainTab.MINE.route) {
                                MineScreen(
                                    state = state,
                                    settings = settings,
                                    onSetAccent = vm::setAccent,
                                    onSetTheme = vm::setThemeMode,
                                    onSetDailyGoal = vm::setDailyGoal,
                                    onNotice = vm::showNotice,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
