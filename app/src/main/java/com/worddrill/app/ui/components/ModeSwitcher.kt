package com.worddrill.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.worddrill.app.domain.next.AppMode
import com.worddrill.app.ui.next.LocalNextEnglishUi
import com.worddrill.app.ui.next.nextText
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens

private val NextHeroStart = Color(0xFF0A1020)
private val NextHeroMid = Color(0xFF10203A)
private val NextHeroEnd = Color(0xFF0D354A)
private val NextAccentCyan = Color(0xFF38BDF8)
private val NextAccentIndigo = Color(0xFF818CF8)
private val NextAccentGlow = Color(0x3338BDF8)
private val NextAccentVioletGlow = Color(0x286366F1)

/**
 * 极简几何折线 / 光棱标矢量图标（Linear / Codex 风格）：
 * 左侧精准菱形光棱 + 右侧锐利前向折线，统一用于 Next 顶栏、引导页与模式切换。
 */
@Composable
fun NextBrandIcon(
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    primaryColor: Color = NextAccentCyan,
    secondaryColor: Color = NextAccentIndigo,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.13f).coerceAtLeast(1.35.dp.toPx())
        val prismBrush = Brush.linearGradient(
            colors = listOf(primaryColor, secondaryColor),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        )
        // 左侧几何菱形光棱
        val prism = Path().apply {
            moveTo(w * 0.34f, h * 0.16f)
            lineTo(w * 0.56f, h * 0.50f)
            lineTo(w * 0.34f, h * 0.84f)
            lineTo(w * 0.12f, h * 0.50f)
            close()
        }
        drawPath(
            path = prism,
            brush = prismBrush,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // 菱形内微光星核
        drawCircle(
            color = primaryColor,
            radius = (w * 0.085f).coerceAtLeast(1.dp.toPx()),
            center = Offset(w * 0.34f, h * 0.50f),
        )
        // 右侧极简前向折线（象征 Next 进阶）
        val chevron = Path().apply {
            moveTo(w * 0.63f, h * 0.24f)
            lineTo(w * 0.88f, h * 0.50f)
            lineTo(w * 0.63f, h * 0.76f)
        }
        drawPath(
            path = chevron,
            brush = prismBrush,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * 轻质感渐变细描边 Next 品牌徽章胶囊（替代旧的纯黑底文字方框）。
 */
@Composable
fun NextBrandPill(
    text: String = "NEXT",
    modifier: Modifier = Modifier,
    darkSurface: Boolean = false,
) {
    val p = WordDrillThemeTokens.palette
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            NextAccentCyan.copy(alpha = if (darkSurface) 0.58f else 0.62f),
            NextAccentIndigo.copy(alpha = if (darkSurface) 0.44f else 0.42f),
        ),
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (darkSurface) Color(0xFF0E1D34).copy(alpha = 0.86f) else NextHeroMid.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, borderBrush),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            NextBrandIcon(size = 13.dp)
            Text(
                text = text,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = Color(0xFFE0F2FE),
            )
        }
    }
}

/**
 * 「我的」标题右侧的下拉模式切换器（类似 ChatGPT ↔ Codex 的文字 + 箭头下拉风格），
 * 点击后弹出自绘 WordDrill 玻璃质感下拉面板，顶部附带双模式说明，下方为双模式详情选项。
 */
