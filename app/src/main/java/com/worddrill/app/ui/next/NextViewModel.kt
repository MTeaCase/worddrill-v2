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
import com.worddrill.app.domain.next.NextDays
import com.worddrill.app.domain.next.NextLearningSnapshot
import com.worddrill.app.domain.next.NextPlanner
import com.worddrill.app.domain.next.NextPracticeMode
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

enum class NextLibraryFilter(val label: String) {
    ALL("全部"),
    FAVORITES("收藏"),
    MISTAKES("错题"),
    MASTERED("已掌握"),
    RARE("僻义"),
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
    val isPlanningSession: Boolean = false,
    val bookId: NextBookId = NextBookId.GAOKAO_3500,
    val catalog: NextCatalog? = null,
    val errorMessage: String? = null,
    val snapshot: NextLearningSnapshot = NextLearningSnapshot(emptyMap(), emptySet(), emptyList()),
    val query: String = "",
    val filter: NextLibraryFilter = NextLibraryFilter.ALL,
    val filteredWords: List<NextWord> = emptyList(),
    val dueSenses: List<NextSense> = emptyList(),
    val newSenseCount: Int = 0,
    val mistakeSenses: List<NextSense> = emptyList(),
    val masteredSenseCount: Int = 0,
    val learningSenseCount: Int = 0,
    val nextDueDay: String? = null,
    val todayCount: Int = 0,
    val weekTotal: Int = 0,
    val weekObjective: Int = 0,
    val weekCorrect: Int = 0,
    val levelCounts: List<Int> = List(NextScheduler.intervals.size) { 0 },
    val activeSession: NextActiveSession? = null,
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

    fun refresh() {
        refreshJob?.cancel()
        searchJob?.cancel()
        refreshJob = viewModelScope.launch {
            val snap = settingsStore.snapshot()
            val bookId = snap.nextSelectedBook
            val skipMastered = snap.nextSkipMastered
            val switchingBook = _uiState.value.catalog?.bookId != bookId
            if (switchingBook) {
                _uiState.update {
                    it.copy(
                        loading = true,
                        bookId = bookId,
                        catalog = null,
                        errorMessage = null,
                        filteredWords = emptyList(),
                        dueSenses = emptyList(),
                        newSenseCount = 0,
                        mistakeSenses = emptyList(),
                        masteredSenseCount = 0,
                        learningSenseCount = 0,
                        nextDueDay = null,
                        levelCounts = List(NextScheduler.intervals.size) { 0 },
                    )
                }
            }
            val catalogResult = nextRepo.loadCatalog(bookId)
            val today = NextDays.todayIso()
            val learning = runCatching {
                nextRepo.loadLearningSnapshot(today, recentDays = 7)
            }.getOrElse {
                _uiState.value.snapshot
            }

            catalogResult.fold(
                onSuccess = { catalog ->
                    val curQuery = _uiState.value.query
                    val curFilter = _uiState.value.filter
                    val computed = withContext(Dispatchers.Default) {
                        val planner = NextPlanner(catalog, skipMastered = skipMastered)
                        val due = planner.due(learning.progress, today)
                        val newCount = planner.newSenses(learning.progress).size
                        val mistakes = planner.mistakes(learning.progress)
                        val nextDue = planner.nextDueDay(learning.progress)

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
                        val weekTotal = learning.recentDays.sumOf { it.total }
                        val weekObjective = learning.recentDays.sumOf { it.objective }
                        val weekCorrect = learning.recentDays.sumOf { it.correct }
                        val filtered = applyFilter(catalog, learning, curQuery, curFilter)

                        _uiState.value.copy(
                            loading = false,
                            bookId = bookId,
                            catalog = catalog,
                            errorMessage = null,
                            snapshot = learning,
                            filteredWords = filtered,
                            dueSenses = due,
                            newSenseCount = newCount,
                            mistakeSenses = mistakes,
                            masteredSenseCount = mastered,
                            learningSenseCount = learningCount,
                            nextDueDay = nextDue,
                            todayCount = todayCount,
                            weekTotal = weekTotal,
                            weekObjective = weekObjective,
                            weekCorrect = weekCorrect,
                            levelCounts = levelBuckets.toList(),
                        )
                    }
                    _uiState.value = computed
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            bookId = bookId,
                            catalog = null,
                            errorMessage = err.message?.takeIf { m -> m.isNotBlank() }
                                ?: "Next 词库加载失败，请检查资源完整性",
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
        if (settingsStore.snapshot().nextSelectedBook == bookId && _uiState.value.catalog?.bookId == bookId) return
        settingsStore.setNextSelectedBook(bookId)
        refresh()
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
        val catalog = _uiState.value.catalog ?: return
        val snapshot = _uiState.value.snapshot
        val filter = _uiState.value.filter
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(140)
            val filtered = withContext(Dispatchers.Default) {
                applyFilter(catalog, snapshot, query, filter)
            }
            _uiState.update { it.copy(filteredWords = filtered) }
        }
    }

    fun updateFilter(filter: NextLibraryFilter) {
        _uiState.update { it.copy(filter = filter) }
        val catalog = _uiState.value.catalog ?: return
        val snapshot = _uiState.value.snapshot
        val query = _uiState.value.query
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val filtered = withContext(Dispatchers.Default) {
                applyFilter(catalog, snapshot, query, filter)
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
                NextPlanner(catalog = catalog, skipMastered = snap.nextSkipMastered).plan(
                    mode = mode,
                    states = learning.progress,
                    today = today,
                    onlySenseId = onlySenseId,
                    limit = limit,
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

    private fun applyFilter(
        catalog: NextCatalog,
        snapshot: NextLearningSnapshot,
        query: String,
        filter: NextLibraryFilter,
    ): List<NextWord> {
        val base = catalog.search(query)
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
