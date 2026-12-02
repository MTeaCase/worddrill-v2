package com.worddrill.app.domain.model

data class Word(
    val id: Long,
    val bookId: Long,
    val ord: Int,
    val text: String,
    val pos: String,
    val meaning: String,
    val starred: Boolean,
    val blocked: Boolean = false,
    val known: Boolean = false,
    val example: String = "",
    val phoneticUs: String = "",
    val phoneticUk: String = "",
    val phrases: String = "",
) {
    val meaningWithPos: String
        get() = if (pos.isBlank()) meaning else "$pos $meaning"

    val exampleEn: String
        get() = example.substringBefore(EXAMPLE_SEP).trim()

    val exampleZh: String
        get() = example.substringAfter(EXAMPLE_SEP, "").trim()

    val hasExample: Boolean
        get() = exampleEn.isNotEmpty()

    val phraseEn: String
        get() = phrases.substringBefore(PHRASE_SEP).trim()

    val phraseZh: String
        get() = phrases.substringAfter(PHRASE_SEP, "").trim()

    val hasPhrase: Boolean
        get() = phraseEn.isNotEmpty()

    fun phonetic(accent: Accent): String = when (accent) {
        Accent.UK -> phoneticUk.ifBlank { phoneticUs }
        Accent.US -> phoneticUs.ifBlank { phoneticUk }
    }

    companion object {
        const val EXAMPLE_SEP = "||"
        const val PHRASE_SEP = "="
    }
}

enum class Accent(val label: String) {
    US("美式"),
    UK("英式"),
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

data class DailyStat(
    val date: String,
    val answered: Int,
    val correct: Int,
) {
    val accuracy: Int
        get() = if (answered <= 0) 0 else correct * 100 / answered
}

data class StudySummary(
    val todayAnswered: Int,
    val dailyGoal: Int,
    val streak: Int,
    val totalAnswered: Int,
    val totalCorrect: Int,
    val dueReview: Int,
    val days: List<DailyStat>,
)

data class Book(
    val id: Long,
    val name: String,
    val builtin: Boolean,
    val wordCount: Int,
)

data class MistakeItem(
    val word: Word,
    val wrongCount: Int,
    val mode: String = "",
    val lastAt: Long = 0L,
    val streak: Int = 0,
    val level: Int = 0,
    val dueAt: Long = 0L,
    val lapses: Int = 0,
)

data class WordProgress(
    val times: Int = 0,
    val lastAt: Long = 0L,
    val level: Int = 0,
    val dueAt: Long = 0L,
    val lapses: Int = 0,
    val wrong: Int = 0,
    val lastMode: String = "",
    val streak: Int = 0,
)

data class ModeStat(
    val mode: String,
    val total: Int,
    val correct: Int,
) {
    val accuracy: Int
        get() = if (total <= 0) 0 else correct * 100 / total
}

data class ReviewForecastDay(
    val date: String,
    val count: Int,
)

data class DailyPack(
    val due: List<Long> = emptyList(),
    val mistakes: List<Long> = emptyList(),
    val fresh: List<Long> = emptyList(),
) {
    val wordIds: List<Long>
        get() = due + mistakes + fresh

    val total: Int
        get() = due.size + mistakes.size + fresh.size

    val isEmpty: Boolean
        get() = total == 0
}

data class LearnedStats(
    val learned: Int,
    val total: Int,
    val learning: Int,
    val mastered: Int,
    val weak: Int,
)

enum class LearnedScope(val label: String) {
    ALL("全部"),
    LEARNING("还没掌握"),
    MASTERED("已掌握"),
    WEAK("易忘"),
}

data class MasteryStats(
    val total: Int,
    val fresh: Int,
    val learning: Int,
    val familiar: Int = 0,
    val mastered: Int = 0,
    val untouched: Int = 0,
) {
    val masteredPercent: Int
        get() = if (total <= 0) 0 else mastered * 100 / total

    val learningPercent: Int
        get() = if (total <= 0) 0 else learning * 100 / total
}

enum class CsvFormat(val label: String) {
    REVIEW("复习版：英文、词性、释义、复习提示"),
    PRACTICE_EN("练习版：只保留英文"),
    PRACTICE_ZH("练习版：只保留中文释义"),
}

enum class MistakeSort(val label: String) {
    RECENT("最近错的"),
    WRONG("错得最多"),
    DUE("最该复习"),
    ALPHABET("按字母"),
}

data class ImportResult(
    val bookId: Long,
    val added: Int,
    val skipped: Int,
)

enum class PracticeMode(val label: String, val subtitle: String) {
    EN_ZH("英译汉", "看英文，从四个中文释义中选"),
    ZH_EN("汉译英", "看中文，从四个英文单词中选"),
    ZH_EN_SPELL("单词默写", "看中文，自己拼写英文"),
    LISTEN_SPELL("听音拼写", "听发音，自己拼出英文单词"),
    LISTEN_ZH("听音选义", "听发音，从四个中文释义中选"),
    EX_SPELL("例句填词", "看中文句意，把例句里挖掉的词填上"),
    FORM("词形变化", "填过去式，或常见名词的复数"),
    MIXED("混合题型", "四种题型混着来，同一个词每次都是同一题");

    val needsTts: Boolean
        get() = this == LISTEN_SPELL || this == LISTEN_ZH
}

enum class WordFilter {
    ALL,
    STARRED,
    MISTAKES,
    BLOCKED,
    LEARNED,
}

data class AnswerRecord(
    val wordId: Long,
    val word: String,
    val meaning: String,
    val answer: String,
    val userAnswer: String,
    val correct: Boolean,
    val elapsedMs: Long = 0L,
)
