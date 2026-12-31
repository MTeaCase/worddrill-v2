package com.worddrill.app.data.sync

import android.os.Build
import com.worddrill.app.BuildConfig
import com.worddrill.app.data.sync.SyncTransport.MetaResult
import com.worddrill.app.data.sync.SyncTransport.PushResult
import com.worddrill.app.data.sync.SyncTransport.RollbackResult
import com.worddrill.app.data.sync.SyncTransport.SnapshotResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

interface SyncTransport {
    sealed class MetaResult {
        data class Found(val meta: CloudSyncMeta) : MetaResult()
        data object NotFound : MetaResult()
        data class Error(val message: String, val code: Int = 0) : MetaResult()
    }

    sealed class SnapshotResult {
        data class Found(val meta: CloudSyncMeta, val snapshotJson: String) : SnapshotResult()
        data object NotFound : SnapshotResult()
        data class Error(val message: String, val code: Int = 0) : SnapshotResult()
    }

    sealed class PushResult {
        data class Ok(val meta: CloudSyncMeta) : PushResult()
        data class Conflict(val meta: CloudSyncMeta?, val snapshotJson: String?) : PushResult()
        data class Error(val message: String, val code: Int = 0) : PushResult()
    }

    sealed class RollbackResult {
        data class Ok(val meta: CloudSyncMeta, val snapshotJson: String) : RollbackResult()
        data object NoPrevious : RollbackResult()
        data class Conflict(val meta: CloudSyncMeta?) : RollbackResult()
        data class Error(val message: String, val code: Int = 0) : RollbackResult()
    }

    fun isConfigured(): Boolean
    suspend fun getMeta(syncCode: String): MetaResult
    suspend fun getSnapshot(syncCode: String): SnapshotResult
    suspend fun putSnapshot(
        syncCode: String,
        baseRevision: Int,
        snapshotJson: String,
        force: Boolean = false,
    ): PushResult
    suspend fun rollback(syncCode: String, expectedRevision: Int? = null): RollbackResult
}

