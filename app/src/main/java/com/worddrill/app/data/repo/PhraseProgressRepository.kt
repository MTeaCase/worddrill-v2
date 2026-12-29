package com.worddrill.app.data.repo

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.worddrill.app.data.db.WordDb
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.model.PhraseProgress
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.stats.StreakCalc
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PhraseProgressRepository(
    private val dbHelper: WordDb,
    private val dispatchers: AppDispatchers,
) {
    companion object {
        const val KIND_COLLOCATION = "collocation"
        const val KIND_PHRASE_GROUP = "phrase_group"
    }

    data class PhraseUndoSnapshot(
        val phraseKey: String,
        val previous: PhraseProgress?,
        val daily: ReviewRepository.DailyRowSnapshot?,
        val dailyDate: String,
        val eventId: Long?,
    )

    suspend fun allProgress(): Map<String, PhraseProgress> = withContext(dispatchers.io) {
        dbHelper.readableDatabase.readPhraseProgress()
    }

    private suspend fun <T> write(block: SQLiteDatabase.() -> T): T = withContext(dispatchers.dbWrite) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.block().also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
    }

    suspend fun recordAnswer(
        phraseKey: String,
        kind: String,
        category: String,
        mode: PracticeMode,
        correct: Boolean,
        elapsedMs: Long,
    ): PhraseUndoSnapshot = write {
        val now = System.currentTimeMillis()
        val day = SimpleDateFormat(StreakCalc.DATE_FORMAT, Locale.US).format(Date(now))
        val previous = readPhraseProgress(phraseKey)[phraseKey]
        val daily = rawQuery("SELECT answered, correct FROM daily WHERE date = ?", arrayOf(day)).use {
            if (it.moveToFirst()) ReviewRepository.DailyRowSnapshot(day, it.getInt(0), it.getInt(1)) else null
        }
        val point = if (correct) 1 else 0
        val base = previous ?: PhraseProgress(phraseKey, kind, category)
        savePhraseProgress(
            base.copy(
                kind = kind,
                category = category,
                correctCount = base.correctCount + point,
                wrongCount = base.wrongCount + (1 - point),
                streak = if (correct) base.streak + 1 else 0,
                lastAt = now,
            ),
        )
        saveDaily(day, (daily?.answered ?: 0) + 1, (daily?.correct ?: 0) + point)
        val id = insertOrThrow("practice_event", null, ContentValues().apply {
            put("word_id", 0)
            put("mode", mode.name)
            put("correct", point)
            put("elapsed_ms", elapsedMs)
            put("at", now)
        })
        PhraseUndoSnapshot(phraseKey, previous, daily, day, id)
    }

    suspend fun restoreSnapshot(snapshot: PhraseUndoSnapshot): Unit = write {
        if (snapshot.previous == null) {
            delete("phrase_progress", "phrase_key = ?", arrayOf(snapshot.phraseKey))
        } else {
            savePhraseProgress(snapshot.previous)
        }
        val daily = snapshot.daily
        if (daily == null) {
            delete("daily", "date = ?", arrayOf(snapshot.dailyDate))
        } else {
            saveDaily(snapshot.dailyDate, daily.answered, daily.correct)
        }
        snapshot.eventId?.let { delete("practice_event", "_id = ?", arrayOf(it.toString())) }
        Unit
    }

    suspend fun setStarred(phraseKey: String, kind: String, category: String, starred: Boolean) = write {
        val old = readPhraseProgress(phraseKey)[phraseKey] ?: PhraseProgress(phraseKey, kind, category)
        savePhraseProgress(old.copy(starred = starred))
    }

    private fun SQLiteDatabase.saveDaily(day: String, answered: Int, correct: Int) {
        execSQL("INSERT OR REPLACE INTO daily(date, answered, correct) VALUES(?,?,?)", arrayOf(day, answered, correct))
    }
}

internal fun SQLiteDatabase.readPhraseProgress(key: String? = null): Map<String, PhraseProgress> {
    val sql = "SELECT phrase_key, kind, category, correct_count, wrong_count, streak, starred, last_at FROM phrase_progress"
    return rawQuery(sql + if (key == null) "" else " WHERE phrase_key = ?", key?.let { arrayOf(it) }).use { c ->
        buildMap {
            while (c.moveToNext()) {
                val row = PhraseProgress(
                    c.getString(0), c.getString(1), c.getString(2), c.getInt(3),
                    c.getInt(4), c.getInt(5), c.getInt(6) == 1, c.getLong(7),
                )
                put(row.phraseKey, row)
            }
        }
    }
}

internal fun SQLiteDatabase.savePhraseProgress(row: PhraseProgress) {
    execSQL(
        """INSERT OR REPLACE INTO phrase_progress
           (phrase_key, kind, category, correct_count, wrong_count, streak, starred, last_at)
           VALUES(?,?,?,?,?,?,?,?)""",
        arrayOf(
            row.phraseKey, row.kind, row.category, row.correctCount, row.wrongCount,
            row.streak, if (row.starred) 1 else 0, row.lastAt,
        ),
    )
}
