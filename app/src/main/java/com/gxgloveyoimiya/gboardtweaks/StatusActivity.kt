package com.gxgloveyoimiya.gboardtweaks

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class StatusItem(val name: String, val good: Boolean, val detail: String)

private data class StatusReport(
    val version: String,
    val timeMs: Long,
    val okCount: Int,
    val badCount: Int,
    val outdated: Boolean,
    val items: List<StatusItem>,
)

/** 功能自检：读 Gboard 启动时写下的挂钩结果。 */
class StatusActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val installedTime = try {
            packageManager.getPackageInfo(packageName, 0).lastUpdateTime
        } catch (_: Throwable) {
            0L
        }
        setContent {
            GboardTweaksTheme { StatusScreen(installedTime, onBack = { finish() }) }
        }
    }
}

private fun parseStatus(raw: String, installedTime: Long): StatusReport? {
    if (raw.isBlank()) return null
    var ver = "?"
    var time = 0L
    var ok = 0
    var bad = 0
    val items = mutableListOf<StatusItem>()
    for (line in raw.split('\n')) {
        val f = line.split('\t')
        if (f.size < 2) continue
        when (f[0]) {
            "#gboard" -> { ver = f[1]; continue }
            "#time" -> { time = f[1].trim().toLongOrNull() ?: 0L; continue }
        }
        val good = f[1] == "1"
        if (good) ok++ else bad++
        items.add(StatusItem(f[0], good, if (f.size > 2) f[2] else ""))
    }
    return StatusReport(ver, time, ok, bad, time > 0 && installedTime > time, items)
}

@StringRes
private fun statusNameRes(id: String): Int? = when (id) {
    "clip" -> R.string.status_name_clip
    "clip_paste_top" -> R.string.status_name_clip_paste_top
    "clip_retention" -> R.string.status_name_clip_retention
    "clip_count" -> R.string.status_name_clip_count
    "clip_cleanup" -> R.string.status_name_clip_cleanup
    "clip_images" -> R.string.status_name_clip_images
    "accent_color" -> R.string.status_name_accent_color
    "gboard_entry" -> R.string.gboard_entry_title
    "ja_flick" -> R.string.status_name_ja_flick
    "kb_height" -> R.string.kb_height_title
    "blind" -> R.string.status_name_blind
    "nine_digits" -> R.string.status_name_nine_digits
    "ja_halfwidth" -> R.string.status_name_ja_halfwidth
    "py_time" -> R.string.status_name_py_time
    "py_dot" -> R.string.status_name_py_dot
    "py_calc" -> R.string.status_name_py_calc
    "py_caps_filter" -> R.string.status_name_py_caps_filter
    "py_preview_nospace" -> R.string.status_name_py_preview_nospace
    "py_caps_commit" -> R.string.status_name_py_caps_commit
    "py_caps_digits" -> R.string.status_name_py_caps_digits
    "py_trad" -> R.string.status_name_py_trad
    else -> null
}

@StringRes
private fun statusDetailRes(id: String): Int? = when (id) {
    "class_not_found" -> R.string.status_detail_class_not_found
    "class_not_found_incompat" -> R.string.status_detail_class_not_found_incompat
    "paste_method_not_found" -> R.string.status_detail_paste_method_not_found
    "old_list_path_not_found" -> R.string.status_detail_old_list_path_not_found
    "cleanup_method_not_found" -> R.string.status_detail_cleanup_method_not_found
    "key_view_class_not_found" -> R.string.status_detail_key_view_class_not_found
    "field_not_found" -> R.string.status_detail_field_not_found
    "init_failed" -> R.string.status_detail_init_failed
    "init_failed_short" -> R.string.status_detail_init_failed_short
    "pinyin_proc_not_found" -> R.string.status_detail_pinyin_proc_not_found
    "internal_method_not_found" -> R.string.status_detail_internal_method_not_found
    "cand_class_mismatch" -> R.string.status_detail_cand_class_mismatch
    "batch_method_not_found" -> R.string.status_detail_batch_method_not_found
    "ratio" -> R.string.status_detail_ratio
    "digit_hooks" -> R.string.status_detail_digit_hooks
    "trad_digit_not_hooked" -> R.string.status_detail_trad_digit_not_hooked
    "trad_proc_not_found" -> R.string.status_detail_trad_proc_not_found
    "bytestring_factory_not_found" -> R.string.status_detail_bytestring_factory_not_found
    "config_builder_not_found" -> R.string.status_detail_config_builder_not_found
    "key_class_mismatch" -> R.string.status_detail_key_class_mismatch
    "key_entry_not_found" -> R.string.status_detail_key_entry_not_found
    "cursor_method_not_found" -> R.string.status_detail_cursor_method_not_found
    "style_class_not_found" -> R.string.status_detail_style_class_not_found
    "pref_class_not_found" -> R.string.status_detail_pref_class_not_found
    "pref_add_method_not_found" -> R.string.status_detail_pref_add_method_not_found
    else -> null
}

