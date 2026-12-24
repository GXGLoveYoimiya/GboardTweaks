package com.gxgloveyoimiya.gboardtweaks

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Album
import top.yukonga.miuix.kmp.icon.extended.Photos
import top.yukonga.miuix.kmp.icon.extended.ScreenCapture
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Filter
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.ListView
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Send
import top.yukonga.miuix.kmp.icon.extended.Show
import top.yukonga.miuix.kmp.icon.extended.Sort
import top.yukonga.miuix.kmp.icon.extended.Tasks
import top.yukonga.miuix.kmp.icon.extended.Timer
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference

enum class SubPage(@StringRes val titleRes: Int) {
    SIMP_PINYIN(R.string.sub_simp_pinyin),
    TRAD_PINYIN(R.string.sub_trad_pinyin),
    JAPANESE(R.string.sub_japanese),
    BLIND(R.string.blind_title),
    CLIPBOARD(R.string.sub_clipboard),
}

class SubPageActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val page = SubPage.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_PAGE) }
        if (page == null) {
            finish()
            return
        }
        val repo = SettingsRepo.open(this)
        setContent {
            GboardTweaksTheme {
                SubScreen(title = stringResource(page.titleRes), onBack = { finish() }) {
                    if (!repo.shared) item { NotSharedWarning() }
                    when (page) {
                        SubPage.SIMP_PINYIN -> pinyinSection(repo, isTrad = false)
                        SubPage.TRAD_PINYIN -> pinyinSection(repo, isTrad = true)
                        SubPage.JAPANESE -> japaneseSection(repo)
                        SubPage.BLIND -> blindSection(repo)
                        SubPage.CLIPBOARD -> item { ClipboardSection(repo) }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_PAGE = "page"

        fun intent(context: Context, page: SubPage): Intent =
            Intent(context, SubPageActivity::class.java).putExtra(EXTRA_PAGE, page.name)
    }
}

// ---------------------------------------------------------------- 拼音

private fun LazyListScope.pinyinSection(repo: SettingsRepo, isTrad: Boolean) {
    val k = if (isTrad) {
        listOf(Prefs.TRAD_CAPS_FILTER, Prefs.TRAD_CAPS_COMMIT, Prefs.TRAD_CAPS_DIGITS, Prefs.TRAD_CAPS_PREVIEW,
            Prefs.TRAD_TIME, Prefs.TRAD_HALFPUNCT, Prefs.TRAD_CALC)
    } else {
        listOf(Prefs.SIMP_CAPS_FILTER, Prefs.SIMP_CAPS_COMMIT, Prefs.SIMP_CAPS_DIGITS, Prefs.SIMP_CAPS_PREVIEW,
            Prefs.SIMP_TIME, Prefs.SIMP_HALFPUNCT, Prefs.SIMP_CALC)
    }
    // 大写字母相关的四项一组，其余（时间、点号、计算）一组
    item {
        SmallTitle(stringResource(if (isTrad) R.string.sub_trad_pinyin_header else R.string.sub_simp_pinyin_header))
        Group {
            PrefSwitch(repo, k[0], MiuixIcons.Regular.Filter,
                stringResource(R.string.sub_py_caps_filter_title), stringResource(R.string.sub_py_caps_filter_sub))
            PrefSwitch(repo, k[1], MiuixIcons.Regular.Send,
                stringResource(R.string.sub_py_caps_commit_title), stringResource(R.string.sub_py_caps_commit_sub))
            PrefSwitch(repo, k[2], MiuixIcons.Regular.Tasks,
                stringResource(R.string.sub_py_caps_digits_title), stringResource(R.string.sub_py_caps_digits_sub))
            PrefSwitch(repo, k[3], MiuixIcons.Regular.Show,
                stringResource(R.string.sub_py_preview_title),
                stringResource(if (isTrad) R.string.sub_py_preview_sub_trad else R.string.sub_py_preview_sub_simp))
        }
        Note(stringResource(R.string.sub_py_caps_note))
    }
    item {
        SmallTitle(stringResource(R.string.sub_py_section_more))
        Group {
            PrefSwitch(repo, k[4], MiuixIcons.Regular.Timer,
                stringResource(R.string.sub_py_time_title), stringResource(R.string.sub_py_time_sub))
            PrefSwitch(repo, k[5], MiuixIcons.Regular.More,
                stringResource(R.string.sub_py_dot_title), stringResource(R.string.sub_py_dot_sub))
            PrefSwitch(repo, k[6], MiuixIcons.Regular.Edit,
                stringResource(R.string.sub_py_calc_title), stringResource(R.string.sub_py_calc_sub))
            if (!isTrad) PrefSwitch(repo, Prefs.SIMP_NINE_DIGITS, MiuixIcons.Regular.GridView,
                stringResource(R.string.sub_py_nine_title), stringResource(R.string.sub_py_nine_sub))
        }
    }
}

// ---------------------------------------------------------------- 日文

private fun LazyListScope.japaneseSection(repo: SettingsRepo) {
    item {
        SmallTitle(stringResource(R.string.sub_japanese))
        Group {
            PrefSwitch(repo, Prefs.JA_HALF, null,
                stringResource(R.string.sub_ja_half_title), stringResource(R.string.sub_ja_half_sub), textIcon = "半")
            PrefSwitch(repo, Prefs.JA_FLICK_KANA, MiuixIcons.Regular.Notes,
                stringResource(R.string.sub_ja_flick_kana_title), stringResource(R.string.sub_ja_flick_kana_sub))
            PrefSwitch(repo, Prefs.JA_FLICK_ALPHA, MiuixIcons.Regular.GridView,
                stringResource(R.string.sub_ja_flick_alpha_title), stringResource(R.string.sub_ja_flick_alpha_sub))
        }
    }
}

// ---------------------------------------------------------------- 盲打模式

private fun LazyListScope.blindSection(repo: SettingsRepo) {
    item {
        SmallTitle(stringResource(R.string.blind_section))
        Group {
            PrefSwitch(repo, Prefs.BLIND_LETTERS, null,
                stringResource(R.string.blind_letters_title), stringResource(R.string.blind_letters_sub), textIcon = "A")
            PrefSwitch(repo, Prefs.BLIND_DIGITS, null,
                stringResource(R.string.blind_digits_title), stringResource(R.string.blind_digits_sub), textIcon = "1")
            PrefSwitch(repo, Prefs.BLIND_SYMBOLS, null,
                stringResource(R.string.blind_symbols_title), stringResource(R.string.blind_symbols_sub), textIcon = "#")
            PrefSwitch(repo, Prefs.BLIND_OTHERS, MiuixIcons.Regular.More,
                stringResource(R.string.blind_others_title), stringResource(R.string.blind_others_sub))
        }
        Note(stringResource(R.string.blind_note))
    }
}

// ---------------------------------------------------------------- 剪贴板

private val CLIP_HOURS_OPTIONS = listOf(
    1 to R.string.clip_hours_1,
    24 to R.string.clip_hours_24,
    72 to R.string.clip_hours_72,
    168 to R.string.clip_hours_168,
    720 to R.string.clip_hours_720,
    0 to R.string.clip_hours_forever,
)

private val CLIP_MAX_PRESETS = listOf(5, 20, 50, 100, 200, 500)

@Composable
private fun clipMaxLabel(count: Int): String =
    if (count == 5) stringResource(R.string.clip_max_5) else pluralStringResource(R.plurals.clip_max_count, count, count)

/** 一组上限：保留时长和条数。设置里没有值时显示 defHours / defMax。 */
@Composable
private fun ClipLimitRows(
    repo: SettingsRepo,
    hoursKey: String,
    maxKey: String,
    defHours: Int,
    defMax: Int,
    enabled: Boolean,
    onChange: () -> Unit = {},
) {
    var hours by remember(defHours) { mutableIntStateOf(repo.getInt(hoursKey, defHours)) }
    var max by remember(defMax) { mutableIntStateOf(repo.getInt(maxKey, defMax)) }
    var showInput by remember { mutableStateOf(false) }

    // 保留时长：预设几档；设置里存着别的值（旧版本留下的）时，把它也列出来
    val hourValues = CLIP_HOURS_OPTIONS.map { it.first }.let { if (hours in it) it else it + hours }
    val hourLabels = hourValues.map { v ->
        CLIP_HOURS_OPTIONS.firstOrNull { it.first == v }?.let { stringResource(it.second) }
            ?: pluralStringResource(R.plurals.clip_hours_custom, v, v)
    }
    OverlayDropdownPreference(
        title = stringResource(R.string.clip_hours_title),
        summary = hourLabels[hourValues.indexOf(hours)],
        startAction = { RowIcon(MiuixIcons.Regular.Recent) },
        items = hourLabels,
        selectedIndex = hourValues.indexOf(hours),
        enabled = enabled,
        onSelectedIndexChange = { i -> hours = hourValues[i]; repo.setInt(hoursKey, hours); onChange() },
    )

    // 条数：预设几档 + 最后一项“自定义”（选了弹出输入框）
    val preset = max in CLIP_MAX_PRESETS
    val maxLabels = CLIP_MAX_PRESETS.map { clipMaxLabel(it) } +
        if (preset) stringResource(R.string.clip_max_custom) else stringResource(R.string.clip_max_custom_current, max)
    OverlayDropdownPreference(
        title = stringResource(R.string.clip_max_title),
        summary = clipMaxLabel(max),
        startAction = { RowIcon(MiuixIcons.Regular.ListView) },
        items = maxLabels,
        selectedIndex = if (preset) CLIP_MAX_PRESETS.indexOf(max) else CLIP_MAX_PRESETS.size,
        enabled = enabled,
        onSelectedIndexChange = { i ->
            if (i == CLIP_MAX_PRESETS.size) showInput = true
            else { max = CLIP_MAX_PRESETS[i]; repo.setInt(maxKey, max); onChange() }
        },
    )

    NumberInputDialog(
        show = showInput,
        title = stringResource(R.string.clip_max_dialog_title),
        label = stringResource(R.string.clip_max_dialog_label),
        initial = max,
        range = 1..9999,
        onConfirm = { max = it; repo.setInt(maxKey, it); onChange() },
        onDismiss = { showInput = false },
    )
}

@Composable
private fun ClipboardSection(repo: SettingsRepo) {
    var enhance by remember { mutableStateOf(repo.getBool(Prefs.CLIP)) }
    var image by remember { mutableStateOf(repo.getBool(Prefs.CLIP_IMG)) }
    var photo by remember { mutableStateOf(repo.getBool(Prefs.CLIP_PHOTO)) }
    // 没单独设过的沿用上一级当前的值，和 Clipboard.Limits 一致：刚打开开关不会多删东西
    val readHours = { repo.getInt(Prefs.CLIP_HOURS, Prefs.DEFAULT_CLIP_HOURS) }
    val readMax = { repo.getInt(Prefs.CLIP_MAX, Prefs.DEFAULT_CLIP_MAX) }
    var allHours by remember { mutableIntStateOf(readHours()) }
    var allMax by remember { mutableIntStateOf(readMax()) }
    var imgHours by remember { mutableIntStateOf(repo.getInt(Prefs.CLIP_IMG_HOURS, allHours)) }
    var imgMax by remember { mutableIntStateOf(repo.getInt(Prefs.CLIP_IMG_MAX, allMax)) }
    val refresh = {
        allHours = readHours(); allMax = readMax()
        imgHours = repo.getInt(Prefs.CLIP_IMG_HOURS, allHours); imgMax = repo.getInt(Prefs.CLIP_IMG_MAX, allMax)
    }
    var photoLimit by remember { mutableStateOf(repo.getBool(Prefs.CLIP_PHOTO_LIMIT)) }

    SmallTitle(stringResource(R.string.sub_clipboard))
    Group {
        PrefSwitch(repo, Prefs.CLIP, MiuixIcons.Regular.Copy,
            stringResource(R.string.clip_enhance_title), stringResource(R.string.clip_enhance_sub),
            onChange = { enhance = it })
        ClipLimitRows(repo, Prefs.CLIP_HOURS, Prefs.CLIP_MAX, Prefs.DEFAULT_CLIP_HOURS, Prefs.DEFAULT_CLIP_MAX, enhance, refresh)
        PrefSwitch(repo, Prefs.CLIP_PASTE_TOP, MiuixIcons.Regular.Sort,
            stringResource(R.string.clip_paste_top_title), stringResource(R.string.clip_paste_top_sub))
    }
    Note(stringResource(R.string.clip_note))

    SmallTitle(stringResource(R.string.clip_group_images))
    Group {
        PrefSwitch(repo, Prefs.CLIP_IMG, MiuixIcons.Regular.Image,
            stringResource(R.string.clip_img_title), stringResource(R.string.clip_img_sub),
            onChange = { image = it })
        if (image) ClipLimitRows(repo, Prefs.CLIP_IMG_HOURS, Prefs.CLIP_IMG_MAX, allHours, allMax, enhance, refresh)
        PrefSwitch(repo, Prefs.CLIP_SHOTS, MiuixIcons.Regular.ScreenCapture,
            stringResource(R.string.clip_shots_title), stringResource(R.string.clip_shots_sub))
    }
    SmallTitle(stringResource(R.string.clip_group_photos))
    Group {
        PrefSwitch(repo, Prefs.CLIP_PHOTO, MiuixIcons.Regular.Photos,
            stringResource(R.string.clip_photo_title), stringResource(R.string.clip_photo_sub),
            onChange = { photo = it })
        if (photo) {
            PrefSwitch(repo, Prefs.CLIP_PHOTO_LIMIT, MiuixIcons.Regular.Album,
                stringResource(R.string.clip_photo_limit_title), stringResource(R.string.clip_photo_limit_sub),
                onChange = { photoLimit = it })
            if (photoLimit) ClipLimitRows(repo, Prefs.CLIP_PHOTO_HOURS, Prefs.CLIP_PHOTO_MAX,
                if (image) imgHours else allHours,
                if (image) imgMax else allMax, enhance)
        }
    }
    Note(stringResource(R.string.clip_images_note))
}
