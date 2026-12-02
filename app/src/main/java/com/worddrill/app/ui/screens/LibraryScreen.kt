package com.worddrill.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.data.prefs.SettingsSnapshot
import com.worddrill.app.di.AppContainer
import com.worddrill.app.domain.model.Book
import com.worddrill.app.domain.model.Word
import com.worddrill.app.domain.text.Pos
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import com.worddrill.app.util.ApkDownloader
import com.worddrill.app.util.ExampleClient
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    container: AppContainer,
    state: MainUiState,
    settings: SettingsSnapshot,
    onSelectBook: (Book) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleStar: (Word) -> Unit,
    onOpenImport: () -> Unit,
    onPracticeWord: (Long) -> Unit,
    onRefreshAll: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val scope = rememberCoroutineScope()

    var selectedLetter by remember { mutableStateOf("") }
    var selectedPos by remember { mutableStateOf("") }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showManageDialog by remember { mutableStateOf(false) }
    var showRedeployConfirm by remember { mutableStateOf(false) }
    var storageLabel by remember { mutableStateOf("") }
    var detailWord by remember { mutableStateOf<Word?>(null) }
    var confusables by remember { mutableStateOf<List<Word>>(emptyList()) }
    var generatingExample by remember { mutableStateOf(false) }

    LaunchedEffect(detailWord?.id) {
        val w = detailWord ?: return@LaunchedEffect
        confusables = container.wordBookRepository.confusableWords(w.id)
    }

    val filteredWords = remember(state.libraryWords, selectedLetter, selectedPos) {
        state.libraryWords.filter { w ->
            val letterOk = selectedLetter.isEmpty() || w.text.startsWith(selectedLetter, ignoreCase = true)
            val posOk = selectedPos.isEmpty() || Pos.matchesFilter(w.pos, selectedPos)
            letterOk && posOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WordDrillDimens.ScreenPadding),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "词库",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
            )
            Row {
                IconButton(onClick = { showFilterSheet = true }) {
                    Icon(
                        painterResource(R.drawable.ic_filter),
                        "筛选",
                        tint = if (selectedLetter.isNotEmpty() || selectedPos.isNotEmpty()) p.brand else p.textPrimary,
                    )
                }
                IconButton(onClick = onOpenImport) {
                    Icon(painterResource(R.drawable.ic_cloud_upload), "导入词表", tint = p.textPrimary)
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            storageLabel = ApkDownloader.formatSize(container.backupRepository.storageBytes())
                            showManageDialog = true
                        }
                    },
                ) {
                    Icon(painterResource(R.drawable.ic_book), "词库管理", tint = p.textPrimary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = state.libraryQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(WordDrillDimens.RadiusSmall),
            placeholder = { Text("搜索单词或释义", color = p.textHint) },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = p.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = p.surface,
                unfocusedContainerColor = p.surface,
                focusedBorderColor = p.brand,
                unfocusedBorderColor = p.divider,
            ),
        )

        Spacer(Modifier.height(10.dp))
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
                    label = { Text("${book.name} · ${book.wordCount}") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = p.brandContainer,
                        selectedLabelColor = p.brandDark,
                    ),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(filteredWords, key = { it.id }) { word ->
                val ipa = word.phonetic(settings.accent)
                GlassCard(onClick = { detailWord = word }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = word.text,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = p.textPrimary,
                                )
                                if (ipa.isNotBlank()) {
                                    Text("/$ipa/", fontSize = 12.sp, color = p.textSecondary)
                                }
                            }
                            Text(
                                text = word.meaningWithPos,
                                fontSize = 13.sp,
                                color = p.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (word.hasPhrase) {
                                Text(
                                    text = "${word.phraseEn}  ${word.phraseZh}",
                                    fontSize = 11.sp,
                                    color = p.textHint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { onToggleStar(word) }) {
                            Icon(
                                painter = painterResource(
                                    if (word.starred) R.drawable.ic_star_filled else R.drawable.ic_star_outline,
                                ),
                                contentDescription = if (word.starred) "取消星标" else "星标",
                                tint = if (word.starred) p.star else p.textHint,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // 单词详情弹层
    detailWord?.let { w ->
        ModalBottomSheet(onDismissRequest = { detailWord = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(w.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        val us = w.phoneticUs
                        val uk = w.phoneticUk
                        if (us.isNotBlank() || uk.isNotBlank()) {
                            Text(
                                text = buildString {
                                    if (us.isNotBlank()) append("美 /$us/  ")
                                    if (uk.isNotBlank()) append("英 /$uk/")
                                }.trim(),
                                fontSize = 13.sp,
                                color = p.textSecondary,
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = { container.ttsManager.speakIgnoringToggle(w.text) }) {
                            Icon(painterResource(R.drawable.ic_volume_up), "发音", tint = p.brand)
                        }
                        IconButton(
                            onClick = {
                                onToggleStar(w)
                                detailWord = w.copy(starred = !w.starred)
                            },
                        ) {
                            Icon(
                                painterResource(if (w.starred) R.drawable.ic_star_filled else R.drawable.ic_star_outline),
                                "星标",
                                tint = if (w.starred) p.star else p.textSecondary,
                            )
                        }
                    }
                }

                Text(w.meaningWithPos, fontSize = 16.sp, color = p.textPrimary)

                if (w.hasPhrase) {
                    Text("固定搭配：${w.phraseEn}  ${w.phraseZh}", fontSize = 13.sp, color = p.textSecondary)
                }

                if (w.hasExample) {
                    GlassCard {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(w.exampleEn, fontSize = 13.sp, color = p.textPrimary)
                            if (w.exampleZh.isNotBlank()) Text(w.exampleZh, fontSize = 12.sp, color = p.textSecondary)
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            generatingExample = true
                            scope.launch {
                                runCatching {
                                    ExampleClient.fetch(container.settingsStore.smartParseUrls(), w.text, w.meaning)
                                }.onSuccess { ex ->
                                    container.wordBookRepository.setExample(w.id, ex.en, ex.zh)
                                    detailWord = w.copy(example = "${ex.en}||${ex.zh}")
                                    onRefreshAll()
                                }.onFailure { err ->
                                    onNotice("例句生成失败：${err.message}")
                                }
                                generatingExample = false
                            }
                        },
                        enabled = !generatingExample,
                    ) {
                        Text(if (generatingExample) "正在生成例句…" else "AI 生成双语例句")
                    }
                }

                if (confusables.isNotEmpty()) {
                    Text(
                        text = "易混词：" + confusables.joinToString(" · ") { "${it.text}(${it.meaning})" },
                        fontSize = 12.sp,
                        color = p.textHint,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                container.wordBookRepository.setBlocked(w.id, true)
                                detailWord = null
                                onRefreshAll()
                                onNotice("已屏蔽「${w.text}」")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("屏蔽")
                    }
                    Button(
                        onClick = {
                            detailWord = null
                            onPracticeWord(w.id)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("练这个词")
                    }
                }
            }
        }
    }

    // 多维筛选弹层
    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("筛选词表", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                Text("词性", fontSize = 13.sp, color = p.textSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("" to "全部", "n" to "名词", "v" to "动词", "adj" to "形容词", "adv" to "副词", "prep" to "介词")
                        .forEach { (key, label) ->
                            FilterChip(
                                selected = selectedPos == key,
                                onClick = { selectedPos = key },
                                label = { Text(label) },
                            )
                        }
                }
                Text("首字母", fontSize = 13.sp, color = p.textSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = selectedLetter == "",
                        onClick = { selectedLetter = "" },
                        label = { Text("全部") },
                    )
                    ('A'..'Z').forEach { ch ->
                        val s = ch.toString()
                        FilterChip(
                            selected = selectedLetter == s,
                            onClick = { selectedLetter = s },
                            label = { Text(s) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // 词库管理对话框
    if (showManageDialog) {
        AlertDialog(
            onDismissRequest = { showManageDialog = false },
            title = { Text("词库管理") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (storageLabel.isNotBlank()) {
                        Text("已用 $storageLabel · 数据保存在本机", fontSize = 12.sp, color = p.textSecondary)
                    }
                    state.books.forEach { b ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${b.name} (${b.wordCount})", fontSize = 13.sp, modifier = Modifier.weight(1f))
                            if (!b.builtin) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            container.wordBookRepository.deleteBook(b.id)
                                            onRefreshAll()
                                        }
                                    },
                                ) { Text("删除", color = p.wrong) }
                            } else {
                                Text("内置", fontSize = 11.sp, color = p.textHint)
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            showManageDialog = false
                            showRedeployConfirm = true
                        },
                    ) { Text("重新部署内置词库") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showManageDialog = false }) { Text("关闭") }
            },
        )
    }

    if (showRedeployConfirm) {
        AlertDialog(
            onDismissRequest = { showRedeployConfirm = false },
            title = { Text("重新部署内置词库") },
            text = { Text("将按最新词表重建「高中 3500 词」与「大学英语四级」，尽量保留星标、错题与复习进度；自建词库不受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRedeployConfirm = false
                        scope.launch {
                            val msg = container.wordBookRepository.redeployBuiltinBooks()
                            onRefreshAll()
                            onNotice(msg)
                        }
                    },
                ) { Text("确认重建") }
            },
            dismissButton = {
                TextButton(onClick = { showRedeployConfirm = false }) { Text("取消") }
            },
        )
    }
}