class HttpCloudSyncClient(
    private val baseUrlProvider: () -> String = { BuildConfig.CLOUD_SYNC_URL },
    private val deviceNameProvider: () -> String = { Build.MODEL.orEmpty().ifBlank { "Android" } },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SyncTransport {
    private fun baseUrl() = baseUrlProvider().trim().trimEnd('/')
    private fun configured(url: String) = url.startsWith("https://") || url.startsWith("http://")
    override fun isConfigured() = configured(baseUrl())

    override suspend fun getMeta(syncCode: String): MetaResult =
        request<MetaResult>(syncCode, "GET", "meta", MetaResult::Error) { status, json ->
            when {
                status == 200 -> MetaResult.Found(CloudSyncMeta.fromJson(json))
                status == 404 && json.optString("error") == "VAULT_NOT_FOUND" -> MetaResult.NotFound
                else -> null
            }
        }

    override suspend fun getSnapshot(syncCode: String): SnapshotResult =
        request<SnapshotResult>(syncCode, "GET", "snapshot", SnapshotResult::Error) { status, json ->
            when {
                status == 200 -> SnapshotResult.Found(json.meta(), json.snapshot())
                status == 404 && json.optString("error") == "VAULT_NOT_FOUND" -> SnapshotResult.NotFound
                else -> null
            }
        }

    override suspend fun putSnapshot(
        syncCode: String,
        baseRevision: Int,
        snapshotJson: String,
        force: Boolean,
    ): PushResult = request<PushResult>(syncCode, "PUT", "snapshot", PushResult::Error, body = {
        JSONObject().put("baseRevision", baseRevision).put("force", force)
            .put("snapshot", JSONObject(snapshotJson))
    }) { status, json ->
        when (status) {
            200 -> PushResult.Ok(json.meta())
            409 -> PushResult.Conflict(json.optionalMeta(), json.optJSONObject("snapshot")?.toString())
            else -> null
        }
    }

    override suspend fun rollback(syncCode: String, expectedRevision: Int?): RollbackResult =
        request<RollbackResult>(syncCode, "POST", "rollback", RollbackResult::Error, body = {
            JSONObject().put("expectedRevision", expectedRevision)
        }) { status, json ->
            when {
                status == 200 -> RollbackResult.Ok(json.meta(), json.snapshot())
                status == 404 && json.optString("error") == "NO_PREVIOUS_SNAPSHOT" -> RollbackResult.NoPrevious
                status == 409 -> RollbackResult.Conflict(json.optionalMeta())
                else -> null
            }
        }

    private fun JSONObject.meta() = CloudSyncMeta.fromJson(getJSONObject("meta"))
    private fun JSONObject.optionalMeta() = optJSONObject("meta")?.let(CloudSyncMeta::fromJson)
    private fun JSONObject.snapshot() = getJSONObject("snapshot").toString()

    private suspend fun <T : Any> request(
        syncCode: String,
        method: String,
        endpoint: String,
        error: (String, Int) -> T,
        body: (() -> JSONObject)? = null,
        parse: (Int, JSONObject) -> T?,
    ): T = withContext(ioDispatcher) {
        val base = baseUrl()
        if (!configured(base)) return@withContext error("尚未配置云同步服务", 0)
        val code = SyncCode.normalize(syncCode)
            ?: return@withContext error("同步码格式不正确，请核对后重试", 0)
        var status = 0
        try {
            val connection = URL("$base/api/v1/sync/$endpoint").openConnection() as HttpURLConnection
            try {
                connection.apply {
                    requestMethod = method
                    instanceFollowRedirects = false
                    useCaches = false
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    setRequestProperty("Authorization", "Bearer $code")
                    setRequestProperty("X-WordDrill-Client", "android")
                    val device = deviceNameProvider().filter { it in ' '..'~' }.trim().take(64)
                    setRequestProperty("X-WordDrill-Device", device.ifBlank { "Android" })
                    if (body != null) {
                        val bytes = body().toString().toByteArray(Charsets.UTF_8)
                        if (bytes.size > MAX_PAYLOAD_BYTES) {
                            return@withContext error("同步数据超过 5 MiB 上限，无法上传", 413)
                        }
                        doOutput = true
                        setFixedLengthStreamingMode(bytes.size)
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        outputStream.use { it.write(bytes) }
                    }
                }
                status = connection.responseCode
                val rawBody = if (status in 200..299) {
                    connection.inputStream.bufferedReader().use { it.readText() }
                } else {
                    connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                }
                val json = if (status in 200..299) {
                    JSONObject(rawBody)
                } else {
                    runCatching { JSONObject(rawBody.ifBlank { "{}" }) }.getOrDefault(JSONObject())
                }
                parse(status, json) ?: error(httpError(status, json.optString("error")), status)
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            error("网络连接失败，请检查网络后重试", status)
        } catch (_: JSONException) {
            error("同步数据格式异常，请稍后重试", status)
        } catch (_: IllegalArgumentException) {
            error("云同步服务配置异常", status)
        }
    }

    private fun httpError(status: Int, code: String) = when {
        status == 400 && code == "INVALID_BODY" -> "同步请求格式无效，请更新应用后重试"
        status == 401 -> "同步码无效，请核对后重试"
        status == 404 && code == "NOT_FOUND" -> "云同步接口路径异常，请检查服务配置"
        status == 404 -> "未找到云端数据"
        status == 409 -> "云端版本已变化，请重试"
        status == 413 || code == "PAYLOAD_TOO_LARGE" -> "同步数据超过 5 MiB 上限，无法上传"
        status in 500..599 -> "云同步服务暂时不可用，请稍后重试"
        else -> "同步请求失败，请稍后重试"
    }

    companion object {
        private const val MAX_PAYLOAD_BYTES = 5 * 1024 * 1024
    }
}
