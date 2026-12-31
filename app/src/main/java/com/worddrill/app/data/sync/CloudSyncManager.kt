package com.worddrill.app.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.data.repo.BackupRepository
import com.worddrill.app.data.sync.SyncTransport.MetaResult
import com.worddrill.app.data.sync.SyncTransport.PushResult
import com.worddrill.app.data.sync.SyncTransport.RollbackResult
import com.worddrill.app.data.sync.SyncTransport.SnapshotResult
import com.worddrill.app.di.AppDispatchers
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val NOT_CONFIGURED = "云同步服务尚未配置域名"
private const val INVALID_CODE = "同步码格式不正确，请核对后重试"
private const val NO_SNAPSHOT = "未找到云端数据"
private const val CONFLICT = "云端版本已变化，请重试"

private fun defaultIsWifiConnected(context: Context): Boolean = runCatching {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
    val network = manager.activeNetwork ?: return@runCatching false
    manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
}.getOrElse {
    if (it is CancellationException) throw it
    false
}

class CloudSyncManager(
    context: Context,
    private val settingsStore: SettingsStore,
    private val backupRepository: BackupRepository,
    private val prefs: CloudSyncPrefs,
    private val transport: SyncTransport,
    private val appScope: CoroutineScope,
    private val dispatchers: AppDispatchers,
    private val isWifiConnectedProvider: () -> Boolean = { defaultIsWifiConnected(context) },
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val syncMutex = Mutex()
    private val applyingRemote = AtomicBoolean(false)
    @Volatile private var remoteSettingsAt: Long? = null
    private var debounceJob: Job? = null
    @Volatile private var editVersion = 0L

    private val ui = MutableStateFlow(readState())
    val state: StateFlow<CloudSyncUiState> = ui.asStateFlow()
    private val changes = MutableStateFlow(0)
    val remoteChangeSeq: StateFlow<Int> = changes.asStateFlow()

    init {
        appScope.launch(start = CoroutineStart.UNDISPATCHED) {
            settingsStore.state.map { it.settingsUpdatedAt }.distinctUntilChanged().drop(1).collect { at ->
                // StateFlow may deliver the imported settings after the database call returns.
                if (applyingRemote.get()) return@collect
                if (at == remoteSettingsAt) {
                    remoteSettingsAt = null
                    return@collect
                }
                if (prefs.syncCode != null) {
                    markDirtyAndSchedulePush()
                }
            }
        }
    }

    suspend fun createNewSyncSpace(): SyncOutcome = operation {
        push(SyncCode.generate(), 0, "已开启云同步并上传当前数据", allowMerge = false)
    }

    suspend fun probeExistingCode(rawCode: String): BindProbeResult {
        if (!transport.isConfigured()) return BindProbeResult.NotConfigured
        val code = SyncCode.normalize(rawCode) ?: return BindProbeResult.Error(INVALID_CODE)
        return withContext(dispatchers.io) {
            syncMutex.withLock {
                try {
                    when (val result = transport.getSnapshot(code)) {
                        is SnapshotResult.Error -> BindProbeResult.Error(result.message)
                        SnapshotResult.NotFound -> if (backupRepository.hasUserData()) {
                            BindProbeResult.ReadyToPushLocal
                        } else BindProbeResult.BothEmpty
                        is SnapshotResult.Found -> if (backupRepository.hasUserData()) {
                            BindProbeResult.NeedsChoice(result.meta, result.snapshotJson)
                        } else BindProbeResult.ReadyToPullRemote(result.meta, result.snapshotJson)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    BindProbeResult.Error(e.message ?: "检查同步码失败")
                }
            }
        }
    }

    suspend fun completeBindExisting(
        canonicalCode: String,
        mergeWithLocal: Boolean,
        probedMeta: CloudSyncMeta?,
        probedSnapshotJson: String?,
        requireEmptyLocal: Boolean = false,
    ): SyncOutcome = operation {
        val code = SyncCode.normalize(canonicalCode) ?: return@operation SyncOutcome.Error(INVALID_CODE)
        when {
            probedMeta == null || probedSnapshotJson == null ->
                push(code, 0, "已绑定同步码并上传数据", allowMerge = false)
            mergeWithLocal -> {
                applyRemote(probedSnapshotJson, replace = false)
                push(code, probedMeta.revision, "已智能合并并同步完成", merged = true)
            }
            else -> {
                if (requireEmptyLocal && backupRepository.hasUserData()) {
                    return@operation SyncOutcome.Error("检测到本机已有新学习数据，请重新检查并选择合并或覆盖")
                }
                restore(code, probedMeta, probedSnapshotJson, "已从云端恢复数据")
            }
        }
    }

    suspend fun unbind() {
        syncMutex.withLock {
            synchronized(this) {
                debounceJob?.cancel()
                debounceJob = null
                prefs.clearBinding()
                ui.value = readState()
            }
        }
    }

    @Synchronized
    fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.autoSyncEnabled = enabled
        refresh()
        if (!enabled) debounceJob?.cancel()
        else if (prefs.dirty) schedulePush()
    }

    @Synchronized
    fun setWifiOnly(wifiOnly: Boolean) {
        prefs.wifiOnly = wifiOnly
        refresh()
    }

    @Synchronized
    fun markDirtyAndSchedulePush() {
        editVersion++
        if (prefs.syncCode == null) return
        prefs.dirty = true
        refresh()
        schedulePush()
    }

    private fun schedulePush() {
        if (!prefs.autoSyncEnabled || !transport.isConfigured()) return
        debounceJob?.cancel()
        debounceJob = appScope.launch {
            delay(4_000L)
            // A later edit must only cancel a pending timer, never an active upload.
            synchronized(this@CloudSyncManager) {
                if (debounceJob != coroutineContext[Job]) return@launch
                debounceJob = null
            }
            autoSync(foreground = false)
        }
    }

    private fun isAutoNetworkAllowed() = !prefs.wifiOnly || isWifiConnectedProvider()

    private fun canSync(foreground: Boolean) =
        prefs.autoSyncEnabled && transport.isConfigured() && prefs.syncCode != null &&
            isAutoNetworkAllowed() &&
            (if (foreground) nowProvider() - prefs.lastCheckAt >= 120_000L else prefs.dirty)

    fun onForeground() {
        if (canSync(foreground = true)) appScope.launch { autoSync(foreground = true) }
    }

    @Synchronized
    fun onBackground() {
        if (!canSync(foreground = false)) return
        debounceJob?.cancel()
        debounceJob = null
        appScope.launch { autoSync(foreground = false) }
    }

    private suspend fun autoSync(foreground: Boolean) {
        operation(shouldRun = { canSync(foreground) }) {
            sync(prefs.syncCode!!, foreground)
        }
    }

    suspend fun syncNow(): SyncOutcome = boundOperation { sync(it, foreground = false) }

    private suspend fun sync(code: String, foreground: Boolean): SyncOutcome {
        val result = transport.getMeta(code)
        if (foreground && result !is MetaResult.Error) prefs.lastCheckAt = nowProvider()
        return when (result) {
            is MetaResult.Error -> SyncOutcome.Error(result.message)
            MetaResult.NotFound -> push(code, 0)
            is MetaResult.Found -> {
                val meta = result.meta
                when {
                    meta.revision > prefs.lastRevision -> withSnapshot(code) { snapshot ->
                        if (prefs.lastRevision > 0 && !prefs.dirty) {
                            restore(code, snapshot.meta, snapshot.snapshotJson, "已拉取云端最新进度")
                        } else {
                            applyRemote(snapshot.snapshotJson, replace = false)
                            push(code, snapshot.meta.revision, "已合并双端进度并同步", merged = true)
                        }
                    }
                    prefs.dirty || prefs.lastRevision == 0 -> push(code, meta.revision)
                    else -> {
                        prefs.lastSyncedAt = nowProvider()
                        prefs.hasPrev = meta.hasPrev
                        prefs.prevUpdatedAt = meta.prevUpdatedAt ?: 0L
                        SyncOutcome.UpToDate(meta)
                    }
                }
            }
        }
    }

    suspend fun overwriteLocalFromCloud(): SyncOutcome = boundOperation { code ->
        withSnapshot(code) { restore(code, it.meta, it.snapshotJson, "已从云端恢复数据") }
    }

    suspend fun overwriteCloudFromLocal(): SyncOutcome = boundOperation { code ->
        push(code, prefs.lastRevision, "已用本地数据覆盖云端", force = true)
    }

    suspend fun rollbackCloudAndRestoreLocal(): SyncOutcome = boundOperation { code ->
        when (val result = transport.rollback(code, expectedRevision = prefs.lastRevision.takeIf { it > 0 })) {
            is RollbackResult.Ok -> restore(code, result.meta, result.snapshotJson, "已回滚云端并恢复本地数据")
            is RollbackResult.Error -> SyncOutcome.Error(result.message)
            is RollbackResult.Conflict -> SyncOutcome.Error(CONFLICT)
            RollbackResult.NoPrevious -> SyncOutcome.Error("云端没有可回滚的上一版本")
        }
    }

    private suspend fun withSnapshot(
        code: String,
        block: suspend (SnapshotResult.Found) -> SyncOutcome,
    ): SyncOutcome = when (val result = transport.getSnapshot(code)) {
        is SnapshotResult.Found -> block(result)
        is SnapshotResult.Error -> SyncOutcome.Error(result.message)
        SnapshotResult.NotFound -> SyncOutcome.Error(NO_SNAPSHOT)
    }

    private suspend fun applyRemote(json: String, replace: Boolean) {
        applyingRemote.set(true)
        var applied = false
        try {
            if (replace) backupRepository.replaceFromBackupJson(json, applySettings = true)
            else backupRepository.importBackupJson(json, applySettings = true)
            applied = true
        } finally {
            remoteSettingsAt = settingsStore.state.value.settingsUpdatedAt
            applyingRemote.set(false)
            if (applied) changes.value++
        }
    }

    private suspend fun restore(
        code: String, meta: CloudSyncMeta, json: String, message: String,
    ): SyncOutcome {
        val version = editVersion
        applyRemote(json, replace = true)
        save(code, meta, version)
        return SyncOutcome.Success(message, meta, dataChanged = true)
    }

    private suspend fun push(
        code: String,
        baseRevision: Int,
        message: String = "已上传本地进度",
        merged: Boolean = false,
        force: Boolean = false,
        allowMerge: Boolean = true,
    ): SyncOutcome {
        var revision = baseRevision
        var retries = 0
        while (true) {
            val version = editVersion
            val json = backupRepository.exportBackupJson()
            when (val result = transport.putSnapshot(code, revision, json, force)) {
                is PushResult.Ok -> {
                    save(code, result.meta, version)
                    return SyncOutcome.Success(
                        if (retries > 0 && !merged) "已合并双端进度并同步" else message,
                        result.meta, dataChanged = merged || retries > 0,
                    )
                }
                is PushResult.Error -> return SyncOutcome.Error(result.message)
                is PushResult.Conflict -> {
                    if (force || !allowMerge || retries >= 2) return SyncOutcome.Error(CONFLICT)
                    val latest = if (result.meta != null && result.snapshotJson != null) {
                        SnapshotResult.Found(result.meta, result.snapshotJson)
                    } else when (val fetched = transport.getSnapshot(code)) {
                        is SnapshotResult.Found -> fetched
                        is SnapshotResult.Error -> return SyncOutcome.Error(fetched.message)
                        SnapshotResult.NotFound -> return SyncOutcome.Error(NO_SNAPSHOT)
                    }
                    applyRemote(latest.snapshotJson, replace = false)
                    revision = latest.meta.revision
                    retries++
                }
            }
        }
    }

    @Synchronized
    private fun save(code: String, meta: CloudSyncMeta, version: Long) {
        val stillDirty = version != editVersion
        prefs.saveBinding(code, meta, nowProvider(), dirty = stillDirty)
        if (stillDirty) schedulePush()
    }

    private suspend fun boundOperation(block: suspend (String) -> SyncOutcome): SyncOutcome = operation {
        val code = prefs.syncCode ?: return@operation SyncOutcome.Error("尚未绑定同步码")
        block(code)
    }

    private suspend fun operation(
        shouldRun: () -> Boolean = { true },
        block: suspend () -> SyncOutcome,
    ): SyncOutcome = appScope.async(dispatchers.io) {
        syncMutex.withLock {
            if (!shouldRun()) return@withLock SyncOutcome.Skipped("暂不需要自动同步")
            if (!transport.isConfigured()) {
                refresh(CloudSyncStatus.NOT_CONFIGURED, error = NOT_CONFIGURED)
                return@withLock SyncOutcome.Error(NOT_CONFIGURED)
            }
            refresh(CloudSyncStatus.SYNCING)
            val outcome = try {
                block()
            } catch (e: CancellationException) {
                refresh(null)
                throw e
            } catch (e: Exception) {
                SyncOutcome.Error(e.message ?: "云同步失败，请稍后重试")
            }
            when (outcome) {
                is SyncOutcome.Success -> {
                    val status = if (outcome.message.contains("合并")) {
                        CloudSyncStatus.CONFLICT_RESOLVED
                    } else {
                        CloudSyncStatus.SUCCESS
                    }
                    refresh(status, outcome.message)
                }
                is SyncOutcome.UpToDate -> refresh(CloudSyncStatus.SUCCESS, "已是最新进度")
                is SyncOutcome.Error -> refresh(CloudSyncStatus.ERROR, error = outcome.message)
                is SyncOutcome.Skipped -> refresh(null)
            }
            outcome
        }
    }.await()

    @Synchronized
    private fun refresh(status: CloudSyncStatus?, message: String? = null, error: String? = null) {
        ui.value = readState(status).copy(lastMessage = message, lastError = error)
    }

    private fun refresh() {
        val current = ui.value
        refresh(current.status, current.lastMessage, current.lastError)
    }

    private fun readState(status: CloudSyncStatus? = null): CloudSyncUiState {
        val code = prefs.syncCode
        val configured = transport.isConfigured()
        return CloudSyncUiState(
            syncCode = code,
            maskedCode = code?.let(SyncCode::mask),
            autoSyncEnabled = prefs.autoSyncEnabled,
            wifiOnly = prefs.wifiOnly,
            status = status ?: when {
                !configured -> CloudSyncStatus.NOT_CONFIGURED
                code == null -> CloudSyncStatus.DISABLED
                else -> CloudSyncStatus.IDLE
            },
            lastSyncedAt = prefs.lastSyncedAt,
            lastRevision = prefs.lastRevision,
            hasPrev = prefs.hasPrev,
            prevUpdatedAt = prefs.prevUpdatedAt,
            dirty = prefs.dirty,
            isConfigured = configured,
        )
    }
}
