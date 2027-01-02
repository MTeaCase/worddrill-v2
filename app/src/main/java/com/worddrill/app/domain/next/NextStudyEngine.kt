package com.worddrill.app.domain.next

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

object NextDays {
    private fun format() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }

    fun todayIso(nowMs: Long = System.currentTimeMillis()): String = format().format(Date(nowMs))

    fun addDays(isoDay: String, days: Int): String {
        val formatter = format()
        val calendar = Calendar.getInstance(Locale.US)
        calendar.time = requireNotNull(formatter.parse(isoDay))
        calendar.add(Calendar.DAY_OF_MONTH, days)
        return formatter.format(calendar.time)
    }

    fun recentDays(todayIso: String, count: Int): List<String> =
        List(count) { addDays(todayIso, it + 1 - count) }
}

object NextScheduler {
    val intervals = listOf(1, 1, 2, 4, 7, 15, 30, 60)
    val masteredLevel = intervals.lastIndex

    fun setLevel(
        state: NextProgress,
        level: Int,
        today: String,
        nowMs: Long = System.currentTimeMillis(),
    ): NextProgress {
        require(level in intervals.indices)
        return state.copy(
            level = level,
            dueDay = if (level == masteredLevel) null else NextDays.addDays(today, intervals[level]),
            scheduledDay = today,
            updatedAt = nowMs,
        )
    }

    fun after(
        current: NextProgress,
        attempt: NextAttempt,
        flashMastery: NextFlashMastery = NextFlashMastery.LEVEL_UP,
        keepMistakesPermanently: Boolean = false,
    ): NextProgress {
        require(current.senseId == attempt.senseId)
        val next = (current.level + 1).coerceAtMost(masteredLevel)
        val base = current.copy(lastKind = attempt.kind.name, updatedAt = attempt.timeMs)
        if (attempt.kind == NextKind.PHRASE) return base
        if (attempt.kind == NextKind.FLASH && attempt.correct) {
            val level = if (flashMastery == NextFlashMastery.MASTERED) masteredLevel else next
            return setLevel(base, level, attempt.day, attempt.timeMs)
        }
        val state = when {
            attempt.kind == NextKind.FLASH -> base
            !attempt.correct -> base.copy(mistakeActive = true, streak = 0)
            !base.mistakeActive -> base
            keepMistakesPermanently -> base.copy(streak = (base.streak + 1).coerceAtMost(2))
            base.streak == 0 -> base.copy(streak = 1)
            else -> base.copy(mistakeActive = false, streak = 0)
        }
        if (attempt.mode != NextPracticeMode.TODAY && attempt.mode != NextPracticeMode.DUE) return state
        val scheduled = state.scheduledDay == attempt.day
        if (attempt.correct) {
            return if (scheduled) state else setLevel(state, next, attempt.day, attempt.timeMs)
        }
        return state.copy(
            level = if (scheduled) (state.level - 1).coerceAtLeast(0) else 0,
            dueDay = NextDays.addDays(attempt.day, 1), scheduledDay = attempt.day,
        )
    }
}

