package com.worddrill.app.ui.next

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.domain.model.Accent
import com.worddrill.app.domain.next.NextDayCount
import com.worddrill.app.domain.next.NextScheduler
import com.worddrill.app.domain.next.NextSense
import com.worddrill.app.domain.next.NextWord
import com.worddrill.app.ui.components.AppConfirmSheet
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.PillBadge
import com.worddrill.app.ui.components.PillChoiceChip
import com.worddrill.app.ui.components.SubScreenTopBar
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import com.worddrill.app.util.TtsManager

private enum class NextLearnedScope(val zh: String, val en: String) {
    ALL("全部", "All"),
    LEARNING("学习中", "Learning"),
    MASTERED("已掌握", "Mastered"),
    MISTAKES("错题", "Mistakes");

    fun labelFor(english: Boolean): String = if (english) en else zh
}

@Composable
fun NextHeatmapGrid(
    days: List<NextDayCount>,
    emptyColor: Color,
    lowColor: Color,
    midColor: Color,
    highColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(98.dp),
    ) {
        if (days.isEmpty()) return@Canvas
        val rows = 7
        val cols = ((days.size + rows - 1) / rows).coerceAtLeast(1)
        val cellGap = 3.dp.toPx()
        val cellSize = minOf(
            (size.width - cellGap * (cols - 1)) / cols,
            (size.height - cellGap * (rows - 1)) / rows,
        ).coerceAtLeast(4f)
        val gridWidth = cols * cellSize + (cols - 1) * cellGap
        val startX = ((size.width - gridWidth) / 2f).coerceAtLeast(0f)
        days.forEachIndexed { idx, stat ->
            val col = idx / rows
            val row = idx % rows
            val x = startX + col * (cellSize + cellGap)
            val y = row * (cellSize + cellGap)
            val color = when {
                stat.total <= 0 -> emptyColor
                stat.total < 10 -> lowColor
                stat.total < 30 -> midColor
                else -> highColor
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(cellSize, cellSize),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            )
        }
    }
}

