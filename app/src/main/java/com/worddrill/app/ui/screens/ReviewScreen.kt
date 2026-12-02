package com.worddrill.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.SectionHeader
import com.worddrill.app.ui.components.SettingRowDivider
import com.worddrill.app.ui.components.SettingRowItem
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens

@Composable
fun ReviewScreen(
    state: MainUiState,
    onStartDueReview: () -> Unit,
    onOpenMistakes: () -> Unit,
    onOpenLearned: () -> Unit,
    onOpenStarred: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenReport: () -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenVocabTest: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val m = state.mastery
    val total = m.total.coerceAtLeast(1)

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
                text = "复习",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
            )
        }

        item {
            GlassCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("今日到期", fontSize = 13.sp, color = p.textSecondary)
                            Text(
                                text = "${state.summary.dueReview} 词",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.brand,
                            )
                        }
                        Button(
                            onClick = onStartDueReview,
                            enabled = state.summary.dueReview > 0,
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Text(if (state.summary.dueReview > 0) "立即复习" else "暂无到期")
                        }
                    }

                    Text(
                        text = "掌握度分布（${state.selectedBook?.name ?: "当前词库"}）",
                        fontSize = 13.sp,
                        color = p.textSecondary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(p.surfaceVariant),
                    ) {
                        if (m.mastered > 0) {
                            Box(
                                Modifier
                                    .weight(m.mastered.toFloat() / total)
                                    .fillMaxHeight()
                                    .background(p.correct),
                            )
                        }
                        if (m.familiar > 0) {
                            Box(
                                Modifier
                                    .weight(m.familiar.toFloat() / total)
                                    .fillMaxHeight()
                                    .background(p.cyan),
                            )
                        }
                        if (m.learning > 0) {
                            Box(
                                Modifier
                                    .weight(m.learning.toFloat() / total)
                                    .fillMaxHeight()
                                    .background(p.brand),
                            )
                        }
                        if (m.fresh > 0) {
                            Box(
                                Modifier
                                    .weight(m.fresh.toFloat() / total)
                                    .fillMaxHeight()
                                    .background(p.surfaceVariant),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("已掌握 ${m.mastered}", fontSize = 11.sp, color = p.correct)
                        Text("较熟 ${m.familiar}", fontSize = 11.sp, color = p.cyan)
                        Text("学习中 ${m.learning}", fontSize = 11.sp, color = p.brand)
                        Text("未学 ${m.untouched}", fontSize = 11.sp, color = p.textHint)
                    }
                }
            }
        }

        item {
            Column {
                SectionHeader(title = "复习与词本")
                GlassCard {
                    SettingRowItem(
                        iconRes = R.drawable.ic_error_outline,
                        iconTint = p.wrong,
                        iconBg = p.wrongBg,
                        title = "错题本",
                        subtitle = "排序、导出 CSV、重练错题",
                        trailingText = "${state.mistakeCount} 词",
                        onClick = onOpenMistakes,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_history,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = "已学过",
                        subtitle = "掌握度分层与进度回看",
                        onClick = onOpenLearned,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_star_filled,
                        iconTint = p.star,
                        iconBg = p.warmBg,
                        title = "星标词汇",
                        subtitle = "重点收藏的单词",
                        trailingText = "${state.starredCount} 词",
                        onClick = onOpenStarred,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_visibility,
                        iconTint = p.textSecondary,
                        iconBg = p.surfaceVariant,
                        title = "已屏蔽单词",
                        subtitle = "恢复屏蔽并重排词序",
                        onClick = onOpenBlocked,
                    )
                }
            }
        }

        item {
            Column {
                SectionHeader(title = "统计与挑战")
                GlassCard {
                    SettingRowItem(
                        iconRes = R.drawable.ic_assessment,
                        iconTint = p.violet,
                        iconBg = p.violetContainer,
                        title = "学习报告",
                        subtitle = "打卡热力图、7 天曲线与分享图",
                        trailingText = "累计 ${state.summary.totalAnswered} 题",
                        onClick = onOpenReport,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_grade,
                        iconTint = p.accent,
                        iconBg = p.warmBg,
                        title = "成就徽章",
                        subtitle = "连续打卡、掌握词数、秒答解锁",
                        onClick = onOpenAchievements,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_check_circle,
                        iconTint = p.cyan,
                        iconBg = p.cyanContainer,
                        title = "词汇量自测",
                        subtitle = "抽样 30 词快速估算词汇量",
                        onClick = onOpenVocabTest,
                    )
                }
            }
        }
    }
}
