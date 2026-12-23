package com.kakao.taxi

import android.app.Application
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import com.kakao.taxi.ai.AiCoreBriefEngine
import com.kakao.taxi.di.appModule
import com.kakao.taxi.service.NotificationHelper
import com.kakao.taxi.service.NowBriefService
import com.kakao.taxi.updater.GitHubUpdater

class MainApplication : Application() {
    private val aiCoreEngine: AiCoreBriefEngine by inject()

    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidLogger()
            androidContext(this@MainApplication)
            modules(appModule)
        }

        NotificationHelper.createNotificationChannel(this)
        NowBriefService.createNotificationChannel(this)
        GitHubUpdater.scheduleDailyUpdateCheck(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            aiCoreEngine.unloadAsync("onTrimMemory($level)")
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        aiCoreEngine.unloadAsync("onLowMemory")
    }

    override fun onTerminate() {
        aiCoreEngine.close()
        super.onTerminate()
    }
}
