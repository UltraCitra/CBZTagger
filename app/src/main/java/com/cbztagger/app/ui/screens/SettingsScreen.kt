package com.cbztagger.app.ui.screens

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cbztagger.app.R
import com.cbztagger.app.core.IntegrityCheckMode
import com.cbztagger.app.data.AppLanguage
import com.cbztagger.app.data.AppSettings
import com.cbztagger.app.data.AppTheme
import com.cbztagger.app.ui.CacheStorageStats
import com.cbztagger.app.ui.MainViewModel
import com.cbztagger.app.ui.components.AppAlertDialog
import com.cbztagger.app.ui.components.AppSwitch
import com.cbztagger.app.ui.components.EInkDismissButton
import com.cbztagger.app.ui.components.EInkOptionPickerDialog
import com.cbztagger.app.ui.components.EInkPagerBar
import com.cbztagger.app.ui.components.RenameOptionsSection
import com.cbztagger.app.ui.components.ZipCompressionSlider
import com.cbztagger.app.ui.components.eInkCardBorder
import com.cbztagger.app.ui.components.eInkPageSwipe
import com.cbztagger.app.ui.components.eInkSurfaceColor
import com.cbztagger.app.ui.dialogs.IntegrityCheckModeDialog
import com.cbztagger.app.ui.theme.LocalEInkMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    libraryFolderName: String?,
    libraryBookCount: Int,
    cacheStats: CacheStorageStats,
    onUpdateSettings: (AppSettings) -> Unit,
    onClearCache: () -> Unit,
    onChangeLanguage: (String) -> Unit,
    onPickLibraryFolder: () -> Unit,
    onPickExternalFolder: () -> Unit,
    onStartIntegrityCheck: (IntegrityCheckMode) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val appVersionName = remember(context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                ).versionName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }
        }.getOrNull().orEmpty()
    }
    var showOpenSourceDialog by remember { mutableStateOf(false) }
    var showIntegrityModeDialog by remember { mutableStateOf(false) }
    var externalImportExpanded by remember { mutableStateOf(false) }
    val isEInk = LocalEInkMode.current
    var eInkSettingsPage by rememberSaveable { mutableIntStateOf(0) }
    val cardBorder = eInkCardBorder(isEInk)

    val zipCard: @Composable () -> Unit = {
        val recompressOnSave = settings.zipCompressionLevel >= 0
        val sharedLevel = if (recompressOnSave) {
            settings.zipCompressionLevel.coerceIn(0, 9)
        } else {
            settings.lastCompressionSliderLevel.coerceIn(0, 9)
        }
        var zipDetailExpanded by remember { mutableStateOf(false) }
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_zip_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = stringResource(R.string.settings_zip_recompress_on_save_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_zip_recompress_on_save_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = recompressOnSave,
                        onCheckedChange = { enabled ->
                            onUpdateSettings(
                                settings.copy(
                                    zipCompressionLevel = if (enabled) {
                                        settings.lastCompressionSliderLevel.coerceIn(0, 9)
                                    } else {
                                        -1
                                    },
                                ),
                            )
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = stringResource(R.string.settings_zip_compress_added_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_zip_compress_added_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = settings.compressAddedImages,
                        onCheckedChange = { enabled ->
                            onUpdateSettings(settings.copy(compressAddedImages = enabled))
                        },
                    )
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { zipDetailExpanded = !zipDetailExpanded }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_zip_detail_toggle, sharedLevel),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        imageVector = if (zipDetailExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (zipDetailExpanded) {
                    ZipCompressionSlider(
                        level = sharedLevel,
                        showHeader = !isEInk,
                        skipInefficientCompression = settings.skipInefficientCompression,
                        onSkipInefficientCompressionChange = { enabled ->
                            onUpdateSettings(settings.copy(skipInefficientCompression = enabled))
                        },
                        onLevelChange = { newLevel ->
                            val clamped = newLevel.coerceIn(0, 9)
                            onUpdateSettings(
                                settings.copy(
                                    zipCompressionLevel = if (recompressOnSave) clamped else -1,
                                    lastCompressionSliderLevel = clamped,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }

    val libraryCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_library_folder_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                OutlinedButton(
                    onClick = onPickLibraryFolder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = libraryFolderName
                            ?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.settings_external_unset),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = { showIntegrityModeDialog = true },
                    enabled = libraryBookCount > 0,
                    border = if (isEInk) {
                        BorderStroke(
                            1.dp,
                            if (libraryBookCount > 0) {
                                MaterialTheme.colorScheme.outline
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            },
                        )
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.integrity_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                HorizontalDivider()
                Text(
                    text = stringResource(R.string.settings_external_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.settings_external_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onPickExternalFolder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = settings.externalImportFolderName
                            ?: stringResource(R.string.settings_external_unset),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { externalImportExpanded = !externalImportExpanded }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_external_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Icon(
                        imageVector = if (externalImportExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val externalOptionsBody: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_external_sequential_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = stringResource(R.string.settings_external_sequential_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            AppSwitch(
                                checked = settings.sequentialRenameOnExternalImport,
                                onCheckedChange = { checked ->
                                    onUpdateSettings(settings.copy(sequentialRenameOnExternalImport = checked))
                                },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_external_delete_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = stringResource(R.string.settings_external_delete_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            AppSwitch(
                                checked = settings.deleteExternalSourceAfterImport,
                                onCheckedChange = { checked ->
                                    onUpdateSettings(settings.copy(deleteExternalSourceAfterImport = checked))
                                },
                            )
                        }
                    }
                }
                if (isEInk) {
                    if (externalImportExpanded) {
                        externalOptionsBody()
                    }
                } else {
                    AnimatedVisibility(visible = externalImportExpanded) {
                        externalOptionsBody()
                    }
                }
            }
        }
    }

    val listsPreviewCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_pages_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_flatten_library_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_flatten_library_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = settings.flattenLibraryList,
                        onCheckedChange = { checked ->
                            onUpdateSettings(settings.copy(flattenLibraryList = checked))
                        },
                    )
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_library_thumbnails_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_library_thumbnails_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = settings.showLibraryThumbnails,
                        onCheckedChange = { checked ->
                            onUpdateSettings(settings.copy(showLibraryThumbnails = checked))
                        },
                    )
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_thumbnails_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_thumbnails_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = settings.showPageListThumbnails,
                        onCheckedChange = { checked ->
                            onUpdateSettings(settings.copy(showPageListThumbnails = checked))
                        },
                    )
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_manga_dir_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_manga_dir_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = settings.previewFollowMangaDirection,
                        onCheckedChange = { checked ->
                            onUpdateSettings(settings.copy(previewFollowMangaDirection = checked))
                        },
                    )
                }
            }
        }
    }

    val renameCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_rename_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                RenameOptionsSection(
                    template = settings.renameTemplate,
                    onTemplateChange = { onUpdateSettings(settings.copy(renameTemplate = it)) },
                    templateLabel = stringResource(R.string.settings_rename_template_label),
                    issuePadding = settings.issuePadding,
                    onIssuePaddingChange = { onUpdateSettings(settings.copy(issuePadding = it)) },
                    smartCleanup = settings.smartCleanup,
                    onSmartCleanupChange = { onUpdateSettings(settings.copy(smartCleanup = it)) },
                    useTitleForOneshot = settings.useTitleForOneshotRename,
                    onUseTitleForOneshotChange = {
                        onUpdateSettings(settings.copy(useTitleForOneshotRename = it))
                    },
                    useLocalizedPresetLabels = true,
                    useSwitches = true,
                    showPresets = !isEInk,
                )
            }
        }
    }

    val themeLanguageCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            val languageOptions = listOf(
                AppLanguage.SYSTEM to stringResource(R.string.settings_language_system),
                AppLanguage.KOREAN to "한국어",
                AppLanguage.ENGLISH to "English",
            )
            val themeOptions = if (isEInk) {
                listOf(
                    AppTheme.LIGHT to stringResource(R.string.settings_theme_light),
                    AppTheme.DARK to stringResource(R.string.settings_theme_dark),
                )
            } else {
                listOf(
                    AppTheme.SYSTEM to stringResource(R.string.settings_theme_system),
                    AppTheme.LIGHT to stringResource(R.string.settings_theme_light),
                    AppTheme.DARK to stringResource(R.string.settings_theme_dark),
                )
            }
            val effectiveThemeOption = if (isEInk && settings.appTheme != AppTheme.DARK) {
                AppTheme.LIGHT
            } else {
                settings.appTheme
            }
            val languageLabel = languageOptions.firstOrNull { it.first == settings.appLanguage }?.second
                ?: stringResource(R.string.settings_language_system)
            val themeLabel = themeOptions.firstOrNull { it.first == effectiveThemeOption }?.second
                ?: stringResource(if (isEInk) R.string.settings_theme_light else R.string.settings_theme_system)
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_theme_language_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SettingsDropdownSelector(
                        label = stringResource(R.string.settings_theme_title),
                        selectedText = themeLabel,
                        options = themeOptions.map { it.first },
                        optionLabel = { mode ->
                            themeOptions.firstOrNull { it.first == mode }?.second.orEmpty()
                        },
                        selectedOption = effectiveThemeOption,
                        onSelect = { mode ->
                            if (settings.appTheme != mode) {
                                onUpdateSettings(settings.copy(appTheme = mode))
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SettingsDropdownSelector(
                        label = stringResource(R.string.settings_language_title),
                        selectedText = languageLabel,
                        options = languageOptions.map { it.first },
                        optionLabel = { code ->
                            languageOptions.firstOrNull { it.first == code }?.second.orEmpty()
                        },
                        selectedOption = settings.appLanguage,
                        onSelect = { code ->
                            if (settings.appLanguage != code) {
                                onChangeLanguage(code)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_eink_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_eink_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = settings.eInkMode,
                        onCheckedChange = { checked ->
                            if (checked) {
                                eInkSettingsPage = 4
                                val nextTheme = if (settings.appTheme == AppTheme.DARK) AppTheme.DARK else AppTheme.LIGHT
                                onUpdateSettings(settings.copy(eInkMode = true, appTheme = nextTheme))
                            } else {
                                onUpdateSettings(settings.copy(eInkMode = false))
                            }
                        },
                    )
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_library_cache_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_library_cache_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = settings.allowLibraryCache,
                        onCheckedChange = { checked ->
                            onUpdateSettings(settings.copy(allowLibraryCache = checked))
                        },
                    )
                }
                Surface(
                    color = eInkSurfaceColor(isEInk),
                    shape = RoundedCornerShape(12.dp),
                    border = eInkCardBorder(isEInk),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SettingsCacheStatRow(
                            label = stringResource(R.string.settings_cache_library, cacheStats.libraryEntryCount),
                            value = MainViewModel.formatBytes(cacheStats.libraryBytes),
                        )
                        SettingsCacheStatRow(
                            label = stringResource(R.string.settings_cache_covers, cacheStats.coverCount),
                            value = MainViewModel.formatBytes(cacheStats.coverBytes),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = if (isEInk) 1f else 0.6f,
                            ),
                        )
                        SettingsCacheStatRow(
                            label = stringResource(R.string.settings_cache_total),
                            value = MainViewModel.formatBytes(cacheStats.totalBytes),
                            emphasize = true,
                        )
                    }
                }
                val hasCacheToClear = cacheStats.totalBytes > 0L || cacheStats.totalCount > 0
                if (isEInk) {
                    OutlinedButton(
                        onClick = onClearCache,
                        enabled = hasCacheToClear,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.settings_cache_clear))
                    }
                } else {
                    Button(
                        onClick = onClearCache,
                        enabled = hasCacheToClear,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.settings_cache_clear))
                    }
                }
            }
        }
    }

    val aboutCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth(), border = cardBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_about_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (appVersionName.isNotBlank()) {
                            Text(
                                text = "v$appVersionName",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_github),
                            contentDescription = stringResource(R.string.settings_github_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("https://github.com/UltraCitra/CBZTagger"),
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                }
                                .padding(3.dp)
                                .size(18.dp),
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.settings_about_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    border = cardBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showOpenSourceDialog = true },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_oss_license_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.settings_oss_license_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.settings_oss_license_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        if (isEInk) {
            val totalSettingsPages = 6
            val safePage = eInkSettingsPage.coerceIn(0, totalSettingsPages - 1)
            val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val eInkScrollState = rememberScrollState()
            LaunchedEffect(isImeVisible, safePage) {
                if (!isImeVisible) eInkScrollState.scrollTo(0)
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding(),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .eInkPageSwipe(
                            enabled = !isImeVisible,
                            onPrev = { eInkSettingsPage = (safePage - 1 + totalSettingsPages) % totalSettingsPages },
                            onNext = { eInkSettingsPage = (safePage + 1) % totalSettingsPages },
                        )
                        .verticalScroll(eInkScrollState, enabled = isImeVisible)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (safePage) {
                        0 -> libraryCard()
                        1 -> listsPreviewCard()
                        2 -> renameCard()
                        3 -> zipCard()
                        4 -> themeLanguageCard()
                        else -> aboutCard()
                    }
                }
                if (!isImeVisible) {
                    EInkPagerBar(
                        currentPage = safePage,
                        totalPages = totalSettingsPages,
                        onPrev = { eInkSettingsPage = (safePage - 1 + totalSettingsPages) % totalSettingsPages },
                        onNext = { eInkSettingsPage = (safePage + 1) % totalSettingsPages },
                        onSelectPage = { eInkSettingsPage = it.coerceIn(0, totalSettingsPages - 1) },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                libraryCard()
                listsPreviewCard()
                renameCard()
                zipCard()
                themeLanguageCard()
                aboutCard()
            }
        }
    }

    if (showIntegrityModeDialog && libraryBookCount > 0) {
        IntegrityCheckModeDialog(
            totalBooks = libraryBookCount,
            onDismiss = { showIntegrityModeDialog = false },
            onSelectMode = { mode ->
                showIntegrityModeDialog = false
                onStartIntegrityCheck(mode)
            },
        )
    }

    if (showOpenSourceDialog) {
        AppAlertDialog(
            onDismissRequest = { showOpenSourceDialog = false },
            title = { Text(stringResource(R.string.settings_oss_license_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_app_license_section),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = MIT_LICENSE_TEXT,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = stringResource(R.string.settings_third_party_license_section),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OPEN_SOURCE_LIBRARIES.forEach { lib ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = lib.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${lib.copyright} · ${lib.license}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = lib.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = APACHE_2_LICENSE_TEXT,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                EInkDismissButton(
                    onClick = { showOpenSourceDialog = false },
                    text = stringResource(R.string.action_close),
                )
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SettingsDropdownSelector(
    label: String,
    selectedText: String,
    options: List<T>,
    optionLabel: (T) -> String,
    selectedOption: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }

    val isEInk = LocalEInkMode.current
    if (isEInk) {
        Surface(
            color = colors.surfaceContainerLow,
            shape = RoundedCornerShape(12.dp),
            border = eInkCardBorder(true),
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { expanded = true },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = selectedText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            }
        }
        if (expanded) {
            EInkOptionPickerDialog(
                title = label,
                options = options,
                selectedOption = selectedOption,
                optionLabel = optionLabel,
                onSelect = onSelect,
                onDismiss = { expanded = false },
            )
        }
        return
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier,
    ) {
        Surface(
            color = colors.surfaceContainerLow,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = selectedText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            }
        }

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.surfaceContainerHigh,
        ) {
            options.forEach { option ->
                val isSelected = option == selectedOption
                DropdownMenuItem(
                    text = {
                        Text(
                            text = optionLabel(option),
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) colors.primary else colors.onSurface,
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

private data class OpenSourceLibraryNotice(
    val name: String,
    val copyright: String,
    val license: String,
    val url: String,
)

private val OPEN_SOURCE_LIBRARIES = listOf(
    OpenSourceLibraryNotice(
        name = "Kotlin Standard Library",
        copyright = "Copyright JetBrains s.r.o. and Kotlin contributors",
        license = "Apache License 2.0",
        url = "https://github.com/JetBrains/kotlin",
    ),
    OpenSourceLibraryNotice(
        name = "Kotlinx Coroutines",
        copyright = "Copyright JetBrains s.r.o. and Kotlin contributors",
        license = "Apache License 2.0",
        url = "https://github.com/Kotlin/kotlinx.coroutines",
    ),
    OpenSourceLibraryNotice(
        name = "AndroidX Jetpack (Core KTX, Activity, Lifecycle, DocumentFile)",
        copyright = "Copyright The Android Open Source Project",
        license = "Apache License 2.0",
        url = "https://developer.android.com/jetpack/androidx",
    ),
    OpenSourceLibraryNotice(
        name = "Jetpack Compose & Material 3 (UI, Material 3, Material Icons)",
        copyright = "Copyright The Android Open Source Project",
        license = "Apache License 2.0",
        url = "https://developer.android.com/jetpack/compose",
    ),
    OpenSourceLibraryNotice(
        name = "Guava ListenableFuture",
        copyright = "Copyright The Guava Authors",
        license = "Apache License 2.0",
        url = "https://github.com/google/guava",
    ),
    OpenSourceLibraryNotice(
        name = "JetBrains Java Annotations",
        copyright = "Copyright JetBrains s.r.o.",
        license = "Apache License 2.0",
        url = "https://github.com/JetBrains/java-annotations",
    ),
)

private val APACHE_2_LICENSE_TEXT = """
Apache License
Version 2.0, January 2004
http://www.apache.org/licenses/

TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

1. Definitions.

"License" shall mean the terms and conditions for use, reproduction, and distribution as defined by Sections 1 through 9 of this document.

"Licensor" shall mean the copyright owner or entity authorized by the copyright owner that is granting the License.

"Legal Entity" shall mean the union of the acting entity and all other entities that control, are controlled by, or are under common control with that entity. For the purposes of this definition, "control" means (i) the power, direct or indirect, to cause the direction or management of such entity, whether by contract or otherwise, or (ii) ownership of fifty percent (50%) or more of the outstanding shares, or (iii) beneficial ownership of such entity.

"You" (or "Your") shall mean an individual or Legal Entity exercising permissions granted by this License.

"Source" form shall mean the preferred form for making modifications, including but not limited to software source code, documentation source, and configuration files.

"Object" form shall mean any form resulting from mechanical transformation or translation of a Source form, including but not limited to compiled object code, generated documentation, and conversions to other media types.

"Work" shall mean the work of authorship, whether in Source or Object form, made available under the License, as indicated by a copyright notice that is included in or attached to the work.

"Derivative Works" shall mean any work, whether in Source or Object form, that is based on (or derived from) the Work and for which the editorial revisions, annotations, elaborations, or other modifications represent, as a whole, an original work of authorship.

"Contribution" shall mean any work of authorship, including the original version of the Work and any modifications or additions to that Work or Derivative Works thereof, that is intentionally submitted to Licensor for inclusion in the Work by the copyright owner or by an individual or Legal Entity authorized to submit on behalf of the copyright owner.

"Contributor" shall mean Licensor and any individual or Legal Entity on behalf of whom a Contribution has been received by Licensor and subsequently incorporated within the Work.

2. Grant of Copyright License. Subject to the terms and conditions of this License, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable copyright license to reproduce, prepare Derivative Works of, publicly display, publicly perform, sublicense, and distribute the Work and such Derivative Works in Source or Object form.

3. Grant of Patent License. Subject to the terms and conditions of this License, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable (except as stated in this section) patent license to make, have made, use, offer to sell, sell, import, and otherwise transfer the Work, where such license applies only to those patent claims licensable by such Contributor that are necessarily infringed by their Contribution(s) alone or by combination of their Contribution(s) with the Work to which such Contribution(s) was submitted.

4. Redistribution. You may reproduce and distribute copies of the Work or Derivative Works thereof in any medium, with or without modifications, and in Source or Object form, provided that You meet the following conditions:
(a) You must give any other recipients of the Work or Derivative Works a copy of this License; and
(b) You must cause any modified files to carry prominent notices stating that You changed the files; and
(c) You must retain, in the Source form of any Derivative Works that You distribute, all copyright, patent, trademark, and attribution notices from the Source form of the Work, excluding those notices that do not pertain to any part of the Derivative Works; and
(d) If the Work includes a "NOTICE" text file as part of its distribution, then any Derivative Works that You distribute must include a readable copy of the attribution notices contained within such NOTICE file.

5. Submission of Contributions. Unless You explicitly state otherwise, any Contribution intentionally submitted for inclusion in the Work by You to the Licensor shall be under the terms and conditions of this License, without any additional terms or conditions.

6. Trademarks. This License does not grant permission to use the trade names, trademarks, service marks, or product names of the Licensor, except as required for reasonable and customary use in describing the origin of the Work and reproducing the content of the NOTICE file.

7. Disclaimer of Warranty. Unless required by applicable law or agreed to in writing, Licensor provides the Work (and each Contributor provides its Contributions) on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied, including, without limitation, any warranties or conditions of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A PARTICULAR PURPOSE.

8. Limitation of Liability. In no event and under no legal theory, whether in tort (including negligence), contract, or otherwise, unless required by applicable law (such as deliberate and grossly negligent acts) or agreed to in writing, shall any Contributor be liable to You for damages, including any direct, indirect, special, incidental, or consequential damages of any character arising as a result of this License or out of the use or inability to use the Work.

9. Accepting Warranty or Additional Liability. While redistributing the Work or Derivative Works thereof, You may choose to offer, and charge a fee for, acceptance of support, warranty, indemnity, or other liability obligations and/or rights consistent with this License.
""".trimIndent()

@Composable
private fun SettingsCacheStatRow(
    label: String,
    value: String,
    emphasize: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = if (emphasize) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (emphasize) FontWeight.SemiBold else FontWeight.Normal,
            color = if (emphasize) colors.onSurface else colors.onSurfaceVariant,
        )
        Text(
            text = value,
            style = if (emphasize) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Medium,
            color = if (emphasize) colors.primary else colors.onSurface,
        )
    }
}

private val MIT_LICENSE_TEXT = """
MIT License

Copyright (c) 2026 UltraCitra

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
""".trimIndent()
