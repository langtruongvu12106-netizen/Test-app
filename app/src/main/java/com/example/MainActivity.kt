package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.resolveAppStrings
import com.example.ui.navigation.GuideRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ScreenTransTheme
import com.example.ui.viewmodel.MainViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ScreenTransRoot()
        }
    }
}

private data class NavDestinationItem(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTransRoot(
    viewModel: MainViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val historyItems by viewModel.historyItems.collectAsStateWithLifecycle()
    val historyQuery by viewModel.historySearchQuery.collectAsStateWithLifecycle()

    val strings = resolveAppStrings(uiState.settings.appLanguage)

    ScreenTransTheme(
        themeMode = uiState.settings.themeMode,
        dynamicColor = uiState.settings.dynamicColor,
        amoledBlack = uiState.settings.amoledBlack,
        fontOption = uiState.settings.overlayFont
    ) {
        CompositionLocalProvider(LocalAppStrings provides strings) {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = backStackEntry?.destination

            val overlayPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                viewModel.refreshPermissions(context)
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) {
                viewModel.refreshPermissions(context)
            }

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions(context)
            }

            val navItems = listOf(
                NavDestinationItem(
                    route = HomeRoute,
                    label = strings.navTranslate,
                    selectedIcon = Icons.Filled.Translate,
                    unselectedIcon = Icons.Outlined.Translate,
                    testTag = "nav_home"
                ),
                NavDestinationItem(
                    route = HistoryRoute,
                    label = strings.navHistory,
                    selectedIcon = Icons.Filled.History,
                    unselectedIcon = Icons.Outlined.History,
                    testTag = "nav_history"
                ),
                NavDestinationItem(
                    route = SettingsRoute,
                    label = strings.navSettings,
                    selectedIcon = Icons.Filled.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    testTag = "nav_settings"
                ),
                NavDestinationItem(
                    route = GuideRoute,
                    label = strings.navGuide,
                    selectedIcon = Icons.Filled.MenuBook,
                    unselectedIcon = Icons.Outlined.MenuBook,
                    testTag = "nav_guide"
                )
            )

            val navigateSingleTop: (Any) -> Unit = { route ->
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            val requestOverlay: () -> Unit = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                overlayPermissionLauncher.launch(intent)
            }

            val requestNotification: () -> Unit = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    text = strings.appName,
                                    style = MaterialTheme.typography.titleLarge
                                )
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar(
                                modifier = Modifier.navigationBarsPadding()
                            ) {
                                navItems.forEach { item ->
                                    val selected = currentDestination?.hasRoute(item.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateSingleTop(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavRail) {
                            NavigationRail {
                                navItems.forEach { item ->
                                    val selected = currentDestination?.hasRoute(item.route::class) == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateSingleTop(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            NavHost(
                                navController = navController,
                                startDestination = HomeRoute,
                                enterTransition = {
                                    fadeIn(animationSpec = tween(220)) +
                                        slideInHorizontally(animationSpec = tween(220)) { it / 16 }
                                },
                                exitTransition = {
                                    fadeOut(animationSpec = tween(180)) +
                                        slideOutHorizontally(animationSpec = tween(180)) { -it / 16 }
                                },
                                popEnterTransition = {
                                    fadeIn(animationSpec = tween(220))
                                },
                                popExitTransition = {
                                    fadeOut(animationSpec = tween(180))
                                }
                            ) {
                                composable<HomeRoute> {
                                    HomeScreen(
                                        uiState = uiState,
                                        onToggleBubble = { viewModel.toggleFloatingBubble(context) },
                                        onQuickCapture = { viewModel.triggerQuickCapture(context) },
                                        onClearOverlay = { viewModel.clearOverlay(context) },
                                        onRequestOverlayPermission = requestOverlay,
                                        onRequestNotificationPermission = requestNotification,
                                        onSelectMode = { viewModel.selectTranslationMode(it) },
                                        onSelectSourceLanguage = { viewModel.setSourceLanguage(it) },
                                        onSelectTargetLanguage = { viewModel.setTargetLanguage(it) },
                                        onSwapLanguages = { viewModel.swapSourceAndTarget() }
                                    )
                                }
                                composable<HistoryRoute> {
                                    HistoryScreen(
                                        items = historyItems,
                                        searchQuery = historyQuery,
                                        saveHistoryEnabled = uiState.settings.saveHistoryEnabled,
                                        onSearchQueryChange = { viewModel.updateHistorySearchQuery(it) },
                                        onDeleteItem = { viewModel.deleteHistoryItem(it) },
                                        onClearAll = { viewModel.clearAllHistory() }
                                    )
                                }
                                composable<SettingsRoute> {
                                    SettingsScreen(
                                        uiState = uiState,
                                        onAppLanguageChange = { viewModel.setAppLanguage(it) },
                                        onSourceLanguageChange = { viewModel.setSourceLanguage(it) },
                                        onTargetLanguageChange = { viewModel.setTargetLanguage(it) },
                                        onOcrScriptChange = { viewModel.setOcrScript(it) },
                                        onDownloadPack = { viewModel.downloadLanguagePack(it) },
                                        onDeletePack = { viewModel.deleteLanguagePack(it) },
                                        onRefreshPacks = { viewModel.refreshOfflineModels() },
                                        onThemeModeChange = { viewModel.setThemeMode(it) },
                                        onDynamicColorChange = { viewModel.setDynamicColor(it) },
                                        onAmoledBlackChange = { viewModel.setAmoledBlack(it) },
                                        onOpacityChange = { viewModel.setOverlayOpacity(it) },
                                        onOverlayFontSizeScaleChange = { viewModel.setOverlayFontSizeScale(it) },
                                        onOverlayFontChange = { viewModel.setOverlayFont(it) },
                                        onOverlayColorPresetChange = { viewModel.setOverlayColorPreset(it) },
                                        onAdaptiveContrastChange = { viewModel.setAdaptiveContrast(it) },
                                        onBubbleSizeChange = { viewModel.setBubbleSize(it) },
                                        onBubbleOpacityChange = { viewModel.setBubbleOpacity(it) },
                                        onBubbleDefaultPosChange = { viewModel.setBubbleDefaultPosition(it) },
                                        onBubbleAutoHideChange = { viewModel.setBubbleAutoHide(it) },
                                        onBubbleSnapEdgeChange = { viewModel.setBubbleSnapToEdge(it) },
                                        onTranslationModeChange = { viewModel.selectTranslationMode(it) },
                                        onContinuousIntervalChange = { viewModel.setContinuousIntervalMs(it) },
                                        onBatterySaverDiffChange = { viewModel.setBatterySaverFrameDiff(it) },
                                        onMinTextLengthChange = { viewModel.setMinTextLength(it) },
                                        onEngineModeChange = { viewModel.setEngineMode(it) },
                                        onSaveHistoryChange = { viewModel.setSaveHistoryEnabled(it) },
                                        onNavigateToHistory = { navigateSingleTop(HistoryRoute) },
                                        onToggleExcludedPackage = { viewModel.toggleExcludedPackage(it) },
                                        onNavigateToGuide = { navigateSingleTop(GuideRoute) },
                                        onExportLogs = {
                                            val shareIntent = viewModel.createExportLogsIntent(context)
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, strings.settingExportLogs)
                                            )
                                        }
                                    )
                                }
                                composable<GuideRoute> {
                                    GuideScreen()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
