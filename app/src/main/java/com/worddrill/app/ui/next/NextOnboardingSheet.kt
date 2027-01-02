package com.worddrill.app.ui.next

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.domain.next.NextBookId
import com.worddrill.app.domain.next.NextCefrLevel
import com.worddrill.app.domain.next.NextFlashMastery
import com.worddrill.app.ui.components.AppBottomSheet
import com.worddrill.app.ui.components.NextBrandPill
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
    cefrWordCounts: Map<NextCefrLevel, Int> = emptyMap(),
    onSkip: () -> Unit,
    onComplete: (
        flashMastery: NextFlashMastery,
        skipMastered: Boolean,
        cefrLevels: Set<NextCefrLevel>,
        englishUi: Boolean,
    ) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    var step by remember { mutableIntStateOf(0) }
    var flashMastery by remember { mutableStateOf(initialFlashMastery) }
    var skipMastered by remember { mutableStateOf(initialSkipMastered) }
    var cefrLevels by remember { mutableStateOf(initialCefrLevels) }
    var englishUi by remember { mutableStateOf(initialEnglishUi) }
    val hasCounts = cefrWordCounts.isNotEmpty()
    val selectedWordCount = remember(cefrLevels, cefrWordCounts, hasCounts) {
        if (!hasCounts) 1
        else if (cefrLevels.isEmpty()) cefrWordCounts.values.sum()
        else cefrLevels.sumOf { cefrWordCounts[it] ?: 0 }
    }
    val cefrSelectionValid = cefrLevels.isEmpty() || selectedWordCount > 0

    CompositionLocalProvider(LocalNextEnglishUi provides englishUi) {
        val en = englishUi
        val scrollState = rememberScrollState()
        val maxBodyHeight = (LocalConfiguration.current.screenHeightDp * 0.66f).dp
        LaunchedEffect(step) { scrollState.scrollTo(0) }

        AppBottomSheet(
            onDismissRequest = onSkip,
            dismissible = false,
            horizontalPadding = 12.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 顶部步骤指示器（固定不随正文滚动）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NextBrandPill(text = "WORDDRILL NEXT", darkSurface = true)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StepDot(active = step == 0, done = step > 0)
                        StepDot(active = step == 1, done = false)
                        Text(
                            text = "${step + 1} / 2",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.textSecondary,
                        )
                    }
                }

                // 中间可滚区域：weight(1f, fill = false) 优先保留顶/底栏空间 + 最大高度上限 + 禁用 SizeTransform
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = maxBodyHeight)
                        .verticalScroll(scrollState),
                ) {
                    AnimatedContent(
                        targetState = step,
                        transitionSpec = {
                            (fadeIn(tween(180)) togetherWith fadeOut(tween(120))).using(null)
                        },
                        label = "nextOnboardingStep",
                    ) { currentStep ->
                    if (currentStep == 0) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            NextHeroGradientCard(contentPadding = 16.dp) {
                                Text(
                                    text = nextText(en, "欢迎开启 Next 模式", "Welcome to WordDrill Next"),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF1F5F9),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = nextText(
                                        en,
                                        "面向沉浸式英语思维的独立学习空间。与标准模式数据完全隔离，随时可切回，互不覆盖。",
                                        "An independent English-immersion workspace. Fully isolated from Standard mode so you can switch anytime.",
                                    ),
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    color = Color(0xFFBAE6FD).copy(alpha = 0.90f),
                                )
                            }

                            OnboardingFeatureCard(
                                badge = "01",
                                accentColor = p.cyan,
                                accentBg = p.cyanContainer,
                                title = nextText(en, "英英原版释义 · 独立双词库", "English-to-English · Dual Books"),
                                body = nextText(
                                    en,
                                    "内置高中 3500 与大学英语四级原版英文释义，搭配地道语境例句，摆脱中英机械对应。",
                                    "Built-in Gaokao 3500 & CET-4 English definitions with contextual sentences.",
                                ),
                            )
                            OnboardingFeatureCard(
                                badge = "02",
                                accentColor = p.brand,
                                accentBg = p.brandContainer,
                                title = nextText(en, "义项 0～7 级独立掌握度", "Independent Sense Mastery (0–7)"),
                                body = nextText(
                                    en,
                                    "Next 词汇义项掌握等级独立计算，分为 0～7 级（7 级为已掌握）。多义词的每条义项按艾宾浩斯间隔分开巩固，不再一概而论。",
                                    "Each sense is tracked independently from Level 0 to 7 (Level 7 = Mastered) with spaced intervals.",
                                ),
                            )
                            OnboardingFeatureCard(
                                badge = "03",
                                accentColor = p.mint,
                                accentBg = p.mintContainer,
                                title = nextText(en, "跨词库点词联动 & 纯英文听力", "Cross-Book Lookup & EN Listening"),
                                body = nextText(
                                    en,
                                    "释义中任意划线生词可跨两本词库即点即查；配套听音选义、听义选词与全英文界面。",
                                    "Tap any underlined word in definitions to look it up across both books, plus pure-English listening drills.",
                                ),
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = nextText(en, "个性化 Next 偏好", "Customize Next Preferences"),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.textPrimary,
                                )
                                Text(
                                    text = nextText(
                                        en,
                                        "以下配置后续随时可在「我的 → Next 学习设置」中调整。",
                                        "You can adjust all of these anytime in Mine → Next Settings.",
                                    ),
                                    fontSize = 12.sp,
                                    color = p.textSecondary,
                                )
                            }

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
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = p.textPrimary,
                                        )
                                        Text(
                                            text = nextText(
                                                en,
                                                "Next 模式的导航、按钮与提示全部切换为英文（仅保存在本机）",
                                                "Display all Next navigation, buttons and labels in English (local only)",
                                            ),
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp,
                                            color = p.textSecondary,
                                        )
                                    }
                                    Switch(
                                        checked = englishUi,
                                        onCheckedChange = { englishUi = it },
                                    )
                                }
                            }

                            // 2. 闪卡掌握等级（等高双卡 + 0~7 级小字解释）
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = nextText(en, "闪卡掌握等级", "Flashcard Mastery"),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.textPrimary,
                                )
                                Text(
                                    text = nextText(
                                        en,
                                        "Next 词汇义项掌握等级独立计算，分为 0～7 级（7 级为已掌握）。选择在闪卡标记「记得」时的升级方式：",
                                        "Next tracks each word sense independently from Level 0 to 7 (Level 7 = Mastered). Choose how 'Know' updates selected senses:",
                                    ),
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = p.textSecondary,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    WizardChoiceCard(
                                        title = nextText(en, "记得升一级", "Level Up (+1)"),
                                        subtitle = nextText(
                                            en,
                                            "每次记得等级 +1，按 0～7 级间隔稳步复习",
                                            "Increase by +1 per swipe along the 0–7 spaced curve",
                                        ),
                                        selected = flashMastery == NextFlashMastery.LEVEL_UP,
                                        onClick = { flashMastery = NextFlashMastery.LEVEL_UP },
                                        modifier = Modifier.weight(1f),
                                    )
                                    WizardChoiceCard(
                                        title = nextText(en, "直接标已掌握", "Mark Mastered"),
                                        subtitle = nextText(
                                            en,
                                            "一次记得即升至 7 级，适合快速筛词过关",
                                            "Jump straight to Level 7 for rapid screening",
                                        ),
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
                                            text = nextText(en, "不再抽取已掌握义项", "Skip Mastered Senses"),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = p.textPrimary,
                                        )
                                        Text(
                                            text = nextText(
                                                en,
                                                "自动抽题跳过 7 级已掌握义项，同词其他未掌握义项仍会正常出现",
                                                "Exclude Level 7 mastered senses while keeping unmastered senses of the same word",
                                            ),
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp,
                                            color = p.textSecondary,
                                        )
                                    }
                                    Switch(
                                        checked = skipMastered,
                                        onCheckedChange = { skipMastered = it },
                                    )
                                }
                            }

                            // 4. 全局 CEFR 等级范围（含详细小字说明，无“重置全部”按钮）
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = nextText(en, "CEFR 难度范围（全局）", "CEFR Level Range (Global)"),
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
                                Text(
                                    text = nextText(
                                        en,
                                        "CEFR 为欧洲语言难度分级：A1/A2 基础、B1/B2 进阶、C1/C2 高阶。选定后作用于 Next 全部练习与复习抽题（错题本与词库保持全量）。",
                                        "CEFR grades vocabulary difficulty: A1/A2 basic, B1/B2 intermediate, C1/C2 advanced. Applies globally to Next drills & reviews (Mistakes & Library stay full).",
                                    ),
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = p.textSecondary,
                                )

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
                                        val enabled = !hasCounts || (cefrWordCounts[lv] ?: 0) > 0 || active
                                        WizardCefrPill(
                                            label = lv.code,
                                            selected = active,
                                            enabled = enabled,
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
                                        val enabled = !hasCounts || (cefrWordCounts[lv] ?: 0) > 0 || active
                                        WizardCefrPill(
                                            label = lv.code,
                                            selected = active,
                                            enabled = enabled,
                                            onClick = { cefrLevels = if (active) cefrLevels - lv else cefrLevels + lv },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                if (!cefrSelectionValid) {
                                    Text(
                                        text = nextText(
                                            en,
                                            "当前词书在所选 CEFR 等级下暂无词条，请勾选其他等级或选择「全部」",
                                            "No words match the selected CEFR level(s) in this book. Pick another level or choose All.",
                                        ),
                                        fontSize = 11.5.sp,
                                        color = p.wrong,
                                    )
                                }
                            }
                        }
                    }
                }
                }

                // 底部固定操作栏（始终可见，不随正文滚动跳动）
                if (step == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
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
                            onClick = { step = 1 },
                            modifier = Modifier
                                .weight(1.5f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.brand),
                        ) {
                            Text(
                                text = nextText(en, "下一步：偏好设置", "Next: Preferences"),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { step = 0 },
                            modifier = Modifier
                                .weight(0.85f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(
                                text = nextText(en, "上一步", "Back"),
                                color = p.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Button(
                            onClick = { onComplete(flashMastery, skipMastered, cefrLevels, englishUi) },
                            enabled = cefrSelectionValid,
                            modifier = Modifier
                                .weight(1.55f)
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
}

@Composable
private fun StepDot(active: Boolean, done: Boolean) {
    val p = WordDrillThemeTokens.palette
    Box(
        modifier = Modifier
            .height(6.dp)
            .width(if (active) 18.dp else 6.dp)
            .clip(CircleShape)
            .background(
                when {
                    active -> p.cyan
                    done -> p.brand
                    else -> p.divider
                },
            ),
    )
}

@Composable
private fun OnboardingFeatureCard(
    badge: String,
    accentColor: Color,
    accentBg: Color,
    title: String,
    body: String,
) {
    val p = WordDrillThemeTokens.palette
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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badge,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                )
                Text(
                    text = body,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = p.textSecondary,
                )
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) p.brand else p.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 15.5.sp,
                color = p.textSecondary,
                minLines = 3,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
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
    enabled: Boolean = true,
) {
    val p = WordDrillThemeTokens.palette
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = when {
            selected -> p.cyanContainer
            enabled -> p.glassCard
            else -> p.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            when {
                selected -> p.cyan
                enabled -> p.glassStroke
                else -> p.divider.copy(alpha = 0.5f)
            },
        ),
        enabled = enabled,
        onClick = onClick,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = when {
                selected -> p.cyan
                enabled -> p.textPrimary
                else -> p.textHint
            },
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
            textAlign = TextAlign.Center,
        )
    }
}
