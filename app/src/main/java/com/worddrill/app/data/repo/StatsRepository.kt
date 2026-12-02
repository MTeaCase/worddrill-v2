package com.worddrill.app.data.repo

import com.worddrill.app.data.db.WordDb
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.model.DailyPack
import com.worddrill.app.domain.model.DailyStat
import com.worddrill.app.domain.model.MasteryStats
import com.worddrill.app.domain.model.StudySummary
import com.worddrill.app.domain.stats.StreakCalc
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StatsRepository(
    private val dbHelper: WordDb,
    private val dispatchers: AppDispatchers,
) {

    suspend fun studySummary(daysCount: Int, dailyGoal: Int): StudySummary =
        withContext(dispatchers.io) {
            val db = dbHelper.readableDatabase
            val today = todayDate()
            val days = db.rawQuery(
                "SELECT date, answered, correct FROM daily ORDER BY date DESC LIMIT ?",
                arrayOf(daysCount.toString()),
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(DailyStat(c.getString(0) ?: "", c.getInt(1), c.getInt(2)))
                    }
                }.reversed()
            }

            val todayAnswered = db.rawQuery(
                "SELECT answered FROM daily WHERE date = ?",
                arrayOf(today),
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }

            val studiedDates = db.rawQuery(
                "SELECT date FROM daily WHERE answered > 0",
                null,
            ).use { c ->
                buildSet {
                    while (c.moveToNext()) c.getString(0)?.let(::add)
                }
            }
            val streak = StreakCalc.current(today, studiedDates)

            var totalAnswered = 0
            var totalCorrect = 0
            db.rawQuery(
                "SELECT COALESCE(SUM(answered), 0), COALESCE(SUM(correct), 0) FROM daily",
                null,
            ).use { c ->
                if (c.moveToFirst()) {
                    totalAnswered = c.getInt(0)
                    totalCorrect = c.getInt(1)
                }
            }

            val due = dueReviewCountSync()
            StudySummary(
                todayAnswered = todayAnswered,
                dailyGoal = dailyGoal,
                streak = streak,
                totalAnswered = totalAnswered,
                totalCorrect = totalCorrect,
                dueReview = due,
                days = days,
            )
        }

    suspend fun dueReviewCount(): Int = withContext(dispatchers.io) {
        dueReviewCountSync()
    }

    suspend fun previewDailyPack(
        bookId: Long,
        newQuota: Int,
        reviewQuota: Int,
        mistakeQuota: Int,
        now: Long = System.currentTimeMillis(),
    ): DailyPack = withContext(dispatchers.io) {
        val db = dbHelper.readableDatabase
        val due = if (reviewQuota <= 0) {
            emptyList()
        } else {
            db.rawQuery(
                """
                SELECT r.word_id
                FROM review r
                INNER JOIN words w ON w._id = r.word_id
                WHERE w.blocked = 0 AND w.known = 0 AND r.due_at <= ?
                ORDER BY r.due_at ASC
                LIMIT ?
                """.trimIndent(),
                arrayOf(now.toString(), reviewQuota.toString()),
            ).use { c ->
                buildList { while (c.moveToNext()) add(c.getLong(0)) }
            }
        }

        val used = due.toHashSet()
        val mistakes = if (mistakeQuota <= 0) {
            emptyList()
        } else {
            db.rawQuery(
                """
                SELECT m.word_id
                FROM mistakes m
                INNER JOIN words w ON w._id = m.word_id
                WHERE w.blocked = 0 AND w.known = 0
                ORDER BY m.last_at DESC
                LIMIT ?
                """.trimIndent(),
                arrayOf((mistakeQuota + due.size).toString()),
            ).use { c ->
                buildList {
                    while (c.moveToNext() && size < mistakeQuota) {
                        val id = c.getLong(0)
                        if (used.add(id)) add(id)
                    }
                }
            }
        }

        val fresh = if (newQuota <= 0 || bookId <= 0) {
            emptyList()
        } else {
            db.rawQuery(
                """
                SELECT w._id
                FROM words w
                LEFT JOIN practice_log p ON p.word_id = w._id
                WHERE w.book_id = ? AND w.blocked = 0 AND w.known = 0 AND p.word_id IS NULL
                ORDER BY w.ord ASC
                LIMIT ?
                """.trimIndent(),
                arrayOf(bookId.toString(), (newQuota + used.size).toString()),
            ).use { c ->
                buildList {
                    while (c.moveToNext() && size < newQuota) {
                        val id = c.getLong(0)
                        if (used.add(id)) add(id)
                    }
                }
            }
        }

        DailyPack(due = due, mistakes = mistakes, fresh = fresh)
    }

    suspend fun masteryStats(bookId: Long): MasteryStats = withContext(dispatchers.io) {
        if (bookId <= 0) return@withContext MasteryStats(0, 0, 0, 0, 0, 0)
        val db = dbHelper.readableDatabase
        var total = 0
        var fresh = 0
        var learning = 0
        var familiar = 0
        var mastered = 0
        var untouched = 0

        db.rawQuery(
            """
            SELECT w.known, r.level, p.word_id
            FROM words w
            LEFT JOIN review r ON r.word_id = w._id
            LEFT JOIN practice_log p ON p.word_id = w._id
            WHERE w.book_id = ? AND w.blocked = 0
            """.trimIndent(),
            arrayOf(bookId.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                total += 1
                val known = c.getInt(0) != 0
                val hasReview = !c.isNull(1)
                val level = if (hasReview) c.getInt(1) else 0
                val practiced = !c.isNull(2)

                if (!practiced && !known) untouched += 1
                when {
                    known || level >= 5 -> mastered += 1
                    level >= 3 -> familiar += 1
                    level >= 1 -> learning += 1
                    else -> fresh += 1
                }
            }
        }
        MasteryStats(
            total = total,
            fresh = fresh,
            learning = learning,
            familiar = familiar,
            mastered = mastered,
            untouched = untouched,
        )
    }

    suspend fun mistakeCount(): Int = withContext(dispatchers.io) {
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT COUNT(*)
            FROM mistakes m
            INNER JOIN words w ON w._id = m.word_id
            WHERE w.blocked = 0 AND w.known = 0
            """.trimIndent(),
            null,
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    suspend fun starredCount(): Int = withContext(dispatchers.io) {
        dbHelper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM words WHERE starred = 1 AND blocked = 0",
            null,
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    private fun dueReviewCountSync(): Int {
        val now = System.currentTimeMillis()
        return dbHelper.readableDatabase.rawQuery(
            """
            SELECT COUNT(*)
            FROM review r
            INNER JOIN words w ON w._id = r.word_id
            WHERE w.blocked = 0 AND w.known = 0 AND r.due_at <= ?
            """.trimIndent(),
            arrayOf(now.toString()),
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    private fun todayDate(): String =
        SimpleDateFormat(StreakCalc.DATE_FORMAT, Locale.US).format(Date())
}
