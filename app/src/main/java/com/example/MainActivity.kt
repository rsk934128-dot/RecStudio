package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.AudioSourceOption
import com.example.model.CloudBackupConstants
import com.example.model.GifExportResult
import com.example.model.RecordedVideo
import com.example.model.RecordingStatus
import com.example.ui.MainViewModel
import com.example.ui.UiToastMessage
import com.example.ui.components.FloatingFacecamBubble
import com.example.ui.components.FloatingMagicBrushOverlay
import com.example.ui.components.VideoPlayerOverlay
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.RecStudioTheme
import com.example.util.stringsFor

private const val ROUTE_STUDIO = "studio"
private const val ROUTE_RECORDINGS = "recordings"
private const val ROUTE_SETTINGS = "settings"

private data class NavTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            val useDarkTheme = when (settings.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            RecStudioTheme(darkTheme = useDarkTheme) {
                RecStudioApp(
                    viewModel = viewModel,
                    onMoveToBackground = { moveTaskToBack(true) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecStudioApp(
    viewModel: MainViewModel,
    onMoveToBackground: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val status by viewModel.recordingStatus.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val isLoadingRecordings by viewModel.isLoadingRecordings.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val gifExportState by viewModel.gifExportState.collectAsStateWithLifecycle()
    val cloudUser by viewModel.cloudUser.collectAsStateWithLifecycle()
    val cloudBackups by viewModel.cloudBackups.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val isSigningIn by viewModel.isSigningIn.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.trySilentCloudSignIn(context)
    }

    val strings = remember(settings.language) { stringsFor(settings.language) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    var activePlayerVideo by remember { mutableStateOf<RecordedVideo?>(null) }
    var pendingCaptureAudioSource by remember { mutableStateOf(AudioSourceOption.MUTE) }
    var pendingToggleAudioSource by remember { mutableStateOf<AudioSourceOption?>(null) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasOverlayPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        )
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasOverlayPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                    Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val audioPermGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val effectiveAudio = if (pendingCaptureAudioSource != AudioSourceOption.MUTE && !audioPermGranted) {
                AudioSourceOption.MUTE
            } else {
                pendingCaptureAudioSource
            }
            viewModel.startRecordingService(result.resultCode, data, effectiveAudio)
            if (settings.minimizeOnStart) {
                onMoveToBackground()
            }
        } else {
            viewModel.notifyProjectionDenied()
        }
    }

    fun launchProjectionConsent(audioSource: AudioSourceOption) {
        pendingCaptureAudioSource = audioSource
        val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val desiredAudio = settings.audioSource
        val needsAudioPerm = desiredAudio != AudioSourceOption.MUTE
        val audioGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

        if (needsAudioPerm && !audioGranted) {
            viewModel.notifyMicDeniedFallback()
        }
        val effectiveAudio = if (needsAudioPerm && !audioGranted) AudioSourceOption.MUTE else desiredAudio
        launchProjectionConsent(audioSource = effectiveAudio)
    }

    val audioTogglePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val requested = pendingToggleAudioSource
        pendingToggleAudioSource = null
        if (granted && requested != null) {
            viewModel.setAudioSource(requested)
        } else {
            viewModel.setAudioSource(AudioSourceOption.MUTE)
            viewModel.notifyMicDeniedFallback()
        }
    }

    val cameraTogglePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            viewModel.setFacecamEnabled(true)
        } else {
            viewModel.setFacecamEnabled(false)
            viewModel.notifyCameraDenied()
        }
    }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            Settings.canDrawOverlays(context)
    }

    val watermarkImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.saveWatermarkImage(uri)
        }
    }

    fun startCaptureFlow() {
        val neededPermissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            neededPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (settings.audioSource != AudioSourceOption.MUTE &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            neededPermissions.add(Manifest.permission.RECORD_AUDIO)
        }

        if (neededPermissions.isNotEmpty()) {
            permissionsLauncher.launch(neededPermissions.toTypedArray())
        } else {
            launchProjectionConsent(audioSource = settings.audioSource)
        }
    }

    fun selectAudioOption(option: AudioSourceOption) {
        if (option != AudioSourceOption.MUTE &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingToggleAudioSource = option
            audioTogglePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            viewModel.setAudioSource(option)
        }
    }

    fun toggleFacecam(enabled: Boolean) {
        if (!enabled) {
            viewModel.setFacecamEnabled(false)
            return
        }
        val camGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        hasCameraPermission = camGranted
        if (camGranted) {
            viewModel.setFacecamEnabled(true)
        } else {
            cameraTogglePermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            runCatching { overlaySettingsLauncher.launch(intent) }
        }
    }

    fun shareVideo(video: RecordedVideo) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, video.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, strings.share))
    }

    fun shareGif(result: GifExportResult) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/gif"
            putExtra(Intent.EXTRA_STREAM, result.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, strings.gifShareButton))
    }

    LaunchedEffect(strings) {
        viewModel.uiMessages.collect { msg ->
            val text = when (msg) {
                UiToastMessage.Saved -> strings.savedToast
                UiToastMessage.EditedSaved -> strings.editedSavedToast
                UiToastMessage.GifSaved -> strings.gifSavedToast
                UiToastMessage.Deleted -> strings.deletedToast
                UiToastMessage.Renamed -> strings.renamedToast
                UiToastMessage.MicDenied -> strings.micPermissionDenied
                UiToastMessage.CameraDenied -> strings.cameraPermissionDenied
                UiToastMessage.ProjectionDenied -> strings.projectionDenied
                UiToastMessage.CloudSignedIn -> strings.cloudSignedInToast
                UiToastMessage.CloudSignedOut -> strings.cloudSignedOutToast
                is UiToastMessage.CloudBackupDone -> strings.cloudBackupDoneToast(msg.count)
                is UiToastMessage.CloudBackupSkippedLarge -> strings.cloudBackupSkippedLargeToast(msg.count)
                UiToastMessage.CloudRestored -> strings.cloudRestoreDoneToast
                UiToastMessage.CloudBackupDeleted -> strings.cloudBackupDeletedToast
                UiToastMessage.WatermarkImageSaved -> strings.watermarkImageSavedToast
                UiToastMessage.WatermarkImageError -> strings.watermarkImageErrorToast
                is UiToastMessage.Error -> "${strings.errorPrefix}${msg.detail}"
            }
            snackbarHostState.showSnackbar(text)
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val tabs = remember(strings) {
        listOf(
            NavTabItem(
                route = ROUTE_STUDIO,
                label = strings.tabStudio,
                selectedIcon = Icons.Rounded.Videocam,
                unselectedIcon = Icons.Outlined.Videocam,
                testTag = "nav_tab_studio"
            ),
            NavTabItem(
                route = ROUTE_RECORDINGS,
                label = strings.tabRecordings,
                selectedIcon = Icons.Rounded.VideoLibrary,
                unselectedIcon = Icons.Outlined.VideoLibrary,
                testTag = "nav_tab_recordings"
            ),
            NavTabItem(
                route = ROUTE_SETTINGS,
                label = strings.tabSettings,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_tab_settings"
            )
        )
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.RadioButtonChecked,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = strings.appTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = strings.studioSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        Surface(
                            onClick = { viewModel.toggleLanguage() },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("topbar_language_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = strings.languageLabel,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (settings.language == AppLanguage.BENGALI) "বাংলা" else "EN",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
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
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_STUDIO,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    composable(ROUTE_STUDIO) {
                        StudioScreen(
                            settings = settings,
                            status = status,
                            latestVideo = recordings.firstOrNull(),
                            strings = strings,
                            loadThumbnail = { uri -> viewModel.loadThumbnail(uri) },
                            onStartCapture = ::startCaptureFlow,
                            onStopCapture = { viewModel.stopRecording() },
                            onPauseCapture = { viewModel.pauseRecording() },
                            onResumeCapture = { viewModel.resumeRecording() },
                            onCancelCountdown = { viewModel.cancelCountdown() },
                            onSelectResolution = { viewModel.setResolution(it) },
                            onSelectFrameRate = { viewModel.setFrameRate(it) },
                            onSelectAudio = ::selectAudioOption,
                            onSelectOrientation = { viewModel.setOrientation(it) },
                            onToggleMagicBrush = { viewModel.setMagicBrushEnabled(it) },
                            onPlayVideo = { activePlayerVideo = it },
                            onViewAllRecordings = { navigateToTab(ROUTE_RECORDINGS) }
                        )
                    }

                    composable(ROUTE_RECORDINGS) {
                        RecordingsScreen(
                            recordings = recordings,
                            isLoading = isLoadingRecordings,
                            strings = strings,
                            gifExportState = gifExportState,
                            loadThumbnail = { uri -> viewModel.loadThumbnail(uri) },
                            onRefresh = { viewModel.refreshRecordings() },
                            onPlayVideo = { activePlayerVideo = it },
                            onShareVideo = ::shareVideo,
                            onRenameVideo = { video, newName -> viewModel.renameVideo(video, newName) },
                            onDeleteVideo = { video -> viewModel.deleteVideo(video) },
                            onExportGif = { video, config -> viewModel.exportVideoToGif(video, config) },
                            onCancelGifExport = { viewModel.cancelGifExport() },
                            onResetGifExport = { viewModel.resetGifExportState() },
                            onShareGif = ::shareGif,
                            onGoToStudio = { navigateToTab(ROUTE_STUDIO) }
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        val readyIds = remember(cloudBackups) {
                            cloudBackups.filter { it.status == "ready" }.map { it.id }.toSet()
                        }
                        val pendingBackupCount = remember(recordings, readyIds) {
                            recordings.count { video ->
                                video.sizeBytes in 1L..CloudBackupConstants.MAX_BACKUP_SIZE_BYTES &&
                                    viewModel.computeBackupId(video) !in readyIds
                            }
                        }
                        SettingsScreen(
                            settings = settings,
                            strings = strings,
                            hasCameraPermission = hasCameraPermission,
                            hasOverlayPermission = hasOverlayPermission,
                            onApplyQualityPreset = { viewModel.applyQualityPreset(it) },
                            onSelectResolution = { viewModel.setResolution(it) },
                            onSelectFrameRate = { viewModel.setFrameRate(it) },
                            onSelectBitrate = { viewModel.setBitrate(it) },
                            onSelectAudio = ::selectAudioOption,
                            onToggleFacecam = ::toggleFacecam,
                            onSelectFacecamFront = { viewModel.setFacecamUseFrontCamera(it) },
                            onSelectFacecamShape = { viewModel.setFacecamShape(it) },
                            onSelectFacecamSize = { viewModel.setFacecamSize(it) },
                            onRequestOverlayPermission = ::requestOverlayPermission,
                            onToggleMagicBrush = { viewModel.setMagicBrushEnabled(it) },
                            onSelectMagicBrushStyle = { viewModel.setMagicBrushStyle(it) },
                            onSelectOrientation = { viewModel.setOrientation(it) },
                            onSelectCountdown = { viewModel.setCountdown(it) },
                            onToggleMinimizeOnStart = { viewModel.setMinimizeOnStart(it) },
                            onSelectThemeMode = { viewModel.setThemeMode(it) },
                            onSelectLanguage = { viewModel.setLanguage(it) },
                            cloudUser = cloudUser,
                            cloudBackups = cloudBackups,
                            cloudSyncState = cloudSyncState,
                            isSigningIn = isSigningIn,
                            pendingBackupCount = pendingBackupCount,
                            onCloudSignIn = { viewModel.signInWithGoogle(context) },
                            onCloudSignOut = { viewModel.signOutFromCloud() },
                            onToggleAutoCloudSync = { viewModel.setAutoCloudSync(it) },
                            onBackupAllToCloud = { viewModel.syncAllEligibleRecordings() },
                            onRestoreCloudBackup = { viewModel.restoreCloudBackup(it) },
                            onDeleteCloudBackup = { viewModel.deleteCloudBackup(it) },
                            onToggleWatermark = { viewModel.setWatermarkEnabled(it) },
                            onSelectWatermarkMode = { viewModel.setWatermarkMode(it) },
                            onUpdateWatermarkText = { viewModel.setWatermarkText(it) },
                            onPickWatermarkImage = {
                                watermarkImagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onClearWatermarkImage = { viewModel.clearWatermarkImage() },
                            onSelectWatermarkStyle = { viewModel.setWatermarkTextStyle(it) },
                            onSelectWatermarkPosition = { viewModel.setWatermarkPosition(it) },
                            onSelectWatermarkSize = { viewModel.setWatermarkSize(it) },
                            onSelectWatermarkOpacity = { viewModel.setWatermarkOpacity(it) },
                            onToggleShakeToStop = { viewModel.setShakeToStopEnabled(it) },
                            onSelectShakeSensitivity = { viewModel.setShakeSensitivity(it) }
                        )
                    }
                }
            }
        }

        val systemOverlayActive = status !is RecordingStatus.Idle && hasOverlayPermission
        if (settings.magicBrushEnabled && activePlayerVideo == null && !systemOverlayActive) {
            FloatingMagicBrushOverlay(
                initialStyle = settings.magicBrushStyle,
                strings = strings,
                onStyleChanged = { viewModel.setMagicBrushStyle(it) }
            )
        }
        if (settings.facecamEnabled && hasCameraPermission && activePlayerVideo == null && !systemOverlayActive) {
            FloatingFacecamBubble(
                useFrontCamera = settings.facecamUseFrontCamera,
                shape = settings.facecamShape,
                sizeOption = settings.facecamSize,
                onFlipCamera = { viewModel.toggleFacecamCamera() },
                onDismiss = { viewModel.setFacecamEnabled(false) }
            )
        }

        activePlayerVideo?.let { playingVideo ->
            VideoPlayerOverlay(
                video = playingVideo,
                strings = strings,
                exportState = exportState,
                loadTimelineFrames = { uri, dur -> viewModel.loadTimelineFrames(uri, dur) },
                onClose = { activePlayerVideo = null },
                onShare = ::shareVideo,
                onExportTrimCrop = { source, startMs, endMs, cropRect, onDone ->
                    viewModel.exportEditedVideo(source, startMs, endMs, cropRect) { savedItem ->
                        if (savedItem != null) {
                            activePlayerVideo = savedItem
                        }
                        onDone(savedItem)
                    }
                },
                onCancelExport = { viewModel.cancelVideoExport() }
            )
        }
    }
}
