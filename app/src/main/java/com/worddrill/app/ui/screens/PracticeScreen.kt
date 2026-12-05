package com.worddrill.app.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.worddrill.app.domain.model.Book
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.model.PracticeModeGroup
import com.worddrill.app.domain.scheduler.ReviewScheduler
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.HeroGradientCard
import com.worddrill.app.ui.components.PillBadge
import com.worddrill.app.ui.components.PillChoiceChip
import com.worddrill.app.ui.components.SectionHeader
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import kotlin.math.ceil

@DrawableRes
private fun modeIconRes(mode: PracticeMode): Int = when (mode) {
    PracticeMode.FLASHCARD -> R.drawable.ic_flashcard
    PracticeMode.CONFUSABLE -> R.drawable.ic_compare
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
    state: MainUiState,
    settings: SettingsSnapshot,
    onSelectBook: (Book) -> Unit,
    onSelectMode: (PracticeMode) -> Unit,
    onStartDailyPack: () -> Unit,
    onStartPractice: (count: Int, startOrd: Int, endOrd: Int, allowRepeat: Boolean) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val rawProgress = (state.summary.todayAnswered.toFloat() / state.summary.dailyGoal.coerceAtLeast(1))
        .coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(targetValue = rawProgress, label = "dailyGoalRing")
    val maxOrd = (state.selectedBook?.wordCount ?: 100).coerceAtLeast(1)
    var countText by remember { mutableStateOf("20") }
    var customCountMode by remember { mutableStateOf(false) }
    var startText by remember { mutableStateOf("") }
    var endText by remember { mutableStateOf("") }
    var allowRepeat by remember { mutableStateOf(false) }

    val daysLeft = remember(settings.examDate) {
        if (settings.examDate <= 0L) 0 else {
            val diff = settings.examDate - System.currentTimeMillis()
            if (diff <= 0L) 0 else ceil(diff.toDouble() / ReviewScheduler.DAY_MS).toInt()
        }
    }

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
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "单词练习",
                        fontSize = 26.sp,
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
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(p.brand),
                        )
                        Text(
                            text = state.selectedBook?.name ?: "核心词库",
                            fontSize = 13.sp,
                            color = p.textSecondary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                PillBadge(
                    text = "连续 ${state.summary.streak} 天",
                    containerColor = p.warmBg,
                    contentColor = p.accent,
                    iconRes = R.drawable.ic_ach_streak7,
                )
            }
        }

        if (daysLeft > 0) {
            val remaining = (state.mastery.total - state.mastery.mastered).coerceAtLeast(0)
            val perDay = ceil(remaining.toDouble() / daysLeft).toInt().coerceAtLeast(1)
            item {
                GlassCard(
                    cornerRadius = 18.dp,
                    containerColor = p.glassCard,
                    borderColor = p.glassStroke,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_event),
                            contentDescription = null,
                            tint = p.brand,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "${settings.examName.ifBlank { "考试倒计时" }} · 还剩 $daysLeft 天 · 建议每日 $perDay 词",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        item {
            HeroGradientCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "每日记忆引擎",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.heroSub,
                        )
                        Text(
                            text = "今日学习包",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.heroText,
                        )
                    }

                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier.size(72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val trackColor = Color.White.copy(alpha = 0.24f)
                        val ringColor = p.heroText
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 6.dp.toPx()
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
                            text = "${state.summary.todayAnswered}/${state.summary.dailyGoal}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.heroText,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                if (state.dailyPack.isEmpty) {
                    Text(
                        text = "今天没有新词，也没有到期复习",
                        fontSize = 13.sp,
                        color = p.heroSub,
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PillBadge(
                            text = "待复习 ${state.dailyPack.due.size}",
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = p.heroText,
                        )
                        PillBadge(
                            text = "错题 ${state.dailyPack.mistakes.size}",
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = p.heroText,
                        )
                        PillBadge(
                            text = "新词 ${state.dailyPack.fresh.size}",
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = p.heroText,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.18f), thickness = 1.dp)
                Spacer(Modifier.height(12.dp))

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
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF5BD08E)),
                        )
                        Text(
                            text = "已掌握 ${state.mastery.mastered} / ${state.mastery.total}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.heroSub,
                        )
                    }
                    Surface(
                        onClick = onStartDailyPack,
                        enabled = !state.dailyPack.isEmpty,
                        shape = RoundedCornerShape(50),
                        color = if (state.dailyPack.isEmpty) Color.White.copy(alpha = 0.35f) else Color.White,
                    ) {
                        Text(
                            text = if (state.dailyPack.isEmpty) "今日已完成" else "开始学习包 (${state.dailyPack.total})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.dailyPack.isEmpty) p.heroText else Color(0xFF18223C),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }

        if (state.books.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.books.forEach { book ->
                        val selected = book.id == state.selectedBook?.id
                        PillChoiceChip(
                            selected = selected,
                            label = "${book.name} · ${book.wordCount}",
                            onClick = { onSelectBook(book) },
                        )
                    }
                }
            }
        }

        item {
            val isBuiltin = state.selectedBook?.builtin != false
            val featuredModes = remember {
                listOf(
                    PracticeMode.FLASHCARD,
                    PracticeMode.CONFUSABLE,
                    PracticeMode.EN_ZH,
                    PracticeMode.ZH_EN_SPELL,
                )
            }
            var selectedGroup by remember {
                mutableStateOf(
                    if (state.selectedMode in featuredModes) PracticeModeGroup.FEATURED
                    else PracticeModeGroup.ALL,
                )
            }
            val visibleModes = remember(selectedGroup) {
                when (selectedGroup) {
                    PracticeModeGroup.FEATURED -> featuredModes
                    PracticeModeGroup.CHOICE -> listOf(
                        PracticeMode.EN_ZH,
                        PracticeMode.ZH_EN,
                        PracticeMode.LISTEN_ZH,
                        PracticeMode.CONFUSABLE,
                    )
                    PracticeModeGroup.SPELL -> listOf(
                        PracticeMode.ZH_EN_SPELL,
                        PracticeMode.LISTEN_SPELL,
                        PracticeMode.EX_SPELL,
                        PracticeMode.FORM,
                    )
                    PracticeModeGroup.ALL -> PracticeMode.entries
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "练习模式",
                    caption = "当前 · ${state.selectedMode.label}",
                    modifier = Modifier,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PracticeModeGroup.entries.forEach { group ->
                        val active = selectedGroup == group
                        val label = if (group == PracticeModeGroup.ALL) {
                            "${group.label} (${PracticeMode.entries.size})"
                        } else {
                            group.label
                        }
                        Surface(
                            onClick = { selectedGroup = group },
                            shape = RoundedCornerShape(50),
                            color = if (active) p.textPrimary else p.glassCard,
                            border = BorderStroke(1.dp, if (active) p.textPrimary else p.glassStroke),
                            shadowElevation = 0.dp,
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) p.surface else p.textSecondary,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                visibleModes.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { mode ->
                            val selected = mode == state.selectedMode
                            val noTts = mode.needsTts && !settings.ttsEnabled
                            val noRich = !isBuiltin && (mode == PracticeMode.EX_SPELL || mode == PracticeMode.FORM)
                            val disabled = noTts || noRich
                            Surface(
                                onClick = { onSelectMode(mode) },
                                enabled = !disabled,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) p.brandSoft else p.glassCard,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) p.brand else p.glassStroke,
                                ),
                                shadowElevation = 0.dp,
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(
                                                    when {
                                                        disabled -> p.surfaceVariant
                                                        selected -> p.brand
                                                        else -> p.surfaceVariant
                                                    },
                                                ),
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
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        if (selected) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_check_circle),
                                                contentDescription = "已选中",
                                                tint = p.brand,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = mode.label,
                                            fontSize = 15.sp,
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
                                            fontSize = 11.5.sp,
                                            color = p.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Column {
                SectionHeader(title = "题量与范围", caption = "词库共 $maxOrd 词")
                GlassCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val presets = listOf(10, 20, 30, 50)
                        val currentCount = countText.toIntOrNull()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            presets.forEach { preset ->
                                val selected = !customCountMode && currentCount == preset
                                PillChoiceChip(
                                    selected = selected,
                                    label = "$preset 词",
                                    onClick = {
                                        customCountMode = false
                                        countText = preset.toString()
                                    },
                                )
                            }
                            PillChoiceChip(
                                selected = customCountMode || currentCount !in presets,
                                label = "自定义",
                                onClick = { customCountMode = !customCountMode },
                            )
                        }

                        AnimatedVisibility(visible = customCountMode || currentCount !in presets) {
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
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = startText,
                                onValueChange = { startText = it.filter(Char::isDigit).take(5) },
                                label = { Text("起始序号 (1)") },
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
                                label = { Text("结束序号 ($maxOrd)") },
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "重复抽取练过的单词",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = p.textPrimary,
                                )
                                Text(
                                    text = "序号留空表示整本词库（1–$maxOrd）",
                                    fontSize = 12.sp,
                                    color = p.textSecondary,
                                )
                            }
                            Switch(checked = allowRepeat, onCheckedChange = { allowRepeat = it })
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    val count = (countText.toIntOrNull() ?: 20).coerceIn(1, 200)
                    val s = (startText.toIntOrNull() ?: 1).coerceIn(1, maxOrd)
                    val e = (endText.toIntOrNull() ?: maxOrd).coerceIn(s, maxOrd)
                    onStartPractice(count, s, e, allowRepeat)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(27.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.brand, contentColor = Color.White),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            ) {
                Text(
                    text = "开始练习 · ${state.selectedMode.label}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