@Composable
fun AppModeDropdownTrigger(
    currentMode: AppMode,
    onSelectMode: (AppMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isNext = currentMode == AppMode.NEXT
    var expanded by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }

    val triggerBg by animateColorAsState(
        targetValue = if (isNext) NextHeroMid else p.glassCard,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeDropdownBg",
    )
    val triggerBorder by animateColorAsState(
        targetValue = when {
            expanded && isNext -> NextAccentCyan.copy(alpha = 0.78f)
            expanded -> p.brand.copy(alpha = 0.55f)
            isNext -> NextAccentCyan.copy(alpha = 0.45f)
            else -> p.glassStroke
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeDropdownBorder",
    )
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "modeDropdownArrow",
    )

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier.pressScale(interaction, 0.95f),
            shape = RoundedCornerShape(999.dp),
            color = triggerBg,
            border = BorderStroke(1.dp, triggerBorder),
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                expanded = !expanded
            },
            interactionSource = interaction,
        ) {
            Row(
                modifier = Modifier.padding(start = 11.dp, end = 9.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isNext) {
                    NextBrandIcon(size = 14.dp)
                } else {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(p.brand),
                    )
                }
                val en = LocalNextEnglishUi.current
                Text(
                    text = if (isNext) nextText(en, "Next 模式", "Next Mode") else nextText(en, "标准模式", "Standard"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isNext) Color(0xFFE0F2FE) else p.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
                Canvas(
                    modifier = Modifier
                        .size(13.dp)
                        .graphicsLayer { rotationZ = arrowRotation },
                ) {
                    val strokeColor = if (isNext) NextAccentCyan.copy(alpha = 0.9f) else p.textSecondary
                    val path = Path().apply {
                        moveTo(size.width * 0.22f, size.height * 0.36f)
                        lineTo(size.width * 0.50f, size.height * 0.66f)
                        lineTo(size.width * 0.78f, size.height * 0.36f)
                    }
                    drawPath(
                        path = path,
                        color = strokeColor,
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }

        if (expanded) {
            val yOffsetPx = with(density) { 42.dp.roundToPx() }
            val xOffsetPx = with(density) { (-56).dp.roundToPx() }
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(xOffsetPx, yOffsetPx),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
                AnimatedVisibility(
                    visibleState = visibleState,
                    enter = fadeIn(tween(150)) + expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium),
                    ),
                    exit = fadeOut(tween(100)) + shrinkVertically(shrinkTowards = Alignment.Top),
                ) {
                    Surface(
                        modifier = Modifier
                            .widthIn(min = 286.dp, max = 332.dp)
                            .padding(top = 4.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.glassStroke),
                        shadowElevation = 16.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(12.dp)
                                .selectableGroup(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val en = LocalNextEnglishUi.current
                                Text(
                                    text = nextText(en, "切换模式", "Switch Mode"),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.textPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Text(
                                    text = nextText(en, "数据独立 · 云同步互通", "Isolated · Cloud Synced"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = p.textHint,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val en = LocalNextEnglishUi.current
                                ModeVisualPortraitCard(
                                    title = nextText(en, "标准模式", "Standard"),
                                    subtitle = nextText(en, "中文释义 · 经典全题型", "CN defs · Classic drills"),
                                    selected = !isNext,
                                    accentColor = p.brand,
                                    selectedBg = p.brandContainer.copy(alpha = 0.36f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    illustration = { StandardModeSchematic(accent = p.brand, surfaceTint = p.surfaceVariant) },
                                    onClick = {
                                        if (currentMode != AppMode.STANDARD) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectMode(AppMode.STANDARD)
                                        }
                                        expanded = false
                                    },
                                )
                                ModeVisualPortraitCard(
                                    title = nextText(en, "Next 模式", "Next Mode"),
                                    subtitle = nextText(en, "英英释义 · 0–7 级义项", "EN defs · L0–L7 senses"),
                                    selected = isNext,
                                    accentColor = NextAccentCyan,
                                    selectedBg = NextHeroMid.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    illustration = { NextModeSchematic() },
                                    onClick = {
                                        if (currentMode != AppMode.NEXT) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectMode(AppMode.NEXT)
                                        }
                                        expanded = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeVisualPortraitCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    accentColor: Color,
    selectedBg: Color,
    illustration: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    val border by animateColorAsState(
        targetValue = if (selected) accentColor else p.divider,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeVisualCardBorder",
    )
    val bg by animateColorAsState(
        targetValue = if (selected) selectedBg else p.surfaceVariant.copy(alpha = 0.45f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeVisualCardBg",
    )
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(11.dp)),
            ) {
                illustration()
                // 右上角选中态圆环
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(if (selected) accentColor else Color.Black.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                )
                Text(
                    text = subtitle,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = p.textSecondary,
                )
            }
        }
    }
}

/** 标准模式竖版微缩示意图：浅色卡片 + 单词栏 + 四选一中文释义块 */
@Composable
private fun StandardModeSchematic(
    accent: Color,
    surfaceTint: Color,
) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(surfaceTint.copy(alpha = 0.95f), accent.copy(alpha = 0.14f)),
                ),
            ),
    ) {
        val w = size.width
        val h = size.height
        val pad = w * 0.10f
        // 顶部单词条
        drawRoundRect(
            color = accent.copy(alpha = 0.85f),
            topLeft = Offset(pad, h * 0.16f),
            size = Size(w * 0.44f, h * 0.13f),
            cornerRadius = CornerRadius(h * 0.06f),
        )
        // 音标小条
        drawRoundRect(
            color = accent.copy(alpha = 0.28f),
            topLeft = Offset(pad, h * 0.34f),
            size = Size(w * 0.28f, h * 0.07f),
            cornerRadius = CornerRadius(h * 0.04f),
        )
        // 2×2 经典中文四选一选项格
        val cellW = (w - pad * 2f - w * 0.06f) / 2f
        val cellH = h * 0.18f
        val startY = h * 0.50f
        for (row in 0..1) {
            for (col in 0..1) {
                val x = pad + col * (cellW + w * 0.06f)
                val y = startY + row * (cellH + h * 0.07f)
                val isHighlight = row == 0 && col == 0
                drawRoundRect(
                    color = if (isHighlight) accent.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.72f),
                    topLeft = Offset(x, y),
                    size = Size(cellW, cellH),
                    cornerRadius = CornerRadius(h * 0.06f),
                )
                drawRoundRect(
                    color = if (isHighlight) accent else accent.copy(alpha = 0.28f),
                    topLeft = Offset(x + cellW * 0.14f, y + cellH * 0.36f),
                    size = Size(cellW * (if (isHighlight) 0.65f else 0.52f), cellH * 0.28f),
                    cornerRadius = CornerRadius(h * 0.03f),
                )
            }
        }
    }
}

