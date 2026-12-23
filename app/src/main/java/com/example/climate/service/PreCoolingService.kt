package com.example.climate.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.climate.R
import com.example.climate.ui.services.ServiceDemoActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * FOREGROUND service: a longer job the user knows about and can stop.
 *
 * It must show a notification while it runs. In return, the system keeps it running
 * when the app leaves the screen.
 */
class PreCoolingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var coolingJob: Job? = null
    private var latestStartId = 0

    override fun onCreate() {
        super.onCreate()
        ServiceLog.add(NAME, "onCreate")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceLog.add(NAME, "onStartCommand startId=$startId action=${intent?.action}")
        latestStartId = startId

        if (intent?.action == ACTION_STOP) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        // Must happen within five seconds of startForegroundService(), or the system
        // reports the app as failed (ANR). So do it first, on every start.
        enterForeground()

        // A second tap on Start must not create a second cooling loop
        if (coolingJob?.isActive != true) {
            coolingJob = scope.launch { coolDown() }
        }
        return START_NOT_STICKY
    }

    private fun enterForeground() {
        // The type must match foregroundServiceType in the manifest. It exists since Android 14;
        // ServiceCompat leaves it out on older versions.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
        ServiceLog.add(NAME, "startForeground")
    }

    private suspend fun coolDown() {
        while (SimulatedCabin.temperatureC.value > SimulatedCabin.TARGET_TEMP_C) {
            delay(STEP_MS) // suspends without blocking the main thread
            SimulatedCabin.coolByOneDegree()
            // Same ID: replaces the text of the existing notification
            notificationManager().notify(NOTIFICATION_ID, buildNotification())
        }
        ServiceLog.add(NAME, "target reached, stopping")
        stopSelf(latestStartId)
    }

    private fun buildNotification(): Notification {
        val openScreen = PendingIntent.getActivity(
            this, 0, Intent(this, ServiceDemoActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(this, 0, stopIntent(this), PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_cooling)
            .setContentTitle(getString(R.string.precooling_notification_title))
            .setContentText(
                getString(
                    R.string.precooling_notification_text,
                    SimulatedCabin.temperatureC.value,
                    SimulatedCabin.TARGET_TEMP_C,
                ),
            )
            .setContentIntent(openScreen)
            .addAction(0, getString(R.string.precooling_stop), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            // Android 12+ may delay the notification by up to 10 seconds. Show it at once.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun createNotificationChannel() {
        // LOW: visible, but no sound. Creating a channel that already exists does nothing.
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.precooling_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        notificationManager().createNotificationChannel(channel)
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(NotificationManager::class.java)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        // The system removes the notification together with the service
        ServiceLog.add(NAME, "onDestroy")
        super.onDestroy()
    }

    companion object {
        const val NAME = "PreCooling"
        const val ACTION_STOP = "com.example.climate.action.STOP_PRECOOLING"
        const val CHANNEL_ID = "precooling"
        const val NOTIFICATION_ID = 1 // must not be 0
        const val STEP_MS = 1_000L

        fun startIntent(context: Context) = Intent(context, PreCoolingService::class.java)

        fun stopIntent(context: Context) =
            Intent(context, PreCoolingService::class.java).setAction(ACTION_STOP)
    }
}
