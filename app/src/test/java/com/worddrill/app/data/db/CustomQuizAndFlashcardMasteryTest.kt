package com.worddrill.app.data.db

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.worddrill.app.data.repo.ReviewRepository
import com.worddrill.app.data.repo.StatsRepository
import com.worddrill.app.data.repo.WordBookRepository
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.model.CustomQuizFilter
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.model.PracticeOrder
import com.worddrill.app.domain.model.QuizSourceScope
import com.worddrill.app.domain.scheduler.ReviewScheduler
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CustomQuizAndFlashcardMasteryTest {

    @Test
    fun flashcardRememberedIncrementsLearningDistribution() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = WordDb(ctx)
        val dispatchers = AppDispatchers()
        val bookRepo = WordBookRepository(ctx, db, dispatchers)
        val reviewRepo = ReviewRepository(db, dispatchers)
        val statsRepo = StatsRepository(db, dispatchers)

        val book = bookRepo.books().first()
        val sample = bookRepo.words(book.id, limit = 3)
        val before = statsRepo.masteryStats(book.id)
        assertEquals(0, before.learning)

        // Flashcard right-swipe ("记得") moves level 0 -> 1, counting toward "学习中"
        reviewRepo.recordAnswer(sample[0].id, PracticeMode.FLASHCARD, correct = true, elapsedMs = 800L)
        reviewRepo.recordAnswer(sample[1].id, PracticeMode.FLASHCARD, correct = true, elapsedMs = 900L)
        // Flashcard left-swipe ("忘了") keeps level = 0
        reviewRepo.recordAnswer(sample[2].id, PracticeMode.FLASHCARD, correct = false, elapsedMs = 1000L)

        val after = statsRepo.masteryStats(book.id)
        assertEquals(2, after.learning)
    }

    @Test
    fun customQuizFilterSupportsAllDimensions() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = WordDb(ctx)
        val dispatchers = AppDispatchers()
        val bookRepo = WordBookRepository(ctx, db, dispatchers)
        val reviewRepo = ReviewRepository(db, dispatchers)

        val book = bookRepo.books().first()
        val words = bookRepo.words(book.id, limit = 10)
        val nounWord = words.firstOrNull { it.pos.startsWith("n") } ?: words[0]
        val wNote = words[1]
        val wMistakeRecent = words[2]
        val wDifficult = words[3]
        val wKnown = words[4]

        bookRepo.setStar(nounWord.id, true)
        bookRepo.setNote(wNote.id, "词根助记")
        reviewRepo.recordAnswer(wMistakeRecent.id, PracticeMode.EN_ZH, correct = false, elapsedMs = 1500L)

        // Two wrong answers -> marked difficult (wrong >= 2 & lower ease)
        reviewRepo.recordAnswer(wDifficult.id, PracticeMode.EN_ZH, correct = false, elapsedMs = 1500L)
        reviewRepo.recordAnswer(wDifficult.id, PracticeMode.EN_ZH, correct = false, elapsedMs = 1500L)

        bookRepo.setStar(wKnown.id, true)
        bookRepo.setKnown(wKnown.id, true)

        val starredExcluded = bookRepo.filterQuizWordIds(
            CustomQuizFilter(book.id, QuizSourceScope.STARRED, excludeKnown = true, order = PracticeOrder.BOOK),
        )
        assertTrue(nounWord.id in starredExcluded)
        assertFalse(wKnown.id in starredExcluded)

        val starredIncluded = bookRepo.filterQuizWordIds(
            CustomQuizFilter(book.id, QuizSourceScope.STARRED, excludeKnown = false, order = PracticeOrder.BOOK),
        )
        assertTrue(wKnown.id in starredIncluded)

        val withNote = bookRepo.filterQuizWordIds(
            CustomQuizFilter(book.id, QuizSourceScope.WITH_NOTE, order = PracticeOrder.BOOK),
        )
        assertEquals(listOf(wNote.id), withNote)

        val mistakes7d = bookRepo.filterQuizWordIds(
            CustomQuizFilter(book.id, QuizSourceScope.MISTAKES_7D, order = PracticeOrder.BOOK),
        )
        assertTrue(wMistakeRecent.id in mistakes7d)
        assertTrue(wDifficult.id in mistakes7d)

        // Check cutoff excludes mistakes older than 7 days
        val futureNow = System.currentTimeMillis() + 8L * ReviewScheduler.DAY_MS
        val mistakesExpired = bookRepo.filterQuizWordIds(
            CustomQuizFilter(book.id, QuizSourceScope.MISTAKES_7D, order = PracticeOrder.BOOK),
            now = futureNow,
        )
        assertTrue(mistakesExpired.isEmpty())

        val difficult = bookRepo.filterQuizWordIds(
            CustomQuizFilter(book.id, QuizSourceScope.DIFFICULT, order = PracticeOrder.BOOK),
        )
        assertTrue(wDifficult.id in difficult)

        val unlearned = bookRepo.filterQuizWordIds(
            CustomQuizFilter(book.id, QuizSourceScope.UNLEARNED, order = PracticeOrder.BOOK),
        )
        assertFalse(wMistakeRecent.id in unlearned)
        assertFalse(wKnown.id in unlearned)
        assertTrue(words[5].id in unlearned)

        val alphaIds = bookRepo.filterQuizWordIds(
            CustomQuizFilter(book.id, QuizSourceScope.ALL, excludeKnown = false, order = PracticeOrder.ALPHABET),
        )
        val alphaWords = bookRepo.wordsByIds(alphaIds.toLongArray()).map { it.text.lowercase() }
        assertEquals(alphaWords.sorted(), alphaWords)
        val pickedAlpha = bookRepo.pickWords(
            bookId = book.id,
            startOrd = 1,
            endOrd = 100,
            count = 10,
            allowRepeat = true,
            order = PracticeOrder.ALPHABET,
            startLetter = nounWord.text.first(),
        )
        assertTrue(pickedAlpha.isNotEmpty())
        assertTrue(pickedAlpha.all { it.text.first().equals(nounWord.text.first(), ignoreCase = true) })
    }

    @Test
    fun permanentMistakesRetainsAfterStreakAndSupportsUndoRestore() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = WordDb(ctx)
        val dispatchers = AppDispatchers()
        val bookRepo = WordBookRepository(ctx, db, dispatchers)
        val reviewRepo = ReviewRepository(db, dispatchers)

        val book = bookRepo.books().first()
        val target = bookRepo.words(book.id, limit = 1).first()

        // 1 wrong answer adds word to mistakes
        reviewRepo.recordAnswer(target.id, PracticeMode.EN_ZH, correct = false, keepMistakes = true)
        assertEquals(1, reviewRepo.mistakes(book.id).size)

        // 2 correct answers keep word in mistakes when keepMistakes = true, streak reaches 2
        reviewRepo.recordAnswer(target.id, PracticeMode.EN_ZH, correct = true, keepMistakes = true)
        reviewRepo.recordAnswer(target.id, PracticeMode.EN_ZH, correct = true, keepMistakes = true)
        val afterStreak = reviewRepo.mistakes(book.id).firstOrNull { it.word.id == target.id }
        assertTrue(afterStreak != null)
        assertEquals(2, afterStreak?.streak)

        // Direct master also keeps mistake when keepMistakes = true
        reviewRepo.recordAnswer(
            target.id,
            PracticeMode.FLASHCARD,
            correct = true,
            markDirectMastered = true,
            keepMistakes = true,
        )
        assertTrue(reviewRepo.mistakes(book.id).any { it.word.id == target.id })

        // Daily pack with activeMistakesOnly excludes consolidated mistake (streak >= 2)
        val pack = reviewRepo.dailyPack(
            bookId = book.id,
            newLimit = 0,
            reviewLimit = 0,
            mistakeLimit = 10,
            activeMistakesOnly = true,
        )
        assertFalse(target.id in pack.mistakes)

        // Manual remove + undo restore preserves exact mistake data
        val saved = reviewRepo.mistakes(book.id).first { it.word.id == target.id }
        reviewRepo.removeMistake(target.id)
        assertFalse(reviewRepo.mistakes(book.id).any { it.word.id == target.id })
        reviewRepo.restoreMistake(saved.word.id, saved.mode, saved.wrongCount, saved.lastAt, saved.streak)
        val restored = reviewRepo.mistakes(book.id).first { it.word.id == target.id }
        assertEquals(saved.wrongCount, restored.wrongCount)
        assertEquals(saved.streak, restored.streak)
    }
}