/** Next 模式竖版微缩示意图：深邃科技渐变 + 光棱标 + 英英划线释义 + 0–7 级义项进度条 */
@Composable
private fun NextModeSchematic() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(NextHeroStart, NextHeroMid, NextHeroEnd),
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pad = w * 0.10f
            // 右上青蓝微光
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(NextAccentCyan.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(w * 0.85f, h * 0.18f),
                    radius = w * 0.55f,
                ),
                radius = w * 0.55f,
                center = Offset(w * 0.85f, h * 0.18f),
            )
            // 英文词头条
            drawRoundRect(
                color = Color(0xFFE0F2FE),
                topLeft = Offset(pad + w * 0.16f, h * 0.17f),
                size = Size(w * 0.40f, h * 0.11f),
                cornerRadius = CornerRadius(h * 0.05f),
            )
            // 英英释义行 + 青色划线联动词
            drawRoundRect(
                color = Color(0xFFBAE6FD).copy(alpha = 0.35f),
                topLeft = Offset(pad, h * 0.38f),
                size = Size(w * 0.46f, h * 0.075f),
                cornerRadius = CornerRadius(h * 0.03f),
            )
            drawRoundRect(
                color = NextAccentCyan.copy(alpha = 0.90f),
                topLeft = Offset(pad + w * 0.50f, h * 0.38f),
                size = Size(w * 0.28f, h * 0.075f),
                cornerRadius = CornerRadius(h * 0.03f),
            )
            drawRoundRect(
                color = Color(0xFFBAE6FD).copy(alpha = 0.28f),
                topLeft = Offset(pad, h * 0.51f),
                size = Size(w * 0.68f, h * 0.07f),
                cornerRadius = CornerRadius(h * 0.03f),
            )
            // 底部 0–7 级义项分段进度条
            val segments = 7
            val gap = w * 0.025f
            val totalBarW = w - pad * 2f
            val segW = (totalBarW - gap * (segments - 1)) / segments
            for (i in 0 until segments) {
                val active = i < 5
                drawRoundRect(
                    color = if (active) {
                        if (i < 3) NextAccentCyan else NextAccentIndigo
                    } else {
                        Color.White.copy(alpha = 0.14f)
                    },
                    topLeft = Offset(pad + i * (segW + gap), h * 0.72f),
                    size = Size(segW, h * 0.12f),
                    cornerRadius = CornerRadius(h * 0.04f),
                )
            }
        }
        NextBrandIcon(
            size = 13.dp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 12.dp),
        )
    }
}

@Composable
private fun ModeDropdownOptionCard(
    title: String,
    badge: String,
    badgeBg: Color,
    badgeColor: Color,
    description: String,
    selected: Boolean,
    accentColor: Color,
    selectedBg: Color,
    onClick: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val border by animateColorAsState(
        targetValue = if (selected) accentColor else p.divider,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeOptionBorder",
    )
    val bg by animateColorAsState(
        targetValue = if (selected) selectedBg else p.surfaceVariant.copy(alpha = 0.42f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeOptionBg",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = title,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badgeBg,
                    ) {
                        Text(
                            text = badge,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.size(11.dp)) {
                            val check = Path().apply {
                                moveTo(size.width * 0.16f, size.height * 0.52f)
                                lineTo(size.width * 0.42f, size.height * 0.78f)
                                lineTo(size.width * 0.86f, size.height * 0.24f)
                            }
                            drawPath(
                                path = check,
                                color = Color.White,
                                style = Stroke(
                                    width = 1.9.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                    }
                }
            }
            Text(
                text = description,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = p.textSecondary,
            )
        }
    }
}

/**
 * 「我的」页最上方的双态模式切换卡（标准 / Next），
 * 类似 ChatGPT ↔ Codex 的分段滑动胶囊体验，兼顾原生玻璃卡片风格。
 */
