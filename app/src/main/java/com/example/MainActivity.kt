package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.A9CameraAppRoot
import com.example.ui.theme.A9CameraTheme
import com.example.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as A9CameraApp).container
        setContent {
            val mainViewModel: MainViewModel = viewModel(
                factory = MainViewModel.Factory(
                    repository = container.cameraRepository,
                    settingsStore = container.settingsDataStore,
                    engine = container.protocolEngine,
                ),
            )
            val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()
            A9CameraTheme(themeMode = prefs.themeMode) {
                A9CameraAppRoot(
                    container = container,
                    mainViewModel = mainViewModel,
                )
            }
        }
    }
}
