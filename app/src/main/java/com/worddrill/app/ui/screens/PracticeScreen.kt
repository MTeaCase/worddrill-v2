package com.worddrill.app.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.data.prefs.SettingsSnapshot
import com.worddrill.app.di.AppContainer
import com.worddrill.app.domain.model.Book
import com.worddrill.app.domain.model.CollocationCategory
import com.worddrill.app.domain.model.PhraseFilterCounts
import com.worddrill.app.domain.model.PhraseScope
import com.worddrill.app.domain.model.PhraseStatusFilter
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.model.PracticeModeGroup
import com.worddrill.app.domain.model.PracticeOrder
import com.worddrill.app.domain.next.AppMode
import com.worddrill.app.domain.quiz.SpecialPracticeLoader
import com.worddrill.app.domain.scheduler.ReviewScheduler
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.components.FeaturedModesSheet
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.HeroGradientCard
import com.worddrill.app.ui.components.PillBadge
import com.worddrill.app.ui.components.PillChoiceChip
import com.worddrill.app.ui.components.TopModeBadge
import com.worddrill.app.ui.components.pressScale
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import kotlinx.coroutines.withContext
import kotlin.math.ceil

@DrawableRes
private fun modeIconRes(mode: PracticeMode): Int = when (mode) {
    PracticeMode.FLASHCARD -> R.drawable.ic_flashcard
    PracticeMode.CONFUSABLE -> R.drawable.ic_compare
    PracticeMode.PHRASE_DISTINCTION -> R.drawable.ic_book
    PracticeMode.COLLOCATION -> R.drawable.ic_check_badge
    PracticeMode.PHRASE_FLASHCARD -> R.drawable.ic_speed
    PracticeMode.RARE_MEANING -> R.drawable.ic_grade
    PracticeMode.EN_ZH -> R.drawable.ic_translate
    PracticeMode.ZH_EN -> R.drawable.ic_shuffle
    PracticeMode.ZH_EN_SPELL -> R.drawable.ic_description
    PracticeMode.LISTEN_SPELL -> R.drawable.ic_graphic_eq
    PracticeMode.LISTEN_ZH -> R.drawable.ic_volume_up
    PracticeMode.EX_SPELL -> R.drawable.ic_sparkle
    PracticeMode.FORM -> R.drawable.ic_tune
    PracticeMode.MIXED -> R.drawable.ic_menu
}

