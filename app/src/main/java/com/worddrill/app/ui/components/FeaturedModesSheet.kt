package com.worddrill.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.ui.theme.WordDrillThemeTokens

/**
 * 首页「精选」模式自定义弹窗：
 * 至少保留 1 个、最多全部 12 个；支持按顺序上移/下移微调及一键恢复默认。
 */
@Composable
fun FeaturedModesSheet(
    current: List<PracticeMode>,
    onDismiss: () -> Unit,
    onSave: (List<PracticeMode>) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    var selected by remember(current) {
        mutableStateOf(current.ifEmpty { SettingsStore.DEFAULT_FEATURED_MODES })
    }
    val unselected = remember(selected) {
        PracticeMode.entries.filter { it !in selected }
    }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "自定义精选模式",
        subtitle = "至少保留 1 个 · 可调整首页精选网格展示顺序",
        trailingHeader = {
            TextButton(
                onClick = { selected = SettingsStore.DEFAULT_FEATURED_MODES },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "恢复默认",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.brand,
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 430.dp)
                .verticalScroll(rememberScrollState())
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "已选精选（${selected.size}）",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.textSecondary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                selected.forEachIndexed { index, mode ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = p.brandSoft.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, p.brand.copy(alpha = 0.25f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.brand,
                                modifier = Modifier.width(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = p.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = mode.shortHint,
                                    fontSize = 11.sp,
                                    color = p.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MiniActionPill(
                                    label = "↑",
                                    enabled = index > 0,
                                    onClick = {
                                        val next = selected.toMutableList()
                                        val tmp = next[index - 1]
                                        next[index - 1] = next[index]
                                        next[index] = tmp
                                        selected = next
                                    },
                                )
                                MiniActionPill(
                                    label = "↓",
                                    enabled = index < selected.lastIndex,
                                    onClick = {
                                        val next = selected.toMutableList()
                                        val tmp = next[index + 1]
                                        next[index + 1] = next[index]
                                        next[index] = tmp
                                        selected = next
                                    },
                                )
                                MiniActionPill(
                                    label = "移除",
                                    enabled = selected.size > 1,
                                    accent = true,
                                    onClick = {
                                        if (selected.size > 1) {
                                            selected = selected.filterNot { it == mode }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (unselected.isNotEmpty()) {
                Spacer(Modifier.size(2.dp))
                Text(
                    text = "点击添加到精选（${unselected.size}）",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.textSecondary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    unselected.forEach { mode ->
                        Surface(
                            onClick = { selected = selected + mode },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = p.surfaceContainer,
                            border = BorderStroke(1.dp, p.divider),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.label,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = p.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = mode.shortHint,
                                        fontSize = 11.sp,
                                        color = p.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = "添加",
                                    tint = p.textHint,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        SheetActionRow(
            dismissLabel = "取消",
            onDismiss = onDismiss,
            confirmLabel = "保存 (${selected.size})",
            confirmEnabled = selected.isNotEmpty(),
            onConfirm = {
                onSave(selected)
                onDismiss()
            },
        )
    }
}

@Composable
private fun MiniActionPill(
    label: String,
    enabled: Boolean,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = when {
            !enabled -> p.surfaceVariant.copy(alpha = 0.5f)
            accent -> p.wrongSoft
            else -> p.surface
        },
        border = BorderStroke(1.dp, if (enabled) p.divider else p.divider.copy(alpha = 0.5f)),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> p.textHint
                accent -> p.wrong
                else -> p.textPrimary
            },
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
        )
    }
}
