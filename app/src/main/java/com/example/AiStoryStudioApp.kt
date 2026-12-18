package com.example

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AiStoryStudioApp : Application() {
    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (!WorkManager.isInitialized()) {
            runCatching {
                WorkManager.initialize(this, Configuration.Builder().build())
            }
        }
        container = AppContainer(this)
        applicationScope.launch {
            container.repository.ensureProvidersSeeded()
            container.repository.recoverInterruptedJobs()
        }
    }
}
