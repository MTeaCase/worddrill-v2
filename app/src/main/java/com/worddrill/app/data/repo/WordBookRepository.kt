package com.worddrill.app.data.repo

import android.database.Cursor
import com.worddrill.app.data.db.WordDb
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.model.Book
import com.worddrill.app.domain.model.Word
import kotlinx.coroutines.withContext
import java.util.Calendar

class WordBookRepository(
    private val dbHelper: WordDb,
    private val dispatchers: AppDispatchers,
) {

    suspend fun books(): List<Book> = withContext(dispatchers.io) {
        val db = dbHelper.readableDatabase
        db.rawQuery(
            """
            SELECT b._id, b.name, b.builtin, COUNT(w._id) AS cnt
            FROM books b
            LEFT JOIN words w ON w.book_id = b._id AND w.blocked = 0
            GROUP BY b._id
            ORDER BY b.builtin DESC, b._id ASC
            """.trimIndent(),
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Book(
                            id = c.getLong(0),
                            name = c.getString(1) ?: "",
                            builtin = c.getInt(2) != 0,
                            wordCount = c.getInt(3),
                        ),
                    )
                }
            }
        }
    }

    suspend fun searchWords(bookId: Long, query: String, limit: Int = 80): List<Word> =
        withContext(dispatchers.io) {
            val db = dbHelper.readableDatabase
            val trimmed = query.trim()
            val sql: String
            val args: Array<String>
            if (trimmed.isEmpty()) {
                sql = """
                    SELECT _id, book_id, ord, word, pos, meaning, starred, blocked, known,
                           example, phonetic_us, phonetic_uk, phrases
                    FROM words
                    WHERE book_id = ? AND blocked = 0
                    ORDER BY ord ASC
                    LIMIT ?
                """.trimIndent()
                args = arrayOf(bookId.toString(), limit.toString())
            } else {
                val like = "%$trimmed%"
                sql = """
                    SELECT _id, book_id, ord, word, pos, meaning, starred, blocked, known,
                           example, phonetic_us, phonetic_uk, phrases
                    FROM words
                    WHERE book_id = ? AND blocked = 0
                      AND (word LIKE ? OR meaning LIKE ?)
                    ORDER BY CASE WHEN lower(word) = lower(?) THEN 0 ELSE 1 END, ord ASC
                    LIMIT ?
                """.trimIndent()
                args = arrayOf(bookId.toString(), like, like, trimmed, limit.toString())
            }
            db.rawQuery(sql, args).use { c ->
                buildList {
                    while (c.moveToNext()) add(c.toWord())
                }
            }
        }

    suspend fun wordForDate(bookId: Long): Word? = withContext(dispatchers.io) {
        val db = dbHelper.readableDatabase
        val count = db.rawQuery(
            "SELECT COUNT(*) FROM words WHERE book_id = ? AND blocked = 0",
            arrayOf(bookId.toString()),
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        if (count <= 0) return@withContext null

        val cal = Calendar.getInstance()
        val seed = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        val offset = seed % count
        db.rawQuery(
            """
            SELECT _id, book_id, ord, word, pos, meaning, starred, blocked, known,
                   example, phonetic_us, phonetic_uk, phrases
            FROM words
            WHERE book_id = ? AND blocked = 0
            ORDER BY ord ASC
            LIMIT 1 OFFSET ?
            """.trimIndent(),
            arrayOf(bookId.toString(), offset.toString()),
        ).use { c ->
            if (c.moveToFirst()) c.toWord() else null
        }
    }

    suspend fun randomWord(): Word? = withContext(dispatchers.io) {
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT _id, book_id, ord, word, pos, meaning, starred, blocked, known,
                   example, phonetic_us, phonetic_uk, phrases
            FROM words
            WHERE blocked = 0
            ORDER BY RANDOM()
            LIMIT 1
            """.trimIndent(),
            null,
        ).use { c -> if (c.moveToFirst()) c.toWord() else null }
    }

    suspend fun toggleStar(wordId: Long, starred: Boolean) = withContext(dispatchers.dbWrite) {
        dbHelper.writableDatabase.execSQL(
            "UPDATE words SET starred = ? WHERE _id = ?",
            arrayOf(if (starred) 1 else 0, wordId),
        )
    }

    private fun Cursor.toWord(): Word = Word(
        id = getLong(0),
        bookId = getLong(1),
        ord = getInt(2),
        text = getString(3) ?: "",
        pos = getString(4) ?: "",
        meaning = getString(5) ?: "",
        starred = getInt(6) != 0,
        blocked = getInt(7) != 0,
        known = getInt(8) != 0,
        example = getString(9) ?: "",
        phoneticUs = getString(10) ?: "",
        phoneticUk = getString(11) ?: "",
        phrases = getString(12) ?: "",
    )
}
