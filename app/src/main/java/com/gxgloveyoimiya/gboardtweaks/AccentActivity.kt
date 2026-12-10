package com.gxgloveyoimiya.gboardtweaks

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

class AccentActivity : LocalizedActivity() {
    private lateinit var repo: SettingsRepo

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        repo = SettingsRepo.open(this)
        setContent {
            GboardTweaksTheme {
                AccentScreen(
                    activity = this,
                    repo = repo,
                    onBack = { finish() },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccentScreen(
    activity: ComponentActivity,
    repo: SettingsRepo,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var mode by remember { mutableStateOf(repo.getString(Prefs.ACCENT_MODE, Prefs.MODE_OFF)) }
    var tone by remember { mutableIntStateOf(repo.getInt(Prefs.ACCENT_TONE, 0).coerceIn(0, 2)) }
    var color by remember {
        mutableIntStateOf(repo.getInt(Prefs.ACCENT_COLOR, Prefs.DEFAULT_COLOR) or 0xFF000000.toInt())
    }
    var hexText by remember { mutableStateOf(String.format("%06X", color and 0xFFFFFF)) }

    var imageLoading by remember { mutableStateOf(false) }
    var imageAttempted by remember { mutableStateOf(false) }
    var imageBase by remember { mutableStateOf<Int?>(null) }
    var imageMsg by remember { mutableStateOf(activity.getString(R.string.accent_image_loading)) }
    var saving by remember { mutableStateOf(false) }
    var accentEntry by remember { mutableStateOf(repo.getBool(Prefs.ACCENT_ENTRY)) }

    LaunchedEffect(mode) {
        if (mode == Prefs.MODE_IMAGE && !imageAttempted && !imageLoading) {
            imageLoading = true
            val (base, msg) = withContext(Dispatchers.IO) {
                RootShell.loadImageBaseColor(activity)
            }
            imageBase = base
            imageMsg = msg
            if (base != null) {
                repo.cacheImageBaseColor(base)
            }
            imageLoading = false
            imageAttempted = true
        }
    }

    val tones: IntArray? = when (mode) {
        Prefs.MODE_WALLPAPER -> remember { ThemeAccent.systemTones(activity) }
        Prefs.MODE_IMAGE -> imageBase?.let { ThemeAccent.tonesFromBase(it) }
        else -> null
    }

    val toneStatusMsg: String? = when (mode) {
        Prefs.MODE_WALLPAPER -> if (tones == null) stringResource(R.string.accent_wallpaper_unsupported) else null
        Prefs.MODE_IMAGE -> if (imageLoading) stringResource(R.string.accent_image_loading) else if (imageBase == null) imageMsg else null
        else -> null
    }

    fun updateColor(newColor: Int, updateHex: Boolean) {
        val opaque = newColor or 0xFF000000.toInt()
        color = opaque
        if (updateHex) {
            hexText = String.format("%06X", opaque and 0xFFFFFF)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.accent_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                        enabled = !saving,
                        onClick = {
                            saving = true
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    repo.saveAccent(mode, color, tone)
                                    RootShell.restartGboard()
                                }
                                saving = false
                                snackbarHostState.showSnackbar(
                                    activity.getString(
                                        if (ok) RootShell.MSG_RESTART_OK else RootShell.MSG_RESTART_FAIL
                                    )
                                )
                            }
                        },
                    ) {
                        if (saving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.accent_apply))
                    }
                }
            }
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

