package com.gxgloveyoimiya.gboardtweaks

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Community
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Hide
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.HorizontalSplit
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Report
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.Translate
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Update
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

/** 主界面：MIUIX 风格，底栏分 主页 / 功能 / 设置 三页（布局照 Re:QQ Music）。 */
class MainActivity : LocalizedActivity() {
    private lateinit var repo: SettingsRepo

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        repo = SettingsRepo.open(this)
        setContent {
            GboardTweaksTheme { App(repo) }
        }
    }

    companion object {
        /** 适配并测试过的 Gboard 版本（模块依赖它的内部类，版本不同可能部分失效）。 */
        const val TESTED_GBOARD = "18.8.4"
        const val REPO = "https://github.com/GXGLoveYoimiya/GboardTweaks"
        private const val UI_PREFS = "ui"
        const val KEY_FLOATING_NAV = "floating_nav"
        const val KEY_NAV_BLUR = "nav_blur"
        fun uiPrefs(c: Context) = c.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
    }
}

// ---------------------------------------------------------------- 功能分类与计数

/** 功能页的分类：标题、图标、进入哪个页面、算“已开启”用的开关。 */
private enum class Category(val keys: List<String>) {
    SIMP(listOf(Prefs.SIMP_CAPS_FILTER, Prefs.SIMP_CAPS_COMMIT, Prefs.SIMP_CAPS_DIGITS, Prefs.SIMP_CAPS_PREVIEW,
        Prefs.SIMP_TIME, Prefs.SIMP_HALFPUNCT, Prefs.SIMP_CALC, Prefs.SIMP_NINE_DIGITS)),
    TRAD(listOf(Prefs.TRAD_CAPS_FILTER, Prefs.TRAD_CAPS_COMMIT, Prefs.TRAD_CAPS_DIGITS, Prefs.TRAD_CAPS_PREVIEW,
        Prefs.TRAD_TIME, Prefs.TRAD_HALFPUNCT, Prefs.TRAD_CALC)),
    JA(listOf(Prefs.JA_HALF, Prefs.JA_FLICK_KANA, Prefs.JA_FLICK_ALPHA)),
    CLIP(listOf(Prefs.CLIP, Prefs.CLIP_PASTE_TOP, Prefs.CLIP_IMG, Prefs.CLIP_PHOTO, Prefs.CLIP_PHOTO_LIMIT, Prefs.CLIP_SHOTS)),
    ACCENT(emptyList()),
    BLIND(listOf(Prefs.BLIND_LETTERS, Prefs.BLIND_DIGITS, Prefs.BLIND_SYMBOLS, Prefs.BLIND_OTHERS));

    /** 已开启的项数（强调色另算“取色方式不是关闭”）。 */
    fun enabled(repo: SettingsRepo): Int = keys.count { repo.getBool(it) } + when (this) {
        ACCENT -> if (repo.getString(Prefs.ACCENT_MODE, Prefs.MODE_OFF) != Prefs.MODE_OFF) 1 else 0
        else -> 0
    }

    fun total(): Int = keys.size + if (this == ACCENT) 1 else 0
}

private fun countEnabled(repo: SettingsRepo) =
    Category.entries.sumOf { it.enabled(repo) } + if (repo.getBool(Prefs.KB_HEIGHT)) 1 else 0

private fun appVersion(c: Context): Pair<String, Long> = try {
    val pi = c.packageManager.getPackageInfo(c.packageName, 0)
    (pi.versionName ?: "?") to pi.longVersionCode
} catch (_: Throwable) {
    "?" to 0L
}

/** Gboard 版本号只取前三段（18.6.11.1002251336-release-arm64-v8a → 18.6.11）。 */
private fun gboardVersion(c: Context): String? = try {
    val v = c.packageManager.getPackageInfo(RootShell.GBOARD_PKG, 0).versionName ?: "?"
    Regex("""^\d+(\.\d+){0,2}""").find(v)?.value ?: v
} catch (_: Throwable) {
    null
}

