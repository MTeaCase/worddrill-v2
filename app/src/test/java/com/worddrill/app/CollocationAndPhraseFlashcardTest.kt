package com.worddrill.app.data.db

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.worddrill.app.data.repo.BackupRepository
import com.worddrill.app.data.repo.PhraseProgressRepository
import com.worddrill.app.data.repo.PhraseProgressRepository.Companion.KIND_COLLOCATION
import com.worddrill.app.data.repo.PhraseProgressRepository.Companion.KIND_PHRASE_GROUP
import com.worddrill.app.data.repo.ReviewRepository
import com.worddrill.app.data.repo.WordBookRepository
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.model.CollocationCategory
import com.worddrill.app.domain.model.PhraseFilterCounts
import com.worddrill.app.domain.model.PhraseProgress
import com.worddrill.app.domain.model.PhraseScope
import com.worddrill.app.domain.model.PhraseStatusFilter
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.quiz.PhraseEntry
import com.worddrill.app.domain.quiz.PhraseGroup
import com.worddrill.app.domain.quiz.QuizItem
import com.worddrill.app.domain.quiz.SpecialPracticeLoader
import com.worddrill.app.domain.stats.StreakCalc
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CollocationAndPhraseFlashcardTest {
    private val categories = listOf(
        CollocationCategory.VERB, CollocationCategory.ADJ,
        CollocationCategory.PREP, CollocationCategory.NOUN,
    )

    @Test
    fun collocationsAssetIsValidAndComplete() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val raw = ctx.assets.open("collocations.json").bufferedReader().use { it.readText() }
        val entries = SpecialPracticeLoader.loadCollocations(ctx)
        // The parser drops invalid rows and duplicate IDs.
        assertEquals(JSONArray(raw).length(), entries.size)
        assertTrue(entries.size >= 250)
        assertEquals(categories.toSet(), entries.map { it.category }.toSet())
        assertEquals(entries.size, entries.distinctBy { it.id }.size)
        assertEquals(entries.size, entries.distinctBy { it.en.lowercase() }.size)
        for (entry in entries) {
            assertTrue(entry.id, "____" in entry.exEn)
            val alternatives = entry.distractors.map { it.trim().lowercase() }
                .filter { it.isNotEmpty() && it != entry.blank.lowercase() }.toSet()
            assertTrue(entry.id, alternatives.size >= 3)
        }
    }

    @Test
    fun phraseProgressRecordStarAndUndoDoesNotPolluteWords() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        WordDb(ctx).use { helper ->
            val db = helper.writableDatabase
            val repo = PhraseProgressRepository(helper, AppDispatchers())
            assertEquals(WordDb.VERSION, db.version)
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='phrase_progress'", null)
                .use { assertTrue(it.moveToFirst()) }

            // Catch even transient changes and updates that leave row counts unchanged.
            for (table in listOf("words", "mistakes", "review", "practice_log")) {
                for (op in listOf("INSERT", "UPDATE", "DELETE")) {
                    db.execSQL(
                        "CREATE TRIGGER guard_${table}_$op BEFORE $op ON $table " +
                            "BEGIN SELECT RAISE(ABORT, 'Unexpected $op on $table'); END",
                    )
                }
            }

            val key = "col_pay_attention_to"
            val day = SimpleDateFormat(StreakCalc.DATE_FORMAT, Locale.US).format(Date())
            suspend fun answer(correct: Boolean) = repo.recordAnswer(
                key, KIND_COLLOCATION, "verb", PracticeMode.COLLOCATION, correct, 750L,
            )
            fun rows(table: String): List<List<String>> = db.rawQuery("SELECT * FROM $table ORDER BY rowid", null).use { c ->
                buildList {
                    while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) })
                }
            }
            fun snapshot() = listOf("phrase_progress", "daily", "practice_event").associateWith { rows(it) }
            fun checkDaily(answered: Int, correct: Int) {
                assertEquals(listOf(listOf(day, answered.toString(), correct.toString())), rows("daily"))
                val events = rows("practice_event")
                assertEquals(answered, events.size)
                events.forEachIndexed { index, event ->
                    val point = if (index == 0) "0" else "1"
                    assertEquals(listOf("0", PracticeMode.COLLOCATION.name, point, "750"), event.subList(1, 5))
                }
            }

            val initial = snapshot()
            val wrong = answer(false)
            val missed = repo.allProgress().getValue(key)
            assertEquals(1, missed.wrongCount)
            assertEquals(0, missed.correctCount)
            assertEquals(0, missed.streak)
            assertTrue(missed.isActiveMistake(false))
            checkDaily(1, 0)

            repo.setStarred(key, KIND_COLLOCATION, "verb", true)
            assertEquals(missed.copy(starred = true), repo.allProgress().getValue(key))
            val starred = snapshot()
            val first = answer(true)
            val once = repo.allProgress().getValue(key)
            assertEquals(1, once.streak)
            assertTrue(once.isActiveMistake(false))
            checkDaily(2, 1)

            val beforeSecond = snapshot()
            val second = answer(true)
            val twice = repo.allProgress().getValue(key)
            assertEquals(2, twice.streak)
            assertEquals(2, twice.correctCount)
            assertEquals(1, twice.wrongCount)
            assertTrue(twice.starred)
            assertFalse(twice.isActiveMistake(false))
            assertTrue(twice.isActiveMistake(true))
            checkDaily(3, 2)

            repo.restoreSnapshot(second)
            assertEquals(beforeSecond, snapshot())
            repo.restoreSnapshot(first)
            assertEquals(starred, snapshot())
            repo.restoreSnapshot(wrong)
            assertEquals(initial, snapshot())
        }
    }

    @Test
    fun collocationAndPhraseFlashcardBuildersAndFilterCounts() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val loader = SpecialPracticeLoader
        val all = loader.loadCollocations(ctx)
        val entries = categories.map { category -> all.first { it.category == category } }
        val collocationKeys = entries.map { it.id }
        val (verb, adj, prep, noun) = collocationKeys
        val phrases = listOf("take off", "take up", "take over", "take in").map {
            PhraseEntry(it, "释义 $it", "Please ____.", "例句")
        }
        val groups = listOf(PhraseGroup("take", phrases))
        val phraseKeys = phrases.map { loader.phraseGroupKey(it.en) }
        val (off, up, over, inside) = phraseKeys
        val progress = listOf(
            PhraseProgress(verb, KIND_COLLOCATION, "verb", wrongCount = 1),
            PhraseProgress(adj, KIND_COLLOCATION, "adj", starred = true),
            PhraseProgress(noun, KIND_COLLOCATION, "noun", correctCount = 2, wrongCount = 1, streak = 2),
            PhraseProgress(off, KIND_PHRASE_GROUP, wrongCount = 1),
            PhraseProgress(up, KIND_PHRASE_GROUP, correctCount = 2, streak = 2, starred = true),
        ).associateBy { it.phraseKey }

        fun quizzes(
            category: CollocationCategory = CollocationCategory.ALL,
            status: PhraseStatusFilter = PhraseStatusFilter.ALL,
            keys: Set<String>? = null,
        ) = loader.buildCollocationQuizItems(
            entries, 8, category, status, progress, onlyKeys = keys, random = Random(42),
        )
        fun cards(
            scope: PhraseScope = PhraseScope.ALL,
            category: CollocationCategory = CollocationCategory.ALL,
            status: PhraseStatusFilter = PhraseStatusFilter.ALL,
            keys: Set<String>? = null,
        ) = loader.buildPhraseFlashcardItems(
            entries, groups, 8, scope, category, status, progress, onlyKeys = keys, random = Random(42),
        )
        fun phraseQuiz(status: PhraseStatusFilter = PhraseStatusFilter.ALL, keys: Set<String>? = null) =
            loader.buildPhraseQuizItems(
                groups, 8, statusFilter = status, progressMap = progress, onlyKeys = keys, random = Random(42),
            )
        fun checkKeys(items: List<QuizItem>, vararg expected: String) {
            assertEquals(expected.sorted(), items.map { requireNotNull(it.phraseKey) }.sorted())
        }

        for (entry in entries) {
            val item = quizzes(entry.category).single()
            checkKeys(listOf(item), entry.id)
            assertEquals(entry.blank, item.answer)
            assertEquals(item.answer, item.options[item.correctOption])
            checkKeys(cards(category = entry.category), entry.id)
        }
        checkKeys(quizzes(status = PhraseStatusFilter.MISTAKES), verb)
        checkKeys(quizzes(status = PhraseStatusFilter.STARRED), adj)
        checkKeys(quizzes(keys = setOf(prep, noun)), prep, noun)
        val collocationQuiz = quizzes()
        checkKeys(collocationQuiz, verb, adj, prep, noun)
        checkKeys(collocationQuiz.take(3), verb, adj, prep)

        val deck = cards()
        assertTrue(deck.all { it.flashcard && it.options.isEmpty() })
        checkKeys(deck, verb, adj, prep, noun, off, up, over, inside)
        checkKeys(deck.take(6), verb, adj, prep, off, over, inside)
        checkKeys(cards(PhraseScope.COLLOCATION), verb, adj, prep, noun)
        checkKeys(cards(PhraseScope.PHRASE_GROUP), off, up, over, inside)
        checkKeys(cards(status = PhraseStatusFilter.MISTAKES), verb, off)
        checkKeys(cards(status = PhraseStatusFilter.STARRED), adj, up)
        checkKeys(cards(keys = setOf(noun, over)), noun, over)
        checkKeys(cards(PhraseScope.COLLOCATION, status = PhraseStatusFilter.STARRED, keys = setOf(verb, up)))

        val groupQuiz = phraseQuiz()
        checkKeys(groupQuiz, off, up, over, inside)
        checkKeys(groupQuiz.take(3), off, over, inside)
        checkKeys(phraseQuiz(PhraseStatusFilter.MISTAKES), off)
        checkKeys(phraseQuiz(PhraseStatusFilter.STARRED), up)
        checkKeys(phraseQuiz(keys = setOf(over, inside)), over, inside)

        fun counts(
            scope: PhraseScope = PhraseScope.ALL,
            category: CollocationCategory = CollocationCategory.ALL,
            permanent: Boolean = false,
        ) = loader.computePhraseFilterCounts(entries, groups, scope, category, progress, permanent)
        val base = categories.associateWith { 1 } + (CollocationCategory.ALL to 8)
        assertEquals(PhraseFilterCounts(8, 2, 2, base), counts())
        assertEquals(PhraseFilterCounts(8, 3, 2, base), counts(permanent = true))
        assertEquals(PhraseFilterCounts(1, 1, 0, base), counts(category = CollocationCategory.VERB))
        assertEquals(PhraseFilterCounts(1, 0, 1, base), counts(category = CollocationCategory.ADJ))
        val collocationBase = base + (CollocationCategory.ALL to 4)
        assertEquals(PhraseFilterCounts(4, 1, 1, collocationBase), counts(PhraseScope.COLLOCATION))
        assertEquals(
            PhraseFilterCounts(1, 0, 0, collocationBase),
            counts(PhraseScope.COLLOCATION, CollocationCategory.NOUN),
        )
        val groupBase = categories.associateWith { 0 } + (CollocationCategory.ALL to 4)
        assertEquals(PhraseFilterCounts(4, 1, 1, groupBase), counts(PhraseScope.PHRASE_GROUP))
    }

    @Test
    fun backupRoundtripPreservesPhraseProgressAndAcceptsLegacyFormat() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        WordDb(ctx).use { helper ->
            val dispatchers = AppDispatchers()
            val repo = PhraseProgressRepository(helper, dispatchers)
            val backups = BackupRepository(
                ctx, helper, WordBookRepository(ctx, helper, dispatchers),
                ReviewRepository(helper, dispatchers), dispatchers,
            )
            val key = "col_pay_attention_to"
            for (correct in listOf(false, false, true)) {
                repo.recordAnswer(key, KIND_COLLOCATION, "verb", PracticeMode.PHRASE_FLASHCARD, correct, 500L)
            }
            repo.setStarred(key, KIND_COLLOCATION, "verb", true)
            val expected = repo.allProgress()
            val row = expected.getValue(key)
            assertTrue(row.starred)
            assertEquals(2, row.wrongCount)
            assertEquals(1, row.streak)
            val json = backups.exportBackupJson()
            val legacy = JSONObject(json)
            assertEquals(1, legacy.getJSONArray("phraseProgress").length())

            helper.writableDatabase.delete("phrase_progress", null, null)
            assertTrue(repo.allProgress().isEmpty())
            backups.importBackupJson(json)
            assertEquals(expected, repo.allProgress())

            legacy.remove("phraseProgress")
            backups.importBackupJson(legacy.toString())
            assertEquals(expected, repo.allProgress())

            // Replacing with a legacy backup lacking phraseProgress must also clear phrase_progress.
            backups.replaceFromBackupJson(legacy.toString())
            assertTrue(repo.allProgress().isEmpty())
        }
    }
}
