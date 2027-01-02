package com.worddrill.app.domain.next

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.PriorityQueue
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.random.Random

class NextCatalog(val bookId: NextBookId, val words: List<NextWord>) {
    val senses = words.flatMap { it.senses }
    val orderedSenses: List<NextSense> by lazy {
        words.flatMap { it.senses.withIndex() }.sortedBy { it.index }.map { it.value }
    }
    val sensesById = senses.associateBy { it.id }
    val wordsById = words.associateBy { it.id }

    init {
        require(words.isNotEmpty() && wordsById.size == words.size && words.none { it.id.isBlank() || it.word.isBlank() })
        require(senses.isNotEmpty() && sensesById.size == senses.size && senses.none { it.id.isBlank() })
    }

    private val byHeadword = words.associateBy { it.word.lowercase() }
    private val byForm = words.flatMap { w -> w.forms.map { it.lowercase() to w } }
        .groupBy({ it.first }, { it.second }).mapValues { it.value.distinctBy { w -> w.id }.singleOrNull() }
    private val meanings = senses.filter { it.hasEnglishDefinition }.map {
        Meaning(it, NextCefrLevel.fromCode(wordsById[it.wordId]?.cefrLevel))
    }
    private val byId = meanings.associateBy { it.sense.id }
    private val byDefinition = meanings.groupBy { it.definition }

    private fun lookupExact(key: String): NextWord? = byHeadword[key] ?: byForm[key]

    fun findWord(token: String): NextWord? {
        val raw = token.trim().lowercase()
        if (raw.isEmpty()) return null
        lookupExact(raw)?.let { return it }

        // Strip trailing possessive markers ('s / ’s / s').
        val base = when {
            raw.endsWith("'s") || raw.endsWith("’s") -> raw.dropLast(2)
            raw.endsWith("s'") || raw.endsWith("s’") -> raw.dropLast(1)
            else -> raw
        }
        if (base.isEmpty()) return null
        if (base != raw) lookupExact(base)?.let { return it }

        for (candidate in lookupCandidates(base)) {
            lookupExact(candidate)?.let { return it }
        }
        return null
    }

    private class PhraseEntry(
        val word: NextWord,
        val phrase: NextPhrase,
        val def: String,
        val defLower: String,
        val chinese: String,
        val tokens: Set<String>,
    )
    private class PhraseCandidate(val entry: PhraseEntry, val weight: Double)

    private val phraseEntries: List<PhraseEntry> by lazy {
        words.flatMap { w ->
            if (w.senses.isEmpty()) emptyList()
            else w.phrases.mapNotNull { p ->
                val def = p.definitionEn.trim()
                if (def.isEmpty()) null
                else {
                    val defLower = def.lowercase()
                    PhraseEntry(
                        word = w,
                        phrase = p,
                        def = def,
                        defLower = defLower,
                        chinese = nonChinese.replace(p.definitionZh, ""),
                        tokens = english.findAll(defLower).map { it.value }.filterNot { it in stop }.toSet(),
                    )
                }
            }
        }
    }
    val definablePhrases: List<Pair<NextWord, NextPhrase>> by lazy {
        phraseEntries.map { it.word to it.phrase }
    }
    private val phraseById by lazy { phraseEntries.associateBy { it.phrase.id } }
    private val phraseByDef by lazy { phraseEntries.groupBy { it.defLower } }

    fun choicePhrase(question: NextQuestion, choice: String): Pair<NextWord, NextPhrase>? {
        if (!question.id.startsWith("phrase:")) return null
        val entry = if (choice == question.correct) {
            phraseById[question.id.removePrefix("phrase:")]
        } else {
            phraseByDef[choice.trim().lowercase()]?.singleOrNull()
        }
        return entry?.let { it.word to it.phrase }
    }

    fun choiceSense(question: NextQuestion, choice: String): NextSense? {
        if (question.id.startsWith("phrase:")) {
            return choicePhrase(question, choice)?.first?.senses?.firstOrNull()
        }
        if (question.id.startsWith("listen_word:")) {
            return if (choice == question.correct) sensesById[question.senseId]
            else byHeadword[choice.lowercase()]?.senses?.firstOrNull()
        }
        if (question.id.startsWith("cloze_choice:")) {
            if (choice.equals(question.correct, ignoreCase = true)) return sensesById[question.senseId]
            val answerPos = sensesById[question.senseId]?.partOfSpeech.orEmpty()
            val word = findWord(choice) ?: return null
            return word.senses.firstOrNull {
                answerPos.isNotBlank() && it.partOfSpeech.equals(answerPos, ignoreCase = true)
            } ?: word.senses.firstOrNull()
        }
        return if (choice == question.correct) sensesById[question.senseId]
        else byDefinition[choice.lowercase()]?.singleOrNull()?.sense
    }