private fun openUrl(context: Context, url: String) {
    // 没有浏览器时 startActivity 会抛异常，不让界面闪退
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun openGboard(context: Context) {
    runCatching { context.startActivity(context.packageManager.getLaunchIntentForPackage(RootShell.GBOARD_PKG)) }
}

private val Green = Color(0xFF36D167)

// ---------------------------------------------------------------- 外框：底栏 + 左右翻页

@Composable
private fun App(repo: SettingsRepo) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui = remember { MainActivity.uiPrefs(context) }
    val pager = rememberPagerState(pageCount = { 3 })
    val labels = listOf(
        stringResource(R.string.nav_home),
        stringResource(R.string.nav_features),
        stringResource(R.string.nav_settings),
    )
    val icons = listOf(MiuixIcons.Regular.Home, MiuixIcons.Regular.Tune, MiuixIcons.Regular.Settings)

    // 从子页面回来时重新数一遍已开启的功能
    var enabledCount by remember { mutableIntStateOf(countEnabled(repo)) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                enabledCount = countEnabled(repo)
                refreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val backdrop = rememberLayerBackdrop()
    var floating by remember { mutableStateOf(ui.getBoolean(MainActivity.KEY_FLOATING_NAV, false)) }
    var blur by remember { mutableStateOf(ui.getBoolean(MainActivity.KEY_NAV_BLUR, false)) }
    val useBlur = floating && blur && Build.VERSION.SDK_INT >= 33 // Android 12 不做模糊
    // 切页动画缩短：默认的弹簧动画太拖沓
    val go = { i: Int -> scope.launch { pager.animateScrollToPage(i, animationSpec = spring(dampingRatio = 1f, stiffness = 900f)) }; Unit }

    Scaffold(
        bottomBar = {
            if (floating) {
                GlassNavigationBar(
                    items = labels.mapIndexed { i, t -> GlassNavigationItem(icon = icons[i], label = t) },
                    selectedIndex = pager.targetPage,
                    onSelect = { go(it) },
                    backdrop = if (useBlur) backdrop else null, // 不模糊时用卡片底色填充
                    selectedColor = MiuixTheme.colorScheme.primary,
                    indicatorColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
                    indicatorPressedColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                    modifier = Modifier.padding(start = 72.dp, end = 72.dp, bottom = 8.dp),
                    height = 64.dp,
                )
            } else {
                NavigationBar {
                    labels.forEachIndexed { i, t ->
                        NavigationBarItem(selected = pager.targetPage == i, onClick = { go(i) }, icon = icons[i], label = t)
                    }
                }
            }
        },
    ) { outer ->
        val bottom = outer.calculateBottomPadding()
        // 方向锁（和系统 ViewPager 一样）：一次手势先看手指主要往哪个方向走，
        // 横向为主就只翻页、列表不动；纵向为主就只滚列表、不翻页；直到松手才解除。
        val slop = LocalViewConfiguration.current.touchSlop
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .fillMaxSize()
                .then(if (useBlur) Modifier.layerBackdrop(backdrop) else Modifier)
                .pointerInput(slop) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        gestureAxis.intValue = AXIS_NONE
                        var total = Offset.Zero
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            if (gestureAxis.intValue == AXIS_NONE) {
                                total += c.position - c.previousPosition
                                if (total.getDistance() > slop * 0.5f) {
                                    gestureAxis.intValue = if (abs(total.x) > abs(total.y)) AXIS_H else AXIS_V
                                }
                            }
                        }
                        gestureAxis.intValue = AXIS_NONE
                    }
                },
            beyondViewportPageCount = 2,
            userScrollEnabled = gestureAxis.intValue != AXIS_V,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pager,
                snapAnimationSpec = spring(dampingRatio = 1f, stiffness = 900f),
            ),
        ) { page ->
            when (page) {
                0 -> HomePage(repo, enabledCount, go, bottom)
                1 -> FeaturesPage(labels[1], repo, refreshKey, bottom)
                else -> SettingsPage(labels[2], repo, floating, { floating = it; ui.edit().putBoolean(MainActivity.KEY_FLOATING_NAV, it).apply() },
                    blur, { blur = it; ui.edit().putBoolean(MainActivity.KEY_NAV_BLUR, it).apply() }, bottom)
            }
        }
    }
}

