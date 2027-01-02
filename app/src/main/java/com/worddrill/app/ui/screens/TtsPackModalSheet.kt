package com.worddrill.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import com.worddrill.app.ui.components.AppBottomSheet
import com.worddrill.app.ui.components.AppConfirmSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worddrill.app.di.AppContainer
import com.worddrill.app.ui.next.LocalNextEnglishUi
import com.worddrill.app.ui.next.nextText
import com.worddrill.app.ui.theme.WordDrillThemeTokens
import com.worddrill.app.util.ApkDownloader
import com.worddrill.app.util.ApkInstaller
import com.worddrill.app.util.TtsPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun TtsPackModalSheet(
    container: AppContainer,
    initialNewest: TtsPack.Info?,
    onDismiss: () -> Unit,
    onNewestLoaded: (TtsPack.Info?) -> Unit = {},
    onStateChanged: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val p = WordDrillThemeTokens.palette
    val en = LocalNextEnglishUi.current
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    var newest by remember { mutableStateOf(initialNewest) }
    var mode by remember { mutableStateOf(TtsPack.mode(context, initialNewest)) }
    var downloading by remember { mutableStateOf(false) }
    var downloadCancelled by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("") }
    var activeDownloader by remember { mutableStateOf<ApkDownloader?>(null) }
    var showUninstallConfirm by remember { mutableStateOf(false) }

    fun refreshMode() {
        mode = TtsPack.mode(context, newest)
    }

    LaunchedEffect(Unit) {
        if (newest == null) {
            val loaded = TtsPack.newest(context, force = true)
            newest = loaded
            onNewestLoaded(loaded)
            refreshMode()
        }
    }

    AppBottomSheet(
        onDismissRequest = {
            if (!downloading) onDismiss()
        },
        title = nextText(en, "离线语音包", "Offline Voice Pack"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

            val installedName = TtsPack.installedName(context)
            val body = when (mode) {
                TtsPack.SheetMode.UNSUPPORTED ->
                    nextText(
                        en,
                        "离线语音包目前只提供 64 位（arm64）版本，这台设备装不了；可以继续用系统语音。",
                        "The offline voice pack only supports 64-bit (arm64) devices. Please continue using system TTS.",
                    )
                TtsPack.SheetMode.NO_MANIFEST ->
                    nextText(
                        en,
                        "连不上语音包清单服务器，请检查网络后重试。",
                        "Could not reach the voice pack manifest server. Check your connection and try again.",
                    )
                TtsPack.SheetMode.NOT_INSTALLED -> {
                    val sizeHint = newest?.size?.takeIf { it > 0L }?.let { ApkDownloader.formatSize(it) }
                        ?: nextText(en, "约 42MB", "~42MB")
                    nextText(
                        en,
                        "装上之后，单词朗读由本机模型合成，完全不联网（美式 / 英式双发音，$sizeHint）。",
                        "Once installed, speech is synthesized locally without internet (US & UK voices, $sizeHint).",
                    )
                }
                TtsPack.SheetMode.INSTALLED ->
                    nextText(
                        en,
                        "当前已安装 v$installedName。打开「使用离线语音」后，朗读由本机模型合成。",
                        "v$installedName is installed. Enable \"Offline Voice Engine\" to synthesize speech locally.",
                    )
                TtsPack.SheetMode.UPDATE ->
                    nextText(
                        en,
                        "发现新版本 v${newest?.versionName}，可以直接覆盖更新，已下载的模型会保留。",
                        "Update v${newest?.versionName} is available. Installing over the current version keeps downloaded models.",
                    )
            }
            Text(body, fontSize = 13.sp, color = p.textSecondary, lineHeight = 19.sp)

            if (downloading) {
                LinearProgressIndicator(
                    progress = { (progress.coerceIn(0, 100)) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
                Text(statusText, fontSize = 12.sp, color = p.textSecondary)
                OutlinedButton(
                    onClick = {
                        downloadCancelled = true
                        activeDownloader?.cancel()
                        downloading = false
                        onNotice(nextText(en, "已取消下载", "Download cancelled"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(nextText(en, "取消下载", "Cancel Download")) }
            } else {
                when (mode) {
                    TtsPack.SheetMode.NO_MANIFEST -> {
                        Button(
                            onClick = {
                                scope.launch {
                                    val loaded = TtsPack.newest(context, force = true)
                                    newest = loaded
                                    onNewestLoaded(loaded)
                                    refreshMode()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                        ) { Text(nextText(en, "重新检查", "Retry")) }
                    }

                    TtsPack.SheetMode.NOT_INSTALLED, TtsPack.SheetMode.UPDATE -> {
                        val info = newest
                        if (info != null) {
                            Button(
                                onClick = {
                                    val dir = TtsPack.apkDir(context)
                                    if (dir == null || activity == null) {
                                        onNotice(nextText(en, "无法写入下载目录", "Cannot write to download directory"))
                                        return@Button
                                    }
                                    val file = File(dir, "WordDrill-tts-engine.apk")
                                    val dl = ApkDownloader(info.downloadUrls, file)
                                    activeDownloader = dl
                                    downloadCancelled = false
                                    downloading = true
                                    statusText = nextText(en, "正在连接…", "Connecting…")
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            runCatching {
                                                dl.download(
                                                    onProgress = { pct, done, total ->
                                                        if (pct >= 0) {
                                                            progress = pct
                                                            statusText = nextText(
                                                                en,
                                                                "已下载 $pct% (${ApkDownloader.formatSize(done)} / ${ApkDownloader.formatSize(total)})",
                                                                "Downloaded $pct% (${ApkDownloader.formatSize(done)} / ${ApkDownloader.formatSize(total)})",
                                                            )
                                                        } else {
                                                            statusText = nextText(
                                                                en,
                                                                "已下载 ${ApkDownloader.formatSize(done)}",
                                                                "Downloaded ${ApkDownloader.formatSize(done)}",
                                                            )
                                                        }
                                                    },
                                                    onSourceSwitch = { attempt, total, _ ->
                                                        progress = 0
                                                        statusText = nextText(
                                                            en,
                                                            "当前源不可用，正在切换备用源 ($attempt/$total)…",
                                                            "Primary source unavailable, switching mirror ($attempt/$total)…",
                                                        )
                                                    },
                                                )
                                                file
                                            }
                                        }
                                        downloading = false
                                        if (downloadCancelled) return@launch
                                        res.onSuccess { apk ->
                                            val err = ApkInstaller.verify(context, apk, info.md5, info.versionCode, TtsPack.ENGINE_PACKAGE)
                                            if (err != null) {
                                                onNotice(nextText(en, "语音包校验未通过：$err", "Verification failed: $err"))
                                                return@onSuccess
                                            }
                                            when (val ir = ApkInstaller.install(activity, apk)) {
                                                ApkInstaller.InstallResult.Launched -> {
                                                    onNotice(nextText(en, "下载完成，正在拉起系统安装程序…", "Download complete. Launching installer…"))
                                                    onStateChanged()
                                                }
                                                ApkInstaller.InstallResult.NeedsPermission -> {
                                                    ApkInstaller.openUnknownSourcesSettings(activity)
                                                    onNotice(nextText(en, "请在系统设置允许「安装未知应用」后返回继续", "Allow \"Install unknown apps\" in system settings, then return."))
                                                }
                                                is ApkInstaller.InstallResult.Failed -> onNotice(ir.message)
                                            }
                                        }.onFailure { err ->
                                            onNotice(nextText(en, "下载失败：${err.message}", "Download failed: ${err.message}"))
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                            ) {
                                Text(
                                    if (mode == TtsPack.SheetMode.UPDATE) {
                                        nextText(en, "更新到 v${info.versionName}", "Update to v${info.versionName}")
                                    } else if (info.size > 0L) {
                                        nextText(
                                            en,
                                            "下载并安装 (${ApkDownloader.formatSize(info.size)})",
                                            "Download & Install (${ApkDownloader.formatSize(info.size)})",
                                        )
                                    } else {
                                        nextText(en, "下载并安装", "Download & Install")
                                    },
                                )
                            }
                        }
                    }

                    TtsPack.SheetMode.INSTALLED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showUninstallConfirm = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    nextText(en, "卸载", "Uninstall"),
                                    color = p.wrong,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            Button(
                                onClick = {
                                    container.ttsManager.speakIgnoringToggle("WordDrill") { onNotice(it) }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    nextText(en, "试听", "Preview"),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    TtsPack.SheetMode.UNSUPPORTED -> Unit
                }
            }
        }
    }

    if (showUninstallConfirm) {
        AppConfirmSheet(
            title = nextText(en, "卸载离线语音包？", "Uninstall Offline Voice Pack?"),
            message = nextText(
                en,
                "卸载后单词朗读会退回系统语音，已下载的模型会一起删除。",
                "Speech will fall back to system TTS and downloaded models will be removed.",
            ),
            confirmLabel = nextText(en, "确认卸载", "Uninstall"),
            destructive = true,
            onDismiss = { showUninstallConfirm = false },
            onConfirm = {
                showUninstallConfirm = false
                if (activity != null) {
                    when (TtsPack.uninstall(activity)) {
                        TtsPack.UninstallResult.LAUNCHED -> onDismiss()
                        TtsPack.UninstallResult.OPENED_SETTINGS -> {
                            onNotice(nextText(en, "已打开应用信息页，请点「卸载」", "App info opened. Tap \"Uninstall\" there."))
                            onDismiss()
                        }
                        TtsPack.UninstallResult.FAILED -> onNotice(nextText(en, "未找到系统卸载界面", "System uninstall screen not found"))
                    }
                }
            },
        )
    }
}
