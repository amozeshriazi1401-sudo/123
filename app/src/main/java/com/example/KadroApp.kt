package com.example

import android.app.Application
import com.example.data.KadroDatabase
import com.example.data.ProjectRepository

class KadroApp : Application() {
    val database: KadroDatabase by lazy { KadroDatabase.getInstance(this) }
    val repository: ProjectRepository by lazy { ProjectRepository(database.projectDao()) }
}
