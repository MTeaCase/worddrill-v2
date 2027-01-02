package com.worddrill.app.ui.next

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.domain.model.Accent
import com.worddrill.app.domain.next.AppMode
import com.worddrill.app.domain.next.NextBookId
import com.worddrill.app.domain.next.NextCatalog
import com.worddrill.app.domain.next.NextCefrLevel
import com.worddrill.app.domain.next.NextPracticeMode
import com.worddrill.app.domain.next.NextProgress
import com.worddrill.app.domain.next.NextScheduler
import com.worddrill.app.domain.next.NextWord
import com.worddrill.app.ui.components.AppBottomSheet
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.NextBrandPill
import com.worddrill.app.ui.components.NextHeroGradientCard
import com.worddrill.app.ui.components.PillBadge
import com.worddrill.app.ui.components.PillChoiceChip
import com.worddrill.app.ui.components.SectionHeader
import com.worddrill.app.ui.components.SettingRowDivider
import com.worddrill.app.ui.components.SettingRowItem
import com.worddrill.app.ui.components.TopModeBadge
import com.worddrill.app.ui.components.sheetTextFieldColors
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import com.worddrill.app.util.TtsManager

private val NextCyan = Color(0xFF38BDF8)
private val NextHeroText = Color(0xFFF1F5F9)
private val NextHeroSub = Color(0xFFBAE6FD)

