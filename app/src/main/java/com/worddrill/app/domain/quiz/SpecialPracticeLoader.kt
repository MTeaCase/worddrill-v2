package com.worddrill.app.domain.quiz

import android.content.Context
import com.worddrill.app.data.repo.PhraseProgressRepository
import com.worddrill.app.domain.model.CollocationCategory
import com.worddrill.app.domain.model.PhraseFilterCounts
import com.worddrill.app.domain.model.PhraseProgress
import com.worddrill.app.domain.model.PhraseScope
import com.worddrill.app.domain.model.PhraseStatusFilter
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.model.Word
import org.json.JSONArray
import java.io.FileNotFoundException
import kotlin.random.Random

data class CollocationEntry(
    val id: String,
    val category: CollocationCategory,
    val en: String,
    val zh: String,
    val blank: String,
    val distractors: List<String>,
    val exEn: String,
    val exZh: String,
    val tip: String,
)

data class PhraseEntry(
    val en: String,
    val zh: String,
    val exEn: String,
    val exZh: String,
)

data class PhraseGroup(
    val head: String,
    val items: List<PhraseEntry>,
)

data class RareMeaningEntry(
    val word: String,
    val common: String,
    val rarePos: String,
    val rareZh: String,
    val exEn: String,
    val exZh: String,
) {
    val rareWithPos: String
        get() = if (rarePos.isBlank()) rareZh else "$rarePos $rareZh"
}

/**
 * 词组辨析、固定搭配、词组快刷与熟词僻义内置题库加载与出题引擎。
 * 词组/搭配模式以独立的 phraseKey 记录进度，不污染单词主词库掌握度。
 */
object SpecialPracticeLoader {

    private val slugSeparator = Regex("[^a-z0-9]+")

    @Volatile
    private var cachedPhraseGroups: List<PhraseGroup>? = null

    @Volatile
    private var cachedRareMeanings: List<RareMeaningEntry>? = null

    @Volatile
    private var cachedCollocations: List<CollocationEntry>? = null

    fun phraseGroupKey(en: String): String =
        "phr_" + en.trim().lowercase().replace(slugSeparator, "_").trim('_')

