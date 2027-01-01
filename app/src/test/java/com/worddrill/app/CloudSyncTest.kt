package com.worddrill.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.worddrill.app.data.db.WordDb
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.data.repo.BackupRepository
import com.worddrill.app.data.repo.ReviewRepository
import com.worddrill.app.data.repo.WordBookRepository
import com.worddrill.app.data.sync.BindProbeResult
import com.worddrill.app.data.sync.CloudSyncManager
import com.worddrill.app.data.sync.CloudSyncMeta
import com.worddrill.app.data.sync.CloudSyncPrefs
import com.worddrill.app.data.sync.SyncCode
import com.worddrill.app.data.sync.SyncOutcome
import com.worddrill.app.data.sync.SyncTransport
import com.worddrill.app.data.sync.SyncTransport.MetaResult
import com.worddrill.app.data.sync.SyncTransport.PushResult
import com.worddrill.app.data.sync.SyncTransport.RollbackResult
import com.worddrill.app.data.sync.SyncTransport.SnapshotResult
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.next.AppMode
import com.worddrill.app.domain.next.NextBookId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class CloudSyncTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun syncCodeGenerateNormalizeAndMask() {
        repeat(10) {
            val generated = SyncCode.generate()
            assertEquals(generated, SyncCode.normalize(generated))
        }
        val code = "WD-ABCD-EFGH-JKLM-NPQR-2345"
        assertEquals(code, SyncCode.normalize(" wd abcd efgh jklm npqr 2345 "))
        assertEquals(code, SyncCode.normalize(code.replace("-", "")))
        for (invalid in "0O1I") assertNull(SyncCode.normalize(code.replace('A', invalid)))
        assertNull(SyncCode.normalize("WD-AAAA-AAAA-AAAA-AAAA-AAAA"))
        assertEquals("WD-ABCD-••••-••••-••••-2345", SyncCode.mask(code))
    }

    @Test
    fun settingsStoreExportApplyAndTimestamp() {
        val store = SettingsStore(context)
        val initial = store.snapshot()
        store.setDailyGoal(45)
        val at = store.snapshot().settingsUpdatedAt
        assertTrue(at > initial.settingsUpdatedAt)
        val exported = store.exportSyncableSettingsJson()
        assertEquals(45, exported.getInt("dailyGoal"))
        for (key in listOf("ttsEnabled", "reminderEnabled", "autoBackupEnabled")) {
            assertFalse(exported.has(key))
        }

        val incoming = JSONObject(exported.toString()).put("dailyGoal", 60)
        assertFalse(store.applySyncableSettingsJson(incoming, at - 1))
        assertFalse(store.applySyncableSettingsJson(incoming, at))
        assertEquals(45, store.snapshot().dailyGoal)
        assertTrue(store.applySyncableSettingsJson(incoming, at + 1))
        assertEquals(60, store.snapshot().dailyGoal)
        assertEquals(at + 1, store.snapshot().settingsUpdatedAt)

        // A fixed old timestamp makes accidental writes visible even with a frozen clock.
        assertTrue(store.applySyncableSettingsJson(exported, 1L, force = true))
        assertEquals(45, store.snapshot().dailyGoal)
        assertEquals(1L, store.snapshot().settingsUpdatedAt)
        store.setTtsEnabled(!initial.ttsEnabled)
        assertEquals(1L, store.snapshot().settingsUpdatedAt)
        store.setReminderEnabled(!initial.reminderEnabled)
        assertEquals(1L, store.snapshot().settingsUpdatedAt)
        store.setAutoBackupEnabled(!initial.autoBackupEnabled)
        assertEquals(1L, store.snapshot().settingsUpdatedAt)
        store.setSelfRatingEnabled(!initial.selfRatingEnabled)
        assertTrue(store.snapshot().settingsUpdatedAt > 1L)
    }

    @Test
    fun appModeAndNextSettingsStayLocalWhenCloudIsBound() = runTest {
        withCloud {
            setDays(1)
            createSpace()
            val at = settings.snapshot().settingsUpdatedAt
            settings.setAppMode(AppMode.NEXT)
            testScheduler.runCurrent()
            assertEquals(AppMode.NEXT, settings.snapshot().appMode)
            assertEquals(at, settings.snapshot().settingsUpdatedAt)
            assertFalse(manager.state.value.dirty)

            settings.setNextSelectedBook(NextBookId.CET4)
            testScheduler.runCurrent()
            assertEquals(NextBookId.CET4, settings.snapshot().nextSelectedBook)
            assertEquals(at, settings.snapshot().settingsUpdatedAt)
            assertFalse(manager.state.value.dirty)

            assertFalse(settings.snapshot().nextOnboardingDone)
            assertFalse(settings.snapshot().nextEnglishUi)
            settings.setNextOnboardingDone(true)
            testScheduler.runCurrent()
            assertTrue(settings.snapshot().nextOnboardingDone)
            assertFalse(settings.snapshot().nextEnglishUi)
            assertEquals(at, settings.snapshot().settingsUpdatedAt)
            assertFalse(manager.state.value.dirty)

            settings.setNextEnglishUi(true)
            testScheduler.runCurrent()
            assertTrue(settings.snapshot().nextEnglishUi)
            assertEquals(at, settings.snapshot().settingsUpdatedAt)
            assertFalse(manager.state.value.dirty)
            assertRevision(1, 1)

            settings.setDailyGoal(45)
            testScheduler.runCurrent()
            assertTrue(manager.state.value.dirty)
        }
    }

    @Test
    fun syncableJsonExcludesAndIgnoresAppModeAndNextSettings() {
        val store = SettingsStore(context)
        store.setAppMode(AppMode.NEXT)
        store.setNextSelectedBook(NextBookId.CET4)
        store.setNextOnboardingDone(true)
        store.setNextEnglishUi(true)
        val exported = store.exportSyncableJson()
        assertFalse(exported.has("appMode"))
        assertFalse(exported.has("nextSelectedBook"))
        assertFalse(exported.has("nextOnboardingDone"))
        assertFalse(exported.has("nextEnglishUi"))
        assertFalse(exported.has("next_onboarding_done"))
        assertFalse(exported.has("next_english_ui"))

        val incoming = JSONObject()
            .put("appMode", AppMode.STANDARD.name)
            .put("nextSelectedBook", NextBookId.GAOKAO_3500.id)
            .put("nextOnboardingDone", false)
            .put("nextEnglishUi", false)
            .put("next_onboarding_done", false)
            .put("next_english_ui", false)
        val before = store.snapshot()
        assertFalse(store.importSyncableJson(incoming, before.settingsUpdatedAt + 1))
        assertEquals(before, store.snapshot())

        incoming.put("dailyGoal", 45)
        assertTrue(store.importSyncableJson(incoming, before.settingsUpdatedAt + 1))
        assertEquals(45, store.snapshot().dailyGoal)
        assertEquals(AppMode.NEXT, store.snapshot().appMode)
        assertEquals(NextBookId.CET4, store.snapshot().nextSelectedBook)
        val reloaded = SettingsStore(context).snapshot()
        assertTrue(reloaded.nextOnboardingDone)
        assertTrue(reloaded.nextEnglishUi)
    }

    @Test
    fun backupV3MergeReviewAndMistakesByLastAt() = runTest {
        WordDb(context).use { helper ->
            val settings = SettingsStore(context)
            settings.setDailyGoal(45)
            val repo = backups(helper, settings, AppDispatchers())
            assertFalse(repo.hasUserData())
            val backup = JSONObject(repo.exportBackupJson())
            assertEquals(3, backup.getInt("version"))
            assertEquals(45, backup.getJSONObject("settings").getInt("dailyGoal"))
            assertEquals(settings.snapshot().settingsUpdatedAt, backup.getLong("settingsUpdatedAt"))

            val db = helper.writableDatabase
            db.execSQL("INSERT INTO books(name, builtin, created_at) VALUES('Sync fixture', 1, 0)")
            db.execSQL(
                "INSERT INTO words(book_id, ord, word, meaning, created_at) " +
                    "SELECT _id, 1, 'syncfixture', 'fixture', 0 FROM books WHERE name = 'Sync fixture'",
            )
            assertFalse(repo.hasUserData())
            suspend fun importProgress(at: Long, level: Int, wrong: Int, streak: Int, mode: String) {
                val review = JSONObject().put("w", "syncfixture").put("lastAt", at)
                    .put("level", level).put("dueAt", at + 1000)
                val mistake = JSONObject().put("w", "syncfixture").put("lastAt", at)
                    .put("wrong", wrong).put("streak", streak).put("mode", mode)
                backup.put("review", JSONArray().put(review))
                backup.put("mistakes", JSONArray().put(mistake))
                repo.importBackupJson(backup.toString())
            }
            suspend fun assertLatest(wrong: Int) {
                val result = JSONObject(repo.exportBackupJson())
                val review = result.getJSONArray("review").getJSONObject(0)
                assertEquals(200L, review.getLong("lastAt"))
                assertEquals(3, review.getInt("level"))
                assertEquals(1200L, review.getLong("dueAt"))
                val mistake = result.getJSONArray("mistakes").getJSONObject(0)
                assertEquals(200L, mistake.getLong("lastAt"))
                assertEquals(1, mistake.getInt("streak"))
                assertEquals("ZH_EN", mistake.getString("mode"))
                assertEquals(wrong, mistake.getInt("wrong"))
            }
            importProgress(100, 1, 7, 0, "EN_ZH")
            assertTrue(repo.hasUserData())
            importProgress(200, 3, 2, 1, "ZH_EN")
            assertLatest(7)
            importProgress(150, 5, 9, 2, "EN_ZH")
            assertLatest(9)
        }
    }

    @Test
    fun cloudSyncCreateBindProbeAndChoice() = runTest {
        withCloud {
            setDays(1)
            val code = createSpace()
            manager.unbind()
            assertEquals(BindProbeResult.ReadyToPushLocal, manager.probeExistingCode(SyncCode.generate()))
            setDays()
            val pull = manager.probeExistingCode(code) as BindProbeResult.ReadyToPullRemote
            assertEquals(1, pull.meta.revision)
            assertEquals(cloud.current.snapshotJson, pull.snapshotJson)

            setDays(2)
            val merge = manager.probeExistingCode(code) as BindProbeResult.NeedsChoice
            assertSuccess(manager.completeBindExisting(code, mergeWithLocal = true, merge.meta, merge.snapshotJson))
            assertEquals(code, manager.state.value.syncCode)
            assertRevision(2, 1, 2)

            manager.unbind()
            setDays(3)
            val replace = manager.probeExistingCode(code) as BindProbeResult.NeedsChoice
            assertSuccess(manager.completeBindExisting(code, mergeWithLocal = false, replace.meta, replace.snapshotJson))
            assertEquals(code, manager.state.value.syncCode)
            assertRevision(2, 1, 2)
        }
    }

    @Test
    fun cloudSyncConflictAutoMergeAndRollback() = runTest {
        withCloud {
            setDays(1)
            createSpace()
            val original = cloud.current.snapshotJson
            setDays(1, 2)
            manager.markDirtyAndSchedulePush()
            cloud.concurrentWrite = withDays(original, 1, 3)
            assertSuccess(manager.syncNow())
            assertEquals(1, cloud.conflicts)
            assertEquals(listOf(0, 1, 2), cloud.pushBases)
            assertRevision(3, 1, 2, 3)

            // A clean client must accept the deletion without re-uploading day 2.
            cloud.publish(withDays(original, 1, 3))
            assertSuccess(manager.syncNow())
            assertRevision(4, 1, 3)
            assertTrue(manager.state.value.hasPrev)
            val beforeRollback = manager.remoteChangeSeq.value
            assertSuccess(manager.rollbackCloudAndRestoreLocal())
            assertEquals(beforeRollback + 1, manager.remoteChangeSeq.value)
            assertRevision(5, 1, 2, 3)

            manager.setAutoSyncEnabled(true)
            manager.setWifiOnly(true)
            // Let the foreground cooldown from the rollback expire before the next edit.
            testScheduler.advanceTimeBy(120_001L)
            setDays(1, 2, 3, 4)
            manager.markDirtyAndSchedulePush()
            val checks = cloud.metaChecks
            manager.onForeground()
            testScheduler.runCurrent()
            manager.onBackground()
            testScheduler.advanceTimeBy(4_001L)
            testScheduler.runCurrent()
            assertEquals(checks, cloud.metaChecks)
            assertEquals(5, cloud.current.meta.revision)
            assertTrue(manager.state.value.dirty)
            assertSuccess(manager.syncNow())
            assertEquals(checks + 1, cloud.metaChecks)
            assertRevision(6, 1, 2, 3, 4)
        }
    }

    private fun backups(helper: WordDb, settings: SettingsStore, dispatchers: AppDispatchers) =
        BackupRepository(
            context, helper, WordBookRepository(context, helper, dispatchers),
            ReviewRepository(helper, dispatchers), dispatchers, settings,
        )

    private suspend fun TestScope.withCloud(block: suspend Fixture.() -> Unit) {
        WordDb(context).use { helper ->
            val dispatcher = StandardTestDispatcher(testScheduler)
            val dispatchers = AppDispatchers(io = dispatcher, dbWrite = dispatcher)
            val settings = SettingsStore(context)
            val repo = backups(helper, settings, dispatchers)
            val cloud = FakeTransport()
            val manager = CloudSyncManager(
                context, settings, repo, CloudSyncPrefs(context), cloud, backgroundScope, dispatchers,
                isWifiConnectedProvider = { false }, nowProvider = { 1_000_000L + testScheduler.currentTime },
            )
            Fixture(repo, cloud, manager, settings).block()
        }
    }

    private class Fixture(
        val repo: BackupRepository,
        val cloud: FakeTransport,
        val manager: CloudSyncManager,
        val settings: SettingsStore,
    ) {
        fun assertSuccess(result: SyncOutcome) {
            assertTrue(result.toString(), result is SyncOutcome.Success)
        }

        suspend fun createSpace(): String {
            assertSuccess(manager.createNewSyncSpace())
            val code = requireNotNull(manager.state.value.syncCode)
            assertEquals(code, cloud.code)
            assertRevision(1, 1)
            return code
        }

        private fun date(day: Int) = "2026-01-0$day"

        fun withDays(json: String, vararg days: Int): String {
            val daily = JSONArray()
            for (day in days) daily.put(JSONObject().put("d", date(day)).put("a", 2).put("c", 1))
            return JSONObject(json).put("daily", daily).toString()
        }

        suspend fun setDays(vararg days: Int) {
            repo.replaceFromBackupJson(withDays(repo.exportBackupJson(), *days), applySettings = false)
        }

        suspend fun assertRevision(revision: Int, vararg days: Int) {
            assertEquals(revision, manager.state.value.lastRevision)
            assertFalse(manager.state.value.dirty)
            assertEquals(revision, cloud.current.meta.revision)
            for (json in listOf(repo.exportBackupJson(), cloud.current.snapshotJson)) {
                val daily = JSONObject(json).getJSONArray("daily")
                assertEquals(days.map(::date), List(daily.length()) { daily.getJSONObject(it).getString("d") })
            }
        }
    }

    private class FakeTransport : SyncTransport {
        var code: String? = null
        lateinit var current: SnapshotResult.Found
        private var previous: SnapshotResult.Found? = null
        var concurrentWrite: String? = null
        var conflicts = 0
        var metaChecks = 0
        val pushBases = mutableListOf<Int>()

        override fun isConfigured() = true

        override suspend fun getMeta(syncCode: String): MetaResult {
            metaChecks++
            return if (code == syncCode) MetaResult.Found(current.meta) else MetaResult.NotFound
        }

        override suspend fun getSnapshot(syncCode: String): SnapshotResult =
            if (code == syncCode) current else SnapshotResult.NotFound

        fun publish(json: String) {
            previous = if (::current.isInitialized) current else null
            val old = previous?.meta
            val revision = (old?.revision ?: 0) + 1
            val meta = CloudSyncMeta(
                revision = revision, updatedAt = revision * 1000L, schemaVersion = 3,
                payloadBytes = json.toByteArray().size.toLong(), sha256 = "", deviceName = "Fake",
                clientPlatform = "android", hasPrev = old != null, prevRevision = old?.revision,
                prevUpdatedAt = old?.updatedAt,
            )
            current = SnapshotResult.Found(meta, json)
        }

        override suspend fun putSnapshot(
            syncCode: String, baseRevision: Int, snapshotJson: String, force: Boolean,
        ): PushResult {
            check(code == null || code == syncCode)
            pushBases += baseRevision
            // Another client wins the race after getMeta, producing a 409 on this PUT.
            concurrentWrite?.let {
                concurrentWrite = null
                publish(it)
            }
            val revision = if (code == null) 0 else current.meta.revision
            if (!force && baseRevision != revision) {
                conflicts++
                return PushResult.Conflict(current.meta, current.snapshotJson)
            }
            code = syncCode
            publish(snapshotJson)
            return PushResult.Ok(current.meta)
        }

        override suspend fun rollback(syncCode: String, expectedRevision: Int?): RollbackResult {
            check(syncCode == code)
            if (expectedRevision != null && expectedRevision != current.meta.revision) {
                return RollbackResult.Conflict(current.meta)
            }
            val prior = previous ?: return RollbackResult.NoPrevious
            publish(prior.snapshotJson)
            return RollbackResult.Ok(current.meta, current.snapshotJson)
        }
    }
}