@Composable
fun NextCatalogErrorView(
    message: String,
    onRetry: () -> Unit,
    onSwitchToStandard: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassCard {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_error_outline),
                    contentDescription = null,
                    tint = p.wrong,
                    modifier = Modifier.size(36.dp),
                )
                Text(
                    text = nextText(en, "Next 词库加载失败", "Failed to Load Next Dictionary"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                )
                Text(
                    text = message,
                    fontSize = 13.sp,
                    color = p.textSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(nextText(en, "重试加载", "Retry"), color = p.textPrimary)
                    }
                    Button(
                        onClick = onSwitchToStandard,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.brand),
                    ) {
                        Text(nextText(en, "切回标准模式", "Standard Mode"), color = Color.White)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NextPracticeScreen(
    state: NextUiState,
    sessionSize: Int,
    onSelectSessionSize: (Int) -> Unit,
    onSelectBook: (NextBookId) -> Unit,
    onSwitchToStandard: () -> Unit,
    onRetryLoad: () -> Unit,
    onStartPractice: (NextPracticeMode) -> Unit,
    onOpenReview: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current

    if (state.errorMessage != null) {
        NextCatalogErrorView(
            message = state.errorMessage,
            onRetry = onRetryLoad,
            onSwitchToStandard = onSwitchToStandard,
        )
        return
    }

    if (state.loading && state.catalog == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = p.brand, strokeWidth = 3.dp)
                Text(nextText(en, "正在加载 Next 词库…", "Loading Next dictionary…"), fontSize = 13.sp, color = p.textSecondary)
            }
        }
        return
    }

    val totalSenses = state.catalog?.senses?.size ?: 0
    val mastered = state.masteredSenseCount
    val learning = state.learningSenseCount
    val unseen = (totalSenses - mastered - learning).coerceAtLeast(0)
    val denom = totalSenses.coerceAtLeast(1).toFloat()
    val masteredWeight by animateFloatAsState(
        targetValue = (mastered / denom).coerceAtLeast(0f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "nextMasteredRatio",
    )
    val learningWeight by animateFloatAsState(
        targetValue = (learning / denom).coerceAtLeast(0f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "nextLearningRatio",
    )
    val unseenWeight by animateFloatAsState(
        targetValue = (unseen / denom).coerceAtLeast(0f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "nextUnseenRatio",
    )
    val masteredPercent = if (totalSenses > 0) (mastered * 100 / totalSenses) else 0
    val learnedPercent = if (totalSenses > 0) ((mastered + learning) * 100 / totalSenses) else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = WordDrillDimens.ScreenPadding,
                end = WordDrillDimens.ScreenPadding,
                top = 14.dp,
                bottom = 24.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(WordDrillDimens.CardGap),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "WordDrill",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    letterSpacing = (-0.4).sp,
                )
                NextBrandPill(text = "NEXT")
            }
            TopModeBadge(
                currentMode = AppMode.NEXT,
                onToggle = onSwitchToStandard,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NextBookId.entries.forEach { book ->
                val selected = state.bookId == book
                val suffix = if (selected && state.catalog?.bookId == book) " · ${state.catalog.words.size}" else ""
                PillChoiceChip(
                    selected = selected,
                    label = "${nextBookLabel(book, en)}$suffix",
                    onClick = { onSelectBook(book) },
                )
            }
            if (state.isSwitchingBook) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(16.dp),
                    color = p.brand,
                    strokeWidth = 2.dp,
                )
            }
        }

        NextHeroGradientCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = nextText(en, "词义进度", "Sense Progress"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NextHeroSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, NextCyan.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = nextText(en, "已掌握 $masteredPercent%", "$masteredPercent% Mastered"),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NextCyan,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${mastered + learning}",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = NextHeroText,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = nextText(
                        en,
                        "/ $totalSenses 义项已学 ($learnedPercent%)",
                        "/ $totalSenses senses learned ($learnedPercent%)",
                    ),
                    fontSize = 12.5.sp,
                    color = NextHeroSub.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            Spacer(Modifier.height(12.dp))

            var barRevealed by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { barRevealed = true }
            val barRevealScale by animateFloatAsState(
                targetValue = if (barRevealed) 1f else 0f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
                label = "nextSenseBarReveal",
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        scaleX = barRevealScale
                    },
            ) {
                if (masteredWeight > 0.001f) {
                    Box(
                        Modifier
                            .weight(masteredWeight)
                            .fillMaxHeight()
                            .background(p.mint),
                    )
                }
                if (learningWeight > 0.001f) {
                    Box(
                        Modifier
                            .weight(learningWeight)
                            .fillMaxHeight()
                            .background(NextCyan),
                    )
                }
                if (unseenWeight > 0.001f) {
                    Box(
                        Modifier
                            .weight(unseenWeight)
                            .fillMaxHeight()
                            .background(Color.Transparent),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SenseLegendItem(nextText(en, "已掌握 $mastered", "Mastered $mastered"), p.mint)
                SenseLegendItem(nextText(en, "学习中 $learning", "Learning $learning"), NextCyan)
                SenseLegendItem(nextText(en, "未学习 $unseen", "Unseen $unseen"), Color.White.copy(alpha = 0.38f))
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 1.dp)
            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = nextText(en, "今日已练 ${state.todayCount}", "Today ${state.todayCount}"),
                    fontSize = 11.5.sp,
                    color = NextHeroSub.copy(alpha = 0.85f),
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = nextText(en, "待复习 ${state.dueSenses.size}", "Due ${state.dueSenses.size}"),
                    fontSize = 11.5.sp,
                    color = NextHeroSub.copy(alpha = 0.85f),
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = nextText(en, "错题 ${state.mistakeSenses.size}", "Mistakes ${state.mistakeSenses.size}"),
                    fontSize = 11.5.sp,
                    color = NextHeroSub.copy(alpha = 0.85f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = nextText(en, "每次题数", "Session Size"),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.textSecondary,
                maxLines = 1,
                softWrap = false,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsStore.NEXT_SESSION_SIZE_OPTIONS.forEach { count ->
                    PillChoiceChip(
                        selected = sessionSize == count,
                        label = nextText(en, "${count}题", "$count"),
                        onClick = { onSelectSessionSize(count) },
                    )
                }
            }
        }

        Text(
            text = nextText(en, "专项练习", "Focused Drills"),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = p.textPrimary,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NextModeEntryCard(
                title = nextText(en, "英文闪卡", "Flashcards"),
                subtitle = nextText(en, "点击翻面 · 查看释义与多义", "Tap to flip · view all senses"),
                iconRes = R.drawable.ic_flashcard,
                accentColor = p.brand,
                accentBg = p.brandContainer,
                modifier = Modifier.weight(1f),
                onClick = { onStartPractice(NextPracticeMode.SPECIAL_FLASH) },
            )
            NextModeEntryCard(
                title = nextText(en, "英文释义选择", "Meaning Choice"),
                subtitle = nextText(en, "例句语境 · 四选一英英辨析", "Context sentence · 4-way EN quiz"),
                iconRes = R.drawable.ic_translate,
                accentColor = p.cyan,
                accentBg = p.cyanContainer,
                modifier = Modifier.weight(1f),
                onClick = { onStartPractice(NextPracticeMode.SPECIAL_MEANING) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NextModeEntryCard(
                title = nextText(en, "听音选义", "Listen → Meaning"),
                subtitle = nextText(en, "听英文发音 · 选英文释义", "Hear word · pick EN meaning"),
                iconRes = R.drawable.ic_volume_up,
                accentColor = p.mint,
                accentBg = p.mintContainer,
                modifier = Modifier.weight(1f),
                onClick = { onStartPractice(NextPracticeMode.SPECIAL_LISTEN_MEANING) },
            )
            NextModeEntryCard(
                title = nextText(en, "听义选词", "Listen → Word"),
                subtitle = nextText(en, "听英文释义 · 选对应单词", "Hear meaning · pick word"),
                iconRes = R.drawable.ic_graphic_eq,
                accentColor = p.warn,
                accentBg = p.warmBg,
                modifier = Modifier.weight(1f),
                onClick = { onStartPractice(NextPracticeMode.SPECIAL_LISTEN_WORD) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NextModeEntryCard(
                title = nextText(en, "例句选词", "Cloze Choice"),
                subtitle = nextText(en, "语境挖空 · 词形匹配四选一", "Fill blank · 4-way word quiz"),
                iconRes = R.drawable.ic_note,
                accentColor = p.brand,
                accentBg = p.brandContainer,
                modifier = Modifier.weight(1f),
                onClick = { onStartPractice(NextPracticeMode.SPECIAL_CLOZE_CHOICE) },
            )
            NextModeEntryCard(
                title = nextText(en, "例句拼写", "Cloze Spell"),
                subtitle = nextText(en, "语境挖空 · 拼写实际词形", "Fill blank · spell exact form"),
                iconRes = R.drawable.ic_description,
                accentColor = p.cyan,
                accentBg = p.cyanContainer,
                modifier = Modifier.weight(1f),
                onClick = { onStartPractice(NextPracticeMode.SPECIAL_CLOZE_SPELL) },
            )
        }

        GlassCard(onClick = { onStartPractice(NextPracticeMode.SPECIAL_PHRASE) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.mintContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sparkle),
                            contentDescription = null,
                            tint = p.mint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = nextText(en, "短语专项", "Phrases Drill"),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = nextText(en, "语块搭配 · 例句与英英释义辨析", "Chunks & idioms · EN meaning quiz"),
                            fontSize = 12.sp,
                            color = p.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = p.textHint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        GlassCard(onClick = onOpenReview) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = nextText(en, "近 7 天学习概况", "7-Day Overview"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.textPrimary,
                    )
                    Text(
                        text = nextText(
                            en,
                            "共练 ${state.weekTotal} 次 · 客观题正确率 ${state.weekAccuracyPercent}% · 学习中 ${state.learningSenseCount} 义项",
                            "${state.weekTotal} drills · ${state.weekAccuracyPercent}% accuracy · ${state.learningSenseCount} learning",
                        ),
                        fontSize = 12.sp,
                        color = p.textSecondary,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = p.textHint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun NextCefrFilterSheet(
    selectedLevels: Set<NextCefrLevel>,
    levelCounts: Map<NextCefrLevel, Int>,
    onDismiss: () -> Unit,
    onApply: (Set<NextCefrLevel>) -> Unit,
    title: String? = null,
    subtitle: String? = null,
    description: String? = null,
    allOptionLabel: String? = null,
    confirmLabel: String? = null,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    var draft by remember(selectedLevels) { mutableStateOf(selectedLevels) }
    val allAvailable = remember(levelCounts) { levelCounts.values.sum() }
    val selectedAvailable = remember(draft, levelCounts) {
        if (draft.isEmpty()) allAvailable else draft.sumOf { levelCounts[it] ?: 0 }
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title ?: nextText(en, "CEFR 难度范围（全局）", "CEFR Level Range (Global)"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                )
                Text(
                    text = subtitle ?: nextText(
                        en,
                        "Next 全局词库共 $allAvailable 词 · 当前已选 $selectedAvailable 词（支持多选）",
                        "$selectedAvailable of $allAvailable words across all Next books (multi-select)",
                    ),
                    fontSize = 12.sp,
                    color = p.textSecondary,
                )
                Text(
                    text = description ?: nextText(
                        en,
                        "CEFR 为欧洲语言难度分级：A1/A2 基础、B1/B2 进阶、C1/C2 高阶。作为全局筛选作用于所有 Next 词库与练习抽题（错题本与词库浏览仍保留全量）。",
                        "CEFR grades difficulty: A1/A2 basic, B1/B2 intermediate, C1/C2 advanced. Applies globally across all Next books & drills (Mistakes & Library stay full).",
                    ),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = p.textHint,
                )
            }

            // 全部选项
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = if (draft.isEmpty()) p.brandContainer else p.surfaceVariant.copy(alpha = 0.7f),
                border = BorderStroke(
                    width = if (draft.isEmpty()) 1.5.dp else 1.dp,
                    color = if (draft.isEmpty()) p.brand else p.divider,
                ),
                onClick = { draft = emptySet() },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = allOptionLabel ?: nextText(en, "全部 CEFR 等级", "All CEFR Levels"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (draft.isEmpty()) p.brand else p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Text(
                        text = nextText(en, "$allAvailable 词", "$allAvailable words"),
                        fontSize = 12.sp,
                        color = if (draft.isEmpty()) p.brand else p.textHint,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            // A1-C2 2×3 网格（全部 6 个等级始终可选）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NextCefrLevel.entries.chunked(3).forEach { rowLevels ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowLevels.forEach { level ->
                            val count = levelCounts[level] ?: 0
                            val checked = level in draft
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = if (checked) p.cyanContainer else p.glassCard,
                                border = BorderStroke(
                                    width = if (checked) 1.5.dp else 1.dp,
                                    color = if (checked) p.cyan else p.glassStroke,
                                ),
                                onClick = {
                                    draft = if (checked) draft - level else draft + level
                                },
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = level.code,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (checked) p.cyan else p.textPrimary,
                                    )
                                    Text(
                                        text = nextText(en, "$count 词", "$count"),
                                        fontSize = 11.sp,
                                        color = if (checked) p.cyan.copy(alpha = 0.85f) else p.textHint,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onApply(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp)
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.brand),
            ) {
                Text(confirmLabel ?: nextText(en, "保存范围", "Save Range"), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SenseLegendItem(text: String, dotColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = NextHeroText.copy(alpha = 0.92f),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun NextModeEntryCard(
    title: String,
    subtitle: String,
    iconRes: Int,
    accentColor: Color,
    accentBg: Color,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeActive: Boolean = false,
    onBadgeClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    GlassCard(modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (badgeText != null && onBadgeClick != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (badgeActive) accentBg else p.surfaceVariant,
                        border = BorderStroke(1.dp, if (badgeActive) accentColor.copy(alpha = 0.45f) else p.divider),
                        onClick = onBadgeClick,
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (badgeActive) accentColor else p.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = p.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun NextReviewScreen(
    state: NextUiState,
    keepMistakesPermanently: Boolean = false,
    onSwitchToStandard: () -> Unit,
    onRetryLoad: () -> Unit,
    onStartDue: () -> Unit,
    onOpenMistakes: () -> Unit,
    onOpenLearned: () -> Unit,
    onOpenStarred: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current

    if (state.errorMessage != null) {
        NextCatalogErrorView(
            message = state.errorMessage,
            onRetry = onRetryLoad,
            onSwitchToStandard = onSwitchToStandard,
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = WordDrillDimens.ScreenPadding,
            end = WordDrillDimens.ScreenPadding,
            top = 14.dp,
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
                Text(
                    text = nextText(en, "复习 · Next", "Review · Next"),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                PillBadge(
                    text = nextBookLabel(state.bookId, en),
                    containerColor = p.glassCard,
                    contentColor = p.textSecondary,
                )
            }
        }

        item {
            NextHeroGradientCard {
                Text(nextText(en, "到期义项复习", "Due Sense Review"), fontSize = 13.sp, color = NextHeroSub)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                    ) {
                        Text(
                            text = nextText(en, "${state.dueSenses.size} 项待复习", "${state.dueSenses.size} due"),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = NextHeroText,
                        )
                        Text(
                            text = when {
                                state.dueSenses.isNotEmpty() -> nextText(en, "按到期先后安排，同日答错降一级", "Ordered by due date · wrong drops 1 level")
                                state.nextDueDay != null -> nextText(en, "全部复习完成 · 下次到期 ${state.nextDueDay}", "All caught up · next due ${state.nextDueDay}")
                                else -> nextText(en, "完成练习后将自动安排 0–7 级复习", "Complete drills to schedule 0–7 spaced review")
                            },
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = NextHeroSub.copy(alpha = 0.85f),
                        )
                    }
                    Button(
                        onClick = onStartDue,
                        enabled = state.dueSenses.isNotEmpty(),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NextCyan,
                            contentColor = Color(0xFF081220),
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = nextText(en, "开始复习", "Review"),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = nextText(en, "掌握等级分布（0–7 级）", "Mastery Levels (L0–L7)"),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        Text(
                            text = nextText(en, "7 级已掌握 ${state.masteredSenseCount}", "Mastered (L7) ${state.masteredSenseCount}"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.mint,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.levelCounts.forEachIndexed { level, count ->
                            val isMastered = level == NextScheduler.masteredLevel
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isMastered) p.mintContainer else p.surfaceVariant,
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "$count",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isMastered) p.mint else p.textPrimary,
                                    )
                                    Text(
                                        text = "L$level",
                                        fontSize = 10.sp,
                                        color = p.textHint,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Column {
                SectionHeader(title = nextText(en, "复习与词库", "Review & Lists"))
                GlassCard {
                    SettingRowItem(
                        iconRes = R.drawable.ic_error_outline,
                        iconTint = p.wrong,
                        iconBg = p.wrongBg,
                        title = nextText(en, "错题本", "Mistakes"),
                        subtitle = if (keepMistakesPermanently) {
                            nextText(en, "重练、手动移除与清空（永久保留）", "Retry, remove & clear (permanent)")
                        } else {
                            nextText(en, "重练、手动移除与清空", "Retry, remove & clear")
                        },
                        trailingText = nextText(en, "${state.mistakeSenses.size} 项", "${state.mistakeSenses.size}"),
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
                        title = nextText(en, "已学过", "Learned"),
                        subtitle = nextText(en, "0–7 级分层与进度回看", "Review L0–L7 mastery tiers"),
                        trailingText = nextText(en, "${state.learnedSenses.size} 项", "${state.learnedSenses.size}"),
                        showChevron = true,
                        onClick = onOpenLearned,
                    )
                    SettingRowDivider()
                    SettingRowItem(
                        iconRes = R.drawable.ic_star_filled,
                        iconTint = p.star,
                        iconBg = p.warmBg,
                        title = nextText(en, "星标词汇", "Starred"),
                        subtitle = nextText(en, "重点收藏的单词", "Your bookmarked words"),
                        trailingText = nextText(en, "${state.starredWords.size} 词", "${state.starredWords.size}"),
                        trailingBadgeBg = p.warmBg,
                        trailingBadgeColor = p.accent,
                        showChevron = true,
                        onClick = onOpenStarred,
                    )
                }
            }
        }

        item {
            Column {
                SectionHeader(title = nextText(en, "近半年打卡热力图", "6-Month Activity Heatmap"))
                GlassCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = nextText(
                                    en,
                                    "活跃 ${state.activeDays} 天 · 连续 ${state.streakDays} 天 · 共 ${state.heatmapTotal} 项",
                                    "${state.activeDays} active · ${state.streakDays}d streak · ${state.heatmapTotal} drills",
                                ),
                                fontSize = 12.sp,
                                color = p.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            NextHeatmapLegend(
                                emptyColor = p.surfaceVariant,
                                lowColor = p.brandContainer,
                                midColor = p.cyan.copy(alpha = 0.65f),
                                highColor = p.cyan,
                            )
                        }
                        NextHeatmapGrid(
                            days = state.heatmapDays,
                            emptyColor = p.surfaceVariant,
                            lowColor = p.brandContainer,
                            midColor = p.cyan.copy(alpha = 0.65f),
                            highColor = p.cyan,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NextLibraryScreen(
    state: NextUiState,
    accent: Accent,
    tts: TtsManager,
    onSelectBook: (NextBookId) -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (NextLibraryFilter) -> Unit,
    onLibraryCefrChange: (Set<NextCefrLevel>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetManualLevel: (String, Int) -> Unit,
    onSwitchToStandard: () -> Unit,
    onRetryLoad: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    var selectedWord by remember { mutableStateOf<NextWord?>(null) }
    var showCefrSheet by remember { mutableStateOf(false) }

    if (state.errorMessage != null) {
        NextCatalogErrorView(
            message = state.errorMessage,
            onRetry = onRetryLoad,
            onSwitchToStandard = onSwitchToStandard,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WordDrillDimens.ScreenPadding),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = nextText(en, "词库 · Next", "Library · Next"),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            PillBadge(
                text = nextText(en, "${state.filteredWords.size} 词", "${state.filteredWords.size} words"),
                containerColor = p.glassCard,
                contentColor = p.textSecondary,
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NextBookId.entries.forEach { book ->
                PillChoiceChip(
                    selected = state.bookId == book,
                    label = nextBookLabel(book, en),
                    onClick = { onSelectBook(book) },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = state.query,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(nextText(en, "搜索英文词头或词形…", "Search word or form…"), fontSize = 14.sp) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = p.textHint,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = nextText(en, "清除", "Clear"),
                            tint = p.textHint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            colors = sheetTextFieldColors(),
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NextLibraryFilter.entries.forEach { filter ->
                PillChoiceChip(
                    selected = state.filter == filter,
                    label = filter.labelFor(en),
                    onClick = { onFilterChange(filter) },
                )
            }
            val cefrActive = state.libraryCefrLevels.isNotEmpty()
            val cefrLabel = when (state.libraryCefrLevels.size) {
                0 -> "CEFR"
                1 -> "CEFR · ${state.libraryCefrLevels.first().code}"
                2 -> "CEFR · ${NextCefrLevel.entries.filter { it in state.libraryCefrLevels }.joinToString("/") { it.code }}"
                else -> "CEFR (${state.libraryCefrLevels.size})"
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (cefrActive) p.cyanContainer else p.glassCard,
                border = BorderStroke(1.dp, if (cefrActive) p.cyan else p.glassStroke),
                onClick = { showCefrSheet = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_filter),
                        contentDescription = null,
                        tint = if (cefrActive) p.cyan else p.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = cefrLabel,
                        fontSize = 12.5.sp,
                        fontWeight = if (cefrActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (cefrActive) p.cyan else p.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.filteredWords, key = { it.id }) { word ->
                val isFav = word.id in state.snapshot.favorites
                val senseCount = word.senses.size
                val masteredCount = word.senses.count { state.snapshot.progress[it.id]?.level == NextScheduler.masteredLevel }
                val startedCount = word.senses.count { state.snapshot.progress[it.id] != null }
                val maxLevel = word.senses.maxOfOrNull { state.snapshot.progress[it.id]?.level ?: -1 } ?: -1
                val hasRare = word.senses.any { it.isRare }
                val firstSense = word.senses.firstOrNull()
                val trimmedQuery = state.query.trim()
                val headwordText = remember(word.word, trimmedQuery, p.brand, p.brandContainer) {
                    highlightMatchedLetters(word.word, trimmedQuery, p.brand, p.brandContainer)
                }
                val matchedForm = remember(word.word, word.forms, trimmedQuery) {
                    if (trimmedQuery.isEmpty() || word.word.contains(trimmedQuery, ignoreCase = true)) {
                        null
                    } else {
                        word.forms.firstOrNull { it.contains(trimmedQuery, ignoreCase = true) }
                    }
                }
                val matchedFormText = remember(matchedForm, trimmedQuery, p.brand, p.brandContainer) {
                    matchedForm?.let { highlightMatchedLetters(it, trimmedQuery, p.brand, p.brandContainer) }
                }

                GlassCard(onClick = { selectedWord = word }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = headwordText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (word.cefrLevel.isNotBlank()) {
                                    Text(word.cefrLevel, fontSize = 10.5.sp, color = p.brand, fontWeight = FontWeight.SemiBold)
                                }
                                if (hasRare) {
                                    PillBadge(nextText(en, "僻义", "Rare"), p.warmBg, p.warn)
                                }
                                if (maxLevel >= 0) {
                                    val allMastered = senseCount > 0 && masteredCount == senseCount
                                    val badgeLabel = when {
                                        allMastered -> nextText(en, "已掌握", "Mastered")
                                        masteredCount > 0 -> nextText(en, "已掌握 $masteredCount/$senseCount", "$masteredCount/$senseCount")
                                        senseCount > 1 -> "L$maxLevel · $startedCount/$senseCount"
                                        else -> "L$maxLevel"
                                    }
                                    PillBadge(
                                        text = badgeLabel,
                                        containerColor = if (allMastered) p.mintContainer else p.brandContainer,
                                        contentColor = if (allMastered) p.mint else p.brand,
                                    )
                                }
                            }
                            if (matchedFormText != null) {
                                Text(
                                    text = buildAnnotatedString {
                                        append(nextText(en, "词形：", "Form: "))
                                        append(matchedFormText)
                                    },
                                    fontSize = 11.5.sp,
                                    color = p.textHint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (firstSense != null) {
                                Text(
                                    text = "${firstSense.partOfSpeech} ${firstSense.definitionEn ?: firstSense.definitionZh}",
                                    fontSize = 12.5.sp,
                                    color = p.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { onToggleFavorite(word.id) }) {
                            Icon(
                                painter = painterResource(
                                    if (isFav) R.drawable.ic_star_filled else R.drawable.ic_star_outline,
                                ),
                                contentDescription = if (isFav) nextText(en, "取消收藏", "Unfavorite") else nextText(en, "收藏", "Favorite"),
                                tint = if (isFav) p.star else p.textHint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCefrSheet) {
        val bookLabel = nextBookLabel(state.bookId, en)
        val bookCounts = state.libraryCefrWordCounts
        val bookTotal = bookCounts.values.sum()
        val bookSelected = if (state.libraryCefrLevels.isEmpty()) bookTotal else state.libraryCefrLevels.sumOf { bookCounts[it] ?: 0 }
        NextCefrFilterSheet(
            selectedLevels = state.libraryCefrLevels,
            levelCounts = bookCounts,
            onDismiss = { showCefrSheet = false },
            onApply = { levels ->
                onLibraryCefrChange(levels)
                showCefrSheet = false
            },
            title = nextText(en, "词典 CEFR 等级筛选", "Library CEFR Filter"),
            subtitle = nextText(
                en,
                "$bookLabel 共 $bookTotal 词 · 当前已选 $bookSelected 词（支持多选）",
                "$bookSelected of $bookTotal words in $bookLabel (multi-select)",
            ),
            description = nextText(
                en,
                "仅筛选当前词典浏览列表，不影响练习与复习页的全局 CEFR 范围设置。",
                "Filters only this library view and does not change the global CEFR range for drills & reviews.",
            ),
            allOptionLabel = nextText(en, "全部等级", "All Levels"),
            confirmLabel = nextText(en, "应用筛选", "Apply Filter"),
        )
    }

    val activeWord = selectedWord
    val catalog = state.catalog
    if (activeWord != null && catalog != null) {
        NextWordDetailSheet(
            word = activeWord,
            catalog = catalog,
            lookupCatalogs = state.lookupCatalogs.ifEmpty { listOf(catalog) },
            progressMap = state.snapshot.progress,
            isFavorite = activeWord.id in state.snapshot.favorites,
            accent = accent,
            tts = tts,
            onToggleFavorite = { onToggleFavorite(activeWord.id) },
            onSetManualLevel = onSetManualLevel,
            onOpenWord = { next -> selectedWord = next },
            onDismiss = { selectedWord = null },
        )
    }
}

private fun highlightMatchedLetters(
    text: String,
    query: String,
    highlightColor: Color,
    highlightBg: Color,
): AnnotatedString {
    val q = query.trim()
    if (q.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        var start = 0
        while (start < text.length) {
            val idx = text.indexOf(q, startIndex = start, ignoreCase = true)
            if (idx < 0) {
                append(text.substring(start))
                break
            }
            if (idx > start) {
                append(text.substring(start, idx))
            }
            withStyle(
                SpanStyle(
                    color = highlightColor,
                    background = highlightBg,
                    fontWeight = FontWeight.Bold,
                ),
            ) {
                append(text.substring(idx, idx + q.length))
            }
            start = idx + q.length
        }
    }
}

@Composable
fun NextWordDetailSheet(
    word: NextWord,
    catalog: NextCatalog,
    progressMap: Map<String, NextProgress>,
    isFavorite: Boolean,
    accent: Accent,
    tts: TtsManager,
    onToggleFavorite: () -> Unit,
    onSetManualLevel: (String, Int) -> Unit,
    onOpenWord: (NextWord) -> Unit,
    onDismiss: () -> Unit,
    lookupCatalogs: List<NextCatalog> = listOf(catalog),
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val detailScrollState = rememberScrollState()
    LaunchedEffect(word.id) { detailScrollState.scrollTo(0) }
    val phonetic = if (accent == Accent.UK) word.phoneticUk.ifBlank { word.phoneticUs } else word.phoneticUs.ifBlank { word.phoneticUk }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = word.word,
        subtitle = buildString {
            if (phonetic.isNotBlank()) append("/$phonetic/  ")
            if (word.cefrLevel.isNotBlank()) append("${word.cefrLevel}  ")
            append(nextText(en, "${word.senses.size} 个义项", "${word.senses.size} sense${if (word.senses.size == 1) "" else "s"}"))
        },
        trailingHeader = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { tts.speakIgnoringToggle(word.word) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_volume_up),
                        contentDescription = nextText(en, "朗读", "Pronounce"),
                        tint = p.brand,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        painter = painterResource(
                            if (isFavorite) R.drawable.ic_star_filled else R.drawable.ic_star_outline,
                        ),
                        contentDescription = if (isFavorite) nextText(en, "取消收藏", "Unfavorite") else nextText(en, "收藏", "Favorite"),
                        tint = if (isFavorite) p.star else p.textHint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(detailScrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            word.senses.forEachIndexed { idx, sense ->
                val prog = progressMap[sense.id]
                val curLevel = prog?.level ?: -1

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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PillBadge(
                                text = "${idx + 1}. ${sense.partOfSpeech}",
                                containerColor = p.brandContainer,
                                contentColor = p.brand,
                            )
                            if (sense.isRare) {
                                PillBadge(nextText(en, "僻义", "Rare"), p.warmBg, p.warn)
                            }
                            if (prog?.mistakeActive == true) {
                                PillBadge(nextText(en, "错题", "Mistake"), p.wrongBg, p.wrong)
                            }
                        }

                        if (sense.hasEnglishDefinition) {
                            NextLinkedDefinition(
                                definition = sense.definitionEn.orEmpty(),
                                ownerWordId = word.id,
                                catalog = catalog,
                                lookupCatalogs = lookupCatalogs,
                                onOpenWord = onOpenWord,
                            )
                        }
                        if (sense.definitionZh.isNotBlank()) {
                            Text(
                                text = sense.definitionZh,
                                fontSize = 13.5.sp,
                                color = p.textSecondary,
                            )
                        }
                        if (sense.usageNote.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = p.surfaceVariant,
                            ) {
                                Text(
                                    text = sense.usageNote,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = p.textSecondary,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                        sense.examples.forEach { ex ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { tts.speakIgnoringToggle(ex.en) }
                                    .padding(vertical = 3.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = ex.en,
                                    fontSize = 13.sp,
                                    color = p.textPrimary,
                                )
                                if (ex.zh.isNotBlank()) {
                                    Text(
                                        text = ex.zh,
                                        fontSize = 12.sp,
                                        color = p.textHint,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = p.divider)

                        // 手动设置 0–7 级掌握度
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = nextText(en, "掌握等级（点击调级）", "Mastery Level (Tap to Set)"),
                                    fontSize = 11.5.sp,
                                    color = p.textHint,
                                )
                                Text(
                                    text = if (curLevel >= 0) {
                                        if (curLevel == NextScheduler.masteredLevel) {
                                            nextText(en, "L7 已掌握", "L7 Mastered")
                                        } else {
                                            nextText(en, "当前 L$curLevel", "Current L$curLevel")
                                        }
                                    } else {
                                        nextText(en, "未学习", "New")
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (curLevel == NextScheduler.masteredLevel) p.mint else p.brand,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                for (lv in 0..NextScheduler.masteredLevel) {
                                    val selected = curLevel == lv
                                    val bg by animateColorAsState(
                                        targetValue = when {
                                            selected && lv == NextScheduler.masteredLevel -> p.mint
                                            selected -> p.brand
                                            else -> p.surfaceVariant
                                        },
                                        label = "lvChipBg",
                                    )
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp),
                                        color = bg,
                                        onClick = { onSetManualLevel(sense.id, lv) },
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "$lv",
                                                fontSize = 12.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) Color.White else p.textSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (word.phrases.isNotEmpty()) {
                Text(
                    text = nextText(en, "常用词组 (${word.phrases.size})", "Common Phrases (${word.phrases.size})"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                )
                word.phrases.forEach { ph ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = p.surfaceContainer,
                        border = BorderStroke(1.dp, p.divider),
                    ) {
                        Column(
                            modifier = Modifier
                                .clickable { tts.speakIgnoringToggle(ph.en) }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = ph.en,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.brand,
                            )
                            if (ph.definitionEn.isNotBlank()) {
                                Text(ph.definitionEn, fontSize = 12.5.sp, color = p.textPrimary)
                            }
                            if (ph.definitionZh.isNotBlank()) {
                                Text(ph.definitionZh, fontSize = 12.sp, color = p.textSecondary)
                            }
                            if (ph.exampleEn.isNotBlank()) {
                                Text(ph.exampleEn, fontSize = 12.sp, color = p.textSecondary)
                                if (ph.exampleZh.isNotBlank()) {
                                    Text(ph.exampleZh, fontSize = 11.5.sp, color = p.textHint)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
