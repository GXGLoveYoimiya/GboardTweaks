package com.gxgloveyoimiya.gboardtweaks

import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 全部页面共用的 MIUIX 主题（跟随系统深浅色）。 */
@Composable
fun GboardTweaksTheme(content: @Composable () -> Unit) {
    val controller = remember { ThemeController(ColorSchemeMode.System) }
    MiuixTheme(controller = controller, content = content)
}

/** MIUI 大标题（上滑收起）+ 可回弹的列表；子页面带返回键。 */
@Composable
fun PageList(
    title: String,
    bottom: Dp = 0.dp,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    userScrollEnabled: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    val scrollBehavior: ScrollBehavior = MiuixScrollBehavior()
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = title,
            scrollBehavior = scrollBehavior,
            navigationIcon = {
                if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.padding(start = 12.dp)) {
                    Icon(
                        MiuixIcons.Regular.Back,
                        contentDescription = stringResource(R.string.common_back),
                        tint = MiuixTheme.colorScheme.onBackground,
                    )
                }
            },
            actions = actions,
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .scrollEndHaptic()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(bottom = bottom + 12.dp),
            userScrollEnabled = userScrollEnabled,
            overscrollEffect = null,
            content = content,
        )
    }
}

/** 子页面：PageList 外面套一层 Scaffold，底部可以放固定按钮（应用、重新检查）。 */
@Composable
fun SubScreen(
    title: String,
    onBack: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Scaffold(bottomBar = bottomBar) { inner ->
        PageList(
            title = title,
            bottom = inner.calculateBottomPadding(),
            onBack = onBack,
            content = content,
        )
    }
}

/** 一组设置项：MIUI 风格的圆角卡片，组与组之间留出间距。 */
@Composable
fun Group(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) { content() }
}

/** 行首图标（黑色实心图标）。 */
@Composable
fun RowIcon(v: ImageVector) {
    Icon(
        v,
        contentDescription = null,
        tint = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier.padding(end = 16.dp).size(24.dp),
    )
}

/** 用一个字当图标（简 / 繁 / あ），描边圆角方框，大小和 RowIcon 一致。 */
@Composable
fun TextIcon(ch: String) {
    val c = MiuixTheme.colorScheme.onBackground
    Box(
        modifier = Modifier
            .padding(end = 16.dp)
            .size(24.dp)
            .border(1.6.dp, c, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            ch,
            color = c,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
}

/** 开关设置：点整行或开关都能切换，改完立即写入（Gboard 重启后生效）。 */
@Composable
fun PrefSwitch(
    repo: SettingsRepo,
    key: String,
    icon: ImageVector?,
    title: String,
    summary: String,
    textIcon: String? = null, // 用字当图标时传这个（icon 传 null）
    onChange: (Boolean) -> Unit = {},
) {
    var on by remember { mutableStateOf(repo.getBool(key)) }
    SwitchPreference(
        title = title,
        summary = summary,
        startAction = { if (textIcon != null) TextIcon(textIcon) else if (icon != null) RowIcon(icon) },
        checked = on,
        onCheckedChange = { v -> on = v; repo.setBool(key, v); onChange(v) },
    )
}

/** 模块没在 LSPosed 里启用时的提示卡片（设置没法传给 Gboard）。 */
@Composable
fun NotSharedWarning() {
    val dark = isSystemInDarkTheme()
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        colors = CardDefaults.defaultColors(color = if (dark) Color(0xFF3F1F1F) else Color(0xFFFDE4E4)),
    ) {
        Text(
            stringResource(R.string.common_not_shared_warning),
            color = MiuixTheme.colorScheme.error,
            fontSize = 14.sp,
            modifier = Modifier.padding(16.dp),
        )
    }
}

/** 卡片下方的灰色说明文字。 */
@Composable
fun Note(text: String) {
    Text(
        text,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
    )
}

/** MIUI 对话框底部的两个按钮：左边取消，右边主色确认。 */
@Composable
fun DialogButtons(
    cancel: String,
    confirm: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
) {
    Row(horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(text = cancel, onClick = onCancel, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(20.dp))
        TextButton(
            text = confirm,
            onClick = onConfirm,
            enabled = confirmEnabled,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.textButtonColorsPrimary(),
        )
    }
}

@Composable
fun Spinner() {
    Box(modifier = Modifier.padding(end = 8.dp)) {
        InfiniteProgressIndicator(color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

/** 底部固定的大按钮（主色），子页面的“应用”“重新检查”用。 */
@Composable
fun BottomAction(text: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 12.dp),
    ) {
        Button(
            onClick = onClick,
            enabled = enabled && !busy,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            if (busy) {
                InfiniteProgressIndicator(color = MiuixTheme.colorScheme.onPrimary, size = 20.dp)
                Spacer(Modifier.width(10.dp))
            }
            Text(text, color = MiuixTheme.colorScheme.onPrimary, fontSize = 16.sp)
        }
    }
}

/** 输入一个整数的对话框（剪贴板“自定义条数”用）。 */
@Composable
fun NumberInputDialog(
    show: Boolean,
    title: String,
    label: String,
    initial: Int,
    range: IntRange,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(show) { mutableStateOf(initial.toString()) }
    val value = text.toIntOrNull()
    val valid = value != null && value in range
    OverlayDialog(show = show, title = title, onDismissRequest = onDismiss) {
        TextField(
            value = text,
            onValueChange = { t -> text = t.filter { it.isDigit() }.take(5) },
            label = label,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        if (!valid) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.common_number_range_error, range.first, range.last),
                color = MiuixTheme.colorScheme.error,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(24.dp))
        DialogButtons(
            cancel = stringResource(R.string.common_cancel),
            confirm = stringResource(R.string.common_ok),
            onCancel = onDismiss,
            onConfirm = { if (valid) { onConfirm(value); onDismiss() } },
            confirmEnabled = valid,
        )
    }
}
