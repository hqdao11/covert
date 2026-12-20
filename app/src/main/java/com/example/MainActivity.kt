package com.example

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.OutputFormat
import com.example.ui.components.FormatPickerBottomSheet
import com.example.ui.screens.ConvertStudioScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MonoConvertTheme
import com.example.ui.theme.ThemeMode
import com.example.util.FileUtils
import com.example.util.QuickNotificationHelper
import com.example.viewmodel.AppTab
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            MonoConvertTheme(themeMode = prefs.themeMode) {
                MonoConvertApp(viewModel = viewModel)
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun MonoConvertApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val selectedFile by viewModel.selectedFile.collectAsStateWithLifecycle()
    val pendingFileForSheet by viewModel.pendingFileForSheet.collectAsStateWithLifecycle()
    val pendingFormatsForSheet by viewModel.pendingFormatsForSheet.collectAsStateWithLifecycle()
    val availableFormats by viewModel.availableFormats.collectAsStateWithLifecycle()
    val targetFormat by viewModel.targetFormat.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val conversionState by viewModel.conversionState.collectAsStateWithLifecycle()
    val videoPreviewFrame by viewModel.videoPreviewFrame.collectAsStateWithLifecycle()
    val allHistory by viewModel.allHistory.collectAsStateWithLifecycle()
    val filteredHistory by viewModel.filteredHistory.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val historySearch by viewModel.historySearch.collectAsStateWithLifecycle()
    val cacheSize by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val systemDark = isSystemInDarkTheme()
    val isCurrentlyDark = when (prefs.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    LaunchedEffect(snackbarMsg) {
        val msg = snackbarMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    LaunchedEffect(prefs.quickNotificationEnabled) {
        if (prefs.quickNotificationEnabled && QuickNotificationHelper.hasNotificationPermission(context)) {
            QuickNotificationHelper.showQuickLaunchNotification(context)
        } else if (!prefs.quickNotificationEnabled) {
            QuickNotificationHelper.cancelQuickLaunchNotification(context)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setQuickNotificationEnabled(true)
            QuickNotificationHelper.showQuickLaunchNotification(context)
            viewModel.showMessage("Đã ghim biểu tượng covert lên thanh thông báo")
        } else {
            viewModel.setQuickNotificationEnabled(false)
            viewModel.showMessage("Cần cấp quyền thông báo để ghim lối tắt")
        }
    }

    val singleFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.handlePickedUris(listOf(uri))
        }
    }

    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.handlePickedUris(uris)
        }
    }

    val destinations = remember {
        listOf(
            NavDestination(
                tab = AppTab.CONVERT,
                labelRes = R.string.nav_convert,
                selectedIcon = Icons.Rounded.SwapHoriz,
                unselectedIcon = Icons.Outlined.SwapHoriz,
                testTag = "nav_convert"
            ),
            NavDestination(
                tab = AppTab.HISTORY,
                labelRes = R.string.nav_history,
                selectedIcon = Icons.Rounded.History,
                unselectedIcon = Icons.Outlined.History,
                testTag = "nav_history"
            ),
            NavDestination(
                tab = AppTab.SETTINGS,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings"
            )
        )
    }

    val inStudio = currentTab == AppTab.CONVERT && selectedFile != null

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                }
            },
            bottomBar = {
                if (!useRail && !inStudio) {
                    MonoBottomBar(
                        destinations = destinations,
                        currentTab = currentTab,
                        onSelect = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !inStudio) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outline)
                }

                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = Pair(currentTab, selectedFile != null),
                        transitionSpec = {
                            val enteringStudio = !initialState.second && targetState.second && targetState.first == AppTab.CONVERT
                            val leavingStudio = initialState.second && !targetState.second && initialState.first == AppTab.CONVERT
                            when {
                                enteringStudio -> {
                                    (slideInHorizontally(
                                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                                        initialOffsetX = { it / 5 }
                                    ) + fadeIn(tween(220))) togetherWith fadeOut(tween(140))
                                }
                                leavingStudio -> {
                                    fadeIn(tween(200)) togetherWith (slideOutHorizontally(
                                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                                        targetOffsetX = { it / 5 }
                                    ) + fadeOut(tween(180)))
                                }
                                else -> {
                                    (fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.985f, animationSpec = tween(210))) togetherWith
                                        fadeOut(tween(130))
                                }
                            }
                        },
                        label = "main_content"
                    ) { (tab, hasFile) ->
                        when {
                            tab == AppTab.CONVERT && hasFile && selectedFile != null -> {
                                ConvertStudioScreen(
                                    file = selectedFile!!,
                                    availableFormats = availableFormats,
                                    targetFormat = targetFormat,
                                    options = options,
                                    conversionState = conversionState,
                                    videoPreviewFrame = videoPreviewFrame,
                                    onBack = { viewModel.closeStudio() },
                                    onChangeFile = {
                                        singleFilePicker.launch(arrayOf("video/*", "image/*", "audio/*"))
                                    },
                                    onSelectFormat = viewModel::selectTargetFormat,
                                    onUpdateOptions = viewModel::updateOptions,
                                    onSeekVideoPreview = { ms ->
                                        viewModel.loadVideoPreviewFrame(selectedFile!!.primaryUri, ms)
                                    },
                                    onStartConvert = viewModel::startConversion,
                                    onCancelConvert = viewModel::cancelConversion,
                                    onRetry = viewModel::startConversion,
                                    onSaveToDevice = viewModel::saveResultToPublicStorage,
                                    onShare = { res ->
                                        FileUtils.shareFile(context, res.outputPath, res.targetFormat.mimeType)
                                    },
                                    onOpen = { res ->
                                        val opened = FileUtils.openFile(context, res.outputPath, res.targetFormat.mimeType)
                                        if (!opened) viewModel.showMessage("Không tìm thấy ứng dụng để mở tệp này.")
                                    },
                                    onConvertAnother = {
                                        viewModel.closeStudio()
                                    }
                                )
                            }

                            tab == AppTab.CONVERT -> {
                                HomeScreen(
                                    recentHistory = allHistory,
                                    onPickAnyFile = {
                                        singleFilePicker.launch(arrayOf("video/*", "image/*", "audio/*"))
                                    },
                                    onPickMultiImageGif = {
                                        multiImagePicker.launch(arrayOf("image/*"))
                                    },
                                    onToggleTheme = { viewModel.toggleQuickTheme(isCurrentlyDark) },
                                    onSeeAllHistory = { viewModel.selectTab(AppTab.HISTORY) },
                                    onHistoryItemClick = { item ->
                                        val fmt = OutputFormat.fromExtension(item.targetExtension)
                                        val opened = FileUtils.openFile(context, item.outputPath, fmt.mimeType)
                                        if (!opened) {
                                            viewModel.showMessage("Không tìm thấy tệp hoặc ứng dụng mở phù hợp.")
                                        }
                                    }
                                )
                            }

                            tab == AppTab.HISTORY -> {
                                HistoryScreen(
                                    items = filteredHistory,
                                    activeFilter = historyFilter,
                                    searchQuery = historySearch,
                                    onFilterChange = viewModel::setHistoryFilter,
                                    onSearchChange = viewModel::setHistorySearch,
                                    onOpenItem = { item ->
                                        val fmt = OutputFormat.fromExtension(item.targetExtension)
                                        val opened = FileUtils.openFile(context, item.outputPath, fmt.mimeType)
                                        if (!opened) {
                                            viewModel.showMessage("Không tìm thấy tệp hoặc ứng dụng mở phù hợp.")
                                        }
                                    },
                                    onShareItem = { item ->
                                        val fmt = OutputFormat.fromExtension(item.targetExtension)
                                        FileUtils.shareFile(context, item.outputPath, fmt.mimeType)
                                    },
                                    onDeleteItem = viewModel::deleteHistoryItem,
                                    onClearAll = viewModel::clearAllHistory
                                )
                            }

                            tab == AppTab.SETTINGS -> {
                                LaunchedEffect(Unit) { viewModel.refreshCacheSize() }
                                SettingsScreen(
                                    prefs = prefs,
                                    cacheSizeBytes = cacheSize,
                                    onThemeChange = viewModel::setThemeMode,
                                    onDefaultImageQualityChange = viewModel::setDefaultImageQuality,
                                    onDefaultMp3BitrateChange = viewModel::setDefaultMp3Bitrate,
                                    onAutoSaveChange = viewModel::setAutoSave,
                                    onQuickNotificationChange = { enabled ->
                                        if (!enabled) {
                                            viewModel.setQuickNotificationEnabled(false)
                                            QuickNotificationHelper.cancelQuickLaunchNotification(context)
                                        } else if (QuickNotificationHelper.hasNotificationPermission(context)) {
                                            viewModel.setQuickNotificationEnabled(true)
                                            QuickNotificationHelper.showQuickLaunchNotification(context)
                                            viewModel.showMessage("Đã ghim biểu tượng covert lên thanh thông báo")
                                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    onAddQuickTile = {
                                        val launched = QuickNotificationHelper.requestAddQuickTile(context) { msg ->
                                            viewModel.showMessage(msg)
                                        }
                                        if (!launched) {
                                            viewModel.showMessage("Vuốt thanh trạng thái, chọn Sửa và kéo ô covert vào để dùng nhanh")
                                        }
                                    },
                                    onClearCache = viewModel::clearTempCache
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Show format selection sheet right after user picks a file
    pendingFileForSheet?.let { fileInfo ->
        FormatPickerBottomSheet(
            file = fileInfo,
            formats = pendingFormatsForSheet,
            onSelectFormat = { chosen ->
                viewModel.confirmSheetFormat(chosen)
            },
            onDismiss = {
                viewModel.dismissFormatSheet()
            }
        )
    }
}

@Composable
private fun MonoBottomBar(
    destinations: List<NavDestination>,
    currentTab: AppTab,
    onSelect: (AppTab) -> Unit
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            tonalElevation = 0.dp
        ) {
            destinations.forEach { dest ->
                val selected = currentTab == dest.tab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(dest.tab) },
                    icon = {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = stringResource(dest.labelRes)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(dest.labelRes),
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                        selectedTextColor = MaterialTheme.colorScheme.onBackground,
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
