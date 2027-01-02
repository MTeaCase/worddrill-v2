package com.worddrill.app.util

import com.worddrill.app.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

class ApkDownloader(
    urls: List<String>,
    private val target: File,
) {

    constructor(url: String, target: File) : this(listOf(url), target)

    private val candidateUrls: List<String> = urls
        .map { it.trim() }
        .filter { it.startsWith("http://") || it.startsWith("https://") }
        .distinct()

    @Volatile
    private var cancelled = false

    @Volatile
    private var connection: HttpURLConnection? = null

    fun cancel() {
        cancelled = true
        runCatching { connection?.disconnect() }
    }

    fun download(
        onProgress: (percent: Int, done: Long, total: Long) -> Unit,
    ): Long = download(onProgress = onProgress, onSourceSwitch = { _, _, _ -> })

    fun download(
        onProgress: (percent: Int, done: Long, total: Long) -> Unit,
        onSourceSwitch: (attempt: Int, total: Int, url: String) -> Unit,
    ): Long = downloadFromCandidates(
        candidates = candidateUrls,
        attemptDownload = { url, progress -> downloadSingle(url, progress) },
        isCancelled = { cancelled },
        onProgress = onProgress,
        onSourceSwitch = onSourceSwitch,
    )

    private fun downloadSingle(
        url: String,
        onProgress: (percent: Int, done: Long, total: Long) -> Unit,
    ): Long {
        val conn = openFollowingRedirects(url)
        connection = conn
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw HttpStatusException(code)

            val total = conn.contentLengthLong
            val dir = target.parentFile
            if (dir != null && !dir.exists() && !dir.mkdirs()) throw IOException("无法创建下载目录")
            val tmp = File(dir, "${target.name}.tmp")
            if (tmp.exists()) tmp.delete()

            var done = 0L
            var lastPercent = -2
            var lastEmit = 0L
            try {
                conn.inputStream.use { input ->
                    tmp.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (cancelled) throw CancelledException()
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            done += read
                            val percent = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else -1
                            val now = System.currentTimeMillis()
                            if (percent != lastPercent || now - lastEmit > 200) {
                                lastPercent = percent
                                lastEmit = now
                                onProgress(percent, done, total)
                            }
                        }
                        out.flush()
                    }
                }
                if (cancelled) throw CancelledException()
                if (total > 0 && done != total) throw IOException("下载不完整（$done/$total 字节）")
                if (done <= 0L) throw IOException("下载内容为空")
                if (target.exists() && !target.delete()) throw IOException("无法清理旧文件")
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                return done
            } catch (e: Throwable) {
                runCatching { tmp.delete() }
                throw e
            }
        } finally {
            runCatching { conn.disconnect() }
            connection = null
        }
    }

    private fun openFollowingRedirects(startUrl: String, maxRedirects: Int = 5): HttpURLConnection {
        var currentUrl = startUrl
        repeat(maxRedirects + 1) {
            if (cancelled) throw CancelledException()
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("User-Agent", "WordDrill/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/octet-stream, */*")
            }
            connection = conn
            val code = try {
                conn.responseCode
            } catch (e: Throwable) {
                runCatching { conn.disconnect() }
                connection = null
                throw e
            }
            if (code in REDIRECT_CODES) {
                val location = conn.getHeaderField("Location")
                runCatching { conn.disconnect() }
                connection = null
                if (location.isNullOrBlank()) throw HttpStatusException(code)
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("重定向次数过多")
    }

    internal class HttpStatusException(val code: Int) : IOException("服务器返回 $code")

    private class CancelledException : IOException("已取消下载")

    companion object {

        private val REDIRECT_CODES = setOf(
            HttpURLConnection.HTTP_MOVED_PERM,
            HttpURLConnection.HTTP_MOVED_TEMP,
            HttpURLConnection.HTTP_SEE_OTHER,
            307,
            308,
        )

        internal fun downloadFromCandidates(
            candidates: List<String>,
            attemptDownload: (url: String, onProgress: (Int, Long, Long) -> Unit) -> Long,
            isCancelled: () -> Boolean = { false },
            onProgress: (percent: Int, done: Long, total: Long) -> Unit,
            onSourceSwitch: (attempt: Int, total: Int, url: String) -> Unit = { _, _, _ -> },
        ): Long {
            val urls = candidates.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (urls.isEmpty()) throw IOException("未配置下载地址")
            val errors = mutableListOf<String>()
            for ((index, url) in urls.withIndex()) {
                if (isCancelled()) throw CancelledException()
                if (index > 0) onSourceSwitch(index + 1, urls.size, url)
                try {
                    return attemptDownload(url, onProgress)
                } catch (e: CancelledException) {
                    throw e
                } catch (e: IOException) {
                    if (isCancelled()) throw CancelledException()
                    val host = runCatching { URL(url).host.ifBlank { url } }.getOrDefault(url)
                    errors += if (urls.size == 1) (e.message ?: "下载失败") else "$host: ${e.message ?: "下载失败"}"
                }
            }
            val msg = if (errors.size == 1) errors.first() else "所有下载源均失败（${errors.joinToString("；")}）"
            throw IOException(msg)
        }

        fun looksLikeApk(file: File): Boolean {
            if (!file.isFile || file.length() < 4) return false
            return runCatching {
                file.inputStream().use { input ->
                    val head = ByteArray(4)
                    if (input.read(head) != 4) return false
                    head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
                }
            }.getOrDefault(false)
        }

        fun md5(file: File): String = runCatching {
            val digest = MessageDigest.getInstance("MD5")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            val bytes = digest.digest()
            val sb = StringBuilder(bytes.size * 2)
            for (b in bytes) sb.append(String.format(Locale.US, "%02x", b))
            sb.toString()
        }.getOrDefault("")

        fun formatSize(bytes: Long): String = when {
            bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f GB", bytes / 1024.0 / 1024.0 / 1024.0)
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
            bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
