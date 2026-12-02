package com.worddrill.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.BuildConfig
import com.worddrill.app.R
import com.worddrill.app.data.prefs.SettingsSnapshot
import com.worddrill.app.domain.model.Accent
import com.worddrill.app.domain.model.ThemeMode
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.HeroGradientCard
import com.worddrill.app.ui.components.SectionHeader
import com.worddrill.app.ui.components.SettingRowDivider
import com.worddrill.app.ui.components.SettingRowItem
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import com.worddrill.app.util.AboutConfig

@Composable
fun MineScreen(
    state: MainUiState,
    settings: SettingsSnapshot,
    onSetAccent: (Accent) -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onSetDailyGoal: (Int) -> Unit,
    onNotice: (String) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val context = LocalContext.current
    var showThemeDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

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
            Text(
                text = "我的",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
            )
        }

        item {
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

        item {
            Column {
                SectionHeader(title = "学习与语音")
                GlassCard {
                    SettingRowItem(
                        iconRes = R.drawable.ic_tune,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = "每日目标",
                        subtitle = "影响首页进度条与桌面小组件",
                        trailingText = "${settings.dailyGoal} 词",
                        onClick = { showGoalDialog = true },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_translate,
                        iconTint = p.cyan,
                        iconBg = p.cyanContainer,
                        title = "口音偏好",
                        subtitle = "影响音标显示与朗读发音",
                        trailingText = settings.accent.label,
                        onClick = {
                            val next = if (settings.accent == Accent.US) Accent.UK else Accent.US
                            onSetAccent(next)
                        },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_graphic_eq,
                        iconTint = p.violet,
                        iconBg = p.violetContainer,
                        title = "离线语音包",
                        subtitle = "独立 TTS 引擎 com.worddrill.tts",
                        trailingText = if (settings.offlineTtsEnabled) "已启用" else "系统 TTS",
                        onClick = { onNotice("M4 阶段将接入语音包状态检测与下载管理面板") },
                    )
                }
            }
        }

        item {
            Column {
                SectionHeader(title = "界面与数据")
                GlassCard {
                    SettingRowItem(
                        iconRes = R.drawable.ic_palette,
                        iconTint = p.violet,
                        iconBg = p.violetContainer,
                        title = "主题外观",
                        subtitle = "支持浅色、深色与跟随系统",
                        trailingText = settings.themeMode.label,
                        onClick = { showThemeDialog = true },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_backup,
                        iconTint = p.mint,
                        iconBg = p.mintContainer,
                        title = "备份与恢复",
                        subtitle = "数据保留在本地 worddrill.db，与 1.x 完全兼容",
                        trailingText = "本地保存",
                        onClick = { onNotice("M2 阶段将接入 JSON 备份导入导出与自动快照") },
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_info_outline,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = "关于",
                        subtitle = "Jetpack Compose + Material 3 重构版",
                        trailingText = "v${BuildConfig.VERSION_NAME}",
                        onClick = { showAboutDialog = true },
                    )
                }
            }
        }
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("主题外观") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        TextButton(
                            onClick = {
                                onSetTheme(mode)
                                showThemeDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (mode == settings.themeMode) "✓ ${mode.label}" else mode.label,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("关闭") }
            },
        )
    }

    if (showGoalDialog) {
        val options = listOf(15, 30, 50, 80, 120)
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("设置每日目标") },
            text = {
                Column {
                    options.forEach { goal ->
                        TextButton(
                            onClick = {
                                onSetDailyGoal(goal)
                                showGoalDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (goal == settings.dailyGoal) "✓ $goal 词" else "$goal 词",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGoalDialog = false }) { Text("取消") }
            },
        )
    }

    if (showAboutDialog) {
        val info = remember { AboutConfig.load(context, BuildConfig.VERSION_NAME) }
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("${info.name} ${info.version}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (info.summary.isNotBlank()) Text(info.summary, fontSize = 13.sp)
                    info.rows.forEach { row ->
                        Text(
                            text = if (row.label.isBlank()) row.value else "${row.label}：${row.value}",
                            fontSize = 12.sp,
                            color = p.textSecondary,
                        )
                    }
                    if (info.note.isNotBlank()) {
                        Text(info.note, fontSize = 11.sp, color = p.textHint)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("关闭") }
            },
        )
    }
}
