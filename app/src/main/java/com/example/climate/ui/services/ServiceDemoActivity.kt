package com.example.climate.ui.services

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.climate.service.CabinSensorConnection
import com.example.climate.service.PreCoolingService
import com.example.climate.service.SelfCheckService
import com.example.climate.ui.climate.ClimateTheme

/**
 * "Service Lab" screen: starts, stops and binds the three services.
 *
 * These calls need a Context, so they live here and not in a ViewModel.
 * There is no state to keep either: the log and the cabin temperature live outside the Activity.
 */
class ServiceDemoActivity : ComponentActivity() {

    private val sensorConnection = CabinSensorConnection(this)

    // Must be registered before the Activity starts, so it is a property and not created on tap
    private val askNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // The service may run even if the user says no. Only the notification stays hidden.
            startPreCooling()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClimateTheme {
                ServiceDemoScreen(
                    connection = sensorConnection,
                    onStartSelfCheck = { startService(Intent(this, SelfCheckService::class.java)) },
                    onStopSelfCheck = { stopService(Intent(this, SelfCheckService::class.java)) },
                    onStartPreCooling = ::onStartPreCoolingClick,
                    onStopPreCooling = { stopService(PreCoolingService.startIntent(this)) },
                )
            }
        }
    }

    // Leaving the screen: release the bound service. The other two services are not affected.
    override fun onStop() {
        sensorConnection.unbind()
        super.onStop()
    }

    private fun onStartPreCoolingClick() {
        // Since Android 13 the user must allow notifications
        val mustAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (mustAsk) {
            askNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startPreCooling()
        }
    }

    private fun startPreCooling() {
        ContextCompat.startForegroundService(this, PreCoolingService.startIntent(this))
    }
}
