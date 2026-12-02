package com.worddrill.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.data.prefs.SettingsSnapshot
import com.worddrill.app.domain.model.Book
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.HeroGradientCard
import com.worddrill.app.ui.components.IconTile
import com.worddrill.app.ui.components.SectionHeader
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens

@Composable
fun PracticeScreen(
    state: MainUiState,
    settings: SettingsSnapshot,
    onSelectBook: (Book) -> Unit,
    onSelectMode: (PracticeMode) -> Unit,
    onStartDailyPack: () -> Unit,
    onStartPractice: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val progress = (state.summary.todayAnswered.toFloat() / state.summary.dailyGoal.coerceAtLeast(1))
        .coerceIn(0f, 1f)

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
                text = "单词练习",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
                letterSpacing = (-0.3).sp,
            )
        }

        // 今日学习包 Hero 卡片
        item {
            HeroGradientCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "今日学习包",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.heroText,
                        )
                        Text(
                            text = if (state.dailyPack.isEmpty) {
                                "今天没有新词，也没有到期复习"
                            } else {
                                "复习 ${state.dailyPack.due.size} · 错题 ${state.dailyPack.mistakes.size} · 新词 ${state.dailyPack.fresh.size}"
                            },
                            fontSize = 13.sp,
                            color = p.heroSub,
                        )
                    }
                    Text(
                        text = "${state.summary.todayAnswered}/${state.summary.dailyGoal}",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.heroText,
                    )
                }

                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = p.heroText,
                    trackColor = p.heroText.copy(alpha = 0.24f),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "连续 ${state.summary.streak} 天 · 掌握 ${state.mastery.mastered}/${state.mastery.total}",
                        fontSize = 12.sp,
                        color = p.heroSub,
                    )
                    FilledTonalButton(
                        onClick = onStartDailyPack,
                        enabled = !state.dailyPack.isEmpty,
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = p.surface,
                            contentColor = p.brand,
                        ),
                    ) {
                        Text(
                            text = if (state.dailyPack.isEmpty) "今日已完成" else "开始学习包 (${state.dailyPack.total})",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // 词库选择
        if (state.books.isNotEmpty()) {
            item {
                Column {
                    SectionHeader(title = "当前词库")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.books.forEach { book ->
                            val selected = book.id == state.selectedBook?.id
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectBook(book) },
                                label = { Text("${book.name} (${book.wordCount})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = p.brandContainer,
                                    selectedLabelColor = p.brandDark,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // 题型选择
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "练习题型")
                PracticeMode.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { mode ->
                            val selected = mode == state.selectedMode
                            val disabled = mode.needsTts && !settings.ttsEnabled
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(WordDrillDimens.RadiusSmall))
                                    .clickable(enabled = !disabled) { onSelectMode(mode) },
                                shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                                color = if (selected) p.brandSoft else p.glassCard,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) p.brand else p.glassStroke,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconTile(
                                        iconRes = if (mode.needsTts) R.drawable.ic_volume_up else R.drawable.ic_sparkle,
                                        tint = if (selected) p.brand else p.textSecondary,
                                        containerColor = if (selected) p.brandContainer else p.surfaceVariant,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = mode.label,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (disabled) p.textHint else p.textPrimary,
                                        )
                                        Text(
                                            text = if (disabled) "需开启单词朗读" else mode.subtitle,
                                            fontSize = 11.sp,
                                            color = p.textSecondary,
                                            maxLines = 2,
                                            lineHeight = 14.sp,
                                        )
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onStartPractice,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
            ) {
                Text(
                    text = "开始练习 · ${state.selectedMode.label}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        item {
            GlassCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "2.0 重构预览",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.brand,
                    )
                    Text(
                        text = "当前已继承您的全部 1.x 本地词库、学习进度与配置；下一步 M1 里程碑将把 8 种题型答题页完整接入本界面。",
                        fontSize = 12.sp,
                        color = p.textSecondary,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}
