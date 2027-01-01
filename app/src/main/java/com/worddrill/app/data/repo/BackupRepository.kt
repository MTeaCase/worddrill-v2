package com.worddrill.app.data.repo

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.worddrill.app.data.db.WordDb
import com.worddrill.app.data.db.WordRenames
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.model.CsvFormat
import com.worddrill.app.domain.model.MistakeSort
import com.worddrill.app.domain.model.PhraseProgress
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.text.Pos
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class BackupRepository @JvmOverloads constructor(
    context: Context,
    private val dbHelper: WordDb,
    private val bookRepo: WordBookRepository,
    private val reviewRepo: ReviewRepository,
    private val dispatchers: AppDispatchers,
    private val settingsStore: SettingsStore? = null,
    private val nextRepository: NextRepository? = null,
) {
    private val appContext = context.applicationContext

    suspend fun hasUserData(): Boolean = withContext(dispatchers.io) {
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT 1 WHERE EXISTS (SELECT 1 FROM books WHERE builtin = 0)
                OR EXISTS (SELECT 1 FROM review)
                OR EXISTS (SELECT 1 FROM mistakes)
                OR EXISTS (SELECT 1 FROM daily)
                OR EXISTS (SELECT 1 FROM practice_log)
                OR EXISTS (SELECT 1 FROM phrase_progress)
                OR EXISTS (SELECT 1 FROM achievements)
                OR EXISTS (SELECT 1 FROM next_progress)
                OR EXISTS (SELECT 1 FROM next_favorites)
                OR EXISTS (SELECT 1 FROM next_attempts)
                OR EXISTS (SELECT 1 FROM words WHERE starred = 1 OR known = 1 OR blocked = 1 OR note <> '')
            """.trimIndent(),
            null,
        ).use { it.moveToFirst() }
    }

    @JvmOverloads
    suspend fun exportBackupJson(includeSettings: Boolean = true): String = withContext(dispatchers.io) {
        val db = dbHelper.readableDatabase
        val root = JSONObject()
        root.put("format", BACKUP_FORMAT)
        root.put("version", 3)
        root.put("exportedAt", System.currentTimeMillis())
        if (includeSettings && settingsStore != null) {
            synchronized(settingsStore) {
                root.put("settingsUpdatedAt", settingsStore.snapshot().settingsUpdatedAt)
                root.put("settings", settingsStore.exportSyncableSettingsJson())
            }
        }

        val bookArray = JSONArray()
        for (book in bookRepo.booksSync().filter { !it.builtin }) {
            val entry = JSONObject()
            entry.put("name", book.name)
            val wordArray = JSONArray()
            db.rawQuery(
                "SELECT word, pos, meaning, starred, blocked, example, phonetic_us, phonetic_uk, phrases, known, note FROM words WHERE book_id = ? ORDER BY ord",
                arrayOf(book.id.toString()),
            ).use { c ->
                while (c.moveToNext()) {
                    wordArray.put(
                        JSONObject().apply {
                            put("w", c.getString(0))
                            put("pos", c.getString(1) ?: "")
                            put("m", c.getString(2) ?: "")
                            put("star", c.getInt(3) == 1)
                            put("block", c.getInt(4) == 1)
                            put("ex", c.getString(5) ?: "")
                            put("us", c.getString(6) ?: "")
                            put("uk", c.getString(7) ?: "")
                            put("ph", c.getString(8) ?: "")
                            put("known", c.getInt(9) == 1)
                            val note = c.getString(10) ?: ""
                            if (note.isNotEmpty()) put("note", note)
                        },
                    )
                }
            }
            entry.put("words", wordArray)
            bookArray.put(entry)
        }
        root.put("books", bookArray)

        val mistakes = JSONArray()
        db.rawQuery(
            "SELECT w.word, m.wrong, m.mode, m.last_at, m.streak FROM mistakes m JOIN words w ON w._id = m.word_id",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                mistakes.put(
                    JSONObject().apply {
                        put("w", c.getString(0))
                        put("wrong", c.getInt(1))
                        put("mode", c.getString(2))
                        put("lastAt", c.getLong(3))
                        put("streak", c.getInt(4))
                    },
                )
            }
        }
        root.put("mistakes", mistakes)

        val starred = JSONArray()
        db.rawQuery("SELECT word FROM words WHERE starred = 1", null).use { c ->
            while (c.moveToNext()) starred.put(c.getString(0))
        }
        root.put("starred", starred)

        val known = JSONArray()
        db.rawQuery("SELECT word FROM words WHERE known = 1", null).use { c ->
            while (c.moveToNext()) known.put(c.getString(0))
        }
        root.put("known", known)

        val blocked = JSONArray()
        db.rawQuery("SELECT word FROM words WHERE blocked = 1", null).use { c ->
            while (c.moveToNext()) blocked.put(c.getString(0))
        }
        root.put("blocked", blocked)

        val daily = JSONArray()
        db.rawQuery("SELECT date, answered, correct FROM daily ORDER BY date", null).use { c ->
            while (c.moveToNext()) {
                daily.put(
                    JSONObject().apply {
                        put("d", c.getString(0))
                        put("a", c.getInt(1))
                        put("c", c.getInt(2))
                    },
                )
            }
        }
        root.put("daily", daily)

        val phrases = JSONArray()
        for (row in db.readPhraseProgress().values) {
            phrases.put(JSONObject().apply {
                put("phraseKey", row.phraseKey)
                put("kind", row.kind)
                put("category", row.category)
                put("correctCount", row.correctCount)
                put("wrongCount", row.wrongCount)
                put("streak", row.streak)
                put("starred", row.starred)
                put("lastAt", row.lastAt)
            })
        }
        root.put("phraseProgress", phrases)

        val review = JSONArray()
        db.rawQuery(
            "SELECT w.word, r.level, r.due_at, r.last_at, r.lapses, r.ease FROM review r JOIN words w ON w._id = r.word_id",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                review.put(
                    JSONObject().apply {
                        put("w", c.getString(0))
                        put("level", c.getInt(1))
                        put("dueAt", c.getLong(2))
                        put("lastAt", c.getLong(3))
                        put("lapses", c.getInt(4))
                        put("ease", c.getDouble(5))
                    },
                )
            }
        }
        root.put("review", review)

        val practice = JSONArray()
        db.rawQuery(
            "SELECT w.word, p.times, p.last_at FROM practice_log p JOIN words w ON w._id = p.word_id",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                practice.put(
                    JSONObject().apply {
                        put("w", c.getString(0))
                        put("times", c.getInt(1))
                        put("lastAt", c.getLong(2))
                    },
                )
            }
        }
        root.put("practice", practice)

        val notes = JSONArray()
        db.rawQuery("SELECT word, note FROM words WHERE note <> ''", null).use { c ->
            while (c.moveToNext()) {
                notes.put(
                    JSONObject().apply {
                        put("w", c.getString(0))
                        put("note", c.getString(1) ?: "")
                    },
                )
            }
        }
        root.put("notes", notes)

        val achievements = JSONArray()
        db.rawQuery("SELECT key, unlocked_at FROM achievements", null).use { c ->
            while (c.moveToNext()) {
                achievements.put(
                    JSONObject().apply {
                        put("key", c.getString(0))
                        put("unlockedAt", c.getLong(1))
                    },
                )
            }
        }
        root.put("achievements", achievements)
        if (nextRepository != null) root.put("nextData", nextRepository.exportNextDataJson())
        root.toString()
    }

    @JvmOverloads
    suspend fun importBackupJson(text: String, applySettings: Boolean = true): String =
        withContext(dispatchers.dbWrite) {
            importBackupJsonSync(dbHelper.writableDatabase, text, isReplace = false, applySettings = applySettings)
        }

    @JvmOverloads
    suspend fun replaceFromBackupJson(text: String, applySettings: Boolean = true): String =
        withContext(dispatchers.dbWrite) {
            importBackupJsonSync(dbHelper.writableDatabase, text, isReplace = true, applySettings = applySettings)
        }

    private fun importBackupJsonSync(
        db: SQLiteDatabase,
        text: String,
        isReplace: Boolean,
        applySettings: Boolean,
    ): String {
        val root = JSONObject(text)
        require(root.optString("format") == BACKUP_FORMAT) { "不是 WordDrill 的备份文件" }

        var addedBooks = 0
        var addedWords = 0
        var mergedStars = 0
        var mergedMistakes = 0
        var mergedDays = 0
        var mergedReview = 0
        var mergedPractice = 0
        var mergedKnown = 0
        var mergedBlocked = 0
        var mergedNotes = 0

        db.beginTransaction()
        try {
            if (isReplace) {
                db.execSQL("DELETE FROM practice_event")
                db.execSQL("DELETE FROM practice_log")
                db.execSQL("DELETE FROM mistakes")
                db.execSQL("DELETE FROM review")
                db.execSQL("DELETE FROM daily")
                db.execSQL("DELETE FROM phrase_progress")
                db.execSQL("DELETE FROM achievements")
                db.execSQL("UPDATE words SET starred = 0, blocked = 0, known = 0, note = ''")
                db.execSQL("DELETE FROM books WHERE builtin = 0")
            }
            val existingBooks = bookRepo.booksSync().associateBy { it.name.trim() }.toMutableMap()
            val bookArray = root.optJSONArray("books") ?: JSONArray()
            for (i in 0 until bookArray.length()) {
                val bookJson = bookArray.getJSONObject(i)
                val name = bookJson.optString("name").trim().ifBlank { "导入词库" }
                var bookId = existingBooks[name]?.id ?: -1L
                if (bookId < 0) {
                    bookId = db.insertOrThrow(
                        "books",
                        null,
                        ContentValues().apply {
                            put("name", name)
                            put("builtin", 0)
                            put("created_at", System.currentTimeMillis())
                        },
                    )
                    existingBooks[name] = com.worddrill.app.domain.model.Book(bookId, name, false, 0)
                    addedBooks++
                }
                val words = bookJson.optJSONArray("words") ?: JSONArray()
                for (j in 0 until words.length()) {
                    val w = words.getJSONObject(j)
                    val wordText = w.optString("w").trim()
                    if (wordText.isEmpty()) continue
                    val existingId = db.rawQuery(
                        "SELECT _id FROM words WHERE book_id = ? AND lower(word) = lower(?) LIMIT 1",
                        arrayOf(bookId.toString(), wordText),
                    ).use { if (it.moveToFirst()) it.getLong(0) else -1L }
                    val wordId = if (existingId > 0) {
                        existingId
                    } else {
                        val nextOrd = db.rawQuery(
                            "SELECT COALESCE(MAX(ord), 0) + 1 FROM words WHERE book_id = ?",
                            arrayOf(bookId.toString()),
                        ).use { if (it.moveToFirst()) it.getInt(0) else 1 }
                        val cv = ContentValues().apply {
                            put("book_id", bookId)
                            put("ord", nextOrd)
                            put("word", wordText)
                            put("pos", Pos.normalize(w.optString("pos", "")))
                            put("meaning", w.optString("m", ""))
                            put("example", w.optString("ex", ""))
                            put("phonetic_us", w.optString("us", ""))
                            put("phonetic_uk", w.optString("uk", ""))
                            put("phrases", w.optString("ph", ""))
                            put("note", w.optString("note", ""))
                            put("starred", 0)
                            put("blocked", 0)
                            put("created_at", System.currentTimeMillis())
                        }
                        addedWords++
                        db.insertOrThrow("words", null, cv)
                    }
                    if (wordId > 0) {
                        if (w.optBoolean("star", false)) {
                            val updated = db.update(
                                "words",
                                ContentValues().apply { put("starred", 1) },
                                "_id = ? AND starred = 0",
                                arrayOf(wordId.toString()),
                            )
                            if (updated > 0) mergedStars++
                        }
                        if (w.optBoolean("block", false)) {
                            val updated = db.update(
                                "words",
                                ContentValues().apply { put("blocked", 1) },
                                "_id = ? AND blocked = 0",
                                arrayOf(wordId.toString()),
                            )
                            if (updated > 0) mergedBlocked++
                        }
                        if (w.optBoolean("known", false)) {
                            val updated = db.update(
                                "words",
                                ContentValues().apply { put("known", 1) },
                                "_id = ? AND known = 0",
                                arrayOf(wordId.toString()),
                            )
                            db.execSQL("DELETE FROM review WHERE word_id = ?", arrayOf<Any>(wordId))
                            db.execSQL("DELETE FROM mistakes WHERE word_id = ?", arrayOf<Any>(wordId))
                            if (updated > 0) mergedKnown++
                        }
                        val note = w.optString("note", "").trim()
                        if (note.isNotEmpty()) {
                            val updated = db.update(
                                "words",
                                ContentValues().apply { put("note", note) },
                                "_id = ? AND note = ''",
                                arrayOf(wordId.toString()),
                            )
                            if (updated > 0) mergedNotes++
                        }
                    }
                }
            }

            val starred = root.optJSONArray("starred") ?: JSONArray()
            for (i in 0 until starred.length()) {
                val key = WordRenames.canonical(appContext, starred.optString(i))
                if (key.isEmpty()) continue
                val updated = db.update(
                    "words",
                    ContentValues().apply { put("starred", 1) },
                    "lower(word) = lower(?) AND starred = 0",
                    arrayOf(key),
                )
                if (updated > 0) mergedStars++
            }

            val mistakes = root.optJSONArray("mistakes") ?: JSONArray()
            for (i in 0 until mistakes.length()) {
                val m = mistakes.getJSONObject(i)
                val key = WordRenames.canonical(appContext, m.optString("w"))
                if (key.isEmpty()) continue
                val wrong = m.optInt("wrong", 1)
                val mode = m.optString("mode", PracticeMode.EN_ZH.name)
                val hasLastAt = m.has("lastAt") && !m.isNull("lastAt")
                val incomingLastAt = if (hasLastAt) m.optLong("lastAt", 0L) else 0L
                val streak = m.optInt("streak", 0)
                val ids = findWordIds(db, key)
                for (id in ids) {
                    var mergedWrong = wrong
                    var mergedLastAt = if (hasLastAt) incomingLastAt else System.currentTimeMillis()
                    var mergedMode = mode
                    var mergedStreak = streak
                    db.rawQuery(
                        "SELECT wrong, last_at, streak, mode FROM mistakes WHERE word_id = ?",
                        arrayOf(id.toString()),
                    ).use { c ->
                        if (c.moveToFirst()) {
                            mergedWrong = maxOf(c.getInt(0), wrong)
                            val existingLastAt = c.getLong(1)
                            if (existingLastAt >= incomingLastAt) {
                                mergedLastAt = existingLastAt
                                mergedStreak = c.getInt(2)
                                mergedMode = c.getString(3)
                            }
                        }
                    }
                    db.execSQL(
                        "INSERT OR REPLACE INTO mistakes(word_id, mode, wrong, last_at, streak) VALUES(?,?,?,?,?)",
                        arrayOf<Any>(id, mergedMode, mergedWrong, mergedLastAt, mergedStreak),
                    )
                    mergedMistakes++
                }
            }

            if (root.has("phraseProgress")) {
                val phrases = root.getJSONArray("phraseProgress")
                val local = db.readPhraseProgress().toMutableMap()
                for (i in 0 until phrases.length()) {
                    val obj = phrases.getJSONObject(i)
                    val key = obj.getString("phraseKey")
                    require(key.isNotBlank()) { "词组进度缺少标识" }
                    val row = PhraseProgress(
                        key, obj.getString("kind"), obj.optString("category", ""),
                        obj.getInt("correctCount"), obj.getInt("wrongCount"), obj.getInt("streak"),
                        obj.getBoolean("starred"), obj.getLong("lastAt"),
                    )
                    val old = local[key]
                    // 连对次数取最近一次作答的状态，避免合并后把新错题提前移除。
                    val merged = if (old == null) row else row.copy(
                        correctCount = maxOf(old.correctCount, row.correctCount),
                        wrongCount = maxOf(old.wrongCount, row.wrongCount),
                        streak = if (old.lastAt > row.lastAt) old.streak else row.streak,
                        starred = old.starred || row.starred,
                        lastAt = maxOf(old.lastAt, row.lastAt),
                    )
                    db.savePhraseProgress(merged)
                    local[key] = merged
                }
            }

            val daily = root.optJSONArray("daily") ?: JSONArray()
            for (i in 0 until daily.length()) {
                val d = daily.getJSONObject(i)
                val date = d.optString("d")
                if (date.isBlank()) continue
                val answered = d.optInt("a", 0)
                val correct = d.optInt("c", 0)
                val current = db.rawQuery(
                    "SELECT answered, correct FROM daily WHERE date = ?",
                    arrayOf(date),
                ).use { if (it.moveToFirst()) it.getInt(0) to it.getInt(1) else 0 to 0 }
                db.execSQL(
                    "INSERT OR REPLACE INTO daily(date, answered, correct) VALUES(?,?,?)",
                    arrayOf<Any>(date, maxOf(current.first, answered), maxOf(current.second, correct)),
                )
                mergedDays++
            }

            val review = root.optJSONArray("review") ?: JSONArray()
            for (i in 0 until review.length()) {
                val r = review.getJSONObject(i)
                val key = WordRenames.canonical(appContext, r.optString("w"))
                if (key.isEmpty()) continue
                val hasLastAt = r.has("lastAt") && !r.isNull("lastAt")
                val compareLastAt = if (hasLastAt) r.optLong("lastAt", 0L) else 0L
                val storedLastAt = if (hasLastAt) compareLastAt else System.currentTimeMillis()
                for (id in findWordIds(db, key)) {
                    val existingLastAt = db.rawQuery(
                        "SELECT last_at FROM review WHERE word_id = ?",
                        arrayOf(id.toString()),
                    ).use { if (it.moveToFirst()) it.getLong(0) else null }
                    if (existingLastAt != null && compareLastAt <= existingLastAt) continue
                    val ease = r.optDouble("ease", 2.5).takeIf { !it.isNaN() && it > 0.0 } ?: 2.5
                    db.execSQL(
                        "INSERT OR REPLACE INTO review(word_id, level, due_at, last_at, lapses, ease) VALUES(?,?,?,?,?,?)",
                        arrayOf<Any>(
                            id,
                            r.optInt("level", 0),
                            r.optLong("dueAt", System.currentTimeMillis()),
                            storedLastAt,
                            r.optInt("lapses", 0),
                            ease,
                        ),
                    )
                    mergedReview++
                }
            }

            val practice = root.optJSONArray("practice") ?: JSONArray()
            for (i in 0 until practice.length()) {
                val p = practice.getJSONObject(i)
                val key = WordRenames.canonical(appContext, p.optString("w"))
                if (key.isEmpty()) continue
                val times = p.optInt("times", 0)
                val lastAt = p.optLong("lastAt", System.currentTimeMillis())
                for (id in findWordIds(db, key)) {
                    val current = db.rawQuery(
                        "SELECT times, last_at FROM practice_log WHERE word_id = ?",
                        arrayOf(id.toString()),
                    ).use { if (it.moveToFirst()) it.getInt(0) to it.getLong(1) else 0 to 0L }
                    db.execSQL(
                        "INSERT OR REPLACE INTO practice_log(word_id, times, last_at) VALUES(?,?,?)",
                        arrayOf<Any>(id, maxOf(current.first, times), maxOf(current.second, lastAt)),
                    )
                    mergedPractice++
                }
            }

            val knownWords = root.optJSONArray("known") ?: JSONArray()
            for (i in 0 until knownWords.length()) {
                val key = WordRenames.canonical(appContext, knownWords.optString(i))
                if (key.isEmpty()) continue
                val updated = db.update(
                    "words",
                    ContentValues().apply { put("known", 1) },
                    "lower(word) = lower(?) AND known = 0",
                    arrayOf(key),
                )
                db.execSQL(
                    "DELETE FROM review WHERE word_id IN (SELECT _id FROM words WHERE lower(word) = lower(?))",
                    arrayOf<Any>(key),
                )
                db.execSQL(
                    "DELETE FROM mistakes WHERE word_id IN (SELECT _id FROM words WHERE lower(word) = lower(?))",
                    arrayOf<Any>(key),
                )
                if (updated > 0) mergedKnown++
            }

            val blockedWords = root.optJSONArray("blocked") ?: JSONArray()
            for (i in 0 until blockedWords.length()) {
                val key = WordRenames.canonical(appContext, blockedWords.optString(i))
                if (key.isEmpty()) continue
                val updated = db.update(
                    "words",
                    ContentValues().apply { put("blocked", 1) },
                    "lower(word) = lower(?) AND blocked = 0",
                    arrayOf(key),
                )
                if (updated > 0) mergedBlocked++
            }

            val notesArray = root.optJSONArray("notes") ?: JSONArray()
            for (i in 0 until notesArray.length()) {
                val n = notesArray.optJSONObject(i) ?: continue
                val key = WordRenames.canonical(appContext, n.optString("w"))
                val noteText = n.optString("note", "").trim()
                if (key.isEmpty() || noteText.isEmpty()) continue
                val updated = db.update(
                    "words",
                    ContentValues().apply { put("note", noteText) },
                    "lower(word) = lower(?) AND note = ''",
                    arrayOf(key),
                )
                if (updated > 0) mergedNotes++
            }

            val achievementsArray = root.optJSONArray("achievements") ?: JSONArray()
            for (i in 0 until achievementsArray.length()) {
                val a = achievementsArray.optJSONObject(i) ?: continue
                val key = a.optString("key", "").trim()
                if (key.isEmpty()) continue
                val unlockedAt = a.optLong("unlockedAt", System.currentTimeMillis())
                db.execSQL(
                    "INSERT OR IGNORE INTO achievements(key, unlocked_at) VALUES(?, ?)",
                    arrayOf<Any>(key, unlockedAt),
                )
            }
            if (nextRepository != null && root.has("nextData")) {
                nextRepository.mergeNextDataJson(root.optJSONObject("nextData"), replace = isReplace, db = db)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        if (applySettings && settingsStore != null && root.has("settings")) {
            root.optJSONObject("settings")?.let { settings ->
                settingsStore.applySyncableSettingsJson(settings, root.optLong("settingsUpdatedAt", 0L), force = isReplace)
            }
        }

        val action = if (isReplace) "恢复完成" else "导入完成"
        val verb = if (isReplace) "已恢复" else "合并"
        val notesPart = if (mergedNotes > 0) "、笔记 $mergedNotes 条" else ""
        return "$action：新增词库 $addedBooks 个、单词 $addedWords 个；${verb}星标 $mergedStars 个、" +
            "错题 $mergedMistakes 条、打卡 $mergedDays 天、复习 $mergedReview 条、" +
            "练习记录 $mergedPractice 条、已掌握 $mergedKnown 个、已屏蔽 $mergedBlocked 个$notesPart"
    }

    private fun findWordIds(db: SQLiteDatabase, word: String): List<Long> =
        db.rawQuery("SELECT _id FROM words WHERE lower(word) = lower(?)", arrayOf(word)).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0)) }
        }

    suspend fun mistakesCsv(bookId: Long, format: CsvFormat): String = withContext(dispatchers.io) {
        val items = reviewRepo.mistakesSync(bookId, MistakeSort.RECENT)
        val out = StringBuilder()
        out.append('\uFEFF')
        fun cell(value: String): String {
            val text = value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
            return if (text.contains(',') || text.contains('"')) {
                "\"" + text.replace("\"", "\"\"") + "\""
            } else {
                text
            }
        }

        fun line(vararg cells: String) {
            out.append(cells.joinToString(",") { cell(it) }).append("\r\n")
        }

        when (format) {
            CsvFormat.REVIEW -> {
                line("英文", "词性", "中文释义", "复习提示")
                for (item in items) {
                    val note = buildList {
                        if (item.wrongCount > 0) add("错 ${item.wrongCount} 次")
                        if (item.streak > 0) add("已连对 ${item.streak} 次")
                    }.joinToString("，")
                    line(item.word.text, item.word.pos, item.word.meaning, note)
                }
            }

            CsvFormat.PRACTICE_EN -> {
                line("英文")
                for (item in items) line(item.word.text)
            }

            CsvFormat.PRACTICE_ZH -> {
                line("中文释义")
                for (item in items) line(item.word.meaning)
            }
        }
        out.toString()
    }

    suspend fun storageBytes(): Long = withContext(dispatchers.io) {
        var total = runCatching { File(dbHelper.readableDatabase.path ?: "").length() }.getOrDefault(0L)
        total += runCatching {
            appContext.filesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
        total
    }

    companion object {
        const val BACKUP_FORMAT = "worddrill-backup"
    }
}