    fun choiceTranslation(question: NextQuestion, choice: String): String? {
        if (question.id.startsWith("phrase:")) {
            return choicePhrase(question, choice)?.second?.definitionZh?.takeIf { it.isNotBlank() }
        }
        val sense = choiceSense(question, choice) ?: return null
        return if (question.id.startsWith("listen_word:") || question.id.startsWith("cloze_choice:")) sense.definitionZh
        else sense.definitionZh.takeIf { it.isNotBlank() }
    }

    fun search(query: String): List<NextWord> {
        val q = query.trim()
        if (q.isEmpty()) return words
        return words.filter { word ->
            word.word.contains(q, true) || word.forms.any { it.contains(q, true) }
        }
    }

    private fun definitionOptions(sense: NextSense, random: Random, allowSameHead: Boolean): List<String>? {
        if (!sense.hasEnglishDefinition) return null
        val answer = byId[sense.id] ?: return null
        val wrong = distractors(answer, ChoiceStyle.DEFINITION_CHOICE, random, allowSameHead)
        if (wrong.size != 3) return null
        return (wrong.map { requireNotNull(it.sense.definitionEn) } + requireNotNull(sense.definitionEn)).shuffled(random)
    }

    fun generateListenMeaningQuestion(sense: NextSense, random: Random = Random.Default): NextQuestion? {
        val word = wordsById[sense.wordId] ?: return null
        val options = definitionOptions(sense, random, allowSameHead = false) ?: return null
        val correct = requireNotNull(sense.definitionEn)
        return NextQuestion(
            "listen_meaning:" + sense.id, sense.id, word.word, word.word,
            options, options.indexOf(correct), sense.definitionZh, sense.primaryExample?.zh ?: sense.definitionZh,
        )
    }

    fun generateListenWordQuestion(sense: NextSense, random: Random = Random.Default): NextQuestion? {
        if (!sense.hasEnglishDefinition) return null
        val answer = byId[sense.id] ?: return null
        val word = wordsById[sense.wordId] ?: return null
        val wrong = distractors(answer, ChoiceStyle.WORD_CHOICE, random, allowSameHead = false)
            .map { wordsById[it.sense.wordId]?.word ?: return null }
        val options = (wrong + word.word).shuffled(random)
        if (options.distinctBy { it.lowercase() }.size != 4) return null
        return NextQuestion(
            "listen_word:" + sense.id, sense.id, requireNotNull(sense.definitionEn), word.word,
            options, options.indexOf(word.word), sense.definitionZh, sense.definitionZh,
        )
    }

