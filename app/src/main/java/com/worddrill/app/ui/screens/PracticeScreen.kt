package com.worddrill.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.data.prefs.SettingsSnapshot
import com.worddrill.app.domain.model.Book
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.scheduler.ReviewScheduler
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.HeroGradientCard
import com.worddrill.app.ui.components.IconTile
import com.worddrill.app.ui.components.SectionHeader
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import kotlin.math.ceil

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
    val progress = (state.summary.todayAnswered.toFloat() / state.summary.dailyGoal.coerceAtLeast(1))
        .coerceIn(0f, 1f)
    val maxOrd = (state.selectedBook?.wordCount ?: 100).coerceAtLeast(1)
    var countText by remember { mutableStateOf("20") }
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
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(WordDrillDimens.CardGap),
    ) {
        item {
            Text(
                text = "单词练习",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
                letterSpacing = (-0.3).sp,
            )
        }

        if (daysLeft > 0) {
            val remaining = (state.mastery.total - state.mastery.mastered).coerceAtLeast(0)
            val perDay = ceil(remaining.toDouble() / daysLeft).toInt().coerceAtLeast(1)
            item {
                GlassCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "${settings.examName.ifBlank { "考试倒计时" }} · 还剩 $daysLeft 天",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.accent,
                            )
                            Text(
                                text = "未掌握 $remaining 词，建议每日至少推进 $perDay 词",
                                fontSize = 12.sp,
                                color = p.textSecondary,
                            )
                        }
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
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "今日学习包",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.heroText,
                        )
                        Text(
                            text = if (state.dailyPack.isEmpty) {
                                "今天没有新词，也没有到期复习"
                            } else {
                                "复习 ${state.dailyPack.due.size} · 错题 ${state.dailyPack.mistakes.size} · 新词 ${state.dailyPack.fresh.size}"
                            },
                            fontSize = 13.sp,
                            color = p.heroSub,
                        )
                    }
                    Text(
                        text = "${state.summary.todayAnswered}/${state.summary.dailyGoal}",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.heroText,
                    )
                }

                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = p.heroText,
                    trackColor = p.heroText.copy(alpha = 0.24f),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "连续 ${state.summary.streak} 天 · 掌握 ${state.mastery.mastered}/${state.mastery.total}",
                        fontSize = 12.sp,
                        color = p.heroSub,
                    )
                    FilledTonalButton(
                        onClick = onStartDailyPack,
                        enabled = !state.dailyPack.isEmpty,
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = p.surface,
                            contentColor = p.brand,
                        ),
                    ) {
                        Text(
                            text = if (state.dailyPack.isEmpty) "今日已完成" else "开始学习包 (${state.dailyPack.total})",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (state.books.isNotEmpty()) {
            item {
                Column {
                    SectionHeader(title = "当前词库")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.books.forEach { book ->
                            val selected = book.id == state.selectedBook?.id
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectBook(book) },
                                label = { Text("${book.name} (${book.wordCount})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = p.brandContainer,
                                    selectedLabelColor = p.brandDark,
                                ),
                            )
                        }
                    }
                }
            }
        }

        item {
            val isBuiltin = state.selectedBook?.builtin != false
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "练习题型")
                PracticeMode.entries.chunked(2).forEach { pair ->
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
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(WordDrillDimens.RadiusSmall))
                                    .clickable(enabled = !disabled) { onSelectMode(mode) },
                                shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                                color = if (selected) p.brandSoft else p.glassCard,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) p.brand else p.glassStroke,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconTile(
                                        iconRes = if (mode.needsTts) R.drawable.ic_volume_up else R.drawable.ic_sparkle,
                                        tint = if (selected) p.brand else p.textSecondary,
                                        containerColor = if (selected) p.brandContainer else p.surfaceVariant,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = mode.label,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (disabled) p.textHint else p.textPrimary,
                                        )
                                        Text(
                                            text = when {
                                                noTts -> "需开启单词朗读"
                                                noRich -> "自建词库暂不支持"
                                                else -> mode.subtitle
                                            },
                                            fontSize = 11.sp,
                                            color = p.textSecondary,
                                            maxLines = 2,
                                            lineHeight = 14.sp,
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
                SectionHeader(title = "题量与范围")
                GlassCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = countText,
                                onValueChange = { countText = it.filter(Char::isDigit).take(3) },
                                label = { Text("每次题量(1-200)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                            )
                            OutlinedTextField(
                                value = startText,
                                onValueChange = { startText = it.filter(Char::isDigit).take(5) },
                                label = { Text("起始序号") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                            )
                            OutlinedTextField(
                                value = endText,
                                onValueChange = { endText = it.filter(Char::isDigit).take(5) },
                                label = { Text("结束序号") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("重复抽取练过的单词", fontSize = 14.sp, color = p.textPrimary)
                                Text("留空序号范围表示整本词库（1–$maxOrd）", fontSize = 11.sp, color = p.textSecondary)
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
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
            ) {
                Text(
                    text = "开始练习 · ${state.selectedMode.label}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
