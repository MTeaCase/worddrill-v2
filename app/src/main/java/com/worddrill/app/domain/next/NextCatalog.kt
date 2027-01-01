package com.worddrill.app.domain.next

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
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
    private val meanings = senses.filter { it.hasEnglishDefinition }.map { Meaning(it) }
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

    private fun definitionOptions(sense: NextSense, random: Random): List<String>? {
        if (!sense.hasEnglishDefinition) return null
        val answer = byId[sense.id] ?: return null
        val wrong = distractors(answer)
        if (wrong.size != 3) return null
        return (wrong.map { requireNotNull(it.sense.definitionEn) } + requireNotNull(sense.definitionEn)).shuffled(random)
    }

    fun generateListenMeaningQuestion(sense: NextSense, random: Random = Random.Default): NextQuestion? {
        val word = wordsById[sense.wordId] ?: return null
        val options = definitionOptions(sense, random) ?: return null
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
        val wrong = distractors(answer).map { wordsById[it.sense.wordId]?.word ?: return null }
        val options = (wrong + word.word).shuffled(random)
        if (options.distinctBy { it.lowercase() }.size != 4) return null
        return NextQuestion(
            "listen_word:" + sense.id, sense.id, requireNotNull(sense.definitionEn), word.word,
            options, options.indexOf(word.word), sense.definitionZh, sense.definitionZh,
        )
    }

    fun generateMeaningQuestion(sense: NextSense, random: Random = Random.Default): NextQuestion? {
        val word = wordsById[sense.wordId] ?: return null
        val options = definitionOptions(sense, random) ?: return null
        val correct = requireNotNull(sense.definitionEn)
        val variants = (word.forms + word.word).sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        val pattern = Regex("(?<![\\p{L}\\p{N}_])(?:$variants)(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE)
        val match = sense.examples.firstNotNullOfOrNull { example ->
            pattern.find(example.en)?.let { example to it.value }
        }
        return NextQuestion(
            "meaning:" + sense.id, sense.id, match?.first?.en ?: word.word, match?.second ?: word.word,
            options, options.indexOf(correct), sense.definitionZh, match?.first?.zh ?: sense.definitionZh,
        )
    }

    private class Meaning(val sense: NextSense) {
        val head = sense.word.lowercase()
        val definition = requireNotNull(sense.definitionEn).lowercase()
        val tokens = english.findAll(definition).map { it.value }.filterNot { it in stop }.toSet()
        val chinese = nonChinese.replace(sense.definitionZh, "")

        fun overlap(other: Meaning): Double {
            val common = tokens.count { it in other.tokens }
            return common.toDouble() / (tokens.size + other.tokens.size - common).coerceAtLeast(1)
        }

        fun conflicts(other: Meaning, similarity: Double = overlap(other)) =
            head == other.head || sameFamily(head, other.head) || definition == other.definition ||
                similarity >= 0.6 || (chinese.isNotEmpty() && other.chinese.isNotEmpty() &&
                (chinese.contains(other.chinese) || other.chinese.contains(chinese)))
    }

    private fun distractors(answer: Meaning): List<Meaning> {
        val eligible = ArrayList<Meaning>()
        val near = mutableListOf<Pair<Meaning, Double>>()
        val related = mutableListOf<Pair<Meaning, Double>>()
        val head = answer.head
        val rows = Array(3) { IntArray(head.length + 1) }
        var lastHead = ""
        var spelling = 0.0
        for (item in meanings) {
            val overlap = answer.overlap(item)
            if (answer.conflicts(item, overlap)) continue
            eligible.add(item)
            if (overlap in 0.2..0.5) related.add(item to abs(overlap - 0.35))
            if (abs(head.length - item.head.length) > 4) continue
            // Senses of a word are contiguous. Reuse the distance matrix across candidates.
            if (lastHead != item.head) {
                lastHead = item.head
                spelling = spellingScore(head, lastHead, rows)
            }
            val score = spelling + if (item.sense.partOfSpeech == answer.sense.partOfSpeech) 0.15 else 0.0
            if (score >= 0.4) near.add(item to score)
        }
        val chosen = mutableListOf<Meaning>()
        fun available(item: Meaning) = chosen.none { it.conflicts(item) }
        near.sortByDescending { it.second }
        for ((item, _) in near) {
            if (available(item)) chosen.add(item)
            if (chosen.size == 2) break
        }
        related.filter { available(it.first) }.minByOrNull { it.second }?.let { chosen.add(it.first) }
        val fallback = compareBy<Meaning>(
            { it.sense.partOfSpeech != answer.sense.partOfSpeech },
            { it.head.first() != head.first() }, { abs(it.head.length - head.length) },
        )
        while (chosen.size < 3) {
            val item = eligible.asSequence().filter(::available).minWithOrNull(fallback) ?: break
            chosen.add(item)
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
