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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.data.prefs.SettingsSnapshot
import com.worddrill.app.domain.model.Book
import com.worddrill.app.domain.model.Word
import com.worddrill.app.ui.MainUiState
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens

@Composable
fun LibraryScreen(
    state: MainUiState,
    settings: SettingsSnapshot,
    onSelectBook: (Book) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleStar: (Word) -> Unit,
) {
    val p = WordDrillThemeTokens.palette

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WordDrillDimens.ScreenPadding),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = "词库",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = p.textPrimary,
        )
        Spacer(Modifier.height(12.dp))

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
            items(state.libraryWords, key = { it.id }) { word ->
                val ipa = word.phonetic(settings.accent)
                GlassCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleStar(word) }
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
                                    Text(
                                        text = "/$ipa/",
                                        fontSize = 12.sp,
                                        color = p.textSecondary,
                                    )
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
}
