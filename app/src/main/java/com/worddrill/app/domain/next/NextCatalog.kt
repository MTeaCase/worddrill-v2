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

    fun findWord(token: String): NextWord? = token.trim().lowercase().let { byHeadword[it] ?: byForm[it] }

    fun choiceTranslation(question: NextQuestion, choice: String): String? {
        if (question.id.startsWith("listen_word:")) {
            return if (choice == question.correct) sensesById[question.senseId]?.definitionZh
            else byHeadword[choice.lowercase()]?.senses?.firstOrNull()?.definitionZh
        }
        return (if (choice == question.correct) sensesById[question.senseId]
        else byDefinition[choice.lowercase()]?.singleOrNull()?.sense)?.definitionZh?.takeIf { it.isNotBlank() }
    }

    fun search(query: String): List<NextWord> {
        val q = query.trim()
        if (q.isEmpty()) return words
        return words.filter { word ->
            word.word.contains(q, true) || word.forms.any { it.contains(q, true) } ||
                word.senses.any { it.definitionZh.contains(q) || it.definitionEn.orEmpty().contains(q, true) } ||
                word.phrases.any { it.en.contains(q, true) || it.definitionZh.contains(q) }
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

    fun generateMeaningQuestion(sense: NextSense, random: Random = Random.Default): NextQuestion? {
        val word = wordsById[sense.wordId] ?: return null
        if (!sense.hasEnglishDefinition) return null
        val variants = (word.forms + word.word).sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        val pattern = Regex("(?<![\\p{L}\\p{N}_])(?:$variants)(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE)
        val match = sense.examples.firstNotNullOfOrNull { example ->
            pattern.find(example.en)?.let { example to it.value }
        }
        val options = definitionOptions(sense, random, allowSameHead = match != null) ?: return null
        val correct = requireNotNull(sense.definitionEn)
        return NextQuestion(
            "meaning:" + sense.id, sense.id, match?.first?.en ?: word.word, match?.second ?: word.word,
            options, options.indexOf(correct), sense.definitionZh, match?.first?.zh ?: sense.definitionZh,
        )
    }

    private class Meaning(val sense: NextSense, val level: NextCefrLevel?) {
        val head = sense.word.lowercase()
        val definition = requireNotNull(sense.definitionEn).lowercase()
        val tokens = english.findAll(definition).map { it.value }.filterNot { it in stop }.toSet()
        val chinese = nonChinese.replace(sense.definitionZh, "")

        fun overlap(other: Meaning): Double {
            val common = tokens.count { it in other.tokens }
            return common.toDouble() / (tokens.size + other.tokens.size - common).coerceAtLeast(1)
        }

        fun conflicts(other: Meaning, allowedHead: String?, similarity: Double = overlap(other)): Boolean {
            val headConflict = if (head == other.head) head != allowedHead else sameFamily(head, other.head)
            return headConflict || sense.id == other.sense.id || definition == other.definition ||
                similarity >= 0.6 || (chinese.isNotEmpty() && other.chinese.isNotEmpty() &&
                (chinese.contains(other.chinese) || other.chinese.contains(chinese)))
        }
    }

    private enum class ChoiceStyle { DEFINITION_CHOICE, WORD_CHOICE }
    private class Candidate(val item: Meaning, val weight: Double)

    private fun distractorWeight(
        answer: Meaning, item: Meaning, style: ChoiceStyle, overlap: Double, spelling: Double,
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
        }
        // Sharpen the preference while keeping every candidate selectable.
        return (score + 0.5) * (score + 0.5)
    }

    private fun distractors(answer: Meaning, style: ChoiceStyle, random: Random, allowSameHead: Boolean): List<Meaning> {
        val eligible = ArrayList<Meaning>()
        val topK = 12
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
            val weight = distractorWeight(answer, item, style, overlap, spelling)
            if (top.size < topK || weight > top.element().weight) {
                if (top.size == topK) top.remove()
                top.add(Candidate(item, weight))
            }
        }
        val chosen = mutableListOf<Meaning>()
        fun available(item: Meaning) = chosen.none { it.conflicts(item, allowedHead) }
        val pool = top.toMutableList()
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
        private val suffixes = setOf("able", "ible", "ment", "ness", "tion", "sion", "ally", "less")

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
