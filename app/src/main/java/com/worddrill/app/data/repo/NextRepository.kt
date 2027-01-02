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
import com.worddrill.app.domain.next.NextDayCount
import com.worddrill.app.domain.next.NextDays
import com.worddrill.app.domain.next.NextFlashMastery
import com.worddrill.app.domain.next.NextLearningSnapshot
import com.worddrill.app.domain.next.NextProgress
import com.worddrill.app.domain.next.NextScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class NextRepository(
    private val context: Context,
    private val dbHelper: WordDb,
    private val dispatchers: AppDispatchers,
    private val onDataMutated: () -> Unit,
) {
    private val catalogs = ConcurrentHashMap<NextBookId, NextCatalog>()

    fun cachedCatalog(bookId: NextBookId): NextCatalog? = catalogs[bookId]

    suspend fun loadCatalog(bookId: NextBookId): Result<NextCatalog> = withContext(dispatchers.io) {
        try {
            Result.success(catalogs.computeIfAbsent(bookId) { book ->
                try {
                    context.assets.open(book.assetPath).use { NextCatalog.readGzip(book, it) }
                } catch (_: java.io.FileNotFoundException) {
                    val plainPath = book.assetPath.removeSuffix(".gzbin").removeSuffix(".gz")
                    context.assets.open(plainPath).bufferedReader(Charsets.UTF_8).use {
                        NextCatalog.parseJson(book, it.readText())
                    }
                }
            })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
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
            "SELECT id, session_id, mode, sense_id, kind, correct, day, time_ms, choice FROM next_attempts ORDER BY id",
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
        const val PROGRESS_QUERY = "SELECT sense_id, level, due_day, scheduled_day, mistake_active, " +
            "streak, last_kind, updated_at FROM next_progress"
    }
}