// 当前手势被锁定的方向
private const val AXIS_NONE = 0
private const val AXIS_H = 1
private const val AXIS_V = 2
private val gestureAxis = mutableIntStateOf(AXIS_NONE)

// ---------------------------------------------------------------- 主页

@Composable
private fun HomePage(repo: SettingsRepo, enabled: Int, go: (Int) -> Unit, bottom: Dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gboard = remember { gboardVersion(context) }
    val mismatch = gboard != null && gboard != MainActivity.TESTED_GBOARD
    val (verName, verCode) = remember { appVersion(context) }
    var restarting by remember { mutableStateOf(false) }
    val view = LocalView.current

    val okMsg = stringResource(RootShell.MSG_RESTART_OK)
    val failMsg = stringResource(RootShell.MSG_RESTART_FAIL)
    fun restart() {
        if (restarting) return
        restarting = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { RootShell.restartGboard() }
            restarting = false
            Toast.makeText(context, if (ok) okMsg else failMsg, Toast.LENGTH_SHORT).show()
        }
    }

    // 右上角：重新启动 Gboard（改完开关后用），重启中显示转圈
    PageList(stringResource(R.string.app_name), bottom = bottom, userScrollEnabled = gestureAxis.intValue != AXIS_H, actions = {
        // 点了只给一下触感反馈，不换图标、不转圈；重启完弹提示。重启进行中再点不重复执行
        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                restart()
            },
            enabled = gboard != null,
            modifier = Modifier.padding(end = 4.dp),
        ) {
            Icon(MiuixIcons.Regular.Refresh, contentDescription = stringResource(R.string.main_restart_gboard),
                tint = MiuixTheme.colorScheme.onBackground)
        }
    }) {
        item { StatusCard(repo.shared, verName) }

        // 两张小卡片：已开启的功能数（点了去功能页）、Gboard 版本（点了打开 Gboard）
        item {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatCard(
                    value = "$enabled",
                    label = stringResource(R.string.stat_features),
                    modifier = Modifier.weight(1f),
                    onClick = { go(1) },
                )
                StatCard(
                    value = gboard ?: "—",
                    label = stringResource(if (gboard != null) R.string.info_gboard else R.string.info_gboard_missing),
                    modifier = Modifier.weight(1f),
                    onClick = { if (gboard != null) openGboard(context) },
                )
            }
        }

        // 信息：模块、Gboard、适配版本、Android（版本对不上时在卡片里提示）
        item {
            Group {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    BasicComponent(title = stringResource(R.string.info_module), summary = "$verName ($verCode)")
                    BasicComponent(title = stringResource(R.string.info_gboard), summary = gboard ?: stringResource(R.string.info_gboard_missing))
                    BasicComponent(title = stringResource(R.string.info_tested), summary = MainActivity.TESTED_GBOARD)
                    BasicComponent(title = stringResource(R.string.info_android), summary = Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
                    if (mismatch) Text(
                        stringResource(R.string.info_gboard_mismatch),
                        color = MiuixTheme.colorScheme.error,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    )
                }
            }
        }
    }
}

