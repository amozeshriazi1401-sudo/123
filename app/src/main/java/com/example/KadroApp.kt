package com.example

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.data.KadroDatabase
import com.example.data.ProjectRepository
import com.example.media.MediaProcessingService

class KadroApp : Application() {
    val database: KadroDatabase by lazy { KadroDatabase.getInstance(this) }
    val repository: ProjectRepository by lazy { ProjectRepository(database.projectDao()) }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        MediaProcessingService.ensureNotificationChannels(this)
    }
}
