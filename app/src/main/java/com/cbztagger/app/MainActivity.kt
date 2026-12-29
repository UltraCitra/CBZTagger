package com.cbztagger.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.cbztagger.app.data.AppIconHelper
import com.cbztagger.app.data.AppLocaleHelper
import com.cbztagger.app.data.AppTheme
import com.cbztagger.app.ui.ActiveScreen
import com.cbztagger.app.ui.BatchFailureSummary
import com.cbztagger.app.ui.MainViewModel
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkPageTurnDispatcher
import com.cbztagger.app.ui.components.LocalEInkPageTurnDispatcher
import com.cbztagger.app.ui.ProgressState
import com.cbztagger.app.ui.dialogs.ExternalImportDialog
import com.cbztagger.app.ui.dialogs.IntegrityCheckResultDialog
import com.cbztagger.app.ui.screens.EditorScreen
import com.cbztagger.app.ui.screens.LibraryScreen
import com.cbztagger.app.ui.screens.SeriesScreen
import com.cbztagger.app.ui.screens.SettingsScreen
import com.cbztagger.app.ui.theme.ComicTagTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val eInkPageTurnDispatcher = EInkPageTurnDispatcher()
    private var activeLocalizedResources: Resources? = null
    internal var isExternalPickerActive: Boolean = false

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (eInkPageTurnDispatcher.hasActiveHandler) {
            val isDpad = event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
            val isPrevKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
                event.keyCode == KeyEvent.KEYCODE_PAGE_UP ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP
            val isNextKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
                event.keyCode == KeyEvent.KEYCODE_PAGE_DOWN ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
            if (isPrevKey || isNextKey) {
                val textInputActive = isDpad &&
                    (getSystemService(InputMethodManager::class.java)?.isAcceptingText == true)
                if (!textInputActive) {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        if (isPrevKey) {
                            eInkPageTurnDispatcher.dispatchPrev()
                        } else {
                            eInkPageTurnDispatcher.dispatchNext()
                        }
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleHelper.wrapContext(newBase))
    }

    override fun getResources(): Resources {
        return activeLocalizedResources ?: super.getResources()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        activeLocalizedResources = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val savedSettings = viewModel.uiState.value.settings
        val savedTheme = savedSettings.appTheme
        val systemNightNow = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val initialDark = if (savedSettings.eInkMode) {
            savedTheme == AppTheme.DARK
        } else {
            when (savedTheme) {
                AppTheme.LIGHT -> false
                AppTheme.DARK -> true
                else -> systemNightNow
            }
        }
        val initialBarStyle = if (initialDark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = initialBarStyle,
            navigationBarStyle = initialBarStyle,
        )

        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val baseConfig = LocalConfiguration.current
            val localizedContext = remember(baseConfig, state.settings.appLanguage) {
                AppLocaleHelper.createLocalizedContext(
                    base = this@MainActivity,
                    baseConfig = baseConfig,
                    languageCode = state.settings.appLanguage,
                ).also { activeLocalizedResources = it.resources }
            }
            val systemDark = isSystemInDarkTheme()
            val eInkMode = state.settings.eInkMode
            val useDarkTheme = if (eInkMode) {
                state.settings.appTheme == AppTheme.DARK
            } else {
                when (state.settings.appTheme) {
                    AppTheme.LIGHT -> false
                    AppTheme.DARK -> true
                    else -> systemDark
                }
            }
            val view = LocalView.current
            LaunchedEffect(useDarkTheme, eInkMode) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDarkTheme
                controller.isAppearanceLightNavigationBars = !useDarkTheme
            }
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
                LocalEInkPageTurnDispatcher provides eInkPageTurnDispatcher,
            ) {
                ComicTagTheme(darkTheme = useDarkTheme, eInkMode = eInkMode) {
                    ComicTagApp(viewModel = viewModel, activity = this@MainActivity)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isExternalPickerActive = false
    }

    override fun onStop() {
        super.onStop()
        if (isExternalPickerActive) return
        val settings = viewModel.uiState.value.settings
        AppLocaleHelper.syncSystemLocaleManager(
            applicationContext,
            settings.appLanguage,
        )
        runCatching {
            AppIconHelper.syncLauncherIcon(applicationContext, settings.eInkMode)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                viewModel.openSingleFromIntent(uri)
            }
        }
    }
}

