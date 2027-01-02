package com.worddrill.app.ui.next

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.worddrill.app.domain.next.NextCatalog
import com.worddrill.app.domain.next.NextWord
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import kotlin.math.roundToInt

private val linkTokens = Regex("[A-Za-z]+(?:['’-][A-Za-z]+)*")

private data class NextWordLink(val start: Int, val end: Int, val word: NextWord)

/**
 * 英文释义内可点击词条：在全部 Next 词库（优先当前词书，其次其余词书，含词形变化）内匹配，
 * 带浅色下划线，点击弹出 WordDrill 风格气泡预览，可跳转词条详情。
 */
@Composable
fun NextLinkedDefinition(
    definition: String,
    ownerWordId: String,
    catalog: NextCatalog,
    onOpenWord: (NextWord) -> Unit,
    modifier: Modifier = Modifier,
    lookupCatalogs: List<NextCatalog> = listOf(catalog),
    style: TextStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
) {
    val p = WordDrillThemeTokens.palette
    val catalogs = remember(catalog, lookupCatalogs) {
        if (lookupCatalogs.isEmpty()) listOf(catalog) else lookupCatalogs
    }
    val ownerHeadword = remember(ownerWordId, catalogs) {
        catalogs.firstNotNullOfOrNull { it.wordsById[ownerWordId]?.word }
    }
    val links = remember(definition, ownerWordId, ownerHeadword, catalogs) {
        linkTokens.findAll(definition).mapNotNull { match ->
            val word = catalogs.firstNotNullOfOrNull { it.findWord(match.value) }
                ?.takeUnless { w ->
                    w.id == ownerWordId ||
                        (ownerHeadword != null && w.word.equals(ownerHeadword, ignoreCase = true))
                }
            word?.let { NextWordLink(match.range.first, match.range.last + 1, it) }
        }.toList()
    }
    var selected by remember { mutableStateOf<NextWordLink?>(null) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val underline = p.brand.copy(alpha = 0.45f)

    val text = remember(definition, links) {
        buildAnnotatedString {
            var end = 0
            links.forEach { link ->
                append(definition.substring(end, link.start))
                withLink(LinkAnnotation.Clickable(link.word.id, linkInteractionListener = { selected = link })) {
                    append(definition.substring(link.start, link.end))
                }
                end = link.end
            }
            append(definition.substring(end))
        }
    }

    Box(modifier = modifier) {
        Text(
            text = text,
            style = style.copy(color = p.textPrimary),
            onTextLayout = { layout = it },
            modifier = Modifier.drawWithContent {
                drawContent()
                layout?.let { textLayout ->
                    links.forEach { link ->
                        (link.start until link.end).groupBy(textLayout::getLineForOffset).forEach { (line, offsets) ->
                            val bounds = offsets.map(textLayout::getBoundingBox)
                            val y = textLayout.getLineBaseline(line) + 2.dp.toPx()
                            drawLine(
                                color = underline,
                                start = Offset(bounds.minOf { it.left }, y),
                                end = Offset(bounds.maxOf { it.right }, y),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                    }
                }
            },
        )
        selected?.let { link ->
            layout?.let { textLayout ->
                val first = textLayout.getBoundingBox(link.start)
                val last = textLayout.getBoundingBox(link.end - 1)
                val anchor = if (textLayout.getLineForOffset(link.start) == textLayout.getLineForOffset(link.end - 1)) {
                    Rect(minOf(first.left, last.left), first.top, maxOf(first.right, last.right), first.bottom)
                } else {
                    first
                }
                NextWordPreviewPopup(
                    word = link.word,
                    anchor = anchor,
                    onDismiss = { selected = null },
                    onOpen = {
                        selected = null
                        onOpenWord(link.word)
                    },
                )
            }
        }
    }
}

@Composable
private fun NextWordPreviewPopup(
    word: NextWord,
    anchor: Rect,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val margin = with(LocalDensity.current) { 8.dp.roundToPx() }
    val position = remember(anchor, margin) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
                val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)
                val x = anchorBounds.left + anchor.center.x.roundToInt() - popupContentSize.width / 2
                val above = anchorBounds.top + anchor.top.roundToInt() - popupContentSize.height - margin
                val below = anchorBounds.top + anchor.bottom.roundToInt() + margin
                val y = if (above >= margin) above else below
                return IntOffset(x.coerceIn(margin, maxX), y.coerceIn(margin, maxY))
            }
        }
    }

    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = Modifier.widthIn(min = 210.dp, max = 300.dp),
            shape = RoundedCornerShape(18.dp),
            color = p.glassDialog,
            border = BorderStroke(1.dp, p.glassStroke),
            shadowElevation = 8.dp,
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = word.word,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary,
                    )
                    if (word.cefrLevel.isNotBlank()) {
                        Text(
                            text = word.cefrLevel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.brand,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .heightIn(max = 150.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    word.senses.forEach { sense ->
                        val text = sense.definitionEn?.takeIf { it.isNotBlank() } ?: sense.definitionZh
                        Text(
                            text = "${sense.partOfSpeech} $text",
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            color = p.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    val en = LocalNextEnglishUi.current
                    TextButton(onClick = onOpen) {
                        Text(nextText(en, "查看词条", "View Entry"), color = p.brand, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
