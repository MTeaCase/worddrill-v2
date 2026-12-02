package com.worddrill.app.ui.practice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.worddrill.app.R
import com.worddrill.app.domain.quiz.QuizEngine
import com.worddrill.app.domain.scheduler.ReviewRating
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.WordDrillBackdrop
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens

@Composable
fun PracticeSessionScreen(
    vm: PracticeSessionViewModel,
    onBack: () -> Unit,
    onRetryWrong: (LongArray) -> Unit,
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val p = WordDrillThemeTokens.palette
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackMessage) {
        val msg = state.snackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.consumeSnack()
    }

    if (state.finished) {
        ResultScreen(
            records = state.records,
            newlyUnlocked = state.newlyUnlocked,
            onRetryWrong = { wrongIds -> onRetryWrong(wrongIds) },
            onDone = onBack,
        )
        return
    }

    WordDrillBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .padding(horizontal = WordDrillDimens.ScreenPadding),
            ) {
                // 顶栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "返回",
                            tint = p.textPrimary,
                        )
                    }
                    Text(
                        text = state.currentItem?.mode?.label ?: "练习",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.totalPlanned > 0) {
                        Text(
                            text = "${(state.currentIndex + 1).coerceAtMost(state.totalPlanned)} / ${state.totalPlanned}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.brand,
                        )
                    }
                    state.currentItem?.let { item ->
                        IconButton(onClick = vm::toggleStar) {
                            Icon(
                                painter = painterResource(
                                    if (item.word.starred) R.drawable.ic_star_filled else R.drawable.ic_star_outline,
                                ),
                                contentDescription = "星标",
                                tint = if (item.word.starred) p.star else p.textSecondary,
                            )
                        }
                    }
                }

                if (state.totalPlanned > 0) {
                    val progress = ((state.currentIndex + if (state.answered) 1 else 0).toFloat() /
                        state.totalPlanned.coerceAtLeast(1)).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = p.brand,
                        trackColor = p.surfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                }

                when {
                    state.loading || state.preparingNext -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(color = p.brand)
                                Text(
                                    text = if (state.preparingNext) "正在准备下一题…" else "正在抽题…",
                                    fontSize = 14.sp,
                                    color = p.textSecondary,
                                )
                            }
                        }
                    }

                    state.emptyMessage != null -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            GlassCard {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Text(
                                        text = state.emptyMessage.orEmpty(),
                                        fontSize = 15.sp,
                                        color = p.textPrimary,
                                        textAlign = TextAlign.Center,
                                    )
                                    Button(onClick = onBack, shape = RoundedCornerShape(24.dp)) {
                                        Text("返回")
                                    }
                                }
                            }
                        }
                    }

                    state.currentItem != null -> {
                        val item = state.currentItem!!
                        val ipa = item.word.phonetic(state.accent)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            // 题面卡片
                            GlassCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = item.prompt,
                                        fontSize = if (item.longPrompt) 17.sp else 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.textPrimary,
                                        textAlign = TextAlign.Center,
                                        lineHeight = if (item.longPrompt) 25.sp else 34.sp,
                                        modifier = Modifier.clickable(enabled = item.mode.needsTts) {
                                            vm.speakCurrent()
                                        },
                                    )

                                    if (!item.mode.needsTts && ipa.isNotBlank() && (!item.spell || state.answered)) {
                                        Text(
                                            text = "/$ipa/",
                                            fontSize = 14.sp,
                                            color = p.textSecondary,
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TextButton(onClick = vm::speakCurrent) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_volume_up),
                                                contentDescription = "朗读",
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("朗读")
                                        }
                                        if (item.firstTime && !state.answered) {
                                            TextButton(onClick = vm::markKnownAndSkip) {
                                                Text("太简单，不再练", color = p.textSecondary)
                                            }
                                        }
                                    }
                                }
                            }

                            if (!item.spell) {
                                // 四选一选项
                                item.options.forEachIndexed { idx, opt ->
                                    val isCorrectOpt = idx == item.correctOption
                                    val isPicked = idx == state.selectedOption
                                    val bg = when {
                                        !state.answered -> p.glassCard
                                        isCorrectOpt -> p.correctBg
                                        isPicked -> p.wrongBg
                                        else -> p.glassCard
                                    }
                                    val border = when {
                                        !state.answered -> p.glassStroke
                                        isCorrectOpt -> p.correct
                                        isPicked -> p.wrong
                                        else -> p.glassStroke
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(WordDrillDimens.RadiusSmall))
                                            .clickable(enabled = !state.answered) { vm.submitOption(idx) },
                                        shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                                        color = bg,
                                        border = BorderStroke(1.2.dp, border),
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Text(
                                                text = opt,
                                                fontSize = 15.sp,
                                                fontWeight = if (state.answered && isCorrectOpt) FontWeight.SemiBold else FontWeight.Normal,
                                                color = when {
                                                    state.answered && isCorrectOpt -> p.correct
                                                    state.answered && isPicked -> p.wrong
                                                    else -> p.textPrimary
                                                },
                                            )
                                            if (state.answered && state.revealOptionMeanings && item.optionMeanings.size > idx) {
                                                val extra = item.optionMeanings[idx]
                                                if (extra.isNotBlank()) {
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(extra, fontSize = 12.sp, color = p.textSecondary)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // 拼写输入
                                OutlinedTextField(
                                    value = state.spellInput,
                                    onValueChange = vm::updateSpellInput,
                                    enabled = !state.answered,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                                    placeholder = { Text("在这里输入英文", color = p.textHint) },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { vm.submitSpell() }),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = p.surface,
                                        unfocusedContainerColor = p.surface,
                                        focusedBorderColor = p.brand,
                                        unfocusedBorderColor = p.divider,
                                    ),
                                )

                                if (!state.answered) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TextButton(onClick = vm::revealHint) {
                                            Text(
                                                if (state.showHint) QuizEngine.hint(item.answer) else "显示首字母提示",
                                            )
                                        }
                                        Button(
                                            onClick = vm::submitSpell,
                                            enabled = state.spellInput.isNotBlank(),
                                            shape = RoundedCornerShape(22.dp),
                                        ) {
                                            Text("提交")
                                        }
                                    }
                                }
                            }

                            // 答后反馈卡 + 搭配/例句 + 自评
                            if (state.answered) {
                                GlassCard {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = if (state.lastCorrect) "✓ 回答正确" else "✗ 正确答案：${item.answer}",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (state.lastCorrect) p.correct else p.wrong,
                                        )
                                        if (!state.spellDiagnosis.isNullOrBlank()) {
                                            Text(
                                                text = "拼写诊断：${state.spellDiagnosis}",
                                                fontSize = 13.sp,
                                                color = p.warn,
                                            )
                                        }
                                        Text(
                                            text = "${item.word.text}  ${item.word.meaningWithPos}",
                                            fontSize = 13.sp,
                                            color = p.textPrimary,
                                        )
                                        if (item.word.hasPhrase) {
                                            Text(
                                                text = "搭配：${item.word.phraseEn}  ${item.word.phraseZh}",
                                                fontSize = 12.sp,
                                                color = p.textSecondary,
                                            )
                                        }
                                        if (item.word.hasExample) {
                                            Text(
                                                text = "${item.word.exampleEn}\n${item.word.exampleZh}",
                                                fontSize = 12.sp,
                                                color = p.textSecondary,
                                            )
                                        }
                                    }
                                }

                                if (state.selfRatingEnabled) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        ReviewRating.entries.forEach { rating ->
                                            val selected = state.selfRated == rating
                                            OutlinedButton(
                                                onClick = { vm.rateSelf(rating) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(20.dp),
                                                colors = if (selected) {
                                                    ButtonDefaults.outlinedButtonColors(
                                                        containerColor = p.brandContainer,
                                                        contentColor = p.brandDark,
                                                    )
                                                } else {
                                                    ButtonDefaults.outlinedButtonColors()
                                                },
                                            ) {
                                                Text(rating.label, fontSize = 13.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 底部动作区
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (!state.answered) {
                                OutlinedButton(
                                    onClick = vm::markDontKnow,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                    shape = RoundedCornerShape(25.dp),
                                ) {
                                    Text("我不会")
                                }
                            } else {
                                Button(
                                    onClick = vm::nextQuestion,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(26.dp),
                                ) {
                                    Text("下一题", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
