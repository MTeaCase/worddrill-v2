package com.worddrill.app.data.db

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.worddrill.app.data.repo.StatsRepository
import com.worddrill.app.data.repo.WordBookRepository
import com.worddrill.app.di.AppDispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WordDbCompatTest {

    @Test
    fun seedsBuiltinBooksAndLoadsInRepositories() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = WordDb(ctx)
        val dispatchers = AppDispatchers()
        val bookRepo = WordBookRepository(db, dispatchers)
        val statsRepo = StatsRepository(db, dispatchers)

        val books = bookRepo.books()
        assertEquals(2, books.size)
        assertEquals(WordDb.BUILTIN_NAME, books[0].name)
        assertEquals(WordDb.CET4_NAME, books[1].name)
        assertTrue(books[0].wordCount > 3000)

        val pack = statsRepo.previewDailyPack(books[0].id, 20, 30, 10)
        assertEquals(20, pack.fresh.size)
    }
}
