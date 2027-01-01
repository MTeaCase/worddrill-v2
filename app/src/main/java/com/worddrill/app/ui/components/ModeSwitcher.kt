package com.worddrill.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.domain.next.AppMode
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens

private val NextHeroStart = Color(0xFF0A1020)
private val NextHeroMid = Color(0xFF10203A)
private val NextHeroEnd = Color(0xFF0D354A)
private val NextAccentCyan = Color(0xFF38BDF8)
private val NextAccentGlow = Color(0x3338BDF8)
private val NextAccentVioletGlow = Color(0x286366F1)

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
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isNext) NextAccentCyan else p.brand),
            )
            Text(
                text = if (isNext) "Next" else "标准",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isNext) NextAccentCyan else p.textPrimary,
            )
            Text(
                text = "⇄",
                fontSize = 11.sp,
                color = if (isNext) NextAccentCyan.copy(alpha = 0.75f) else p.textHint,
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
            .clip(shape)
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
