package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.AppRoutes
import com.example.service.DubbingService
import com.example.ui.AppContainer
import com.example.ui.ClipTranslatorViewModel
import com.example.ui.MainViewModel
import com.example.ui.screens.ClipsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveScreen
import com.example.ui.screens.VoiceScreen
import com.example.ui.theme.LiveHindiDubbingTheme

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val StudioDestinations = listOf(
    NavDestination(AppRoutes.LIVE, R.string.nav_live, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_live"),
    NavDestination(AppRoutes.CLIPS, R.string.nav_clips, Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_clips"),
    NavDestination(AppRoutes.VOICE, R.string.nav_voice, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_voice"),
    NavDestination(AppRoutes.HISTORY, R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "nav_history")
)

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        container = AppContainer(applicationContext)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            LiveHindiDubbingTheme {
                val mainViewModel: MainViewModel = viewModel(
                    factory = MainViewModel.Factory(
                        repository = container.repository,
                        dubbingEngine = container.dubbingEngine
                    )
                )
                val clipViewModel: ClipTranslatorViewModel = viewModel(
                    factory = ClipTranslatorViewModel.Factory(
                        translator = container.translator,
                        repository = container.repository,
                        dubbingEngine = container.dubbingEngine
                    )
                )
                LiveHindiDubbingApp(
                    mainViewModel = mainViewModel,
                    clipViewModel = clipViewModel
                )
            }
        }
    }

    override fun onDestroy() {
        container.dubbingEngine.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun LiveHindiDubbingApp(
    mainViewModel: MainViewModel,
    clipViewModel: ClipTranslatorViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.LIVE

    val liveState by mainViewModel.liveState.collectAsStateWithLifecycle()
    val voiceSettings by mainViewModel.voiceSettings.collectAsStateWithLifecycle()
    val permissions by mainViewModel.permissions.collectAsStateWithLifecycle()
    val hindiVoiceAvailable by mainViewModel.hindiVoiceAvailable.collectAsStateWithLifecycle()
    val isPreviewSpeaking by mainViewModel.isPreviewSpeaking.collectAsStateWithLifecycle()
    val history by mainViewModel.filteredHistory.collectAsStateWithLifecycle()
    val historyQuery by mainViewModel.historyQuery.collectAsStateWithLifecycle()
    val selectedSessionId by mainViewModel.selectedSessionId.collectAsStateWithLifecycle()
    val clipUiState by clipViewModel.uiState.collectAsStateWithLifecycle()

    var showOverlayDialog by remember { mutableStateOf(false) }

    // Refresh permissions every time the user returns from system settings or dialogs
    DisposableEffect(lifecycleOwner) {
        mainViewModel.refreshPermissions(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mainViewModel.refreshPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val startIntent = DubbingService.createStartIntent(context, result.resultCode, data)
            ContextCompat.startForegroundService(context, startIntent)
        }
    }

    val launchMediaProjection = {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    val recordAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        mainViewModel.refreshPermissions(context)
        if (granted && Settings.canDrawOverlays(context)) {
            launchMediaProjection()
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        mainViewModel.refreshPermissions(context)
    }

    val openOverlaySettings = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        context.startActivity(intent)
    }

    val handleStartOrStop: () -> Unit = {
        if (liveState.isRunning) {
            context.startService(DubbingService.createActionIntent(context, DubbingService.ACTION_STOP))
        } else {
            mainViewModel.refreshPermissions(context)
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context) -> {
                    showOverlayDialog = true
                }
                !permissions.hasRecordAudio -> {
                    recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissions.hasNotifications -> {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                else -> launchMediaProjection()
            }
        }
    }

    if (showOverlayDialog) {
        AlertDialog(
            onDismissRequest = { showOverlayDialog = false },
            title = { Text(stringResource(R.string.perm_dialog_overlay_title)) },
            text = { Text(stringResource(R.string.perm_dialog_overlay_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showOverlayDialog = false
                        openOverlaySettings()
                    },
                    modifier = Modifier.testTag("open_overlay_settings_button")
                ) {
                    Text(stringResource(R.string.perm_dialog_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverlayDialog = false }) {
                    Text(stringResource(R.string.perm_dialog_cancel))
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        StudioDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(AppRoutes.LIVE) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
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
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        StudioDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(AppRoutes.LIVE) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.LIVE,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AppRoutes.LIVE) {
                        LiveScreen(
                            liveState = liveState,
                            voiceSettings = voiceSettings,
                            permissions = permissions,
                            onStartOrStop = handleStartOrStop,
                            onTogglePause = {
                                context.startService(
                                    DubbingService.createActionIntent(context, DubbingService.ACTION_TOGGLE_PAUSE)
                                )
                            },
                            onToggleMute = {
                                mainViewModel.updateSettings { it.copy(muteDubbingVoice = !it.muteDubbingVoice) }
                            },
                            onToggleCaptions = {
                                mainViewModel.updateSettings { it.copy(showFloatingCaptions = !it.showFloatingCaptions) }
                            },
                            onRequestOverlayPermission = {
                                if (!permissions.hasOverlay) showOverlayDialog = true
                            },
                            onRequestAudioPermission = {
                                if (!permissions.hasRecordAudio) {
                                    recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissions.hasNotifications) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onDismissError = { mainViewModel.dismissLiveError() }
                        )
                    }

                    composable(AppRoutes.CLIPS) {
                        ClipsScreen(
                            uiState = clipUiState,
                            onPickMedia = { uri, fallbackMime ->
                                clipViewModel.translateUri(context, uri, fallbackMime)
                            },
                            onPlayAll = { clipViewModel.playAllSegments() },
                            onPlaySegment = { index -> clipViewModel.playSingleSegment(index) },
                            onStopPlayback = { clipViewModel.stopPlayback() },
                            onReset = { clipViewModel.reset() }
                        )
                    }

                    composable(AppRoutes.VOICE) {
                        VoiceScreen(
                            settings = voiceSettings,
                            hindiVoiceAvailable = hindiVoiceAvailable,
                            isPreviewSpeaking = isPreviewSpeaking,
                            onUpdateSettings = { transform -> mainViewModel.updateSettings(transform) },
                            onPreviewVoice = { sample -> mainViewModel.previewHindiVoice(sample) },
                            onStopPreview = { mainViewModel.stopSpeaking() }
                        )
                    }

                    composable(AppRoutes.HISTORY) {
                        HistoryScreen(
                            sessions = history,
                            query = historyQuery,
                            selectedSessionId = selectedSessionId,
                            onQueryChange = { mainViewModel.setHistoryQuery(it) },
                            onSelectSession = { mainViewModel.selectSession(it) },
                            onSpeakLine = { mainViewModel.speakLine(it) },
                            onDeleteSession = { mainViewModel.deleteSession(it) }
                        )
                    }
                }
            }
        }
    }
}
