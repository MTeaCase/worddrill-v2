package com.worddrill.app.data.repo

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import com.worddrill.app.data.db.WordDb
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.next.NextAttempt
import com.worddrill.app.domain.next.NextBookId
import com.worddrill.app.domain.next.NextCatalog
import com.worddrill.app.domain.next.NextCefrLevel
import com.worddrill.app.domain.next.NextDayCount
import com.worddrill.app.domain.next.NextDays
import com.worddrill.app.domain.next.NextExample
import com.worddrill.app.domain.next.NextFlashMastery
import com.worddrill.app.domain.next.NextLearningSnapshot
import com.worddrill.app.domain.next.NextPhrase
import com.worddrill.app.domain.next.NextProgress
import com.worddrill.app.domain.next.NextScheduler
import com.worddrill.app.domain.next.NextSense
import com.worddrill.app.domain.next.NextWord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

class NextRepository(
    private val context: Context,
    private val dbHelper: WordDb,
    private val dispatchers: AppDispatchers,
    private val onDataMutated: () -> Unit,
) {
    private val catalogs = ConcurrentHashMap<NextBookId, NextCatalog>()
    private val lexiconLock = Any()
    @Volatile private var globalCefrCounts: Map<NextCefrLevel, Int>? = null

    fun cachedCatalog(bookId: NextBookId): NextCatalog? = catalogs[bookId]

    suspend fun loadCatalog(bookId: NextBookId): Result<NextCatalog> = withContext(dispatchers.io) {
        try {
            Result.success(catalogs.computeIfAbsent(bookId) { book ->
                val dbFile = ensureLexiconDbFile()
                readCatalogFromDb(dbFile, book)
            })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loadGlobalCefrCounts(): Map<NextCefrLevel, Int> {
        globalCefrCounts?.let { return it }
        return withContext(dispatchers.io) {
            try {
                synchronized(lexiconLock) {
                    globalCefrCounts ?: readGlobalCefrCounts().also { globalCefrCounts = it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyMap()
            }
        }
    }

    private fun readGlobalCefrCounts(): Map<NextCefrLevel, Int> {
        val counts = NextCefrLevel.entries.associateWith { 0 }.toMutableMap()
        SQLiteDatabase.openDatabase(
            ensureLexiconDbFile().path,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        ).use { db ->
            db.rawQuery("SELECT cefr_level, COUNT(*) FROM lexicon_words GROUP BY cefr_level", null).use { c ->
                while (c.moveToNext()) {
                    val level = NextCefrLevel.fromCode(c.getString(0)) ?: continue
                    counts[level] = counts.getValue(level) + c.getInt(1)
                }
            }
        }
        return counts
    }

    private fun ensureLexiconDbFile(): File = synchronized(lexiconLock) {
        val dir = context.noBackupFilesDir.apply { mkdirs() }
        val target = File(dir, LEXICON_DB_FILENAME)
        if (target.exists() && target.length() > 0L) return target
        // Clean up any older extracted lexicon versions.
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("next_lexicon_v") && f.name != LEXICON_DB_FILENAME) {
                runCatching { f.delete() }
            }
        }
        val tmp = File(dir, "$LEXICON_DB_FILENAME.tmp")
        try {
            context.assets.open(NextBookId.LEXICON_ASSET_PATH).use { raw ->
                GZIPInputStream(raw).use { gz ->
                    FileOutputStream(tmp).use { out ->
                        gz.copyTo(out, bufferSize = 32 * 1024)
                        out.fd.sync()
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            check(target.exists() && target.length() > 0L) { "Next lexicon DB extraction failed" }
            target
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            throw e
        }
    }

    private fun readCatalogFromDb(dbFile: File, bookId: NextBookId): NextCatalog {
        val db = SQLiteDatabase.openDatabase(
            dbFile.path,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        )
        return try {
            val args = arrayOf(bookId.id)
            val wordMeta = mutableMapOf<String, String>()
            data class WordRow(
                val id: String,
                val lemmaId: String,
                val word: String,
                val us: String,
                val uk: String,
                val forms: Set<String>,
                val cefr: String,
                val freq: Int,
            )
            val wordRows = ArrayList<WordRow>(4800)
            db.rawQuery(
                """
                SELECT bw.orig_word_id, lw.lemma_id, lw.word, lw.phonetic_us, lw.phonetic_uk,
                       lw.forms, lw.cefr_level, lw.frequency_band
                FROM book_words bw
                JOIN lexicon_words lw ON lw.id = bw.lexicon_word_id
                WHERE bw.book_id = ?
                ORDER BY bw.sort_order
                """.trimIndent(),
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    val wid = c.getString(0)
                    val head = c.getString(2)
                    wordMeta[wid] = head
                    val formsRaw = c.getString(5)
                    val forms = if (formsRaw.isNullOrEmpty()) emptySet()
                    else formsRaw.split('\u001f').filterTo(HashSet()) { it.isNotEmpty() }
                    wordRows.add(
                        WordRow(
                            id = wid,
                            lemmaId = c.getString(1),
                            word = head,
                            us = c.getString(3),
                            uk = c.getString(4),
                            forms = forms,
                            cefr = c.getString(6),
                            freq = c.getInt(7),
                        ),
                    )
                }
            }

            val sensesByWord = HashMap<String, MutableList<NextSense>>(wordRows.size)
            db.rawQuery(
                """
                SELECT bs.orig_word_id, bs.orig_sense_id, ls.pos, ls.sense_type, ls.def_en,
                       ls.def_zh, ls.not_definable, ls.usage_note, ls.examples
                FROM book_senses bs
                JOIN lexicon_senses ls ON ls.id = bs.lexicon_sense_id
                WHERE bs.book_id = ?
                ORDER BY bs.orig_word_id, bs.sort_order
                """.trimIndent(),
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    val wid = c.getString(0)
                    val sid = c.getString(1)
                    val head = wordMeta[wid].orEmpty()
                    val defEn = if (c.isNull(4)) null else c.getString(4)
                    val examplesRaw = c.getString(8)
                    val examples = parsePackedExamples(sid, examplesRaw)
                    sensesByWord.getOrPut(wid) { ArrayList(2) }.add(
                        NextSense(
                            id = sid,
                            wordId = wid,
                            word = head,
                            partOfSpeech = c.getString(2),
                            senseType = c.getString(3),
                            definitionEn = defEn,
                            definitionZh = c.getString(5),
                            notDefinableInEn = c.getInt(6) == 1,
                            usageNote = c.getString(7),
                            examples = examples,
                        ),
                    )
                }
            }

            val phrasesByWord = HashMap<String, MutableList<NextPhrase>>(wordRows.size)
            db.rawQuery(
                """
                SELECT bp.orig_word_id, bp.orig_phrase_id, lp.phrase_en, lp.def_en, lp.def_zh,
                       lp.ex_en, lp.ex_zh
                FROM book_phrases bp
                JOIN lexicon_phrases lp ON lp.id = bp.lexicon_phrase_id
                WHERE bp.book_id = ?
                ORDER BY bp.orig_word_id, bp.sort_order
                """.trimIndent(),
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    val wid = c.getString(0)
                    phrasesByWord.getOrPut(wid) { ArrayList(2) }.add(
                        NextPhrase(
                            id = c.getString(1),
                            en = c.getString(2),
                            definitionEn = c.getString(3),
                            definitionZh = c.getString(4),
                            exampleEn = c.getString(5),
                            exampleZh = c.getString(6),
                        ),
                    )
                }
            }

            val words = wordRows.map { row ->
                NextWord(
                    id = row.id,
                    lemmaId = row.lemmaId,
                    word = row.word,
                    phoneticUs = row.us,
                    phoneticUk = row.uk,
                    senses = sensesByWord[row.id].orEmpty(),
                    phrases = phrasesByWord[row.id].orEmpty(),
                    forms = row.forms,
                    cefrLevel = row.cefr,
                    frequencyBand = row.freq,
                )
            }
            NextCatalog(bookId, words)
        } finally {
            db.close()
        }
    }

    private fun parsePackedExamples(senseId: String, raw: String?): List<NextExample> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = JSONArray(raw)
        return List(arr.length()) { idx ->
            val pair = arr.getJSONArray(idx)
            NextExample(
                id = "${senseId}_ex${idx + 1}",
                en = pair.optString(0).trim(),
                zh = pair.optString(1).trim(),
            )
        }
    }

    suspend fun loadLearningSnapshot(
        today: String = NextDays.todayIso(),
        recentDays: Int = 7,
    ): NextLearningSnapshot = withContext(dispatchers.io) {
        val db = dbHelper.readableDatabase
        val progress = mutableMapOf<String, NextProgress>()
        db.rawQuery(PROGRESS_QUERY, null).use { cursor ->
            while (cursor.moveToNext()) {
                val row = cursor.progress()
                progress[row.senseId] = row
            }
        }
        val favorites = mutableSetOf<String>()
        db.rawQuery("SELECT word_id FROM next_favorites", null).use { cursor ->
            while (cursor.moveToNext()) favorites.add(cursor.getString(0))
        }
        val days = NextDays.recentDays(today, recentDays.coerceAtLeast(0))
        val counts = mutableMapOf<String, NextDayCount>()
        if (days.isNotEmpty()) {
            db.rawQuery(
                """
                SELECT day, COUNT(*),
                       SUM(CASE WHEN kind != 'FLASH' THEN 1 ELSE 0 END),
                       SUM(CASE WHEN kind != 'FLASH' AND correct = 1 THEN 1 ELSE 0 END)
                FROM next_attempts WHERE day BETWEEN ? AND ? GROUP BY day
                """.trimIndent(),
                arrayOf(days.first(), today),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val day = cursor.getString(0)
                    counts[day] = NextDayCount(day, cursor.getInt(1), cursor.getInt(2), cursor.getInt(3))
                }
            }
        }
        NextLearningSnapshot(progress, favorites, days.map { counts[it] ?: NextDayCount(it, 0, 0, 0) })
    }

    private suspend fun <T> mutate(block: SQLiteDatabase.() -> T): T = withContext(dispatchers.dbWrite) {
        val result = dbHelper.writableDatabase.transaction { block() }
        onDataMutated()
        result
    }

    suspend fun recordAttempt(
        attempt: NextAttempt,
        flashMastery: NextFlashMastery,
        keepMistakesPermanently: Boolean = false,
    ): Pair<NextProgress?, NextProgress> = mutate {
        val previous = readProgress(attempt.senseId)
        val updated = NextScheduler.after(
            previous ?: NextProgress(attempt.senseId),
            attempt,
            flashMastery,
            keepMistakesPermanently,
        )
        saveProgress(updated)
        insertWithOnConflict("next_attempts", null, ContentValues().apply {
            put("id", attempt.id)
            put("session_id", attempt.sessionId)
            put("mode", attempt.mode.name)
            put("sense_id", attempt.senseId)
            put("kind", attempt.kind.name)
            put("correct", if (attempt.correct) 1 else 0)
            put("day", attempt.day)
            put("time_ms", attempt.timeMs)
            put("choice", attempt.choice)
            put("elapsed_ms", attempt.elapsedMs.coerceAtLeast(0L))
        }, SQLiteDatabase.CONFLICT_REPLACE)
        previous to updated
    }

    suspend fun undoAttempt(attemptId: String, senseId: String, previousProgress: NextProgress?) {
        mutate {
            delete("next_attempts", "id = ?", arrayOf(attemptId))
            if (previousProgress == null) {
                delete("next_progress", "sense_id = ?", arrayOf(senseId))
            } else {
                require(previousProgress.senseId == senseId)
                saveProgress(previousProgress)
            }
        }
    }

    suspend fun recordAttempts(
        attempts: List<NextAttempt>,
        flashMastery: NextFlashMastery,
        keepMistakesPermanently: Boolean = false,
    ): List<Pair<NextProgress?, NextProgress>> {
        if (attempts.isEmpty()) return emptyList()
        return mutate {
            attempts.map { attempt ->
                val previous = readProgress(attempt.senseId)
                val updated = NextScheduler.after(
                    previous ?: NextProgress(attempt.senseId),
                    attempt,
                    flashMastery,
                    keepMistakesPermanently,
                )
                saveProgress(updated)
                replaceOrThrow("next_attempts", null, ContentValues().apply {
                    put("id", attempt.id)
                    put("session_id", attempt.sessionId)
                    put("mode", attempt.mode.name)
                    put("sense_id", attempt.senseId)
                    put("kind", attempt.kind.name)
                    put("correct", if (attempt.correct) 1 else 0)
                    put("day", attempt.day)
                    put("time_ms", attempt.timeMs)
                    put("choice", attempt.choice)
                    put("elapsed_ms", attempt.elapsedMs.coerceAtLeast(0L))
                })
                previous to updated
            }
        }
    }

    suspend fun undoAttempts(records: List<Triple<String, String, NextProgress?>>) {
        if (records.isEmpty()) return
        mutate {
            // Unwind repeated attempts on the same sense in reverse recording order.
            for ((attemptId, senseId, previous) in records.asReversed()) {
                delete("next_attempts", "id = ?", arrayOf(attemptId))
                if (previous == null) {
                    delete("next_progress", "sense_id = ?", arrayOf(senseId))
                } else {
                    require(previous.senseId == senseId)
                    saveProgress(previous)
                }
            }
        }
    }

    suspend fun setManualLevel(
        senseId: String,
        level: Int,
        today: String = NextDays.todayIso(),
    ): NextProgress = mutate {
        val updated = NextScheduler.setLevel(readProgress(senseId) ?: NextProgress(senseId), level, today)
        saveProgress(updated)
        updated
    }

    suspend fun removeMistake(senseId: String): NextProgress? = mutate {
        val previous = readProgress(senseId) ?: return@mutate null
        if (!previous.mistakeActive) return@mutate null
        saveProgress(
            previous.copy(
                mistakeActive = false,
                streak = 0,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        previous
    }

    suspend fun restoreMistake(previous: NextProgress) {
        mutate {
            saveProgress(previous)
        }
    }

    suspend fun clearMistakes(senseIds: Collection<String>): List<NextProgress> = mutate {
        val now = System.currentTimeMillis()
        val previousRows = mutableListOf<NextProgress>()
        for (sid in senseIds) {
            val prev = readProgress(sid) ?: continue
            if (!prev.mistakeActive) continue
            previousRows.add(prev)
            saveProgress(
                prev.copy(
                    mistakeActive = false,
                    streak = 0,
                    updatedAt = now,
                ),
            )
        }
        previousRows
    }

    suspend fun restoreMistakes(rows: List<NextProgress>) {
        if (rows.isEmpty()) return
        mutate {
            rows.forEach { saveProgress(it) }
        }
    }

    suspend fun toggleFavorite(wordId: String): Boolean = mutate {
        val added = delete("next_favorites", "word_id = ?", arrayOf(wordId)) == 0
        if (added) saveFavorite(wordId, System.currentTimeMillis())
        added
    }

    private fun SQLiteDatabase.readProgress(senseId: String): NextProgress? =
        rawQuery("$PROGRESS_QUERY WHERE sense_id = ?", arrayOf(senseId)).use {
            if (it.moveToFirst()) it.progress() else null
        }

    private fun Cursor.progress() = NextProgress(
        senseId = getString(0),
        level = getInt(1),
        dueDay = getString(2),
        scheduledDay = getString(3),
        mistakeActive = getInt(4) == 1,
        streak = getInt(5),
        lastKind = getString(6),
        updatedAt = getLong(7),
    )

    private fun SQLiteDatabase.saveProgress(row: NextProgress) {
        replaceOrThrow("next_progress", null, ContentValues().apply {
            put("sense_id", row.senseId)
            put("level", row.level)
            put("due_day", row.dueDay)
            put("scheduled_day", row.scheduledDay)
            put("mistake_active", if (row.mistakeActive) 1 else 0)
            put("streak", row.streak)
            put("last_kind", row.lastKind)
            put("updated_at", row.updatedAt)
        })
    }

    private fun SQLiteDatabase.saveFavorite(wordId: String, createdAt: Long) {
        replaceOrThrow("next_favorites", null, ContentValues().apply {
            put("word_id", wordId)
            put("created_at", createdAt)
        })
    }

    suspend fun exportNextDataJson(): JSONObject = withContext(dispatchers.io) {
        val db = dbHelper.readableDatabase
        val progress = db.exportRows("$PROGRESS_QUERY ORDER BY sense_id") {
            val row = progress()
            JSONObject().apply {
                put("senseId", row.senseId)
                put("level", row.level)
                put("dueDay", row.dueDay ?: JSONObject.NULL)
                put("scheduledDay", row.scheduledDay ?: JSONObject.NULL)
                put("mistakeActive", row.mistakeActive)
                put("streak", row.streak)
                put("lastKind", row.lastKind ?: JSONObject.NULL)
                put("updatedAt", row.updatedAt)
            }
        }
        val favorites = db.exportRows("SELECT word_id, created_at FROM next_favorites ORDER BY word_id") {
            JSONObject().put("wordId", getString(0)).put("createdAt", getLong(1))
        }
        val attempts = db.exportRows(
            "SELECT id, session_id, mode, sense_id, kind, correct, day, time_ms, choice, elapsed_ms FROM next_attempts ORDER BY id",
        ) {
            val cursor = this
            JSONObject().apply {
                put("id", cursor.getString(0))
                put("sessionId", cursor.getString(1))
                put("mode", cursor.getString(2))
                put("senseId", cursor.getString(3))
                put("kind", cursor.getString(4))
                put("correct", cursor.getInt(5) == 1)
                put("day", cursor.getString(6))
                put("timeMs", cursor.getLong(7))
                put("choice", cursor.getString(8) ?: JSONObject.NULL)
                put("elapsedMs", cursor.getLong(9))
            }
        }
        JSONObject().put("progress", progress).put("favorites", favorites).put("attempts", attempts)
    }

    private fun SQLiteDatabase.exportRows(sql: String, row: Cursor.() -> JSONObject): JSONArray {
        val rows = JSONArray()
        rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) rows.put(cursor.row())
        }
        return rows
    }

    suspend fun mergeNextDataJson(obj: JSONObject?, replace: Boolean = false): Int {
        if (obj == null) return 0
        return withContext(dispatchers.dbWrite) {
            dbHelper.writableDatabase.transaction {
                mergeNextDataJson(obj, replace, this)
            }
        }
    }

    // Backup restoration already owns a transaction on this thread.
    internal fun mergeNextDataJson(obj: JSONObject?, replace: Boolean, db: SQLiteDatabase): Int = with(db) {
        if (obj == null) return@with 0
        var changes = 0
        if (replace) {
            changes += delete("next_attempts", null, null)
            changes += delete("next_favorites", null, null)
            changes += delete("next_progress", null, null)
        }
        obj.forEachRow("progress") { row ->
            val senseId = row.getString("senseId")
            val updatedAt = row.getLong("updatedAt")
            val local = readProgress(senseId)
            if (local == null || updatedAt > local.updatedAt) {
                saveProgress(
                    NextProgress(
                        senseId = senseId,
                        level = row.getInt("level"),
                        dueDay = row.opt("dueDay") as? String,
                        scheduledDay = row.opt("scheduledDay") as? String,
                        mistakeActive = row.getBoolean("mistakeActive"),
                        streak = row.getInt("streak"),
                        lastKind = row.opt("lastKind") as? String,
                        updatedAt = updatedAt,
                    ),
                )
                changes++
            }
        }
        obj.forEachRow("favorites") { row ->
            val wordId = row.getString("wordId")
            val createdAt = row.getLong("createdAt")
            val local = rawQuery(
                "SELECT created_at FROM next_favorites WHERE word_id = ?", arrayOf(wordId),
            ).use { if (it.moveToFirst()) it.getLong(0) else null }
            if (local == null || createdAt < local) {
                saveFavorite(wordId, createdAt)
                changes++
            }
        }
        obj.forEachRow("attempts") { row ->
            val values = ContentValues().apply {
                put("id", row.getString("id"))
                put("session_id", row.getString("sessionId"))
                put("mode", row.getString("mode"))
                put("sense_id", row.getString("senseId"))
                put("kind", row.getString("kind"))
                put("correct", if (row.optBoolean("correct", false)) 1 else 0)
                put("day", row.getString("day"))
                put("time_ms", row.getLong("timeMs"))
                put("choice", row.opt("choice") as? String)
                put("elapsed_ms", row.optLong("elapsedMs", 0L).coerceAtLeast(0L))
            }
            val id = insertWithOnConflict("next_attempts", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            if (id != -1L) changes++
        }
        changes
    }

    private fun JSONObject.forEachRow(key: String, action: (JSONObject) -> Unit) {
        val rows = optJSONArray(key) ?: return
        for (i in 0 until rows.length()) {
            val item = rows.optJSONObject(i) ?: continue
            action(item)
        }
    }

    private companion object {
        const val LEXICON_DB_FILENAME = "next_lexicon_v2.db"
        const val PROGRESS_QUERY = "SELECT sense_id, level, due_day, scheduled_day, mistake_active, " +
            "streak, last_kind, updated_at FROM next_progress"
    }
}
