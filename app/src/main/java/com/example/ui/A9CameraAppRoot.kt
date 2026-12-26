package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.R
import com.example.data.local.CameraEntity
import com.example.ui.screens.AddEditCameraSheet
import com.example.ui.screens.CameraPlayerScreen
import com.example.ui.screens.CamerasScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.CameraPlayerViewModel
import com.example.ui.viewmodel.MainViewModel

private const val ROUTE_CAMERAS = "cameras"
private const val ROUTE_DISCOVER = "discover"
private const val ROUTE_GALLERY = "gallery"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_PLAYER = "player/{cameraId}"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val TopTabs = listOf(
    NavTab(ROUTE_CAMERAS, R.string.nav_cameras, Icons.Rounded.Videocam, Icons.Outlined.Videocam, "nav_cameras"),
    NavTab(ROUTE_DISCOVER, R.string.nav_discover, Icons.Rounded.Radar, Icons.Outlined.Radar, "nav_discover"),
    NavTab(ROUTE_GALLERY, R.string.nav_gallery, Icons.Rounded.Collections, Icons.Outlined.Collections, "nav_gallery"),
    NavTab(ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
)

@Composable
fun A9CameraAppRoot(
    container: AppContainer,
    mainViewModel: MainViewModel,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showChrome = currentRoute in TopTabs.map { it.route }

    val cameras by mainViewModel.cameras.collectAsStateWithLifecycle()
    val mediaItems by mainViewModel.mediaItems.collectAsStateWithLifecycle()
    val discoveryState by mainViewModel.discoveryState.collectAsStateWithLifecycle()
    val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var editingCamera by remember { mutableStateOf<CameraEntity?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        mainViewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val navHost: @Composable (Modifier) -> Unit = { mod ->
            NavHost(
                navController = navController,
                startDestination = ROUTE_CAMERAS,
                modifier = mod,
            ) {
                composable(ROUTE_CAMERAS) {
                    CamerasScreen(
                        cameras = cameras,
                        mediaCount = mediaItems.size,
                        onOpenCamera = { id -> navController.navigate("player/$id") },
                        onAddCamera = {
                            editingCamera = null
                            showAddSheet = true
                        },
                        onEditCamera = { cam ->
                            editingCamera = cam
                            showAddSheet = true
                        },
                        onDeleteCamera = { id -> mainViewModel.deleteCamera(id) },
                        onGoDiscover = {
                            navController.navigate(ROUTE_DISCOVER) {
                                popUpTo(ROUTE_CAMERAS) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }

                composable(ROUTE_DISCOVER) {
                    DiscoverScreen(
                        state = discoveryState,
                        onBridgeTargetChange = { h, p -> mainViewModel.updateBridgeTarget(h, p) },
                        onStartFullScan = { mainViewModel.startFullScan() },
                        onScanBridgeOnly = { mainViewModel.scanBridgeOnly() },
                        onStopScan = { mainViewModel.stopScan() },
                        onImportDevice = { mainViewModel.importDiscoveredDevice(it) },
                        onClearLogs = { mainViewModel.clearDiscoveryLogs() },
                        onRefreshIp = { mainViewModel.refreshLocalIp() },
                    )
                }

                composable(ROUTE_GALLERY) {
                    GalleryScreen(
                        items = mediaItems,
                        onDelete = { mainViewModel.deleteMedia(it) },
                        onClearAll = { mainViewModel.clearAllMedia() },
                        getShareUri = { path -> mainViewModel.getShareUri(path) },
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        prefs = prefs,
                        onThemeChange = { mainViewModel.setThemeMode(it) },
                        onOsdChange = { mainViewModel.setShowOsd(it) },
                        onTimestampChange = { mainViewModel.setShowTimestamp(it) },
                        onKeepScreenOnChange = { mainViewModel.setKeepScreenOn(it) },
                        onAutoReconnectChange = { mainViewModel.setAutoReconnectSec(it) },
                        onMotionSensitivityChange = { mainViewModel.setMotionSensitivity(it) },
                        onMotionAutoSnapshotChange = { mainViewModel.setMotionAutoSnapshot(it) },
                        onSaveToGalleryChange = { mainViewModel.setSaveToGallery(it) },
                        onBurstIntervalChange = { mainViewModel.setBurstIntervalMs(it) },
                        onSnapshotPollingChange = { mainViewModel.setSnapshotPollingMs(it) },
                        onDefaultBridgePortChange = { mainViewModel.setDefaultBridgePort(it) },
                    )
                }

                composable(
                    route = ROUTE_PLAYER,
                    arguments = listOf(navArgument("cameraId") { type = NavType.LongType }),
                ) { entry ->
                    val cameraId = entry.arguments?.getLong("cameraId") ?: -1L
                    val playerVm: CameraPlayerViewModel = viewModel(
                        key = "player_$cameraId",
                        factory = CameraPlayerViewModel.Factory(
                            cameraId = cameraId,
                            repository = container.cameraRepository,
                            settingsStore = container.settingsDataStore,
                            engine = container.protocolEngine,
                        ),
                    )
                    CameraPlayerScreen(
                        viewModel = playerVm,
                        onBack = { navController.popBackStack() },
                        onEditCamera = { cam ->
                            editingCamera = cam
                            showAddSheet = true
                        },
                    )
                }
            }
        }

        val navigateTab: (String) -> Unit = { route ->
            if (currentRoute != route) {
                navController.navigate(route) {
                    popUpTo(ROUTE_CAMERAS) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (showChrome && useRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                    navHost(Modifier.weight(1f).fillMaxSize())
                }
            } else {
                navHost(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }

    if (showAddSheet) {
        AddEditCameraSheet(
            initialCamera = editingCamera,
            defaultBridgePort = prefs.defaultBridgePort,
            onSave = { entity ->
                mainViewModel.saveCamera(entity)
                showAddSheet = false
                editingCamera = null
            },
            onDismiss = {
                showAddSheet = false
                editingCamera = null
            },
        )
    }
}
