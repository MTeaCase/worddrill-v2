package com.worddrill.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.R
import com.worddrill.app.ui.next.LocalNextEnglishUi
import com.worddrill.app.ui.next.nextText
import com.worddrill.app.data.sync.BindProbeResult
import com.worddrill.app.data.sync.CloudSyncManager
import com.worddrill.app.data.sync.CloudSyncMeta
import com.worddrill.app.data.sync.CloudSyncStatus
import com.worddrill.app.data.sync.CloudSyncUiState
import com.worddrill.app.data.sync.SyncCode
import com.worddrill.app.data.sync.SyncOutcome
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun CloudSyncStatusCard(
    state: CloudSyncUiState,
    onOpenSheet: () -> Unit,
    onQuickSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val isBound = state.syncCode != null
    val isSyncing = state.status == CloudSyncStatus.SYNCING

    val (badgeText, badgeBg, badgeFg, iconRes) = when {
        !state.isConfigured -> Quad(nextText(en, "待配置", "Unconfigured"), p.surfaceVariant, p.textSecondary, R.drawable.ic_cloud_off)
        !isBound -> Quad(nextText(en, "未开启", "Off"), p.brandSoft, p.brand, R.drawable.ic_cloud_upload)
        isSyncing -> Quad(nextText(en, "同步中", "Syncing"), p.brandContainer, p.brand, R.drawable.ic_refresh)
        state.status == CloudSyncStatus.ERROR -> Quad(nextText(en, "同步异常", "Error"), p.wrongBg, p.wrong, R.drawable.ic_error_outline)
        state.dirty -> Quad(nextText(en, "待上传", "Pending"), p.warmBg, p.accent, R.drawable.ic_cloud_upload)
        state.status == CloudSyncStatus.CONFLICT_RESOLVED -> Quad(nextText(en, "已合并", "Merged"), p.mintContainer, p.mint, R.drawable.ic_check_circle)
        else -> Quad(nextText(en, "已同步", "Synced"), p.mintContainer, p.mint, R.drawable.ic_check_circle)
    }

    val animBadgeBg by animateColorAsState(badgeBg, tween(220), label = "syncBadgeBg")
    val animBadgeFg by animateColorAsState(badgeFg, tween(220), label = "syncBadgeFg")
    val syncRotation = rememberSyncSpinAngle(spinning = isSyncing)

    val subtitle = when {
        !state.isConfigured -> nextText(en, "云同步服务暂未启用 · 点击查看详情", "Cloud sync not enabled · tap for details")
        !isBound -> nextText(en, "无账号同步码 · 跨设备同步词库、复习与学习偏好", "Accountless sync code · sync across devices")
        isSyncing -> nextText(en, "正在与 EdgeOne 云端核对进度…", "Checking cloud progress…")
        state.status == CloudSyncStatus.ERROR && !state.lastError.isNullOrBlank() -> state.lastError
        state.lastSyncedAt > 0L -> buildString {
            if (state.lastRevision > 0) append("v${state.lastRevision} · ")
            append(nextText(en, "上次同步 ", "Synced "))
            append(formatSyncTime(state.lastSyncedAt, en))
            if (state.dirty) append(nextText(en, " · 有待上传改动", " · pending upload"))
        }
        else -> nextText(en, "已绑定 ${state.maskedCode.orEmpty()} · 点击管理云同步", "Bound ${state.maskedCode.orEmpty()} · tap to manage")
    }

    GlassCard(
        modifier = modifier,
        onClick = onOpenSheet,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(animBadgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = nextText(en, "云同步状态", "Cloud sync status"),
                    tint = animBadgeFg,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            if (isSyncing) rotationZ = syncRotation
                        },
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = nextText(en, "云同步", "Cloud Sync"),
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.textPrimary,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = animBadgeBg,
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = animBadgeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = if (state.status == CloudSyncStatus.ERROR) p.wrong else p.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isBound && state.isConfigured) {
                val quickInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = { if (!isSyncing) onQuickSync() },
                    interactionSource = quickInteraction,
                    modifier = Modifier
                        .size(36.dp)
                        .pressScale(quickInteraction, 0.92f),
                    shape = CircleShape,
                    color = p.brandSoft,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = nextText(en, "立即同步", "Sync now"),
                            tint = p.brand,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer {
                                    if (isSyncing) rotationZ = syncRotation
                                },
                        )
                    }
                }
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = p.textHint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private enum class CloudConfirmAction {
    OVERWRITE_LOCAL,
    OVERWRITE_CLOUD,
    ROLLBACK,
    UNBIND,
}

