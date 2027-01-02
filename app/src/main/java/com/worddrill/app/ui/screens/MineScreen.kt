package com.worddrill.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.worddrill.app.BuildConfig
import com.worddrill.app.R
import com.worddrill.app.data.prefs.SettingsSnapshot
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.di.AppContainer
import com.worddrill.app.domain.model.Accent
import com.worddrill.app.domain.model.ColorSchemePreset
import com.worddrill.app.domain.model.KnownBehavior
import com.worddrill.app.domain.model.ThemeMode
import com.worddrill.app.domain.next.AppMode
import com.worddrill.app.domain.next.NextCefrLevel
import com.worddrill.app.domain.next.NextFlashMastery
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.next.LocalNextEnglishUi
import com.worddrill.app.ui.next.NextCefrFilterSheet
import com.worddrill.app.ui.next.NextUiState
import com.worddrill.app.ui.next.nextBookLabel
import com.worddrill.app.ui.next.nextText
import com.worddrill.app.data.sync.SyncOutcome
import com.worddrill.app.ui.components.AppBottomSheet
import com.worddrill.app.ui.components.AppConfirmSheet
import com.worddrill.app.ui.components.AppModeDropdownTrigger
import com.worddrill.app.ui.components.AppTextSheet
import com.worddrill.app.ui.components.CloudSyncSheet
import com.worddrill.app.ui.components.CloudSyncStatusCard
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.HeroGradientCard
import com.worddrill.app.ui.components.NextHeroGradientCard
import com.worddrill.app.ui.components.PillBadge
import com.worddrill.app.ui.components.SectionHeader
import com.worddrill.app.ui.components.SettingRowDivider
import com.worddrill.app.ui.components.SettingRowItem
import com.worddrill.app.ui.components.SheetActionRow
import com.worddrill.app.ui.components.SheetOptionCard
import com.worddrill.app.ui.components.sheetTextFieldColors
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import com.worddrill.app.ui.theme.paletteFor
import com.worddrill.app.util.AboutConfig
import com.worddrill.app.util.ReviewReminder
import com.worddrill.app.util.TextFiles
import com.worddrill.app.util.TtsPack
import com.worddrill.app.util.Updater
import com.worddrill.app.widget.WordDrillWidgetProvider
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun MineScreen(
    container: AppContainer,
    state: MainUiState,
    nextState: NextUiState,
    settings: SettingsSnapshot,
    onSetAppMode: (AppMode) -> Unit,
    onSetAccent: (Accent) -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onSetColorPalette: (ColorSchemePreset) -> Unit,
    onSetDailyGoal: (Int) -> Unit,
    onRefreshAll: () -> Unit,
    onRefreshNext: () -> Unit,
    onNotice: (String) -> Unit,
    onShowUpdate: (Updater.UpdateInfo) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showThemeDialog by remember { mutableStateOf(false) }
    var showPaletteSheet by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showKnownBehaviorSheet by remember { mutableStateOf(false) }
    var showNextFlashMasterySheet by remember { mutableStateOf(false) }
    var showNextCefrSheet by remember { mutableStateOf(false) }
    var showQuotaDialog by remember { mutableStateOf(false) }
    var showExamDialog by remember { mutableStateOf(false) }
    var showRateDialog by remember { mutableStateOf(false) }
    var showReminderHourDialog by remember { mutableStateOf(false) }
    var showTtsDiagnose by remember { mutableStateOf(false) }
    var showTtsPackSheet by remember { mutableStateOf(false) }
    var ttsNewest by remember { mutableStateOf<TtsPack.Info?>(null) }
    var ttsPackLabel by remember(en) { mutableStateOf(TtsPack.label(context, null, en)) }
    var backupCount by remember { mutableIntStateOf(0) }
    var showBackupManage by remember { mutableStateOf(false) }
    var showCloudSyncSheet by remember { mutableStateOf(false) }
    val cloudSyncState by container.cloudSyncManager.state.collectAsStateWithLifecycle()
    var showRestoreBackupConfirm by remember { mutableStateOf(false) }
    var showClearLogConfirm by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var docTitle by remember { mutableStateOf<String?>(null) }
    var docBody by remember { mutableStateOf("") }
    var pendingExportJson by remember { mutableStateOf("") }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, ttsNewest, en) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ttsPackLabel = TtsPack.label(context, ttsNewest, en)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(en) {
        backupCount = withContext(Dispatchers.IO) { container.autoBackup.count() }
        if (TtsPack.isSupported()) {
            val newest = TtsPack.newest(context, force = false)
            ttsNewest = newest
            ttsPackLabel = TtsPack.label(context, newest, en)
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            container.settingsStore.setReminderEnabled(true)
            ReviewReminder.schedule(context, true, settings.reminderHour)
            onNotice(nextText(en, "已开启每日复习提醒", "Daily review reminder enabled"))
        } else {
            container.settingsStore.setReminderEnabled(false)
            onNotice(nextText(en, "未授予通知权限，无法发送提醒", "Notification permission denied"))
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null || pendingExportJson.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val out = requireNotNull(context.contentResolver.openOutputStream(uri)) {
                    nextText(en, "无法写入目标文件", "Cannot write to destination file")
                }
                out.use { stream ->
                    stream.write(pendingExportJson.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onNotice(nextText(en, "备份已导出", "Backup exported"))
            }.onFailure {
                onNotice(nextText(en, "导出失败：${it.message}", "Export failed: ${it.message}"))
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = TextFiles.read(context, uri)
                container.backupRepository.importBackupJson(text)
            }.onSuccess { summary ->
                container.cloudSyncManager.markDirtyAndSchedulePush()
                onRefreshAll()
                onNotice(summary)
            }.onFailure {
                onNotice(nextText(en, "导入失败：${it.message}", "Import failed: ${it.message}"))
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = WordDrillDimens.ScreenPadding,
            end = WordDrillDimens.ScreenPadding,
            top = 16.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(WordDrillDimens.CardGap),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = nextText(en, "我的", "Mine"),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary,
                        letterSpacing = (-0.4).sp,
                    )
                    AppModeDropdownTrigger(
                        currentMode = settings.appMode,
                        onSelectMode = onSetAppMode,
                    )
                }
                PillBadge(
                    text = "v${BuildConfig.VERSION_NAME}",
                    containerColor = p.glassCard,
                    contentColor = p.textSecondary,
                )
            }
        }

        item {
            if (settings.appMode == AppMode.NEXT) {
                NextHeroGradientCard {
                    Text(nextText(en, "Next 今日已练", "Next Drilled Today"), fontSize = 13.sp, color = androidx.compose.ui.graphics.Color(0xFFBAE6FD))
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = nextText(en, "${nextState.todayCount} 项", "${nextState.todayCount}"),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = androidx.compose.ui.graphics.Color(0xFFF1F5F9),
                        )
                        Text(
                            text = nextText(
                                en,
                                "待复习 ${nextState.dueSenses.size} 项 · 已掌握 ${nextState.masteredSenseCount} 项",
                                "${nextState.dueSenses.size} due · ${nextState.masteredSenseCount} mastered",
                            ),
                            fontSize = 12.sp,
                            color = androidx.compose.ui.graphics.Color(0xFFBAE6FD),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            } else {
                HeroGradientCard {
                    Text("今日已练", fontSize = 13.sp, color = p.heroSub)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = "${state.summary.todayAnswered} 词",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.heroText,
                        )
                        Text(
                            text = "连续 ${state.summary.streak} 天打卡 · 待复习 ${state.summary.dueReview} 词",
                            fontSize = 12.sp,
                            color = p.heroSub,
                        )
                    }
                }
            }
        }

        if (settings.appMode == AppMode.NEXT) {
            item {
                val en = LocalNextEnglishUi.current
                Column {
                    SectionHeader(title = nextText(en, "Next 学习设置", "Next Settings"))
                    GlassCard {
                        SettingRowItem(
                            iconRes = R.drawable.ic_flashcard,
                            iconTint = p.brand,
                            iconBg = p.brandContainer,
                            title = nextText(en, "闪卡掌握等级", "Flashcard Mastery"),
                            subtitle = nextText(en, "英文闪卡点「记得」时的义项等级更新方式", "Level update rule when marking a flashcard as known"),
                            trailingText = when (settings.nextFlashMastery) {
                                NextFlashMastery.LEVEL_UP -> nextText(en, "升一级", "Level Up")
                                NextFlashMastery.MASTERED -> nextText(en, "标为已掌握", "Mastered")
                            },
                            showChevron = true,
                            onClick = { showNextFlashMasterySheet = true },
                        )
                        SettingRowDivider()
                        SettingRowItem(
                            iconRes = R.drawable.ic_check_circle,
                            iconTint = p.mint,
                            iconBg = p.mintContainer,
                            title = nextText(en, "不再抽取已掌握单词", "Skip Mastered Senses"),
                            subtitle = nextText(en, "自动抽题跳过 7 级义项；同词其他未掌握义项仍可练习", "Exclude Level 7 senses from automatic practice pools"),
                            trailingContent = {
                                Switch(
                                    checked = settings.nextSkipMastered,
                                    onCheckedChange = {
                                        container.settingsStore.setNextSkipMastered(it)
                                        onRefreshNext()
                                    },
                                )
                            },
                        )
                        SettingRowDivider()
                        val cefrSummary = remember(settings.nextMeaningCefrLevels, en) {
                            val sorted = NextCefrLevel.entries.filter { it in settings.nextMeaningCefrLevels }
                            when {
                                sorted.isEmpty() -> nextText(en, "全部等级", "All Levels")
                                sorted.size <= 3 -> sorted.joinToString(" · ") { it.code }
                                else -> nextText(en, "${sorted.size} 个等级", "${sorted.size} levels")
                            }
                        }
                        SettingRowItem(
                            iconRes = R.drawable.ic_tune,
                            iconTint = p.cyan,
                            iconBg = p.cyanContainer,
                            title = nextText(en, "CEFR 难度范围", "CEFR Level Range"),
                            subtitle = nextText(
                                en,
                                "作用于 Next 全部练习与复习抽题（错题本与词库保持全量）",
                                "Applies globally to Next drills & reviews (Mistakes & Library stay full)",
                            ),
                            trailingText = cefrSummary,
                            showChevron = true,
                            onClick = { showNextCefrSheet = true },
                        )
                        SettingRowDivider()
                        SettingRowItem(
                            iconRes = R.drawable.ic_error_outline,
                            iconTint = p.wrong,
                            iconBg = p.wrongBg,
                            title = nextText(en, "错题永久保留", "Keep Mistakes Permanently"),
                            subtitle = nextText(
                                en,
                                "开启后答对不自动移出错题本，方便随时反复巩固",
                                "Keep missed senses in Mistakes even after answering correctly",
                            ),
                            trailingContent = {
                                Switch(
                                    checked = settings.keepMistakesPermanently,
                                    onCheckedChange = container.settingsStore::setKeepMistakesPermanently,
                                )
                            },
                        )
                        SettingRowDivider()
                        SettingRowItem(
                            iconRes = R.drawable.ic_translate,
                            iconTint = p.cyan,
                            iconBg = p.cyanContainer,
                            title = nextText(en, "Next 全英文界面", "Full English UI (Next)"),
                            subtitle = nextText(en, "仅在 Next 模式下将界面导航、按钮与提示切换为英文（仅本机生效）", "Display Next navigation, buttons and labels in English (local only)"),
                            trailingContent = {
                                Switch(
                                    checked = settings.nextEnglishUi,
                                    onCheckedChange = {
                                        container.settingsStore.setNextEnglishUi(it)
                                    },
                                )
                            },
                        )
                    }
                }
            }

            item {
                Column {
                    SectionHeader(title = nextText(en, "测试性功能", "Experimental Features"))
                    GlassCard {
                        SettingRowItem(
                            iconRes = R.drawable.ic_speed,
                            iconTint = p.warn,
                            iconBg = p.warmBg,
                            title = nextText(en, "答题计时与反应速度", "Response Timer & Speed"),
                            subtitle = nextText(
                                en,
                                "练习时记录每题作答耗时，并在结果页统计平均反应速度与慢答标记（> 4 秒，仅本机生效）",
                                "Track per-item response time and show average speed & slow (>4s) badges on results (local only)",
                            ),
                            trailingContent = {
                                Switch(
                                    checked = settings.nextResponseTimerEnabled,
                                    onCheckedChange = container.settingsStore::setNextResponseTimerEnabled,
                                )
                            },
                        )
                    }
                }
            }
        }

        item {
            CloudSyncStatusCard(
                state = cloudSyncState,
                onOpenSheet = { showCloudSyncSheet = true },
                onQuickSync = {
                    scope.launch {
                        when (val outcome = container.cloudSyncManager.syncNow()) {
                            is SyncOutcome.Success -> onNotice(outcome.message)
                            is SyncOutcome.UpToDate -> onNotice(nextText(en, "已是最新进度", "Already up to date"))
                            is SyncOutcome.Skipped -> onNotice(outcome.reason)
                            is SyncOutcome.Error -> onNotice(outcome.message)
                        }
                    }
                },
            )
        }

        if (settings.appMode == AppMode.STANDARD) {
            item {
                Column {
                    SectionHeader(title = "学习设置")
                    GlassCard {
                    SettingRowItem(
                        iconRes = R.drawable.ic_tune,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = "每日目标",
                        trailingText = "${settings.dailyGoal} 词",
                        showChevron = true,
                        onClick = { showGoalDialog = true },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_book,
                        iconTint = p.violet,
                        iconBg = p.violetContainer,
                        title = "每日学习包题量",
                        trailingText = "${settings.reviewQuota}/${settings.mistakeQuota}/${settings.newQuota}",
                        showChevron = true,
                        onClick = { showQuotaDialog = true },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_event,
                        iconTint = p.accent,
                        iconBg = p.warmBg,
                        title = "考试倒计时",
                        trailingText = if (settings.examDate > 0L) settings.examName.ifBlank { "已设置" } else "未设置",
                        showChevron = true,
                        onClick = { showExamDialog = true },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_check_circle,
                        iconTint = p.mint,
                        iconBg = p.mintContainer,
                        title = "“会 / 记得”处理方式",
                        subtitle = settings.knownBehavior.subtitle,
                        trailingText = when (settings.knownBehavior) {
                            KnownBehavior.ENTER_REVIEW -> "进复习"
                            KnownBehavior.FLASHCARD_DIRECT_MASTER -> "闪卡已掌握"
                            KnownBehavior.ALL_DIRECT_MASTER -> "全部已掌握"
                        },
                        showChevron = true,
                        onClick = { showKnownBehaviorSheet = true },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_error_outline,
                        iconTint = p.wrong,
                        iconBg = p.wrongBg,
                        title = "错题永久保留",
                        subtitle = "开启后答对不自动移出；今日学习包仍仅抽待巩固错题",
                        trailingContent = {
                            Switch(
                                checked = settings.keepMistakesPermanently,
                                onCheckedChange = container.settingsStore::setKeepMistakesPermanently,
                            )
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_check_badge,
                        iconTint = p.cyan,
                        iconBg = p.cyanContainer,
                        title = "答完题后自评",
                        subtitle = "认识 / 模糊 / 忘了调整复习排期",
                        trailingContent = {
                            Switch(
                                checked = settings.selfRatingEnabled,
                                onCheckedChange = container.settingsStore::setSelfRatingEnabled,
                            )
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_shuffle,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = "干扰项变化",
                        subtitle = "每次从最像的几个词里重抽选项",
                        trailingContent = {
                            Switch(
                                checked = settings.varyDistractors,
                                onCheckedChange = container.settingsStore::setVaryDistractors,
                            )
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_translate,
                        iconTint = p.mint,
                        iconBg = p.mintContainer,
                        title = "答对后显示选项释义",
                        subtitle = "汉译英答对后标出其余选项中文",
                        trailingContent = {
                            Switch(
                                checked = settings.revealOptionMeanings,
                                onCheckedChange = container.settingsStore::setRevealOptionMeanings,
                            )
                        },
                    )
                }
            }
        }
        }

        item {
            Column {
                SectionHeader(title = nextText(en, "语音与提醒", "Audio & Reminders"))
                GlassCard {
                    SettingRowItem(
                        iconRes = R.drawable.ic_volume_up,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = nextText(en, "单词朗读", "Word Pronunciation"),
                        subtitle = nextText(en, "关闭后不出听力题", "Disable auto-speech & listening prompts"),
                        trailingContent = {
                            Switch(
                                checked = settings.ttsEnabled,
                                onCheckedChange = container.settingsStore::setTtsEnabled,
                            )
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_record_voice_over,
                        iconTint = p.cyan,
                        iconBg = p.cyanContainer,
                        title = nextText(en, "口音偏好", "Accent"),
                        trailingText = if (en) {
                            if (settings.accent == Accent.UK) "UK" else "US"
                        } else {
                            settings.accent.label
                        },
                        showChevron = true,
                        onClick = {
                            val next = if (settings.accent == Accent.US) Accent.UK else Accent.US
                            onSetAccent(next)
                            container.ttsManager.refreshVoice()
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_speed,
                        iconTint = p.violet,
                        iconBg = p.violetContainer,
                        title = nextText(en, "语速", "Speech Rate"),
                        trailingText = "${settings.speechRate}×",
                        showChevron = true,
                        onClick = { showRateDialog = true },
                    )
                    if (TtsPack.isSupported()) {
                        SettingRowDivider()
                        SettingRowItem(
                            iconRes = R.drawable.ic_graphic_eq,
                            iconTint = p.brand,
                            iconBg = p.brandContainer,
                            title = nextText(en, "使用离线语音", "Offline Voice Engine"),
                            subtitle = nextText(en, "使用独立离线语音引擎朗读，断网可用", "Use bundled offline TTS without internet"),
                            trailingContent = {
                                Switch(
                                    checked = settings.offlineTtsEnabled,
                                    onCheckedChange = { enabled ->
                                        if (enabled && !TtsPack.isInstalled(context)) {
                                            showTtsPackSheet = true
                                        } else {
                                            container.settingsStore.setOfflineTtsEnabled(enabled)
                                            container.ttsManager.refreshEngine()
                                        }
                                    },
                                )
                            },
                        )
                        SettingRowDivider()
                        SettingRowItem(
                            iconRes = R.drawable.ic_cloud_download,
                            iconTint = p.cyan,
                            iconBg = p.cyanContainer,
                            title = nextText(en, "离线语音包", "Offline Voice Pack"),
                            trailingText = ttsPackLabel,
                            showChevron = true,
                            onClick = { showTtsPackSheet = true },
                        )
                    }
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_help_outline,
                        iconTint = p.textSecondary,
                        iconBg = p.surfaceVariant,
                        title = nextText(en, "测试与诊断发音", "Test & Diagnose Audio"),
                        onClick = {
                            container.ttsManager.speakIgnoringToggle("abandon") { onNotice(it) }
                            showTtsDiagnose = true
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_notifications,
                        iconTint = p.accent,
                        iconBg = p.warmBg,
                        title = nextText(en, "每日复习提醒", "Daily Review Reminder"),
                        subtitle = if (settings.reminderEnabled) {
                            nextText(en, "每天 ${settings.reminderHour}:00 检查提醒（点击修改时间）", "Daily at ${settings.reminderHour}:00 (tap to change)")
                        } else {
                            nextText(en, "固定时间提醒到期复习", "Get reminded when reviews are due")
                        },
                        onClick = { if (settings.reminderEnabled) showReminderHourDialog = true },
                        trailingContent = {
                            Switch(
                                checked = settings.reminderEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !ReviewReminder.canNotify(context)) {
                                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        container.settingsStore.setReminderEnabled(enabled)
                                        ReviewReminder.schedule(context, enabled, settings.reminderHour)
                                    }
                                },
                            )
                        },
                    )
                }
            }
        }

        item {
            Column {
                SectionHeader(title = nextText(en, "数据与备份", "Data & Backup"))
                GlassCard {
                    SettingRowItem(
                        iconRes = R.drawable.ic_save,
                        iconTint = p.mint,
                        iconBg = p.mintContainer,
                        title = nextText(en, "导出 JSON 备份", "Export JSON Backup"),
                        subtitle = nextText(en, "自建词库、错题、星标、打卡与复习排期", "Books, mistakes, favorites, streaks & schedules"),
                        showChevron = true,
                        onClick = {
                            scope.launch {
                                pendingExportJson = container.backupRepository.exportBackupJson()
                                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                exportBackupLauncher.launch("worddrill-backup-$stamp.json")
                            }
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_restore,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = nextText(en, "导入 JSON 备份", "Import JSON Backup"),
                        subtitle = nextText(en, "与现有数据合并，不覆盖已有词条", "Merge with local progress without overwriting"),
                        showChevron = true,
                        onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_backup,
                        iconTint = p.mint,
                        iconBg = p.mintContainer,
                        title = nextText(en, "自动备份与快照", "Auto Backup & Snapshots"),
                        subtitle = nextText(en, "当前本地保留 $backupCount 份快照", "$backupCount local snapshot${if (backupCount == 1) "" else "s"} saved"),
                        showChevron = true,
                        onClick = { showBackupManage = true },
                    )
                    if (settings.appMode == AppMode.STANDARD) {
                        SettingRowDivider()
                        SettingRowItem(
                            iconRes = R.drawable.ic_delete_sweep,
                            iconTint = p.wrong,
                            iconBg = p.wrongBg,
                            title = "清空练习记录",
                            subtitle = "所有词重置为未练习，保留星标与错题",
                            onClick = { showClearLogConfirm = true },
                        )
                    }
                }
            }
        }

        item {
            Column {
                SectionHeader(title = nextText(en, "更多", "More"))
                GlassCard {
                    SettingRowItem(
                        iconRes = R.drawable.ic_palette,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = nextText(en, "配色方案", "Color Palette"),
                        subtitle = if (en) settings.colorPalette.subtitleEn else settings.colorPalette.subtitle,
                        trailingText = if (en) settings.colorPalette.labelEn else settings.colorPalette.label,
                        trailingBadgeBg = p.brandSoft,
                        trailingBadgeColor = p.brand,
                        showChevron = true,
                        onClick = { showPaletteSheet = true },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_palette,
                        iconTint = p.violet,
                        iconBg = p.violetContainer,
                        title = nextText(en, "深浅外观", "Appearance"),
                        trailingText = if (en) {
                            when (settings.themeMode) {
                                ThemeMode.SYSTEM -> "System"
                                ThemeMode.LIGHT -> "Light"
                                ThemeMode.DARK -> "Dark"
                            }
                        } else {
                            settings.themeMode.label
                        },
                        showChevron = true,
                        onClick = { showThemeDialog = true },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_sparkle,
                        iconTint = p.accent,
                        iconBg = p.warmBg,
                        title = nextText(en, "添加桌面小组件", "Add Home Widget"),
                        subtitle = nextText(en, "2×2 透明磨砂 · 今日进度与闪卡", "2×2 frosted glass · today's progress & cards"),
                        showChevron = true,
                        onClick = {
                            if (WordDrillWidgetProvider.requestPin(context)) {
                                onNotice(nextText(en, "已请求添加到桌面，请在系统弹窗确认", "Widget pin requested. Confirm in system prompt."))
                            } else {
                                onNotice(nextText(en, "请长按桌面空白处 → 小组件 → 添加「今日进度与闪卡」", "Long-press home screen → Widgets → add WordDrill."))
                            }
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_system_update_alt,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = nextText(en, "检查更新", "Check for Updates"),
                        trailingText = "v${BuildConfig.VERSION_NAME}",
                        showChevron = true,
                        onClick = {
                            onNotice(nextText(en, "正在检查更新…", "Checking for updates…"))
                            scope.launch {
                                val res = Updater.check(context)
                                val current = Updater.appVersionCode(context)
                                res.onSuccess { info ->
                                    if (info != null && info.versionCode > current) {
                                        onShowUpdate(info)
                                    } else {
                                        onNotice(nextText(en, "已是最新版本（${BuildConfig.VERSION_NAME}）", "Already up to date (${BuildConfig.VERSION_NAME})"))
                                    }
                                }.onFailure { err ->
                                    onNotice(nextText(en, "检查更新失败：${err.message}", "Update check failed: ${err.message}"))
                                }
                            }
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_help_outline,
                        iconTint = p.cyan,
                        iconBg = p.cyanContainer,
                        title = nextText(en, "使用帮助", "Help"),
                        showChevron = true,
                        onClick = { showHelpDialog = true },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_lock,
                        iconTint = p.textSecondary,
                        iconBg = p.surfaceVariant,
                        title = nextText(en, "隐私政策", "Privacy Policy"),
                        onClick = {
                            docTitle = nextText(en, "隐私政策", "Privacy Policy")
                            docBody = runCatching {
                                context.assets.open("privacy.md").bufferedReader().use { it.readText() }
                            }.getOrDefault(nextText(en, "数据保存在本机，不收集个人信息。", "Data stays on your device. No personal info collected."))
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_description,
                        iconTint = p.textSecondary,
                        iconBg = p.surfaceVariant,
                        title = nextText(en, "开放源代码许可", "Open Source Licenses"),
                        onClick = {
                            docTitle = nextText(en, "开放源代码许可", "Open Source Licenses")
                            docBody = runCatching {
                                context.assets.open("license.md").bufferedReader().use { it.readText() }
                            }.getOrDefault("GNU GPL v3")
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_info_outline,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = nextText(en, "关于", "About"),
                        trailingText = "v${BuildConfig.VERSION_NAME}",
                        showChevron = true,
                        onClick = { showAboutDialog = true },
                    )
                }
            }
        }
    }

    if (showTtsPackSheet) {
        TtsPackModalSheet(
            container = container,
            initialNewest = ttsNewest,
            onDismiss = { showTtsPackSheet = false },
            onNewestLoaded = { loaded ->
                ttsNewest = loaded
                ttsPackLabel = TtsPack.label(context, loaded, en)
            },
            onStateChanged = { ttsPackLabel = TtsPack.label(context, ttsNewest, en) },
            onNotice = onNotice,
        )
    }

    if (showPaletteSheet) {
        val isDark = when (settings.themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        AppBottomSheet(
            onDismissRequest = { showPaletteSheet = false },
            title = nextText(en, "配色方案", "Color Palette"),
            subtitle = nextText(en, "切换实时预览，明暗模式均已适配", "Live preview · light & dark supported"),
        ) {
            ColorSchemePreset.entries.forEach { preset ->
                val selected = preset == settings.colorPalette
                val preview = paletteFor(preset, isDark)
                SheetOptionCard(
                    title = if (en) preset.labelEn else preset.label,
                    subtitle = if (en) preset.subtitleEn else preset.subtitle,
                    selected = selected,
                    accentColor = preview.brand,
                    selectedContainerColor = preview.brandSoft,
                    onClick = { onSetColorPalette(preset) },
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(width = 48.dp, height = 34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(preview.heroBg, preview.heroBgDeep),
                                    ),
                                ),
                            contentAlignment = Alignment.BottomEnd,
                        ) {
                            val dotScale by animateFloatAsState(
                                targetValue = if (selected) 1.25f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                                label = "paletteDotScale",
                            )
                            Box(
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(10.dp)
                                    .graphicsLayer {
                                        scaleX = dotScale
                                        scaleY = dotScale
                                    }
                                    .clip(CircleShape)
                                    .background(preview.brand),
                            )
                        }
                    },
                )
            }
        }
    }

    if (showThemeDialog) {
        AppBottomSheet(
            onDismissRequest = { showThemeDialog = false },
            title = nextText(en, "深浅外观", "Appearance"),
            subtitle = nextText(en, "切换浅色、深色或跟随系统外观", "Choose Light, Dark, or follow System"),
        ) {
            ThemeMode.entries.forEach { mode ->
                SheetOptionCard(
                    title = if (en) {
                        when (mode) {
                            ThemeMode.SYSTEM -> "System"
                            ThemeMode.LIGHT -> "Light"
                            ThemeMode.DARK -> "Dark"
                        }
                    } else {
                        mode.label
                    },
                    subtitle = when (mode) {
                        ThemeMode.SYSTEM -> nextText(en, "随系统自动切换日间与夜间", "Automatically match system theme")
                        ThemeMode.LIGHT -> nextText(en, "通透柔和浅色玻璃质感", "Bright frosted light surface")
                        ThemeMode.DARK -> nextText(en, "护眼深邃暗夜质感", "Eye-friendly deep dark surface")
                    },
                    selected = mode == settings.themeMode,
                    onClick = {
                        onSetTheme(mode)
                        showThemeDialog = false
                    },
                )
            }
        }
    }

    if (showGoalDialog) {
        AppBottomSheet(
            onDismissRequest = { showGoalDialog = false },
            title = "设置每日目标",
            subtitle = "决定首页环形进度条与每日打卡完成标准",
        ) {
            listOf(15, 30, 50, 80, 120).forEach { goal ->
                SheetOptionCard(
                    title = "$goal 词 / 天",
                    subtitle = when (goal) {
                        15 -> "轻松保持手感，零压力"
                        30 -> "推荐日常标准节奏"
                        50 -> "稳步提升词汇覆盖"
                        80 -> "备考冲刺高强度练习"
                        else -> "极限全速刷词冲刺"
                    },
                    selected = goal == settings.dailyGoal,
                    onClick = {
                        onSetDailyGoal(goal)
                        showGoalDialog = false
                    },
                )
            }
        }
    }

    if (showKnownBehaviorSheet) {
        AppBottomSheet(
            onDismissRequest = { showKnownBehaviorSheet = false },
            title = "“会 / 记得”处理方式",
            subtitle = "选择答对或闪卡右滑「记得」后，单词如何进入复习系统",
        ) {
            KnownBehavior.entries.forEach { behavior ->
                SheetOptionCard(
                    title = behavior.label,
                    subtitle = behavior.subtitle,
                    selected = settings.knownBehavior == behavior,
                    onClick = {
                        container.settingsStore.setKnownBehavior(behavior)
                        showKnownBehaviorSheet = false
                    },
                )
            }
        }
    }

    if (showQuotaDialog) {
        var rText by remember { mutableStateOf(settings.reviewQuota.toString()) }
        var mText by remember { mutableStateOf(settings.mistakeQuota.toString()) }
        var nText by remember { mutableStateOf(settings.newQuota.toString()) }
        AppBottomSheet(
            onDismissRequest = { showQuotaDialog = false },
            title = "每日学习包题量",
            subtitle = "自定义到期复习、错题巩固与新词的单日抽取配额",
        ) {
            OutlinedTextField(
                value = rText,
                onValueChange = { rText = it.filter(Char::isDigit).take(3) },
                label = { Text("到期复习配额") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = sheetTextFieldColors(),
            )
            OutlinedTextField(
                value = mText,
                onValueChange = { mText = it.filter(Char::isDigit).take(3) },
                label = { Text("错题配额") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = sheetTextFieldColors(),
            )
            OutlinedTextField(
                value = nText,
                onValueChange = { nText = it.filter(Char::isDigit).take(3) },
                label = { Text("新词配额") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = sheetTextFieldColors(),
            )
            SheetActionRow(
                dismissLabel = "取消",
                onDismiss = { showQuotaDialog = false },
                confirmLabel = "保存配额",
                onConfirm = {
                    container.settingsStore.setQuotas(
                        newQuota = nText.toIntOrNull() ?: SettingsStore.DEFAULT_NEW_QUOTA,
                        reviewQuota = rText.toIntOrNull() ?: SettingsStore.DEFAULT_REVIEW_QUOTA,
                        mistakeQuota = mText.toIntOrNull() ?: SettingsStore.DEFAULT_MISTAKE_QUOTA,
                    )
                    onRefreshAll()
                    showQuotaDialog = false
                },
            )
        }
    }

    if (showExamDialog) {
        var nameText by remember { mutableStateOf(settings.examName) }
        var daysText by remember {
            mutableStateOf(
                if (settings.examDate > System.currentTimeMillis()) {
                    ((settings.examDate - System.currentTimeMillis()) / 86_400_000L + 1).toString()
                } else {
                    "30"
                },
            )
        }
        AppBottomSheet(
            onDismissRequest = { showExamDialog = false },
            title = "考试倒计时",
            subtitle = "设置考试节点，首页将自动计算剩余天数与每日建议词量",
        ) {
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                label = { Text("考试名称（如 高考 / 四级）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = sheetTextFieldColors(),
            )
            OutlinedTextField(
                value = daysText,
                onValueChange = { daysText = it.filter(Char::isDigit).take(4) },
                label = { Text("距离考试天数（填 0 表示清除）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = sheetTextFieldColors(),
            )
            SheetActionRow(
                dismissLabel = "取消",
                onDismiss = { showExamDialog = false },
                confirmLabel = "保存设置",
                onConfirm = {
                    val days = daysText.toIntOrNull() ?: 0
                    if (days <= 0) {
                        container.settingsStore.setExam("", 0L)
                    } else {
                        val cal = Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, days)
                            set(Calendar.HOUR_OF_DAY, 0)
                            set(Calendar.MINUTE, 0)
                        }
                        container.settingsStore.setExam(nameText, cal.timeInMillis)
                    }
                    showExamDialog = false
                },
            )
        }
    }

    if (showRateDialog) {
        AppBottomSheet(
            onDismissRequest = { showRateDialog = false },
            title = nextText(en, "朗读语速", "Speech Rate"),
            subtitle = nextText(en, "调节发音播报速率，支持系统与离线语音", "Adjust playback speed for system & offline TTS"),
        ) {
            SettingsStore.SPEECH_RATES.forEach { rate ->
                SheetOptionCard(
                    title = nextText(en, "${rate}× 语速", "${rate}× Speed"),
                    subtitle = when {
                        rate < 0.9f -> nextText(en, "偏慢清晰，适合跟读与听写磨细节", "Slower & clearer for listening practice")
                        rate <= 1.05f -> nextText(en, "标准自然语速", "Natural standard pace")
                        else -> nextText(en, "紧凑提速，适合快刷过词", "Faster pace for quick reviews")
                    },
                    selected = kotlin.math.abs(rate - settings.speechRate) < 0.01f,
                    onClick = {
                        container.settingsStore.setSpeechRate(rate)
                        container.ttsManager.refreshVoice()
                        showRateDialog = false
                    },
                )
            }
        }
    }

    if (showReminderHourDialog) {
        AppBottomSheet(
            onDismissRequest = { showReminderHourDialog = false },
            title = nextText(en, "每日复习提醒时间", "Daily Reminder Time"),
            subtitle = nextText(en, "将在选定整点推送一次温柔复习通知", "Send a gentle daily review notification"),
        ) {
            listOf(8, 12, 18, 20, 21, 22).forEach { h ->
                SheetOptionCard(
                    title = nextText(en, "每天 $h:00", "Daily at $h:00"),
                    selected = h == settings.reminderHour,
                    onClick = {
                        container.settingsStore.setReminderHour(h)
                        ReviewReminder.schedule(context, true, h)
                        showReminderHourDialog = false
                    },
                )
            }
        }
    }

    if (showTtsDiagnose) {
        AppTextSheet(
            title = nextText(en, "发音诊断", "Audio Diagnostics"),
            subtitle = nextText(en, "本地引擎与音频路由状态检测", "Local TTS engine & voice data status"),
            body = container.ttsManager.diagnose(),
            onDismiss = { showTtsDiagnose = false },
        )
    }

    if (showBackupManage) {
        val lastMs = container.autoBackup.latestTime()
        val lastStr = if (lastMs > 0) {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(lastMs))
        } else {
            nextText(en, "暂无", "None")
        }
        AppBottomSheet(
            onDismissRequest = { showBackupManage = false },
            title = nextText(en, "自动备份管理", "Auto Backup"),
            subtitle = nextText(en, "最近快照：$lastStr（共 $backupCount 份）", "Latest: $lastStr ($backupCount saved)"),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = p.surfaceContainer,
                border = BorderStroke(1.dp, p.divider),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(nextText(en, "启用自动备份", "Enable Auto Backup"), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.textPrimary)
                        Text(nextText(en, "定时自动保留本地轻量进度快照（默认每 6 小时）", "Periodically save local progress snapshots (every 6h)"), fontSize = 12.sp, color = p.textSecondary)
                    }
                    Switch(
                        checked = settings.autoBackupEnabled,
                        onCheckedChange = container.settingsStore::setAutoBackupEnabled,
                    )
                }
            }
            SheetOptionCard(
                title = nextText(en, "立即存一份快照", "Save Snapshot Now"),
                subtitle = nextText(en, "保存当前词库进度、星标与助记笔记到本地", "Save current progress, favorites & notes locally"),
                selected = false,
                onClick = {
                    scope.launch {
                        val ok = container.autoBackup.snapshotNow()
                        backupCount = withContext(Dispatchers.IO) { container.autoBackup.count() }
                        onNotice(if (ok) nextText(en, "已保存本地快照", "Snapshot saved") else nextText(en, "快照失败", "Snapshot failed"))
                        showBackupManage = false
                    }
                },
            )
            SheetOptionCard(
                title = nextText(en, "从最近自动备份恢复", "Restore Latest Snapshot"),
                subtitle = nextText(en, "将用最新快照覆盖当前学习状态", "Overwrite current data with the latest snapshot"),
                selected = false,
                onClick = {
                    showBackupManage = false
                    showRestoreBackupConfirm = true
                },
            )
            SheetOptionCard(
                title = nextText(en, "清除备份缓存", "Clear Backup Cache"),
                subtitle = nextText(en, "仅删除历史自动备份文件，不影响当前数据", "Delete old snapshot files only; keeps current data"),
                selected = false,
                destructive = true,
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { container.autoBackup.clearAll() }
                        backupCount = 0
                        onNotice(nextText(en, "已清除全部备份快照", "All backup snapshots cleared"))
                        showBackupManage = false
                    }
                },
            )
            SheetActionRow(
                dismissLabel = null,
                onDismiss = null,
                confirmLabel = nextText(en, "关闭", "Close"),
                onConfirm = { showBackupManage = false },
            )
        }
    }

    if (showRestoreBackupConfirm) {
        AppConfirmSheet(
            title = nextText(en, "从最近自动备份恢复？", "Restore Latest Snapshot?"),
            message = nextText(en, "将用最新本地快照覆盖当前所有学习进度、错题、星标与自建词库，操作不可撤销。", "This will overwrite all current progress, mistakes, favorites, and custom books. This cannot be undone."),
            confirmLabel = nextText(en, "确认覆盖恢复", "Restore"),
            destructive = true,
            onDismiss = { showRestoreBackupConfirm = false },
            onConfirm = {
                showRestoreBackupConfirm = false
                scope.launch {
                    runCatching {
                        val latest = withContext(Dispatchers.IO) { container.autoBackup.latest() }
                            ?: throw IllegalStateException(nextText(en, "暂无可用自动备份", "No snapshot available"))
                        container.backupRepository.replaceFromBackupJson(latest)
                    }.onSuccess { msg ->
                        container.cloudSyncManager.markDirtyAndSchedulePush()
                        onRefreshAll()
                        onNotice(msg)
                    }.onFailure { err ->
                        onNotice(nextText(en, "恢复失败：${err.message}", "Restore failed: ${err.message}"))
                    }
                }
            },
        )
    }

    if (showCloudSyncSheet) {
        CloudSyncSheet(
            state = cloudSyncState,
            manager = container.cloudSyncManager,
            onDismiss = { showCloudSyncSheet = false },
            onNotice = onNotice,
        )
    }

    if (showClearLogConfirm) {
        AppConfirmSheet(
            title = "清空练习记录？",
            message = "清空后所有单词计为未练习，星标与错题保留。",
            confirmLabel = "确认清空",
            destructive = true,
            onDismiss = { showClearLogConfirm = false },
            onConfirm = {
                showClearLogConfirm = false
                scope.launch {
                    container.reviewRepository.clearPracticeLog()
                    onRefreshAll()
                    onNotice("已清空练习记录")
                }
            },
        )
    }

    if (showNextFlashMasterySheet) {
        val en = LocalNextEnglishUi.current
        AppBottomSheet(
            onDismissRequest = { showNextFlashMasterySheet = false },
            title = nextText(en, "闪卡掌握等级", "Flashcard Mastery"),
            subtitle = nextText(
                en,
                "Next 词汇义项掌握等级独立计算，分为 0～7 级（7 级为已掌握）",
                "Next tracks each word sense independently from Level 0 to 7 (Level 7 = Mastered)",
            ),
        ) {
            SheetOptionCard(
                title = nextText(en, "升一级", "Level Up (+1)"),
                subtitle = nextText(en, "每次点「记得」将所选义项掌握等级 +1，逐步进入长期复习", "Increase selected sense(s) by +1 along the spaced review curve"),
                selected = settings.nextFlashMastery == NextFlashMastery.LEVEL_UP,
                onClick = {
                    container.settingsStore.setNextFlashMastery(NextFlashMastery.LEVEL_UP)
                    showNextFlashMasterySheet = false
                },
            )
            SheetOptionCard(
                title = nextText(en, "标为已掌握", "Mark Mastered"),
                subtitle = nextText(en, "点「记得」直接将所选义项设为 7 级（已掌握）", "Jump selected sense(s) straight to Level 7 (Mastered)"),
                selected = settings.nextFlashMastery == NextFlashMastery.MASTERED,
                onClick = {
                    container.settingsStore.setNextFlashMastery(NextFlashMastery.MASTERED)
                    showNextFlashMasterySheet = false
                },
            )
        }
    }

    if (showNextCefrSheet) {
        NextCefrFilterSheet(
            selectedLevels = settings.nextMeaningCefrLevels,
            levelCounts = nextState.cefrWordCounts,
            onDismiss = { showNextCefrSheet = false },
            onApply = { levels ->
                container.settingsStore.setNextMeaningCefrLevels(levels)
                onRefreshNext()
                showNextCefrSheet = false
            },
        )
    }

    if (showHelpDialog) {
        AppTextSheet(
            title = nextText(en, "使用帮助", "Help"),
            subtitle = nextText(en, "学习包、复习机制与题型说明", "Study packs, review curve & drill guide"),
            body = context.getString(R.string.help_body),
            onDismiss = { showHelpDialog = false },
        )
    }

    if (docTitle != null) {
        AppTextSheet(
            title = docTitle.orEmpty(),
            body = docBody,
            onDismiss = { docTitle = null },
        )
    }

    if (showAboutDialog) {
        val info = remember { AboutConfig.load(context, BuildConfig.VERSION_NAME) }
        AppBottomSheet(
            onDismissRequest = { showAboutDialog = false },
            title = "${info.name} ${info.version}",
            subtitle = info.summary.takeIf { it.isNotBlank() },
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = p.surfaceContainer,
                border = BorderStroke(1.dp, p.divider),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    info.rows.forEach { row ->
                        Text(
                            text = if (row.label.isBlank()) row.value else "${row.label}：${row.value}",
                            fontSize = 13.sp,
                            color = p.textSecondary,
                        )
                    }
                    if (info.note.isNotBlank()) {
                        Text(info.note, fontSize = 12.sp, color = p.textHint, lineHeight = 17.sp)
                    }
                }
            }
            SheetActionRow(
                dismissLabel = null,
                onDismiss = null,
                confirmLabel = nextText(en, "关闭", "Close"),
                onConfirm = { showAboutDialog = false },
            )
        }
    }
}
