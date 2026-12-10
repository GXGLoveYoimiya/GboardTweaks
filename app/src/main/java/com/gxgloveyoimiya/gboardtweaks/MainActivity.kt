package com.gxgloveyoimiya.gboardtweaks

import android.content.Intent
import android.app.Activity
import android.os.Bundle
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : LocalizedActivity() {
    private lateinit var repo: SettingsRepo

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        repo = SettingsRepo.open(this)
        setContent {
            GboardTweaksTheme {
                MainScreen(
                    repo = repo,
                    onOpenStatus = { startActivity(Intent(this, StatusActivity::class.java)) },
                    onOpenAccent = { startActivity(Intent(this, AccentActivity::class.java)) },
                    onOpenSubPage = { page -> startActivity(SubPageActivity.intent(this, page)) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(
    repo: SettingsRepo,
    onOpenStatus: () -> Unit,
    onOpenAccent: () -> Unit,
    onOpenSubPage: (SubPage) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var accentDesc by remember { mutableStateOf(repo.describeAccent(context)) }
    var accentDotColor by remember { mutableStateOf(repo.currentAccentDisplayColor(context)) }
    var restarting by remember { mutableStateOf(false) }
    var langIndex by remember { mutableStateOf(AppLanguage.current(context)) }
    var showLangDialog by rememberSaveable { mutableStateOf(false) }
    // 语言变了（主页不重建；也可能是在系统设置里改的）：重新取当前语言和用 getString 拼出来的说明
    val configuration = LocalConfiguration.current
    LaunchedEffect(configuration) {
        langIndex = AppLanguage.current(context)
        accentDesc = repo.describeAccent(context)
    }
    val langLabels = listOf(
        stringResource(R.string.lang_system),
        stringResource(R.string.lang_zh_hans),
        stringResource(R.string.lang_zh_hant),
        stringResource(R.string.lang_ja),
        stringResource(R.string.lang_en),
    )

    if (showLangDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.main_language_title),
            options = langLabels.mapIndexed { i, label -> i to label },
            selectedValue = langIndex,
            requireConfirm = true,
            onSelect = { index ->
                showLangDialog = false
                if (index != langIndex) {
                    langIndex = index
                    // 先让对话框关掉，再切语言
                    val activity = context as? Activity
                    activity?.window?.decorView?.post { AppLanguage.set(activity, index) }
                }
            },
            onDismiss = { showLangDialog = false },
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accentDesc = repo.describeAccent(context)
                accentDotColor = repo.currentAccentDisplayColor(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                ) {
                    Column {
                        ListItem(
                            modifier = Modifier.clickable(onClick = onOpenStatus),
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.FactCheck,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            },
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.main_status_title),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = stringResource(R.string.main_status_subtitle),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                )
                            },
                            trailingContent = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.14f),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !restarting,
                                onClick = {
                                    restarting = true
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) { RootShell.restartGboard() }
                                        restarting = false
                                        snackbarHostState.showSnackbar(
                                            context.getString(
                                                if (ok) RootShell.MSG_RESTART_OK else RootShell.MSG_RESTART_FAIL
                                            )
                                        )
                                    }
                                },
                            ) {
                                if (restarting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.RestartAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.main_restart_gboard))
                            }
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.main_section_features)) }
            item {
                SettingsGroupCard {
                    ClickItem(
                        title = stringResource(R.string.sub_simp_pinyin),
                        subtitle = stringResource(R.string.main_pinyin_subtitle),
                        icon = Icons.Rounded.Translate,
                        maxSubtitleLines = 1,
                        trailingContent = { NavArrow() },
                        onClick = { onOpenSubPage(SubPage.SIMP_PINYIN) },
                    )
                    GroupDivider()
                    ClickItem(
                        title = stringResource(R.string.sub_trad_pinyin),
                        subtitle = stringResource(R.string.main_pinyin_subtitle),
                        icon = Icons.Rounded.Translate,
                        maxSubtitleLines = 1,
                        trailingContent = { NavArrow() },
                        onClick = { onOpenSubPage(SubPage.TRAD_PINYIN) },
                    )
                    GroupDivider()
                    ClickItem(
                        title = stringResource(R.string.sub_japanese),
                        subtitle = stringResource(R.string.main_ja_subtitle),
                        icon = Icons.Rounded.Dialpad,
                        maxSubtitleLines = 1,
                        trailingContent = { NavArrow() },
                        onClick = { onOpenSubPage(SubPage.JAPANESE) },
                    )
                    GroupDivider()
                    ClickItem(
                        title = stringResource(R.string.sub_clipboard),
                        subtitle = stringResource(R.string.main_clip_subtitle),
                        icon = Icons.Rounded.ContentPaste,
                        maxSubtitleLines = 1,
                        trailingContent = { NavArrow() },
                        onClick = { onOpenSubPage(SubPage.CLIPBOARD) },
                    )
                    GroupDivider()
                    ClickItem(
                        title = stringResource(R.string.accent_title),
                        subtitle = accentDesc,
                        icon = Icons.Rounded.Palette,
                        maxSubtitleLines = 1,
                        trailingContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                accentDotColor?.let { dot ->
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color(dot))
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                                    )
                                }
                                NavArrow()
                            }
                        },
                        onClick = onOpenAccent,
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.main_section_other)) }
            item {
                SettingsGroupCard {
                    ClickItem(
                        title = stringResource(R.string.main_language_title),
                        subtitle = langLabels[langIndex],
                        icon = Icons.Rounded.Language,
                        trailingContent = { NavArrow() },
                        onClick = { showLangDialog = true },
                    )
                }
            }

            item {
                SectionNote(
                    text = stringResource(R.string.main_footer_note),
                    modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun NavArrow() {
    Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
