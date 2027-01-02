package com.worddrill.app.ui.next

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.data.repo.NextRepository
import com.worddrill.app.di.AppContainer
import com.worddrill.app.domain.next.NextBookId
import com.worddrill.app.domain.next.NextCard
import com.worddrill.app.domain.next.NextCatalog
import com.worddrill.app.domain.next.NextCefrLevel
import com.worddrill.app.domain.next.NextDayCount
import com.worddrill.app.domain.next.NextDays
import com.worddrill.app.domain.next.NextLearningSnapshot
import com.worddrill.app.domain.next.NextPlanner
import com.worddrill.app.domain.next.NextPracticeMode
import com.worddrill.app.domain.next.NextProgress
import com.worddrill.app.domain.next.NextScheduler
import com.worddrill.app.domain.next.NextSense
import com.worddrill.app.domain.next.NextWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class NextLibraryFilter(val label: String, val labelEn: String) {
    ALL("全部", "All"),
    FAVORITES("收藏", "Favorites"),
    MISTAKES("错题", "Mistakes"),
    MASTERED("已掌握", "Mastered"),
    RARE("僻义", "Rare");

    fun labelFor(en: Boolean): String = if (en) labelEn else label
}

@Immutable
data class NextActiveSession(
    val mode: NextPracticeMode,
    val onlySenseId: String?,
    val cards: List<NextCard>,
)

@Immutable
data class NextUiState(
    val loading: Boolean = true,
    val isSwitchingBook: Boolean = false,
    val isPlanningSession: Boolean = false,
    val bookId: NextBookId = NextBookId.GAOKAO_3500,
    val catalog: NextCatalog? = null,
    val lookupCatalogs: List<NextCatalog> = emptyList(),
    val errorMessage: String? = null,
    val snapshot: NextLearningSnapshot = NextLearningSnapshot(emptyMap(), emptySet(), emptyList()),
    val query: String = "",
    val filter: NextLibraryFilter = NextLibraryFilter.ALL,
    val libraryCefrLevels: Set<NextCefrLevel> = emptySet(),
    val libraryCefrWordCounts: Map<NextCefrLevel, Int> = emptyMap(),
    val filteredWords: List<NextWord> = emptyList(),
    val dueSenses: List<NextSense> = emptyList(),
    val newSenseCount: Int = 0,
    val mistakeSenses: List<NextSense> = emptyList(),
    val learnedSenses: List<NextSense> = emptyList(),
    val starredWords: List<NextWord> = emptyList(),
    val masteredSenseCount: Int = 0,
    val learningSenseCount: Int = 0,
    val nextDueDay: String? = null,
    val todayCount: Int = 0,
    val weekTotal: Int = 0,
    val weekObjective: Int = 0,
    val weekCorrect: Int = 0,
    val heatmapDays: List<NextDayCount> = emptyList(),
    val heatmapTotal: Int = 0,
    val activeDays: Int = 0,
    val streakDays: Int = 0,
    val levelCounts: List<Int> = List(NextScheduler.intervals.size) { 0 },
    val activeSession: NextActiveSession? = null,
    val meaningCefrLevels: Set<NextCefrLevel> = emptySet(),
    val cefrWordCounts: Map<NextCefrLevel, Int> = emptyMap(),
) {
    val weekAccuracyPercent: Int
        get() = if (weekObjective > 0) (weekCorrect * 100 / weekObjective) else 0
}

