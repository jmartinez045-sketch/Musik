package com.kronometro.musik

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.kronometro.musik.di.AppContainer
import com.kronometro.musik.ui.MusikApp
import com.kronometro.musik.ui.MusikViewModel
import com.kronometro.musik.ui.theme.MusikTheme

class MainActivity : ComponentActivity() {

    private val appContainer: AppContainer
        get() = (application as MusikApplication).container

    private val viewModel: MusikViewModel by viewModels {
        MusikViewModel.Factory(appContainer)
    }

    private var notificationsGrantedState by mutableStateOf(true)

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationsGrantedState = granted
        }

    private fun checkNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !checkNotificationPermission()) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        notificationsGrantedState = checkNotificationPermission()
        requestNotificationsIfNeeded()

        setContent {
            MusikTheme {
                MusikApp(
                    viewModel = viewModel,
                    container = appContainer,
                    notificationsGranted = notificationsGrantedState,
                    onRequestNotifications = ::requestNotificationsIfNeeded
                )
            }
        }
    }
}