@Composable
fun NextHeatmapLegend(
    emptyColor: Color,
    lowColor: Color,
    midColor: Color,
    highColor: Color,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = nextText(en, "少", "Less"),
            fontSize = 10.5.sp,
            color = p.textHint,
            maxLines = 1,
            softWrap = false,
        )
        listOf(emptyColor, lowColor, midColor, highColor).forEach { c ->
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c),
            )
        }
        Text(
            text = nextText(en, "多", "More"),
            fontSize = 10.5.sp,
            color = p.textHint,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun NextMistakesScreen(
    state: NextUiState,
    keepMistakesPermanently: Boolean,
    accent: Accent,
    tts: TtsManager,
    onBack: () -> Unit,
    onRetryAll: () -> Unit,
    onRetryMistake: (String) -> Unit,
    onRemoveMistake: (NextSense) -> Unit,
    onClearAll: (List<String>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetManualLevel: (String, Int) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val catalog = state.catalog
    var selectedWord by remember { mutableStateOf<NextWord?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WordDrillDimens.ScreenPadding),
    ) {
        SubScreenTopBar(
            title = nextText(en, "错题本 (${state.mistakeSenses.size})", "Mistakes (${state.mistakeSenses.size})"),
            subtitle = if (keepMistakesPermanently) {
                nextText(en, "永久保留 · 需手动移出或清空", "Permanent retention · remove manually")
            } else {
                nextText(en, "连续答对 2 次自动移出", "Cleared after 2 correct answers in a row")
            },
            onBack = onBack,
            trailing = if (state.mistakeSenses.isNotEmpty()) {
                {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onRetryAll) {
                            Text(
                                text = nextText(en, "重练", "Retry"),
                                color = p.brand,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        TextButton(onClick = { showClearConfirm = true }) {
                            Text(
                                text = nextText(en, "清空", "Clear"),
                                color = p.wrong,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            } else null,
        )

        if (state.mistakeSenses.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check_circle),
                            contentDescription = null,
                            tint = p.mint,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = nextText(en, "暂无待攻克错题", "No Mistakes Yet"),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary,
                        )
                        Text(
                            text = if (keepMistakesPermanently) {
                                nextText(
                                    en,
                                    "答错后会自动收录，当前已开启错题永久保留，答对不自动移出。",
                                    "Missed senses are saved automatically and won't be auto-removed while permanent retention is on.",
                                )
                            } else {
                                nextText(
                                    en,
                                    "客观题答错后会自动收录，连续答对 2 次自动移出。",
                                    "Missed quiz senses are saved automatically and cleared after 2 correct answers in a row.",
                                )
                            },
                            fontSize = 12.5.sp,
                            color = p.textSecondary,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.mistakeSenses, key = { it.id }) { sense ->
                    val progress = state.snapshot.progress[sense.id]
                    val word = catalog?.wordsById?.get(sense.wordId)
                    GlassCard(onClick = { if (word != null) selectedWord = word else onRetryMistake(sense.id) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = sense.word,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Text(
                                        text = sense.partOfSpeech,
                                        fontSize = 11.sp,
                                        color = p.textHint,
                                    )
                                    if (sense.isRare) {
                                        PillBadge(nextText(en, "僻义", "Rare"), p.warmBg, p.warn)
                                    }
                                }
                                Text(
                                    text = sense.definitionEn ?: sense.definitionZh,
                                    fontSize = 12.5.sp,
                                    color = p.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (keepMistakesPermanently) {
                                        nextText(
                                            en,
                                            "等级 L${progress?.level ?: 0} · 连对 ${progress?.streak ?: 0} · 永久保留",
                                            "L${progress?.level ?: 0} · Streak ${progress?.streak ?: 0} · Permanent",
                                        )
                                    } else {
                                        nextText(
                                            en,
                                            "等级 L${progress?.level ?: 0} · 连对 ${progress?.streak ?: 0}/2",
                                            "L${progress?.level ?: 0} · Streak ${progress?.streak ?: 0}/2",
                                        )
                                    },
                                    fontSize = 11.sp,
                                    color = p.textHint,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                PillBadge(
                                    text = nextText(en, "重练", "Retry"),
                                    containerColor = p.wrongBg,
                                    contentColor = p.wrong,
                                    modifier = Modifier.clickable { onRetryMistake(sense.id) },
                                )
                                IconButton(
                                    onClick = { onRemoveMistake(sense) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = nextText(en, "移出错题本", "Remove from mistakes"),
                                        tint = p.textHint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AppConfirmSheet(
            title = nextText(en, "清空错题本？", "Clear Mistakes?"),
            message = nextText(
                en,
                "将移出当前词书的 ${state.mistakeSenses.size} 条错题记录，学习等级与复习进度不会被删除。",
                "Remove ${state.mistakeSenses.size} mistake item(s) from this book. Mastery levels & schedules will stay intact.",
            ),
            confirmLabel = nextText(en, "确认清空", "Clear All"),
            destructive = true,
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                val ids = state.mistakeSenses.map { it.id }
                showClearConfirm = false
                onClearAll(ids)
            },
        )
    }

    val activeWord = selectedWord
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
            onOpenWord = { selectedWord = it },
            onDismiss = { selectedWord = null },
        )
    }
}

@Composable
fun NextLearnedScreen(
    state: NextUiState,
    accent: Accent,
    tts: TtsManager,
    onBack: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetManualLevel: (String, Int) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val catalog = state.catalog
    val totalSenses = catalog?.senses?.size ?: 0
    var scopeFilter by remember { mutableStateOf(NextLearnedScope.ALL) }
    var selectedWord by remember { mutableStateOf<NextWord?>(null) }

    val visibleSenses = remember(state.learnedSenses, state.snapshot.progress, scopeFilter) {
        when (scopeFilter) {
            NextLearnedScope.ALL -> state.learnedSenses
            NextLearnedScope.LEARNING -> state.learnedSenses.filter {
                val lv = state.snapshot.progress[it.id]?.level ?: 0
                lv < NextScheduler.masteredLevel
            }
            NextLearnedScope.MASTERED -> state.learnedSenses.filter {
                (state.snapshot.progress[it.id]?.level ?: 0) >= NextScheduler.masteredLevel
            }
            NextLearnedScope.MISTAKES -> state.learnedSenses.filter {
                state.snapshot.progress[it.id]?.mistakeActive == true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WordDrillDimens.ScreenPadding),
    ) {
        SubScreenTopBar(
            title = nextText(en, "已学过 (${state.learnedSenses.size})", "Learned (${state.learnedSenses.size})"),
            subtitle = nextText(
                en,
                "已学 ${state.learnedSenses.size}/$totalSenses · 已掌握 ${state.masteredSenseCount} · 学习中 ${state.learningSenseCount}",
                "${state.learnedSenses.size}/$totalSenses · ${state.masteredSenseCount} mastered · ${state.learningSenseCount} learning",
            ),
            onBack = onBack,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NextLearnedScope.entries.forEach { sc ->
                PillChoiceChip(
                    selected = scopeFilter == sc,
                    label = sc.labelFor(en),
                    onClick = { scopeFilter = sc },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (visibleSenses.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = nextText(en, "暂无匹配义项", "No matching senses"),
                    color = p.textSecondary,
                    fontSize = 14.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(visibleSenses, key = { it.id }) { sense ->
                    val prog = state.snapshot.progress[sense.id]
                    val level = (prog?.level ?: 0).coerceIn(0, NextScheduler.masteredLevel)
                    val isMastered = level == NextScheduler.masteredLevel
                    val word = catalog?.wordsById?.get(sense.wordId)
                    GlassCard(onClick = { if (word != null) selectedWord = word }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = sense.word,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (sense.partOfSpeech.isNotBlank()) {
                                        Text(
                                            text = sense.partOfSpeech,
                                            fontSize = 11.sp,
                                            color = p.textHint,
                                        )
                                    }
                                    if (sense.isRare) {
                                        PillBadge(nextText(en, "僻义", "Rare"), p.warmBg, p.warn)
                                    }
                                    if (prog?.mistakeActive == true) {
                                        PillBadge(nextText(en, "错题", "Mistake"), p.wrongBg, p.wrong)
                                    }
                                }
                                Text(
                                    text = sense.definitionEn ?: sense.definitionZh,
                                    fontSize = 12.5.sp,
                                    color = p.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isMastered) {
                                    Text(
                                        text = nextText(en, "已掌握 · 无需复习排期", "Mastered · no review scheduled"),
                                        fontSize = 11.sp,
                                        color = p.mint,
                                    )
                                } else {
                                    prog?.dueDay?.let { due ->
                                        Text(
                                            text = nextText(en, "下次复习：$due", "Due: $due"),
                                            fontSize = 11.sp,
                                            color = p.textHint,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            PillBadge(
                                text = if (isMastered) nextText(en, "L7 已掌握", "L7") else "L$level",
                                containerColor = if (isMastered) p.mintContainer else p.brandContainer,
                                contentColor = if (isMastered) p.mint else p.brand,
                            )
                        }
                    }
                }
            }
        }
    }

    val activeWord = selectedWord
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
            onOpenWord = { selectedWord = it },
            onDismiss = { selectedWord = null },
        )
    }
}

@Composable
fun NextStarredScreen(
    state: NextUiState,
    accent: Accent,
    tts: TtsManager,
    onBack: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetManualLevel: (String, Int) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val catalog = state.catalog
    var selectedWord by remember { mutableStateOf<NextWord?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WordDrillDimens.ScreenPadding),
    ) {
        SubScreenTopBar(
            title = nextText(en, "星标词汇 (${state.starredWords.size})", "Starred (${state.starredWords.size})"),
            subtitle = nextText(en, "重点收藏的单词，点击查看释义或取消星标", "Your bookmarked words in this book"),
            onBack = onBack,
        )

        if (state.starredWords.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_star_outline),
                            contentDescription = null,
                            tint = p.star,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = nextText(en, "暂无星标词汇", "No Starred Words Yet"),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary,
                        )
                        Text(
                            text = nextText(
                                en,
                                "在练习或词库中点击星标即可收藏到此处。",
                                "Tap the star icon in drills or the library to bookmark words here.",
                            ),
                            fontSize = 12.5.sp,
                            color = p.textSecondary,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.starredWords, key = { it.id }) { word ->
                    val senseCount = word.senses.size
                    val masteredCount = word.senses.count { state.snapshot.progress[it.id]?.level == NextScheduler.masteredLevel }
                    val startedCount = word.senses.count { state.snapshot.progress[it.id] != null }
                    val maxLevel = word.senses.maxOfOrNull { state.snapshot.progress[it.id]?.level ?: -1 } ?: -1
                    val hasRare = word.senses.any { it.isRare }
                    val firstSense = word.senses.firstOrNull()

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
                                        text = word.word,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (word.cefrLevel.isNotBlank()) {
                                        Text(
                                            text = word.cefrLevel,
                                            fontSize = 10.5.sp,
                                            color = p.brand,
                                            fontWeight = FontWeight.SemiBold,
                                        )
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
                                    painter = painterResource(R.drawable.ic_star_filled),
                                    contentDescription = nextText(en, "取消收藏", "Unfavorite"),
                                    tint = p.star,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val activeWord = selectedWord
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
            onOpenWord = { selectedWord = it },
            onDismiss = { selectedWord = null },
        )
    }
}
