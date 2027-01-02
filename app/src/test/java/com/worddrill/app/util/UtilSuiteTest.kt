package com.worddrill.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.Charset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UtilSuiteTest {

    @Test
    fun smartParserAndExampleClientWork() {
        val raw = """{"ok":true,"markdown":"```md\n| 英文 | 词性 | 汉语 |\n|---|---|\n| test | n. | 测试 |\n```"}"""
        val res = SmartParser.parseResponse(raw)
        assertEquals(1, res.count)
        assertTrue(res.markdown.contains("| test | n. | 测试 |"))

        assertEquals("https://a.xyz/api/example", ExampleClient.url("https://a.xyz/api/smart-parse"))
    }

    @Test
    fun updaterAndTtsPackManifestParsing() {
        val json = """{"versionCode":201,"versionName":"2.0.1","url":"https://x.com/a.apk","urls":["https://y.com/a.apk","https://x.com/a.apk"],"size":123,"md5":"abc"}"""
        val info = Updater.parseManifest(json)
        assertNotNull(info)
        assertEquals(201, info!!.versionCode)
        assertEquals(listOf("https://x.com/a.apk", "https://y.com/a.apk"), info.downloadUrls)

        val giteeJson = """{"versionCode":222,"versionName":"2.2.7","url":"https://gitee.com/MTeaCase/worddrill/releases/download/v2.2.7/WordDrill-2.2.7.apk"}"""
        val giteeInfo = Updater.parseManifest(giteeJson)
        assertEquals(
            listOf(
                "https://gitee.com/MTeaCase/worddrill/releases/download/v2.2.7/WordDrill-2.2.7.apk",
                "https://github.com/MTeaCase/worddrill-v2/releases/download/v2.2.7/WordDrill-2.2.7.apk",
            ),
            giteeInfo?.downloadUrls,
        )

        val urlsOnlyJson = """{"versionCode":223,"versionName":"2.2.8","urls":["https://a.com/app.apk","https://b.com/app.apk"]}"""
        val urlsOnly = Updater.parseManifest(urlsOnlyJson)
        assertEquals("https://a.com/app.apk", urlsOnly?.url)
        assertEquals(listOf("https://a.com/app.apk", "https://b.com/app.apk"), urlsOnly?.downloadUrls)

        val picked = Updater.fetch(listOf("u1", "u2"), 200) { url ->
            if (url == "u1") throw RuntimeException("timeout")
            info
        }
        assertEquals(201, picked?.versionCode)

        val merged = Updater.fetch(listOf("u1", "u2"), 200) { url ->
            if (url == "u1") info.copy(url = "https://m1.com/a.apk", urls = listOf("https://m1.com/a.apk"))
            else info.copy(url = "https://m2.com/a.apk", urls = listOf("https://m2.com/a.apk"))
        }
        assertEquals(listOf("https://m1.com/a.apk", "https://m2.com/a.apk"), merged?.downloadUrls)

        val pack = TtsPack.parse(json)
        assertNotNull(pack)
        assertEquals(listOf("https://x.com/a.apk", "https://y.com/a.apk"), pack?.downloadUrls)
        val giteeTts = TtsPack.parse("""{"versionCode":4,"versionName":"1.0.3","url":"https://gitee.com/MTeaCase/worddrilltts/releases/download/v1.0.3/WordDrill-tts-engine-1.0.3.apk"}""")
        assertEquals(
            listOf(
                "https://gitee.com/MTeaCase/worddrilltts/releases/download/v1.0.3/WordDrill-tts-engine-1.0.3.apk",
                "https://github.com/MTeaCase/worddrilltts/releases/download/v1.0.3/WordDrill-tts-engine-1.0.3.apk",
            ),
            giteeTts?.downloadUrls,
        )
        assertEquals(TtsPack.SheetMode.UNSUPPORTED, TtsPack.modeFor(false, 0, pack))
        assertEquals(TtsPack.SheetMode.NOT_INSTALLED, TtsPack.modeFor(true, 0, pack))
        assertEquals(TtsPack.SheetMode.UPDATE, TtsPack.modeFor(true, 1, pack))
        assertEquals(TtsPack.SheetMode.NO_MANIFEST, TtsPack.modeFor(true, 0, null))
        assertNull(TtsPack.parse("{}"))
    }

    @Test
    fun apkDownloaderFallsBackAcrossMirrorsAndStopsOnCancel() {
        val tried = mutableListOf<String>()
        val switches = mutableListOf<Pair<Int, Int>>()
        val bytes = ApkDownloader.downloadFromCandidates(
            candidates = listOf("https://gitee.com/a.apk", "https://github.com/a.apk"),
            attemptDownload = { url, _ ->
                tried += url
                if (url.contains("gitee")) throw ApkDownloader.HttpStatusException(502)
                42L
            },
            onProgress = { _, _, _ -> },
            onSourceSwitch = { attempt, total, _ -> switches += attempt to total },
        )
        assertEquals(42L, bytes)
        assertEquals(listOf("https://gitee.com/a.apk", "https://github.com/a.apk"), tried)
        assertEquals(listOf(2 to 2), switches)

        val cancelledTried = mutableListOf<String>()
        var cancelled = false
        val failed = runCatching {
            ApkDownloader.downloadFromCandidates(
                candidates = listOf("https://gitee.com/a.apk", "https://github.com/a.apk"),
                attemptDownload = { url, _ ->
                    cancelledTried += url
                    cancelled = true
                    throw ApkDownloader.HttpStatusException(502)
                },
                isCancelled = { cancelled },
                onProgress = { _, _, _ -> },
            )
        }.exceptionOrNull()
        assertNotNull(failed)
        assertEquals(listOf("https://gitee.com/a.apk"), cancelledTried)

        val allFailed = runCatching {
            ApkDownloader.downloadFromCandidates(
                candidates = listOf("https://gitee.com/a.apk", "https://github.com/a.apk"),
                attemptDownload = { _, _ -> throw ApkDownloader.HttpStatusException(502) },
                onProgress = { _, _, _ -> },
            )
        }.exceptionOrNull()
        assertNotNull(allFailed)
        assertTrue(allFailed!!.message!!.contains("gitee.com"))
        assertTrue(allFailed.message!!.contains("github.com"))
    }

    @Test
    fun textFilesDecodesUtf8BomAndGbk() {
        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "你好".toByteArray(Charsets.UTF_8)
        assertEquals("你好", TextFiles.decode(utf8Bom))

        val gbk = "中文词表".toByteArray(Charset.forName("GB18030"))
        assertEquals("中文词表", TextFiles.decode(gbk))
    }

    @Test
    fun aboutConfigParsesFields() {
        val fallback = AboutInfo("单词练习", "2.0", "dev", "sum", emptyList(), "")
        val parsed = AboutConfig.parse("名称 = WordDrill\n版本 = 2.0.0\n信息 = 架构 | Compose", fallback)
        assertEquals("WordDrill", parsed.name)
        assertEquals("2.0.0", parsed.version)
        assertEquals(1, parsed.rows.size)
    }
}
