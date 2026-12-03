package com.worddrill.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.PillBadge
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
            bottom = 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(WordDrillDimens.CardGap),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "复习",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    letterSpacing = (-0.4).sp,
                )
                PillBadge(
                    text = state.selectedBook?.name ?: "当前词库",
                    containerColor = p.glassCard,
                    contentColor = p.textPrimary,
                    iconRes = R.drawable.ic_book,
                )
            }
        }

        item {
            GlassCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("今日待复习", fontSize = 13.sp, color = p.textSecondary)
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "${state.summary.dueReview}",
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.brand,
                                )
                                Text(
                                    text = "词",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = p.textSecondary,
                                    modifier = Modifier.padding(bottom = 5.dp),
                                )
                            }
                        }
                        Button(
                            onClick = onStartDueReview,
                            enabled = state.summary.dueReview > 0,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = p.brand, contentColor = Color.White),
                        ) {
                            Text(
                                text = if (state.summary.dueReview > 0) "立即复习" else "暂无到期",
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    HorizontalDivider(color = p.divider, thickness = 1.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "掌握度分布",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.textPrimary,
                        )
                        Text(
                            text = "已掌握 ${m.masteredPercent}%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.correct,
                        )
                    }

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

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MasteryLegendPill("已掌握 ${m.mastered}", p.correct, p.surfaceVariant, Modifier.weight(1f))
                            MasteryLegendPill("较熟 ${m.familiar}", p.cyan, p.surfaceVariant, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MasteryLegendPill("学习中 ${m.learning}", p.brand, p.surfaceVariant, Modifier.weight(1f))
                            MasteryLegendPill("未学 ${m.untouched}", p.textHint, p.surfaceVariant, Modifier.weight(1f))
                        }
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
                        trailingBadgeBg = p.wrongBg,
                        trailingBadgeColor = p.wrong,
                        showChevron = true,
                        onClick = onOpenMistakes,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_history,
                        iconTint = p.brand,
                        iconBg = p.brandContainer,
                        title = "已学过",
                        subtitle = "掌握度分层与进度回看",
                        showChevron = true,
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
                        trailingBadgeBg = p.warmBg,
                        trailingBadgeColor = p.accent,
                        showChevron = true,
                        onClick = onOpenStarred,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_visibility,
                        iconTint = p.textSecondary,
                        iconBg = p.surfaceVariant,
                        title = "已屏蔽单词",
                        subtitle = "恢复屏蔽并重排词序",
                        showChevron = true,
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
                        showChevron = true,
                        onClick = onOpenReport,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_grade,
                        iconTint = p.accent,
                        iconBg = p.warmBg,
                        title = "成就徽章",
                        subtitle = "连续打卡、掌握词数、秒答解锁",
                        showChevron = true,
                        onClick = onOpenAchievements,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_check_circle,
                        iconTint = p.cyan,
                        iconBg = p.cyanContainer,
                        title = "词汇量自测",
                        subtitle = "抽样 30 词快速估算词汇量",
                        showChevron = true,
                        onClick = onOpenVocabTest,
                    )
                }
            }
        }
    }
}

@Composable
private fun MasteryLegendPill(
    text: String,
    dotColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bgColor.copy(alpha = 0.6f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = p.textPrimary,
            )
        }
    }
}
