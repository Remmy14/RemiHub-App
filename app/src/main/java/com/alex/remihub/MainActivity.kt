package com.alex.remihub

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.alex.remihub.appupdate.AppReleaseInfo
import com.alex.remihub.appupdate.AppUpdateRepository
import com.alex.remihub.ui.theme.RemiHubTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch


class MainActivity : ComponentActivity() {

    private var availableUpdate by mutableStateOf<AppReleaseInfo?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        checkForAppUpdate()

        setContent {
            RemiHubTheme {
                RemiHubApp(
                    availableUpdate = availableUpdate
                )
            }
        }

        requestNotificationPermission()
    }

    private fun checkForAppUpdate() {
        CoroutineScope(Dispatchers.IO).launch {
            availableUpdate = AppUpdateRepository.checkForUpdate(applicationContext)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (
                ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }
    }
}