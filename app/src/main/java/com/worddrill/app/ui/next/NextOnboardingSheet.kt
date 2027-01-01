package com.worddrill.app.ui.next

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.domain.next.NextBookId
import com.worddrill.app.domain.next.NextCefrLevel
import com.worddrill.app.domain.next.NextFlashMastery
import com.worddrill.app.ui.components.AppBottomSheet
import com.worddrill.app.ui.components.NextHeroGradientCard
import com.worddrill.app.ui.theme.WordDrillThemeTokens

/** 当前是否处于 Next 全英文界面模式（由 MainActivity 根部提供）。 */
val LocalNextEnglishUi = compositionLocalOf { false }

fun nextText(en: Boolean, zh: String, enText: String): String = if (en) enText else zh

fun nextBookLabel(book: NextBookId, en: Boolean): String = when (book) {
    NextBookId.GAOKAO_3500 -> if (en) "Gaokao 3500" else book.displayName
    NextBookId.CET4 -> if (en) "CET-4" else book.displayName
}

@Composable
fun NextOnboardingSheet(
    initialFlashMastery: NextFlashMastery,
    initialSkipMastered: Boolean,
    initialCefrLevels: Set<NextCefrLevel>,
    initialEnglishUi: Boolean,
    onSkip: () -> Unit,
    onComplete: (
        flashMastery: NextFlashMastery,
        skipMastered: Boolean,
        cefrLevels: Set<NextCefrLevel>,
        englishUi: Boolean,
    ) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    var flashMastery by remember { mutableStateOf(initialFlashMastery) }
    var skipMastered by remember { mutableStateOf(initialSkipMastered) }
    var cefrLevels by remember { mutableStateOf(initialCefrLevels) }
    var englishUi by remember { mutableStateOf(initialEnglishUi) }

    CompositionLocalProvider(LocalNextEnglishUi provides englishUi) {
        val en = englishUi
        AppBottomSheet(onDismissRequest = onSkip) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NextHeroGradientCard(contentPadding = 16.dp) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF10203A),
                    ) {
                        Text(
                            text = "WORDDRILL NEXT",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = nextText(en, "欢迎开启 Next 模式", "Welcome to WordDrill Next"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF1F5F9),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = nextText(
                            en,
                            "先按你的习惯配置 4 项学习偏好，后续随时可在「我的」或首页调整。",
                            "Customize 4 preferences to tailor your English-immersion workflow. You can change them anytime.",
                        ),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = Color(0xFFBAE6FD).copy(alpha = 0.88f),
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 1. 全英文界面开关
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = p.glassCard,
                        border = BorderStroke(1.dp, p.glassStroke),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = nextText(en, "开启 Next 全英文界面", "Full English UI (Next)"),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = p.textPrimary,
                                )
                                Text(
                                    text = nextText(
                                        en,
                                        "Next 模式的导航、按钮与提示全部切换为英文",
                                        "Display all Next navigation, buttons and labels in English",
                                    ),
                                    fontSize = 11.5.sp,
                                    color = p.textSecondary,
                                )
                            }
                            Switch(
                                checked = englishUi,
                                onCheckedChange = { englishUi = it },
                            )
                        }
                    }

                    // 2. 闪卡掌握等级
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = nextText(en, "闪卡掌握等级", "Flashcard Mastery"),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WizardChoiceCard(
                                title = nextText(en, "记得升一级", "Level Up (+1)"),
                                subtitle = nextText(en, "稳步进入 0–7 级间隔复习", "Gradual 0–7 spaced review"),
                                selected = flashMastery == NextFlashMastery.LEVEL_UP,
                                onClick = { flashMastery = NextFlashMastery.LEVEL_UP },
                                modifier = Modifier.weight(1f),
                            )
                            WizardChoiceCard(
                                title = nextText(en, "直接标已掌握", "Mark Mastered"),
                                subtitle = nextText(en, "直接升至 7 级快速过词", "Jump straight to Level 7"),
                                selected = flashMastery == NextFlashMastery.MASTERED,
                                onClick = { flashMastery = NextFlashMastery.MASTERED },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // 3. 不再抽取已掌握单词
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = p.glassCard,
                        border = BorderStroke(1.dp, p.glassStroke),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = nextText(en, "不再抽取已掌握单词", "Skip Mastered Senses"),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = p.textPrimary,
                                )
                                Text(
                                    text = nextText(
                                        en,
                                        "自动抽题跳过 7 级已掌握义项，专注未掌握部分",
                                        "Exclude Level 7 mastered senses from practice pools",
                                    ),
                                    fontSize = 11.5.sp,
                                    color = p.textSecondary,
                                )
                            }
                            Switch(
                                checked = skipMastered,
                                onCheckedChange = { skipMastered = it },
                            )
                        }
                    }

                    // 4. CEFR 等级筛选
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = nextText(en, "英文释义选择 · CEFR 范围", "Meaning Choice · CEFR Levels"),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary,
                            )
                            Text(
                                text = if (cefrLevels.isEmpty()) {
                                    nextText(en, "当前：全部等级", "Current: All")
                                } else {
                                    NextCefrLevel.entries.filter { it in cefrLevels }.joinToString(" · ") { it.code }
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = p.cyan,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            WizardCefrPill(
                                label = nextText(en, "全部", "All"),
                                selected = cefrLevels.isEmpty(),
                                onClick = { cefrLevels = emptySet() },
                                modifier = Modifier.weight(1.2f),
                            )
                            NextCefrLevel.entries.take(3).forEach { lv ->
                                val active = lv in cefrLevels
                                WizardCefrPill(
                                    label = lv.code,
                                    selected = active,
                                    onClick = { cefrLevels = if (active) cefrLevels - lv else cefrLevels + lv },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NextCefrLevel.entries.drop(3).forEach { lv ->
                                val active = lv in cefrLevels
                                WizardCefrPill(
                                    label = lv.code,
                                    selected = active,
                                    onClick = { cefrLevels = if (active) cefrLevels - lv else cefrLevels + lv },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onSkip,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            text = nextText(en, "跳过", "Skip"),
                            color = p.textSecondary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Button(
                        onClick = { onComplete(flashMastery, skipMastered, cefrLevels, englishUi) },
                        modifier = Modifier
                            .weight(1.5f)
                            .height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.brand),
                    ) {
                        Text(
                            text = nextText(en, "开始使用 Next", "Start Next"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardChoiceCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) p.brandContainer else p.glassCard,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) p.brand else p.glassStroke),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) p.brand else p.textPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = p.textSecondary,
            )
        }
    }
}

@Composable
private fun WizardCefrPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) p.cyanContainer else p.glassCard,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) p.cyan else p.glassStroke),
        onClick = onClick,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) p.cyan else p.textPrimary,
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