@Composable
fun AppModeSwitchCard(
    currentMode: AppMode,
    onSelectMode: (AppMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    val haptic = LocalHapticFeedback.current
    val isNext = currentMode == AppMode.NEXT

    val cardBorder by animateColorAsState(
        targetValue = if (isNext) NextAccentCyan.copy(alpha = 0.42f) else p.glassStroke,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeCardBorder",
    )

    GlassCard(
        modifier = modifier,
        borderColor = cardBorder,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "选择模式",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary,
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isNext) NextHeroMid else p.brandContainer,
                        ) {
                            Text(
                                text = if (isNext) "NEXT" else "STANDARD",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = if (isNext) NextAccentCyan else p.brand,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (isNext) {
                            "英文原版释义 · 0-7 级掌握度 · 独立词库与学习记录"
                        } else {
                            "WordDrill 标准词库 · 多维专项练习与艾宾浩斯复习"
                        },
                        fontSize = 12.sp,
                        color = p.textSecondary,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // 分段滑动胶囊
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(14.dp),
                color = p.surfaceVariant,
                border = BorderStroke(1.dp, p.divider),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                ) {
                    val halfWidth = maxWidth / 2
                    val indicatorOffset by animateDpAsState(
                        targetValue = if (isNext) halfWidth else 0.dp,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "modeSegmentOffset",
                    )
                    val indicatorColor by animateColorAsState(
                        targetValue = if (isNext) NextHeroMid else p.brand,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "modeSegmentColor",
                    )

                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(halfWidth)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(11.dp))
                            .background(indicatorColor),
                    )

                    Row(modifier = Modifier.fillMaxSize().selectableGroup()) {
                        ModeSegmentButton(
                            label = "标准",
                            selected = !isNext,
                            selectedTextColor = Color.White,
                            unselectedTextColor = p.textSecondary,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (currentMode != AppMode.STANDARD) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMode(AppMode.STANDARD)
                                }
                            },
                        )
                        ModeSegmentButton(
                            label = "Next",
                            selected = isNext,
                            selectedTextColor = NextAccentCyan,
                            unselectedTextColor = p.textSecondary,
                            showDot = true,
                            dotColor = if (isNext) NextAccentCyan else p.textHint,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (currentMode != AppMode.NEXT) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMode(AppMode.NEXT)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSegmentButton(
    label: String,
    selected: Boolean,
    selectedTextColor: Color,
    unselectedTextColor: Color,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
    dotColor: Color = Color.Transparent,
    onClick: () -> Unit,
) {
    val textColor by animateColorAsState(
        targetValue = if (selected) selectedTextColor else unselectedTextColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeSegText",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(11.dp))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * 「练习」首页顶栏快捷模式胶囊：一眼识别当前所处模式，轻点即切换。
 */
@Composable
fun TopModeBadge(
    currentMode: AppMode,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    val haptic = LocalHapticFeedback.current
    val isNext = currentMode == AppMode.NEXT
    val interaction = remember { MutableInteractionSource() }

    val bg by animateColorAsState(
        targetValue = if (isNext) NextHeroMid else p.glassCard,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "topBadgeBg",
    )
    val border by animateColorAsState(
        targetValue = if (isNext) NextAccentCyan.copy(alpha = 0.55f) else p.glassStroke,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "topBadgeBorder",
    )

    Surface(
        modifier = modifier.pressScale(interaction, 0.94f),
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onToggle()
        },
        interactionSource = interaction,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isNext) {
                NextBrandIcon(size = 14.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(p.brand),
                )
            }
            Text(
                text = if (isNext) "Next" else "标准",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isNext) Color(0xFFE0F2FE) else p.textPrimary,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = "⇄",
                fontSize = 11.sp,
                color = if (isNext) NextAccentCyan.copy(alpha = 0.8f) else p.textHint,
            )
        }
    }
}

/**
 * Next 模式专属深邃科技感 Hero 卡片（类似 ChatGPT → Codex 的微妙氛围切换），
 * 其余卡片/弹窗/底部栏保持 WordDrill 原生风格。
 */
@Composable
fun NextHeroGradientCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(WordDrillDimens.RadiusHero)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.shape = shape
                clip = true
            }
            .drawWithCache {
                val baseBrush = Brush.linearGradient(
                    colors = listOf(NextHeroStart, NextHeroMid, NextHeroEnd),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
                val cyanGlowCenter = Offset(size.width * 0.90f, size.height * 0.14f)
                val cyanGlowRadius = size.maxDimension * 0.60f
                val cyanGlow = Brush.radialGradient(
                    colors = listOf(NextAccentGlow, Color.Transparent),
                    center = cyanGlowCenter,
                    radius = cyanGlowRadius,
                )
                val violetGlowCenter = Offset(size.width * 0.12f, size.height * 0.92f)
                val violetGlowRadius = size.maxDimension * 0.52f
                val violetGlow = Brush.radialGradient(
                    colors = listOf(NextAccentVioletGlow, Color.Transparent),
                    center = violetGlowCenter,
                    radius = violetGlowRadius,
                )
                onDrawBehind {
                    drawRect(baseBrush)
                    drawCircle(cyanGlow, radius = cyanGlowRadius, center = cyanGlowCenter)
                    drawCircle(violetGlow, radius = violetGlowRadius, center = violetGlowCenter)
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}
