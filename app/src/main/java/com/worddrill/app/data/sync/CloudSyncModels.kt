package com.worddrill.app.data.sync

import androidx.compose.runtime.Immutable
import org.json.JSONObject

@Immutable
data class CloudSyncMeta(
    val revision: Int,
    val updatedAt: Long,
    val schemaVersion: Int,
    val payloadBytes: Long,
    val sha256: String,
    val deviceName: String,
    val clientPlatform: String,
    val hasPrev: Boolean,
    val prevRevision: Int?,
    val prevUpdatedAt: Long?,
) {
    companion object {
        fun fromJson(obj: JSONObject) = CloudSyncMeta(
            revision = obj.getInt("revision"),
            updatedAt = obj.getLong("updatedAt"),
            schemaVersion = obj.optInt("schemaVersion"),
            payloadBytes = obj.optLong("payloadBytes"),
            sha256 = obj.optString("sha256"),
            deviceName = obj.optString("deviceName"),
            clientPlatform = obj.optString("clientPlatform"),
            hasPrev = obj.optBoolean("hasPrev"),
            prevRevision = if (obj.isNull("prevRevision")) null else obj.getInt("prevRevision"),
            prevUpdatedAt = if (obj.isNull("prevUpdatedAt")) null else obj.getLong("prevUpdatedAt"),
        )
    }
}

enum class CloudSyncStatus {
    DISABLED, IDLE, SYNCING, SUCCESS, CONFLICT_RESOLVED, ERROR, NOT_CONFIGURED
}

@Immutable
data class CloudSyncUiState(
    val syncCode: String? = null,
    val maskedCode: String? = null,
    val autoSyncEnabled: Boolean = true,
    val wifiOnly: Boolean = false,
    val status: CloudSyncStatus = CloudSyncStatus.DISABLED,
    val lastSyncedAt: Long = 0L,
    val lastRevision: Int = 0,
    val hasPrev: Boolean = false,
    val prevUpdatedAt: Long = 0L,
    val dirty: Boolean = false,
    val isConfigured: Boolean = false,
    val lastMessage: String? = null,
    val lastError: String? = null,
)

sealed class BindProbeResult {
    data object ReadyToPushLocal : BindProbeResult()
    data class ReadyToPullRemote(val meta: CloudSyncMeta, val snapshotJson: String) : BindProbeResult()
    data class NeedsChoice(val meta: CloudSyncMeta, val snapshotJson: String) : BindProbeResult()
    data object BothEmpty : BindProbeResult()
    data object NotConfigured : BindProbeResult()
    data class Error(val message: String) : BindProbeResult()
}

sealed class SyncOutcome {
    data class Success(val message: String, val meta: CloudSyncMeta?, val dataChanged: Boolean) : SyncOutcome()
    data class UpToDate(val meta: CloudSyncMeta?) : SyncOutcome()
    data class Skipped(val reason: String) : SyncOutcome()
    data class Error(val message: String) : SyncOutcome()
}