private fun formatStatusName(context: Context, raw: String): String =
    statusNameRes(raw)?.let { context.getString(it) } ?: raw

private fun formatStatusDetail(context: Context, raw: String): String {
    if (raw.isEmpty()) return ""
    val parts = raw.split('|')
    val res = statusDetailRes(parts[0]) ?: return raw
    return try {
        if (parts.size == 1) context.getString(res) else context.getString(res, *parts.drop(1).toTypedArray())
    } catch (_: Throwable) {
        raw
    }
}

private val Good = Color(0xFF36D167)

@Composable
private fun StatusScreen(installedTime: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadingRes by remember { mutableStateOf<Int?>(R.string.status_loading) }
    var report by remember { mutableStateOf<StatusReport?>(null) }

    LaunchedEffect(Unit) {
        val raw = withContext(Dispatchers.IO) { RootShell.readGboardStatus() }
        report = parseStatus(raw, installedTime)
        loadingRes = null
    }

    val timePattern = stringResource(R.string.status_time_format)
    val timeUnknown = stringResource(R.string.status_time_unknown)

    SubScreen(
        title = stringResource(R.string.status_title),
        onBack = onBack,
        bottomBar = {
            BottomAction(
                text = stringResource(R.string.status_recheck_btn),
                enabled = true,
                busy = loadingRes != null,
            ) {
                loadingRes = R.string.status_restarting
                report = null
                scope.launch {
                    val raw = withContext(Dispatchers.IO) {
                        RootShell.restartGboard()
                        delay(4000)
                        RootShell.readGboardStatus()
                    }
                    report = parseStatus(raw, installedTime)
                    loadingRes = null
                }
            }
        },
    ) {
        val loading = loadingRes
        val r = report
        when {
            loading != null -> item {
                Group {
                    Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spinner()
                        Text(stringResource(loading))
                    }
                }
            }

            r == null -> item {
                Group { Text(stringResource(R.string.status_empty), modifier = Modifier.padding(16.dp)) }
            }

            else -> {
                val whenText = if (r.timeMs > 0) SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(r.timeMs)) else timeUnknown
                item {
                    Group {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            BasicComponent(
                                title = stringResource(R.string.status_gboard_version, r.version),
                                summary = stringResource(R.string.status_checked_at, whenText),
                            )
                            Text(
                                if (r.badCount > 0) stringResource(R.string.status_result_with_bad, r.okCount, r.badCount)
                                else stringResource(R.string.status_result_ok_only, r.okCount),
                                color = if (r.badCount > 0) MiuixTheme.colorScheme.error else Good,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            )
                            if (r.outdated) Text(
                                stringResource(R.string.status_outdated),
                                color = MiuixTheme.colorScheme.error,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            )
                        }
                    }
                }
                item {
                    SmallTitle(stringResource(R.string.status_section_items))
                    Group {
                        r.items.forEach { item ->
                            val detail = formatStatusDetail(context, item.detail)
                            BasicComponent(
                                title = formatStatusName(context, item.name),
                                summary = detail.ifEmpty { null },
                                startAction = {
                                    Icon(
                                        if (item.good) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                                        contentDescription = null,
                                        tint = if (item.good) Good else MiuixTheme.colorScheme.error,
                                        modifier = Modifier.padding(end = 16.dp).size(24.dp),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
        item { Note(stringResource(R.string.status_footer_note)) }
    }
}
