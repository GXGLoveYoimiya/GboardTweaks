package com.gxgloveyoimiya.gboardtweaks

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Abc
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

enum class SubPage(@StringRes val titleRes: Int) {
    SIMP_PINYIN(R.string.sub_simp_pinyin),
    TRAD_PINYIN(R.string.sub_trad_pinyin),
    JAPANESE(R.string.sub_japanese),
    CLIPBOARD(R.string.sub_clipboard),
}

class SubPageActivity : LocalizedActivity() {
    private lateinit var repo: SettingsRepo

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val pageName = intent.getStringExtra(EXTRA_PAGE)
        val page = SubPage.entries.firstOrNull { it.name == pageName }
        if (page == null) {
            finish()
            return
        }
        repo = SettingsRepo.open(this)
        setContent {
            GboardTweaksTheme {
                SubPageScreen(
                    page = page,
                    repo = repo,
                    onBack = { finish() },
                )
            }
        }
    }

    companion object {
        const val EXTRA_PAGE = "page"

        fun intent(context: Context, page: SubPage): Intent =
            Intent(context, SubPageActivity::class.java).putExtra(EXTRA_PAGE, page.name)
    }
}

private val CLIP_HOURS_OPTION_RES = listOf(
    1 to R.string.clip_hours_1,
    24 to R.string.clip_hours_24,
    72 to R.string.clip_hours_72,
    168 to R.string.clip_hours_168,
    720 to R.string.clip_hours_720,
    0 to R.string.clip_hours_forever,
)

private val CLIP_MAX_PRESET_VALUES = listOf(5, 20, 50, 100, 200, 500)

private const val CLIP_MAX_CUSTOM = -1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubPageScreen(
    page: SubPage,
    repo: SettingsRepo,
    onBack: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val clipController = if (page == SubPage.CLIPBOARD) {
        rememberClipboardController(repo = repo)
    } else {
        null
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(page.titleRes)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (!repo.shared) {
                item {
                    NotSharedWarningCard(modifier = Modifier.padding(bottom = 12.dp))
                }
            }

            when (page) {
                SubPage.SIMP_PINYIN -> {
                    pinyinSwitchesSection(repo = repo, isTrad = false)
                }

                SubPage.TRAD_PINYIN -> {
                    pinyinSwitchesSection(repo = repo, isTrad = true)
                }

                SubPage.JAPANESE -> {
                    japaneseSwitchesSection(repo = repo)
                }

                SubPage.CLIPBOARD -> {
                    clipboardSection(controller = clipController!!)
                }
            }
        }
    }

    clipController?.Dialogs()
}