    private fun findExampleMatch(word: NextWord, sense: NextSense): Pair<NextExample, MatchResult>? {
        val variants = (word.forms + word.word).sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        val pattern = Regex("(?<![\\p{L}\\p{N}_])(?:$variants)(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE)
        return sense.examples.firstNotNullOfOrNull { example ->
            pattern.find(example.en)?.let { example to it }
        }
    }

    fun generateMeaningQuestion(sense: NextSense, random: Random = Random.Default): NextQuestion? {
        val word = wordsById[sense.wordId] ?: return null
        if (!sense.hasEnglishDefinition) return null
        val match = findExampleMatch(word, sense)
        val options = definitionOptions(sense, random, allowSameHead = match != null) ?: return null
        val correct = requireNotNull(sense.definitionEn)
        return NextQuestion(
            "meaning:" + sense.id, sense.id, match?.first?.en ?: word.word, match?.second?.value ?: word.word,
            options, options.indexOf(correct), sense.definitionZh, match?.first?.zh ?: sense.definitionZh,
        )
    }

    fun generateClozeChoiceQuestion(sense: NextSense, random: Random = Random.Default): NextQuestion? {
        if (!sense.hasEnglishDefinition) return null
        val answer = byId[sense.id] ?: return null
        val word = wordsById[sense.wordId] ?: return null
        val (example, match) = findExampleMatch(word, sense) ?: return null
        val surface = match.value
        val targetShape = formShape(word.word, surface)
        val sentenceStart = isSentenceStart(example.en, match.range.first)
        val wrong = distractors(answer, ChoiceStyle.CLOZE_CHOICE, random, allowSameHead = false, targetShape = targetShape)
            .map { cand ->
                val candWord = wordsById[cand.sense.wordId] ?: return null
                matchCasing(clozeSurfaceForm(candWord, targetShape, sense.partOfSpeech), sentenceStart)
            }
        if (wrong.size != 3) return null
        val correct = matchCasing(surface, sentenceStart)
        val options = (wrong + correct).shuffled(random)
        if (options.distinctBy { it.lowercase() }.size != 4) return null
        return NextQuestion(
            "cloze_choice:" + sense.id, sense.id, example.en, surface,
            options, options.indexOf(correct), sense.definitionZh, example.zh,
        )
    }

    fun generateClozeSpellQuestion(sense: NextSense, random: Random = Random.Default): NextQuestion? {
        val word = wordsById[sense.wordId] ?: return null
        val (example, match) = findExampleMatch(word, sense) ?: return null
        val surface = match.value
        return NextQuestion(
            "cloze_spell:" + sense.id, sense.id, example.en, surface,
            listOf(surface), 0, sense.definitionZh, example.zh,
        )
    }

    fun generatePhraseQuestion(
        word: NextWord,
        phrase: NextPhrase,
        random: Random = Random.Default,
    ): NextQuestion? {
        val firstSense = word.senses.firstOrNull() ?: return null
        val answer = phraseById[phrase.id] ?: run {
            val def = phrase.definitionEn.trim()
            if (def.isEmpty()) return null
            val defLower = def.lowercase()
            PhraseEntry(
                word = word,
                phrase = phrase,
                def = def,
                defLower = defLower,
                chinese = nonChinese.replace(phrase.definitionZh, ""),
                tokens = english.findAll(defLower).map { it.value }.filterNot { it in stop }.toSet(),
            )
        }
        val correctDef = answer.def
        val correctLower = answer.defLower
        val correctZh = answer.chinese
        val correctTokens = answer.tokens
        val cefr = word.cefrLevel
        val topK = 12
        val top = PriorityQueue<PhraseCandidate>(topK, compareBy { it.weight })
        var eligibleCount = 0
        for (other in phraseEntries) {
            if (other.word.id == word.id || other.phrase.id == phrase.id || other.defLower == correctLower) continue
            val otherZh = other.chinese
            if (correctZh.isNotEmpty() && otherZh.isNotEmpty() && (correctZh.contains(otherZh) || otherZh.contains(correctZh))) continue
            eligibleCount++
            val lenRatio = minOf(correctDef.length, other.def.length).toDouble() /
                maxOf(correctDef.length, other.def.length).coerceAtLeast(1)
            val common = correctTokens.count { it in other.tokens }
            val overlap = common.toDouble() / (correctTokens.size + other.tokens.size - common).coerceAtLeast(1)
            val semantic = (1.0 - abs(overlap - 0.25) / 0.25).coerceAtLeast(0.0)
            val sameCefr = if (cefr.isNotBlank() && other.word.cefrLevel == cefr) 1.0 else 0.0
            val score = 2.5 * lenRatio + 1.5 * semantic + sameCefr
            val weight = (score + 0.5) * (score + 0.5)
            if (top.size < topK || weight > top.element().weight) {
                if (top.size == topK) top.remove()
                top.add(PhraseCandidate(other, weight))
            }
        }
        if (eligibleCount < 3) return null
        fun phraseConflicts(a: PhraseEntry, b: PhraseEntry): Boolean {
            if (a.defLower == b.defLower) return true
            if (a.chinese.isNotEmpty() && b.chinese.isNotEmpty() &&
                (a.chinese.contains(b.chinese) || b.chinese.contains(a.chinese))
            ) return true
            val common = a.tokens.count { it in b.tokens }
            val overlap = common.toDouble() / (a.tokens.size + b.tokens.size - common).coerceAtLeast(1)
            return overlap >= 0.6
        }
        val pool = top.toMutableList()
        val chosenEntries = mutableListOf<PhraseEntry>()
        val chosen = mutableListOf<String>()
        val chosenLower = mutableSetOf(correctLower)
        while (chosen.size < 3 && pool.isNotEmpty()) {
            var draw = random.nextDouble(pool.sumOf { it.weight })
            val pick = pool.firstOrNull {
                draw -= it.weight
                draw < 0.0
            } ?: pool.last()
            pool.remove(pick)
            if (chosenLower.contains(pick.entry.defLower)) continue
            if (chosenEntries.any { phraseConflicts(it, pick.entry) }) continue
            chosenLower.add(pick.entry.defLower)
            chosenEntries.add(pick.entry)
            chosen.add(pick.entry.def)
        }
        if (chosen.size < 3) {
            val shuffled = phraseEntries.shuffled(random)
            for (other in shuffled) {
                if (other.word.id == word.id || other.phrase.id == phrase.id) continue
                if (phraseConflicts(answer, other)) continue
                if (chosenEntries.any { phraseConflicts(it, other) }) continue
                if (chosenLower.add(other.defLower)) {
                    chosenEntries.add(other)
                    chosen.add(other.def)
                }
                if (chosen.size == 3) break
            }
        }
        if (chosen.size < 3) {
            // Relax inter-distractor similarity check only if strict pool cannot supply 3 options.
            for (other in phraseEntries.shuffled(random)) {
                if (other.word.id == word.id || other.phrase.id == phrase.id) continue
                if (correctZh.isNotEmpty() && other.chinese.isNotEmpty() &&
                    (correctZh.contains(other.chinese) || other.chinese.contains(correctZh))
                ) continue
                if (chosenLower.add(other.defLower)) chosen.add(other.def)
                if (chosen.size == 3) break
            }
        }
        if (chosen.size != 3) return null
        val options = (chosen + correctDef).shuffled(random)
        return NextQuestion(
            id = "phrase:" + phrase.id,
            senseId = firstSense.id,
            prompt = phrase.exampleEn.ifBlank { phrase.en },
            target = phrase.en,
            options = options,
            answerIndex = options.indexOf(correctDef),
            explanation = phrase.definitionZh,
            promptTranslation = phrase.exampleZh.ifBlank { phrase.definitionZh },
        )
    }

    private class Meaning(val sense: NextSense, val level: NextCefrLevel?) {
        val head = sense.word.lowercase()
        val definition = requireNotNull(sense.definitionEn).lowercase()
        val tokens = english.findAll(definition).map { it.value }.filterNot { it in stop }.toSet()
        val clozeTokens = english.findAll(definition).map { it.value }.filterNot { it in clozeStop }.toSet()
        val chinese = nonChinese.replace(sense.definitionZh, "")

        fun overlap(other: Meaning): Double {
            val common = tokens.count { it in other.tokens }
            return common.toDouble() / (tokens.size + other.tokens.size - common).coerceAtLeast(1)
        }

        fun clozeOverlap(other: Meaning): Double {
            if (clozeTokens.isEmpty() || other.clozeTokens.isEmpty()) return 0.0
            val common = clozeTokens.count { it in other.clozeTokens }
            return common.toDouble() / (clozeTokens.size + other.clozeTokens.size - common).coerceAtLeast(1)
        }

        fun conflicts(other: Meaning, allowedHead: String?, similarity: Double = overlap(other)): Boolean {
            val headConflict = if (head == other.head) head != allowedHead else sameFamily(head, other.head)
            return headConflict || sense.id == other.sense.id || definition == other.definition ||
                similarity >= 0.6 || (chinese.isNotEmpty() && other.chinese.isNotEmpty() &&
                (chinese.contains(other.chinese) || other.chinese.contains(chinese)))
        }
    }

    private enum class ChoiceStyle { DEFINITION_CHOICE, WORD_CHOICE, CLOZE_CHOICE }
    private enum class FormShape { BASE, ING, ED, ES_S, IER, IEST, OTHER }
    private class Candidate(val item: Meaning, val weight: Double)

    private fun formShape(lemma: String, surface: String): FormShape {
        val base = lemma.trim().lowercase()
        val form = surface.trim().lowercase()
        if (form == base) return FormShape.BASE
        return when {
            form.endsWith("ing") && !base.endsWith("ing") -> FormShape.ING
            form.endsWith("ed") && !base.endsWith("ed") -> FormShape.ED
            form.endsWith("est") && !base.endsWith("est") -> FormShape.IEST
            form.endsWith("er") && !base.endsWith("er") -> FormShape.IER
            form.endsWith("s") && !base.endsWith("s") -> FormShape.ES_S
            else -> FormShape.OTHER
        }
    }

    private fun clozeHasMatchingForm(word: NextWord, targetShape: FormShape, pos: String): Boolean {
        if (targetShape == FormShape.BASE) return true
        val singleForms = word.forms.filter { !it.contains(' ') }
        if (targetShape == FormShape.OTHER) {
            return when {
                pos.startsWith("v", ignoreCase = true) ->
                    singleForms.any { val s = formShape(word.word, it); s == FormShape.ED || s == FormShape.OTHER }
                else -> singleForms.any { formShape(word.word, it) == FormShape.OTHER }
            }
        }
        return singleForms.any { formShape(word.word, it) == targetShape }
    }

    private fun clozeSurfaceForm(word: NextWord, targetShape: FormShape, pos: String): String {
        if (targetShape == FormShape.BASE) return word.word
        val singleForms = word.forms.filter { !it.contains(' ') }
        if (targetShape == FormShape.OTHER) {
            val picked = if (pos.startsWith("v", ignoreCase = true)) {
                singleForms.firstOrNull { formShape(word.word, it) == FormShape.OTHER }
                    ?: singleForms.firstOrNull { formShape(word.word, it) == FormShape.ED }
            } else {
                singleForms.firstOrNull { formShape(word.word, it) == FormShape.OTHER }
            }
            return picked ?: word.word
        }
        return singleForms.firstOrNull { formShape(word.word, it) == targetShape } ?: word.word
    }

    private fun isSentenceStart(sentence: String, startIndex: Int): Boolean {
        val before = sentence.substring(0, startIndex).trimEnd()
        if (before.isEmpty()) return true
        val stripped = before.trimEnd('"', '“', '‘', '\'', '(', '[')
        return stripped.isEmpty() || stripped.last() in charArrayOf('.', '!', '?')
    }

    private fun matchCasing(text: String, sentenceStart: Boolean): String {
        if (text.isEmpty()) return text
        if (text.equals("i", ignoreCase = true)) return "I"
        val lower = text.lowercase()
        return if (sentenceStart) lower.replaceFirstChar { it.uppercase() } else lower
    }

    private fun distractorWeight(
        answer: Meaning,
        item: Meaning,
        style: ChoiceStyle,
        overlap: Double,
        spelling: Double,
        targetShape: FormShape = FormShape.BASE,
    ): Double {
        val pos = answer.sense.partOfSpeech
        val samePos = pos.isNotBlank() && pos.equals(item.sense.partOfSpeech, ignoreCase = true)
        val proximity = if (answer.level != null && item.level != null) {
            1.0 / (1 + abs(answer.level.ordinal - item.level.ordinal))
        } else 0.0
        // Prefer moderate token overlap, tapering off before the conflict threshold.
        val semantic = (1.0 - abs(overlap - 0.3) / 0.3).coerceAtLeast(0.0)
        val score = when (style) {
            ChoiceStyle.DEFINITION_CHOICE -> {
                val a = answer.definition.length
                val b = item.definition.length
                val lengthRatio = minOf(a, b).toDouble() / maxOf(a, b)
                val sameHeadBonus = if (answer.head == item.head) 12.0 else 0.0
                sameHeadBonus + (if (samePos) 5.0 else 0.0) + 2 * semantic + 2 * lengthRatio + proximity + 0.4 * spelling
            }
            ChoiceStyle.WORD_CHOICE ->
                (if (samePos) 3.0 else 0.0) + 5 * spelling + proximity + 0.5 * semantic
            ChoiceStyle.CLOZE_CHOICE -> {
                val candWord = wordsById[item.sense.wordId]
                val ansWord = wordsById[answer.sense.wordId]
                val formBonus = when {
                    targetShape == FormShape.BASE || candWord == null -> 0.0
                    targetShape == FormShape.OTHER ->
                        if (clozeHasMatchingForm(candWord, targetShape, pos)) 3.0 else 0.0
                    else ->
                        if (clozeHasMatchingForm(candWord, targetShape, pos)) 6.0 else 0.0
                }
                val clozeOverlap = answer.clozeOverlap(item)
                val clozeSemantic = (1.0 - abs(clozeOverlap - 0.35) / 0.35).coerceAtLeast(0.0)
                val commonPrefix = answer.head.commonPrefixWith(item.head).length
                val prefixBonus = when {
                    commonPrefix >= 3 -> 3.5
                    commonPrefix == 2 -> 2.0
                    else -> 0.0
                }
                val maxLen = maxOf(answer.head.length, item.head.length).coerceAtLeast(1)
                val lengthClose = (1.0 - abs(answer.head.length - item.head.length).toDouble() / maxLen).coerceAtLeast(0.0)
                val freqProximity = if (ansWord != null && candWord != null && ansWord.frequencyBand > 0 && candWord.frequencyBand > 0) {
                    1.0 / (1 + abs(ansWord.frequencyBand - candWord.frequencyBand))
                } else 0.0
                val clozeScore = formBonus +
                    (if (samePos) 6.0 else 0.0) +
                    5.5 * spelling +
                    prefixBonus +
                    4.0 * clozeSemantic +
                    1.5 * lengthClose +
                    2.0 * proximity +
                    freqProximity
                // Cube the score so truly confusing lookalikes & semantic neighbors dominate.
                val s = clozeScore + 0.5
                return s * s * s
            }
        }
        // Sharpen the preference while keeping every candidate selectable.
        return (score + 0.5) * (score + 0.5)
    }

    private fun distractors(
        answer: Meaning,
        style: ChoiceStyle,
        random: Random,
        allowSameHead: Boolean,
        targetShape: FormShape = FormShape.BASE,
    ): List<Meaning> {
        val eligible = ArrayList<Meaning>()
        val topK = if (style == ChoiceStyle.CLOZE_CHOICE) 8 else 12
        val top = PriorityQueue<Candidate>(topK, compareBy { it.weight })
        val head = answer.head
        val allowedHead = if (allowSameHead) head else null
        val rows = Array(3) { IntArray(head.length + 1) }
        var lastHead = ""
        var spelling = 0.0
        for (item in meanings) {
            val overlap = answer.overlap(item)
            if (answer.conflicts(item, allowedHead, overlap)) continue
            eligible.add(item)
            // Senses of a word are contiguous. Reuse the distance matrix across candidates.
            if (lastHead != item.head) {
                lastHead = item.head
                spelling = if (abs(head.length - lastHead.length) > 4) 0.0 else spellingScore(head, lastHead, rows)
            }
            val weight = distractorWeight(answer, item, style, overlap, spelling, targetShape)
            if (top.size < topK || weight > top.element().weight) {
                if (top.size == topK) top.remove()
                top.add(Candidate(item, weight))
            }
        }
        val chosen = mutableListOf<Meaning>()
        fun available(item: Meaning) = chosen.none { it.conflicts(item, allowedHead) }
        val pool = if (style == ChoiceStyle.CLOZE_CHOICE) {
            val pos = answer.sense.partOfSpeech
            val requiresShape = targetShape != FormShape.BASE && targetShape != FormShape.OTHER
            val shapeMatches = if (requiresShape) {
                top.filter { cand ->
                    val cw = wordsById[cand.item.sense.wordId] ?: return@filter false
                    clozeHasMatchingForm(cw, targetShape, pos)
                }
            } else {
                top.toList()
            }
            val posAndShapeMatches = if (pos.isNotBlank()) {
                shapeMatches.filter { it.item.sense.partOfSpeech.equals(pos, ignoreCase = true) }
            } else {
                emptyList()
            }
            when {
                posAndShapeMatches.distinctBy { it.item.sense.wordId }.size >= 3 -> posAndShapeMatches.toMutableList()
                shapeMatches.distinctBy { it.item.sense.wordId }.size >= 3 -> shapeMatches.toMutableList()
                pos.isNotBlank() && top.filter { it.item.sense.partOfSpeech.equals(pos, ignoreCase = true) }
                    .distinctBy { it.item.sense.wordId }.size >= 3 ->
                    top.filter { it.item.sense.partOfSpeech.equals(pos, ignoreCase = true) }.toMutableList()
                else -> top.toMutableList()
            }
        } else {
            top.toMutableList()
        }
        while (chosen.size < 3 && pool.isNotEmpty()) {
            var draw = random.nextDouble(pool.sumOf { it.weight })
            val pick = pool.firstOrNull {
                draw -= it.weight
                draw < 0.0
            } ?: pool.last()
            chosen.add(pick.item)
            pool.removeAll { !available(it.item) }
        }
        if (chosen.size < 3) {
            eligible.shuffle(random)
            for (item in eligible) {
                if (available(item)) chosen.add(item)
                if (chosen.size == 3) break
            }
        }
        return chosen
    }

    companion object {
        private val english = Regex("[a-z]+")
        private val nonChinese = Regex("[^\u3400-\u9fff]")
        private val stop = "a an the to of in on for with into as or and is be someone something".split(' ').toSet()
        private val clozeStop = stop + (
            "person thing people things make made use used using way ways do does did done " +
                "being having have has had can will would could should may might must that this these those " +
                "which who whom whose what when where why how from by at it its they them their you your " +
                "he him his she her we us our not no very more most less also just only even"
            ).split(' ').toSet()
        private val suffixes = setOf("able", "ible", "ment", "ness", "tion", "sion", "ally", "less")

        private val tokenAliases = mapOf(
            "an" to "a",
            "cannot" to "can",
            "were" to "be",
            "us" to "we",
            "towards" to "toward",
            "toothed" to "tooth",
            "flavor" to "flavour",
            "flavour" to "flavor",
            "judgment" to "judgement",
            "judgement" to "judgment",
            "theater" to "theatre",
            "theatre" to "theater",
            "centimeter" to "centimetre",
            "centimeters" to "centimetres",
            "centimetre" to "centimeter",
            "centimetres" to "centimeters",
            "disc" to "disk",
            "disk" to "disc",
            "math" to "maths",
            "maths" to "math",
            "color" to "colour",
            "colour" to "color",
            "honor" to "honour",
            "honour" to "honor",
            "favor" to "favour",
            "favour" to "favor",
            "labor" to "labour",
            "labour" to "labor",
            "humor" to "humour",
            "humour" to "humor",
            "neighbor" to "neighbour",
            "neighbour" to "neighbor",
            "center" to "centre",
            "centre" to "center",
            "meter" to "metre",
            "metre" to "meter",
            "liter" to "litre",
            "litre" to "liter",
            "gray" to "grey",
            "grey" to "gray",
            "defense" to "defence",
            "defence" to "defense",
            "offense" to "offence",
            "offence" to "offense",
            "license" to "licence",
            "licence" to "license",
            "practice" to "practise",
            "practise" to "practice",
            "catalog" to "catalogue",
            "catalogue" to "catalog",
            "dialog" to "dialogue",
            "dialogue" to "dialog",
            "program" to "programme",
            "programme" to "program",
            "traveler" to "traveller",
            "traveller" to "traveler",
            "traveling" to "travelling",
            "travelling" to "traveling",
            "traveled" to "travelled",
            "travelled" to "traveled",
            "organize" to "organise",
            "organise" to "organize",
            "realize" to "realise",
            "realise" to "realize",
            "recognize" to "recognise",
            "recognise" to "recognize",
            "analyze" to "analyse",
            "analyse" to "analyze",
        )

        private fun spellingVariants(token: String): List<String> = buildList {
            tokenAliases[token]?.let(this::add)
            if (token.length >= 5) {
                if (token.endsWith("ize")) add(token.dropLast(3) + "ise")
                if (token.endsWith("ise")) add(token.dropLast(3) + "ize")
                if (token.endsWith("ized")) add(token.dropLast(4) + "ised")
                if (token.endsWith("ised")) add(token.dropLast(4) + "ized")
                if (token.endsWith("izing")) add(token.dropLast(5) + "ising")
                if (token.endsWith("ising")) add(token.dropLast(5) + "izing")
                if (token.endsWith("izes")) add(token.dropLast(4) + "ises")
                if (token.endsWith("ises")) add(token.dropLast(4) + "izes")
                if (token.endsWith("yze")) add(token.dropLast(3) + "yse")
                if (token.endsWith("yse")) add(token.dropLast(3) + "yze")
                if (token.endsWith("our")) add(token.dropLast(3) + "or")
                if (token.endsWith("ours")) add(token.dropLast(4) + "ors")
                if (token.endsWith("or")) add(token.dropLast(2) + "our")
                if (token.endsWith("ors")) add(token.dropLast(3) + "ours")
                if (token.endsWith("er")) add(token.dropLast(2) + "re")
                if (token.endsWith("ers")) add(token.dropLast(3) + "res")
                if (token.endsWith("re")) add(token.dropLast(2) + "er")
                if (token.endsWith("res")) add(token.dropLast(3) + "ers")
            }
        }

        private fun lookupCandidates(token: String): List<String> {
            val out = LinkedHashSet<String>()
            spellingVariants(token).forEach(out::add)

            val len = token.length
            if (len >= 4 && token.endsWith("ly")) {
                if (len > 6 && token.endsWith("ically")) out.add(token.dropLast(4))
                if (len > 4 && token.endsWith("ily")) out.add(token.dropLast(3) + "y")
                if (len > 4 && token.endsWith("bly")) out.add(token.dropLast(1) + "e")
                if (len > 4 && token.endsWith("lly")) out.add(token.dropLast(2))
                out.add(token.dropLast(2))
                out.add(token.dropLast(2) + "e")
                out.add(token.dropLast(1) + "e")
                for (stem in out.toList()) {
                    spellingVariants(stem).forEach(out::add)
                }
            }

            if (len > 3) {
                if (token.endsWith("ies") && len > 4) out.add(token.dropLast(3) + "y")
                if (token.endsWith("es") && len > 3) {
                    out.add(token.dropLast(2))
                    out.add(token.dropLast(1))
                }
                if (token.endsWith("s") && !token.endsWith("ss")) out.add(token.dropLast(1))
                if (token.endsWith("ied") && len > 4) out.add(token.dropLast(3) + "y")
                if (token.endsWith("ed") && len > 4) {
                    out.add(token.dropLast(2))
                    out.add(token.dropLast(1))
                    if (len > 5 && token[len - 3] == token[len - 4]) out.add(token.dropLast(3))
                }
                if (token.endsWith("ing") && len > 5) {
                    out.add(token.dropLast(3))
                    out.add(token.dropLast(3) + "e")
                    if (len > 6 && token[len - 4] == token[len - 5]) out.add(token.dropLast(4))
                }
                if (token.endsWith("er") && len > 4) {
                    out.add(token.dropLast(2))
                    out.add(token.dropLast(1))
                }
                if (token.endsWith("est") && len > 5) {
                    out.add(token.dropLast(3))
                    out.add(token.dropLast(2))
                }
            }

            // Apply US/UK spelling variants to inflection-stripped stems (e.g. centimeters -> centimeter -> centimetre).
            for (stem in out.toList()) {
                spellingVariants(stem).forEach(out::add)
            }
            return out.toList()
        }

        private fun sameFamily(a: String, b: String): Boolean {
            val short = if (a.length <= b.length) a else b
            val long = if (a.length <= b.length) b else a
            return short.length >= 4 && long.startsWith(short) &&
                (long.length - short.length <= 3 || long.substring(short.length) in suffixes)
        }

        private fun spellingScore(a: String, b: String, rows: Array<IntArray>): Double {
            var older = rows[0]
            var prev = rows[1]
            var row = rows[2]
            for (j in prev.indices) prev[j] = j
            for (i in 1..b.length) {
                row[0] = i
                for (j in 1..a.length) {
                    val cost = if (b[i - 1] == a[j - 1]) 0 else 1
                    row[j] = minOf(prev[j] + 1, row[j - 1] + 1, prev[j - 1] + cost)
                    if (i > 1 && j > 1 && b[i - 1] == a[j - 2] && b[i - 2] == a[j - 1]) {
                        row[j] = minOf(row[j], older[j - 2] + 1)
                    }
                }
                val reuse = older
                older = prev
                prev = row
                row = reuse
            }
            val width = maxOf(a.length, b.length).toDouble()
            return 0.55 * (1 - prev[a.length] / width) + 0.05 * a.commonPrefixWith(b).length.coerceAtMost(4) +
                0.1 * a.commonSuffixWith(b).length.coerceAtMost(3) / 3 +
                0.15 * (1 - abs(a.length - b.length) / width)
        }

        fun readGzip(bookId: NextBookId, input: InputStream): NextCatalog =
            GZIPInputStream(input).bufferedReader(Charsets.UTF_8).use { parseJson(bookId, it.readText()) }

        fun parseJson(bookId: NextBookId, json: String) = NextCatalog(bookId, JSONArray(json).objects { obj ->
            val id = obj.text("word_id")
            val head = obj.text("word")
            val phones = obj.optJSONObject("phonetics")
            val tags = obj.optJSONObject("tags")
            val forms = obj.optJSONObject("forms")
            val variants = listOf("plural", "third_person", "past", "past_participle",
                "present_participle", "comparative", "superlative")
                .flatMap { forms.text(it).split('/') }.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            val senses = obj.optJSONArray("senses").objects { s ->
                NextSense(
                    s.text("sense_id"), id, head, s.text("part_of_speech"), s.text("sense_type"),
                    s.optNullableString("definition_en"), s.text("definition_zh"),
                    s.optBoolean("not_definable_in_en", false), s.text("usage_note"),
                    s.optJSONArray("examples").objects { e ->
                        NextExample(e.text("example_id"), e.text("example_en"), e.text("example_zh"))
                    },
                )
            }
            val phrases = obj.optJSONArray("phrases").objects { p ->
                NextPhrase(p.text("phrase_id"), p.text("phrase_en"), p.text("definition_en"),
                    p.text("definition_zh"), p.text("example_en"), p.text("example_zh"))
            }
            NextWord(id, obj.text("lemma_id"), head, phones.text("us"), phones.text("uk"),
                senses, phrases, variants, tags.text("cefr_level"), tags?.optInt("frequency_band", 0) ?: 0)
        })

        private fun JSONObject.optNullableString(key: String): String? =
            if (isNull(key)) null else optString(key).trim()

        private fun JSONObject?.text(key: String) = this?.optNullableString(key).orEmpty()

        private fun <T> JSONArray?.objects(read: (JSONObject) -> T): List<T> {
            if (this == null) return emptyList()
            return List(length()) { read(getJSONObject(it)) }
        }
    }
}
