package com.worddrill.app.domain.quiz

import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.model.Word
import com.worddrill.app.domain.text.TextDistance
import kotlin.random.Random

data class QuizItem(
    val word: Word,
    val prompt: String,
    val answer: String,
    val options: List<String> = emptyList(),
    val correctOption: Int = -1,
    val spell: Boolean = false,
    val mode: PracticeMode = PracticeMode.EN_ZH,
    val accept: List<String> = emptyList(),
    val longPrompt: Boolean = false,
    val firstTime: Boolean = false,
    val optionMeanings: List<String> = emptyList(),
)

object QuizEngine {

    const val OPTION_COUNT = 4
    const val BLANK = "____"
    const val FAST_ANSWER_MS = 3_000L

    val MIXED_MODES = listOf(
        PracticeMode.EN_ZH,
        PracticeMode.ZH_EN,
        PracticeMode.ZH_EN_SPELL,
        PracticeMode.LISTEN_SPELL,
        PracticeMode.LISTEN_ZH,
        PracticeMode.EX_SPELL,
    )

    val MIXED_MODES_NO_TTS = listOf(
        PracticeMode.EN_ZH,
        PracticeMode.ZH_EN,
        PracticeMode.ZH_EN_SPELL,
        PracticeMode.EX_SPELL,
    )

    val BASIC_MIXED_MODES = MIXED_MODES - PracticeMode.EX_SPELL
    val BASIC_MIXED_MODES_NO_TTS = MIXED_MODES_NO_TTS - PracticeMode.EX_SPELL

    fun build(
        pool: List<Word>,
        allWords: List<Word>,
        count: Int,
        mode: PracticeMode,
        random: Random = Random.Default,
        ttsEnabled: Boolean = true,
        allowRichModes: Boolean = true,
        varyDistractors: Boolean = true,
    ): List<QuizItem> {
        val selected = selectWords(pool, count, mode, random, allowRichModes)
        if (selected.isEmpty()) return emptyList()
        return buildItems(
            words = selected,
            allWords = allWords,
            mode = mode,
            random = random,
            ttsEnabled = ttsEnabled,
            allowRichModes = allowRichModes,
            varyDistractors = varyDistractors,
        )
    }

    fun selectWords(
        pool: List<Word>,
        count: Int,
        mode: PracticeMode,
        random: Random = Random.Default,
        allowRichModes: Boolean = true,
    ): List<Word> {
        if (pool.isEmpty() || count <= 0) return emptyList()
        val effectiveMode = when {
            !allowRichModes && (mode == PracticeMode.EX_SPELL || mode == PracticeMode.FORM) -> PracticeMode.EN_ZH
            else -> mode
        }
        val usable = when (effectiveMode) {
            PracticeMode.EX_SPELL -> pool.filter { blankExample(it.exampleEn, it.text) != null }
            PracticeMode.FORM -> pool.filter { WordForms.questionFor(it) != null }
            else -> pool
        }
        return usable.shuffled(random).distinctBy { it.id }.take(count)
    }

    fun buildItems(
        words: List<Word>,
        allWords: List<Word>,
        mode: PracticeMode,
        random: Random = Random.Default,
        ttsEnabled: Boolean = true,
        allowRichModes: Boolean = true,
        varyDistractors: Boolean = true,
        confusePool: Confuse.Pool = Confuse.Pool(allWords),
    ): List<QuizItem> {
        if (words.isEmpty()) return emptyList()
        val effectiveMode = when {
            !allowRichModes && (mode == PracticeMode.EX_SPELL || mode == PracticeMode.FORM) -> PracticeMode.EN_ZH
            else -> mode
        }
        return words.map { word ->
            val itemMode = if (effectiveMode == PracticeMode.MIXED) {
                pickMixed(word, ttsEnabled, allowRichModes)
            } else {
                effectiveMode
            }
            makeItem(word, allWords, itemMode, random, confusePool, varyDistractors)
        }
    }

    fun pickMixed(word: Word, ttsEnabled: Boolean, allowRichModes: Boolean = true): PracticeMode {
        var modes = when {
            !allowRichModes -> if (ttsEnabled) BASIC_MIXED_MODES else BASIC_MIXED_MODES_NO_TTS
            ttsEnabled -> MIXED_MODES
            else -> MIXED_MODES_NO_TTS
        }
        if (blankExample(word.exampleEn, word.text) == null) {
            modes = modes.filter { it != PracticeMode.EX_SPELL }
        }
        if (modes.isEmpty()) return PracticeMode.EN_ZH
        val index = Math.floorMod(word.id.hashCode(), modes.size)
        return modes[index]
    }

