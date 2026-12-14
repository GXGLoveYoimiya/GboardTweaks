package com.gxgloveyoimiya.gboardtweaks

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ColorPicker
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ACCENT_PRESETS = listOf(
    0xFF5E97F6.toInt(), 0xFF1A73E8.toInt(), 0xFF00ACC1.toInt(), 0xFF009688.toInt(),
    0xFF43A047.toInt(), 0xFF7CB342.toInt(), 0xFFFDD835.toInt(), 0xFFFFB300.toInt(),
    0xFFFB8C00.toInt(), 0xFFF4511E.toInt(), 0xFFE53935.toInt(), 0xFFD81B60.toInt(),
    0xFFEC407A.toInt(), 0xFFF48FB1.toInt(), 0xFF8E24AA.toInt(), 0xFF5E35B1.toInt(),
    0xFF3949AB.toInt(), 0xFF6D4C41.toInt(), 0xFF757575.toInt(), 0xFF546E7A.toInt(),
    0xFF212121.toInt(), 0xFFFFFFFF.toInt(),
)

private val ACCENT_MODES = listOf(
    Prefs.MODE_OFF to R.string.accent_mode_off,
    Prefs.MODE_WALLPAPER to R.string.accent_mode_wallpaper,
    Prefs.MODE_IMAGE to R.string.accent_mode_image,
    Prefs.MODE_CUSTOM to R.string.accent_mode_custom,
)

private val ACCENT_TONE_RES = intArrayOf(
    R.string.accent_tone_light,
    R.string.accent_tone_mid,
    R.string.accent_tone_dark,
)

/** 自定义主题强调色：取色方式 → 深浅三档 / 自选颜色 → 应用（保存并重启 Gboard）。 */
class AccentActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val repo = SettingsRepo.open(this)
        setContent {
            GboardTweaksTheme { AccentScreen(repo, onBack = { finish() }) }
        }
    }
}