private data class PendingBindChoice(
    val canonicalCode: String,
    val meta: CloudSyncMeta,
    val snapshotJson: String,
)

@Composable
fun CloudSyncSheet(
    state: CloudSyncUiState,
    manager: CloudSyncManager,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var inputCode by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var revealCode by remember { mutableStateOf(false) }
    var busyAction by remember { mutableStateOf<String?>(null) }
    var showAdvanced by remember { mutableStateOf(false) }
    var confirmAction by remember { mutableStateOf<CloudConfirmAction?>(null) }
    var pendingChoice by remember { mutableStateOf<PendingBindChoice?>(null) }
    var mergeChoice by remember { mutableStateOf(true) }

    val isBusy = busyAction != null || state.status == CloudSyncStatus.SYNCING

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("WordDrill Sync Code", text))
        onNotice(nextText(en, "同步码已复制，请妥善保存", "Sync code copied. Keep it safe."))
    }

    fun pasteFromClipboard() {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        if (clip.isNullOrBlank()) {
            onNotice(nextText(en, "剪贴板暂无内容", "Clipboard is empty"))
        } else {
            inputCode = clip.trim()
            inputError = null
        }
    }

    fun reportOutcome(outcome: SyncOutcome) {
        when (outcome) {
            is SyncOutcome.Success -> onNotice(outcome.message)
            is SyncOutcome.UpToDate -> onNotice(nextText(en, "已是最新进度，无需更新", "Already up to date"))
            is SyncOutcome.Skipped -> onNotice(outcome.reason)
            is SyncOutcome.Error -> onNotice(outcome.message)
        }
    }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = nextText(en, "云同步", "Cloud Sync"),
        subtitle = if (state.syncCode == null) {
            nextText(en, "基于 EdgeOne 强一致云存储 · Android 与 Web 跨端互通", "Powered by EdgeOne · sync across Android & Web")
        } else {
            nextText(en, "多端进度自动核对与智能合并", "Automatic progress check & smart merge")
        },
        trailingHeader = {
            if (state.syncCode != null && state.lastRevision > 0) {
                PillBadge(
                    text = "v${state.lastRevision}",
                    containerColor = p.brandSoft,
                    contentColor = p.brand,
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.isConfigured) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = p.warmBg,
                    border = BorderStroke(1.dp, p.accent.copy(alpha = 0.28f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info_outline),
                            contentDescription = null,
                            tint = p.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = nextText(
                                en,
                                "当前安装包暂未启用云同步服务，请通过官方渠道更新至最新版本。",
                                "Cloud sync is not enabled in this build. Please update to the latest official release.",
                            ),
                            fontSize = 12.5.sp,
                            color = p.textPrimary,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = Triple(state.syncCode != null, pendingChoice != null, Unit),
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "cloudSyncBody",
            ) { (bound, choosing, _) ->
                when {
                    choosing && pendingChoice != null -> {
                        val choice = pendingChoice!!
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = p.brandSoft,
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = nextText(en, "检测到本机与云端均有学习记录", "Local and cloud data both found"),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = p.brand,
                                    )
                                    Text(
                                        text = nextText(
                                            en,
                                            "云端版本 v${choice.meta.revision} · 更新于 ${formatSyncTime(choice.meta.updatedAt, en)}，请选择首次同步方式：",
                                            "Cloud v${choice.meta.revision} · updated ${formatSyncTime(choice.meta.updatedAt, en)}. Choose how to sync:",
                                        ),
                                        fontSize = 12.sp,
                                        color = p.textSecondary,
                                        lineHeight = 17.sp,
                                    )
                                }
                            }

                            SheetOptionCard(
                                title = nextText(en, "智能合并两边数据（推荐）", "Smart Merge (Recommended)"),
                                subtitle = nextText(
                                    en,
                                    "保留本机与云端全部词库、错题、星标与打卡，冲突记录按最新时间合并",
                                    "Keep books, mistakes, favorites & streaks from both sides; newest timestamp wins",
                                ),
                                selected = mergeChoice,
                                onClick = { if (!isBusy) mergeChoice = true },
                                accentColor = p.mint,
                                selectedContainerColor = p.mintContainer,
                            )

                            SheetOptionCard(
                                title = nextText(en, "以云端覆盖本地", "Overwrite Local with Cloud"),
                                subtitle = nextText(
                                    en,
                                    "丢弃本机当前学习进度，完整恢复至云端 v${choice.meta.revision}",
                                    "Discard local progress and restore cloud v${choice.meta.revision}",
                                ),
                                selected = !mergeChoice,
                                onClick = { if (!isBusy) mergeChoice = false },
                                accentColor = p.wrong,
                                selectedContainerColor = p.wrongBg,
                            )

                            SheetActionRow(
                                dismissLabel = nextText(en, "返回", "Back"),
                                onDismiss = { if (!isBusy) pendingChoice = null },
                                confirmLabel = if (isBusy) {
                                    nextText(en, "同步中…", "Syncing…")
                                } else if (mergeChoice) {
                                    nextText(en, "合并并绑定", "Merge & Bind")
                                } else {
                                    nextText(en, "覆盖并绑定", "Overwrite & Bind")
                                },
                                confirmEnabled = !isBusy,
                                destructive = !mergeChoice,
                                onConfirm = {
                                    scope.launch {
                                        busyAction = "bind"
                                        val outcome = manager.completeBindExisting(
                                            canonicalCode = choice.canonicalCode,
                                            mergeWithLocal = mergeChoice,
                                            probedMeta = choice.meta,
                                            probedSnapshotJson = choice.snapshotJson,
                                        )
                                        busyAction = null
                                        if (outcome is SyncOutcome.Success) {
                                            pendingChoice = null
                                            inputCode = ""
                                        }
                                        reportOutcome(outcome)
                                    }
                                },
                            )
                        }
                    }

                    !bound -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = p.surfaceContainer,
                                border = BorderStroke(1.dp, p.divider),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = nextText(en, "新设备首次开启", "Start on a New Device"),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = p.textPrimary,
                                    )
                                    Text(
                                        text = nextText(
                                            en,
                                            "系统将自动生成一把高熵专属同步码，无需注册账号；之后在另一台手机或 Web 端粘贴同一把同步码即可跨端同步。",
                                            "Generate a unique sync code with no account needed. Paste it on another phone or Web to sync.",
                                        ),
                                        fontSize = 12.5.sp,
                                        color = p.textSecondary,
                                        lineHeight = 18.sp,
                                    )
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                busyAction = "create"
                                                val outcome = manager.createNewSyncSpace()
                                                busyAction = null
                                                if (outcome is SyncOutcome.Success) {
                                                    revealCode = true
                                                }
                                                reportOutcome(outcome)
                                            }
                                        },
                                        enabled = state.isConfigured && !isBusy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = p.brand,
                                            contentColor = Color.White,
                                        ),
                                    ) {
                                        if (busyAction == "create") {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = Color.White,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(nextText(en, "正在创建并上传…", "Creating & uploading…"), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                        } else {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_cloud_upload),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(nextText(en, "创建新同步空间", "Create Sync Space"), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = p.surfaceContainer,
                                border = BorderStroke(1.dp, p.divider),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = nextText(en, "已有同步码", "Use Existing Code"),
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = p.textPrimary,
                                        )
                                        Surface(
                                            onClick = { if (!isBusy) pasteFromClipboard() },
                                            shape = RoundedCornerShape(999.dp),
                                            color = p.brandSoft,
                                        ) {
                                            Text(
                                                text = nextText(en, "粘贴", "Paste"),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isBusy) p.textHint else p.brand,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = inputCode,
                                        onValueChange = {
                                            inputCode = it
                                            inputError = null
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = {
                                            Text(
                                                text = "WD-XXXX-XXXX-XXXX-XXXX-XXXX",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 13.sp,
                                            )
                                        },
                                        singleLine = true,
                                        isError = inputError != null,
                                        supportingText = inputError?.let { msg ->
                                            { Text(msg, color = p.wrong, fontSize = 11.5.sp) }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = sheetTextFieldColors(),
                                    )

                                    OutlinedButton(
                                        onClick = {
                                            val canonical = SyncCode.normalize(inputCode)
                                            if (canonical == null) {
                                                inputError = nextText(
                                                    en,
                                                    "同步码格式不正确，请确认以 WD 开头且包含 20 位有效字符",
                                                    "Invalid sync code. It must start with WD followed by 20 valid characters.",
                                                )
                                                return@OutlinedButton
                                            }
                                            scope.launch {
                                                busyAction = "probe"
                                                when (val probe = manager.probeExistingCode(canonical)) {
                                                    is BindProbeResult.NeedsChoice -> {
                                                        mergeChoice = true
                                                        pendingChoice = PendingBindChoice(
                                                            canonicalCode = canonical,
                                                            meta = probe.meta,
                                                            snapshotJson = probe.snapshotJson,
                                                        )
                                                    }
                                                    is BindProbeResult.ReadyToPullRemote -> {
                                                        val outcome = manager.completeBindExisting(
                                                            canonicalCode = canonical,
                                                            mergeWithLocal = false,
                                                            probedMeta = probe.meta,
                                                            probedSnapshotJson = probe.snapshotJson,
                                                            requireEmptyLocal = true,
                                                        )
                                                        if (outcome is SyncOutcome.Success) inputCode = ""
                                                        reportOutcome(outcome)
                                                    }
                                                    BindProbeResult.ReadyToPushLocal,
                                                    BindProbeResult.BothEmpty,
                                                    -> {
                                                        val outcome = manager.completeBindExisting(
                                                            canonicalCode = canonical,
                                                            mergeWithLocal = true,
                                                            probedMeta = null,
                                                            probedSnapshotJson = null,
                                                        )
                                                        if (outcome is SyncOutcome.Success) inputCode = ""
                                                        reportOutcome(outcome)
                                                    }
                                                    BindProbeResult.NotConfigured -> {
                                                        inputError = nextText(en, "云同步服务尚未配置域名", "Cloud sync server URL is not configured")
                                                    }
                                                    is BindProbeResult.Error -> {
                                                        inputError = probe.message
                                                    }
                                                }
                                                busyAction = null
                                            }
                                        },
                                        enabled = state.isConfigured && !isBusy && inputCode.isNotBlank(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, p.brand.copy(alpha = 0.5f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = p.brand),
                                    ) {
                                        if (busyAction == "probe") {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = p.brand,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(nextText(en, "正在检查云端数据…", "Checking cloud data…"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        } else {
                                            Text(nextText(en, "绑定已有同步码", "Bind Existing Code"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val canonical = state.syncCode.orEmpty()
                        val displayCode = if (revealCode) canonical else state.maskedCode.orEmpty()
                        val syncRotation = rememberSyncSpinAngle(spinning = state.status == CloudSyncStatus.SYNCING)

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // 同步码凭证卡片
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = p.brandSoft,
                                border = BorderStroke(1.dp, p.brand.copy(alpha = 0.25f)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_lock),
                                                contentDescription = null,
                                                tint = p.brand,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = nextText(en, "我的同步码", "My Sync Code"),
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = p.brand,
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(
                                                onClick = { revealCode = !revealCode },
                                                shape = RoundedCornerShape(999.dp),
                                                color = p.surface.copy(alpha = 0.85f),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_visibility),
                                                        contentDescription = null,
                                                        tint = p.textSecondary,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Text(
                                                        text = if (revealCode) nextText(en, "隐藏", "Hide") else nextText(en, "显示", "Show"),
                                                        fontSize = 11.5.sp,
                                                        color = p.textSecondary,
                                                    )
                                                }
                                            }
                                            Surface(
                                                onClick = { copyToClipboard(canonical) },
                                                shape = RoundedCornerShape(999.dp),
                                                color = p.brand,
                                            ) {
                                                Text(
                                                    text = nextText(en, "复制", "Copy"),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = displayCode,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = p.textPrimary,
                                        letterSpacing = 0.3.sp,
                                    )
                                    Text(
                                        text = nextText(
                                            en,
                                            "同步码即云端访问凭证，请勿分享给他人；在 Web 端或新手机输入即可同步。",
                                            "Keep this code private — it grants access to your cloud data on Web or another phone.",
                                        ),
                                        fontSize = 11.5.sp,
                                        color = p.textSecondary,
                                        lineHeight = 16.sp,
                                    )
                                }
                            }

                            // 立即同步主按钮 + 最近状态
                            Button(
                                onClick = {
                                    scope.launch {
                                        busyAction = "sync"
                                        val outcome = manager.syncNow()
                                        busyAction = null
                                        reportOutcome(outcome)
                                    }
                                },
                                enabled = state.isConfigured && !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = p.brand,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_refresh),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer {
                                            if (state.status == CloudSyncStatus.SYNCING) {
                                                rotationZ = syncRotation
                                            }
                                        },
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (state.status == CloudSyncStatus.SYNCING) {
                                        nextText(en, "正在同步…", "Syncing…")
                                    } else if (state.dirty) {
                                        nextText(en, "立即同步（有待上传改动）", "Sync Now (Pending Changes)")
                                    } else {
                                        nextText(en, "立即同步", "Sync Now")
                                    },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            if (state.lastSyncedAt > 0L || !state.lastError.isNullOrBlank()) {
                                Text(
                                    text = buildString {
                                        if (state.lastSyncedAt > 0L) {
                                            append(nextText(en, "上次同步：", "Last synced: "))
                                            append(formatSyncTime(state.lastSyncedAt, en))
                                            if (state.lastRevision > 0) append(if (en) " (v${state.lastRevision})" else "（v${state.lastRevision}）")
                                        }
                                        if (!state.lastError.isNullOrBlank()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(state.lastError)
                                        }
                                    },
                                    fontSize = 12.sp,
                                    color = if (!state.lastError.isNullOrBlank()) p.wrong else p.textSecondary,
                                )
                            }

                            // 自动同步策略
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = p.surfaceContainer,
                                border = BorderStroke(1.dp, p.divider),
                            ) {
                                Column {
                                    SettingRowItem(
                                        iconRes = R.drawable.ic_sparkle,
                                        iconTint = p.mint,
                                        iconBg = p.mintContainer,
                                        title = nextText(en, "自动云同步", "Auto Cloud Sync"),
                                        subtitle = nextText(en, "回到前台检查更新，练习结算与修改后自动推送", "Check on resume & push after sessions or edits"),
                                        trailingContent = {
                                            Switch(
                                                checked = state.autoSyncEnabled,
                                                onCheckedChange = manager::setAutoSyncEnabled,
                                            )
                                        },
                                    )
                                    SettingRowDivider()
                                    SettingRowItem(
                                        iconRes = R.drawable.ic_tune,
                                        iconTint = p.cyan,
                                        iconBg = p.cyanContainer,
                                        title = nextText(en, "仅 Wi-Fi 自动同步", "Wi-Fi Only Auto Sync"),
                                        subtitle = nextText(en, "手动点击「立即同步」不受此限制", "Manual \"Sync Now\" ignores this restriction"),
                                        trailingContent = {
                                            Switch(
                                                checked = state.wifiOnly,
                                                enabled = state.autoSyncEnabled,
                                                onCheckedChange = manager::setWifiOnly,
                                            )
                                        },
                                    )
                                }
                            }

                            // 高级与容灾操作（折叠展开）
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = p.surfaceContainer,
                                border = BorderStroke(1.dp, p.divider),
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showAdvanced = !showAdvanced }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_history),
                                                contentDescription = null,
                                                tint = p.textSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = nextText(en, "高级恢复与容灾操作", "Advanced Recovery"),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = p.textPrimary,
                                            )
                                        }
                                        Text(
                                            text = if (showAdvanced) nextText(en, "收起", "Hide") else nextText(en, "展开", "Show"),
                                            fontSize = 12.sp,
                                            color = p.brand,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = showAdvanced,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut(),
                                    ) {
                                        Column {
                                            SettingRowDivider()
                                            SettingRowItem(
                                                iconRes = R.drawable.ic_cloud_download,
                                                iconTint = p.brand,
                                                iconBg = p.brandContainer,
                                                title = nextText(en, "以云端覆盖本地", "Overwrite Local with Cloud"),
                                                subtitle = nextText(en, "丢弃本机未同步改动，完全恢复云端最新版本", "Discard unsynced local changes and restore latest cloud data"),
                                                showChevron = true,
                                                onClick = {
                                                    if (!isBusy) confirmAction = CloudConfirmAction.OVERWRITE_LOCAL
                                                },
                                            )
                                            SettingRowDivider()
                                            SettingRowItem(
                                                iconRes = R.drawable.ic_cloud_upload,
                                                iconTint = p.accent,
                                                iconBg = p.warmBg,
                                                title = nextText(en, "以本地覆盖云端", "Overwrite Cloud with Local"),
                                                subtitle = nextText(en, "强制用本机数据覆盖云端（原云端自动留存为历史备份）", "Replace cloud data with local snapshot (previous cloud saved as backup)"),
                                                showChevron = true,
                                                onClick = {
                                                    if (!isBusy) confirmAction = CloudConfirmAction.OVERWRITE_CLOUD
                                                },
                                            )
                                            SettingRowDivider()
                                            SettingRowItem(
                                                iconRes = R.drawable.ic_restore,
                                                iconTint = if (state.hasPrev) p.violet else p.textHint,
                                                iconBg = if (state.hasPrev) p.violetContainer else p.surfaceVariant,
                                                title = nextText(en, "回滚至上一版云端快照", "Rollback Previous Cloud Snapshot"),
                                                subtitle = if (state.hasPrev) {
                                                    val stamp = if (state.prevUpdatedAt > 0L) {
                                                        nextText(
                                                            en,
                                                            "上一版于 ${formatSyncTime(state.prevUpdatedAt, en)}",
                                                            "Previous from ${formatSyncTime(state.prevUpdatedAt, en)}",
                                                        )
                                                    } else {
                                                        nextText(en, "云端已留存上一份快照", "Previous snapshot available")
                                                    }
                                                    nextText(en, "$stamp · 防误覆盖一键恢复", "$stamp · one-tap recovery")
                                                } else {
                                                    nextText(en, "暂无可回滚的历史快照（产生第 2 次同步后自动保留）", "No previous snapshot yet (created after the 2nd sync)")
                                                },
                                                showChevron = state.hasPrev,
                                                onClick = {
                                                    if (state.hasPrev && !isBusy) {
                                                        confirmAction = CloudConfirmAction.ROLLBACK
                                                    }
                                                },
                                            )
                                            SettingRowDivider()
                                            SettingRowItem(
                                                iconRes = R.drawable.ic_cloud_off,
                                                iconTint = p.wrong,
                                                iconBg = p.wrongBg,
                                                title = nextText(en, "解除同步码绑定", "Unbind Sync Code"),
                                                subtitle = nextText(en, "仅退出当前设备的云同步，不删除本地或云端数据", "Disconnect this device only; local & cloud data remain intact"),
                                                onClick = {
                                                    if (!isBusy) confirmAction = CloudConfirmAction.UNBIND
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
        }
    }

    when (confirmAction) {
        CloudConfirmAction.OVERWRITE_LOCAL -> AppConfirmSheet(
            title = nextText(en, "以云端覆盖本地？", "Overwrite Local with Cloud?"),
            message = nextText(
                en,
                "本机尚未上传的学习进度、自建词库与设置改动将被替换为云端最新版本，确定继续吗？",
                "Unsynced local progress, custom books, and settings will be replaced with the latest cloud version. Continue?",
            ),
            confirmLabel = nextText(en, "确认覆盖本地", "Overwrite Local"),
            destructive = true,
            onDismiss = { confirmAction = null },
            onConfirm = {
                if (!isBusy) {
                    confirmAction = null
                    scope.launch {
                        busyAction = "overwriteLocal"
                        val outcome = manager.overwriteLocalFromCloud()
                        busyAction = null
                        reportOutcome(outcome)
                    }
                }
            },
        )

        CloudConfirmAction.OVERWRITE_CLOUD -> AppConfirmSheet(
            title = nextText(en, "以本地覆盖云端？", "Overwrite Cloud with Local?"),
            message = nextText(
                en,
                "将强制使用本机当前快照替换云端最新数据（替换前云端会自动把旧版本留存到上一版历史快照）。",
                "Replace cloud data with this device's snapshot. The previous cloud version will be saved as a backup.",
            ),
            confirmLabel = nextText(en, "确认覆盖云端", "Overwrite Cloud"),
            destructive = true,
            onDismiss = { confirmAction = null },
            onConfirm = {
                if (!isBusy) {
                    confirmAction = null
                    scope.launch {
                        busyAction = "overwriteCloud"
                        val outcome = manager.overwriteCloudFromLocal()
                        busyAction = null
                        reportOutcome(outcome)
                    }
                }
            },
        )

        CloudConfirmAction.ROLLBACK -> AppConfirmSheet(
            title = nextText(en, "回滚至上一版云端快照？", "Rollback Previous Snapshot?"),
            message = nextText(
                en,
                "将把云端恢复为上一次同步前的快照，并同步覆盖本机数据（当前版本也会互换为新的历史备份，支持再次撤销）。",
                "Restore the previous cloud snapshot and overwrite local data. The current version becomes the new backup so you can undo.",
            ),
            confirmLabel = nextText(en, "确认回滚恢复", "Rollback"),
            destructive = true,
            onDismiss = { confirmAction = null },
            onConfirm = {
                if (!isBusy) {
                    confirmAction = null
                    scope.launch {
                        busyAction = "rollback"
                        val outcome = manager.rollbackCloudAndRestoreLocal()
                        busyAction = null
                        reportOutcome(outcome)
                    }
                }
            },
        )

        CloudConfirmAction.UNBIND -> AppConfirmSheet(
            title = nextText(en, "解除当前同步码绑定？", "Unbind Sync Code?"),
            message = nextText(
                en,
                "解绑前请确认你已备份同步码。解绑后本机停止自动云同步，本地学习记录与云端数据均会保留。",
                "Make sure you have saved your sync code. Auto sync stops on this device, while local and cloud data remain intact.",
            ),
            confirmLabel = nextText(en, "确认解绑", "Unbind"),
            destructive = true,
            onDismiss = { confirmAction = null },
            onConfirm = {
                if (!isBusy) {
                    confirmAction = null
                    scope.launch {
                        manager.unbind()
                        revealCode = false
                        showAdvanced = false
                        onNotice(nextText(en, "已解除云同步绑定", "Sync code unbound"))
                    }
                }
            },
        )

        null -> Unit
    }
}

@Composable
private fun rememberSyncSpinAngle(spinning: Boolean): Float {
    if (!spinning) return 0f
    val transition = rememberInfiniteTransition(label = "cloudSyncSpin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "cloudSyncRotation",
    )
    return angle
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun formatSyncTime(epochMs: Long, en: Boolean = false): String {
    if (epochMs <= 0L) return if (en) "Never synced" else "尚未同步"
    val now = System.currentTimeMillis()
    val diff = (now - epochMs).coerceAtLeast(0L)
    if (diff < 60_000L) return if (en) "Just now" else "刚刚"
    if (diff < 3_600_000L) return if (en) "${diff / 60_000L}m ago" else "${diff / 60_000L} 分钟前"
    val calNow = Calendar.getInstance()
    val calThen = Calendar.getInstance().apply { timeInMillis = epochMs }
    val sameDay = calNow.get(Calendar.YEAR) == calThen.get(Calendar.YEAR) &&
        calNow.get(Calendar.DAY_OF_YEAR) == calThen.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) {
        if (en) "'Today' HH:mm" else "今天 HH:mm"
    } else {
        "MM-dd HH:mm"
    }
    return SimpleDateFormat(pattern, if (en) Locale.US else Locale.CHINA).format(Date(epochMs))
}