    fun makeItem(
        word: Word,
        allWords: List<Word>,
        mode: PracticeMode,
        random: Random = Random.Default,
        confusePool: Confuse.Pool = Confuse.Pool(allWords),
        varyDistractors: Boolean = true,
    ): QuizItem = when (mode) {
        PracticeMode.ZH_EN_SPELL -> QuizItem(
            word = word,
            prompt = word.meaningWithPos,
            answer = word.text,
            spell = true,
            mode = mode,
        )

        PracticeMode.LISTEN_SPELL -> QuizItem(
            word = word,
            prompt = "点这里再听一遍",
            answer = word.text,
            spell = true,
            mode = mode,
        )

        PracticeMode.EN_ZH -> {
            val correct = word.meaningWithPos
            val pairs = optionPairs(word, allWords, confusePool, Confuse.Mode.EN_ZH, random, varyDistractors)
            val options = pairs.map { it.first }
            QuizItem(
                word = word,
                prompt = word.text,
                answer = correct,
                options = options,
                correctOption = options.indexOf(correct),
                mode = mode,
            )
        }

        PracticeMode.LISTEN_ZH -> {
            val correct = word.meaningWithPos
            val pairs = optionPairs(word, allWords, confusePool, Confuse.Mode.EN_ZH, random, varyDistractors)
            val options = pairs.map { it.first }
            QuizItem(
                word = word,
                prompt = "点这里再听一遍",
                answer = correct,
                options = options,
                correctOption = options.indexOf(correct),
                mode = mode,
            )
        }

        PracticeMode.ZH_EN -> {
            val correct = word.text
            val pairs = optionPairs(word, allWords, confusePool, Confuse.Mode.ZH_EN, random, varyDistractors)
            val options = pairs.map { it.first }
            QuizItem(
                word = word,
                prompt = word.meaningWithPos,
                answer = correct,
                options = options,
                correctOption = options.indexOf(correct),
                mode = mode,
                optionMeanings = pairs.map { it.second },
            )
        }

        PracticeMode.MIXED -> makeItem(word, allWords, pickMixed(word, true), random, confusePool, varyDistractors)

        PracticeMode.EX_SPELL -> {
            val blank = blankExample(word.exampleEn, word.text)
            if (blank == null) {
                makeItem(word, allWords, PracticeMode.EN_ZH, random, confusePool, varyDistractors)
            } else {
                val zh = word.exampleZh.ifBlank { "把这句话补完整" }
                QuizItem(
                    word = word,
                    prompt = "$zh\n${blank.line}",
                    answer = blank.token,
                    spell = true,
                    mode = mode,
                    accept = listOf(word.text),
                    longPrompt = true,
                )
            }
        }

        PracticeMode.FORM -> {
            val form = WordForms.questionFor(word)
            if (form == null) {
                makeItem(word, allWords, PracticeMode.ZH_EN_SPELL, random, confusePool, varyDistractors)
            } else {
                QuizItem(
                    word = word,
                    prompt = "「${word.text}」的${form.label}",
                    answer = form.answer,
                    spell = true,
                    mode = mode,
                )
            }
        }
    }

    data class ExampleBlank(val line: String, val token: String)

    fun blankExample(sentence: String, word: String): ExampleBlank? {
        val base = word.trim().lowercase()
        if (base.length < 3 || sentence.isBlank()) return null
        val regex = Regex("\\b${Regex.escape(base)}[a-z]*\\b", RegexOption.IGNORE_CASE)
        val match = regex.find(sentence) ?: return null
        val token = match.value
        val line = sentence.replaceRange(match.range, BLANK)
        return ExampleBlank(line = line, token = token)
    }

    fun isAcceptable(input: String, answer: String, accept: List<String>): Boolean {
        if (isCorrect(input, answer)) return true
        return accept.any { isCorrect(input, it) }
    }