/** 主页顶部状态卡片：浅绿底、大字“工作中”、右下角露出一半的大对号（未启用时是浅红底和叹号）。 */
@Composable
private fun StatusCard(active: Boolean, version: String) {
    val dark = isSystemInDarkTheme()
    val accent = if (active) Green else MiuixTheme.colorScheme.error
    val bg = when {
        active && dark -> Color(0xFF1B3A26)
        active -> Color(0xFFDFF8E5)
        dark -> Color(0xFF3F1F1F)
        else -> Color(0xFFFDE4E4)
    }
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(top = 12.dp, bottom = 12.dp),
        colors = CardDefaults.defaultColors(color = bg),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(170.dp)) {
            Icon(
                if (active) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .size(150.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = 30.dp, y = 30.dp),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, bottom = 18.dp, end = 110.dp),
            ) {
                Text(
                    stringResource(if (active) R.string.status_working else R.string.status_inactive),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (active) stringResource(R.string.status_version, version)
                    else stringResource(R.string.status_inactive_summary),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Text(label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 14.sp, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------- 功能

@Composable
private fun FeaturesPage(title: String, repo: SettingsRepo, refreshKey: Int, bottom: Dp) {
    val context = LocalContext.current
    // 强调色的说明和色点：语言变了或从子页面回来时重新取
    val configuration = LocalConfiguration.current
    var accentDesc by remember { mutableStateOf(repo.describeAccent(context)) }
    var accentDot by remember { mutableStateOf(repo.currentAccentDisplayColor(context)) }
    LaunchedEffect(configuration, refreshKey) {
        accentDesc = repo.describeAccent(context)
        accentDot = repo.currentAccentDisplayColor(context)
    }

    @Composable
    fun count(c: Category): String {
        val n = c.enabled(repo)
        return if (n == 0) stringResource(R.string.features_none_on)
        else pluralStringResource(R.plurals.features_on, n, n, c.total())
    }

    fun open(page: SubPage) = context.startActivity(SubPageActivity.intent(context, page))

    PageList(title, bottom = bottom, userScrollEnabled = gestureAxis.intValue != AXIS_H) {
        if (!repo.shared) item { NotSharedWarning() }
        // 功能自检放最上面：Gboard 每次启动时记录各挂钩是否成功
        item {
            Group {
                ArrowPreference(
                    title = stringResource(R.string.main_status_title),
                    summary = stringResource(R.string.main_status_subtitle),
                    startAction = { RowIcon(MiuixIcons.Regular.Ok) },
                    onClick = { context.startActivity(Intent(context, StatusActivity::class.java)) },
                )
            }
        }
        item {
            SmallTitle(stringResource(R.string.main_section_input))
            Group {
                key(refreshKey) {
                    ArrowPreference(
                        title = stringResource(R.string.sub_simp_pinyin),
                        summary = stringResource(R.string.main_pinyin_subtitle) + "\n" + count(Category.SIMP),
                        startAction = { TextIcon("简") },
                        onClick = { open(SubPage.SIMP_PINYIN) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.sub_trad_pinyin),
                        summary = stringResource(R.string.main_pinyin_subtitle) + "\n" + count(Category.TRAD),
                        startAction = { TextIcon("繁") },
                        onClick = { open(SubPage.TRAD_PINYIN) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.sub_japanese),
                        summary = stringResource(R.string.main_ja_subtitle) + "\n" + count(Category.JA),
                        startAction = { TextIcon("あ") },
                        onClick = { open(SubPage.JAPANESE) },
                    )
                    // 盲打模式：对所有语言的键盘生效
                    ArrowPreference(
                        title = stringResource(R.string.blind_title),
                        summary = stringResource(R.string.blind_sub) + "\n" + count(Category.BLIND),
                        startAction = { RowIcon(MiuixIcons.Regular.Hide) },
                        onClick = { open(SubPage.BLIND) },
                    )
                    PrefSwitch(repo, Prefs.KB_HEIGHT, MiuixIcons.Regular.HorizontalSplit,
                        stringResource(R.string.kb_height_title), stringResource(R.string.kb_height_sub))
                }
            }
        }
        item {
            SmallTitle(stringResource(R.string.main_section_other))
            Group {
                key(refreshKey) {
                    ArrowPreference(
                        title = stringResource(R.string.sub_clipboard),
                        summary = stringResource(R.string.main_clip_subtitle) + "\n" + count(Category.CLIP),
                        startAction = { RowIcon(MiuixIcons.Regular.Copy) },
                        onClick = { open(SubPage.CLIPBOARD) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.accent_title),
                        summary = accentDesc,
                        startAction = { RowIcon(MiuixIcons.Regular.Theme) },
                        endActions = {
                            accentDot?.let { dot ->
                                Box(
                                    Modifier
                                        .padding(end = 8.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(dot)),
                                )
                            }
                        },
                        onClick = { context.startActivity(Intent(context, AccentActivity::class.java)) },
                    )
                }
            }
        }
        item { Note(stringResource(R.string.main_footer_note)) }
    }
}

// ---------------------------------------------------------------- 设置

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Latest(val version: String) : UpdateState
    data class Available(val version: String, val url: String, val notes: String) : UpdateState
    data object Failed : UpdateState
}

@Composable
private fun SettingsPage(
    title: String,
    repo: SettingsRepo,
    floating: Boolean, setFloating: (Boolean) -> Unit,
    blur: Boolean, setBlur: (Boolean) -> Unit,
    bottom: Dp,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (verName, _) = remember { appVersion(context) }
    var update by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    var showNotes by remember { mutableStateOf(false) }
    val icon = remember {
        context.packageManager.getApplicationIcon(context.packageName).toBitmap(256, 256).asImageBitmap()
    }

    fun checkNow() {
        if (update == UpdateState.Checking) return
        update = UpdateState.Checking
        scope.launch {
            update = withContext(Dispatchers.IO) {
                runCatching { UpdateCheck.fetchLatest() }.fold(
                    onSuccess = { r ->
                        if (UpdateCheck.compare(r.version, verName) > 0)
                            UpdateState.Available(r.version, r.url, UpdateCheck.notes(r.body, context.resources.configuration.locales[0]))
                        else UpdateState.Latest(r.version)
                    },
                    onFailure = { UpdateState.Failed },
                )
            }
            if (update is UpdateState.Available) showNotes = true
        }
    }

    PageList(title, bottom = bottom, userScrollEnabled = gestureAxis.intValue != AXIS_H) {
        item {
            SmallTitle(stringResource(R.string.settings_section_general))
            Group {
                val options = listOf(
                    stringResource(R.string.lang_system),
                    stringResource(R.string.lang_zh_hans),
                    stringResource(R.string.lang_zh_hant),
                    stringResource(R.string.lang_ja),
                    stringResource(R.string.lang_en),
                )
                var lang by remember { mutableIntStateOf(AppLanguage.current(context)) }
                // 语言在系统设置里改了也要跟上（主页不重建）
                val configuration = LocalConfiguration.current
                LaunchedEffect(configuration) { lang = AppLanguage.current(context) }
                OverlayDropdownPreference(
                    title = stringResource(R.string.main_language_title),
                    summary = stringResource(R.string.lang_summary),
                    startAction = { RowIcon(MiuixIcons.Regular.Translate) },
                    items = options,
                    selectedIndex = lang,
                    onSelectedIndexChange = { i ->
                        if (i != lang) {
                            lang = i
                            val activity = context as? Activity
                            // 等下拉菜单和屏幕变暗的淡出动画放完再切：动画中途切语言会让整个屏幕闪一下
                            if (activity != null) scope.launch {
                                delay(450)
                                AppLanguage.set(activity, i)
                            }
                        }
                    },
                )
                SwitchPreference(
                    title = stringResource(R.string.pref_floating_nav),
                    summary = stringResource(R.string.pref_floating_nav_summary),
                    startAction = { RowIcon(MiuixIcons.Regular.Layers) },
                    checked = floating,
                    onCheckedChange = setFloating,
                )
                // 只有开着悬浮底栏时才有“模糊”可选
                if (floating) SwitchPreference(
                    title = stringResource(R.string.pref_nav_blur),
                    summary = stringResource(R.string.pref_nav_blur_summary),
                    startAction = { RowIcon(MiuixIcons.Regular.Hide) },
                    checked = blur,
                    onCheckedChange = setBlur,
                )
                PrefSwitch(repo, Prefs.GBOARD_ENTRY, MiuixIcons.Regular.Link,
                    stringResource(R.string.gboard_entry_title), stringResource(R.string.gboard_entry_sub))
            }
        }

        item {
            SmallTitle(stringResource(R.string.settings_section_update))
            Group {
                val u = update
                ArrowPreference(
                    title = if (u is UpdateState.Available) stringResource(R.string.settings_new_version, u.version)
                    else stringResource(R.string.settings_check_now),
                    summary = when (u) {
                        UpdateState.Idle -> stringResource(R.string.settings_version, verName)
                        UpdateState.Checking -> stringResource(R.string.settings_checking)
                        is UpdateState.Latest -> stringResource(R.string.settings_up_to_date, verName)
                        is UpdateState.Available -> stringResource(R.string.settings_tap_to_download, verName)
                        UpdateState.Failed -> stringResource(R.string.settings_check_failed)
                    },
                    startAction = { RowIcon(MiuixIcons.Regular.Update) },
                    enabled = u != UpdateState.Checking,
                    endActions = { if (u == UpdateState.Checking) Spinner() },
                    onClick = { if (u is UpdateState.Available) showNotes = true else checkNow() },
                )
            }
        }

        item {
            SmallTitle(stringResource(R.string.settings_section_about))
            Group {
                BasicComponent(
                    title = stringResource(R.string.app_name),
                    summary = stringResource(R.string.settings_version, verName),
                    startAction = {
                        Image(icon, contentDescription = null,
                            modifier = Modifier.padding(end = 16.dp).size(40.dp).clip(RoundedCornerShape(10.dp)))
                    },
                )
                listOf(
                    Triple(MiuixIcons.Regular.Link, R.string.settings_project, MainActivity.REPO),
                    Triple(MiuixIcons.Regular.Report, R.string.settings_issues, MainActivity.REPO + "/issues"),
                    Triple(MiuixIcons.Regular.Contacts, R.string.settings_author, "https://github.com/GXGLoveYoimiya"),
                    Triple(MiuixIcons.Regular.Community, R.string.settings_blog, "https://gxgloveyoimiya.github.io"),
                    Triple(MiuixIcons.Regular.Favorites, R.string.settings_donate, "https://gxgloveyoimiya.github.io/donate"),
                ).forEach { (ic, label, url) ->
                    ArrowPreference(
                        title = stringResource(label),
                        summary = url.removePrefix("https://"),
                        startAction = { RowIcon(ic) },
                        onClick = { openUrl(context, url) },
                    )
                }
                BasicComponent(
                    title = stringResource(R.string.settings_license),
                    summary = stringResource(R.string.settings_license_gpl3),
                    startAction = { RowIcon(MiuixIcons.Regular.Info) },
                )
            }
        }
    }

    val avail = update as? UpdateState.Available
    OverlayDialog(
        show = showNotes && avail != null,
        title = avail?.let { stringResource(R.string.update_title, it.version) },
        onDismissRequest = { showNotes = false },
    ) {
        if (avail != null) {
            Text(
                listOf(stringResource(R.string.update_text, verName), avail.notes)
                    .filter { it.isNotEmpty() }.joinToString("\n\n"),
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            )
            Spacer(Modifier.height(24.dp))
            DialogButtons(
                cancel = stringResource(R.string.update_later),
                confirm = stringResource(R.string.update_download),
                onCancel = { showNotes = false },
                onConfirm = { showNotes = false; openUrl(context, avail.url) },
            )
        }
    }
}