@Composable
private fun ComicTagApp(viewModel: MainViewModel, activity: Activity) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val libraryListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var eInkLibraryPage by rememberSaveable { mutableIntStateOf(0) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var showUnsavedExitConfirm by remember { mutableStateOf(false) }

    val handleEditorBack: () -> Unit = {
        val ed = state.editor
        if (ed != null && ed.hasUnsavedChanges) {
            showUnsavedExitConfirm = true
        } else {
            viewModel.navigateTo(state.editorReturnScreen)
        }
    }

    BackHandler(enabled = !showExitConfirm && !showUnsavedExitConfirm) {
        when {
            state.progress != null -> {
                // Ignore back press while file I/O is in progress
            }
            state.screen == ActiveScreen.EDITOR -> {
                handleEditorBack()
            }
            state.screen == ActiveScreen.SERIES -> {
                if (state.currentSeriesName != null) {
                    viewModel.closeSeriesDetail()
                } else {
                    viewModel.navigateTo(ActiveScreen.LIBRARY)
                }
            }
            state.screen != ActiveScreen.LIBRARY -> {
                viewModel.navigateTo(ActiveScreen.LIBRARY)
            }
            state.isSelectionMode -> {
                viewModel.clearSelection()
            }
            !state.settings.flattenLibraryList && state.currentLibraryFolder.isNotEmpty() -> {
                if (viewModel.navigateLibraryUp()) {
                    eInkLibraryPage = 0
                    coroutineScope.launch { libraryListState.scrollToItem(0) }
                }
            }
            else -> {
                showExitConfirm = true
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        (activity as? MainActivity)?.isExternalPickerActive = false
        if (treeUri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }
            viewModel.openFolder(treeUri)
        }
    }

    val filesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        (activity as? MainActivity)?.isExternalPickerActive = false
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            viewModel.openSingleFile(uri)
        }
    }

    var openImportDialogAfterPick by remember { mutableStateOf(false) }

    val externalFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        (activity as? MainActivity)?.isExternalPickerActive = false
        val shouldOpenDialog = openImportDialogAfterPick
        openImportDialogAfterPick = false
        if (treeUri != null) {
            val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val tookRw = runCatching {
                context.contentResolver.takePersistableUriPermission(treeUri, rwFlags)
            }.isSuccess
            if (!tookRw) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            viewModel.setExternalImportFolder(treeUri, openImportDialogAfter = shouldOpenDialog)
        }
    }

    val importDestFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        (activity as? MainActivity)?.isExternalPickerActive = false
        if (treeUri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }
            viewModel.setExternalImportDestination(treeUri)
        }
    }

    LaunchedEffect(state.statusMessage, state.settings.eInkMode) {
        val msg = state.statusMessage
        if (msg != null) {
            if (state.settings.eInkMode) {
                delay(2200L)
            } else {
                snackbarHostState.showSnackbar(msg)
            }
            viewModel.clearStatusMessage()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val isEInk = state.settings.eInkMode
        AnimatedContent(
            targetState = state.screen,
            transitionSpec = {
                if (isEInk) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val isForward = (initialState == ActiveScreen.LIBRARY && targetState != ActiveScreen.LIBRARY) ||
                        (initialState == ActiveScreen.SERIES && targetState == ActiveScreen.EDITOR)
                    val animSpec = tween<androidx.compose.ui.unit.IntOffset>(
                        durationMillis = 250,
                        easing = FastOutSlowInEasing,
                    )
                    if (isForward) {
                        ContentTransform(
                            targetContentEnter = slideInHorizontally(
                                animationSpec = animSpec,
                                initialOffsetX = { fullWidth -> fullWidth },
                            ),
                            initialContentExit = slideOutHorizontally(
                                animationSpec = animSpec,
                                targetOffsetX = { fullWidth -> -fullWidth / 4 },
                            ),
                            targetContentZIndex = 1f,
                        )
                    } else {
                        ContentTransform(
                            targetContentEnter = slideInHorizontally(
                                animationSpec = animSpec,
                                initialOffsetX = { fullWidth -> -fullWidth / 4 },
                            ),
                            initialContentExit = slideOutHorizontally(
                                animationSpec = animSpec,
                                targetOffsetX = { fullWidth -> fullWidth },
                            ),
                            targetContentZIndex = 0f,
                        )
                    }
                }
            },
            label = "screen_transition",
        ) { targetScreen ->
            when (targetScreen) {
                ActiveScreen.LIBRARY -> LibraryScreen(
                    state = state,
                    listState = libraryListState,
                    eInkPage = eInkLibraryPage,
                    onEInkPageChange = { eInkLibraryPage = it },
                    onOpenSubfolder = { path ->
                        viewModel.openLibrarySubfolder(path)
                        eInkLibraryPage = 0
                        coroutineScope.launch { libraryListState.scrollToItem(0) }
                    },
                    onNavigateUp = {
                        if (viewModel.navigateLibraryUp()) {
                            eInkLibraryPage = 0
                            coroutineScope.launch { libraryListState.scrollToItem(0) }
                        }
                    },
                    getCachedThumbnail = { uri, entry -> viewModel.getCachedCoverThumbnail(uri, entry) },
                    onLoadThumbnail = { uri, entry -> viewModel.loadCoverThumbnail(uri, entry) },
                    onPickFolder = {
                        (activity as? MainActivity)?.isExternalPickerActive = true
                        folderPicker.launch(null)
                    },
                    onOpenSeries = { viewModel.openSeriesManagement() },
                    onPickFiles = {
                        (activity as? MainActivity)?.isExternalPickerActive = true
                        filesPicker.launch(
                            arrayOf(
                                "application/vnd.comicbook+zip",
                                "application/x-cbz",
                                "application/zip",
                                "application/octet-stream",
                            ),
                        )
                    },
                    onImportExternal = {
                        if (state.settings.externalImportFolderUri.isNullOrBlank()) {
                            openImportDialogAfterPick = true
                            (activity as? MainActivity)?.isExternalPickerActive = true
                            externalFolderPicker.launch(null)
                        } else {
                            viewModel.openExternalImportDialog()
                        }
                    },
                    onOpenSettings = { viewModel.navigateTo(ActiveScreen.SETTINGS) },
                    onOpenEditor = { viewModel.openEditor(it) },
                    onToggleSelect = { viewModel.toggleSelection(it) },
                    onSelectAll = { uris -> viewModel.selectAll(uris) },
                    onClearSelection = { viewModel.clearSelection() },
                    onBatchDeleteFiles = { viewModel.batchDeleteSelectedFiles() },
                    onBatchRecompress = { level, skipInefficient -> viewModel.batchRecompress(level, skipInefficient) },
                    onBatchApplyTags = { patch, level, skipInefficient -> viewModel.batchApplyTags(patch, level, skipInefficient) },
                    onBatchParseFilenames = { overwrite, level, skipInefficient -> viewModel.batchParseFilenamesAndSave(overwrite, level, skipInefficient) },
                    onBatchRename = { tpl, pad, clean, oneshotTitle -> viewModel.batchRename(tpl, pad, clean, oneshotTitle) },
                )

                ActiveScreen.SERIES -> SeriesScreen(
                    state = state,
                    getCachedThumbnail = { uri, entry -> viewModel.getCachedCoverThumbnail(uri, entry) },
                    onLoadThumbnail = { uri, entry -> viewModel.loadCoverThumbnail(uri, entry) },
                    onOpenSeries = { viewModel.openSeriesDetail(it) },
                    onCloseSeries = { viewModel.closeSeriesDetail() },
                    onSaveSeriesEdits = { edits, nextSeriesName, openEditorUri ->
                        viewModel.batchSaveSeriesEdits(edits, nextSeriesName, openEditorUri)
                    },
                    onBatchRenameSeries = { books, tpl, pad, clean, oneshotTitle ->
                        viewModel.batchRenameItems(books, tpl, pad, clean, oneshotTitle)
                    },
                    onBatchCompressSeries = { books, level, skipInefficient ->
                        viewModel.batchRecompressItems(books, level, skipInefficient)
                    },
                    onShowMessage = { viewModel.showStatusMessage(it) },
                    onOpenEditor = { viewModel.openEditor(it) },
                    onBack = { viewModel.navigateTo(ActiveScreen.LIBRARY) },
                )

                ActiveScreen.EDITOR -> {
                    val ed = state.editor
                    if (ed != null) {
                        EditorScreen(
                            editor = ed,
                            settings = state.settings,
                            initialCoverThumbnail = viewModel.getCachedCoverThumbnail(ed.item.uri, ed.item.coverEntryName),
                            onLoadCoverThumbnail = { uri, entry -> viewModel.loadCoverThumbnail(uri, entry) },
                            onBack = handleEditorBack,
                            onDraftChange = { viewModel.updateEditorDraft(it) },
                            onCompressionLevelChange = { viewModel.setEditorCompressionLevel(it) },
                            onParseFilename = { viewModel.parseCurrentFilenameIntoEditor(overwriteExisting = true) },
                            onSave = { viewModel.saveEditorComicInfo() },
                            onDeleteTags = { viewModel.deleteEditorComicInfo() },
                            onRenameFile = { viewModel.renameEditorFile(it) },
                            onSetSequentialPageRename = { viewModel.setEditorSequentialPageRename(it) },
                            onNotifyPagesAlreadySequential = { viewModel.notifyPagesAlreadySequential() },
                            onLoadPagePreview = { uri, entry -> viewModel.loadPagePreview(uri, entry) },
                            onLoadPageThumbnail = { uri, entry -> viewModel.loadPageListThumbnail(uri, entry) },
                            onLoadExternalImageThumbnail = { uri -> viewModel.loadExternalImageThumbnail(uri) },
                            onResolveAddedImages = { uris, startCounter ->
                                viewModel.resolveAddedImages(uris, startCounter)
                            },
                            onApplyPageStructure = { nextKeys, newlyAdded ->
                                viewModel.applyEditorPageStructure(nextKeys, newlyAdded)
                            },
                            onApplyChapterRanges = { chapters ->
                                viewModel.applyEditorChapterRanges(chapters)
                            },
                            onBeforeLaunchExternalPicker = {
                                (activity as? MainActivity)?.isExternalPickerActive = true
                            },
                            onAfterExternalPickerResult = {
                                (activity as? MainActivity)?.isExternalPickerActive = false
                            },
                        )
                    } else {
                        LaunchedEffect(Unit) {
                            viewModel.navigateTo(ActiveScreen.LIBRARY)
                        }
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }

                ActiveScreen.SETTINGS -> SettingsScreen(
                    settings = state.settings,
                    libraryFolderName = state.currentFolderName,
                    libraryBookCount = state.items.size,
                    cacheStats = state.cacheStats,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onClearCache = { viewModel.clearAllCaches() },
                    onChangeLanguage = { languageCode ->
                        viewModel.updateAppLanguage(languageCode)
                        AppLocaleHelper.applyLanguage(context.applicationContext, languageCode)
                    },
                    onPickLibraryFolder = {
                        (activity as? MainActivity)?.isExternalPickerActive = true
                        folderPicker.launch(null)
                    },
                    onPickExternalFolder = {
                        openImportDialogAfterPick = false
                        (activity as? MainActivity)?.isExternalPickerActive = true
                        externalFolderPicker.launch(null)
                    },
                    onStartIntegrityCheck = { mode ->
                        viewModel.runLibraryIntegrityCheck(mode)
                    },
                    onBack = { viewModel.navigateTo(ActiveScreen.LIBRARY) },
                )
            }
        }

        val externalImport = state.externalImport
        if (externalImport != null) {
            ExternalImportDialog(
                importState = externalImport,
                initialDeleteSource = state.settings.deleteExternalSourceAfterImport,
                initialSequentialRename = state.settings.sequentialRenameOnExternalImport,
                onChangeSourceFolder = {
                    openImportDialogAfterPick = true
                    (activity as? MainActivity)?.isExternalPickerActive = true
                    externalFolderPicker.launch(null)
                },
                onChangeDestFolder = {
                    (activity as? MainActivity)?.isExternalPickerActive = true
                    importDestFolderPicker.launch(null)
                },
                onDismiss = { viewModel.dismissExternalImportDialog() },
                onConfirm = { selected, deleteSource, sequentialRename ->
                    viewModel.runExternalImport(selected, deleteSource, sequentialRename)
                },
            )
        }

        if (isEInk) {
            val statusMsg = state.statusMessage
            if (statusMsg != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(bottom = 80.dp, start = 16.dp, end = 16.dp)
                        .clickable { viewModel.clearStatusMessage() },
                ) {
                    Text(
                        text = statusMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        } else {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = 80.dp, start = 12.dp, end = 12.dp),
            )
        }

        val progress = state.progress
        if (progress != null) {
            ProgressOverlayDialog(
                progress = progress,
                onCancel = { viewModel.requestCancelBatchOperation() },
            )
        }

        val failureSummary = state.batchFailureSummary
        if (failureSummary != null) {
            BatchFailureSummaryDialog(
                summary = failureSummary,
                onDismiss = { viewModel.dismissBatchFailureSummary() },
            )
        }

        val integrityResult = state.integrityCheckResult
        if (integrityResult != null) {
            IntegrityCheckResultDialog(
                result = integrityResult,
                onOpenBook = { uriStr -> viewModel.openEditorFromIntegrityReport(uriStr) },
                onDismiss = { viewModel.dismissIntegrityCheckResult() },
            )
        }

        if (showUnsavedExitConfirm) {
            AppAlertDialog(
                onDismissRequest = { showUnsavedExitConfirm = false },
                title = { Text(stringResource(R.string.unsaved_changes_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.unsaved_changes_message))
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = {
                                showUnsavedExitConfirm = false
                                viewModel.saveEditorComicInfo(navigateBackAfterSave = true)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.unsaved_save_and_leave))
                        }
                        OutlinedButton(
                            onClick = {
                                showUnsavedExitConfirm = false
                                viewModel.navigateTo(state.editorReturnScreen)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.unsaved_discard_and_leave),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (isEInk) {
                            OutlinedButton(
                                onClick = { showUnsavedExitConfirm = false },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.unsaved_keep_editing))
                            }
                        } else {
                            TextButton(
                                onClick = { showUnsavedExitConfirm = false },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.unsaved_keep_editing))
                            }
                        }
                    }
                },
                confirmButton = {},
            )
        }

        if (showExitConfirm) {
            val appName = stringResource(R.string.app_name)
            AppAlertDialog(
                onDismissRequest = { showExitConfirm = false },
                title = { Text(stringResource(R.string.exit_app_title)) },
                text = { Text(stringResource(R.string.exit_app_message, appName)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showExitConfirm = false
                            activity?.finish()
                        },
                    ) {
                        Text(stringResource(R.string.action_exit))
                    }
                },
                dismissButton = {
                    EInkDismissButton(
                        onClick = { showExitConfirm = false },
                        text = stringResource(R.string.action_cancel),
                    )
                },
            )
        }
    }
}

@Composable
private fun ProgressOverlayDialog(
    progress: ProgressState,
    onCancel: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = { /* non-cancelable during file write */ },
        title = { Text(progress.title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (progress.total > 0) {
                    LinearProgressIndicator(
                        progress = { (progress.current.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    CircularProgressIndicator()
                }
                if (progress.detail.isNotBlank()) {
                    Text(
                        text = progress.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (progress.cancelRequested) {
                    Text(
                        text = stringResource(R.string.batch_cancel_after_current),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (progress.canCancel) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !progress.cancelRequested,
                ) {
                    Text(
                        text = stringResource(
                            if (progress.cancelRequested) R.string.batch_cancelling else R.string.action_cancel,
                        ),
                    )
                }
            }
        },
    )
}

@Composable
private fun BatchFailureSummaryDialog(
    summary: BatchFailureSummary,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(summary.title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = summary.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    summary.failures.forEachIndexed { idx, item ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = item.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (idx < summary.failures.lastIndex) {
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}