    fun loadCollocations(context: Context): List<CollocationEntry> {
        cachedCollocations?.let { return it }
        val raw = try {
            context.assets.open("collocations.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: FileNotFoundException) {
            return emptyList()
        }
        return parseCollocations(raw).also { cachedCollocations = it }
    }

    fun parseCollocations(json: String): List<CollocationEntry> {
        val arr = JSONArray(json)
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val catRaw = obj.optString("cat").ifBlank { obj.optString("category") }
                val choices = obj.getJSONArray("distractors")
                val entry = CollocationEntry(
                    id = obj.getString("id").trim(),
                    category = CollocationCategory.fromCode(catRaw),
                    en = obj.getString("en").trim(),
                    zh = obj.getString("zh").trim(),
                    blank = obj.getString("blank").trim(),
                    distractors = List(choices.length()) { choices.getString(it).trim() },
                    exEn = obj.getString("exEn").trim(),
                    exZh = obj.getString("exZh").trim(),
                    tip = obj.optString("tip", "").trim(),
                )
                if (
                    entry.id.isNotBlank() &&
                    entry.en.isNotBlank() &&
                    entry.zh.isNotBlank() &&
                    entry.blank.isNotBlank() &&
                    QuizEngine.BLANK in entry.exEn &&
                    entry.category != CollocationCategory.ALL &&
                    entry.alternatives().size >= QuizEngine.OPTION_COUNT - 1
                ) {
                    add(entry)
                }
            }
        }.distinctBy { it.id }
    }

    private fun CollocationEntry.alternatives(): List<String> = distractors
        .filter { it.isNotBlank() && !it.equals(blank, ignoreCase = true) }
        .distinctBy { it.lowercase() }

    fun loadPhraseGroups(context: Context): List<PhraseGroup> {
        cachedPhraseGroups?.let { return it }
        val raw = context.assets.open("phrase_groups.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parsePhraseGroups(raw).also { cachedPhraseGroups = it }
    }

    fun loadRareMeanings(context: Context): List<RareMeaningEntry> {
        cachedRareMeanings?.let { return it }
        val raw = context.assets.open("rare_meanings.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parseRareMeanings(raw).also { cachedRareMeanings = it }
    }

    fun parsePhraseGroups(json: String): List<PhraseGroup> {
        val arr = JSONArray(json)
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val head = obj.getString("head").trim()
                val itemsArr = obj.getJSONArray("items")
                val items = buildList(itemsArr.length()) {
                    for (j in 0 until itemsArr.length()) {
                        val it = itemsArr.getJSONObject(j)
                        add(
                            PhraseEntry(
                                en = it.getString("en").trim(),
                                zh = it.getString("zh").trim(),
                                exEn = it.getString("exEn").trim(),
                                exZh = it.getString("exZh").trim(),
                            ),
                        )
                    }
                }
                if (head.isNotEmpty() && items.size >= 4) {
                    add(PhraseGroup(head = head, items = items))
                }
            }
        }
    }

    fun parseRareMeanings(json: String): List<RareMeaningEntry> {
        val arr = JSONArray(json)
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val w = obj.getString("w").trim()
                val common = obj.getString("common").trim()
                val rarePos = obj.optString("rarePos", "").trim()
                val rareZh = obj.getString("rareZh").trim()
                val exEn = obj.getString("exEn").trim()
                val exZh = obj.getString("exZh").trim()
                if (w.isNotEmpty() && rareZh.isNotEmpty()) {
                    add(
                        RareMeaningEntry(
                            word = w,
                            common = common,
                            rarePos = rarePos,
                            rareZh = rareZh,
                            exEn = exEn,
                            exZh = exZh,
                        ),
                    )
                }
            }
        }
    }

    private data class Candidate(
        val key: String,
        val entry: PhraseEntry,
        val group: PhraseGroup? = null,
        val collocation: CollocationEntry? = null,
    )

    private fun candidates(
        collocations: List<CollocationEntry>,
        groups: List<PhraseGroup>,
        scope: PhraseScope,
        category: CollocationCategory,
    ): List<Candidate> = buildList {
        if (scope != PhraseScope.PHRASE_GROUP) {
            for (c in collocations) {
                if (category != CollocationCategory.ALL && c.category != category) continue
                add(Candidate(c.id, PhraseEntry(c.en, c.zh, c.exEn, c.exZh), collocation = c))
            }
        }
        if (scope != PhraseScope.COLLOCATION && (scope == PhraseScope.PHRASE_GROUP || category == CollocationCategory.ALL)) {
            for (group in groups) {
                for (entry in group.items) {
                    add(Candidate(phraseGroupKey(entry.en), entry, group = group))
                }
            }
        }
    }.distinctBy { it.key }

    fun computePhraseFilterCounts(
        collocations: List<CollocationEntry>,
        groups: List<PhraseGroup>,
        scope: PhraseScope = PhraseScope.ALL,
        category: CollocationCategory = CollocationCategory.ALL,
        progressMap: Map<String, PhraseProgress> = emptyMap(),
        keepMistakesPermanently: Boolean = false,
    ): PhraseFilterCounts {
        val basePool = candidates(collocations, groups, scope, CollocationCategory.ALL)
        val activePool = candidates(collocations, groups, scope, category)
        return PhraseFilterCounts(
            total = activePool.size,
            mistakes = activePool.count { progressMap[it.key]?.isActiveMistake(keepMistakesPermanently) == true },
            starred = activePool.count { progressMap[it.key]?.starred == true },
            byCategory = CollocationCategory.entries.associateWith { cat ->
                if (cat == CollocationCategory.ALL) {
                    basePool.size
                } else {
                    basePool.count { it.collocation?.category == cat }
                }
            },
        )
    }

    fun buildPhraseQuizItems(
        groups: List<PhraseGroup>,
        count: Int,
        wordsByNorm: Map<String, Word> = emptyMap(),
        random: Random = Random.Default,
        statusFilter: PhraseStatusFilter = PhraseStatusFilter.ALL,
        progressMap: Map<String, PhraseProgress> = emptyMap(),
        keepMistakesPermanently: Boolean = false,
        onlyKeys: Set<String>? = null,
    ): List<QuizItem> = buildPhraseItems(
        pool = candidates(emptyList(), groups, PhraseScope.PHRASE_GROUP, CollocationCategory.ALL),
        count = count,
        mode = PracticeMode.PHRASE_DISTINCTION,
        statusFilter = statusFilter,
        progressMap = progressMap,
        keepMistakesPermanently = keepMistakesPermanently,
        onlyKeys = onlyKeys,
        random = random,
        wordsByNorm = wordsByNorm,
    )

    fun buildCollocationQuizItems(
        entries: List<CollocationEntry>,
        count: Int,
        category: CollocationCategory = CollocationCategory.ALL,
        statusFilter: PhraseStatusFilter = PhraseStatusFilter.ALL,
        progressMap: Map<String, PhraseProgress> = emptyMap(),
        keepMistakesPermanently: Boolean = false,
        onlyKeys: Set<String>? = null,
        random: Random = Random.Default,
    ): List<QuizItem> = buildPhraseItems(
        pool = candidates(
            entries.filter { it.alternatives().size >= QuizEngine.OPTION_COUNT - 1 },
            emptyList(),
            PhraseScope.COLLOCATION,
            category,
        ),
        count = count,
        mode = PracticeMode.COLLOCATION,
        statusFilter = statusFilter,
        progressMap = progressMap,
        keepMistakesPermanently = keepMistakesPermanently,
        onlyKeys = onlyKeys,
        random = random,
    )

    fun buildPhraseFlashcardItems(
        collocations: List<CollocationEntry>,
        groups: List<PhraseGroup>,
        count: Int,
        scope: PhraseScope = PhraseScope.ALL,
        category: CollocationCategory = CollocationCategory.ALL,
        statusFilter: PhraseStatusFilter = PhraseStatusFilter.ALL,
        progressMap: Map<String, PhraseProgress> = emptyMap(),
        keepMistakesPermanently: Boolean = false,
        onlyKeys: Set<String>? = null,
        random: Random = Random.Default,
    ): List<QuizItem> = buildPhraseItems(
        pool = candidates(collocations, groups, scope, category),
        count = count,
        mode = PracticeMode.PHRASE_FLASHCARD,
        statusFilter = statusFilter,
        progressMap = progressMap,
        keepMistakesPermanently = keepMistakesPermanently,
        onlyKeys = onlyKeys,
        random = random,
    )

    private fun buildPhraseItems(
        pool: List<Candidate>,
        count: Int,
        mode: PracticeMode,
        statusFilter: PhraseStatusFilter,
        progressMap: Map<String, PhraseProgress>,
        keepMistakesPermanently: Boolean,
        onlyKeys: Set<String>?,
        random: Random,
        wordsByNorm: Map<String, Word> = emptyMap(),
    ): List<QuizItem> {
        if (pool.isEmpty() || count <= 0) return emptyList()
        val eligible = pool.filter { candidate ->
            val progress = progressMap[candidate.key]
            (onlyKeys == null || candidate.key in onlyKeys) && when (statusFilter) {
                PhraseStatusFilter.ALL -> true
                PhraseStatusFilter.STARRED -> progress?.starred == true
                PhraseStatusFilter.MISTAKES -> progress?.isActiveMistake(keepMistakesPermanently) == true
            }
        }
        val (priority, rest) = eligible.shuffled(random).partition {
            val p = progressMap[it.key]
            p == null || (p.correctCount == 0 && p.wrongCount == 0) || p.isActiveMistake(keepMistakesPermanently)
        }
        val flashcard = mode == PracticeMode.PHRASE_FLASHCARD
        return (priority + rest).take(count).mapIndexed { idx, (key, entry, group, collocation) ->
            val blank = collocation?.blank ?: entry.en
            val groupOptions = if (flashcard || group == null) emptyList() else {
                val others = group.items.filter { it.en != entry.en }.shuffled(random)
                (listOf(entry) + others.take(QuizEngine.OPTION_COUNT - 1)).shuffled(random)
            }
            val options = if (!flashcard && collocation != null) {
                val others = collocation.alternatives().shuffled(random).take(QuizEngine.OPTION_COUNT - 1)
                (listOf(blank) + others).shuffled(random)
            } else {
                groupOptions.map { it.en }
            }
            val syntheticId = if (collocation != null) -(20_000L + idx) else -(30_000L + idx)
            val word = group?.let { wordsByNorm[it.head.lowercase()] } ?: Word(
                id = syntheticId,
                bookId = -1L,
                ord = idx + 1,
                text = entry.en,
                pos = collocation?.category?.label ?: "phr.",
                meaning = entry.zh,
                starred = false,
                example = "${entry.exEn.replace(QuizEngine.BLANK, blank)}${Word.EXAMPLE_SEP}${entry.exZh}",
            )
            QuizItem(
                word = word,
                prompt = if (flashcard) entry.en else "${entry.exZh}\n${entry.exEn}",
                answer = if (flashcard) entry.zh else blank,
                options = options,
                correctOption = options.indexOf(blank),
                mode = mode,
                longPrompt = !flashcard,
                optionMeanings = groupOptions.map { it.zh },
                flashcard = flashcard,
                phraseGroup = group,
                phraseAnswer = entry.takeIf { group != null },
                phraseKey = key,
                phraseKind = if (group == null) PhraseProgressRepository.KIND_COLLOCATION
                else PhraseProgressRepository.KIND_PHRASE_GROUP,
                collocation = collocation,
                phraseStarred = progressMap[key]?.starred == true,
            )
        }
    }

    fun buildRareMeaningQuizItems(
        entries: List<RareMeaningEntry>,
        count: Int,
        wordsByNorm: Map<String, Word>,
        random: Random = Random.Default,
    ): List<QuizItem> {
        if (entries.isEmpty() || count <= 0) return emptyList()
        val picked = entries.shuffled(random).take(count)
        return picked.mapIndexed { idx, entry ->
            val commonTokens = meaningTokens(entry.common)
            val answerTokens = meaningTokens(entry.rareZh)
            val distractors = entries
                .asSequence()
                .filter { it.word.lowercase() != entry.word.lowercase() && it.rareWithPos != entry.rareWithPos }
                .filter { candidate ->
                    val candTokens = meaningTokens(candidate.rareZh)
                    candTokens.none { it in commonTokens } && candTokens.none { it in answerTokens }
                }
                .toList()
                .shuffled(random)
                .distinctBy { it.rareWithPos }
                .take(QuizEngine.OPTION_COUNT - 1)
                .map { it.rareWithPos }
            val options = (listOf(entry.rareWithPos) + distractors).shuffled(random)
            val matchedWord = wordsByNorm[entry.word.lowercase()]
            val word = matchedWord ?: Word(
                id = -(10_000L + idx),
                bookId = -1L,
                ord = idx + 1,
                text = entry.word,
                pos = entry.rarePos,
                meaning = entry.rareZh,
                starred = false,
                example = "${entry.exEn}${Word.EXAMPLE_SEP}${entry.exZh}",
            )
            QuizItem(
                word = word,
                prompt = "${entry.word}\n${entry.exEn}",
                answer = entry.rareWithPos,
                options = options,
                correctOption = options.indexOf(entry.rareWithPos),
                mode = PracticeMode.RARE_MEANING,
                longPrompt = true,
                rareEntry = entry,
            )
        }
    }

    private fun meaningTokens(raw: String): Set<String> = raw
        .replace(Regex("[a-zA-Z.（）()\\[\\]/]+"), " ")
        .split('；', ';', '，', ',', '、', ' ')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()
}
