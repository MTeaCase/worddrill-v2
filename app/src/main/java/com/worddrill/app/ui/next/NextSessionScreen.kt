package com.worddrill.app.ui.next

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import com.worddrill.app.util.TtsManager
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs

private data class NextUndoRecord(
    val cardIndex: Int,
    val attemptId: String,
    val senseId: String,
    val previousProgress: NextProgress?,
    val kind: NextKind,
    val correct: Boolean,
)

@Composable
fun NextSessionScreen(
    mode: NextPracticeMode,
    cards: List<NextCard>,
    catalog: NextCatalog,
    lookupCatalogs: List<NextCatalog> = listOf(catalog),
    flashMastery: NextFlashMastery,
    accent: Accent,
    favorites: Set<String>,
    progressMap: Map<String, NextProgress> = emptyMap(),
    tts: TtsManager,
    nextRepo: NextRepository,
    onToggleFavorite: (String) -> Unit,
    onSetManualLevel: (String, Int) -> Unit = { _, _ -> },
    onPlayAgain: () -> Unit,
    onBack: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val sessionId = remember(cards) { UUID.randomUUID().toString() }

    var index by remember(cards) { mutableIntStateOf(0) }
    var flashCorrect by remember(cards) { mutableIntStateOf(0) }
    var flashTotal by remember(cards) { mutableIntStateOf(0) }
    var meaningCorrect by remember(cards) { mutableIntStateOf(0) }
    var meaningTotal by remember(cards) { mutableIntStateOf(0) }
    var selectedChoice by remember(cards, index) { mutableStateOf<String?>(null) }
    var flipped by remember(cards, index) { mutableStateOf(false) }
    var busy by remember(cards) { mutableStateOf(false) }
    var previewWord by remember { mutableStateOf<NextWord?>(null) }
    val undoStack = remember(cards) { mutableStateListOf<NextUndoRecord>() }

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
                    Text("当前没有可练习的义项", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    Text("可以切换其他词书，或在设置中关闭「不再抽取已掌握单词」", fontSize = 13.sp, color = p.textSecondary)
                    Button(
                        onClick = onBack,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.brand),
                    ) {
                        Text("返回", color = Color.White)
                    }
                }
            }
        }
        return
    }

    if (index >= cards.size) {
        NextSessionResultView(
            title = title,
            total = cards.size,
            flashCorrect = flashCorrect,
            flashTotal = flashTotal,
            meaningCorrect = meaningCorrect,
            meaningTotal = meaningTotal,
            onPlayAgain = onPlayAgain,
            onBack = onBack,
        )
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
                val (prev, _) = nextRepo.recordAttempt(attempt, flashMastery)
                undoStack.add(
                    NextUndoRecord(
                        cardIndex = capturedIndex,
                        attemptId = attempt.id,
                        senseId = capturedCard.sense.id,
                        previousProgress = prev,
                        kind = capturedCard.kind,
                        correct = correct,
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

    fun undoLast() {
        if (busy || undoStack.isEmpty()) return
        busy = true
        scope.launch {
            try {
                val last = undoStack.last()
                nextRepo.undoAttempt(last.attemptId, last.senseId, last.previousProgress)
                undoStack.removeAt(undoStack.lastIndex)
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = CircleShape,
                    color = p.glassCard,
                    border = BorderStroke(1.dp, p.glassStroke),
                    onClick = onBack,
                ) {
                    Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "返回",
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
                        accent = accent,
                        flipped = flipped,
                        onToggleFlip = { flipped = !flipped },
                        onSpeak = { tts.speak(it) },
                        onOpenWord = { previewWord = it },
                        onJudge = { remembered ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            submitAnswer(correct = remembered, choice = null, advanceImmediately = true)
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
                        onSpeak = { tts.speak(it) },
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
            progressMap = progressMap,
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
    accent: Accent,
    flipped: Boolean,
    onToggleFlip: () -> Unit,
    onSpeak: (String) -> Unit,
    onOpenWord: (NextWord) -> Unit,
    onJudge: (Boolean) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val scope = rememberCoroutineScope()
    val offsetX = remember(card.attemptId) { Animatable(0f) }
    val phonetic = if (accent == Accent.UK) {
        card.word.phoneticUk.ifBlank { card.word.phoneticUs }
    } else {
        card.word.phoneticUs.ifBlank { card.word.phoneticUk }
    }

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
                .pointerInput(card.attemptId) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val current = offsetX.value
                            if (abs(current) > 170f) {
                                val remembered = current > 0f
                                scope.launch {
                                    offsetX.animateTo(if (remembered) 900f else -900f, spring(stiffness = Spring.StiffnessMedium))
                                    onJudge(remembered)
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
                                PillBadge(if (accent == Accent.UK) "英式" else "美式", p.brandContainer, p.brand)
                                if (card.sense.isRare) {
                                    PillBadge("僻义", p.warmBg, p.warn)
                                }
                            }
                            if (abs(drag) > 55f) {
                                PillBadge(
                                    text = if (drag > 0f) "记得" else "忘了",
                                    containerColor = if (drag > 0f) p.correctBg else p.wrongBg,
                                    contentColor = if (drag > 0f) p.correct else p.wrong,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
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
                                        contentDescription = "朗读",
                                        tint = p.brand,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text("朗读发音", fontSize = 13.sp, color = p.brand, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            AnimatedVisibility(visible = flipped) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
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
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = p.textSecondary,
                                        )
                                    }
                                    if (card.sense.usageNote.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = p.surfaceVariant,
                                        ) {
                                            Text(
                                                text = card.sense.usageNote,
                                                fontSize = 12.5.sp,
                                                lineHeight = 18.sp,
                                                color = p.textSecondary,
                                                modifier = Modifier.padding(12.dp),
                                            )
                                        }
                                    }
                                    card.sense.primaryExample?.let { ex ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = p.surfaceContainer,
                                            onClick = { onSpeak(ex.en) },
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                Text(ex.en, fontSize = 13.5.sp, color = p.textPrimary)
                                                if (ex.zh.isNotBlank()) {
                                                    Text(ex.zh, fontSize = 12.sp, color = p.textHint)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = if (flipped) "左滑忘了 · 右滑记得" else "轻点卡片翻面查看释义 · 左滑忘 / 右滑过",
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
                onClick = { onJudge(false) },
            ) {
                Box(modifier = Modifier.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                    Text(nextText(LocalNextEnglishUi.current, "忘了 (左滑)", "Forgot"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.wrong)
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = p.glassCard,
                border = BorderStroke(1.dp, p.glassStroke),
                onClick = onToggleFlip,
            ) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
                    Text(nextText(LocalNextEnglishUi.current, "翻面", "Flip"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(999.dp),
                color = p.correct,
                onClick = { onJudge(true) },
            ) {
                Box(modifier = Modifier.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                    Text(nextText(LocalNextEnglishUi.current, "记得 (右滑)", "Known"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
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
                        PillBadge(card.sense.partOfSpeech, p.brandContainer, p.brand)
                        if (card.sense.isRare) {
                            PillBadge("僻义", p.warmBg, p.warn)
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
                            fontSize = 14.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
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
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PillBadge(
                            text = if (isListenWord) "听义选词" else "听音选义",
                            containerColor = if (isListenWord) p.warmBg else p.mintContainer,
                            contentColor = if (isListenWord) p.warn else p.mint,
                        )
                        PillBadge(card.sense.partOfSpeech, p.brandContainer, p.brand)
                        if (card.sense.isRare) {
                            PillBadge("僻义", p.warmBg, p.warn)
                        }
                    }
                    PillBadge(
                        text = if (accent == Accent.UK) "英式" else "美式",
                        containerColor = p.surfaceVariant,
                        contentColor = p.textSecondary,
                    )
                }

                // 播报控制区
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = p.brand,
                        onClick = { onSpeak(question.prompt, 1.0f) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_volume_up),
                                contentDescription = "重播",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(nextText(LocalNextEnglishUi.current, "重播", "Replay"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = p.brandSoft,
                        onClick = { onSpeak(question.prompt, 0.7f) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_speed),
                                contentDescription = "慢速播报",
                                tint = p.brand,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(nextText(LocalNextEnglishUi.current, "慢速 0.7×", "Slow 0.7×"), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = p.brand)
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
                                text = if (showScript) "隐藏文本" else "显示文本",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = p.textSecondary,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                if (!answered) {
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
                            text = if (isListenWord) "听英文释义朗读，选出对应的英文单词" else "听英文单词发音，选出正确的英文释义",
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

@Composable
private fun NextSessionResultView(
    title: String,
    total: Int,
    flashCorrect: Int,
    flashTotal: Int,
    meaningCorrect: Int,
    meaningTotal: Int,
    onPlayAgain: () -> Unit,
    onBack: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val accuracy = if (meaningTotal > 0) meaningCorrect * 100 / meaningTotal else 100

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(WordDrillDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        NextHeroGradientCard(contentPadding = 22.dp) {
            Text(title, fontSize = 13.sp, color = Color(0xFFBAE6FD))
            Spacer(Modifier.height(6.dp))
            Text(
                text = nextText(en, "本轮已完成！", "Session Complete!"),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF1F5F9),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = buildString {
                    append(nextText(en, "共完成 $total 项", "$total items completed"))
                    if (meaningTotal > 0) append(nextText(en, " · 客观题 $meaningCorrect/$meaningTotal ($accuracy%)", " · Quiz $meaningCorrect/$meaningTotal ($accuracy%)"))
                    if (flashTotal > 0) append(nextText(en, " · 闪卡记得 $flashCorrect/$flashTotal", " · Flashcards $flashCorrect/$flashTotal"))
                },
                fontSize = 13.sp,
                color = Color(0xFFBAE6FD),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(nextText(en, "返回首页", "Back"), color = p.textPrimary, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onPlayAgain,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.brand),
            ) {
                Text(nextText(en, "再来一轮", "Play Again"), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
