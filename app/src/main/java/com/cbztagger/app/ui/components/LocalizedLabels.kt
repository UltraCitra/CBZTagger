package com.cbztagger.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cbztagger.app.R
import com.cbztagger.app.core.CbzArchive
import com.cbztagger.app.core.PageType

@Composable
fun PageType.localizedLabel(): String = when (this) {
    PageType.FRONT_COVER -> stringResource(R.string.page_type_front_cover)
    PageType.INNER_COVER -> stringResource(R.string.page_type_inner_cover)
    PageType.ROUNDUP -> stringResource(R.string.page_type_roundup)
    PageType.STORY -> stringResource(R.string.page_type_story)
    PageType.ADVERTISEMENT -> stringResource(R.string.page_type_advertisement)
    PageType.EDITORIAL -> stringResource(R.string.page_type_editorial)
    PageType.LETTERS -> stringResource(R.string.page_type_letters)
    PageType.PREVIEW -> stringResource(R.string.page_type_preview)
    PageType.BACK_COVER -> stringResource(R.string.page_type_back_cover)
    PageType.OTHER -> stringResource(R.string.page_type_other)
    PageType.DELETED -> stringResource(R.string.page_type_deleted)
}

@Composable
fun PageType.shortLabel(): String = localizedLabel().substringBefore(" (")

@Composable
fun localizeCompressionSummary(raw: String): String = when (raw) {
    CbzArchive.COMPRESSION_STORE, "Store (무압축)" -> stringResource(R.string.compression_summary_store)
    CbzArchive.COMPRESSION_DEFLATE -> "Deflate"
    CbzArchive.COMPRESSION_MIXED, "혼합 (Store/Deflate)" -> stringResource(R.string.compression_summary_mixed)
    CbzArchive.COMPRESSION_NONE, "없음", "" -> stringResource(R.string.compression_summary_none)
    else -> raw
}

@Composable
fun localizedRenamePresetLabel(template: String, fallback: String = template): String = when (template) {
    "{series} #{issue} ({year})" -> stringResource(R.string.rename_preset_default)
    "{series} {issue}권 ({year})" -> stringResource(R.string.rename_preset_kr_vol)
    "{series} v{volume} #{issue} ({year})" -> stringResource(R.string.rename_preset_volume)
    "{series} #{issue} - {title}" -> stringResource(R.string.rename_preset_title)
    "[{penciller}] {series} #{issue} ({year})" -> stringResource(R.string.rename_preset_author)
    "{series} {issue}" -> stringResource(R.string.rename_preset_simple)
    else -> fallback
}