@Composable
private fun AccentScreen(repo: SettingsRepo, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(repo.getString(Prefs.ACCENT_MODE, Prefs.MODE_OFF)) }
    var tone by remember { mutableIntStateOf(repo.getInt(Prefs.ACCENT_TONE, 0).coerceIn(0, 2)) }
    var color by remember { mutableIntStateOf(repo.getInt(Prefs.ACCENT_COLOR, Prefs.DEFAULT_COLOR) or 0xFF000000.toInt()) }
    var hex by remember { mutableStateOf("%06X".format(color and 0xFFFFFF)) }
    // 预设色或色码改了颜色时换个 key 重建取色器，让它显示新颜色
    var pickerKey by remember { mutableIntStateOf(0) }

    var imageLoading by remember { mutableStateOf(false) }
    var imageAttempted by remember { mutableStateOf(false) }
    var imageBase by remember { mutableStateOf<Int?>(null) }
    var imageMsg by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(mode) {
        if (mode == Prefs.MODE_IMAGE && !imageAttempted && !imageLoading) {
            imageLoading = true
            val (base, msg) = withContext(Dispatchers.IO) { RootShell.loadImageBaseColor(context) }
            imageBase = base
            imageMsg = msg
            if (base != null) repo.cacheImageBaseColor(base)
            imageLoading = false
            imageAttempted = true
        }
    }

    val tones: IntArray? = when (mode) {
        Prefs.MODE_WALLPAPER -> remember { ThemeAccent.systemTones(context) }
        Prefs.MODE_IMAGE -> imageBase?.let { ThemeAccent.tonesFromBase(it) }
        else -> null
    }

    fun setColor(c: Int, fromHex: Boolean = false) {
        color = c or 0xFF000000.toInt()
        if (!fromHex) hex = "%06X".format(color and 0xFFFFFF)
    }

    val okMsg = stringResource(RootShell.MSG_RESTART_OK)
    val failMsg = stringResource(RootShell.MSG_RESTART_FAIL)

    SubScreen(
        title = stringResource(R.string.accent_title),
        onBack = onBack,
        bottomBar = {
            BottomAction(text = stringResource(R.string.accent_apply), enabled = true, busy = saving) {
                saving = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        repo.saveAccent(mode, color, tone)
                        RootShell.restartGboard()
                    }
                    saving = false
                    Toast.makeText(context, if (ok) okMsg else failMsg, Toast.LENGTH_SHORT).show()
                }
            }
        },
    ) {
        if (!repo.shared) item { NotSharedWarning() }
        item { Note(stringResource(R.string.accent_desc)) }

        item {
            SmallTitle(stringResource(R.string.accent_section_source))
            Group {
                val labels = ACCENT_MODES.map { stringResource(it.second) }
                val index = ACCENT_MODES.indexOfFirst { it.first == mode }.coerceAtLeast(0)
                OverlayDropdownPreference(
                    title = stringResource(R.string.accent_section_source),
                    summary = labels[index],
                    startAction = { RowIcon(MiuixIcons.Regular.Theme) },
                    items = labels,
                    selectedIndex = index,
                    onSelectedIndexChange = { mode = ACCENT_MODES[it].first },
                )
            }
        }

        if (mode == Prefs.MODE_WALLPAPER || mode == Prefs.MODE_IMAGE) item {
            SmallTitle(stringResource(R.string.accent_section_tone))
            Group {
                Box(modifier = Modifier.padding(16.dp)) {
                    when {
                        mode == Prefs.MODE_IMAGE && imageLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Spinner()
                            Text(stringResource(R.string.accent_image_loading), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }

                        tones != null -> Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            for (i in 0 until 3) ToneSwatch(
                                color = tones[i],
                                label = stringResource(ACCENT_TONE_RES[i]),
                                selected = i == tone,
                                modifier = Modifier.weight(1f),
                                onClick = { tone = i },
                            )
                        }

                        else -> Text(
                            if (mode == Prefs.MODE_WALLPAPER) stringResource(R.string.accent_wallpaper_unsupported) else imageMsg,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }

        if (mode == Prefs.MODE_CUSTOM) item {
            SmallTitle(stringResource(R.string.accent_section_pick))
            Group {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ACCENT_PRESETS.chunked(6).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (i in 0 until 6) {
                                val preset = row.getOrNull(i)
                                if (preset == null) {
                                    Spacer(Modifier.weight(1f))
                                } else {
                                    Swatch(
                                        color = preset,
                                        selected = (preset and 0xFFFFFF) == (color and 0xFFFFFF),
                                        modifier = Modifier.weight(1f).aspectRatio(1f),
                                        onClick = { setColor(preset); pickerKey++ },
                                    )
                                }
                            }
                        }
                    }
                    key(pickerKey) {
                        ColorPicker(
                            color = Color(color),
                            onColorChanged = { c -> setColor(c.toArgb()) },
                        )
                    }
                    TextField(
                        value = hex,
                        onValueChange = { raw ->
                            hex = raw.removePrefix("#").filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }.take(6).uppercase()
                            if (hex.length == 6) hex.toIntOrNull(16)?.let { setColor(it, fromHex = true); pickerKey++ }
                        },
                        label = stringResource(R.string.accent_hex_label),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            SmallTitle(stringResource(R.string.accent_section_entry))
            Group {
                PrefSwitch(repo, Prefs.ACCENT_ENTRY, MiuixIcons.Regular.Link,
                    stringResource(R.string.accent_entry_title), stringResource(R.string.accent_entry_sub))
            }
        }
    }
}

/** 圆形色块，选中时加主色描边和对号。 */
@Composable
private fun Swatch(color: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Color(color or 0xFF000000.toInt())
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(c)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(
            Icons.Rounded.Check,
            contentDescription = null,
            tint = if (c.luminance() > 0.45f) Color(0xFF111111) else Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 深浅三档里的一档：大色块 + 名称 + 色码。 */
@Composable
private fun ToneSwatch(color: Int, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Swatch(color, selected, Modifier.size(64.dp), onClick)
        Spacer(Modifier.height(8.dp))
        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
        Text(
            "#%06X".format(color and 0xFFFFFF),
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
    }
}
