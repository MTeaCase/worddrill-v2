package com.worddrill.app

import android.app.Application
import com.worddrill.app.di.AppContainer
import com.worddrill.app.util.CrashLogger
import com.worddrill.app.util.WidgetRefresh

class WordDrillApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        CrashLogger.install(this)
        runCatching { WidgetRefresh.schedule(this) }
    }
}
