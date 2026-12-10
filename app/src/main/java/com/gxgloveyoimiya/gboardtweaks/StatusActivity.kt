package com.gxgloveyoimiya.gboardtweaks

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class StatusItem(
    val name: String,
    val good: Boolean,
    val detail: String,
)

private data class StatusReport(
    val version: String,
    val timeMs: Long,
    val okCount: Int,
    val badCount: Int,
    val outdated: Boolean,
    val items: List<StatusItem>,
)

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
            GboardTweaksTheme {
                StatusScreen(
                    installedTime = installedTime,
                    onBack = { finish() },
                )
            }
        }
    }
}

private fun parseStatus(raw: String, installedTime: Long): StatusReport? {
    if (raw.trim().isEmpty()) return null
    var ver = "?"
    var time = 0L
    var ok = 0
    var bad = 0
    val items = mutableListOf<StatusItem>()
    for (line in raw.split('\n')) {
        val f = line.split('\t')
        if (f.size < 2) continue
        if (f[0] == "#gboard") {
            ver = f[1]
            continue
        }
        if (f[0] == "#time") {
            time = f[1].trim().toLongOrNull() ?: 0L
            continue
        }
        val good = f[1] == "1"
        if (good) ok++ else bad++
        val detail = if (f.size > 2) f[2] else ""
        items.add(StatusItem(f[0], good, detail))
    }
    return StatusReport(
        version = ver,
        timeMs = time,
        okCount = ok,
        badCount = bad,
        outdated = time > 0 && installedTime > time,
        items = items,
    )
}

@StringRes
private fun statusNameRes(id: String): Int? = when (id) {
    "clip" -> R.string.status_name_clip
    "clip_paste_top" -> R.string.status_name_clip_paste_top
    "clip_retention" -> R.string.status_name_clip_retention
    "clip_count" -> R.string.status_name_clip_count
    "clip_cleanup" -> R.string.status_name_clip_cleanup
    "accent_color" -> R.string.status_name_accent_color
    "accent_entry" -> R.string.status_name_accent_entry
    "ja_flick" -> R.string.status_name_ja_flick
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
    "method_not_found_incompat" -> R.string.status_detail_method_not_found_incompat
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
    "style_method_not_found" -> R.string.status_detail_style_method_not_found
    "pref_class_not_found" -> R.string.status_detail_pref_class_not_found
    "pref_add_method_not_found" -> R.string.status_detail_pref_add_method_not_found
    else -> null
}

private fun formatStatusName(context: Context, raw: String): String {
    val res = statusNameRes(raw) ?: return raw
    return context.getString(res)
}

private fun formatStatusDetail(context: Context, raw: String): String {
    if (raw.isEmpty()) return ""
    val parts = raw.split('|')
    val res = statusDetailRes(parts[0]) ?: return raw
    return try {
        if (parts.size == 1) {
            context.getString(res)
        } else {
            context.getString(res, *parts.drop(1).toTypedArray())
        }
    } catch (_: Throwable) {
        raw
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusScreen(
    installedTime: Long,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadingRes by remember { mutableStateOf<Int?>(R.string.status_loading) }
    var report by remember { mutableStateOf<StatusReport?>(null) }

    LaunchedEffect(Unit) {
        val raw = withContext(Dispatchers.IO) { RootShell.readGboardStatus() }
        report = parseStatus(raw, installedTime)
        loadingRes = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.status_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = loadingRes == null,
                        onClick = {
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
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.status_recheck_btn))
                    }
                }
            }
        },
    ) { innerPadding ->
        val timePattern = stringResource(R.string.status_time_format)
        val timeUnknown = stringResource(R.string.status_time_unknown)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val loading = loadingRes
            if (loading != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Text(text = stringResource(loading), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            } else if (report == null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.status_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                val r = report!!
                val whenText = if (r.timeMs > 0) {
                    SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(r.timeMs))
                } else {
                    timeUnknown
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.status_gboard_version, r.version),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.status_checked_at, whenText),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            val resultSummary = if (r.badCount > 0) {
                                stringResource(R.string.status_result_with_bad, r.okCount, r.badCount)
                            } else {
                                stringResource(R.string.status_result_ok_only, r.okCount)
                            }
                            Text(
                                text = resultSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            if (r.outdated) {
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Text(
                                        text = stringResource(R.string.status_outdated),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SettingsGroupCard {
                        r.items.forEachIndexed { idx, item ->
                            if (idx > 0) GroupDivider()
                            val displayName = formatStatusName(context, item.name)
                            val displayDetail = formatStatusDetail(context, item.detail)
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = {
                                    Icon(
                                        imageVector = if (item.good) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                                        contentDescription = null,
                                        tint = if (item.good) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                                    )
                                },
                                headlineContent = { Text(displayName) },
                                supportingContent = if (displayDetail.isNotEmpty()) {
                                    { Text(displayDetail) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }

            item {
                SectionNote(stringResource(R.string.status_footer_note))
            }
        }
    }
}
