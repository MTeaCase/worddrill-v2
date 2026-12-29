package com.worddrill.app.ui.practice

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalDensity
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
import com.worddrill.app.domain.model.Accent
import com.worddrill.app.domain.quiz.QuizEngine
import com.worddrill.app.domain.quiz.QuizItem
import com.worddrill.app.ui.components.ConfusableComparisonCard
import com.worddrill.app.ui.components.PhraseFamilyCard
import com.worddrill.app.ui.components.PillBadge
import com.worddrill.app.ui.components.WordNoteBanner
import com.worddrill.app.ui.components.pressScale
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 闪卡快刷手势卡片区：点击翻面（3D 翻转）看释义/例句/助记，左滑忘 / 右滑过。
 */
@Composable
fun FlashcardDeck(
    item: QuizItem,
    currentIndex: Int,
    flipped: Boolean,
    accent: Accent,
    onFlip: () -> Unit,
    onSwipeResult: (remembered: Boolean) -> Unit,
    onSpeak: (String) -> Unit,
    onMarkKnown: () -> Unit,
    onEditNote: () -> Unit,
    modifier: Modifier = Modifier,
    reverseMode: Boolean = false,
    cardRevision: Int = 0,
) {
    val p = WordDrillThemeTokens.palette
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val swipeThresholdPx = with(density) { 105.dp.toPx() }
    val flingDistancePx = with(density) { 460.dp.toPx() }
    val forgotInteraction = remember { MutableInteractionSource() }
    val flipInteraction = remember { MutableInteractionSource() }
    val knowInteraction = remember { MutableInteractionSource() }
    var lastIndex by remember { mutableIntStateOf(currentIndex) }
    var lastRevision by remember { mutableIntStateOf(cardRevision) }
    val isUndoReturn = currentIndex < lastIndex || cardRevision > lastRevision
    LaunchedEffect(currentIndex, cardRevision) {
        lastIndex = currentIndex
        lastRevision = cardRevision
    }
    val cardKey: Any = item.phraseKey ?: item.word.id

    key(cardKey, currentIndex, reverseMode, cardRevision) {
        val scope = rememberCoroutineScope()
        val offsetX = remember { Animatable(if (isUndoReturn) -swipeThresholdPx * 1.4f else 0f) }
        LaunchedEffect(Unit) {
            if (isUndoReturn) {
                offsetX.animateTo(
                    0f,
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }
        var swipingOut by remember { mutableStateOf(false) }
        var crossedThreshold by remember { mutableStateOf(false) }
        var showConfusableCard by remember(cardKey) { mutableStateOf(false) }
        var showPhraseFamily by remember(cardKey) { mutableStateOf(true) }

        val flipAngle by animateFloatAsState(
            targetValue = if (flipped) 180f else 0f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
            label = "flashcardFlip",
        )

        val dragProgress = (offsetX.value / swipeThresholdPx).coerceIn(-1f, 1f)
        val swipeRightAlpha = dragProgress.coerceAtLeast(0f)
        val swipeLeftAlpha = (-dragProgress).coerceAtLeast(0f)

        val borderColor = when {
            swipeRightAlpha > 0.12f -> p.correct.copy(alpha = (0.35f + swipeRightAlpha * 0.65f).coerceAtMost(1f))
            swipeLeftAlpha > 0.12f -> p.wrong.copy(alpha = (0.35f + swipeLeftAlpha * 0.65f).coerceAtMost(1f))
            else -> p.glassStroke
        }

        fun triggerSwipe(remembered: Boolean) {
            if (swipingOut) return
            swipingOut = true
            scope.launch {
                val target = if (remembered) flingDistancePx else -flingDistancePx
                offsetX.animateTo(target, animationSpec = tween(durationMillis = 190))
                onSwipeResult(remembered)
            }
        }

        Column(
            modifier = modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val absProgress = abs(dragProgress)
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val s = 0.94f + 0.06f * absProgress
                            scaleX = s
                            scaleY = s
                            translationY = 12.dp.toPx() * (1f - absProgress)
                            alpha = 0.42f + 0.36f * absProgress
                        },
                    shape = RoundedCornerShape(26.dp),
                    color = p.glassCard,
                    border = BorderStroke(1.dp, p.glassStroke),
                    shadowElevation = 0.dp,
                ) {}

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(cardKey, currentIndex) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (swipingOut) return@detectHorizontalDragGestures
                                val x = offsetX.value
                                if (abs(x) >= swipeThresholdPx) {
                                    triggerSwipe(x > 0f)
                                } else {
                                    scope.launch {
                                        offsetX.animateTo(
                                            0f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                if (!swipingOut) {
                                    scope.launch { offsetX.animateTo(0f) }
                                }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                if (!swipingOut) {
                                    val nextX = offsetX.value + dragAmount
                                    val nowCrossed = abs(nextX) >= swipeThresholdPx
                                    if (nowCrossed && !crossedThreshold) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    crossedThreshold = nowCrossed
                                    scope.launch { offsetX.snapTo(nextX) }
                                }
                            },
                        )
                    }
                    .graphicsLayer {
                        translationX = offsetX.value
                        rotationZ = (offsetX.value / 28f).coerceIn(-12f, 12f)
                        rotationY = flipAngle
                        cameraDistance = 12f * density.density
                    },
            ) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onFlip()
                    },
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(26.dp),
                    color = p.glassCard,
                    border = BorderStroke(if (abs(dragProgress) > 0.12f) 1.5.dp else 1.dp, borderColor),
                    shadowElevation = 0.dp,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val isPhraseCard = item.phraseKey != null
                        if (flipAngle <= 90f) {
                            if (isPhraseCard) {
                                PhraseFlashcardFrontFace(
                                    item = item,
                                    reverseMode = reverseMode,
                                    onSpeak = { onSpeak(item.word.text) },
                                )
                            } else {
                                FlashcardFrontFace(
                                    item = item,
                                    accent = accent,
                                    onSpeak = { onSpeak(item.word.text) },
                                    onMarkKnown = onMarkKnown,
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationY = 180f },
                            ) {
                                if (isPhraseCard) {
                                    PhraseFlashcardBackFace(
                                        item = item,
                                        showFamily = showPhraseFamily,
                                        onToggleFamily = { showPhraseFamily = !showPhraseFamily },
                                        onSpeak = onSpeak,
                                    )
                                } else {
                                    FlashcardBackFace(
                                        item = item,
                                        accent = accent,
                                        showConfusableCard = showConfusableCard,
                                        onToggleConfusableCard = { showConfusableCard = !showConfusableCard },
                                        onSpeak = onSpeak,
                                        onEditNote = onEditNote,
                                    )
                                }
                            }
                        }

                        if (swipeRightAlpha > 0.08f) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(20.dp)
                                    .graphicsLayer {
                                        alpha = swipeRightAlpha
                                        if (flipAngle > 90f) rotationY = 180f
                                    },
                            ) {
                                PillBadge(
                                    text = "记得 · 下一张",
                                    containerColor = p.correctBg,
                                    contentColor = p.correct,
                                    iconRes = R.drawable.ic_check_circle,
                                )
                            }
                        }

                        if (swipeLeftAlpha > 0.08f) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(20.dp)
                                    .graphicsLayer {
                                        alpha = swipeLeftAlpha
                                        if (flipAngle > 90f) rotationY = 180f
                                    },
                            ) {
                                PillBadge(
                                    text = "忘了 · 加入复习",
                                    containerColor = p.wrongBg,
                                    contentColor = p.wrong,
                                    iconRes = R.drawable.ic_close,
                                )
                            }
                        }
                    }
                }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        triggerSwipe(false)
                    },
                    interactionSource = forgotInteraction,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .pressScale(forgotInteraction, 0.95f),
                    shape = RoundedCornerShape(26.dp),
                    color = p.wrongBg,
                    border = BorderStroke(1.dp, p.wrong.copy(alpha = 0.25f)),
                    shadowElevation = 0.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "忘了 (左滑)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.wrong,
                        )
                    }
                }

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onFlip()
                    },
                    interactionSource = flipInteraction,
                    modifier = Modifier
                        .height(52.dp)
                        .pressScale(flipInteraction, 0.95f),
                    shape = RoundedCornerShape(26.dp),
                    color = p.glassCard,
                    border = BorderStroke(1.dp, p.glassStroke),
                    shadowElevation = 0.dp,
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (flipped) "正面" else "翻面",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.textPrimary,
                        )
                    }
                }

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        triggerSwipe(true)
                    },
                    interactionSource = knowInteraction,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .pressScale(knowInteraction, 0.95f),
                    shape = RoundedCornerShape(26.dp),
                    color = p.correct,
                    shadowElevation = 0.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "记得 (右滑)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashcardFrontFace(
    item: QuizItem,
    accent: Accent,
    onSpeak: () -> Unit,
    onMarkKnown: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val ipa = item.word.phonetic(accent)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.word.pos.isNotBlank()) {
                    PillBadge(item.word.pos, p.surfaceVariant, p.textSecondary)
                }
                PillBadge(accent.label, p.brandSoft, p.brand)
            }
            if (item.word.hasNote) {
                PillBadge(
                    text = "有助记",
                    containerColor = p.warmBg,
                    contentColor = p.accent,
                    iconRes = R.drawable.ic_note,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = item.word.text,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
                textAlign = TextAlign.Center,
                letterSpacing = (-0.5).sp,
            )
            if (ipa.isNotBlank()) {
                Text(
                    text = "/$ipa/",
                    fontSize = 16.sp,
                    color = p.textSecondary,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onSpeak,
                    shape = RoundedCornerShape(50),
                    color = p.brandSoft,
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_volume_up),
                            contentDescription = "朗读",
                            tint = p.brand,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("朗读发音", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.brand)
                    }
                }
                if (item.firstTime) {
                    Surface(
                        onClick = onMarkKnown,
                        shape = RoundedCornerShape(50),
                        color = p.surfaceVariant,
                        shadowElevation = 0.dp,
                    ) {
                        Text(
                            text = "太简单，不再练",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.textSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }

        Text(
            text = "轻点卡片翻面查看释义 · 左滑忘 / 右滑过",
            fontSize = 12.sp,
            color = p.textHint,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FlashcardBackFace(
    item: QuizItem,
    accent: Accent,
    showConfusableCard: Boolean,
    onToggleConfusableCard: () -> Unit,
    onSpeak: (String) -> Unit,
    onEditNote: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val w = item.word
    val ipa = w.phonetic(accent)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = w.text,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                )
                if (ipa.isNotBlank()) {
                    Text("/$ipa/", fontSize = 13.sp, color = p.textSecondary)
                }
            }
            Surface(
                onClick = { onSpeak(w.text) },
                shape = RoundedCornerShape(50),
                color = p.brandSoft,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_volume_up),
                        contentDescription = "朗读",
                        tint = p.brand,
                        modifier = Modifier.size(15.dp),
                    )
                    Text("发音", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.brand)
                }
            }
        }

        HorizontalDivider(color = p.divider, thickness = 1.dp)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("中文释义", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.textHint)
            Text(
                text = w.meaningWithPos,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.textPrimary,
                lineHeight = 25.sp,
            )
        }

        if (w.hasPhrase) {
            PillBadge(
                text = "固定搭配：${w.phraseEn} ${w.phraseZh}",
                containerColor = p.brandSoft,
                contentColor = p.brand,
            )
        }

        if (w.hasExample) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.surfaceVariant.copy(alpha = 0.55f))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(p.brand),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(w.exampleEn, fontSize = 13.5.sp, color = p.textPrimary, lineHeight = 19.sp)
                    if (w.exampleZh.isNotBlank()) {
                        Text(w.exampleZh, fontSize = 12.5.sp, color = p.textSecondary)
                    }
                }
            }
        }

        WordNoteBanner(note = w.note, onEdit = onEditNote)

        item.confusablePartner?.let { partner ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleConfusableCard),
                    shape = RoundedCornerShape(12.dp),
                    color = p.surfaceContainer,
                    border = BorderStroke(1.dp, p.glassStroke),
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_compare),
                                contentDescription = null,
                                tint = p.brand,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "形近易混：${partner.text} (${partner.meaning})",
                                fontSize = 12.sp,
                                color = p.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = if (showConfusableCard) "收起" else "对比",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.brand,
                        )
                    }
                }
                if (showConfusableCard) {
                    ConfusableComparisonCard(
                        target = w,
                        distractor = partner,
                        accent = accent,
                        onSpeak = onSpeak,
                    )
                }
            }
        }
    }
}