class NextPlanner(
    private val catalog: NextCatalog,
    private val random: Random = Random.Default,
    private val skipMastered: Boolean = false,
    private val cefrLevels: Set<NextCefrLevel> = emptySet(),
) {
    private val order = catalog.orderedSenses

    private fun matchesCefr(sense: NextSense, activeCefr: Set<NextCefrLevel>) =
        activeCefr.isEmpty() || NextCefrLevel.fromCode(catalog.wordsById[sense.wordId]?.cefrLevel) in activeCefr

    private fun eligible(states: Map<String, NextProgress>, activeCefr: Set<NextCefrLevel> = cefrLevels) =
        order.filter {
            (!skipMastered || states[it.id]?.level != NextScheduler.masteredLevel) && matchesCefr(it, activeCefr)
        }

    fun due(states: Map<String, NextProgress>, today: String) =
        due(states, today, eligible(states))

    private fun due(states: Map<String, NextProgress>, today: String, candidates: List<NextSense>) =
        candidates.filter {
            val prog = states[it.id]
            prog?.level != NextScheduler.masteredLevel && prog?.dueDay?.let { day -> day <= today } == true
        }.sortedBy { states[it.id]?.dueDay }

    fun newSenses(states: Map<String, NextProgress>) = newSenses(states, eligible(states))

    private fun newSenses(states: Map<String, NextProgress>, candidates: List<NextSense>) =
        candidates.filter {
            val prog = states[it.id]
            prog?.dueDay == null && prog?.level != NextScheduler.masteredLevel
        }

    fun nextDueDay(states: Map<String, NextProgress>) =
        eligible(states)
            .filter { states[it.id]?.level != NextScheduler.masteredLevel }
            .mapNotNull { states[it.id]?.dueDay }
            .minOrNull()

    fun mistakes(states: Map<String, NextProgress>) = order.filter { states[it.id]?.mistakeActive == true }

    fun practiceMistakes(states: Map<String, NextProgress>) =
        eligible(states, emptySet()).filter { states[it.id]?.mistakeActive == true }

    fun plan(
        mode: NextPracticeMode,
        states: Map<String, NextProgress>,
        today: String,
        onlySenseId: String? = null,
        limit: Int = 10,
        cefrLevels: Set<NextCefrLevel> = emptySet(),
    ): List<NextCard> {
        val activeCefr = cefrLevels.ifEmpty { this.cefrLevels }
        if (mode == NextPracticeMode.SPECIAL_PHRASE) {
            return catalog.definablePhrases
                .filter { (word, _) -> activeCefr.isEmpty() || NextCefrLevel.fromCode(word.cefrLevel) in activeCefr }
                .shuffled(random)
                .asSequence()
                .mapNotNull { (word, phrase) ->
                    val question = catalog.generatePhraseQuestion(word, phrase, random) ?: return@mapNotNull null
                    val sense = word.senses.firstOrNull() ?: return@mapNotNull null
                    NextCard(sense, word, NextKind.PHRASE, question, question.options.shuffled(random), UUID.randomUUID().toString())
                }
                .take(limit)
                .toList()
        }
        val pool = when (mode) {
            NextPracticeMode.TODAY -> eligible(states, activeCefr).let { due(states, today, it) + newSenses(states, it) }
            NextPracticeMode.DUE -> due(states, today, eligible(states, activeCefr))
            NextPracticeMode.SPECIAL_FLASH -> eligible(states, activeCefr).shuffled(random)
            NextPracticeMode.SPECIAL_MEANING, NextPracticeMode.SPECIAL_LISTEN_MEANING,
            NextPracticeMode.SPECIAL_LISTEN_WORD -> eligible(states, activeCefr)
                .filter { it.hasEnglishDefinition }.shuffled(random)
            NextPracticeMode.SPECIAL_CLOZE_CHOICE, NextPracticeMode.SPECIAL_CLOZE_SPELL -> eligible(states, activeCefr)
                .filter { it.hasEnglishDefinition && it.examples.isNotEmpty() }.shuffled(random)
            NextPracticeMode.MISTAKES -> if (onlySenseId == null) practiceMistakes(states)
                else mistakes(states).filter { it.id == onlySenseId }
            NextPracticeMode.SPECIAL_PHRASE -> emptyList()
        }
        var meanings = 0
        var flashes = 0
        return pool.asSequence().mapNotNull { sense ->
            val preferMeaning = when (mode) {
                NextPracticeMode.SPECIAL_FLASH -> false
                NextPracticeMode.SPECIAL_MEANING, NextPracticeMode.MISTAKES -> true
                else -> meanings <= flashes || (sense.isRare && states[sense.id]?.dueDay == null)
            }
            val question = when (mode) {
                NextPracticeMode.SPECIAL_LISTEN_MEANING ->
                    catalog.generateListenMeaningQuestion(sense, random) ?: return@mapNotNull null
                NextPracticeMode.SPECIAL_LISTEN_WORD ->
                    catalog.generateListenWordQuestion(sense, random) ?: return@mapNotNull null
                NextPracticeMode.SPECIAL_CLOZE_CHOICE ->
                    catalog.generateClozeChoiceQuestion(sense, random) ?: return@mapNotNull null
                NextPracticeMode.SPECIAL_CLOZE_SPELL ->
                    catalog.generateClozeSpellQuestion(sense, random) ?: return@mapNotNull null
                NextPracticeMode.SPECIAL_MEANING ->
                    catalog.generateMeaningQuestion(sense, random) ?: return@mapNotNull null
                else -> if (preferMeaning) catalog.generateMeaningQuestion(sense, random) else null
            }
            val kind = when {
                mode == NextPracticeMode.SPECIAL_LISTEN_MEANING -> NextKind.LISTEN_MEANING
                mode == NextPracticeMode.SPECIAL_LISTEN_WORD -> NextKind.LISTEN_WORD
                mode == NextPracticeMode.SPECIAL_CLOZE_CHOICE -> NextKind.CLOZE_CHOICE
                mode == NextPracticeMode.SPECIAL_CLOZE_SPELL -> NextKind.CLOZE_SPELL
                question == null -> NextKind.FLASH.also { flashes++ }
                else -> NextKind.MEANING.also { meanings++ }
            }
            NextCard(sense, catalog.wordsById.getValue(sense.wordId), kind, question,
                question?.options.orEmpty().shuffled(random), UUID.randomUUID().toString())
        }.take(limit).toList()
    }
}
