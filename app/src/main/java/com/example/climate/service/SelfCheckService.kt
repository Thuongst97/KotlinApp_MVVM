package com.example.climate.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * BACKGROUND (started) service: a short job the user does not need to watch.
 *
 * Start it with startService(). It stops itself when the work is done.
 * The system may stop it a few minutes after the app leaves the screen.
 */
class SelfCheckService : Service() {

    // A Service has no built-in coroutine scope, so we create one and cancel it in onDestroy()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Lets one request run at a time, in the order they arrived
    private val queue = Mutex()

    override fun onCreate() {
        super.onCreate()
        ServiceLog.add(NAME, "onCreate")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceLog.add(NAME, "onStartCommand startId=$startId")

        // onStartCommand runs on the main thread: start the work and return at once
        scope.launch {
            queue.withLock { runSelfCheck(startId) }
            // Stops the service only if startId is the newest request.
            // Plain stopSelf() here would kill requests that are still waiting.
            val stopping = stopSelfResult(startId)
            ServiceLog.add(NAME, "stopSelfResult($startId) = $stopping")
        }

        // If the system kills us, do not restart: an unfinished check is not worth repeating
        return START_NOT_STICKY
    }

    /** withContext moves the work to a background thread, then comes back to the main thread. */
    private suspend fun runSelfCheck(startId: Int) = withContext(Dispatchers.Default) {
        for (part in PARTS) {
            delay(STEP_MS) // stands for real work, such as reading a sensor
            ServiceLog.add(NAME, "request $startId: $part OK")
        }
    }

    // Nobody can bind to this service
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        // Without this, the coroutines would keep running after the service is gone
        scope.cancel()
        ServiceLog.add(NAME, "onDestroy")
        super.onDestroy()
    }

    companion object {
        const val NAME = "SelfCheck"
        const val STEP_MS = 1_000L
        val PARTS = listOf("fan", "compressor", "filter")
    }
}
