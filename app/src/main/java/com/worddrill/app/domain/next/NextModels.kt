package com.worddrill.app.domain.next

enum class AppMode { STANDARD, NEXT }

private const val NEXT_LEXICON_ASSET_PATH = "next/next_lexicon.db.gzbin"

enum class NextBookId(val id: String, val displayName: String, val assetPath: String) {
    GAOKAO_3500("gaokao_3500", "高中 3500 词", NEXT_LEXICON_ASSET_PATH),
    CET4("cet4", "大学英语四级", NEXT_LEXICON_ASSET_PATH);

    companion object {
        const val LEXICON_ASSET_PATH = NEXT_LEXICON_ASSET_PATH
        fun fromId(id: String?): NextBookId = entries.firstOrNull { it.id == id } ?: GAOKAO_3500
    }
}

enum class NextCefrLevel(val code: String) {
    A1("A1"), A2("A2"), B1("B1"), B2("B2"), C1("C1"), C2("C2");

    companion object {
        fun fromCode(raw: String?): NextCefrLevel? =
            raw?.trim()?.uppercase()?.let { code -> entries.firstOrNull { it.code == code } }
    }
}

enum class NextFlashMastery { LEVEL_UP, MASTERED }
enum class NextKind { FLASH, MEANING, LISTEN_MEANING, LISTEN_WORD, CLOZE_CHOICE, CLOZE_SPELL, PHRASE }
enum class NextPracticeMode {
    TODAY, DUE, SPECIAL_FLASH, SPECIAL_MEANING, SPECIAL_LISTEN_MEANING, SPECIAL_LISTEN_WORD,
    SPECIAL_CLOZE_CHOICE, SPECIAL_CLOZE_SPELL, SPECIAL_PHRASE, MISTAKES
}

data class NextExample(val id: String, val en: String, val zh: String)

data class NextPhrase(
    val id: String,
    val en: String,
    val definitionEn: String,
    val definitionZh: String,
    val exampleEn: String,
    val exampleZh: String,
)

data class NextSense(
    val id: String,
    val wordId: String,
    val word: String,
    val partOfSpeech: String,
    val senseType: String,
    val definitionEn: String?,
    val definitionZh: String,
    val notDefinableInEn: Boolean,
    val usageNote: String,
    val examples: List<NextExample>,
) {
    val isRare get() = senseType == "rare"
    val hasEnglishDefinition get() = !definitionEn.isNullOrBlank() && !notDefinableInEn
    val primaryExample get() = examples.firstOrNull()
}

data class NextWord(
    val id: String,
    val lemmaId: String,
    val word: String,
    val phoneticUs: String,
    val phoneticUk: String,
    val senses: List<NextSense>,
    val phrases: List<NextPhrase>,
    val forms: Set<String>,
    val cefrLevel: String,
    val frequencyBand: Int,
)

data class NextQuestion(
    val id: String,
    val senseId: String,
    val prompt: String,
    val target: String,
    val options: List<String>,
    val answerIndex: Int,
    val explanation: String,
    val promptTranslation: String,
) {
    val correct: String get() = options[answerIndex]
}

data class NextCard(
    val sense: NextSense,
    val word: NextWord,
    val kind: NextKind,
    val question: NextQuestion?,
    val choices: List<String>,
    val attemptId: String,
)

data class NextProgress(
    val senseId: String,
    val level: Int = 0,
    val dueDay: String? = null,
    val scheduledDay: String? = null,
    val mistakeActive: Boolean = false,
    val streak: Int = 0,
    val lastKind: String? = null,
    val updatedAt: Long = 0L,
)

data class NextDayCount(val day: String, val total: Int, val objective: Int, val correct: Int)

data class NextAttempt(
    val id: String,
    val sessionId: String,
    val mode: NextPracticeMode,
    val senseId: String,
    val kind: NextKind,
    val correct: Boolean,
    val day: String,
    val timeMs: Long,
    val choice: String?,
    val elapsedMs: Long = 0L,
)

data class NextLearningSnapshot(
    val progress: Map<String, NextProgress>,
    val favorites: Set<String>,
    val recentDays: List<NextDayCount>,
)
