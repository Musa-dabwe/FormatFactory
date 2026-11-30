package com.musadabwe.formatfactory

import android.app.Application
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.export.JobCompletionCoordinator
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FormatFactoryApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        INSTANCE = this

        // Exactly one application-scoped collector owns export + history for
        // every job. ViewModels only observe repository.state for UI updates.
        val coordinator = JobCompletionCoordinator(this, FormatFactoryDb.historyDao())
        appScope.launch {
            FFmpegRepository.instance.results.collect { result ->
                coordinator.handle(result)
            }
        }
    }

    companion object {
        lateinit var INSTANCE: FormatFactoryApp
            private set
    }
}