private fun LazyListScope.pinyinSwitchesSection(
    repo: SettingsRepo,
    isTrad: Boolean,
) {
    val headerRes = if (isTrad) R.string.sub_trad_pinyin_header else R.string.sub_simp_pinyin_header
    val filterKey = if (isTrad) Prefs.TRAD_CAPS_FILTER else Prefs.SIMP_CAPS_FILTER
    val commitKey = if (isTrad) Prefs.TRAD_CAPS_COMMIT else Prefs.SIMP_CAPS_COMMIT
    val digitsKey = if (isTrad) Prefs.TRAD_CAPS_DIGITS else Prefs.SIMP_CAPS_DIGITS
    val previewKey = if (isTrad) Prefs.TRAD_CAPS_PREVIEW else Prefs.SIMP_CAPS_PREVIEW
    val previewSubtitleRes = if (isTrad) R.string.sub_py_preview_sub_trad else R.string.sub_py_preview_sub_simp
    val timeKey = if (isTrad) Prefs.TRAD_TIME else Prefs.SIMP_TIME
    val halfKey = if (isTrad) Prefs.TRAD_HALFPUNCT else Prefs.SIMP_HALFPUNCT
    val calcKey = if (isTrad) Prefs.TRAD_CALC else Prefs.SIMP_CALC

    item { SectionHeader(stringResource(headerRes)) }
    item {
        var filter by remember { mutableStateOf(repo.getBool(filterKey)) }
        var commit by remember { mutableStateOf(repo.getBool(commitKey)) }
        var digits by remember { mutableStateOf(repo.getBool(digitsKey)) }
        var preview by remember { mutableStateOf(repo.getBool(previewKey)) }
        var time by remember { mutableStateOf(repo.getBool(timeKey)) }
        var half by remember { mutableStateOf(repo.getBool(halfKey)) }
        var calc by remember { mutableStateOf(repo.getBool(calcKey)) }

        SettingsGroupCard {
            SwitchItem(
                title = stringResource(R.string.sub_py_caps_filter_title),
                subtitle = stringResource(R.string.sub_py_caps_filter_sub),
                icon = Icons.Rounded.Abc,
                checked = filter,
                onCheckedChange = {
                    filter = it
                    repo.setBool(filterKey, it)
                },
            )
            GroupDivider()
            SwitchItem(
                title = stringResource(R.string.sub_py_caps_commit_title),
                subtitle = stringResource(R.string.sub_py_caps_commit_sub),
                icon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                checked = commit,
                onCheckedChange = {
                    commit = it
                    repo.setBool(commitKey, it)
                },
            )
            GroupDivider()
            SwitchItem(
                title = stringResource(R.string.sub_py_caps_digits_title),
                subtitle = stringResource(R.string.sub_py_caps_digits_sub),
                icon = Icons.Rounded.Pin,
                checked = digits,
                onCheckedChange = {
                    digits = it
                    repo.setBool(digitsKey, it)
                },
            )
            GroupDivider()
            SwitchItem(
                title = stringResource(R.string.sub_py_preview_title),
                subtitle = stringResource(previewSubtitleRes),
                icon = Icons.Rounded.SpaceBar,
                checked = preview,
                onCheckedChange = {
                    preview = it
                    repo.setBool(previewKey, it)
                },
            )
            GroupDivider()
            SwitchItem(
                title = stringResource(R.string.sub_py_time_title),
                subtitle = stringResource(R.string.sub_py_time_sub),
                icon = Icons.Rounded.Schedule,
                checked = time,
                onCheckedChange = {
                    time = it
                    repo.setBool(timeKey, it)
                },
            )
            GroupDivider()
            SwitchItem(
                title = stringResource(R.string.sub_py_dot_title),
                subtitle = stringResource(R.string.sub_py_dot_sub),
                icon = Icons.Rounded.MoreHoriz,
                checked = half,
                onCheckedChange = {
                    half = it
                    repo.setBool(halfKey, it)
                },
            )
            GroupDivider()
            SwitchItem(
                title = stringResource(R.string.sub_py_calc_title),
                subtitle = stringResource(R.string.sub_py_calc_sub),
                icon = Icons.Rounded.Calculate,
                checked = calc,
                onCheckedChange = {
                    calc = it
                    repo.setBool(calcKey, it)
                },
            )
        }
    }
    item { SectionNote(stringResource(R.string.sub_py_caps_note)) }
}

private fun LazyListScope.japaneseSwitchesSection(repo: SettingsRepo) {
    item { SectionHeader(stringResource(R.string.sub_japanese)) }
    item {
        var jaHalf by remember { mutableStateOf(repo.getBool(Prefs.JA_HALF)) }
        var jaFlickKana by remember { mutableStateOf(repo.getBool(Prefs.JA_FLICK_KANA)) }
        var jaFlickAlpha by remember { mutableStateOf(repo.getBool(Prefs.JA_FLICK_ALPHA)) }

        SettingsGroupCard {
            SwitchItem(
                title = stringResource(R.string.sub_ja_half_title),
                subtitle = stringResource(R.string.sub_ja_half_sub),
                icon = Icons.Rounded.Translate,
                checked = jaHalf,
                onCheckedChange = {
                    jaHalf = it
                    repo.setBool(Prefs.JA_HALF, it)
                },
            )
            GroupDivider()
            SwitchItem(
                title = stringResource(R.string.sub_ja_flick_kana_title),
                subtitle = stringResource(R.string.sub_ja_flick_kana_sub),
                icon = Icons.Rounded.Swipe,
                checked = jaFlickKana,
                onCheckedChange = {
                    jaFlickKana = it
                    repo.setBool(Prefs.JA_FLICK_KANA, it)
                },
            )
            GroupDivider()
            SwitchItem(
                title = stringResource(R.string.sub_ja_flick_alpha_title),
                subtitle = stringResource(R.string.sub_ja_flick_alpha_sub),
                icon = Icons.Rounded.Dialpad,
                checked = jaFlickAlpha,
                onCheckedChange = {
                    jaFlickAlpha = it
                    repo.setBool(Prefs.JA_FLICK_ALPHA, it)
                },
            )
        }
    }
}

@Composable
private fun clipHoursLabel(hours: Int): String {
    val res = CLIP_HOURS_OPTION_RES.firstOrNull { it.first == hours }?.second
    return if (res != null) stringResource(res) else pluralStringResource(R.plurals.clip_hours_custom, hours, hours)
}

@Composable
private fun clipMaxLabel(count: Int): String =
    if (count == 5) stringResource(R.string.clip_max_5) else pluralStringResource(R.plurals.clip_max_count, count, count)

