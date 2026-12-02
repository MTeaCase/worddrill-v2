package com.worddrill.app.di

import android.content.Context
import com.worddrill.app.data.db.WordDb
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.data.repo.StatsRepository
import com.worddrill.app.data.repo.WordBookRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob

data class AppDispatchers(
    val io: CoroutineDispatcher = Dispatchers.IO,
    @OptIn(ExperimentalCoroutinesApi::class)
    val dbWrite: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    val default: CoroutineDispatcher = Dispatchers.Default,
    val main: CoroutineDispatcher = Dispatchers.Main,
)

/**
 * 轻量级手动 DI 容器：零编译期注解生成，构建速度极快。
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val dispatchers = AppDispatchers()
    val appScope = CoroutineScope(SupervisorJob() + dispatchers.default)

    val wordDb: WordDb by lazy { WordDb(appContext) }
    val settingsStore: SettingsStore by lazy { SettingsStore(appContext) }
    val wordBookRepository: WordBookRepository by lazy { WordBookRepository(wordDb, dispatchers) }
    val statsRepository: StatsRepository by lazy { StatsRepository(wordDb, dispatchers) }
}