@Composable
private fun PhraseFlashcardFrontFace(
    item: QuizItem,
    reverseMode: Boolean,
    onSpeak: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val col = item.collocation
    val group = item.phraseGroup
    val rawBlankSentence = col?.exEn ?: item.phraseAnswer?.exEn.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PillBadge(
                    text = if (col != null) "固定搭配" else "同根词组",
                    containerColor = p.brandSoft,
                    contentColor = p.brand,
                )
                val subTag = col?.category?.label ?: group?.let { "${it.head} 族" }
                if (!subTag.isNullOrBlank()) {
                    PillBadge(subTag, p.surfaceVariant, p.textSecondary)
                }
            }
            PillBadge(
                text = if (reverseMode) "中→英" else "英→中",
                containerColor = p.warmBg,
                contentColor = p.accent,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!reverseMode) {
                val phraseText = item.word.text
                Text(
                    text = phraseText,
                    fontSize = when {
                        phraseText.length <= 16 -> 32.sp
                        phraseText.length <= 24 -> 26.sp
                        else -> 22.sp
                    },
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    textAlign = TextAlign.Center,
                    lineHeight = 36.sp,
                    letterSpacing = (-0.4).sp,
                )
                Surface(
                    onClick = onSpeak,
                    shape = RoundedCornerShape(50),
                    color = p.brandSoft,
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_volume_up),
                            contentDescription = "朗读",
                            tint = p.brand,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("朗读发音", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.brand)
                    }
                }
            } else {
                Text(
                    text = item.word.meaning,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    textAlign = TextAlign.Center,
                    lineHeight = 34.sp,
                )
                if (rawBlankSentence.isNotBlank()) {
                    val clueText = buildAnnotatedString {
                        val parts = rawBlankSentence.split(QuizEngine.BLANK)
                        parts.forEachIndexed { idx, part ->
                            append(part)
                            if (idx < parts.lastIndex) {
                                withStyle(
                                    SpanStyle(
                                        color = p.brand,
                                        fontWeight = FontWeight.Bold,
                                        background = p.brandSoft,
                                    ),
                                ) {
                                    append("  ____  ")
                                }
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = p.surfaceVariant.copy(alpha = 0.55f),
                        shadowElevation = 0.dp,
                    ) {
                        Text(
                            text = clueText,
                            fontSize = 13.5.sp,
                            color = p.textSecondary,
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        )
                    }
                }
            }
        }

        Text(
            text = if (reverseMode) "轻点翻面揭晓英文搭配 · 左滑忘 / 右滑过" else "轻点卡片翻面看释义例句 · 左滑忘 / 右滑过",
            fontSize = 12.sp,
            color = p.textHint,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PhraseFlashcardBackFace(
    item: QuizItem,
    showFamily: Boolean,
    onToggleFamily: () -> Unit,
    onSpeak: (String) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val w = item.word
    val col = item.collocation
    val group = item.phraseGroup

    val highlightedTitle = remember(w.text, col?.blank, p.brand, p.brandSoft) {
        val target = col?.blank?.takeIf { it.isNotBlank() }
        if (target == null) {
            buildAnnotatedString { append(w.text) }
        } else {
            val regex = Regex("\\b${Regex.escape(target)}\\b", RegexOption.IGNORE_CASE)
            val match = regex.find(w.text)
            if (match == null) {
                buildAnnotatedString { append(w.text) }
            } else {
                buildAnnotatedString {
                    append(w.text.substring(0, match.range.first))
                    withStyle(
                        SpanStyle(
                            color = p.brand,
                            fontWeight = FontWeight.ExtraBold,
                            background = p.brandSoft,
                        ),
                    ) {
                        append(" ${match.value} ")
                    }
                    append(w.text.substring(match.range.last + 1))
                }
            }
        }
    }

    val highlightedExample = remember(col?.exEn, col?.blank, item.phraseAnswer?.exEn, w.exampleEn, p.brand) {
        val raw = col?.exEn ?: item.phraseAnswer?.exEn
        val fill = col?.blank ?: item.phraseAnswer?.en
        if (raw != null && fill != null && raw.contains(QuizEngine.BLANK)) {
            buildAnnotatedString {
                val parts = raw.split(QuizEngine.BLANK)
                parts.forEachIndexed { idx, part ->
                    append(part)
                    if (idx < parts.lastIndex) {
                        withStyle(SpanStyle(color = p.brand, fontWeight = FontWeight.Bold)) {
                            append(fill)
                        }
                    }
                }
            }
        } else {
            buildAnnotatedString { append(w.exampleEn) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = highlightedTitle,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    lineHeight = 28.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillBadge(
                        text = if (col != null) "固定搭配" else "同根词组",
                        containerColor = p.brandSoft,
                        contentColor = p.brand,
                    )
                    val subTag = col?.category?.label ?: group?.let { "${it.head} 族" }
                    if (!subTag.isNullOrBlank()) {
                        PillBadge(subTag, p.surfaceVariant, p.textSecondary)
                    }
                }
            }
            Surface(
                onClick = { onSpeak(w.text) },
                shape = RoundedCornerShape(50),
                color = p.brandSoft,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_volume_up),
                        contentDescription = "朗读",
                        tint = p.brand,
                        modifier = Modifier.size(15.dp),
                    )
                    Text("发音", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.brand)
                }
            }
        }

        HorizontalDivider(color = p.divider, thickness = 1.dp)

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("中文释义", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.textHint)
            Text(
                text = w.meaning,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.textPrimary,
                lineHeight = 25.sp,
            )
        }

        if (w.hasExample) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.surfaceVariant.copy(alpha = 0.55f))
                    .clickable { onSpeak(w.exampleEn) }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(p.brand),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = highlightedExample,
                        fontSize = 13.5.sp,
                        color = p.textPrimary,
                        lineHeight = 19.5.sp,
                    )
                    if (w.exampleZh.isNotBlank()) {
                        Text(w.exampleZh, fontSize = 12.5.sp, color = p.textSecondary)
                    }
                }
                Icon(
                    painter = painterResource(R.drawable.ic_volume_up),
                    contentDescription = "朗读例句",
                    tint = p.brand.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        if (col != null && col.tip.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = p.warmBg.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, p.accent.copy(alpha = 0.25f)),
                shadowElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "用法要点",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.accent,
                    )
                    Text(
                        text = col.tip,
                        fontSize = 13.sp,
                        color = p.textPrimary,
                        lineHeight = 19.sp,
                    )
                }
            }
        }

        if (group != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleFamily),
                    shape = RoundedCornerShape(12.dp),
                    color = p.surfaceContainer,
                    border = BorderStroke(1.dp, p.glassStroke),
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "「${group.head}」同族词组对比（${group.items.size} 组）",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.textSecondary,
                        )
                        Text(
                            text = if (showFamily) "收起" else "展开",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.brand,
                        )
                    }
                }
                if (showFamily) {
                    PhraseFamilyCard(
                        group = group,
                        correctPhrase = item.phraseAnswer?.en ?: w.text,
                        pickedPhrase = null,
                        onSpeak = onSpeak,
                    )
                }
            }
        }
    }
}
