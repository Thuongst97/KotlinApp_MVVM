package com.example.climate.service

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import kotlinx.coroutines.flow.StateFlow

/**
 * BOUND service: works like a small server. Clients connect, call its functions,
 * and disconnect. It lives only as long as at least one client is bound.
 */
class CabinSensorService : Service() {

    /**
     * The object handed to clients. Because client and service share one process,
     * it can simply return the service itself. Across processes you would need AIDL or Messenger.
     */
    inner class LocalBinder : Binder() {
        fun getService(): CabinSensorService = this@CabinSensorService
    }

    private val binder = LocalBinder()

    // ----- What clients can use -----

    /** Clients collect this to receive every new value. */
    val temperatureC: StateFlow<Int> = SimulatedCabin.temperatureC

    /** Clients call this like any other function. */
    fun resetCabin() {
        ServiceLog.add(NAME, "resetCabin() called by a client")
        SimulatedCabin.reset()
    }

    // ----- Lifecycle -----

    override fun onCreate() {
        super.onCreate()
        ServiceLog.add(NAME, "onCreate")
    }

    override fun onBind(intent: Intent?): IBinder {
        ServiceLog.add(NAME, "onBind")
        return binder
    }

    // Called when the LAST client has gone. false = do not call onRebind() for later clients.
    override fun onUnbind(intent: Intent?): Boolean {
        ServiceLog.add(NAME, "onUnbind")
        return false
    }

    override fun onDestroy() {
        ServiceLog.add(NAME, "onDestroy")
        super.onDestroy()
    }

    companion object {
        const val NAME = "CabinSensor"
    }
}
