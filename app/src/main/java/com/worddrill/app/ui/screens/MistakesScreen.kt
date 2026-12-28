package com.worddrill.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.data.repo.ReviewRepository
import com.worddrill.app.di.AppContainer
import com.worddrill.app.domain.model.CsvFormat
import com.worddrill.app.domain.model.MistakeItem
import com.worddrill.app.domain.model.MistakeSort
import com.worddrill.app.domain.model.Word
import com.worddrill.app.ui.components.AppBottomSheet
import com.worddrill.app.ui.components.AppConfirmSheet
import com.worddrill.app.ui.components.FrostedCircleButton
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.PillBadge
import com.worddrill.app.ui.components.PillChoiceChip
import com.worddrill.app.ui.components.SheetOptionCard
import com.worddrill.app.ui.components.SubScreenTopBar
import com.worddrill.app.ui.components.WordNoteBanner
import com.worddrill.app.ui.components.WordNoteDialog
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import kotlinx.coroutines.launch

private enum class MistakeStatusFilter(val label: String) {
    ALL("全部"),
    ACTIVE("待巩固"),
    CONSOLIDATED("已巩固"),
}

@Composable
fun MistakesScreen(
    container: AppContainer,
    bookId: Long,
    keepMistakesPermanently: Boolean,
    onBack: () -> Unit,
    onPracticeWords: (LongArray) -> Unit,
    onNotice: (String) -> Unit,
    onUndoableNotice: (message: String, actionLabel: String, onAction: () -> Unit) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = container.settingsStore.snapshot().accent
    val ttsEnabled = container.settingsStore.snapshot().ttsEnabled
    var sort by remember { mutableStateOf(MistakeSort.RECENT) }
    var statusFilter by remember { mutableStateOf(MistakeStatusFilter.ALL) }
    var items by remember { mutableStateOf<List<MistakeItem>>(emptyList()) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }
    var detailItem by remember { mutableStateOf<MistakeItem?>(null) }
    var editingNoteWord by remember { mutableStateOf<Word?>(null) }
    var pendingCsv by remember { mutableStateOf("") }

    fun reload() {
        scope.launch {
            items = container.reviewRepository.mistakes(bookId, sort)
        }
    }

    LaunchedEffect(bookId, sort) {
        reload()
    }

    val activeCount = remember(items) {
        items.count { it.streak < ReviewRepository.MISTAKE_STREAK_TO_CLEAR }
    }
    val consolidatedCount = items.size - activeCount
    val visibleItems = remember(items, statusFilter) {
        when (statusFilter) {
            MistakeStatusFilter.ALL -> items
            MistakeStatusFilter.ACTIVE -> items.filter { it.streak < ReviewRepository.MISTAKE_STREAK_TO_CLEAR }
            MistakeStatusFilter.CONSOLIDATED -> items.filter { it.streak >= ReviewRepository.MISTAKE_STREAK_TO_CLEAR }
        }
    }

    fun removeWithUndo(item: MistakeItem) {
        scope.launch {
            container.reviewRepository.removeMistake(item.word.id)
            reload()
            onUndoableNotice("已移出「${item.word.text}」", "撤销") {
                scope.launch {
                    container.reviewRepository.restoreMistake(
                        wordId = item.word.id,
                        mode = item.mode,
                        wrong = item.wrongCount,
                        lastAt = item.lastAt,
                        streak = item.streak,
                    )
                    reload()
                }
            }
        }
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri == null || pendingCsv.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val out = requireNotNull(context.contentResolver.openOutputStream(uri)) { "无法写入目标文件" }
                out.use { stream ->
                    stream.write(pendingCsv.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onNotice("已导出 ${items.size} 个错题")
            }.onFailure {
                onNotice("导出失败：${it.message}")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WordDrillDimens.ScreenPadding)
            .animateContentSize(),
    ) {
        SubScreenTopBar(
            title = "错题本 (${items.size})",
            onBack = onBack,
            trailing = if (items.isNotEmpty()) {
                {
                    Row {
                        TextButton(onClick = { showCsvDialog = true }) { Text("导出 CSV") }
                        TextButton(onClick = { showClearDialog = true }) { Text("清空", color = p.wrong) }
                    }
                }
            } else null,
        )

        if (items.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MistakeStatusFilter.entries.forEach { f ->
                    val count = when (f) {
                        MistakeStatusFilter.ALL -> items.size
                        MistakeStatusFilter.ACTIVE -> activeCount
                        MistakeStatusFilter.CONSOLIDATED -> consolidatedCount
                    }
                    PillChoiceChip(
                        selected = statusFilter == f,
                        label = "${f.label} ($count)",
                        onClick = { statusFilter = f },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MistakeSort.entries.forEach { option ->
                PillChoiceChip(
                    selected = sort == option,
                    label = option.label,
                    onClick = { sort = option },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        if (visibleItems.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = when {
                        items.isEmpty() -> "暂无错题"
                        statusFilter == MistakeStatusFilter.ACTIVE -> "所有错题均已巩固"
                        else -> "暂无已巩固错题"
                    },
                    color = p.textSecondary,
                    fontSize = 15.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleItems, key = { it.word.id }) { item ->
                    val consolidated = item.streak >= ReviewRepository.MISTAKE_STREAK_TO_CLEAR
                    GlassCard(
                        modifier = Modifier.animateItem(),
                        onClick = { detailItem = item },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Text(
                                        text = item.word.text,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = p.textPrimary,
                                    )
                                    PillBadge(
                                        text = if (consolidated) "已巩固" else "待巩固",
                                        containerColor = if (consolidated) p.correctBg else p.wrongBg,
                                        contentColor = if (consolidated) p.correct else p.wrong,
                                    )
                                }
                                Text(
                                    text = item.word.meaningWithPos,
                                    fontSize = 13.sp,
                                    color = p.textSecondary,
                                )
                                Text(
                                    text = if (keepMistakesPermanently) {
                                        "错 ${item.wrongCount} 次 · 已连对 ${item.streak} 次 · 永久保留"
                                    } else {
                                        "错 ${item.wrongCount} 次 · 已连对 ${item.streak}/${ReviewRepository.MISTAKE_STREAK_TO_CLEAR} 次 · Lv.${item.level}"
                                    },
                                    fontSize = 11.sp,
                                    color = p.textHint,
                                )
                            }
                            TextButton(onClick = { removeWithUndo(item) }) {
                                Text("移出", color = p.textSecondary)
                            }
                        }
                    }
                }
            }

            val ctaLabel = when (statusFilter) {
                MistakeStatusFilter.ALL -> "练习错题 (${visibleItems.size})"
                MistakeStatusFilter.ACTIVE -> "练习待巩固 (${visibleItems.size})"
                MistakeStatusFilter.CONSOLIDATED -> "重刷已巩固 (${visibleItems.size})"
            }
            Button(
                onClick = { onPracticeWords(visibleItems.map { it.word.id }.toLongArray()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .height(50.dp),
                shape = RoundedCornerShape(25.dp),
            ) {
                Text(ctaLabel)
            }
        }
    }

    detailItem?.let { item ->
        val w = item.word
        val ipa = w.phonetic(accent)
        val consolidated = item.streak >= ReviewRepository.MISTAKE_STREAK_TO_CLEAR
        AppBottomSheet(
            onDismissRequest = { detailItem = null },
            title = w.text,
            subtitle = if (ipa.isNotBlank()) "/$ipa/ · ${w.meaningWithPos}" else w.meaningWithPos,
            trailingHeader = if (ttsEnabled) {
                {
                    FrostedCircleButton(
                        iconRes = R.drawable.ic_volume_up,
                        contentDescription = "朗读",
                        onClick = { container.ttsManager.speak(w.text) },
                        tint = p.brand,
                    )
                }
            } else null,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillBadge(
                    text = if (consolidated) "已巩固" else "待巩固",
                    containerColor = if (consolidated) p.correctBg else p.wrongBg,
                    contentColor = if (consolidated) p.correct else p.wrong,
                )
                PillBadge(
                    text = "错 ${item.wrongCount} 次 · 连对 ${item.streak} 次",
                    containerColor = p.surfaceVariant,
                    contentColor = p.textSecondary,
                )
                if (keepMistakesPermanently) {
                    PillBadge("永久保留", p.brandSoft, p.brand)
                }
            }
            if (w.hasPhrase) {
                PillBadge(
                    text = "搭配：${w.phraseEn} ${w.phraseZh}",
                    containerColor = p.brandSoft,
                    contentColor = p.brand,
                )
            }
            if (w.hasExample) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(12.dp))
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
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(w.exampleEn, fontSize = 13.sp, color = p.textPrimary)
                        if (w.exampleZh.isNotBlank()) {
                            Text(w.exampleZh, fontSize = 12.sp, color = p.textSecondary)
                        }
                    }
                }
            }
            WordNoteBanner(
                note = w.note,
                onEdit = { editingNoteWord = w },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        detailItem = null
                        removeWithUndo(item)
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(23.dp),
                ) {
                    Text("移出错题本", color = p.wrong)
                }
                Button(
                    onClick = {
                        detailItem = null
                        onPracticeWords(longArrayOf(w.id))
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(23.dp),
                ) {
                    Text("单独练习")
                }
            }
        }
    }

    editingNoteWord?.let { w ->
        WordNoteDialog(
            word = w,
            initialNote = w.note,
            onDismiss = { editingNoteWord = null },
            onSave = { nextNote ->
                val trimmed = nextNote.trim()
                editingNoteWord = null
                scope.launch {
                    container.wordBookRepository.setNote(w.id, trimmed)
                    if (detailItem?.word?.id == w.id) {
                        detailItem = detailItem?.copy(word = detailItem!!.word.copy(note = trimmed))
                    }
                    reload()
                    onNotice(if (trimmed.isEmpty()) "已清空笔记" else "已保存笔记")
                }
            },
        )
    }

    if (showClearDialog) {
        AppConfirmSheet(
            title = "清空错题本",
            message = "删除当前词库的错题记录，单词与复习进度不受影响。",
            confirmLabel = "确认清空",
            destructive = true,
            onDismiss = { showClearDialog = false },
            onConfirm = {
                showClearDialog = false
                scope.launch {
                    container.reviewRepository.clearMistakes(bookId)
                    reload()
                }
            },
        )
    }

    if (showCsvDialog) {
        AppBottomSheet(
            onDismissRequest = { showCsvDialog = false },
            title = "导出 CSV 版式",
            subtitle = "选择适合的表格字段格式",
        ) {
            CsvFormat.entries.forEach { fmt ->
                SheetOptionCard(
                    title = fmt.label,
                    selected = false,
                    onClick = {
                        showCsvDialog = false
                        scope.launch {
                            pendingCsv = container.backupRepository.mistakesCsv(bookId, fmt)
                            saveCsvLauncher.launch("worddrill-mistakes.csv")
                        }
                    },
                )
            }
        }
    }
}
