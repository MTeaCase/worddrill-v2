package com.worddrill.app.ui.practice

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.data.repo.PhraseProgressRepository
import com.worddrill.app.data.repo.ReviewRepository
import com.worddrill.app.data.repo.StatsRepository
import com.worddrill.app.data.repo.WordBookRepository
import com.worddrill.app.di.AppContainer
import com.worddrill.app.di.AppDispatchers
import com.worddrill.app.domain.model.Accent
import com.worddrill.app.domain.model.AnswerRecord
import com.worddrill.app.domain.model.CollocationCategory
import com.worddrill.app.domain.model.KnownBehavior
import com.worddrill.app.domain.model.PhraseScope
import com.worddrill.app.domain.model.PhraseStatusFilter
import com.worddrill.app.domain.model.PracticeMode
import com.worddrill.app.domain.model.PracticeOrder
import com.worddrill.app.domain.model.Word
import com.worddrill.app.domain.model.WordFilter
import com.worddrill.app.domain.quiz.Confuse
import com.worddrill.app.domain.quiz.PracticeQueue
import com.worddrill.app.domain.quiz.QuizEngine
import com.worddrill.app.domain.quiz.QuizItem
import com.worddrill.app.domain.quiz.SpecialPracticeLoader
import com.worddrill.app.domain.scheduler.ReviewRating
import com.worddrill.app.domain.stats.AchievementDef
import com.worddrill.app.util.TtsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface PracticeLaunch {
    data class Standard(
        val bookId: Long,
        val mode: PracticeMode,
        val count: Int,
        val startOrd: Int,
        val endOrd: Int,
        val allowRepeat: Boolean,
        val filter: WordFilter = WordFilter.ALL,
        val order: PracticeOrder = PracticeOrder.SHUFFLE,
        val startLetter: Char? = null,
        val collocationCategory: CollocationCategory = CollocationCategory.ALL,
        val phraseScope: PhraseScope = PhraseScope.ALL,
        val phraseStatusFilter: PhraseStatusFilter = PhraseStatusFilter.ALL,
    ) : PracticeLaunch

    data class SpecificPhrases(
        val phraseKeys: List<String>,
        val mode: PracticeMode,
    ) : PracticeLaunch

    data class DailyPackLaunch(
        val bookId: Long,
        val mode: PracticeMode,
    ) : PracticeLaunch

    data class DueReview(
        val bookId: Long?,
        val mode: PracticeMode,
        val includeAll: Boolean = false,
    ) : PracticeLaunch

    data class SpecificWords(
        val wordIds: LongArray,
        val mode: PracticeMode,
        val preserveOrder: Boolean = false,
    ) : PracticeLaunch
}

data class PracticeSessionUiState(
    val loading: Boolean = true,
    val emptyMessage: String? = null,
    val preparingNext: Boolean = false,
    val currentItem: QuizItem? = null,
    val currentIndex: Int = 0,
    val totalPlanned: Int = 0,
    val answered: Boolean = false,
    val lastCorrect: Boolean = false,
    val selectedOption: Int = -1,
    val spellInput: String = "",
    val showHint: Boolean = false,
    val spellDiagnosis: String? = null,
    val selfRated: ReviewRating? = null,
    val lastElapsedMs: Long = 0L,
    val cardFlipped: Boolean = false,
    val confusedWord: Word? = null,
    val revealOptionMeanings: Boolean = false,
    val selfRatingEnabled: Boolean = false,
    val accent: Accent = Accent.US,
    val ttsEnabled: Boolean = true,
    val finished: Boolean = false,
    val records: List<AnswerRecord> = emptyList(),
    val newlyUnlocked: List<AchievementDef> = emptyList(),
    val snackMessage: String? = null,
    val undoCount: Int = 0,
    val cardRevision: Int = 0,
    val phraseReverseMode: Boolean = false,
) {
    val canUndo: Boolean get() = undoCount > 0
}

