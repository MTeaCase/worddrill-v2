package com.worddrill.app.util

import android.content.Context
import com.worddrill.app.WordDrillApp
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.ui.widget.Widgets
import kotlinx.coroutines.launch

object WidgetUpdater {

    const val PREFS = "widget_cache"
    const val KEY_TODAY = "today"
    const val KEY_GOAL = "goal"
    const val KEY_STREAK = "streak"
    const val KEY_DUE = "due"
    const val KEY_WORD = "word"
    const val KEY_WORD_MEANING = "word_meaning"
    const val KEY_WORD_PHONETIC = "word_phonetic"
    const val KEY_WORD_PHRASE = "word_phrase"

    fun refresh(context: Context) {
        val app = context.applicationContext as? WordDrillApp ?: return
        val container = app.container
        container.appScope.launch {
            runCatching { refreshSuspend(app) }
        }
    }

    suspend fun refreshSuspend(app: WordDrillApp) {
        val container = app.container
        val settings = container.settingsStore.snapshot()
        val summary = container.statsRepository.studySummary(7, settings.dailyGoal)
        val due = container.statsRepository.dueReviewCount()
        val bookId = settings.selectedBookId
            .takeIf { it > 0 }
            ?: container.wordBookRepository.books().firstOrNull()?.id
            ?: -1L
        val word = if (bookId > 0) {
            container.wordBookRepository.wordForDate(bookId)
        } else {
            container.wordBookRepository.randomWord()
        }
        val phonetic = word?.phonetic(settings.accent).orEmpty()
        val phrase = if (word?.hasPhrase == true) "${word.phraseEn}  ${word.phraseZh}".trim() else ""

        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_TODAY, summary.todayAnswered)
            .putInt(KEY_GOAL, summary.dailyGoal.coerceAtLeast(SettingsStore.MIN_GOAL))
            .putInt(KEY_STREAK, summary.streak)
            .putInt(KEY_DUE, due)
            .putString(KEY_WORD, word?.text.orEmpty())
            .putString(KEY_WORD_MEANING, word?.meaningWithPos.orEmpty())
            .putString(KEY_WORD_PHONETIC, phonetic)
            .putString(KEY_WORD_PHRASE, phrase)
            .apply()
        Widgets.updateAll(app)
    }
}
