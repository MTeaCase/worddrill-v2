package com.worddrill.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.worddrill.app.data.db.WordDb
import com.worddrill.app.data.repo.NextRepository
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.next.NextBookId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NextLexiconDbTest {

    @Test
    fun loadsBothBooksLosslesslyFromDeduplicatedSqliteLexicon() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = WordDb(context)
        val dispatchers = AppDispatchers(
            io = Dispatchers.Unconfined,
            dbWrite = Dispatchers.Unconfined,
            default = Dispatchers.Unconfined,
        )
        val repo = NextRepository(context, db, dispatchers) {}

        val gaokao = repo.loadCatalog(NextBookId.GAOKAO_3500).getOrThrow()
        val cet4 = repo.loadCatalog(NextBookId.CET4).getOrThrow()

        assertEquals(3859, gaokao.words.size)
        assertEquals(5186, gaokao.senses.size)
        assertEquals(4511, gaokao.words.sumOf { it.phrases.size })

        assertEquals(4574, cet4.words.size)
        assertEquals(6142, cet4.senses.size)
        assertEquals(5491, cet4.words.sumOf { it.phrases.size })

        // Original word_ids and sense_ids remain book-scoped for 100% progress & cloud sync compatibility.
        assertTrue((gaokao.wordsById.keys intersect cet4.wordsById.keys).isEmpty())
        assertTrue((gaokao.sensesById.keys intersect cet4.sensesById.keys).isEmpty())

        // Verify distractor generation works on real SQLite-loaded senses.
        val sampleSense = gaokao.senses.first { it.hasEnglishDefinition && it.examples.isNotEmpty() }
        val question = gaokao.generateMeaningQuestion(sampleSense, Random(42))
        assertNotNull(question)
        assertEquals(4, question!!.options.size)

        db.close()
    }
}