class PracticeSessionViewModel(
    private val appContext: Context,
    private val settingsStore: SettingsStore,
    private val bookRepo: WordBookRepository,
    private val phraseProgressRepo: PhraseProgressRepository,
    private val reviewRepo: ReviewRepository,
    private val statsRepo: StatsRepository,
    private val ttsManager: TtsManager,
    private val dispatchers: AppDispatchers,
    private val persistenceScope: CoroutineScope,
    private val onRefreshWidgets: () -> Unit = {},
    private val onSessionMutated: () -> Unit = {},
) : ViewModel() {

    private data class FlashcardUndoEntry(
        val previousIndex: Int,
        val item: QuizItem,
        val wasRemoved: Boolean,
        val addedRecord: Boolean,
        val snapshotJob: Deferred<ReviewRepository.WordProgressSnapshot?>? = null,
        val phraseJob: Deferred<PhraseProgressRepository.PhraseUndoSnapshot?>? = null,
    )

    private val _uiState = MutableStateFlow(PracticeSessionUiState())
    val uiState: StateFlow<PracticeSessionUiState> = _uiState.asStateFlow()

    private val queue = PracticeQueue()
    private val requeuedPhraseKeys = HashSet<String>()
    private var finishJob: Job? = null
    private var sessionGeneration = 0L
    private val requeuedIds = HashSet<Long>()
    private val records = mutableListOf<AnswerRecord>()
    private var sessionWordsByNorm: Map<String, Word> = emptyMap()
    private var itemShownAtMs = 0L
    private var buildJob: Job? = null
    private val undoStack = ArrayDeque<FlashcardUndoEntry>()
    private val pendingAnswerJobs = mutableListOf<Job>()

    private fun launchTrackedWrite(block: suspend () -> Unit) {
        launchTrackedAsync {
            block()
            Unit
        }
    }

    // 在应用级 persistenceScope 上按手势顺序串行提交，
    // 即使撤销后立即退出页面，排队中的写入与回滚也能完整落库。
    private fun <T> launchTrackedAsync(
        onFailure: (() -> Unit)? = null,
        block: suspend () -> T,
    ): Deferred<T?> {
        val previous = pendingAnswerJobs.lastOrNull()
        val deferred = persistenceScope.async(start = CoroutineStart.LAZY) {
            previous?.join()
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                onFailure?.let { withContext(dispatchers.main) { it() } }
                _uiState.update { it.copy(snackMessage = "保存学习进度失败，请稍后重试") }
                null
            }
        }
        pendingAnswerJobs.add(deferred)
        deferred.invokeOnCompletion { pendingAnswerJobs.remove(deferred) }
        deferred.start()
        return deferred
    }

    private fun pushUndo(entry: FlashcardUndoEntry) {
        undoStack.addLast(entry)
    }

    fun start(launch: PracticeLaunch) {
        sessionGeneration += 1L
        buildJob?.cancel()
        queue.reset(mutableListOf(), 0)
        finishJob?.cancel()
        requeuedPhraseKeys.clear()
        requeuedIds.clear()
        records.clear()
        undoStack.clear()

        val snap = settingsStore.snapshot()
        _uiState.value = PracticeSessionUiState(
            loading = true,
            revealOptionMeanings = snap.revealOptionMeanings,
            selfRatingEnabled = snap.selfRatingEnabled,
            accent = snap.accent,
            ttsEnabled = snap.ttsEnabled,
        )

        val launchMode = when (launch) {
            is PracticeLaunch.Standard -> launch.mode
            is PracticeLaunch.DailyPackLaunch -> launch.mode
            is PracticeLaunch.DueReview -> launch.mode
            is PracticeLaunch.SpecificWords -> launch.mode
            is PracticeLaunch.SpecificPhrases -> launch.mode
        }

        val isPhraseLaunch = launch is PracticeLaunch.SpecificPhrases ||
            (launch is PracticeLaunch.Standard && launch.mode.isPhraseMode)

        buildJob = viewModelScope.launch {
            if (isPhraseLaunch) {
                pendingAnswerJobs.toList().forEach { it.join() }
                val standard = launch as? PracticeLaunch.Standard
                val keys = (launch as? PracticeLaunch.SpecificPhrases)?.phraseKeys?.toSet()
                val count = keys?.size ?: standard?.count ?: (launch as? PracticeLaunch.SpecificWords)?.wordIds?.size ?: 20
                val status = standard?.phraseStatusFilter ?: PhraseStatusFilter.ALL
                val category = standard?.collocationCategory ?: CollocationCategory.ALL
                val scope = standard?.phraseScope ?: PhraseScope.ALL
                val progress = phraseProgressRepo.allProgress()
                val keep = snap.keepMistakesPermanently
                sessionWordsByNorm = emptyMap()
                val items = withContext(dispatchers.io) {
                    with(SpecialPracticeLoader) {
                        when (launchMode) {
                            PracticeMode.COLLOCATION -> buildCollocationQuizItems(
                                loadCollocations(appContext), count, category, status, progress, keep, keys,
                            )
                            PracticeMode.PHRASE_FLASHCARD -> buildPhraseFlashcardItems(
                                loadCollocations(appContext), loadPhraseGroups(appContext), count,
                                scope, category, status, progress, keep, keys,
                            )
                            PracticeMode.PHRASE_DISTINCTION -> buildPhraseQuizItems(
                                loadPhraseGroups(appContext), count, statusFilter = status,
                                progressMap = progress, keepMistakesPermanently = keep, onlyKeys = keys,
                            )
                            else -> emptyList()
                        }
                    }
                }
                if (items.isEmpty()) {
                    val message = when (status) {
                        PhraseStatusFilter.MISTAKES -> "当前筛选下暂无词组错题"
                        PhraseStatusFilter.STARRED -> "当前范围还没有收藏的词组或搭配"
                        PhraseStatusFilter.ALL -> "当前范围内没有可练的词组或搭配"
                    }
                    _uiState.update { it.copy(loading = false, emptyMessage = message) }
                } else {
                    queue.reset(items.toMutableList(), items.size)
                    queue.markBuilt()
                    showItemAt(0)
                }
                return@launch
            }
            if (launchMode == PracticeMode.RARE_MEANING) {
                val targetBookId = when (launch) {
                    is PracticeLaunch.Standard -> launch.bookId
                    is PracticeLaunch.DailyPackLaunch -> launch.bookId
                    is PracticeLaunch.DueReview -> launch.bookId
                    is PracticeLaunch.SpecificWords, is PracticeLaunch.SpecificPhrases -> null
                }
                val wordsByNorm = withContext(dispatchers.io) {
                    val words = if (targetBookId != null) {
                        bookRepo.wordsOfBooks(setOf(targetBookId))
                    } else {
                        bookRepo.allWords()
                    }
                    words.associateBy { Confuse.normalizeWord(it.text) }
                }
                sessionWordsByNorm = wordsByNorm
                val count = when (launch) {
                    is PracticeLaunch.Standard -> launch.count
                    is PracticeLaunch.SpecificWords -> launch.wordIds.size.coerceIn(1, 50)
                    else -> 20
                }
                val items = withContext(dispatchers.default) {
                    SpecialPracticeLoader.buildRareMeaningQuizItems(
                        entries = SpecialPracticeLoader.loadRareMeanings(appContext),
                        count = count,
                        wordsByNorm = wordsByNorm,
                    )
                }
                if (items.isEmpty()) {
                    _uiState.update { it.copy(loading = false, emptyMessage = "题库加载失败，请稍后重试") }
                    return@launch
                }
                queue.reset(items.toMutableList(), items.size)
                queue.markBuilt()
                showItemAt(0)
                return@launch
            }

            val (pool, mode, allowRichModes) = loadPool(launch)
            if (pool.isEmpty()) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        emptyMessage = when (launch) {
                            is PracticeLaunch.DailyPackLaunch -> "今天没有新词，也没有到期复习"
                            is PracticeLaunch.DueReview -> "今天没有待复习的单词"
                            else -> "当前范围内没有可练的单词（可尝试勾选「允许重复」或放宽范围）"
                        },
                    )
                }
                return@launch
            }

            val allWords = withContext(dispatchers.io) {
                val bookIds = pool.map { it.bookId }.toSet()
                val sameBooks = bookRepo.wordsOfBooks(bookIds)
                if (sameBooks.size >= 40) sameBooks else bookRepo.allWords()
            }
            val confusePool = withContext(dispatchers.default) { Confuse.Pool(allWords) }
            sessionWordsByNorm = allWords.associateBy { Confuse.normalizeWord(it.text) }

            val practicedIds = bookRepo.practicedWordIds()
            val shouldShuffle = when (launch) {
                is PracticeLaunch.Standard -> launch.order == PracticeOrder.SHUFFLE
                is PracticeLaunch.SpecificWords -> !launch.preserveOrder
                else -> true
            }
            val selected = withContext(dispatchers.default) {
                QuizEngine.selectWords(
                    pool = pool,
                    count = if (launch is PracticeLaunch.Standard) launch.count else pool.size,
                    mode = mode,
                    allowRichModes = allowRichModes,
                    confusePool = confusePool,
                    shuffle = shouldShuffle,
                ).map { it to (it.id !in practicedIds) }
            }

            if (selected.isEmpty()) {
                _uiState.update {
                    it.copy(loading = false, emptyMessage = "所选词库没有满足该题型条件的单词")
                }
                return@launch
            }

            val firstBatchSize = minOf(4, selected.size)
            val firstBatch = withContext(dispatchers.default) {
                val items = QuizEngine.buildItems(
                    words = selected.take(firstBatchSize).map { it.first },
                    allWords = allWords,
                    mode = mode,
                    ttsEnabled = snap.ttsEnabled,
                    allowRichModes = allowRichModes,
                    varyDistractors = snap.varyDistractors,
                    confusePool = confusePool,
                )
                items.mapIndexed { idx, item -> item.copy(firstTime = selected[idx].second) }
            }

            queue.reset(firstBatch.toMutableList(), selected.size)
            if (firstBatchSize >= selected.size) {
                queue.markBuilt()
            }
            showItemAt(0)

            if (firstBatchSize < selected.size) {
                val remaining = selected.drop(firstBatchSize)
                val restItems = withContext(dispatchers.default) {
                    val items = QuizEngine.buildItems(
                        words = remaining.map { it.first },
                        allWords = allWords,
                        mode = mode,
                        ttsEnabled = snap.ttsEnabled,
                        allowRichModes = allowRichModes,
                        varyDistractors = snap.varyDistractors,
                        confusePool = confusePool,
                    )
                    items.mapIndexed { idx, item -> item.copy(firstTime = remaining[idx].second) }
                }
                queue.append(restItems)
                queue.markBuilt()

                if (_uiState.value.preparingNext) {
                    advanceAfterWaiting()
                } else {
                    _uiState.update { it.copy(totalPlanned = queue.plannedTotal) }
                }
            }
        }
    }

    private suspend fun loadPool(launch: PracticeLaunch): Triple<List<Word>, PracticeMode, Boolean> {
        val snap = settingsStore.snapshot()
        return when (launch) {
            is PracticeLaunch.Standard -> {
                val book = bookRepo.book(launch.bookId)
                val allowRich = book?.builtin != false
                val words = bookRepo.pickWords(
                    bookId = launch.bookId,
                    startOrd = launch.startOrd,
                    endOrd = launch.endOrd,
                    count = launch.count,
                    allowRepeat = launch.allowRepeat,
                    filter = launch.filter,
                    order = launch.order,
                    startLetter = launch.startLetter,
                )
                Triple(words, launch.mode, allowRich)
            }

            is PracticeLaunch.DailyPackLaunch -> {
                val book = bookRepo.book(launch.bookId)
                val allowRich = book?.builtin != false
                val pack = reviewRepo.dailyPack(
                    bookId = launch.bookId,
                    newLimit = snap.newQuota,
                    reviewLimit = snap.reviewQuota,
                    mistakeLimit = snap.mistakeQuota,
                    activeMistakesOnly = snap.keepMistakesPermanently,
                )
                val words = bookRepo.wordsByIds(pack.wordIds.toLongArray())
                Triple(words, launch.mode.toWordModeFallback(), allowRich)
            }

            is PracticeLaunch.DueReview -> {
                val words = if (launch.includeAll) {
                    reviewRepo.allReviewWords(limit = 100, bookId = launch.bookId)
                } else {
                    reviewRepo.dueReviewWords(limit = 100, bookId = launch.bookId)
                }
                val allowRich = launch.bookId?.let { bookRepo.book(it)?.builtin != false } ?: true
                Triple(words, launch.mode.toWordModeFallback(), allowRich)
            }

            is PracticeLaunch.SpecificPhrases -> error("词组练习无需单词池")
            is PracticeLaunch.SpecificWords -> {
                val words = bookRepo.wordsByIds(launch.wordIds)
                val allowRich = words.isNotEmpty() && words.all { it.hasExample || it.pos.isNotBlank() }
                Triple(words, launch.mode.toWordModeFallback(), allowRich)
            }
        }
    }

    private fun PracticeMode.toWordModeFallback(): PracticeMode = when {
        this == PracticeMode.PHRASE_FLASHCARD -> PracticeMode.FLASHCARD
        isPhraseMode -> PracticeMode.EN_ZH
        else -> this
    }

    private fun showItemAt(index: Int) {
        val item = queue.items.getOrNull(index) ?: return
        itemShownAtMs = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                loading = false,
                preparingNext = false,
                currentItem = item,
                currentIndex = index,
                totalPlanned = queue.plannedTotal,
                answered = false,
                lastCorrect = false,
                selectedOption = -1,
                spellInput = "",
                showHint = false,
                spellDiagnosis = null,
                selfRated = null,
                cardFlipped = false,
                confusedWord = null,
                undoCount = undoStack.size,
            )
        }
        val autoSpeak = when (item.mode) {
            PracticeMode.COLLOCATION, PracticeMode.PHRASE_DISTINCTION -> false
            PracticeMode.PHRASE_FLASHCARD -> !_uiState.value.phraseReverseMode
            else -> true
        }
        if (settingsStore.snapshot().ttsEnabled && autoSpeak) {
            ttsManager.speak(item.word.text)
        }
    }

    fun speakCurrent() {
        val item = _uiState.value.currentItem ?: return
        val target = when (item.mode) {
            PracticeMode.COLLOCATION -> item.collocation?.en ?: item.word.text
            PracticeMode.PHRASE_DISTINCTION -> item.answer
            else -> item.word.text
        }
        speakText(target)
    }

    fun speakText(text: String) {
        if (text.isBlank()) return
        ttsManager.speakIgnoringToggle(text) { err ->
            _uiState.update { it.copy(snackMessage = err) }
        }
    }

    fun updateSpellInput(text: String) {
        if (_uiState.value.answered) return
        _uiState.update { it.copy(spellInput = text) }
    }

    fun revealHint() {
        _uiState.update { it.copy(showHint = true) }
    }

    fun submitOption(optionIndex: Int) {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (state.answered || item.spell || item.flashcard) return
        val correct = optionIndex == item.correctOption
        val userAnswer = item.options.getOrElse(optionIndex) { "" }
        val pickedWord = item.optionWords.getOrNull(optionIndex)
        val confused = when {
            !correct && pickedWord != null && pickedWord.id != item.word.id &&
                (Confuse.areConfusable(item.word, pickedWord) || item.mode == PracticeMode.CONFUSABLE) -> pickedWord
            item.mode == PracticeMode.CONFUSABLE -> item.confusablePartner
            else -> null
        }
        recordResult(item, userAnswer, correct, selectedOption = optionIndex, confusedWord = confused)
    }

    fun submitSpell() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (state.answered || !item.spell) return
        val input = state.spellInput.trim()
        if (input.isEmpty()) return
        val correct = QuizEngine.isAcceptable(input, item.answer, item.accept)
        val diag = if (correct) null else QuizEngine.diagnose(input, item.answer)
        val confused = if (!correct) {
            sessionWordsByNorm[Confuse.normalizeWord(input)]?.takeIf {
                it.id != item.word.id && Confuse.areConfusable(item.word, it)
            }
        } else {
            null
        }
        recordResult(item, input, correct, diagnosis = diag, confusedWord = confused)
    }

    fun togglePhraseReverseMode() {
        _uiState.update { it.copy(phraseReverseMode = !it.phraseReverseMode, cardFlipped = false) }
    }

    fun flipFlashcard() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (!item.flashcard) return
        _uiState.update { it.copy(cardFlipped = !it.cardFlipped) }
    }

    fun submitFlashcard(
        remembered: Boolean,
        expectedIndex: Int? = null,
        expectedKey: String? = null,
    ) {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (!item.flashcard || state.answered || state.finished || finishJob?.isActive == true) return
        if (expectedIndex != null && expectedIndex != state.currentIndex) return
        val actualKey = item.phraseKey ?: item.word.id.toString()
        if (expectedKey != null && expectedKey != actualKey) return
        val elapsed = (System.currentTimeMillis() - itemShownAtMs).coerceAtLeast(0L)
        val record = AnswerRecord(
            wordId = item.word.id,
            word = item.word.text,
            meaning = item.word.meaningWithPos,
            answer = item.answer,
            userAnswer = if (remembered) "记得" else "忘记",
            correct = remembered,
            elapsedMs = elapsed,
            phraseKey = item.phraseKey,
        )
        records.add(record)
        val snapSettings = settingsStore.snapshot()
        val directMaster = remembered && snapSettings.knownBehavior != KnownBehavior.ENTER_REVIEW
        if (item.phraseKey != null) {
            pushUndo(
                FlashcardUndoEntry(
                    previousIndex = state.currentIndex,
                    item = item,
                    wasRemoved = false,
                    addedRecord = true,
                    phraseJob = launchTrackedAsync { recordPhrase(item, remembered, elapsed) },
                ),
            )
            _uiState.update { it.copy(undoCount = undoStack.size) }
            handleNext(queue.next(state.currentIndex))
            return
        }
        val snapshotDeferred = launchTrackedAsync {
            val snap = reviewRepo.recordAnswer(
                wordId = item.word.id,
                mode = item.mode,
                correct = remembered,
                elapsedMs = elapsed,
                markDirectMastered = directMaster,
                keepMistakes = snapSettings.keepMistakesPermanently,
            )
            onRefreshWidgets()
            snap
        }
        pushUndo(
            FlashcardUndoEntry(
                previousIndex = state.currentIndex,
                item = item,
                wasRemoved = false,
                addedRecord = true,
                snapshotJob = snapshotDeferred,
            ),
        )
        _uiState.update { it.copy(undoCount = undoStack.size) }
        handleNext(queue.next(state.currentIndex))
    }

    /** 连续撤销闪卡操作（本轮不限步数）：恢复队列并完整回滚数据库快照。 */
    fun undoLastFlashcard() {
        val entry = undoStack.removeLastOrNull() ?: return
        finishJob?.cancel()
        if (entry.addedRecord && records.isNotEmpty()) {
            records.removeAt(records.lastIndex)
        }
        if (entry.wasRemoved) {
            queue.insertAt(entry.previousIndex, entry.item)
        }
        val remaining = undoStack.size
        _uiState.update {
            it.copy(
                finished = false,
                records = emptyList(),
                undoCount = remaining,
                cardRevision = it.cardRevision + 1,
                snackMessage = if (remaining > 0) "已撤销上一张，还可再撤 $remaining 步" else "已撤销上一张",
            )
        }
        showItemAt(entry.previousIndex)
        launchTrackedWrite {
            entry.phraseJob?.await()?.let { phraseProgressRepo.restoreSnapshot(it) }
            entry.snapshotJob?.await()?.let { reviewRepo.restoreSnapshot(it) }
            onRefreshWidgets()
        }
    }

    fun saveWordNote(wordId: Long, note: String) {
        if (wordId <= 0L) return
        val trimmed = note.trim()
        val state = _uiState.value
        val item = state.currentItem
        if (item != null && item.word.id == wordId) {
            val updated = item.copy(word = item.word.copy(note = trimmed))
            queue.replaceAt(state.currentIndex, updated)
            _uiState.update { it.copy(currentItem = updated) }
        }
        viewModelScope.launch {
            bookRepo.setNote(wordId, trimmed)
            _uiState.update {
                it.copy(snackMessage = if (trimmed.isEmpty()) "已清空笔记" else "已保存笔记")
            }
        }
    }

    fun markDontKnow() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (state.answered) return
        if (item.flashcard) submitFlashcard(false) else recordResult(item, "不会", false)
    }

    fun markKnownAndSkip() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (item.phraseKey != null && item.flashcard) {
            submitFlashcard(true)
            return
        }
        if (item.phraseKey != null || item.word.id <= 0L) {
            queue.removeAt(state.currentIndex)
            handleNext(queue.next(state.currentIndex - 1))
            return
        }
        if (item.flashcard) {
            val snapshotDeferred = launchTrackedAsync {
                val snap = reviewRepo.setKnownWithSnapshot(item.word.id, true)
                onRefreshWidgets()
                snap
            }
            pushUndo(
                FlashcardUndoEntry(
                    previousIndex = state.currentIndex,
                    item = item,
                    wasRemoved = true,
                    addedRecord = false,
                    snapshotJob = snapshotDeferred,
                ),
            )
            queue.removeAt(state.currentIndex)
            _uiState.update {
                it.copy(
                    undoCount = undoStack.size,
                    snackMessage = "「${item.word.text}」已标记为掌握，可点右上撤销",
                )
            }
            handleNext(queue.next(state.currentIndex - 1))
            return
        }
        queue.removeAt(state.currentIndex)
        _uiState.update {
            it.copy(snackMessage = "「${item.word.text}」已标记为掌握，不再抽取")
        }
        launchTrackedWrite {
            bookRepo.setKnown(item.word.id, true)
            onRefreshWidgets()
        }
        val next = queue.next(state.currentIndex - 1)
        handleNext(next)
    }

    fun toggleStar() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (item.phraseKey != null) {
            val prevStar = item.phraseStarred
            val newStar = !prevStar
            val updated = item.copy(phraseStarred = newStar)
            queue.items.forEachIndexed { i, queued ->
                if (queued.phraseKey == item.phraseKey) {
                    queue.replaceAt(i, queued.copy(phraseStarred = newStar))
                }
            }
            _uiState.update { it.copy(currentItem = updated) }
            launchTrackedAsync(
                onFailure = {
                    queue.items.forEachIndexed { i, queued ->
                        if (queued.phraseKey == item.phraseKey) {
                            queue.replaceAt(i, queued.copy(phraseStarred = prevStar))
                        }
                    }
                    _uiState.update { cur ->
                        if (cur.currentItem?.phraseKey == item.phraseKey) {
                            cur.copy(currentItem = cur.currentItem.copy(phraseStarred = prevStar))
                        } else cur
                    }
                },
            ) {
                phraseProgressRepo.setStarred(
                    item.phraseKey, checkNotNull(item.phraseKind),
                    item.collocation?.category?.code.orEmpty(), newStar,
                )
            }
            return
        }
        if (item.word.id <= 0L) return
        val newStar = !item.word.starred
        val updated = item.copy(word = item.word.copy(starred = newStar))
        queue.replaceAt(state.currentIndex, updated)
        _uiState.update { it.copy(currentItem = updated) }
        viewModelScope.launch {
            bookRepo.setStar(item.word.id, newStar)
        }
    }

    fun rateSelf(rating: ReviewRating) {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (!state.answered || item.phraseKey != null || item.word.id <= 0L) return
        _uiState.update { it.copy(selfRated = rating) }
        viewModelScope.launch {
            reviewRepo.rateWord(
                wordId = item.word.id,
                rating = rating,
                keepMistakes = settingsStore.snapshot().keepMistakesPermanently,
            )
        }
    }

    private suspend fun recordPhrase(item: QuizItem, correct: Boolean, elapsed: Long) =
        phraseProgressRepo.recordAnswer(
            checkNotNull(item.phraseKey), checkNotNull(item.phraseKind),
            item.collocation?.category?.code.orEmpty(), item.mode, correct, elapsed,
        ).also { onRefreshWidgets() }

    private fun recordResult(
        item: QuizItem,
        userAnswer: String,
        correct: Boolean,
        selectedOption: Int = -1,
        diagnosis: String? = null,
        confusedWord: Word? = null,
    ) {
        val elapsed = (System.currentTimeMillis() - itemShownAtMs).coerceAtLeast(0L)
        val record = AnswerRecord(
            wordId = item.word.id,
            word = item.word.text,
            meaning = item.word.meaningWithPos,
            answer = item.answer,
            userAnswer = userAnswer,
            correct = correct,
            elapsedMs = elapsed,
            phraseKey = item.phraseKey,
        )
        records.add(record)

        if (!correct && (item.phraseKey?.let { requeuedPhraseKeys.add(it) } ?: requeuedIds.add(item.word.id))) {
            queue.requeue(item)
        }

        _uiState.update {
            it.copy(
                answered = true,
                lastCorrect = correct,
                selectedOption = selectedOption,
                spellDiagnosis = diagnosis,
                lastElapsedMs = elapsed,
                confusedWord = confusedWord,
                totalPlanned = queue.plannedTotal,
            )
        }

        val snapSettings = settingsStore.snapshot()
        if (item.phraseKey != null) {
            launchTrackedWrite { recordPhrase(item, correct, elapsed) }
            return
        }
        val directMaster = correct && snapSettings.knownBehavior == KnownBehavior.ALL_DIRECT_MASTER
        launchTrackedWrite {
            reviewRepo.recordAnswer(
                wordId = item.word.id,
                mode = item.mode,
                correct = correct,
                elapsedMs = elapsed,
                markDirectMastered = directMaster,
                keepMistakes = snapSettings.keepMistakesPermanently,
            )
            onRefreshWidgets()
        }
    }

    fun nextQuestion() {
        val state = _uiState.value
        if (!state.answered) return
        handleNext(queue.next(state.currentIndex))
    }

    private fun advanceAfterWaiting() {
        val state = _uiState.value
        handleNext(queue.next(state.currentIndex))
    }

    private fun handleNext(next: PracticeQueue.Next) {
        when (next) {
            is PracticeQueue.Next.Show -> showItemAt(next.index)
            PracticeQueue.Next.Wait -> _uiState.update { it.copy(preparingNext = true) }
            PracticeQueue.Next.Finish -> finishSession()
        }
    }

    private fun finishSession() {
        if (finishJob?.isActive == true || _uiState.value.finished) return
        val generation = sessionGeneration
        finishJob = viewModelScope.launch {
            pendingAnswerJobs.toList().forEach { it.join() }
            ensureActive()
            if (generation != sessionGeneration) return@launch
            val unlocked = try {
                statsRepo.checkAchievements()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
            ensureActive()
            if (generation != sessionGeneration) return@launch
            onRefreshWidgets()
            onSessionMutated()
            _uiState.update {
                it.copy(
                    preparingNext = false,
                    finished = true,
                    records = records.toList(),
                    newlyUnlocked = unlocked,
                )
            }
        }
    }

    override fun onCleared() {
        val pending = pendingAnswerJobs.toList()
        val hadAnswers = records.isNotEmpty() && !_uiState.value.finished
        if (hadAnswers) {
            persistenceScope.launch {
                pending.forEach { job ->
                    try {
                        job.join()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                    }
                }
                onSessionMutated()
            }
        }
        super.onCleared()
    }

    fun consumeSnack() {
        _uiState.update { it.copy(snackMessage = null) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PracticeSessionViewModel(
                appContext = container.appContext,
                settingsStore = container.settingsStore,
                bookRepo = container.wordBookRepository,
                phraseProgressRepo = container.phraseProgressRepository,
                reviewRepo = container.reviewRepository,
                statsRepo = container.statsRepository,
                ttsManager = container.ttsManager,
                dispatchers = container.dispatchers,
                persistenceScope = container.appScope,
                onRefreshWidgets = container::refreshWidgets,
                onSessionMutated = container.cloudSyncManager::markDirtyAndSchedulePush,
            ) as T
        }
    }
}
