package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.CameraRepository
import com.example.network.A9ProtocolEngine

class AppContainer(application: Application) {
    val database: AppDatabase = AppDatabase.getInstance(application)
    val settingsDataStore: SettingsDataStore = SettingsDataStore(application)
    val cameraRepository: CameraRepository = CameraRepository(
        context = application,
        cameraDao = database.cameraDao(),
        mediaDao = database.mediaDao(),
    )
    val protocolEngine: A9ProtocolEngine = A9ProtocolEngine()
}

class A9CameraApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
