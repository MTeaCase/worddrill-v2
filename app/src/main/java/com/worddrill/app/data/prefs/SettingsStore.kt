package com.worddrill.app.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import com.worddrill.app.BuildConfig
import com.worddrill.app.domain.model.Accent
import com.worddrill.app.domain.model.ColorSchemePreset
import com.worddrill.app.domain.model.KnownBehavior
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.model.PracticeOrder
import com.worddrill.app.domain.model.ThemeMode
import com.worddrill.app.domain.next.AppMode
import com.worddrill.app.domain.next.NextBookId
import com.worddrill.app.domain.next.NextCefrLevel
import com.worddrill.app.domain.next.NextFlashMastery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class SettingsSnapshot(
    val dailyGoal: Int = SettingsStore.DEFAULT_GOAL,
    val ttsEnabled: Boolean = true,
    val offlineTtsEnabled: Boolean = false,
    val smartParseUrl: String = BuildConfig.SMART_PARSE_URL,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = SettingsStore.DEFAULT_REMINDER_HOUR,
    val exampleAiEnabled: Boolean = false,
    val selectedBookId: Long = -1L,
    val accent: Accent = Accent.US,
    val speechRate: Float = 1.0f,
    val selfRatingEnabled: Boolean = false,
    val newQuota: Int = SettingsStore.DEFAULT_NEW_QUOTA,
    val reviewQuota: Int = SettingsStore.DEFAULT_REVIEW_QUOTA,
    val mistakeQuota: Int = SettingsStore.DEFAULT_MISTAKE_QUOTA,
    val examName: String = "",
    val examDate: Long = 0L,
    val varyDistractors: Boolean = true,
    val revealOptionMeanings: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorPalette: ColorSchemePreset = ColorSchemePreset.INDIGO_MIST,
    val autoBackupEnabled: Boolean = true,
    val backupIntervalHours: Int = SettingsStore.DEFAULT_BACKUP_INTERVAL,
    val backupKeepCount: Int = SettingsStore.DEFAULT_BACKUP_KEEP,
    val knownBehavior: KnownBehavior = KnownBehavior.ENTER_REVIEW,
    val practiceOrder: PracticeOrder = PracticeOrder.SHUFFLE,
    val featuredModes: List<PracticeMode> = SettingsStore.DEFAULT_FEATURED_MODES,
    val keepMistakesPermanently: Boolean = false,
    val settingsUpdatedAt: Long = 0L,
    val appMode: AppMode = AppMode.STANDARD,
    val nextSelectedBook: NextBookId = NextBookId.GAOKAO_3500,
    val nextFlashMastery: NextFlashMastery = NextFlashMastery.LEVEL_UP,
    val nextSkipMastered: Boolean = false,
    val nextMeaningCefrLevels: Set<NextCefrLevel> = emptySet(),
    val nextOnboardingDone: Boolean = false,
    val nextEnglishUi: Boolean = false,
    val nextResponseTimerEnabled: Boolean = false,
    val nextSessionSize: Int = SettingsStore.DEFAULT_NEXT_SESSION_SIZE,
)

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readSnapshot())
    val state: StateFlow<SettingsSnapshot> = _state.asStateFlow()

    fun snapshot(): SettingsSnapshot = _state.value

    fun setDailyGoal(goal: Int) {
        updateSyncable { putInt(KEY_GOAL, goal.coerceIn(MIN_GOAL, MAX_GOAL)) }
    }

    fun setTtsEnabled(enabled: Boolean) {
        update { putBoolean(KEY_TTS, enabled) }
    }

    fun setOfflineTtsEnabled(enabled: Boolean) {
        update { putBoolean(KEY_OFFLINE_TTS, enabled) }
    }

    fun smartParseUrls(): List<String> = snapshot().smartParseUrl
        .split(',', ';', '\n')
        .map { it.trim() }
        .filter { it.startsWith("http") }

    fun setSmartParseUrl(url: String) {
        update { putString(KEY_SMART_URL, url.trim()) }
    }

    fun setReminderEnabled(enabled: Boolean) {
        update { putBoolean(KEY_REMINDER, enabled) }
    }

    fun setReminderHour(hour: Int) {
        update { putInt(KEY_REMINDER_HOUR, hour.coerceIn(0, 23)) }
    }

    fun setExampleAiEnabled(enabled: Boolean) {
        update { putBoolean(KEY_EXAMPLE_AI, enabled) }
    }

    fun setSelectedBookId(bookId: Long) {
        update { putLong(KEY_BOOK, bookId) }
    }

    fun setAccent(accent: Accent) {
        updateSyncable { putString(KEY_ACCENT, accent.name) }
    }

    fun setSpeechRate(rate: Float) {
        val safe = SPEECH_RATES.firstOrNull { kotlin.math.abs(it - rate) < 0.01f } ?: 1.0f
        update { putFloat(KEY_SPEECH_RATE, safe) }
    }

    fun setSelfRatingEnabled(enabled: Boolean) {
        updateSyncable { putBoolean(KEY_SELF_RATE, enabled) }
    }

    fun setQuotas(newQuota: Int, reviewQuota: Int, mistakeQuota: Int) {
        updateSyncable {
            putInt(KEY_NEW_QUOTA, newQuota.coerceIn(MIN_QUOTA, MAX_QUOTA))
            putInt(KEY_REVIEW_QUOTA, reviewQuota.coerceIn(MIN_QUOTA, MAX_QUOTA))
            putInt(KEY_MISTAKE_QUOTA, mistakeQuota.coerceIn(MIN_QUOTA, MAX_QUOTA))
        }
    }

    fun setExam(name: String, dateMillis: Long) {
        updateSyncable {
            putString(KEY_EXAM_NAME, name.trim())
            putLong(KEY_EXAM_DATE, dateMillis)
        }
    }

    fun setVaryDistractors(enabled: Boolean) {
        updateSyncable { putBoolean(KEY_VARY, enabled) }
    }

    fun setRevealOptionMeanings(enabled: Boolean) {
        updateSyncable { putBoolean(KEY_REVEAL, enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        updateSyncable { putString(KEY_THEME, mode.name) }
    }

    fun setColorPalette(preset: ColorSchemePreset) {
        updateSyncable { putString(KEY_COLOR_PALETTE, preset.name) }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        update { putBoolean(KEY_AUTO_BACKUP, enabled) }
    }

    fun setBackupIntervalHours(hours: Int) {
        update { putInt(KEY_BACKUP_INTERVAL, hours.coerceIn(0, MAX_BACKUP_INTERVAL)) }
    }

    fun setBackupKeepCount(count: Int) {
        update { putInt(KEY_BACKUP_KEEP, count.coerceIn(MIN_BACKUP_KEEP, MAX_BACKUP_KEEP)) }
    }

    fun setKnownBehavior(behavior: KnownBehavior) {
        updateSyncable { putString(KEY_KNOWN_BEHAVIOR, behavior.name) }
    }

    fun setPracticeOrder(order: PracticeOrder) {
        updateSyncable { putString(KEY_PRACTICE_ORDER, order.name) }
    }

    fun setFeaturedModes(modes: List<PracticeMode>) {
        val clean = modes.distinct().ifEmpty { DEFAULT_FEATURED_MODES }
        updateSyncable { putString(KEY_FEATURED_MODES, clean.joinToString(",") { it.name }) }
    }

    fun setKeepMistakesPermanently(enabled: Boolean) {
        updateSyncable { putBoolean(KEY_KEEP_MISTAKES_PERMANENTLY, enabled) }
    }

    fun setAppMode(mode: AppMode) {
        update { putString(KEY_APP_MODE, mode.name) }
    }

    fun setNextSelectedBook(book: NextBookId) {
        update { putString(KEY_NEXT_SELECTED_BOOK, book.id) }
    }

    fun setNextOnboardingDone(done: Boolean) {
        update { putBoolean(KEY_NEXT_ONBOARDING_DONE, done) }
    }

    fun setNextEnglishUi(enabled: Boolean) {
        update { putBoolean(KEY_NEXT_ENGLISH_UI, enabled) }
    }

    fun setNextResponseTimerEnabled(enabled: Boolean) {
        update { putBoolean(KEY_NEXT_RESPONSE_TIMER, enabled) }
    }

    fun setNextSessionSize(size: Int) {
        update { putInt(KEY_NEXT_SESSION_SIZE, size.coerceIn(MIN_NEXT_SESSION_SIZE, MAX_NEXT_SESSION_SIZE)) }
    }

    fun setNextMeaningCefrLevels(levels: Set<NextCefrLevel>) {
        update { putString(KEY_NEXT_MEANING_CEFR, levels.sorted().joinToString(",") { it.code }) }
    }

    fun setNextFlashMastery(mastery: NextFlashMastery) {
        updateSyncable { putString(KEY_NEXT_FLASH_MASTERY, mastery.name) }
    }

    fun setNextSkipMastered(skip: Boolean) {
        updateSyncable { putBoolean(KEY_NEXT_SKIP_MASTERED, skip) }
    }

    fun exportSyncableSettingsJson(): JSONObject = exportSyncableJson()

    fun exportSyncableJson(): JSONObject {
        val settings = snapshot()
        return JSONObject().apply {
            put("dailyGoal", settings.dailyGoal)
            put("newQuota", settings.newQuota)
            put("reviewQuota", settings.reviewQuota)
            put("mistakeQuota", settings.mistakeQuota)
            put("examName", settings.examName)
            put("examDate", settings.examDate)
            put("accent", settings.accent.name)
            put("selfRatingEnabled", settings.selfRatingEnabled)
            put("varyDistractors", settings.varyDistractors)
            put("revealOptionMeanings", settings.revealOptionMeanings)
            put("themeMode", settings.themeMode.name)
            put("colorPalette", settings.colorPalette.name)
            put("knownBehavior", settings.knownBehavior.name)
            put("practiceOrder", settings.practiceOrder.name)
            put("featuredModes", JSONArray(settings.featuredModes.map { it.name }))
            put("keepMistakesPermanently", settings.keepMistakesPermanently)
            put("nextFlashMastery", settings.nextFlashMastery.name)
            put("nextSkipMastered", settings.nextSkipMastered)
        }
    }

    fun applySyncableSettingsJson(obj: JSONObject, updatedAt: Long, force: Boolean = false): Boolean =
        importSyncableJson(obj, updatedAt, force)

    @Synchronized
    fun importSyncableJson(obj: JSONObject, updatedAt: Long, force: Boolean = false): Boolean {
        val localUpdatedAt = snapshot().settingsUpdatedAt
        if (!force && updatedAt > 0L && updatedAt <= localUpdatedAt) return false
        if (!force && updatedAt <= 0L && localUpdatedAt > 0L) return false

        fun number(key: String) = (obj.opt(key) as? Number)?.toString()?.toLongOrNull()
        fun quota(key: String) = number(key)?.coerceIn(MIN_QUOTA.toLong(), MAX_QUOTA.toLong())?.toInt()

        val dailyGoal = number("dailyGoal")?.coerceIn(MIN_GOAL.toLong(), MAX_GOAL.toLong())?.toInt()
        val newQuota = quota("newQuota")
        val reviewQuota = quota("reviewQuota")
        val mistakeQuota = quota("mistakeQuota")
        val examName = (obj.opt("examName") as? String)?.trim()
        val examDate = number("examDate")
        val accent = Accent.entries.find { it.name == obj.opt("accent") }
        val selfRatingEnabled = obj.opt("selfRatingEnabled") as? Boolean
        val varyDistractors = obj.opt("varyDistractors") as? Boolean
        val revealOptionMeanings = obj.opt("revealOptionMeanings") as? Boolean
        val themeMode = ThemeMode.entries.find { it.name == obj.opt("themeMode") }
        val colorPalette = ColorSchemePreset.entries.find { it.name == obj.opt("colorPalette") }
        val knownBehavior = KnownBehavior.entries.find { it.name == obj.opt("knownBehavior") }
        val practiceOrder = PracticeOrder.entries.find { it.name == obj.opt("practiceOrder") }
        val featuredModes = obj.optJSONArray("featuredModes")?.let { array ->
            (0 until array.length()).mapNotNull { i ->
                PracticeMode.entries.find { it.name == array.opt(i) }
            }.distinct().takeIf { it.isNotEmpty() }
        }
        val keepMistakesPermanently = obj.opt("keepMistakesPermanently") as? Boolean
        val nextFlashMastery = NextFlashMastery.entries.find { it.name == obj.opt("nextFlashMastery") }
        val nextSkipMastered = obj.opt("nextSkipMastered") as? Boolean

        val hasAnyValid = dailyGoal != null || newQuota != null || reviewQuota != null ||
            mistakeQuota != null || examName != null || examDate != null || accent != null ||
            selfRatingEnabled != null || varyDistractors != null || revealOptionMeanings != null ||
            themeMode != null || colorPalette != null || knownBehavior != null ||
            practiceOrder != null || featuredModes != null || keepMistakesPermanently != null ||
            nextFlashMastery != null || nextSkipMastered != null
        if (!hasAnyValid) return false

        update {
            dailyGoal?.let { putInt(KEY_GOAL, it) }
            newQuota?.let { putInt(KEY_NEW_QUOTA, it) }
            reviewQuota?.let { putInt(KEY_REVIEW_QUOTA, it) }
            mistakeQuota?.let { putInt(KEY_MISTAKE_QUOTA, it) }
            examName?.let { putString(KEY_EXAM_NAME, it) }
            examDate?.let { putLong(KEY_EXAM_DATE, it) }
            accent?.let { putString(KEY_ACCENT, it.name) }
            selfRatingEnabled?.let { putBoolean(KEY_SELF_RATE, it) }
            varyDistractors?.let { putBoolean(KEY_VARY, it) }
            revealOptionMeanings?.let { putBoolean(KEY_REVEAL, it) }
            themeMode?.let { putString(KEY_THEME, it.name) }
            colorPalette?.let { putString(KEY_COLOR_PALETTE, it.name) }
            knownBehavior?.let { putString(KEY_KNOWN_BEHAVIOR, it.name) }
            practiceOrder?.let { putString(KEY_PRACTICE_ORDER, it.name) }
            featuredModes?.let { putString(KEY_FEATURED_MODES, it.joinToString(",") { m -> m.name }) }
            keepMistakesPermanently?.let { putBoolean(KEY_KEEP_MISTAKES_PERMANENTLY, it) }
            nextFlashMastery?.let { putString(KEY_NEXT_FLASH_MASTERY, it.name) }
            nextSkipMastered?.let { putBoolean(KEY_NEXT_SKIP_MASTERED, it) }
            putLong(KEY_SYNC_SETTINGS_UPDATED_AT, if (updatedAt > 0L) updatedAt else nextMonotonicTimestamp(localUpdatedAt))
        }
        return true
    }

    private fun nextMonotonicTimestamp(previous: Long): Long {
        val now = System.currentTimeMillis()
        if (now > previous) return now
        return if (previous < Long.MAX_VALUE) previous + 1L else Long.MAX_VALUE
    }

    @Synchronized
    private fun updateSyncable(block: SharedPreferences.Editor.() -> Unit) {
        val nextAt = nextMonotonicTimestamp(snapshot().settingsUpdatedAt)
        update {
            block()
            putLong(KEY_SYNC_SETTINGS_UPDATED_AT, nextAt)
        }
    }

    @Synchronized
    private fun update(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = readSnapshot()
    }

    private fun readSnapshot(): SettingsSnapshot {
        val rateRaw = prefs.getFloat(KEY_SPEECH_RATE, 1.0f)
        val safeRate = SPEECH_RATES.firstOrNull { kotlin.math.abs(it - rateRaw) < 0.01f } ?: 1.0f
        val accent = when (prefs.getString(KEY_ACCENT, null)) {
            Accent.UK.name -> Accent.UK
            else -> Accent.US
        }
        val theme = prefs.getString(KEY_THEME, null)
            ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val palette = prefs.getString(KEY_COLOR_PALETTE, null)
            ?.let { raw -> runCatching { ColorSchemePreset.valueOf(raw) }.getOrNull() }
            ?: ColorSchemePreset.INDIGO_MIST
        val knownBehavior = prefs.getString(KEY_KNOWN_BEHAVIOR, null)
            ?.let { raw -> runCatching { KnownBehavior.valueOf(raw) }.getOrNull() }
            ?: KnownBehavior.ENTER_REVIEW
        val practiceOrder = prefs.getString(KEY_PRACTICE_ORDER, null)
            ?.let { raw -> runCatching { PracticeOrder.valueOf(raw) }.getOrNull() }
            ?: PracticeOrder.SHUFFLE
        val featuredModes = prefs.getString(KEY_FEATURED_MODES, null)
            ?.split(',')
            ?.mapNotNull { token -> runCatching { PracticeMode.valueOf(token.trim()) }.getOrNull() }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_FEATURED_MODES
        val parseUrl = prefs.getString(KEY_SMART_URL, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.SMART_PARSE_URL

        return SettingsSnapshot(
            dailyGoal = prefs.getInt(KEY_GOAL, DEFAULT_GOAL).coerceIn(MIN_GOAL, MAX_GOAL),
            ttsEnabled = prefs.getBoolean(KEY_TTS, true),
            offlineTtsEnabled = prefs.getBoolean(KEY_OFFLINE_TTS, false),
            smartParseUrl = parseUrl,
            reminderEnabled = prefs.getBoolean(KEY_REMINDER, false),
            reminderHour = prefs.getInt(KEY_REMINDER_HOUR, DEFAULT_REMINDER_HOUR).coerceIn(0, 23),
            exampleAiEnabled = prefs.getBoolean(KEY_EXAMPLE_AI, false),
            selectedBookId = prefs.getLong(KEY_BOOK, -1L),
            accent = accent,
            speechRate = safeRate,
            selfRatingEnabled = prefs.getBoolean(KEY_SELF_RATE, false),
            newQuota = prefs.getInt(KEY_NEW_QUOTA, DEFAULT_NEW_QUOTA).coerceIn(MIN_QUOTA, MAX_QUOTA),
            reviewQuota = prefs.getInt(KEY_REVIEW_QUOTA, DEFAULT_REVIEW_QUOTA).coerceIn(MIN_QUOTA, MAX_QUOTA),
            mistakeQuota = prefs.getInt(KEY_MISTAKE_QUOTA, DEFAULT_MISTAKE_QUOTA).coerceIn(MIN_QUOTA, MAX_QUOTA),
            examName = prefs.getString(KEY_EXAM_NAME, "").orEmpty().trim(),
            examDate = prefs.getLong(KEY_EXAM_DATE, 0L),
            varyDistractors = prefs.getBoolean(KEY_VARY, true),
            revealOptionMeanings = prefs.getBoolean(KEY_REVEAL, false),
            themeMode = theme,
            colorPalette = palette,
            autoBackupEnabled = prefs.getBoolean(KEY_AUTO_BACKUP, true),
            backupIntervalHours = prefs.getInt(KEY_BACKUP_INTERVAL, DEFAULT_BACKUP_INTERVAL)
                .coerceIn(0, MAX_BACKUP_INTERVAL),
            backupKeepCount = prefs.getInt(KEY_BACKUP_KEEP, DEFAULT_BACKUP_KEEP)
                .coerceIn(MIN_BACKUP_KEEP, MAX_BACKUP_KEEP),
            knownBehavior = knownBehavior,
            practiceOrder = practiceOrder,
            featuredModes = featuredModes,
            keepMistakesPermanently = prefs.getBoolean(KEY_KEEP_MISTAKES_PERMANENTLY, false),
            settingsUpdatedAt = prefs.getLong(KEY_SYNC_SETTINGS_UPDATED_AT, 0L),
            appMode = AppMode.entries.find { it.name == prefs.getString(KEY_APP_MODE, null) }
                ?: AppMode.STANDARD,
            nextSelectedBook = NextBookId.fromId(prefs.getString(KEY_NEXT_SELECTED_BOOK, null)),
            nextOnboardingDone = prefs.getBoolean(KEY_NEXT_ONBOARDING_DONE, false),
            nextEnglishUi = prefs.getBoolean(KEY_NEXT_ENGLISH_UI, false),
            nextResponseTimerEnabled = prefs.getBoolean(KEY_NEXT_RESPONSE_TIMER, false),
            nextSessionSize = prefs.getInt(KEY_NEXT_SESSION_SIZE, DEFAULT_NEXT_SESSION_SIZE)
                .coerceIn(MIN_NEXT_SESSION_SIZE, MAX_NEXT_SESSION_SIZE),
            nextFlashMastery = NextFlashMastery.entries.find { it.name == prefs.getString(KEY_NEXT_FLASH_MASTERY, null) }
                ?: NextFlashMastery.LEVEL_UP,
            nextSkipMastered = prefs.getBoolean(KEY_NEXT_SKIP_MASTERED, false),
            nextMeaningCefrLevels = prefs.getString(KEY_NEXT_MEANING_CEFR, null).orEmpty()
                .split(',').mapNotNull { NextCefrLevel.fromCode(it) }.toSet(),
        )
    }

    companion object {
        const val PREFS = "worddrill_settings"
        const val DEFAULT_NEXT_SESSION_SIZE = 10
        const val MIN_NEXT_SESSION_SIZE = 5
        const val MAX_NEXT_SESSION_SIZE = 50
        val NEXT_SESSION_SIZE_OPTIONS = listOf(10, 20, 30, 50)
        private const val KEY_NEXT_SESSION_SIZE = "next_session_size"
        private const val KEY_SYNC_SETTINGS_UPDATED_AT = "sync_settings_updated_at"
        private const val KEY_APP_MODE = "app_mode"
        private const val KEY_NEXT_SELECTED_BOOK = "next_selected_book"
        private const val KEY_NEXT_ONBOARDING_DONE = "next_onboarding_done"
        private const val KEY_NEXT_ENGLISH_UI = "next_english_ui"
        private const val KEY_NEXT_RESPONSE_TIMER = "next_response_timer_enabled"
        private const val KEY_NEXT_FLASH_MASTERY = "next_flash_mastery"
        private const val KEY_NEXT_SKIP_MASTERED = "next_skip_mastered"
        private const val KEY_NEXT_MEANING_CEFR = "next_meaning_cefr_levels"
        private const val KEY_GOAL = "daily_goal"
        private const val KEY_TTS = "tts_enabled"
        private const val KEY_OFFLINE_TTS = "tts_offline"
        private const val KEY_SMART_URL = "smart_parse_url"
        private const val KEY_REMINDER = "review_reminder"
        private const val KEY_REMINDER_HOUR = "review_reminder_hour"
        private const val KEY_EXAMPLE_AI = "example_ai_enabled"
        private const val KEY_BOOK = "selected_book"
        private const val KEY_ACCENT = "accent"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_SELF_RATE = "self_rating"
        private const val KEY_NEW_QUOTA = "quota_new"
        private const val KEY_REVIEW_QUOTA = "quota_review"
        private const val KEY_MISTAKE_QUOTA = "quota_mistake"
        private const val KEY_EXAM_NAME = "exam_name"
        private const val KEY_EXAM_DATE = "exam_date"
        private const val KEY_VARY = "vary_distractors"
        private const val KEY_REVEAL = "reveal_option_meanings"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_COLOR_PALETTE = "color_palette"
        private const val KEY_AUTO_BACKUP = "auto_backup"
        private const val KEY_BACKUP_INTERVAL = "backup_interval_hours"
        private const val KEY_BACKUP_KEEP = "backup_keep"
        private const val KEY_KNOWN_BEHAVIOR = "known_behavior"
        private const val KEY_PRACTICE_ORDER = "practice_order"
        private const val KEY_FEATURED_MODES = "featured_modes"
        private const val KEY_KEEP_MISTAKES_PERMANENTLY = "keep_mistakes_permanently"

        val DEFAULT_FEATURED_MODES: List<PracticeMode> = listOf(
            PracticeMode.FLASHCARD,
            PracticeMode.CONFUSABLE,
            PracticeMode.PHRASE_DISTINCTION,
            PracticeMode.RARE_MEANING,
            PracticeMode.EN_ZH,
            PracticeMode.ZH_EN_SPELL,
        )

        const val DEFAULT_GOAL = 30
        const val MIN_GOAL = 5
        const val MAX_GOAL = 200
        const val DEFAULT_REMINDER_HOUR = 20
        val SPEECH_RATES = floatArrayOf(0.75f, 1.0f, 1.25f)
        const val DEFAULT_NEW_QUOTA = 20
        const val DEFAULT_REVIEW_QUOTA = 30
        const val DEFAULT_MISTAKE_QUOTA = 10
        const val MIN_QUOTA = 0
        const val MAX_QUOTA = 100
        const val DEFAULT_BACKUP_INTERVAL = 6
        const val MAX_BACKUP_INTERVAL = 168
        const val DEFAULT_BACKUP_KEEP = 3
        const val MIN_BACKUP_KEEP = 1
        const val MAX_BACKUP_KEEP = 50
    }
}