            item {
                Text(
                    text = stringResource(R.string.accent_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }

            item { SectionHeader(stringResource(R.string.accent_section_source)) }
            item {
                SettingsGroupCard {
                    ACCENT_MODES.forEachIndexed { index, (value, labelRes) ->
                        if (index > 0) GroupDivider()
                        ListItem(
                            modifier = Modifier.clickable { mode = value },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                RadioButton(
                                    selected = mode == value,
                                    onClick = { mode = value },
                                )
                            },
                            headlineContent = { Text(stringResource(labelRes)) },
                        )
                    }
                }
            }

            if (mode == Prefs.MODE_WALLPAPER || mode == Prefs.MODE_IMAGE) {
                item { SectionHeader(stringResource(R.string.accent_section_tone)) }
                item {
                    SettingsGroupCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            if (mode == Prefs.MODE_IMAGE && imageLoading) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = stringResource(R.string.accent_image_loading),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else if (tones != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    for (i in 0 until 3) {
                                        val selected = i == tone
                                        val swatchColor = Color(tones[i] or 0xFF000000.toInt())
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { tone = i }
                                                .padding(vertical = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(64.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor)
                                                    .border(
                                                        width = if (selected) 3.dp else 1.dp,
                                                        color = if (selected) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.outlineVariant
                                                        },
                                                        shape = CircleShape,
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = if (swatchColor.luminance() > 0.45f) Color(0xFF111111) else Color.White,
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = stringResource(ACCENT_TONE_RES[i]),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                textAlign = TextAlign.Center,
                                            )
                                            Text(
                                                text = String.format("#%06X", tones[i] and 0xFFFFFF),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                            } else if (toneStatusMsg != null) {
                                Text(
                                    text = toneStatusMsg,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (mode == Prefs.MODE_CUSTOM) {
                item { SectionHeader(stringResource(R.string.accent_section_pick)) }
                item {
                    SettingsGroupCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val rows = ACCENT_PRESETS.chunked(6)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                rows.forEach { rowColors ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        for (colIdx in 0 until 6) {
                                            if (colIdx < rowColors.size) {
                                                val preset = rowColors[colIdx]
                                                val selected = (preset and 0xFFFFFF) == (color and 0xFFFFFF)
                                                val swatch = Color(preset)
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f)
                                                        .clip(CircleShape)
                                                        .background(swatch)
                                                        .border(
                                                            width = if (selected) 3.dp else 1.dp,
                                                            color = if (selected) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.outlineVariant
                                                            },
                                                            shape = CircleShape,
                                                        )
                                                        .clickable { updateColor(preset, updateHex = true) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (selected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp),
                                                            tint = if (swatch.luminance() > 0.45f) Color(0xFF111111) else Color.White,
                                                        )
                                                    }
                                                }
                                            } else {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = hexText,
                                onValueChange = { raw ->
                                    val filtered = raw.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
                                        .take(6)
                                        .uppercase()
                                    hexText = filtered
                                    if (filtered.length == 6) {
                                        val parsed = filtered.toIntOrNull(16)
                                        if (parsed != null) {
                                            updateColor(0xFF000000.toInt() or parsed, updateHex = false)
                                        }
                                    }
                                },
                                label = { Text(stringResource(R.string.accent_hex_label)) },
                                prefix = { Text("#") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            val r = AndroidColor.red(color)
                            val g = AndroidColor.green(color)
                            val b = AndroidColor.blue(color)

                            RgbSliderRow(stringResource(R.string.accent_rgb_r), r) { newR ->
                                updateColor(AndroidColor.rgb(newR, g, b), updateHex = true)
                            }
                            RgbSliderRow(stringResource(R.string.accent_rgb_g), g) { newG ->
                                updateColor(AndroidColor.rgb(r, newG, b), updateHex = true)
                            }
                            RgbSliderRow(stringResource(R.string.accent_rgb_b), b) { newB ->
                                updateColor(AndroidColor.rgb(r, g, newB), updateHex = true)
                            }
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.accent_section_entry)) }
            item {
                SettingsGroupCard {
                    SwitchItem(
                        title = stringResource(R.string.accent_entry_title),
                        subtitle = stringResource(R.string.accent_entry_sub),
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        checked = accentEntry,
                        onCheckedChange = {
                            accentEntry = it
                            repo.setBool(Prefs.ACCENT_ENTRY, it)
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun RgbSliderRow(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(24.dp),
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(34.dp),
        )
    }
}
