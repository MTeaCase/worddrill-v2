package com.worddrill.app.domain.next

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextEngineAndCatalogTest {
    private val today = "2026-01-01"
    private val catalog = NextCatalog.parseJson(
        NextBookId.GAOKAO_3500,
        """
        [
          {"word_id":"w1","word":"learn","tags":{"cefr_level":"B2"},"forms":{"past":"learned / learnt"},
           "phrases":[{"phrase_id":"p1","phrase_en":"learn by heart","definition_zh":"背熟"}],
           "senses":[
             {"sense_id":"study","definition_en":"gain knowledge","definition_zh":"学习",
              "examples":[{"example_en":"We learnt French.","example_zh":"我们学了法语。"}]},
             {"sense_id":"teach","sense_type":"rare","definition_en":"teach a lesson","definition_zh":"教训",
              "examples":[{"example_en":"That will help the learner."}]}
           ]},
          {"word_id":"w2","word":"the","senses":[
            {"sense_id":"article","definition_en":null,"not_definable_in_en":true,"definition_zh":"定冠词"}]},
          {"word_id":"w3","word":"learner","senses":[
            {"sense_id":"student","definition_en":"a pupil","definition_zh":"学生"}]},
          {"word_id":"w4","word":"relearn","senses":[
            {"sense_id":"again","definition_en":"study again","definition_zh":"重新学习"}]},
          {"word_id":"w5","word":"sail","tags":{"cefr_level":"A2"},"senses":[
            {"sense_id":"boat","definition_en":"travel by boat","definition_zh":"航行"}]},
          {"word_id":"w6","word":"bake","senses":[
            {"sense_id":"oven","definition_en":"cook in an oven","definition_zh":"烘焙"}]},
          {"word_id":"w7","word":"jump","senses":[
            {"sense_id":"leap","definition_en":"spring into the air","definition_zh":"跳跃"}]}
        ]
        """.trimIndent(),
    )
    private val planner = NextPlanner(catalog, Random(1))

    @Test
    fun parsesFormsPhrasesRareSensesAndFunctionWords() {
        val word = catalog.wordsById.getValue("w1")
        assertEquals(setOf("learned", "learnt"), word.forms)
        assertEquals("learn by heart", word.phrases.single().en)
        assertEquals("背熟", word.phrases.single().definitionZh)
        assertTrue(word.senses.last().isRare)
        val article = catalog.sensesById.getValue("article")
        assertNull(article.definitionEn)
        assertTrue(article.notDefinableInEn)
        assertFalse(article.hasEnglishDefinition)
        assertNull(catalog.generateMeaningQuestion(article))
        assertNull(catalog.generateListenMeaningQuestion(article))
        assertNull(catalog.generateListenWordQuestion(article))
    }

    @Test
    fun lookupIsScopedToTheCurrentBook() {
        val other = NextCatalog.parseJson(
            NextBookId.CET4,
            """[{"word_id":"w1","word":"sun","senses":[{"sense_id":"sunlight","definition_zh":"阳光"}]}]""",
        )
        for (token in listOf(" Learn ", "learned", "LEARNT")) {
            assertEquals("w1", catalog.findWord(token)?.id)
            assertNull(other.findWord(token))
        }
        assertEquals("sun", other.findWord("sun")?.word)
        assertNull(catalog.findWord("sun"))
    }

    @Test
    fun lookupFallsBackToAliasesSpellingPossessivesAndInflections() {
        val rich = NextCatalog.parseJson(
            NextBookId.CET4,
            """
            [
              {"word_id":"a","word":"a","senses":[{"sense_id":"a1","definition_zh":"一个"}]},
              {"word_id":"can","word":"can","senses":[{"sense_id":"can1","definition_zh":"能"}]},
              {"word_id":"be","word":"be","senses":[{"sense_id":"be1","definition_zh":"是"}]},
              {"word_id":"we","word":"we","senses":[{"sense_id":"we1","definition_zh":"我们"}]},
              {"word_id":"someone","word":"someone","senses":[{"sense_id":"s1","definition_zh":"某人"}]},
              {"word_id":"quick","word":"quick","senses":[{"sense_id":"q1","definition_zh":"快的"}]},
              {"word_id":"official","word":"official","senses":[{"sense_id":"o1","definition_zh":"官方的"}]},
              {"word_id":"steady","word":"steady","senses":[{"sense_id":"st1","definition_zh":"稳定的"}]},
              {"word_id":"electronic","word":"electronic","senses":[{"sense_id":"e1","definition_zh":"电子的"}]},
              {"word_id":"flavour","word":"flavour","senses":[{"sense_id":"f1","definition_zh":"味道"}]},
              {"word_id":"judgement","word":"judgement","senses":[{"sense_id":"j1","definition_zh":"判断"}]},
              {"word_id":"theatre","word":"theatre","senses":[{"sense_id":"th1","definition_zh":"剧院"}]},
              {"word_id":"centimetre","word":"centimetre","senses":[{"sense_id":"cm1","definition_zh":"厘米"}]},
              {"word_id":"disk","word":"disk","senses":[{"sense_id":"d1","definition_zh":"磁盘"}]},
              {"word_id":"maths","word":"maths","senses":[{"sense_id":"m1","definition_zh":"数学"}]},
              {"word_id":"toward","word":"toward","senses":[{"sense_id":"tw1","definition_zh":"朝向"}]},
              {"word_id":"tooth","word":"tooth","senses":[{"sense_id":"to1","definition_zh":"牙齿"}]},
              {"word_id":"bake","word":"bake","senses":[{"sense_id":"bk1","definition_zh":"烘焙"}]}
            ]
            """.trimIndent(),
        )
        assertEquals("a", rich.findWord("an")?.id)
        assertEquals("can", rich.findWord("cannot")?.id)
        assertEquals("be", rich.findWord("were")?.id)
        assertEquals("we", rich.findWord("us")?.id)
        assertEquals("someone", rich.findWord("someone's")?.id)
        assertEquals("someone", rich.findWord("someone’s")?.id)
        assertEquals("quick", rich.findWord("quickly")?.id)
        assertEquals("official", rich.findWord("officially")?.id)
        assertEquals("steady", rich.findWord("steadily")?.id)
        assertEquals("electronic", rich.findWord("electronically")?.id)
        assertEquals("flavour", rich.findWord("flavor")?.id)
        assertEquals("judgement", rich.findWord("judgment")?.id)
        assertEquals("theatre", rich.findWord("theater")?.id)
        assertEquals("centimetre", rich.findWord("centimeters")?.id)
        assertEquals("disk", rich.findWord("disc")?.id)
        assertEquals("maths", rich.findWord("math")?.id)
        assertEquals("toward", rich.findWord("towards")?.id)
        assertEquals("tooth", rich.findWord("toothed")?.id)
        assertEquals("bake", rich.findWord("baking")?.id)
        assertNull(rich.findWord("xyzunknown"))
    }

    @Test
    fun searchMatchesOnlyHeadwordAndForms() {
        assertEquals(listOf("w1", "w3", "w4"), catalog.search("learn").map { it.id })
        assertEquals(listOf("w1"), catalog.search("learnt").map { it.id })
        assertTrue(catalog.search("knowledge").isEmpty()) // definitionEn
        assertTrue(catalog.search("学习").isEmpty()) // definitionZh
        assertTrue(catalog.search("by heart").isEmpty()) // phrase
    }

    @Test
    fun meaningChoicesExcludeFamilyAndOverlappingTranslations() {
        val question = requireNotNull(catalog.generateMeaningQuestion(catalog.sensesById.getValue("study"), Random(2)))
        assertEquals("learnt", question.target)
        assertEquals("We learnt French.", question.prompt)
        assertEquals("gain knowledge", question.correct)
        val translations = mapOf(
            "gain knowledge" to "学习", "teach a lesson" to "教训", "travel by boat" to "航行",
            "cook in an oven" to "烘焙", "spring into the air" to "跳跃",
        )
        assertEquals(4, question.options.size)
        assertEquals(4, question.options.toSet().size)
        assertTrue(translations.keys.containsAll(question.options))
        for (choice in question.options) {
            assertEquals(translations.getValue(choice), catalog.choiceTranslation(question, choice))
        }
    }

    @Test
    fun onlyMatchedContextFavorsMultipleDistinctSensesOfTheAnswerWord() {
        val learn = catalog.wordsById.getValue("w1")
        val study = learn.senses.first()
        val discover = study.copy(id = "discover", definitionEn = "find out news", definitionZh = "得知")
        val choices = NextCatalog(catalog.bookId, listOf(learn.copy(senses = learn.senses + discover)) + catalog.words.drop(1))
        val alternatives = setOf("teach a lesson", "find out news")
        val unmatched = study.copy(examples = learn.senses.last().examples) // "learner" does not match "learn".
        var bothIncluded = 0
        repeat(64) { seed ->
            val context = requireNotNull(choices.generateMeaningQuestion(study, Random(seed)))
            if (context.options.containsAll(alternatives)) bothIncluded++
            val listening = requireNotNull(choices.generateListenMeaningQuestion(study, Random(seed)))
            val bare = requireNotNull(choices.generateMeaningQuestion(unmatched, Random(seed)))
            assertTrue(listening.options.none { it in alternatives })
            assertTrue(bare.options.none { it in alternatives })
        }
        assertTrue("Both other senses appeared in $bothIncluded of 64 questions", bothIncluded >= 56)
    }

    @Test
    fun seededChoicesPreferMatchingPartsOfSpeechAndVaryWithoutConflicts() {
        val verbs = listOf("sail", "bake", "jump", "walk", "read", "sing", "send", "draw", "wash", "swim", "ride", "talk")
        val nouns = listOf("book", "desk", "roof", "fish")
        val words = (nouns + verbs + listOf("play", "game")).map { head ->
            val translation = when (head) {
                "play", "game" -> "玩"
                "walk", "ride" -> "出行"
                else -> ""
            }
            val sense = catalog.senses.first().copy(
                id = head, wordId = head, word = head, partOfSpeech = if (head in nouns) "noun" else "verb",
                definitionEn = "to $head", definitionZh = translation, examples = emptyList(),
            )
            catalog.words.first().copy(id = head, word = head, senses = listOf(sense), forms = emptySet())
        }
        val choices = NextCatalog(catalog.bookId, words)
        val answer = choices.sensesById.getValue("play")
        for (generate in listOf(choices::generateMeaningQuestion, choices::generateListenMeaningQuestion,
            choices::generateListenWordQuestion)) {
            val sets = (0 until 24).map { seed ->
                val question = requireNotNull(generate(answer, Random(seed)))
                assertEquals(4, question.options.size)
                val wrong = (question.options - question.correct).map { it.removePrefix("to ") }.toSet()
                assertEquals(3, wrong.size)
                assertTrue(wrong.all { it in verbs })
                assertFalse("walk" in wrong && "ride" in wrong)
                wrong
            }
            assertTrue(sets.distinct().size > 1)
        }
    }

    @Test
    fun conflictingTopCandidatesFallBackToOtherWords() {
        val boat = catalog.wordsById.getValue("w5")
        val senses = List(12) { boat.senses.single().copy(id = "boat$it", partOfSpeech = "verb") }
        val study = catalog.sensesById.getValue("study").copy(partOfSpeech = "verb")
        val choices = NextCatalog(catalog.bookId, listOf(
            catalog.words.first().copy(senses = listOf(study)), boat.copy(senses = senses),
            catalog.wordsById.getValue("w6"), catalog.wordsById.getValue("w7"),
        ))
        val question = requireNotNull(choices.generateListenWordQuestion(study, Random(4)))
        assertEquals(setOf("learn", "sail", "bake", "jump"), question.options.toSet())
    }

    @Test
    fun globalCefrFiltersStatsAndPlansButKeepsHistoricalMistakes() {
        val filtered = NextPlanner(catalog, Random(8), skipMastered = true, cefrLevels = setOf(NextCefrLevel.B2))
        val states = listOf(
            NextProgress("study", dueDay = today),
            NextProgress("boat", dueDay = "2025-12-30", mistakeActive = true),
            NextProgress("oven", level = NextScheduler.masteredLevel, mistakeActive = true),
        ).associateBy { it.senseId }
        assertEquals(listOf("study"), filtered.due(states, today).map { it.id })
        assertEquals(listOf("teach"), filtered.newSenses(states).map { it.id })
        assertEquals(today, filtered.nextDueDay(states))
        val modes = listOf(
            NextPracticeMode.TODAY, NextPracticeMode.DUE, NextPracticeMode.SPECIAL_FLASH,
            NextPracticeMode.SPECIAL_MEANING, NextPracticeMode.SPECIAL_LISTEN_MEANING, NextPracticeMode.SPECIAL_LISTEN_WORD,
        )
        for (mode in modes) {
            val expected = if (mode == NextPracticeMode.DUE) setOf("study") else setOf("study", "teach")
            assertEquals(expected, filtered.plan(mode, states, today).map { it.sense.id }.toSet())
            val overrideCards = filtered.plan(mode, states, today, cefrLevels = setOf(NextCefrLevel.A2))
            assertEquals("boat", overrideCards.single().sense.id)
        }
        assertEquals(setOf("boat", "oven"), filtered.mistakes(states).map { it.id }.toSet())
        assertEquals("boat", filtered.practiceMistakes(states).single().id)
        val mistakes = filtered.plan(NextPracticeMode.MISTAKES, states, today, cefrLevels = setOf(NextCefrLevel.C2))
        assertEquals("boat", mistakes.single().sense.id)
    }

    @Test
    fun meaningCefrFilterKeepsBothB2SensesAndUsesOtherWordsForDistractors() {
        val cards = planner.plan(
            NextPracticeMode.SPECIAL_MEANING, emptyMap(), today, cefrLevels = setOf(NextCefrLevel.B2),
        )
        assertEquals(setOf("study", "teach"), cards.map { it.sense.id }.toSet())
        assertTrue(cards.all { it.word.cefrLevel == "B2" && it.choices.size == 4 })
    }

    @Test
    fun emptyMeaningCefrFilterIncludesAllDefinableSensesEvenWithoutTags() {
        val cards = planner.plan(NextPracticeMode.SPECIAL_MEANING, emptyMap(), today, cefrLevels = emptySet())
        val expected = catalog.senses.filter { it.hasEnglishDefinition }.map { it.id }.toSet()
        assertEquals(expected, cards.map { it.sense.id }.toSet())
    }

    @Test
    fun unmatchedMeaningCefrFilterReturnsNoCards() {
        val cards = planner.plan(
            NextPracticeMode.SPECIAL_MEANING, emptyMap(), today, cefrLevels = setOf(NextCefrLevel.C2),
        )
        assertTrue(cards.isEmpty())
    }

    @Test
    fun listeningQuestionsRequireThreeSuitableDistractors() {
        val small = NextCatalog(catalog.bookId, catalog.words.take(6))
        val study = small.sensesById.getValue("study")
        assertNull(small.generateListenMeaningQuestion(study))
        assertNull(small.generateListenWordQuestion(study))
    }

    @Test
    fun listenMeaningUsesHeadwordAndTranslatesDefinitionChoices() {
        val q = requireNotNull(catalog.generateListenMeaningQuestion(catalog.sensesById.getValue("study"), Random(5)))
        assertEquals("listen_meaning:study", q.id)
        assertEquals("study", q.senseId)
        assertEquals("learn", q.prompt)
        assertEquals("learn", q.target)
        assertEquals("gain knowledge", q.correct)
        assertEquals("学习", q.explanation)
        assertEquals("我们学了法语。", q.promptTranslation)
        val translations = mapOf(
            "gain knowledge" to "学习", "travel by boat" to "航行",
            "cook in an oven" to "烘焙", "spring into the air" to "跳跃",
        )
        assertEquals(4, q.options.size)
        assertEquals(translations.keys, q.options.toSet())
        for (choice in q.options) assertEquals(translations[choice], catalog.choiceTranslation(q, choice))
        val boat = catalog.sensesById.getValue("boat")
        assertEquals("航行", catalog.generateListenMeaningQuestion(boat)?.promptTranslation)
    }

    @Test
    fun listenWordUsesTargetSenseAndLooksUpOtherHeadwordsIgnoringCase() {
        val q = requireNotNull(catalog.generateListenWordQuestion(catalog.sensesById.getValue("teach"), Random(6)))
        assertEquals("listen_word:teach", q.id)
        assertEquals("teach", q.senseId)
        assertEquals("teach a lesson", q.prompt)
        assertEquals("learn", q.target)
        assertEquals("learn", q.correct)
        assertEquals("教训", q.explanation)
        assertEquals("教训", q.promptTranslation)
        assertEquals(4, q.options.size)
        assertEquals(4, q.options.distinctBy { it.lowercase() }.size)
        assertEquals("教训", catalog.choiceTranslation(q, q.correct))
        for (choice in q.options - q.correct) {
            val word = catalog.words.single { it.word == choice }
            assertEquals(word.senses.first().definitionZh, catalog.choiceTranslation(q, choice.uppercase()))
        }
        assertNull(catalog.choiceTranslation(q, "unknown"))
    }

    private val listeningModes = mapOf(
        NextPracticeMode.SPECIAL_LISTEN_MEANING to NextKind.LISTEN_MEANING,
        NextPracticeMode.SPECIAL_LISTEN_WORD to NextKind.LISTEN_WORD,
    )

    @Test
    fun listeningPlansSkipMasteredAndUnbuildableQuestions() {
        val filtered = NextPlanner(catalog, Random(7), skipMastered = true)
        val states = mapOf("study" to NextProgress("study", level = NextScheduler.masteredLevel))
        val small = NextCatalog(catalog.bookId, catalog.words.take(3))
        for ((mode, kind) in listeningModes) {
            val cards = filtered.plan(mode, states, today)
            assertTrue(cards.any { it.sense.id == "teach" })
            for (card in cards) {
                assertTrue(card.sense.hasEnglishDefinition)
                assertFalse(card.sense.id == "study")
                assertEquals(kind, card.kind)
                assertEquals(kind.name.lowercase() + ":" + card.sense.id, card.question?.id)
                assertEquals(4, card.choices.size)
            }
            assertTrue(NextPlanner(small).plan(mode, emptyMap(), today).isEmpty())
        }
        assertTrue(planner.plan(NextPracticeMode.TODAY, emptyMap(), today).none { it.kind in listeningModes.values })
    }

    @Test
    fun listeningMistakesNeedTwoConsecutiveSuccessesWithoutRescheduling() {
        for ((mode, kind) in listeningModes) {
            var state = NextProgress("study", level = 4, dueDay = "2026-01-08")
            for ((correct, streak) in listOf(false to 0, true to 1, false to 0, true to 1, true to 0)) {
                state = NextScheduler.after(state, attempt(mode, correct, kind))
                assertEquals(kind.name, state.lastKind)
                assertEquals(1L, state.updatedAt)
                assertEquals(!correct || streak == 1, state.mistakeActive)
                assertEquals(streak, state.streak)
                assertEquals(4, state.level)
                assertEquals("2026-01-08", state.dueDay)
                assertNull(state.scheduledDay)
            }
        }
    }

    @Test
    fun substringInsideLearnerDoesNotMatchLearn() {
        val question = requireNotNull(catalog.generateMeaningQuestion(catalog.sensesById.getValue("teach"), Random(3)))
        assertEquals("learn", question.target)
        assertEquals("learn", question.prompt)
    }

    private fun attempt(
        mode: NextPracticeMode,
        correct: Boolean,
        kind: NextKind = NextKind.MEANING,
    ) = NextAttempt("a", "session", mode, "study", kind, correct, today, 1L, null)

    @Test
    fun flashLevelUpAdvancesOneAtATimeAndMasteredJumpsToSeven() {
        val flash = attempt(NextPracticeMode.SPECIAL_FLASH, true, NextKind.FLASH)
        val initial = NextProgress("study")
        var state = initial
        for (expected in listOf(1, 2, 3, 4, 5, 6, 7, 7)) {
            state = NextScheduler.after(state, flash, NextFlashMastery.LEVEL_UP)
            assertEquals(expected, state.level)
        }
        assertEquals(7, NextScheduler.after(initial, flash, NextFlashMastery.MASTERED).level)
    }

    @Test
    fun mistakesRequireTwoConsecutiveCorrectAnswers() {
        val wrong = attempt(NextPracticeMode.SPECIAL_MEANING, false)
        val right = attempt(NextPracticeMode.MISTAKES, true)
        var state = NextProgress("study")
        repeat(2) {
            state = NextScheduler.after(state, wrong)
            assertTrue(state.mistakeActive)
            assertEquals(0, state.streak)
            state = NextScheduler.after(state, right)
            assertTrue(state.mistakeActive)
            assertEquals(1, state.streak)
        }
        state = NextScheduler.after(state, right)
        assertFalse(state.mistakeActive)
        assertEquals(0, state.streak)
    }

    @Test
    fun sameDayReviewPromotesOnceAndDemotesNoLowerThanZero() {
        for (mode in listOf(NextPracticeMode.TODAY, NextPracticeMode.DUE)) {
            val right = attempt(mode, true)
            val wrong = attempt(mode, false)
            val promoted = NextScheduler.after(NextProgress("study", level = 2, dueDay = today), right)
            assertEquals(3, promoted.level)
            assertEquals("2026-01-05", promoted.dueDay)
            assertEquals(promoted, NextScheduler.after(promoted, right))
            var state = promoted
            for (expected in listOf(2, 1, 0, 0)) {
                state = NextScheduler.after(state, wrong)
                assertEquals(expected, state.level)
                assertEquals("2026-01-02", state.dueDay)
            }
            assertEquals(0, NextScheduler.after(state, right).level)
        }
    }

    @Test
    fun manualLevelsUseTheirOwnReviewIntervals() {
        val dueDays = listOf(
            "2026-01-02", "2026-01-02", "2026-01-03", "2026-01-05",
            "2026-01-08", "2026-01-16", "2026-01-31", null,
        )
        dueDays.forEachIndexed { level, due ->
            val state = NextScheduler.setLevel(NextProgress("study", level = 4), level, today, 1L)
            assertEquals(level, state.level)
            assertEquals(due, state.dueDay)
            assertEquals(today, state.scheduledDay)
        }
    }

    @Test
    fun masteredLevelHasNoDueDateAndIsExcludedFromDueNewAndNextDue() {
        val masteredNew = NextScheduler.setLevel(NextProgress("study", level = 6), NextScheduler.masteredLevel, today, 1L)
        assertNull(masteredNew.dueDay)
        val legacyMastered = NextProgress("teach", level = NextScheduler.masteredLevel, dueDay = today)
        val activeDue = NextProgress("boat", level = 2, dueDay = "2026-01-05")
        val states = mapOf("study" to masteredNew, "teach" to legacyMastered, "boat" to activeDue)
        val defaultPlanner = NextPlanner(catalog, Random(1), skipMastered = false)
        assertTrue(defaultPlanner.due(states, today).isEmpty())
        assertFalse(defaultPlanner.newSenses(states).any { it.id == "study" || it.id == "teach" })
        assertEquals("2026-01-05", defaultPlanner.nextDueDay(states))
        val todayIds = defaultPlanner.plan(NextPracticeMode.TODAY, states, today, limit = 20).map { it.sense.id }
        assertFalse("study" in todayIds)
        assertFalse("teach" in todayIds)
    }

    @Test
    fun clozeChoicePrefersLookalikeAndSamePosDistractors() {
        val confusableCatalog = NextCatalog.parseJson(
            NextBookId.CET4,
            """
            [
              {"word_id":"x1","word":"adapt","tags":{"cefr_level":"B2","frequency_band":2},
               "senses":[{"sense_id":"sx1","part_of_speech":"v.","definition_en":"change behavior to fit new conditions","definition_zh":"适应",
                 "examples":[{"example_en":"You must adapt to the new city.","example_zh":"你必须适应新城市。"}]}]},
              {"word_id":"x2","word":"adopt","tags":{"cefr_level":"B2","frequency_band":2},
               "senses":[{"sense_id":"sx2","part_of_speech":"v.","definition_en":"take and use a new idea or child","definition_zh":"采用"}]},
              {"word_id":"x3","word":"adept","tags":{"cefr_level":"B2","frequency_band":2},
               "senses":[{"sense_id":"sx3","part_of_speech":"v.","definition_en":"practice carefully with steady effort","definition_zh":"熟练"}]},
              {"word_id":"x4","word":"adjust","tags":{"cefr_level":"B2","frequency_band":2},
               "senses":[{"sense_id":"sx4","part_of_speech":"v.","definition_en":"alter slightly to fit new conditions","definition_zh":"调整"}]},
              {"word_id":"x5","word":"table","tags":{"cefr_level":"A1","frequency_band":1},
               "senses":[{"sense_id":"sx5","part_of_speech":"n.","definition_en":"flat wooden furniture","definition_zh":"桌子"}]},
              {"word_id":"x6","word":"apple","tags":{"cefr_level":"A1","frequency_band":1},
               "senses":[{"sense_id":"sx6","part_of_speech":"n.","definition_en":"round sweet fruit","definition_zh":"苹果"}]},
              {"word_id":"x7","word":"chair","tags":{"cefr_level":"A1","frequency_band":1},
               "senses":[{"sense_id":"sx7","part_of_speech":"n.","definition_en":"seat for one person","definition_zh":"椅子"}]}
            ]
            """.trimIndent(),
        )
        val q = requireNotNull(confusableCatalog.generateClozeChoiceQuestion(confusableCatalog.sensesById.getValue("sx1"), Random(1)))
        assertEquals(setOf("adapt", "adopt", "adept", "adjust"), q.options.toSet())
    }

    @Test
    fun newSensesInterleaveWordsBeforeReturningToSecondSense() {
        assertEquals(
            listOf("study", "article", "student", "again", "boat", "oven", "leap", "teach"),
            planner.newSenses(emptyMap()).map { it.id },
        )
    }

    @Test
    fun todayTakesOldestDueFirstThenFillsWithDistinctNewSenses() {
        val states = listOf(
            NextProgress("teach", dueDay = "2025-12-31"),
            NextProgress("boat", dueDay = today),
            NextProgress("student", dueDay = "2026-01-02"),
        ).associateBy { it.senseId }
        val cards = planner.plan(NextPracticeMode.TODAY, states, today, limit = 5)
        assertEquals(listOf("teach", "boat", "study", "article", "again"), cards.map { it.sense.id })
    }

    @Test
    fun masteredSenseIsSkippedExceptForExplicitMistakePractice() {
        val filtered = NextPlanner(catalog, Random(4), skipMastered = true)
        val states = mapOf("study" to NextProgress("study", level = 7, dueDay = today, mistakeActive = true))
        val ids = filtered.plan(NextPracticeMode.TODAY, states, today).map { it.sense.id }
        assertFalse("study" in ids)
        assertTrue("teach" in ids)
        assertTrue(filtered.plan(NextPracticeMode.MISTAKES, states, today).isEmpty())
        val retry = filtered.plan(NextPracticeMode.MISTAKES, states, today, onlySenseId = "study").single()
        assertEquals("study", retry.sense.id)
        assertEquals(NextKind.MEANING, retry.kind)
    }

    @Test
    fun functionWordsOnlyAppearAsFlashcards() {
        val states = mapOf("article" to NextProgress("article", dueDay = today))
        val meanings = planner.plan(NextPracticeMode.SPECIAL_MEANING, states, today)
        assertTrue(meanings.any { it.sense.id == "study" })
        assertFalse(meanings.any { it.sense.id == "article" })
        for (mode in listOf(NextPracticeMode.TODAY, NextPracticeMode.SPECIAL_FLASH)) {
            val article = planner.plan(mode, states, today).single { it.sense.id == "article" }
            assertEquals(NextKind.FLASH, article.kind)
            assertNull(article.question)
        }
    }

    @Test
    fun clozeChoiceMatchesInflectionShapeAndSentenceStartCasing() {
        val clozeCatalog = NextCatalog.parseJson(
            NextBookId.GAOKAO_3500,
            """
            [
              {"word_id":"c1","word":"walk","tags":{"cefr_level":"A2"},"forms":{"past":"walked","present_participle":"walking"},
               "senses":[{"sense_id":"s_walk","part_of_speech":"v.","definition_en":"move on foot","definition_zh":"走",
                 "examples":[{"example_en":"Walking quickly helped him warm up.","example_zh":"快走帮他暖和起来。"}]}]},
              {"word_id":"c2","word":"jump","tags":{"cefr_level":"A2"},"forms":{"past":"jumped","present_participle":"jumping"},
               "senses":[{"sense_id":"s_jump","part_of_speech":"v.","definition_en":"push off ground","definition_zh":"跳"}]},
              {"word_id":"c3","word":"cook","tags":{"cefr_level":"A2"},"forms":{"past":"cooked","present_participle":"cooking"},
               "senses":[{"sense_id":"s_cook","part_of_speech":"v.","definition_en":"prepare food","definition_zh":"做饭"}]},
              {"word_id":"c4","word":"read","tags":{"cefr_level":"A2"},"forms":{"present_participle":"reading"},
               "senses":[{"sense_id":"s_read","part_of_speech":"v.","definition_en":"look at printed words","definition_zh":"阅读"}]},
              {"word_id":"c5","word":"swim","tags":{"cefr_level":"B1"},"forms":{"present_participle":"swimming"},
               "senses":[{"sense_id":"s_swim","part_of_speech":"v.","definition_en":"move through water","definition_zh":"游泳"}]},
              {"word_id":"c6","word":"noex","tags":{"cefr_level":"B2"},"senses":[
                {"sense_id":"s_noex","part_of_speech":"v.","definition_en":"missing example","definition_zh":"无例句"}]}
            ]
            """.trimIndent(),
        )
        val walk = clozeCatalog.sensesById.getValue("s_walk")
        val q = requireNotNull(clozeCatalog.generateClozeChoiceQuestion(walk, Random(2)))
        assertEquals("cloze_choice:s_walk", q.id)
        assertEquals("Walking", q.target)
        assertEquals("Walking", q.correct)
        assertEquals(4, q.options.size)
        assertEquals(4, q.options.distinctBy { it.lowercase() }.size)
        assertTrue(q.options.all { it.first().isUpperCase() && it.endsWith("ing") })
        assertEquals("走", clozeCatalog.choiceTranslation(q, "Walking"))
        for (wrong in q.options - q.correct) {
            assertTrue(!clozeCatalog.choiceTranslation(q, wrong).isNullOrBlank())
        }
        assertNull(clozeCatalog.generateClozeChoiceQuestion(clozeCatalog.sensesById.getValue("s_noex")))

        val clozePlanner = NextPlanner(clozeCatalog, Random(3), skipMastered = true)
        val choiceCards = clozePlanner.plan(NextPracticeMode.SPECIAL_CLOZE_CHOICE, emptyMap(), today)
        assertEquals(listOf("s_walk"), choiceCards.map { it.sense.id })
        assertEquals(NextKind.CLOZE_CHOICE, choiceCards.single().kind)
        val spellCards = clozePlanner.plan(NextPracticeMode.SPECIAL_CLOZE_SPELL, emptyMap(), today)
        assertEquals(listOf("s_walk"), spellCards.map { it.sense.id })
        assertEquals(NextKind.CLOZE_SPELL, spellCards.single().kind)
        assertEquals("Walking", spellCards.single().question?.correct)
        assertTrue(clozePlanner.plan(NextPracticeMode.SPECIAL_CLOZE_SPELL, mapOf("s_walk" to NextProgress("s_walk", level = NextScheduler.masteredLevel)), today).isEmpty())
    }

    @Test
    fun clozeMistakesUpdateWithoutRescheduling() {
        val study = catalog.sensesById.getValue("study")
        val spellQ = requireNotNull(catalog.generateClozeSpellQuestion(study, Random(1)))
        assertEquals("cloze_spell:study", spellQ.id)
        assertEquals("learnt", spellQ.target)
        assertEquals("learnt", spellQ.correct)
        assertNull(catalog.generateClozeSpellQuestion(catalog.sensesById.getValue("teach")))

        for ((mode, kind) in listOf(
            NextPracticeMode.SPECIAL_CLOZE_CHOICE to NextKind.CLOZE_CHOICE,
            NextPracticeMode.SPECIAL_CLOZE_SPELL to NextKind.CLOZE_SPELL,
        )) {
            val initial = NextProgress("study", level = 2, dueDay = "2026-01-05")
            val wrong = NextScheduler.after(initial, NextAttempt("a1", "s1", mode, "study", kind, false, today, 1L, "x"))
            assertTrue(wrong.mistakeActive)
            assertEquals("2026-01-05", wrong.dueDay)
            val pass1 = NextScheduler.after(wrong, NextAttempt("a2", "s1", mode, "study", kind, true, today, 2L, "ok"))
            assertTrue(pass1.mistakeActive)
            val pass2 = NextScheduler.after(pass1, NextAttempt("a3", "s1", mode, "study", kind, true, today, 3L, "ok"))
            assertFalse(pass2.mistakeActive)
            assertEquals("2026-01-05", pass2.dueDay)
        }
    }

    @Test
    fun phraseDrillGeneratesOptionsAndDoesNotAlterSenseScheduleOrMistakes() {
        val phraseCatalog = NextCatalog.parseJson(
            NextBookId.GAOKAO_3500,
            """
            [
              {"word_id":"p1","word":"heart","tags":{"cefr_level":"A2"},
               "phrases":[{"phrase_id":"ph1","phrase_en":"by heart","definition_en":"from memory alone","definition_zh":"熟记",
                 "example_en":"She knows the poem by heart.","example_zh":"她把这首诗背熟了。"}],
               "senses":[{"sense_id":"s_p1","definition_en":"organ that pumps blood","definition_zh":"心脏"}]},
              {"word_id":"p2","word":"mind","tags":{"cefr_level":"B1"},
               "phrases":[{"phrase_id":"ph2","phrase_en":"keep in mind","definition_en":"remember to consider","definition_zh":"记住"}],
               "senses":[{"sense_id":"s_p2","definition_en":"thinking ability","definition_zh":"头脑"}]},
              {"word_id":"p3","word":"hand","tags":{"cefr_level":"A2"},
               "phrases":[{"phrase_id":"ph3","phrase_en":"give a hand","definition_en":"offer practical help","definition_zh":"帮忙"}],
               "senses":[{"sense_id":"s_p3","definition_en":"body part for holding","definition_zh":"手"}]},
              {"word_id":"p4","word":"time","tags":{"cefr_level":"B1"},
               "phrases":[{"phrase_id":"ph4","phrase_en":"in time","definition_en":"before the deadline","definition_zh":"及时"}],
               "senses":[{"sense_id":"s_p4","definition_en":"measurable duration","definition_zh":"时间"}]},
              {"word_id":"p5","word":"nod","tags":{"cefr_level":"B2"},
               "phrases":[{"phrase_id":"ph5","phrase_en":"nod off","definition_en":"fall asleep briefly","definition_zh":"打瞌睡"}],
               "senses":[{"sense_id":"s_p5","definition_en":"move head down","definition_zh":"点头"}]}
            ]
            """.trimIndent(),
        )
        val phrasePlanner = NextPlanner(phraseCatalog, Random(9))
        val cards = phrasePlanner.plan(NextPracticeMode.SPECIAL_PHRASE, emptyMap(), today, cefrLevels = setOf(NextCefrLevel.A2))
        assertEquals(2, cards.size)
        assertTrue(cards.all { it.kind == NextKind.PHRASE && it.choices.size == 4 && it.question != null })
        val byHeart = cards.single { it.question?.target == "by heart" }
        val q = requireNotNull(byHeart.question)
        assertEquals("phrase:ph1", q.id)
        assertEquals("熟记", phraseCatalog.choiceTranslation(q, q.correct))
        assertEquals("by heart", phraseCatalog.choicePhrase(q, q.correct)?.second?.en)

        val initial = NextProgress("s_p1", level = 3, dueDay = "2026-01-10", mistakeActive = false)
        val afterWrong = NextScheduler.after(
            initial,
            NextAttempt("ap1", "sp1", NextPracticeMode.SPECIAL_PHRASE, "s_p1", NextKind.PHRASE, false, today, 10L, "wrong", elapsedMs = 4500L),
        )
        assertFalse(afterWrong.mistakeActive)
        assertEquals(3, afterWrong.level)
        assertEquals("2026-01-10", afterWrong.dueDay)
        assertEquals("PHRASE", afterWrong.lastKind)
    }

    @Test
    fun phraseDrillDistractorsAvoidConflictingDefinitions() {
        val phraseCatalog = NextCatalog.parseJson(
            NextBookId.GAOKAO_3500,
            """
            [
              {"word_id":"pd1","word":"quit","tags":{"cefr_level":"B1"},
               "phrases":[{"phrase_id":"pph1","phrase_en":"give up","definition_en":"stop trying to do something","definition_zh":"放弃"}],
               "senses":[{"sense_id":"s_pd1","definition_en":"leave a place","definition_zh":"离开"}]},
              {"word_id":"pd2","word":"halt","tags":{"cefr_level":"B1"},
               "phrases":[{"phrase_id":"pph2","phrase_en":"call off","definition_en":"cancel an arranged event","definition_zh":"取消"}],
               "senses":[{"sense_id":"s_pd2","definition_en":"bring to a stop","definition_zh":"停止"}]},
              {"word_id":"pd3","word":"abort","tags":{"cefr_level":"B1"},
               "phrases":[{"phrase_id":"pph3","phrase_en":"scrap it","definition_en":"cancel an arranged event completely","definition_zh":"彻底取消"}],
               "senses":[{"sense_id":"s_pd3","definition_en":"end early","definition_zh":"中止"}]},
              {"word_id":"pd4","word":"meet","tags":{"cefr_level":"B1"},
               "phrases":[{"phrase_id":"pph4","phrase_en":"drop by","definition_en":"visit informally for a short time","definition_zh":"顺便拜访"}],
               "senses":[{"sense_id":"s_pd4","definition_en":"come together","definition_zh":"遇见"}]},
              {"word_id":"pd5","word":"read","tags":{"cefr_level":"B1"},
               "phrases":[{"phrase_id":"pph5","phrase_en":"look over","definition_en":"examine quickly before deciding","definition_zh":"浏览"}],
               "senses":[{"sense_id":"s_pd5","definition_en":"interpret written words","definition_zh":"阅读"}]}
            ]
            """.trimIndent(),
        )
        val word = phraseCatalog.words.first()
        val phrase = word.phrases.first()
        repeat(20) { seed ->
            val q = requireNotNull(phraseCatalog.generatePhraseQuestion(word, phrase, Random(seed)))
            assertEquals(4, q.options.size)
            val bothCancel = q.options.any { it == "cancel an arranged event" } &&
                q.options.any { it == "cancel an arranged event completely" }
            assertFalse("Conflicting phrase distractors should not appear together (seed=$seed)", bothCancel)
        }
    }
}
