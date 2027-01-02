package com.worddrill.app.ui.next

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.data.repo.NextRepository
import com.worddrill.app.domain.model.Accent
import com.worddrill.app.domain.next.NextAttempt
import com.worddrill.app.domain.next.NextCard
import com.worddrill.app.domain.next.NextCatalog
import com.worddrill.app.domain.next.NextDays
import com.worddrill.app.domain.next.NextFlashMastery
import com.worddrill.app.domain.next.NextKind
import com.worddrill.app.domain.next.NextPracticeMode
import com.worddrill.app.domain.next.NextProgress
import com.worddrill.app.domain.next.NextWord
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.NextHeroGradientCard
import com.worddrill.app.ui.components.PillBadge
import com.worddrill.app.ui.components.SectionHeader
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import com.worddrill.app.util.TtsManager
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class NextUndoRecord(
    val cardIndex: Int,
    val records: List<Triple<String, String, NextProgress?>>,
    val kind: NextKind,
    val correct: Boolean,
)

private data class NextSessionRecord(
    val cardIndex: Int,
    val card: NextCard,
    val correct: Boolean,
    val choice: String?,
)

@Composable
fun NextSessionScreen(
    mode: NextPracticeMode,
    cards: List<NextCard>,
    catalog: NextCatalog,
    lookupCatalogs: List<NextCatalog> = listOf(catalog),
    flashMastery: NextFlashMastery,
    keepMistakesPermanently: Boolean = false,
    accent: Accent,
    favorites: Set<String>,
    progressMap: Map<String, NextProgress> = emptyMap(),
    tts: TtsManager,
    nextRepo: NextRepository,
    onToggleFavorite: (String) -> Unit,
    onSetManualLevel: (String, Int) -> Unit = { _, _ -> },
    onPlayAgain: () -> Unit,
    onRetryWrongCards: ((List<NextCard>) -> Unit)? = null,
    onBack: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val sessionId = remember(cards) { UUID.randomUUID().toString() }
    val sessionStartedAt = remember(cards) { System.currentTimeMillis() }

    var index by remember(cards) { mutableIntStateOf(0) }
    var sessionFinishedAt by remember(cards) { mutableStateOf<Long?>(null) }
    var flashCorrect by remember(cards) { mutableIntStateOf(0) }
    var flashTotal by remember(cards) { mutableIntStateOf(0) }
    var meaningCorrect by remember(cards) { mutableIntStateOf(0) }
    var meaningTotal by remember(cards) { mutableIntStateOf(0) }
    var selectedChoice by remember(cards, index) { mutableStateOf<String?>(null) }
    var flipped by remember(cards, index) { mutableStateOf(false) }
    var busy by remember(cards) { mutableStateOf(false) }
    var previewWord by remember { mutableStateOf<NextWord?>(null) }
    var liveProgress by remember(cards, progressMap) { mutableStateOf(progressMap) }
    val undoStack = remember(cards) { mutableStateListOf<NextUndoRecord>() }
    val sessionResults = remember(cards) { mutableStateListOf<NextSessionRecord>() }

    val title = when (mode) {
        NextPracticeMode.TODAY -> nextText(en, "今日练习 · Next", "Today's Drill")
        NextPracticeMode.DUE -> nextText(en, "到期复习 · Next", "Due Review")
        NextPracticeMode.SPECIAL_FLASH -> nextText(en, "英文闪卡 · Next", "Flashcards")
        NextPracticeMode.SPECIAL_MEANING -> nextText(en, "英文释义选择 · Next", "Meaning Choice")
        NextPracticeMode.SPECIAL_LISTEN_MEANING -> nextText(en, "听音选义 · Next", "Listen → Meaning")
        NextPracticeMode.SPECIAL_LISTEN_WORD -> nextText(en, "听义选词 · Next", "Listen → Word")
        NextPracticeMode.MISTAKES -> nextText(en, "错题重练 · Next", "Mistakes Drill")
    }

    if (cards.isEmpty()) {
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
                    Text(nextText(en, "当前没有可练习的义项", "No senses available to drill"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    Text(nextText(en, "可以切换其他词书，或在设置中调整 CEFR 范围或关闭「不再抽取已掌握义项」", "Try another book, widen CEFR range, or disable Skip Mastered Senses in Settings."), fontSize = 13.sp, color = p.textSecondary)
                    Button(
                        onClick = onBack,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.brand),
                    ) {
                        Text(nextText(en, "返回", "Back"), color = Color.White)
                    }
                }
            }
        }
        return
    }

    if (index >= cards.size) {
        LaunchedEffect(cards) {
            if (sessionFinishedAt == null) sessionFinishedAt = System.currentTimeMillis()
        }
        val elapsedMs = ((sessionFinishedAt ?: System.currentTimeMillis()) - sessionStartedAt).coerceAtLeast(0L)
        NextSessionResultView(
            title = title,
            catalog = catalog,
            total = cards.size,
            flashCorrect = flashCorrect,
            flashTotal = flashTotal,
            meaningCorrect = meaningCorrect,
            meaningTotal = meaningTotal,
            elapsedMs = elapsedMs,
            records = sessionResults.toList(),
            onOpenWord = { previewWord = it },
            onRetryWrongCards = onRetryWrongCards,
            onPlayAgain = onPlayAgain,
            onBack = onBack,
        )
        previewWord?.let { w ->
            NextWordDetailSheet(
                word = w,
                catalog = catalog,
                lookupCatalogs = lookupCatalogs,
                progressMap = liveProgress,
                isFavorite = w.id in favorites,
                accent = accent,
                tts = tts,
                onToggleFavorite = { onToggleFavorite(w.id) },
                onSetManualLevel = onSetManualLevel,
                onOpenWord = { previewWord = it },
                onDismiss = { previewWord = null },
            )
        }
        return
    }

    val card = cards[index]
    val isFav = card.word.id in favorites

    fun submitAnswer(correct: Boolean, choice: String?, advanceImmediately: Boolean) {
        if (busy) return
        val capturedIndex = index
        val capturedCard = card
        busy = true
        scope.launch {
            try {
                val attempt = NextAttempt(
                    id = capturedCard.attemptId,
                    sessionId = sessionId,
                    mode = mode,
                    senseId = capturedCard.sense.id,
                    kind = capturedCard.kind,
                    correct = correct,
                    day = NextDays.todayIso(),
                    timeMs = System.currentTimeMillis(),
                    choice = choice,
                )
                val (prev, updated) = nextRepo.recordAttempt(attempt, flashMastery, keepMistakesPermanently)
                liveProgress = liveProgress + (updated.senseId to updated)
                undoStack.add(
                    NextUndoRecord(
                        cardIndex = capturedIndex,
                        records = listOf(Triple(attempt.id, capturedCard.sense.id, prev)),
                        kind = capturedCard.kind,
                        correct = correct,
                    ),
                )
                sessionResults.removeAll { it.cardIndex == capturedIndex }
                sessionResults.add(
                    NextSessionRecord(
                        cardIndex = capturedIndex,
                        card = capturedCard,
                        correct = correct,
                        choice = choice,
                    ),
                )
                if (capturedCard.kind == NextKind.FLASH) {
                    flashTotal++
                    if (correct) flashCorrect++
                } else {
                    meaningTotal++
                    if (correct) meaningCorrect++
                }
                if (advanceImmediately) {
                    index = capturedIndex + 1
                }
            } catch (_: Exception) {
                selectedChoice = null
            } finally {
                busy = false
            }
        }
    }

    fun submitFlashcard(remembered: Boolean, selectedSenseIds: Set<String>) {
        if (busy) return
        val capturedIndex = index
        val capturedCard = card
        val targetSenseIds = if (remembered) {
            val ordered = capturedCard.word.senses.map { it.id }.filter { it in selectedSenseIds }
            ordered.ifEmpty { listOf(capturedCard.sense.id) }
        } else {
            listOf(capturedCard.sense.id)
        }
        busy = true
        scope.launch {
            try {
                val now = System.currentTimeMillis()
                val today = NextDays.todayIso()
                val attempts = targetSenseIds.mapIndexed { idx, sid ->
                    NextAttempt(
                        id = if (idx == 0 && sid == capturedCard.sense.id) capturedCard.attemptId else UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        mode = mode,
                        senseId = sid,
                        kind = NextKind.FLASH,
                        correct = remembered,
                        day = today,
                        timeMs = now + idx,
                        choice = null,
                    )
                }
                val results = nextRepo.recordAttempts(attempts, flashMastery, keepMistakesPermanently)
                if (results.isNotEmpty()) {
                    liveProgress = liveProgress + results.associate { (_, updated) -> updated.senseId to updated }
                }
                val undoTriples = attempts.zip(results).map { (att, pair) ->
                    Triple(att.id, att.senseId, pair.first)
                }
                undoStack.add(
                    NextUndoRecord(
                        cardIndex = capturedIndex,
                        records = undoTriples,
                        kind = NextKind.FLASH,
                        correct = remembered,
                    ),
                )
                sessionResults.removeAll { it.cardIndex == capturedIndex }
                sessionResults.add(
                    NextSessionRecord(
                        cardIndex = capturedIndex,
                        card = capturedCard,
                        correct = remembered,
                        choice = null,
                    ),
                )
                flashTotal++
                if (remembered) flashCorrect++
                index = capturedIndex + 1
            } catch (_: Exception) {
                // keep card on failure
            } finally {
                busy = false
            }
        }
    }

    fun undoLast() {
        if (busy || undoStack.isEmpty()) return
        busy = true
        scope.launch {
            try {
                val last = undoStack.last()
                nextRepo.undoAttempts(last.records)
                liveProgress = liveProgress.toMutableMap().apply {
                    last.records.forEach { (_, sid, prev) ->
                        if (prev == null) remove(sid) else put(sid, prev)
                    }
                }
                undoStack.removeAt(undoStack.lastIndex)
                sessionResults.removeAll { it.cardIndex == last.cardIndex }
                sessionFinishedAt = null
                if (last.kind == NextKind.FLASH) {
                    flashTotal = (flashTotal - 1).coerceAtLeast(0)
                    if (last.correct) flashCorrect = (flashCorrect - 1).coerceAtLeast(0)
                } else {
                    meaningTotal = (meaningTotal - 1).coerceAtLeast(0)
                    if (last.correct) meaningCorrect = (meaningCorrect - 1).coerceAtLeast(0)
                }
                index = last.cardIndex
                selectedChoice = null
                flipped = false
            } catch (_: Exception) {
                // keep stack intact on failure
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WordDrillDimens.ScreenPadding, vertical = 12.dp),
    ) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = p.glassCard,
                    border = BorderStroke(1.dp, p.glassStroke),
                    onClick = onBack,
                ) {
                    Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = nextText(en, "返回", "Back"),
                            tint = p.textPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (undoStack.isNotEmpty() && selectedChoice == null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = p.surfaceVariant,
                        onClick = ::undoLast,
                    ) {
                        Text(
                            text = nextText(en, "撤销", "Undo"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                PillBadge(
                    text = "${index + 1} / ${cards.size}",
                    containerColor = p.brandContainer,
                    contentColor = p.brand,
                )
                Surface(
                    shape = CircleShape,
                    color = p.glassCard,
                    border = BorderStroke(1.dp, p.glassStroke),
                    onClick = { onToggleFavorite(card.word.id) },
                ) {
                    Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(
                                if (isFav) R.drawable.ic_star_filled else R.drawable.ic_star_outline,
                            ),
                            contentDescription = "收藏",
                            tint = if (isFav) p.star else p.textHint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LinearProgressIndicator(
            progress = { (index + 1).toFloat() / cards.size.coerceAtLeast(1) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = p.brand,
            trackColor = p.divider,
        )

        Spacer(Modifier.height(14.dp))

        AnimatedContent(
            targetState = card.attemptId,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "nextCardTransition",
        ) { _ ->
            when {
                card.kind == NextKind.FLASH || card.question == null -> {
                    NextFlashcardBody(
                        card = card,
                        catalog = catalog,
                        lookupCatalogs = lookupCatalogs,
                        progressMap = liveProgress,
                        accent = accent,
                        flipped = flipped,
                        onToggleFlip = { flipped = !flipped },
                        onSpeak = { tts.speakIgnoringToggle(it) },
                        onOpenWord = { previewWord = it },
                        onJudge = { remembered, selectedSenseIds ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            submitFlashcard(remembered = remembered, selectedSenseIds = selectedSenseIds)
                        },
                    )
                }
                card.kind == NextKind.LISTEN_MEANING || card.kind == NextKind.LISTEN_WORD -> {
                    NextListeningChoiceBody(
                        card = card,
                        catalog = catalog,
                        lookupCatalogs = lookupCatalogs,
                        accent = accent,
                        selectedChoice = selectedChoice,
                        nextEnabled = !busy,
                        onSpeak = { text, rate -> tts.speakIgnoringToggle(text, rateMultiplier = rate) },
                        onOpenWord = { previewWord = it },
                        onSelectChoice = { choice ->
                            if (selectedChoice != null || busy) return@NextListeningChoiceBody
                            selectedChoice = choice
                            val isCorrect = choice == card.question.correct
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            submitAnswer(correct = isCorrect, choice = choice, advanceImmediately = false)
                        },
                        onNext = { if (!busy) index++ },
                    )
                }
                else -> {
                    NextMeaningChoiceBody(
                        card = card,
                        catalog = catalog,
                        selectedChoice = selectedChoice,
                        nextEnabled = !busy,
                        onSpeak = { tts.speakIgnoringToggle(it) },
                        onSelectChoice = { choice ->
                            if (selectedChoice != null || busy) return@NextMeaningChoiceBody
                            selectedChoice = choice
                            val isCorrect = choice == card.question.correct
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            submitAnswer(correct = isCorrect, choice = choice, advanceImmediately = false)
                        },
                        onNext = { if (!busy) index++ },
                    )
                }
            }
        }
    }

    previewWord?.let { w ->
        NextWordDetailSheet(
            word = w,
            catalog = catalog,
            lookupCatalogs = lookupCatalogs,
            progressMap = liveProgress,
            isFavorite = w.id in favorites,
            accent = accent,
            tts = tts,
            onToggleFavorite = { onToggleFavorite(w.id) },
            onSetManualLevel = onSetManualLevel,
            onOpenWord = { previewWord = it },
            onDismiss = { previewWord = null },
        )
    }
}

@Composable
private fun NextFlashcardBody(
    card: NextCard,
    catalog: NextCatalog,
    lookupCatalogs: List<NextCatalog>,
    progressMap: Map<String, NextProgress>,
    accent: Accent,
    flipped: Boolean,
    onToggleFlip: () -> Unit,
    onSpeak: (String) -> Unit,
    onOpenWord: (NextWord) -> Unit,
    onJudge: (Boolean, Set<String>) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val scope = rememberCoroutineScope()
    val offsetX = remember(card.attemptId) { Animatable(0f) }
    var selectedSenseIds by remember(card.attemptId) { mutableStateOf(setOf(card.sense.id)) }
    val phonetic = if (accent == Accent.UK) {
        card.word.phoneticUk.ifBlank { card.word.phoneticUs }
    } else {
        card.word.phoneticUs.ifBlank { card.word.phoneticUk }
    }
    val allSenses = card.word.senses
    val senseIndex = remember(card.attemptId) {
        allSenses.indexOfFirst { it.id == card.sense.id }.coerceAtLeast(0)
    }
    val otherSenses = remember(card.attemptId) {
        allSenses.filter { it.id != card.sense.id }
    }
    val frontContextHint = remember(card.attemptId) {
        val raw = card.sense.primaryExample?.en.orEmpty().trim()
        if (raw.isBlank()) return@remember null
        val variants = (card.word.forms + card.word.word)
            .filter { it.isNotBlank() }
            .sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
        if (variants.isBlank()) return@remember null
        val regex = Regex("(?<![\\p{L}\\p{N}_])(?:$variants)(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE)
        if (regex.containsMatchIn(raw)) regex.replace(raw, "____") else null
    }
    val canConfirmRemember = allSenses.size <= 1 || selectedSenseIds.isNotEmpty()

    LaunchedEffect(card.attemptId) {
        offsetX.snapTo(0f)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(card.attemptId, canConfirmRemember, selectedSenseIds) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val current = offsetX.value
                            if (abs(current) > 170f) {
                                val remembered = current > 0f
                                if (remembered && !canConfirmRemember) {
                                    scope.launch {
                                        offsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
                                    }
                                } else {
                                    scope.launch {
                                        offsetX.animateTo(if (remembered) 900f else -900f, spring(stiffness = Spring.StiffnessMedium))
                                        onJudge(remembered, selectedSenseIds)
                                    }
                                }
                            } else {
                                scope.launch {
                                    offsetX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { offsetX.animateTo(0f, spring()) }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch { offsetX.snapTo(offsetX.value + dragAmount) }
                        },
                    )
                },
        ) {
            val drag = offsetX.value
            val swipeHintColor = when {
                drag > 45f -> p.correct.copy(alpha = (drag / 220f).coerceIn(0f, 0.20f))
                drag < -45f -> p.wrong.copy(alpha = (-drag / 220f).coerceIn(0f, 0.20f))
                else -> Color.Transparent
            }

            GlassCard(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = drag
                        rotationZ = (drag / 36f).coerceIn(-12f, 12f)
                    },
                onClick = onToggleFlip,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(swipeHintColor)
                        .padding(20.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PillBadge(card.sense.partOfSpeech, p.surfaceVariant, p.textSecondary)
                                if (allSenses.size > 1) {
                                    PillBadge(
                                        text = nextText(en, "义项 ${senseIndex + 1}/${allSenses.size}", "Sense ${senseIndex + 1}/${allSenses.size}"),
                                        containerColor = p.cyanContainer,
                                        contentColor = p.cyan,
                                    )
                                }
                                PillBadge(
                                    if (accent == Accent.UK) nextText(en, "英式", "UK") else nextText(en, "美式", "US"),
                                    p.brandContainer,
                                    p.brand,
                                )
                                if (card.sense.isRare) {
                                    PillBadge(nextText(en, "僻义", "Rare"), p.warmBg, p.warn)
                                }
                            }
                            if (abs(drag) > 55f) {
                                PillBadge(
                                    text = if (drag > 0f) nextText(en, "记得", "Known") else nextText(en, "忘了", "Forgot"),
                                    containerColor = if (drag > 0f) p.correctBg else p.wrongBg,
                                    contentColor = if (drag > 0f) p.correct else p.wrong,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = card.word.word,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary,
                                textAlign = TextAlign.Center,
                            )
                            if (phonetic.isNotBlank()) {
                                Text(
                                    text = "/$phonetic/",
                                    fontSize = 15.sp,
                                    color = p.textSecondary,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = p.brandSoft,
                                onClick = { onSpeak(card.word.word) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_volume_up),
                                        contentDescription = nextText(en, "朗读", "Speak"),
                                        tint = p.brand,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        nextText(en, "朗读发音", "Pronounce"),
                                        fontSize = 13.sp,
                                        color = p.brand,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            if (!flipped && frontContextHint != null) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = p.surfaceVariant.copy(alpha = 0.65f),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = nextText(en, "当前考察语境提示", "Context hint for this sense"),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = p.textHint,
                                        )
                                        Text(
                                            text = frontContextHint,
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp,
                                            color = p.textSecondary,
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = flipped) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    val primaryChecked = card.sense.id in selectedSenseIds
                                    val primaryLevel = progressMap[card.sense.id]?.level
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (primaryChecked && allSenses.size > 1) {
                                            p.brandContainer.copy(alpha = 0.22f)
                                        } else {
                                            p.surfaceVariant.copy(alpha = 0.45f)
                                        },
                                        border = BorderStroke(
                                            width = if (primaryChecked && allSenses.size > 1) 1.2.dp else 1.dp,
                                            color = if (primaryChecked && allSenses.size > 1) p.brand.copy(alpha = 0.5f) else p.divider,
                                        ),
                                        onClick = {
                                            if (allSenses.size > 1) {
                                                selectedSenseIds = if (primaryChecked) {
                                                    selectedSenseIds - card.sense.id
                                                } else {
                                                    selectedSenseIds + card.sense.id
                                                }
                                            }
                                        },
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    if (allSenses.size > 1) {
                                                        Icon(
                                                            painter = painterResource(
                                                                if (primaryChecked) R.drawable.ic_check_circle else R.drawable.ic_radio_unchecked,
                                                            ),
                                                            contentDescription = null,
                                                            tint = if (primaryChecked) p.brand else p.textHint,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                        PillBadge(
                                                            text = nextText(en, "当前义项", "Current"),
                                                            containerColor = p.brandContainer,
                                                            contentColor = p.brand,
                                                        )
                                                    }
                                                    PillBadge(card.sense.partOfSpeech, p.surfaceVariant, p.textSecondary)
                                                }
                                                PillBadge(
                                                    text = primaryLevel?.let { "L$it" } ?: nextText(en, "新义项", "New"),
                                                    containerColor = if (primaryLevel == 7) p.mintContainer else p.surfaceVariant,
                                                    contentColor = if (primaryLevel == 7) p.mint else p.textSecondary,
                                                )
                                            }
                                            if (card.sense.hasEnglishDefinition) {
                                                NextLinkedDefinition(
                                                    definition = card.sense.definitionEn.orEmpty(),
                                                    ownerWordId = card.word.id,
                                                    catalog = catalog,
                                                    lookupCatalogs = lookupCatalogs,
                                                    onOpenWord = onOpenWord,
                                                )
                                            }
                                            if (card.sense.definitionZh.isNotBlank()) {
                                                Text(
                                                    text = card.sense.definitionZh,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = p.textSecondary,
                                                )
                                            }
                                            if (card.sense.usageNote.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = p.surfaceVariant,
                                                ) {
                                                    Text(
                                                        text = card.sense.usageNote,
                                                        fontSize = 12.sp,
                                                        lineHeight = 17.sp,
                                                        color = p.textSecondary,
                                                        modifier = Modifier.padding(10.dp),
                                                    )
                                                }
                                            }
                                            card.sense.primaryExample?.let { ex ->
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = p.surfaceContainer,
                                                    onClick = { onSpeak(ex.en) },
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                                    ) {
                                                        Text(ex.en, fontSize = 13.sp, color = p.textPrimary)
                                                        if (ex.zh.isNotBlank()) {
                                                            Text(ex.zh, fontSize = 11.5.sp, color = p.textHint)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (otherSenses.isNotEmpty()) {
                                        Text(
                                            text = nextText(
                                                en,
                                                "同词其他义项（点选可一并提升掌握度）",
                                                "Other senses (tap to also level up)",
                                            ),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = p.textHint,
                                            modifier = Modifier.padding(top = 2.dp, start = 2.dp),
                                        )
                                        otherSenses.forEach { other ->
                                            val checked = other.id in selectedSenseIds
                                            val lv = progressMap[other.id]?.level
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (checked) p.brandContainer.copy(alpha = 0.22f) else p.surfaceVariant.copy(alpha = 0.35f),
                                                border = BorderStroke(
                                                    width = if (checked) 1.2.dp else 1.dp,
                                                    color = if (checked) p.brand.copy(alpha = 0.5f) else p.divider.copy(alpha = 0.7f),
                                                ),
                                                onClick = {
                                                    selectedSenseIds = if (checked) {
                                                        selectedSenseIds - other.id
                                                    } else {
                                                        selectedSenseIds + other.id
                                                    }
                                                },
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 11.dp, vertical = 10.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                                    verticalAlignment = Alignment.Top,
                                                ) {
                                                    Icon(
                                                        painter = painterResource(
                                                            if (checked) R.drawable.ic_check_circle else R.drawable.ic_radio_unchecked,
                                                        ),
                                                        contentDescription = null,
                                                        tint = if (checked) p.brand else p.textHint,
                                                        modifier = Modifier
                                                            .padding(top = 2.dp)
                                                            .size(18.dp),
                                                    )
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                                PillBadge(other.partOfSpeech, p.surfaceVariant, p.textSecondary)
                                                                if (other.isRare) {
                                                                    PillBadge(nextText(en, "僻义", "Rare"), p.warmBg, p.warn)
                                                                }
                                                            }
                                                            Text(
                                                                text = lv?.let { "L$it" } ?: nextText(en, "新", "New"),
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = if (lv == 7) p.mint else p.textHint,
                                                            )
                                                        }
                                                        if (other.hasEnglishDefinition) {
                                                            NextLinkedDefinition(
                                                                definition = other.definitionEn.orEmpty(),
                                                                ownerWordId = card.word.id,
                                                                catalog = catalog,
                                                                lookupCatalogs = lookupCatalogs,
                                                                onOpenWord = onOpenWord,
                                                            )
                                                        }
                                                        if (other.definitionZh.isNotBlank()) {
                                                            Text(
                                                                text = other.definitionZh,
                                                                fontSize = 13.sp,
                                                                color = p.textSecondary,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = when {
                                flipped && allSenses.size > 1 && selectedSenseIds.isEmpty() ->
                                    nextText(en, "请至少勾选 1 个义项，或点击「忘了」", "Select at least 1 sense, or tap Forgot")
                                flipped && allSenses.size > 1 ->
                                    nextText(en, "已选 ${selectedSenseIds.size} 个义项 · 左滑忘 / 右滑仅提升已选义项", "${selectedSenseIds.size} sense(s) selected · swipe right to level up selected")
                                flipped -> nextText(en, "左滑忘了 · 右滑记得", "Swipe left Forgot · right Known")
                                else -> nextText(en, "轻点卡片翻面查看全部义项 · 左滑忘 / 右滑过", "Tap to flip & view senses · swipe left/right")
                            },
                            fontSize = 12.sp,
                            color = p.textHint,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(999.dp),
                color = p.wrongBg,
                border = BorderStroke(1.dp, p.wrong.copy(alpha = 0.25f)),
                onClick = { onJudge(false, selectedSenseIds) },
            ) {
                Box(modifier = Modifier.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = nextText(en, "忘了 (左滑)", "Forgot"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.wrong,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = p.glassCard,
                border = BorderStroke(1.dp, p.glassStroke),
                onClick = onToggleFlip,
            ) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = nextText(en, "翻面", "Flip"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(999.dp),
                color = if (canConfirmRemember) p.correct else p.correct.copy(alpha = 0.38f),
                enabled = canConfirmRemember,
                onClick = { onJudge(true, selectedSenseIds) },
            ) {
                Box(modifier = Modifier.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                    val label = if (flipped && allSenses.size > 1) {
                        nextText(en, "记得 (${selectedSenseIds.size} 义项)", "Known (${selectedSenseIds.size})")
                    } else {
                        nextText(en, "记得 (右滑)", "Known")
                    }
                    Text(
                        text = label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun NextMeaningChoiceBody(
    card: NextCard,
    catalog: NextCatalog,
    selectedChoice: String?,
    nextEnabled: Boolean,
    onSpeak: (String) -> Unit,
    onSelectChoice: (String) -> Unit,
    onNext: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val question = requireNotNull(card.question)
    val answered = selectedChoice != null

    val promptText = remember(question.prompt, question.target, p.brand, p.brandContainer) {
        buildAnnotatedString {
            val idx = question.prompt.indexOf(question.target, ignoreCase = true)
            if (idx >= 0 && question.target.isNotBlank()) {
                append(question.prompt.substring(0, idx))
                withStyle(
                    SpanStyle(
                        color = p.brand,
                        fontWeight = FontWeight.Bold,
                        background = p.brandContainer,
                    ),
                ) {
                    append(question.prompt.substring(idx, idx + question.target.length))
                }
                append(question.prompt.substring(idx + question.target.length))
            } else {
                append(question.prompt)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassCard {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val en = LocalNextEnglishUi.current
                        PillBadge(card.sense.partOfSpeech, p.brandContainer, p.brand)
                        if (card.sense.isRare) {
                            PillBadge(nextText(en, "僻义", "Rare"), p.warmBg, p.warn)
                        }
                    }
                    IconButton(onClick = { onSpeak(question.prompt) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_volume_up),
                            contentDescription = "朗读例句",
                            tint = p.brand,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = promptText,
                    fontSize = 18.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.Medium,
                    color = p.textPrimary,
                )
                AnimatedVisibility(visible = answered && question.promptTranslation.isNotBlank()) {
                    Text(
                        text = question.promptTranslation,
                        fontSize = 13.5.sp,
                        color = p.textSecondary,
                    )
                }
                AnimatedVisibility(visible = answered && card.sense.usageNote.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(10.dp), color = p.surfaceVariant) {
                        Text(
                            text = card.sense.usageNote,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = p.textSecondary,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                AnimatedVisibility(visible = answered) {
                    val en = LocalNextEnglishUi.current
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = onNext,
                            enabled = nextEnabled,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.brand),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.height(36.dp),
                        ) {
                            Text(
                                text = nextText(en, "下一题", "Next"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        card.choices.forEachIndexed { idx, choice ->
            val isCorrect = choice == question.correct
            val isSelected = choice == selectedChoice
            val bg = when {
                !answered -> p.glassCard
                isCorrect -> p.correctBg
                isSelected -> p.wrongBg
                else -> p.glassCard.copy(alpha = 0.7f)
            }
            val border = when {
                !answered -> p.glassStroke
                isCorrect -> p.correct
                isSelected -> p.wrong
                else -> p.divider
            }
            val label = ('A' + idx).toString()
            val choiceAid = remember(answered, choice, question.id, catalog) {
                if (!answered) return@remember null
                val sense = catalog.choiceSense(question, choice) ?: return@remember null
                val word = sense.word.trim()
                val zh = sense.definitionZh.trim()
                if (word.isEmpty() && zh.isEmpty()) return@remember null
                buildAnnotatedString {
                    if (word.isNotEmpty()) {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                            append(word)
                        }
                    }
                    if (word.isNotEmpty() && zh.isNotEmpty()) {
                        append(" · ")
                    }
                    if (zh.isNotEmpty()) {
                        append(zh)
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = bg,
                border = BorderStroke(if (answered && (isCorrect || isSelected)) 1.5.dp else 1.dp, border),
                onClick = { onSelectChoice(choice) },
                enabled = !answered,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            answered && isCorrect -> p.correct
                            answered && isSelected -> p.wrong
                            else -> p.surfaceVariant
                        },
                    ) {
                        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (answered && (isCorrect || isSelected)) Color.White else p.textSecondary,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = choice,
                            fontSize = 14.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.textPrimary,
                        )
                        if (choiceAid != null) {
                            Text(
                                text = choiceAid,
                                fontSize = 12.5.sp,
                                color = if (isCorrect) p.correct else p.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        if (answered) {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onNext,
                enabled = nextEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.brand),
            ) {
                Text(nextText(LocalNextEnglishUi.current, "下一题", "Next"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun NextListeningChoiceBody(
    card: NextCard,
    catalog: NextCatalog,
    lookupCatalogs: List<NextCatalog>,
    accent: Accent,
    selectedChoice: String?,
    nextEnabled: Boolean,
    onSpeak: (String, Float) -> Unit,
    onOpenWord: (NextWord) -> Unit,
    onSelectChoice: (String) -> Unit,
    onNext: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val question = requireNotNull(card.question)
    val answered = selectedChoice != null
    val isListenWord = card.kind == NextKind.LISTEN_WORD
    var showScript by remember(card.attemptId) { mutableStateOf(false) }

    val phonetic = if (accent == Accent.UK) {
        card.word.phoneticUk.ifBlank { card.word.phoneticUs }
    } else {
        card.word.phoneticUs.ifBlank { card.word.phoneticUk }
    }

    LaunchedEffect(card.attemptId) {
        onSpeak(question.prompt, 1.0f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                    val en = LocalNextEnglishUi.current
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PillBadge(
                            text = if (isListenWord) nextText(en, "听义选词", "Listen → Word") else nextText(en, "听音选义", "Listen → Meaning"),
                            containerColor = if (isListenWord) p.warmBg else p.mintContainer,
                            contentColor = if (isListenWord) p.warn else p.mint,
                        )
                        PillBadge(card.sense.partOfSpeech, p.brandContainer, p.brand)
                        if (card.sense.isRare) {
                            PillBadge(nextText(en, "僻义", "Rare"), p.warmBg, p.warn)
                        }
                    }
                    PillBadge(
                        text = if (accent == Accent.UK) nextText(en, "英式", "UK") else nextText(en, "美式", "US"),
                        containerColor = p.surfaceVariant,
                        contentColor = p.textSecondary,
                    )
                }

                // 播报控制区
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(if (isListenWord && !answered) 6.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val en = LocalNextEnglishUi.current
                    val compactControls = isListenWord && !answered
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = p.brand,
                        onClick = { onSpeak(question.prompt, 1.0f) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (compactControls) 12.dp else 15.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_volume_up),
                                contentDescription = nextText(en, "重播", "Replay"),
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = nextText(en, "重播", "Replay"),
                                fontSize = if (compactControls) 12.5.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = p.brandSoft,
                        onClick = { onSpeak(question.prompt, 0.7f) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (compactControls) 10.dp else 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_speed),
                                contentDescription = nextText(en, "慢速播报", "Slow playback"),
                                tint = p.brand,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = nextText(en, "慢速 0.7×", "Slow 0.7×"),
                                fontSize = if (compactControls) 12.sp else 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.brand,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    if (isListenWord && !answered) {
                        Spacer(Modifier.weight(1f))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = p.surfaceVariant,
                            onClick = { showScript = !showScript },
                        ) {
                            Text(
                                text = if (showScript) nextText(en, "隐藏文本", "Hide Text") else nextText(en, "显示文本", "Show Text"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = p.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            )
                        }
                    }
                }

                if (!answered) {
                    val en = LocalNextEnglishUi.current
                    if (isListenWord && showScript) {
                        Text(
                            text = question.prompt,
                            fontSize = 16.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.textPrimary,
                        )
                    } else {
                        Text(
                            text = if (isListenWord) {
                                nextText(en, "听英文释义朗读，选出对应的英文单词", "Listen to the English definition and pick the matching word")
                            } else {
                                nextText(en, "听英文单词发音，选出正确的英文释义", "Listen to the word and pick the matching English definition")
                            },
                            fontSize = 13.5.sp,
                            color = p.textHint,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = card.word.word,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary,
                            )
                            if (phonetic.isNotBlank()) {
                                Text(
                                    text = "/$phonetic/",
                                    fontSize = 13.5.sp,
                                    color = p.textSecondary,
                                )
                            }
                        }
                        if (card.sense.hasEnglishDefinition) {
                            NextLinkedDefinition(
                                definition = card.sense.definitionEn.orEmpty(),
                                ownerWordId = card.word.id,
                                catalog = catalog,
                                lookupCatalogs = lookupCatalogs,
                                onOpenWord = onOpenWord,
                            )
                        }
                        if (card.sense.definitionZh.isNotBlank()) {
                            Text(
                                text = card.sense.definitionZh,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = p.textSecondary,
                            )
                        }
                        card.sense.primaryExample?.let { ex ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = p.surfaceContainer,
                                onClick = { onSpeak(ex.en, 1.0f) },
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(ex.en, fontSize = 13.sp, color = p.textPrimary)
                                    if (ex.zh.isNotBlank()) {
                                        Text(ex.zh, fontSize = 12.sp, color = p.textHint)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        card.choices.forEachIndexed { idx, choice ->
            val isCorrect = choice == question.correct
            val isSelected = choice == selectedChoice
            val bg = when {
                !answered -> p.glassCard
                isCorrect -> p.correctBg
                isSelected -> p.wrongBg
                else -> p.glassCard.copy(alpha = 0.7f)
            }
            val border = when {
                !answered -> p.glassStroke
                isCorrect -> p.correct
                isSelected -> p.wrong
                else -> p.divider
            }
            val label = ('A' + idx).toString()
            val zhAid = remember(answered, choice, question.id) {
                if (answered) catalog.choiceTranslation(question, choice) else null
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = bg,
                border = BorderStroke(if (answered && (isCorrect || isSelected)) 1.5.dp else 1.dp, border),
                onClick = { onSelectChoice(choice) },
                enabled = !answered,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            answered && isCorrect -> p.correct
                            answered && isSelected -> p.wrong
                            else -> p.surfaceVariant
                        },
                    ) {
                        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (answered && (isCorrect || isSelected)) Color.White else p.textSecondary,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = choice,
                            fontSize = if (isListenWord) 16.sp else 14.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = if (isListenWord) FontWeight.SemiBold else FontWeight.Medium,
                            color = p.textPrimary,
                        )
                        if (zhAid != null) {
                            Text(
                                text = zhAid,
                                fontSize = 12.5.sp,
                                color = if (isCorrect) p.correct else p.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        if (answered) {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onNext,
                enabled = nextEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.brand),
            ) {
                Text(nextText(LocalNextEnglishUi.current, "下一题", "Next"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextSessionResultView(
    title: String,
    catalog: NextCatalog,
    total: Int,
    flashCorrect: Int,
    flashTotal: Int,
    meaningCorrect: Int,
    meaningTotal: Int,
    elapsedMs: Long,
    records: List<NextSessionRecord>,
    onOpenWord: (NextWord) -> Unit,
    onRetryWrongCards: ((List<NextCard>) -> Unit)?,
    onPlayAgain: () -> Unit,
    onBack: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val answeredTotal = (meaningTotal + flashTotal).coerceAtLeast(0)
    val totalCorrect = meaningCorrect + flashCorrect
    val accuracy = if (answeredTotal > 0) totalCorrect * 100 / answeredTotal else 100
    val isFlashOnly = meaningTotal == 0 && flashTotal > 0
    val isMixed = meaningTotal > 0 && flashTotal > 0
    val elapsedSec = (elapsedMs / 1000L).coerceAtLeast(0L)
    val elapsedLabel = remember(elapsedSec) {
        val m = elapsedSec / 60L
        val s = elapsedSec % 60L
        if (m > 0L) "%d:%02d".format(m, s) else "${s}s"
    }
    val wrongRecords = remember(records) {
        records.filter { !it.correct }.distinctBy { it.card.sense.id to it.card.kind }
    }
    val wrongCards = remember(wrongRecords) {
        wrongRecords.map { it.card }
    }
    val wrongCount = (answeredTotal - totalCorrect).coerceAtLeast(0)

    fun formatChoice(rec: NextSessionRecord, raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return nextText(en, "未作答", "No answer")
        val q = rec.card.question ?: return text
        if (rec.card.kind == NextKind.LISTEN_WORD) return text
        val sense = catalog.choiceSense(q, text)
        if (sense != null) {
            val w = sense.word.trim()
            val zh = sense.definitionZh.trim()
            if (w.isNotEmpty() && zh.isNotEmpty()) return "$w · $zh"
            if (zh.isNotEmpty()) return zh
            if (w.isNotEmpty()) return w
        }
        return if (text.length > 42) text.take(40) + "…" else text
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = WordDrillDimens.ScreenPadding,
            end = WordDrillDimens.ScreenPadding,
            top = 12.dp,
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
                    text = nextText(en, "练习结果", "Session Results"),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                PillBadge(
                    text = title,
                    containerColor = p.brandContainer,
                    contentColor = p.brand,
                )
            }
        }

        item {
            val accAnim = remember(accuracy) { Animatable(0f) }
            val celebrate = accuracy >= 90
            val sparkleProgress = remember(accuracy) { Animatable(0f) }
            LaunchedEffect(accuracy) {
                accAnim.snapTo(0f)
                accAnim.animateTo(
                    accuracy.toFloat(),
                    animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                )
            }
            LaunchedEffect(celebrate) {
                if (celebrate) {
                    sparkleProgress.snapTo(0f)
                    sparkleProgress.animateTo(
                        1f,
                        animationSpec = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                NextHeroGradientCard(contentPadding = 22.dp) {
                    Text(
                        text = if (isFlashOnly) {
                            nextText(en, "本轮记住率", "Recall Rate")
                        } else {
                            nextText(en, "本轮正确率", "Accuracy")
                        },
                        fontSize = 13.sp,
                        color = Color(0xFFBAE6FD),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${accAnim.value.toInt()}%",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF1F5F9),
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PillBadge(
                            nextText(en, "共 $total 项", "$total items"),
                            Color.White.copy(alpha = 0.18f),
                            Color(0xFFF1F5F9),
                        )
                        PillBadge(
                            if (isFlashOnly) {
                                nextText(en, "记得 $totalCorrect 项", "Known $totalCorrect")
                            } else {
                                nextText(en, "答对 $totalCorrect 项", "Correct $totalCorrect")
                            },
                            Color.White.copy(alpha = 0.18f),
                            Color(0xFFF1F5F9),
                        )
                        PillBadge(
                            nextText(en, "用时 $elapsedLabel", elapsedLabel),
                            Color.White.copy(alpha = 0.18f),
                            Color(0xFFF1F5F9),
                        )
                    }
                }
                if (celebrate && sparkleProgress.value > 0f && sparkleProgress.value < 1f) {
                    val t = sparkleProgress.value
                    val alpha = (1f - t).coerceIn(0f, 1f)
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val cx = size.width * 0.78f
                        val cy = size.height * 0.34f
                        val colors = listOf(Color.White, Color(0xFFFFE082), Color(0xFF80DEEA), Color(0xFFA5D6A7))
                        for (i in 0 until 16) {
                            val angle = (i * 22.5 + 11.0) * PI / 180.0
                            val dist = (26.dp.toPx() + (i % 3) * 22.dp.toPx()) * t
                            val px = cx + (cos(angle) * dist).toFloat()
                            val py = cy + (sin(angle) * dist).toFloat() + 14.dp.toPx() * t * t
                            val radius = (3.6.dp.toPx() - (i % 2) * 1.dp.toPx()) * (1f - 0.45f * t)
                            drawCircle(
                                color = colors[i % colors.size].copy(alpha = alpha * 0.85f),
                                radius = radius.coerceAtLeast(1f),
                                center = Offset(px, py),
                            )
                        }
                    }
                }
            }
        }

        item {
            GlassCard(cornerRadius = 18.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isMixed) {
                        NextResultStatCell(
                            value = "$meaningCorrect/$meaningTotal",
                            label = nextText(en, "客观题", "Quiz"),
                            color = p.brand,
                            modifier = Modifier.weight(1f),
                        )
                        NextResultStatCell(
                            value = "$flashCorrect/$flashTotal",
                            label = nextText(en, "闪卡记得", "Flashcards"),
                            color = p.mint,
                            modifier = Modifier.weight(1f),
                        )
                        NextResultStatCell(
                            value = "$wrongCount",
                            label = nextText(en, "待巩固", "To Review"),
                            color = if (wrongCount > 0) p.wrong else p.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        NextResultStatCell(
                            value = "$totalCorrect",
                            label = if (isFlashOnly) nextText(en, "记得", "Known") else nextText(en, "答对", "Correct"),
                            color = p.correct,
                            modifier = Modifier.weight(1f),
                        )
                        NextResultStatCell(
                            value = "$wrongCount",
                            label = if (isFlashOnly) nextText(en, "未记住", "Missed") else nextText(en, "答错", "Wrong"),
                            color = if (wrongCount > 0) p.wrong else p.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        NextResultStatCell(
                            value = "$accuracy%",
                            label = if (isFlashOnly) nextText(en, "记住率", "Recall") else nextText(en, "正确率", "Accuracy"),
                            color = p.brand,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (wrongRecords.isEmpty()) {
            item {
                GlassCard(cornerRadius = 18.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check_circle),
                            contentDescription = null,
                            tint = p.mint,
                            modifier = Modifier.size(30.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (isFlashOnly) {
                                    nextText(en, "本轮全部记住！", "All Recalled!")
                                } else {
                                    nextText(en, "本轮全部答对！", "Perfect Round!")
                                },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary,
                            )
                            Text(
                                text = nextText(en, "继续保持，记忆会越来越牢固", "Great job — keep the momentum going!"),
                                fontSize = 12.5.sp,
                                color = p.textSecondary,
                            )
                        }
                    }
                }
            }
        } else {
            item {
                SectionHeader(
                    title = if (isFlashOnly) {
                        nextText(en, "未记住义项", "Missed Senses")
                    } else {
                        nextText(en, "本轮错题", "Missed Items")
                    },
                    caption = nextText(en, "${wrongRecords.size} 项", "${wrongRecords.size}"),
                )
            }
            items(
                wrongRecords,
                key = { "nr_${it.card.sense.id}_${it.card.kind.name}" },
            ) { rec ->
                val sense = rec.card.sense
                val kindLabel = when (rec.card.kind) {
                    NextKind.FLASH -> nextText(en, "闪卡", "Flash")
                    NextKind.MEANING -> nextText(en, "释义", "Meaning")
                    NextKind.LISTEN_MEANING -> nextText(en, "听义", "Listen")
                    NextKind.LISTEN_WORD -> nextText(en, "听词", "Word")
                }
                GlassCard(
                    cornerRadius = 18.dp,
                    onClick = { onOpenWord(rec.card.word) },
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = sense.word,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.textPrimary,
                                )
                                if (sense.partOfSpeech.isNotBlank()) {
                                    Text(
                                        text = sense.partOfSpeech,
                                        fontSize = 11.5.sp,
                                        color = p.textHint,
                                    )
                                }
                                if (sense.isRare) {
                                    PillBadge(nextText(en, "僻义", "Rare"), p.warmBg, p.warn)
                                }
                            }
                            PillBadge(kindLabel, p.surfaceVariant, p.textSecondary)
                        }
                        if (sense.hasEnglishDefinition) {
                            Text(
                                text = sense.definitionEn.orEmpty(),
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = p.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (sense.definitionZh.isNotBlank()) {
                            Text(
                                text = sense.definitionZh,
                                fontSize = 12.5.sp,
                                color = p.textHint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (rec.card.kind == NextKind.FLASH) {
                                PillBadge(
                                    text = nextText(en, "未记住", "Missed"),
                                    containerColor = p.wrongBg,
                                    contentColor = p.wrong,
                                )
                            } else {
                                PillBadge(
                                    text = nextText(
                                        en,
                                        "你的作答：${formatChoice(rec, rec.choice)}",
                                        "Yours: ${formatChoice(rec, rec.choice)}",
                                    ),
                                    containerColor = p.wrongBg,
                                    contentColor = p.wrong,
                                )
                                PillBadge(
                                    text = nextText(
                                        en,
                                        "正确：${formatChoice(rec, rec.card.question?.correct)}",
                                        "Correct: ${formatChoice(rec, rec.card.question?.correct)}",
                                    ),
                                    containerColor = p.correctBg,
                                    contentColor = p.correct,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            val canRetryWrong = wrongCards.isNotEmpty() && onRetryWrongCards != null
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (canRetryWrong) {
                    OutlinedButton(
                        onClick = { onRetryWrongCards?.invoke(wrongCards) },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                    ) {
                        Text(
                            text = nextText(en, "重练错题", "Retry Wrong"),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                    ) {
                        Text(
                            text = nextText(en, "返回首页", "Back"),
                            color = p.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Button(
                    onClick = onPlayAgain,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.brand, contentColor = Color.White),
                ) {
                    Text(
                        text = nextText(en, "再来一轮", "Play Again"),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            if (canRetryWrong) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(onClick = onBack) {
                        Text(
                            text = nextText(en, "返回首页", "Back to Home"),
                            color = p.textSecondary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NextResultStatCell(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = color,
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = p.textHint,
            maxLines = 1,
            softWrap = false,
        )
    }
}