class NextViewModel(
    private val settingsStore: SettingsStore,
    private val nextRepo: NextRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NextUiState())
    val uiState: StateFlow<NextUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var searchJob: Job? = null
    private var preloadJob: Job? = null

    private fun buildLookupCatalogs(primary: NextCatalog): List<NextCatalog> =
        buildList {
            add(primary)
            NextBookId.entries.forEach { id ->
                if (id != primary.bookId) {
                    nextRepo.cachedCatalog(id)?.let { add(it) }
                }
            }
        }

    private fun preloadOtherCatalogs() {
        if (preloadJob?.isActive == true) return
        val missing = NextBookId.entries.filter { nextRepo.cachedCatalog(it) == null }
        if (missing.isEmpty()) return
        preloadJob = viewModelScope.launch {
            var loadedAny = false
            for (book in missing) {
                if (nextRepo.loadCatalog(book).isSuccess) {
                    loadedAny = true
                }
            }
            if (loadedAny) {
                _uiState.update { state ->
                    val primary = state.catalog ?: return@update state
                    state.copy(lookupCatalogs = buildLookupCatalogs(primary))
                }
            }
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        searchJob?.cancel()
        refreshJob = viewModelScope.launch {
            val snap = settingsStore.snapshot()
            val bookId = snap.nextSelectedBook
            val skipMastered = snap.nextSkipMastered
            _uiState.update { it.copy(meaningCefrLevels = snap.nextMeaningCefrLevels) }
            val cached = nextRepo.cachedCatalog(bookId)
            val switchingBook = _uiState.value.catalog?.bookId != bookId
            if (switchingBook && cached == null) {
                _uiState.update {
                    it.copy(
                        loading = it.catalog == null,
                        isSwitchingBook = it.catalog != null,
                        bookId = bookId,
                        errorMessage = null,
                    )
                }
            }
            val catalogResult = if (cached != null) Result.success(cached) else nextRepo.loadCatalog(bookId)
            val today = NextDays.todayIso()
            val learning = runCatching {
                nextRepo.loadLearningSnapshot(today, recentDays = 182)
            }.getOrElse {
                _uiState.value.snapshot
            }

            catalogResult.fold(
                onSuccess = { catalog ->
                    val curQuery = _uiState.value.query
                    val curFilter = _uiState.value.filter
                    val curLibCefr = _uiState.value.libraryCefrLevels
                    class RefreshStats(
                        val due: List<NextSense>,
                        val newCount: Int,
                        val mistakes: List<NextSense>,
                        val nextDue: String?,
                        val levelBuckets: List<Int>,
                        val mastered: Int,
                        val learningCount: Int,
                        val todayCount: Int,
                        val weekTotal: Int,
                        val weekObjective: Int,
                        val weekCorrect: Int,
                        val heatmapTotal: Int,
                        val activeDays: Int,
                        val streakDays: Int,
                        val learned: List<NextSense>,
                        val starred: List<NextWord>,
                        val initialFiltered: List<NextWord>,
                        val bookCefrCounts: Map<NextCefrLevel, Int>,
                        val cefrCounts: Map<NextCefrLevel, Int>,
                    )
                    val computed = withContext(Dispatchers.Default) {
                        val planner = NextPlanner(
                            catalog = catalog,
                            skipMastered = skipMastered,
                            cefrLevels = snap.nextMeaningCefrLevels,
                        )
                        val due = planner.due(learning.progress, today)
                        val newCount = planner.newSenses(learning.progress).size
                        val mistakes = planner.mistakes(learning.progress)
                        val nextDue = planner.nextDueDay(learning.progress)

                        val bookCefrCounts = computeBookCefrCounts(catalog)
                        val cefrCounts = nextRepo.loadGlobalCefrCounts().ifEmpty { bookCefrCounts }

                        val levelBuckets = IntArray(NextScheduler.intervals.size)
                        var mastered = 0
                        var learningCount = 0
                        for (sense in catalog.senses) {
                            val p = learning.progress[sense.id] ?: continue
                            val lv = p.level.coerceIn(0, NextScheduler.masteredLevel)
                            levelBuckets[lv]++
                            if (lv == NextScheduler.masteredLevel) mastered++ else learningCount++
                        }

                        val todayCount = learning.recentDays.lastOrNull { it.day == today }?.total ?: 0
                        val weekSlice = learning.recentDays.takeLast(7)
                        val weekTotal = weekSlice.sumOf { it.total }
                        val weekObjective = weekSlice.sumOf { it.objective }
                        val weekCorrect = weekSlice.sumOf { it.correct }
                        val heatmapTotal = learning.recentDays.sumOf { it.total }
                        val activeDays = learning.recentDays.count { it.total > 0 }
                        val streakDays = computeStreakDays(learning.recentDays)
                        val learned = catalog.senses
                            .filter { learning.progress[it.id] != null }
                            .sortedByDescending { learning.progress[it.id]?.updatedAt ?: 0L }
                        val starred = catalog.words.filter { it.id in learning.favorites }
                        val filtered = applyFilter(catalog, learning, curQuery, curFilter, curLibCefr)

                        RefreshStats(
                            due = due,
                            newCount = newCount,
                            mistakes = mistakes,
                            nextDue = nextDue,
                            levelBuckets = levelBuckets.toList(),
                            mastered = mastered,
                            learningCount = learningCount,
                            todayCount = todayCount,
                            weekTotal = weekTotal,
                            weekObjective = weekObjective,
                            weekCorrect = weekCorrect,
                            heatmapTotal = heatmapTotal,
                            activeDays = activeDays,
                            streakDays = streakDays,
                            learned = learned,
                            starred = starred,
                            initialFiltered = filtered,
                            bookCefrCounts = bookCefrCounts,
                            cefrCounts = cefrCounts,
                        )
                    }
                    searchJob?.cancel()
                    var needRecomputeFilter = false
                    // Apply onto the latest state inside update{} so concurrent session/search/filter edits are never clobbered.
                    _uiState.update { latest ->
                        val filterChanged = latest.query != curQuery ||
                            latest.filter != curFilter ||
                            latest.libraryCefrLevels != curLibCefr
                        if (filterChanged) needRecomputeFilter = true
                        latest.copy(
                            loading = false,
                            isSwitchingBook = false,
                            bookId = bookId,
                            catalog = catalog,
                            lookupCatalogs = buildLookupCatalogs(catalog),
                            errorMessage = null,
                            snapshot = learning,
                            libraryCefrWordCounts = computed.bookCefrCounts,
                            filteredWords = if (filterChanged) latest.filteredWords else computed.initialFiltered,
                            dueSenses = computed.due,
                            newSenseCount = computed.newCount,
                            mistakeSenses = computed.mistakes,
                            learnedSenses = computed.learned,
                            starredWords = computed.starred,
                            masteredSenseCount = computed.mastered,
                            learningSenseCount = computed.learningCount,
                            nextDueDay = computed.nextDue,
                            todayCount = computed.todayCount,
                            weekTotal = computed.weekTotal,
                            weekObjective = computed.weekObjective,
                            weekCorrect = computed.weekCorrect,
                            heatmapDays = learning.recentDays,
                            heatmapTotal = computed.heatmapTotal,
                            activeDays = computed.activeDays,
                            streakDays = computed.streakDays,
                            levelCounts = computed.levelBuckets,
                            cefrWordCounts = computed.cefrCounts,
                        )
                    }
                    if (needRecomputeFilter) {
                        val latest = _uiState.value
                        updateFilter(latest.filter)
                    }
                    preloadOtherCatalogs()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            isSwitchingBook = false,
                            bookId = bookId,
                            catalog = null,
                            cefrWordCounts = emptyMap(),
                            errorMessage = err.message?.takeIf { m -> m.isNotBlank() }
                                ?: if (snap.nextEnglishUi) {
                                    "Failed to load Next dictionary. Please check app assets."
                                } else {
                                    "Next 词库加载失败，请检查资源完整性"
                                },
                            snapshot = learning,
                            filteredWords = emptyList(),
                            dueSenses = emptyList(),
                            newSenseCount = 0,
                            mistakeSenses = emptyList(),
                            masteredSenseCount = 0,
                            learningSenseCount = 0,
                            nextDueDay = null,
                            todayCount = 0,
                            weekTotal = 0,
                            weekObjective = 0,
                            weekCorrect = 0,
                            levelCounts = List(NextScheduler.intervals.size) { 0 },
                        )
                    }
                },
            )
        }
    }

    fun selectBook(bookId: NextBookId) {
        if (settingsStore.snapshot().nextSelectedBook == bookId) {
            if (_uiState.value.catalog?.bookId != bookId) refresh()
            return
        }
        settingsStore.setNextSelectedBook(bookId)
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
        val catalog = _uiState.value.catalog ?: return
        val snapshot = _uiState.value.snapshot
        val filter = _uiState.value.filter
        val cefrLevels = _uiState.value.libraryCefrLevels
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(140)
            val filtered = withContext(Dispatchers.Default) {
                applyFilter(catalog, snapshot, query, filter, cefrLevels)
            }
            _uiState.update { it.copy(filteredWords = filtered) }
        }
    }

    fun updateFilter(filter: NextLibraryFilter) {
        _uiState.update { it.copy(filter = filter) }
        val catalog = _uiState.value.catalog ?: return
        val snapshot = _uiState.value.snapshot
        val query = _uiState.value.query
        val cefrLevels = _uiState.value.libraryCefrLevels
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val filtered = withContext(Dispatchers.Default) {
                applyFilter(catalog, snapshot, query, filter, cefrLevels)
            }
            _uiState.update { it.copy(filteredWords = filtered) }
        }
    }

    fun setLibraryCefrLevels(levels: Set<NextCefrLevel>) {
        _uiState.update { it.copy(libraryCefrLevels = levels) }
        val catalog = _uiState.value.catalog ?: return
        val snapshot = _uiState.value.snapshot
        val query = _uiState.value.query
        val filter = _uiState.value.filter
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val filtered = withContext(Dispatchers.Default) {
                applyFilter(catalog, snapshot, query, filter, levels)
            }
            _uiState.update { it.copy(filteredWords = filtered) }
        }
    }

    fun toggleFavorite(wordId: String) {
        viewModelScope.launch {
            runCatching { nextRepo.toggleFavorite(wordId) }
            refresh()
        }
    }

    fun setManualLevel(senseId: String, level: Int) {
        viewModelScope.launch {
            runCatching { nextRepo.setManualLevel(senseId, level) }
            refresh()
        }
    }

    fun removeMistake(senseId: String, onRemoved: (NextProgress?) -> Unit = {}) {
        viewModelScope.launch {
            val previous = runCatching { nextRepo.removeMistake(senseId) }.getOrNull()
            refresh()
            onRemoved(previous)
        }
    }

    fun restoreMistake(previous: NextProgress) {
        viewModelScope.launch {
            runCatching { nextRepo.restoreMistake(previous) }
            refresh()
        }
    }

    fun clearMistakes(senseIds: List<String>, onCleared: (List<NextProgress>) -> Unit = {}) {
        viewModelScope.launch {
            val prevRows = runCatching { nextRepo.clearMistakes(senseIds) }.getOrDefault(emptyList())
            refresh()
            onCleared(prevRows)
        }
    }

    fun restoreMistakes(rows: List<NextProgress>) {
        viewModelScope.launch {
            runCatching { nextRepo.restoreMistakes(rows) }
            refresh()
        }
    }

    fun setMeaningCefrLevels(levels: Set<NextCefrLevel>) {
        settingsStore.setNextMeaningCefrLevels(levels)
        _uiState.update { it.copy(meaningCefrLevels = levels) }
        refresh()
    }

    suspend fun startSession(
        mode: NextPracticeMode,
        onlySenseId: String? = null,
        limit: Int = 10,
    ): List<NextCard>? {
        if (_uiState.value.isPlanningSession) return null
        _uiState.update { it.copy(isPlanningSession = true) }
        return try {
            val snap = settingsStore.snapshot()
            val catalog = _uiState.value.catalog?.takeIf { it.bookId == snap.nextSelectedBook }
                ?: nextRepo.loadCatalog(snap.nextSelectedBook).getOrNull()
                ?: return emptyList()
            val today = NextDays.todayIso()
            val learning = runCatching { nextRepo.loadLearningSnapshot(today, recentDays = 7) }
                .getOrElse { _uiState.value.snapshot }
            val cards = withContext(Dispatchers.Default) {
                NextPlanner(
                    catalog = catalog,
                    skipMastered = snap.nextSkipMastered,
                    cefrLevels = snap.nextMeaningCefrLevels,
                ).plan(
                    mode = mode,
                    states = learning.progress,
                    today = today,
                    onlySenseId = onlySenseId,
                    limit = limit,
                    cefrLevels = snap.nextMeaningCefrLevels,
                )
            }
            if (cards.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        catalog = catalog,
                        snapshot = learning,
                        activeSession = NextActiveSession(mode, onlySenseId, cards),
                    )
                }
            }
            cards
        } finally {
            _uiState.update { it.copy(isPlanningSession = false) }
        }
    }

    fun clearActiveSession() {
        _uiState.update { it.copy(activeSession = null) }
    }

    fun startRetrySession(mode: NextPracticeMode, cards: List<NextCard>) {
        if (cards.isEmpty()) return
        val freshCards = cards.map { it.copy(attemptId = UUID.randomUUID().toString()) }
        _uiState.update { it.copy(activeSession = NextActiveSession(mode, null, freshCards)) }
    }

    private fun computeStreakDays(days: List<NextDayCount>): Int {
        if (days.isEmpty()) return 0
        var idx = days.lastIndex
        if (days[idx].total <= 0) idx--
        var streak = 0
        while (idx >= 0 && days[idx].total > 0) {
            streak++
            idx--
        }
        return streak
    }

    private fun computeBookCefrCounts(catalog: NextCatalog): Map<NextCefrLevel, Int> {
        val counts = NextCefrLevel.entries.associateWith { 0 }.toMutableMap()
        for (word in catalog.words) {
            val level = NextCefrLevel.fromCode(word.cefrLevel) ?: continue
            counts[level] = counts.getValue(level) + 1
        }
        return counts
    }

    private fun applyFilter(
        catalog: NextCatalog,
        snapshot: NextLearningSnapshot,
        query: String,
        filter: NextLibraryFilter,
        cefrLevels: Set<NextCefrLevel>,
    ): List<NextWord> {
        val searched = catalog.search(query)
        val base = if (cefrLevels.isEmpty()) {
            searched
        } else {
            searched.filter { NextCefrLevel.fromCode(it.cefrLevel) in cefrLevels }
        }
        return when (filter) {
            NextLibraryFilter.ALL -> base
            NextLibraryFilter.FAVORITES -> base.filter { it.id in snapshot.favorites }
            NextLibraryFilter.MISTAKES -> base.filter { w ->
                w.senses.any { snapshot.progress[it.id]?.mistakeActive == true }
            }
            NextLibraryFilter.MASTERED -> base.filter { w ->
                w.senses.any { snapshot.progress[it.id]?.level == NextScheduler.masteredLevel }
            }
            NextLibraryFilter.RARE -> base.filter { w -> w.senses.any { it.isRare } }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NextViewModel(
                settingsStore = container.settingsStore,
                nextRepo = container.nextRepository,
            ) as T
        }
    }
}