@Stable
private class ClipboardController(val repo: SettingsRepo) {
    var clipEnhance by mutableStateOf(repo.getBool(Prefs.CLIP))
    var clipHours by mutableIntStateOf(repo.getInt(Prefs.CLIP_HOURS, Prefs.DEFAULT_CLIP_HOURS))
    var clipMax by mutableIntStateOf(repo.getInt(Prefs.CLIP_MAX, Prefs.DEFAULT_CLIP_MAX))
    var pasteTop by mutableStateOf(repo.getBool(Prefs.CLIP_PASTE_TOP))

    var showHoursDialog by mutableStateOf(false)
    var showMaxDialog by mutableStateOf(false)
    var showMaxInput by mutableStateOf(false)

    @Composable
    fun Dialogs() {
        if (showHoursDialog) {
            val hoursOptions = CLIP_HOURS_OPTION_RES.map { (v, res) -> v to stringResource(res) }
            SingleChoiceDialog(
                title = stringResource(R.string.clip_hours_title),
                options = hoursOptions,
                selectedValue = clipHours,
                onSelect = {
                    clipHours = it
                    repo.setInt(Prefs.CLIP_HOURS, it)
                },
                onDismiss = { showHoursDialog = false },
            )
        }

        if (showMaxDialog) {
            val isPreset = clipMax in CLIP_MAX_PRESET_VALUES
            val maxOptions = CLIP_MAX_PRESET_VALUES.map { it to clipMaxLabel(it) } + (
                CLIP_MAX_CUSTOM to if (isPreset) {
                    stringResource(R.string.clip_max_custom)
                } else {
                    stringResource(R.string.clip_max_custom_current, clipMax)
                }
            )
            SingleChoiceDialog(
                title = stringResource(R.string.clip_max_title),
                // 最后一项“自定义”用 -1 表示，选中后弹出数字输入框
                options = maxOptions,
                selectedValue = if (isPreset) clipMax else CLIP_MAX_CUSTOM,
                onSelect = {
                    if (it == CLIP_MAX_CUSTOM) {
                        showMaxInput = true
                    } else {
                        clipMax = it
                        repo.setInt(Prefs.CLIP_MAX, it)
                    }
                },
                onDismiss = { showMaxDialog = false },
            )
        }

        if (showMaxInput) {
            NumberInputDialog(
                title = stringResource(R.string.clip_max_dialog_title),
                label = stringResource(R.string.clip_max_dialog_label),
                initial = clipMax,
                range = 1..9999,
                onConfirm = {
                    clipMax = it
                    repo.setInt(Prefs.CLIP_MAX, it)
                },
                onDismiss = { showMaxInput = false },
            )
        }
    }
}

@Composable
private fun rememberClipboardController(repo: SettingsRepo): ClipboardController {
    return remember(repo) { ClipboardController(repo) }
}

private fun LazyListScope.clipboardSection(controller: ClipboardController) {
    item { SectionHeader(stringResource(R.string.sub_clipboard)) }
    item {
        SettingsGroupCard {
            SwitchItem(
                title = stringResource(R.string.clip_enhance_title),
                subtitle = stringResource(R.string.clip_enhance_sub),
                icon = Icons.Rounded.ContentPaste,
                checked = controller.clipEnhance,
                onCheckedChange = {
                    controller.clipEnhance = it
                    controller.repo.setBool(Prefs.CLIP, it)
                },
            )
            GroupDivider()
            SwitchItem(
                title = stringResource(R.string.clip_paste_top_title),
                subtitle = stringResource(R.string.clip_paste_top_sub),
                icon = Icons.Rounded.VerticalAlignTop,
                checked = controller.pasteTop,
                onCheckedChange = {
                    controller.pasteTop = it
                    controller.repo.setBool(Prefs.CLIP_PASTE_TOP, it)
                },
            )
            GroupDivider()
            ClickItem(
                title = stringResource(R.string.clip_hours_title),
                subtitle = clipHoursLabel(controller.clipHours),
                icon = Icons.Rounded.Schedule,
                enabled = controller.clipEnhance,
                onClick = { controller.showHoursDialog = true },
            )
            GroupDivider()
            ClickItem(
                title = stringResource(R.string.clip_max_title),
                subtitle = clipMaxLabel(controller.clipMax),
                icon = Icons.Rounded.FormatListNumbered,
                enabled = controller.clipEnhance,
                onClick = { controller.showMaxDialog = true },
            )
        }
    }
    item { SectionNote(stringResource(R.string.clip_note)) }
}
