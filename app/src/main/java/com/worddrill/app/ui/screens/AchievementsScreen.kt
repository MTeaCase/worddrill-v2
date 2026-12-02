package com.worddrill.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.di.AppContainer
import com.worddrill.app.domain.stats.AchievementDef
import com.worddrill.app.domain.stats.AchievementSnapshot
import com.worddrill.app.domain.stats.Achievements
import com.worddrill.app.ui.components.GlassCard
import com.worddrill.app.ui.components.HeroGradientCard
import com.worddrill.app.ui.components.WordDrillBackdrop
import com.worddrill.app.ui.theme.WordDrillDimens
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AchievementsScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    var items by remember { mutableStateOf<List<Pair<AchievementDef, Long>>>(emptyList()) }
    var snapshot by remember { mutableStateOf(AchievementSnapshot()) }

    LaunchedEffect(Unit) {
        container.statsRepository.checkAchievements()
        items = container.statsRepository.achievementState()
        snapshot = container.statsRepository.achievementSnapshot()
    }

    val unlockedCount = items.count { it.second > 0L }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    WordDrillBackdrop {
        Scaffold(containerColor = Color.Transparent) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(WordDrillDimens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(WordDrillDimens.CardGap),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), "返回", tint = p.textPrimary)
                        }
                        Text(
                            text = "成就徽章",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary,
                        )
                    }
                }

                item {
                    HeroGradientCard {
                        Text("已获得", fontSize = 13.sp, color = p.heroSub)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "$unlockedCount / ${Achievements.ALL.size}",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.heroText,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "答完题自动判定，解锁后不会重复计入",
                            fontSize = 12.sp,
                            color = p.heroSub,
                        )
                    }
                }

                items(items, key = { it.first.key }) { (def, unlockedAt) ->
                    val unlocked = unlockedAt > 0L
                    val progress = if (unlocked) 1f else Achievements.progressOf(def, snapshot)
                    val curVal = Achievements.valueOf(def.metric, snapshot)
                    GlassCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = def.title,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = p.textPrimary,
                                    )
                                    Text(def.detail, fontSize = 12.sp, color = p.textSecondary)
                                }
                                Text(
                                    text = if (unlocked) "解锁于 ${fmt.format(Date(unlockedAt))}" else "$curVal / ${def.target}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (unlocked) p.correct else p.textHint,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (unlocked) p.correct else p.brand,
                                trackColor = p.surfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