    private fun optionPairs(
        word: Word,
        allWords: List<Word>,
        confusePool: Confuse.Pool,
        mode: Confuse.Mode,
        random: Random,
        vary: Boolean,
    ): List<Pair<String, String>> {
        fun valueOf(candidate: Word): String =
            if (mode == Confuse.Mode.EN_ZH) candidate.meaningWithPos else candidate.text

        val pairs = ArrayList<Pair<String, String>>(OPTION_COUNT)
        val seen = HashSet<String>()
        val correctEntry = confusePool.entryOf(word)
        fun add(candidate: Word) {
            val value = valueOf(candidate)
            if (value.isBlank()) return
            if (mode == Confuse.Mode.EN_ZH && candidate.id != word.id && correctEntry != null) {
                val entry = confusePool.entryOf(candidate)
                if (entry != null && Confuse.isAmbiguous(correctEntry, entry)) return
            }
            if (!seen.add(value)) return
            pairs.add(value to candidate.meaningWithPos)
        }

        add(word)
        Confuse.pickDistractors(word, confusePool, mode, OPTION_COUNT - 1, random, vary).forEach(::add)
        if (pairs.size < OPTION_COUNT) {
            for (candidate in allWords.shuffled(random)) {
                if (pairs.size >= OPTION_COUNT) break
                if (candidate.id == word.id) continue
                add(candidate)
            }
        }
        pairs.shuffle(random)
        return pairs
    }

    fun normalize(input: String): String =
        input.trim().lowercase().replace(Regex("\\s+"), " ")

    fun isCorrect(input: String, answer: String): Boolean =
        normalize(input) == normalize(answer) && normalize(input).isNotEmpty()

    fun hint(answer: String): String {
        val sb = StringBuilder()
        answer.forEachIndexed { index, ch ->
            if (index > 0) sb.append(' ')
            val isWordStart = index == 0 || answer[index - 1] == ' ' || answer[index - 1] == '-'
            sb.append(
                when {
                    ch == ' ' -> "/"
                    ch == '-' -> "-"
                    isWordStart -> ch
                    else -> '_'
                },
            )
        }
        return sb.toString()
    }

    fun isFast(elapsedMs: Long, correct: Boolean): Boolean =
        correct && elapsedMs in 0..FAST_ANSWER_MS

    fun diagnose(input: String, answer: String): String? {
        val given = normalize(input)
        val target = normalize(answer)
        if (given.isEmpty() || given == target) return null

        val hints = mutableListOf<String>()
        if (given.replace(" ", "") == target.replace(" ", "")) {
            hints.add("空格位置不对")
        }

        val distance = editDistance(given, target)
        hints.add(
            when {
                distance == 1 -> "只差 1 个字母"
                distance <= 3 -> "差 $distance 个字母"
                else -> "和正确答案差 $distance 个字母"
            },
        )

        if (target.startsWith(given)) {
            hints.add("后面还差 ${target.length - given.length} 个字母")
        } else if (given.startsWith(target)) {
            hints.add("多写了 ${given.length - target.length} 个字母")
        } else if (target == given + "e" || target == given + "d") {
            hints.add("结尾少了一个字母")
        }

        confusionHint(target, given)?.let { hints.add(it) }
        return hints.take(2).joinToString("；")
    }

    private fun confusionHint(target: String, given: String): String? {
        fun has(word: String, token: String) = word.contains(token)

        if (has(target, "ie") && has(given, "ei") && !has(target, "ei")) return "ie 和 ei 记混了"
        if (has(target, "ei") && has(given, "ie") && !has(target, "ie")) return "ei 和 ie 记混了"
        if (has(target, "tion") && has(given, "sion")) return "是 -tion 不是 -sion"
        if (has(target, "sion") && has(given, "tion")) return "是 -sion 不是 -tion"
        if (has(target, "ph") && has(given, "f") && !has(given, "ph")) return "ph 发 /f/ 音，别写成 f"
        doubleLetter(target)?.let { letter ->
            if (!has(given, letter.toString() + letter)) return "$letter 要双写"
        }
        return null
    }

    private fun doubleLetter(word: String): Char? {
        for (i in 0 until word.length - 1) {
            val ch = word[i]
            if (ch == word[i + 1] && ch in "lseotpnr") return ch
        }
        return null
    }

    fun editDistance(a: String, b: String): Int = TextDistance.editDistance(a, b)

    fun similarLength(a: String, b: String, tolerance: Int = 2): Boolean =
        TextDistance.similarLength(a, b, tolerance)
}