@Composable
fun PracticeScreen(
    container: AppContainer,
    state: MainUiState,
    settings: SettingsSnapshot,
    onSelectBook: (Book) -> Unit,
    onSelectMode: (PracticeMode) -> Unit,
    onPracticeOrderChange: (PracticeOrder) -> Unit,
    onSaveFeaturedModes: (List<PracticeMode>) -> Unit,
    onStartDailyPack: () -> Unit,
    onSwitchToNext: () -> Unit = {},
    onStartPractice: (
        count: Int,
        startOrd: Int,
        endOrd: Int,
        allowRepeat: Boolean,
        order: PracticeOrder,
        startLetter: Char?,
        collocationCategory: CollocationCategory,
        phraseScope: PhraseScope,
        phraseStatusFilter: PhraseStatusFilter,
    ) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    var ringStarted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { ringStarted = true }
    val rawProgress = (state.summary.todayAnswered.toFloat() / state.summary.dailyGoal.coerceAtLeast(1))
        .coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = if (ringStarted) rawProgress else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "dailyGoalRing",
    )
    val animatedToday by animateIntAsState(
        targetValue = if (ringStarted) state.summary.todayAnswered else 0,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "dailyGoalNum",
    )
    val animatedMastered by animateIntAsState(
        targetValue = if (ringStarted) state.mastery.mastered else 0,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "masteredNum",
    )
    val maxOrd = (state.selectedBook?.wordCount ?: 100).coerceAtLeast(1)
    var countText by remember { mutableStateOf("20") }
    var showRangeDrawer by remember { mutableStateOf(false) }
    var startText by remember { mutableStateOf("") }
    var endText by remember { mutableStateOf("") }
    var allowRepeat by remember { mutableStateOf(false) }
    var selectedLetter by remember { mutableStateOf<Char?>(null) }
    var letterStats by remember { mutableStateOf<Map<Char, Pair<Int, Int>>>(emptyMap()) }
    var showFeaturedEditor by remember { mutableStateOf(false) }
    var collocationCategory by remember { mutableStateOf(CollocationCategory.ALL) }
    var phraseScope by remember { mutableStateOf(PhraseScope.ALL) }
    var phraseStatusFilter by remember { mutableStateOf(PhraseStatusFilter.ALL) }
    var phraseCounts by remember { mutableStateOf(PhraseFilterCounts(0, 0, 0)) }
    var phraseCountsLoading by remember { mutableStateOf(false) }

    LaunchedEffect(state.selectedBook?.id, allowRepeat, settings.practiceOrder) {
        val bid = state.selectedBook?.id ?: return@LaunchedEffect
        if (settings.practiceOrder == PracticeOrder.ALPHABET) {
            letterStats = container.wordBookRepository.letterCounts(bid, allowRepeat)
        }
    }

    LaunchedEffect(
        state.selectedMode,
        collocationCategory,
        phraseScope,
        settings.keepMistakesPermanently,
        state.summary.todayAnswered,
        showRangeDrawer,
    ) {
        if (!state.selectedMode.isPhraseMode) {
            phraseCountsLoading = false
            return@LaunchedEffect
        }
        phraseCountsLoading = true
        val effectiveScope = when (state.selectedMode) {
            PracticeMode.COLLOCATION -> PhraseScope.COLLOCATION
            PracticeMode.PHRASE_DISTINCTION -> PhraseScope.PHRASE_GROUP
            else -> phraseScope
        }
        val effectiveCategory = when {
            state.selectedMode == PracticeMode.PHRASE_DISTINCTION -> CollocationCategory.ALL
            effectiveScope == PhraseScope.PHRASE_GROUP -> CollocationCategory.ALL
            else -> collocationCategory
        }
        phraseCounts = withContext(container.dispatchers.io) {
            val cols = SpecialPracticeLoader.loadCollocations(container.appContext)
            val groups = SpecialPracticeLoader.loadPhraseGroups(container.appContext)
            val progress = container.phraseProgressRepository.allProgress()
            SpecialPracticeLoader.computePhraseFilterCounts(
                collocations = cols,
                groups = groups,
                scope = effectiveScope,
                category = effectiveCategory,
                progressMap = progress,
                keepMistakesPermanently = settings.keepMistakesPermanently,
            )
        }
        phraseCountsLoading = false
    }

    val daysLeft = remember(settings.examDate) {
        if (settings.examDate <= 0L) 0 else {
            val diff = settings.examDate - System.currentTimeMillis()
            if (diff <= 0L) 0 else ceil(diff.toDouble() / ReviewScheduler.DAY_MS).toInt()
        }
    }

    val featuredModes = settings.featuredModes
    var selectedGroup by remember {
        mutableStateOf(
            if (state.selectedMode in featuredModes) PracticeModeGroup.FEATURED
            else PracticeModeGroup.ALL,
        )
    }
    val packCtaInteraction = remember { MutableInteractionSource() }
    val startBtnInteraction = remember { MutableInteractionSource() }
    val isBuiltin = state.selectedBook?.builtin != false

    LaunchedEffect(isBuiltin, settings.ttsEnabled, state.selectedMode) {
        val invalid = (!isBuiltin && (state.selectedMode == PracticeMode.EX_SPELL || state.selectedMode == PracticeMode.FORM)) ||
            (!settings.ttsEnabled && state.selectedMode.needsTts)
        if (invalid) {
            onSelectMode(PracticeMode.EN_ZH)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = WordDrillDimens.ScreenPadding,
                end = WordDrillDimens.ScreenPadding,
                top = 8.dp,
                bottom = 20.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 顶部标题行（紧凑布局，减少首屏占位）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "单词练习",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    letterSpacing = (-0.4).sp,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(p.brand),
                    )
                    Text(
                        text = state.selectedBook?.name ?: "核心词库",
                        fontSize = 12.5.sp,
                        color = p.textSecondary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillBadge(
                    text = "连续 ${state.summary.streak} 天",
                    containerColor = p.warmBg,
                    contentColor = p.accent,
                    iconRes = R.drawable.ic_ach_streak7,
                )
                TopModeBadge(
                    currentMode = AppMode.STANDARD,
                    onToggle = onSwitchToNext,
                )
            }
        }

        if (daysLeft > 0) {
            val remaining = (state.mastery.total - state.mastery.mastered).coerceAtLeast(0)
            val perDay = ceil(remaining.toDouble() / daysLeft).toInt().coerceAtLeast(1)
            GlassCard(
                cornerRadius = 16.dp,
                containerColor = p.glassCard,
                borderColor = p.glassStroke,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_event),
                        contentDescription = null,
                        tint = p.brand,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${settings.examName.ifBlank { "考试倒计时" }} · 还剩 $daysLeft 天 · 建议每日 $perDay 词",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 紧凑型 Hero 卡片：保留完整数据与环形进度，高度压缩 ~35%
        HeroGradientCard(contentPadding = 15.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = "今日学习包",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.heroText,
                    )
                    if (state.dailyPack.isEmpty) {
                        Text(
                            text = "今天没有新词，也没有到期复习",
                            fontSize = 12.sp,
                            color = p.heroSub,
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompactHeroTag("待复习 ${state.dailyPack.due.size}", p.heroText)
                            CompactHeroTag("错题 ${state.dailyPack.mistakes.size}", p.heroText)
                            CompactHeroTag("新词 ${state.dailyPack.fresh.size}", p.heroText)
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier.size(56.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val trackColor = Color.White.copy(alpha = 0.24f)
                    val ringColor = p.heroText
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 5.dp.toPx()
                        drawCircle(
                            color = trackColor,
                            style = Stroke(width = strokeWidth),
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = animatedProgress * 360f,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )
                    }
                    Text(
                        text = "$animatedToday/${state.summary.dailyGoal}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.heroText,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.16f), thickness = 1.dp)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF5BD08E)),
                    )
                    Text(
                        text = "已掌握 $animatedMastered / ${state.mastery.total}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = p.heroSub,
                    )
                }
                Surface(
                    onClick = onStartDailyPack,
                    enabled = !state.dailyPack.isEmpty,
                    interactionSource = packCtaInteraction,
                    modifier = Modifier.pressScale(packCtaInteraction, 0.96f),
                    shape = RoundedCornerShape(50),
                    color = if (state.dailyPack.isEmpty) Color.White.copy(alpha = 0.35f) else Color.White,
                ) {
                    Text(
                        text = if (state.dailyPack.isEmpty) "今日已完成" else "开始学习包 (${state.dailyPack.total})",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.dailyPack.isEmpty) p.heroText else p.heroBg,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        if (state.books.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 1.dp),
            ) {
                items(state.books, key = { it.id }) { book ->
                    val selected = book.id == state.selectedBook?.id
                    PillChoiceChip(
                        selected = selected,
                        label = "${book.name} · ${book.wordCount}",
                        onClick = { onSelectBook(book) },
                    )
                }
            }
        }

        // 快速开练控制条 + 题量筛选：置于顶部学习包与词库下方，单手免滑直达“开始练习”
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            val presets = listOf(10, 20, 30, 50)
            val currentCount = countText.toIntOrNull()
            val effectiveCount = (currentCount ?: 20).coerceIn(1, 200)
            val isPhraseMode = state.selectedMode.isPhraseMode
            val unitLabel = if (isPhraseMode) "项" else "词"
            val hasPhraseFilter = when (state.selectedMode) {
                PracticeMode.COLLOCATION ->
                    collocationCategory != CollocationCategory.ALL || phraseStatusFilter != PhraseStatusFilter.ALL
                PracticeMode.PHRASE_FLASHCARD ->
                    phraseScope != PhraseScope.ALL ||
                        (phraseScope != PhraseScope.PHRASE_GROUP && collocationCategory != CollocationCategory.ALL) ||
                        phraseStatusFilter != PhraseStatusFilter.ALL
                PracticeMode.PHRASE_DISTINCTION -> phraseStatusFilter != PhraseStatusFilter.ALL
                else -> false
            }
            val hasRange = if (isPhraseMode) {
                hasPhraseFilter
            } else {
                startText.isNotEmpty() || endText.isNotEmpty() || allowRepeat ||
                    settings.practiceOrder != PracticeOrder.SHUFFLE ||
                    (settings.practiceOrder == PracticeOrder.ALPHABET && selectedLetter != null)
            }
            val hasCustomFilter = currentCount !in presets || hasRange

            GlassCard(cornerRadius = 20.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                        .animateContentSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AnimatedContent(
                                targetState = state.selectedMode.label,
                                transitionSpec = {
                                    (fadeIn(tween(170)) + slideInVertically(tween(180)) { it / 3 })
                                        .togetherWith(fadeOut(tween(110)))
                                },
                                label = "selectedModeLabelRoll",
                            ) { label ->
                                Text(
                                    text = label,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            PillBadge(
                                text = "${effectiveCount}$unitLabel",
                                containerColor = p.brandSoft,
                                contentColor = p.brand,
                            )
                        }
                        Text(
                            text = buildString {
                                append(state.selectedMode.shortHint)
                                if (isPhraseMode) {
                                    if (state.selectedMode == PracticeMode.PHRASE_FLASHCARD && phraseScope != PhraseScope.ALL) {
                                        append(" · ${phraseScope.label}")
                                    }
                                    if (
                                        (state.selectedMode == PracticeMode.COLLOCATION ||
                                            (state.selectedMode == PracticeMode.PHRASE_FLASHCARD && phraseScope != PhraseScope.PHRASE_GROUP)) &&
                                        collocationCategory != CollocationCategory.ALL
                                    ) {
                                        append(" · ${collocationCategory.label}")
                                    }
                                    if (phraseStatusFilter != PhraseStatusFilter.ALL) {
                                        append(" · ${phraseStatusFilter.label}")
                                    }
                                    val availableCount = when (phraseStatusFilter) {
                                        PhraseStatusFilter.ALL -> phraseCounts.total
                                        PhraseStatusFilter.MISTAKES -> phraseCounts.mistakes
                                        PhraseStatusFilter.STARRED -> phraseCounts.starred
                                    }
                                    if (!phraseCountsLoading && phraseCounts.total > 0) {
                                        append(" · 可用 $availableCount 项")
                                    }
                                } else {
                                    if (settings.practiceOrder == PracticeOrder.ALPHABET) {
                                        append(" · ")
                                        append(if (selectedLetter != null) "字母 $selectedLetter" else "A→Z")
                                    } else if (settings.practiceOrder == PracticeOrder.BOOK) {
                                        append(" · 词库序")
                                    }
                                    if (startText.isNotEmpty() || endText.isNotEmpty()) {
                                        append(" · ")
                                        append(startText.ifBlank { "1" })
                                        append("-")
                                        append(endText.ifBlank { "$maxOrd" })
                                    }
                                    if (allowRepeat) append(" · 可重复")
                                }
                            },
                            fontSize = 11.5.sp,
                            color = p.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            val count = (countText.toIntOrNull() ?: 20).coerceIn(1, 200)
                            val s = (startText.toIntOrNull() ?: 1).coerceIn(1, maxOrd)
                            val e = (endText.toIntOrNull() ?: maxOrd).coerceIn(s, maxOrd)
                            val letter = if (settings.practiceOrder == PracticeOrder.ALPHABET) selectedLetter else null
                            onStartPractice(
                                count,
                                s,
                                e,
                                allowRepeat,
                                settings.practiceOrder,
                                letter,
                                collocationCategory,
                                phraseScope,
                                phraseStatusFilter,
                            )
                        },
                        interactionSource = startBtnInteraction,
                        modifier = Modifier
                            .height(42.dp)
                            .pressScale(startBtnInteraction, 0.96f),
                        shape = RoundedCornerShape(21.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.brand, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    ) {
                        Text(
                            text = "开始练习",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                presets.forEach { preset ->
                    val selected = currentCount == preset
                    CompactCountChip(
                        selected = selected,
                        label = "${preset}$unitLabel",
                        onClick = { countText = preset.toString() },
                        modifier = Modifier.weight(1f),
                    )
                }
                CompactCountChip(
                    selected = showRangeDrawer || hasCustomFilter,
                    label = when {
                        showRangeDrawer -> "收起"
                        isPhraseMode -> "筛选"
                        else -> "范围"
                    },
                    onClick = { showRangeDrawer = !showRangeDrawer },
                    modifier = Modifier.weight(1f),
                )
            }

            AnimatedVisibility(
                visible = showRangeDrawer,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
            ) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = countText,
                            onValueChange = { countText = it.filter(Char::isDigit).take(3) },
                            label = { Text("自定义每次题量 (1–200)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = p.surface,
                                unfocusedContainerColor = p.surfaceVariant.copy(alpha = 0.55f),
                                focusedBorderColor = p.brand,
                                unfocusedBorderColor = p.divider,
                            ),
                        )

                        if (isPhraseMode) {
                            if (state.selectedMode == PracticeMode.PHRASE_FLASHCARD) {
                                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text(
                                        text = "快刷范围",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = p.textSecondary,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        PhraseScope.entries.forEach { scopeItem ->
                                            PillChoiceChip(
                                                selected = phraseScope == scopeItem,
                                                label = scopeItem.label,
                                                onClick = {
                                                    phraseScope = scopeItem
                                                    if (scopeItem == PhraseScope.PHRASE_GROUP) {
                                                        collocationCategory = CollocationCategory.ALL
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            if (
                                state.selectedMode == PracticeMode.COLLOCATION ||
                                (state.selectedMode == PracticeMode.PHRASE_FLASHCARD && phraseScope != PhraseScope.PHRASE_GROUP)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text(
                                        text = "搭配分类",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = p.textSecondary,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        CollocationCategory.entries.forEach { cat ->
                                            val catCount = phraseCounts.byCategory[cat]
                                            val chipLabel = if (catCount != null && catCount > 0) {
                                                "${cat.label} ($catCount)"
                                            } else {
                                                cat.label
                                            }
                                            PillChoiceChip(
                                                selected = collocationCategory == cat,
                                                label = chipLabel,
                                                onClick = { collocationCategory = cat },
                                            )
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(
                                    text = "状态筛选",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = p.textSecondary,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    PhraseStatusFilter.entries.forEach { status ->
                                        val cnt = when (status) {
                                            PhraseStatusFilter.ALL -> phraseCounts.total
                                            PhraseStatusFilter.MISTAKES -> phraseCounts.mistakes
                                            PhraseStatusFilter.STARRED -> phraseCounts.starred
                                        }
                                        PillChoiceChip(
                                            selected = phraseStatusFilter == status,
                                            label = "${status.label} ($cnt)",
                                            onClick = { phraseStatusFilter = status },
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "词组与固定搭配独立记录进度与星标，计入每日打卡，不影响单词掌握度",
                                fontSize = 11.5.sp,
                                color = p.textSecondary,
                            )
                        } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = startText,
                                onValueChange = { startText = it.filter(Char::isDigit).take(5) },
                                label = { Text("起始 (1)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = p.surface,
                                    unfocusedContainerColor = p.surfaceVariant.copy(alpha = 0.55f),
                                    focusedBorderColor = p.brand,
                                    unfocusedBorderColor = p.divider,
                                ),
                            )
                            Text("—", color = p.textHint, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = endText,
                                onValueChange = { endText = it.filter(Char::isDigit).take(5) },
                                label = { Text("结束 ($maxOrd)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = p.surface,
                                    unfocusedContainerColor = p.surfaceVariant.copy(alpha = 0.55f),
                                    focusedBorderColor = p.brand,
                                    unfocusedBorderColor = p.divider,
                                ),
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(
                                text = "出题顺序",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.textSecondary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                PracticeOrder.entries.forEach { orderItem ->
                                    PillChoiceChip(
                                        selected = settings.practiceOrder == orderItem,
                                        label = orderItem.label,
                                        onClick = { onPracticeOrderChange(orderItem) },
                                    )
                                }
                            }
                            if (
                                settings.practiceOrder != PracticeOrder.SHUFFLE &&
                                state.selectedMode == PracticeMode.RARE_MEANING
                            ) {
                                Text(
                                    text = "提示：熟词僻义使用独立题库，暂不按词序/字母序抽取",
                                    fontSize = 11.sp,
                                    color = p.accent,
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = settings.practiceOrder == PracticeOrder.ALPHABET,
                            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val selStats = selectedLetter?.let { letterStats[it] }
                                val letterHint = when {
                                    selectedLetter == null -> "全部字母按 A→Z 顺序连续抽取"
                                    selStats == null -> "字母 $selectedLetter 开头"
                                    selStats.first == 0 && !allowRepeat ->
                                        "字母 $selectedLetter 已刷完（0 / ${selStats.second}），可开启重复抽取"
                                    else -> "字母 $selectedLetter 开头 · 可用 ${selStats.first} / 共 ${selStats.second} 词"
                                }
                                Text(
                                    text = letterHint,
                                    fontSize = 11.5.sp,
                                    color = p.textSecondary,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    PillChoiceChip(
                                        selected = selectedLetter == null,
                                        label = "全部",
                                        onClick = { selectedLetter = null },
                                    )
                                    ('A'..'Z').forEach { ch ->
                                        val countPair = letterStats[ch]
                                        val empty = countPair != null && countPair.first == 0
                                        PillChoiceChip(
                                            selected = selectedLetter == ch,
                                            label = ch.toString(),
                                            onClick = { selectedLetter = if (selectedLetter == ch) null else ch },
                                            modifier = if (empty && selectedLetter != ch) {
                                                Modifier.alpha(0.45f)
                                            } else {
                                                Modifier
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "重复抽取练过的单词",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = p.textPrimary,
                                )
                                Text(
                                    text = "留空表示整本词库（1–$maxOrd）",
                                    fontSize = 11.5.sp,
                                    color = p.textSecondary,
                                )
                            }
                            Switch(checked = allowRepeat, onCheckedChange = { allowRepeat = it })
                        }
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "练习模式",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "当前 · ${state.selectedMode.label}",
                        fontSize = 12.sp,
                        color = p.textSecondary,
                    )
                    Surface(
                        onClick = { showFeaturedEditor = true },
                        shape = RoundedCornerShape(50),
                        color = p.brandSoft,
                        border = BorderStroke(1.dp, p.brand.copy(alpha = 0.25f)),
                    ) {
                        Text(
                            text = "编辑精选",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.brand,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                PracticeModeGroup.entries.forEach { group ->
                    val active = selectedGroup == group
                    val label = if (group == PracticeModeGroup.ALL) {
                        "${group.label}(${PracticeMode.entries.size})"
                    } else {
                        group.label
                    }
                    val pillBg by animateColorAsState(
                        targetValue = if (active) p.textPrimary else p.glassCard,
                        animationSpec = tween(180),
                        label = "groupBg",
                    )
                    val pillFg by animateColorAsState(
                        targetValue = if (active) p.surface else p.textSecondary,
                        animationSpec = tween(180),
                        label = "groupFg",
                    )
                    Surface(
                        onClick = { selectedGroup = group },
                        shape = RoundedCornerShape(50),
                        color = pillBg,
                        border = BorderStroke(1.dp, if (active) p.textPrimary else p.glassStroke),
                        shadowElevation = 0.dp,
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = pillFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = selectedGroup,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 16 })
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "modeGroupGrid",
            ) { targetGroup ->
                val modes = when (targetGroup) {
                    PracticeModeGroup.FEATURED -> featuredModes
                    PracticeModeGroup.PHRASE -> listOf(
                        PracticeMode.COLLOCATION,
                        PracticeMode.PHRASE_FLASHCARD,
                        PracticeMode.PHRASE_DISTINCTION,
                    )
                    PracticeModeGroup.CHOICE -> listOf(
                        PracticeMode.EN_ZH,
                        PracticeMode.ZH_EN,
                        PracticeMode.LISTEN_ZH,
                        PracticeMode.CONFUSABLE,
                        PracticeMode.RARE_MEANING,
                    )
                    PracticeModeGroup.SPELL -> listOf(
                        PracticeMode.ZH_EN_SPELL,
                        PracticeMode.LISTEN_SPELL,
                        PracticeMode.EX_SPELL,
                        PracticeMode.FORM,
                    )
                    PracticeModeGroup.ALL -> PracticeMode.entries
                }
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    modes.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            pair.forEach { mode ->
                                ModeGridCard(
                                    mode = mode,
                                    selected = mode == state.selectedMode,
                                    noTts = mode.needsTts && !settings.ttsEnabled,
                                    noRich = !isBuiltin && (mode == PracticeMode.EX_SPELL || mode == PracticeMode.FORM),
                                    onClick = { onSelectMode(mode) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showFeaturedEditor) {
        FeaturedModesSheet(
            current = featuredModes,
            onDismiss = { showFeaturedEditor = false },
            onSave = { next ->
                onSaveFeaturedModes(next)
                if (selectedGroup == PracticeModeGroup.FEATURED && state.selectedMode !in next) {
                    onSelectMode(next.first())
                }
            },
        )
    }
}

@Composable
private fun CompactHeroTag(text: String, textColor: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.16f),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun CompactCountChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    val bg by animateColorAsState(if (selected) p.brand else p.glassCard, tween(160), label = "cntBg")
    val fg by animateColorAsState(if (selected) Color.White else p.textPrimary, tween(160), label = "cntFg")
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, if (selected) p.brand else p.glassStroke),
        shadowElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier.padding(vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ModeGridCard(
    mode: PracticeMode,
    selected: Boolean,
    noTts: Boolean,
    noRich: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    val disabled = noTts || noRich
    val interaction = remember { MutableInteractionSource() }
    val cardBg by animateColorAsState(
        targetValue = if (selected) p.brandSoft else p.glassCard,
        animationSpec = tween(180),
        label = "modeCardBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) p.brand else p.glassStroke,
        animationSpec = tween(180),
        label = "modeBorder",
    )
    val iconBg by animateColorAsState(
        targetValue = when {
            disabled -> p.surfaceVariant
            selected -> p.brand
            else -> p.surfaceVariant
        },
        animationSpec = tween(180),
        label = "modeIconBg",
    )

    Surface(
        onClick = onClick,
        enabled = !disabled,
        interactionSource = interaction,
        modifier = modifier
            .heightIn(min = 104.dp)
            .pressScale(interaction, 0.965f),
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(modeIconRes(mode)),
                        contentDescription = null,
                        tint = when {
                            disabled -> p.textHint
                            selected -> Color.White
                            else -> p.brand
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }
                AnimatedVisibility(
                    visible = selected,
                    enter = scaleIn(
                        animationSpec = spring(
                            dampingRatio = 0.55f,
                            stiffness = 420f,
                        ),
                    ) + fadeIn(tween(150)),
                    exit = scaleOut(tween(120)) + fadeOut(tween(120)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle),
                        contentDescription = "已选中",
                        tint = p.brand,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = mode.label,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (disabled) p.textHint else p.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        noTts -> "需开启单词朗读"
                        noRich -> "自建词库暂不支持"
                        else -> mode.shortHint
                    },
                    fontSize = 11.sp,
                    color = p.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
