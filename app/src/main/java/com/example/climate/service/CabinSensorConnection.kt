package com.example.climate.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Client side of CabinSensorService: binds, unbinds, and holds the service while connected.
 */
class CabinSensorConnection(private val context: Context) : ServiceConnection {

    private val _service = MutableStateFlow<CabinSensorService?>(null)

    /** null = not connected (yet). */
    val service: StateFlow<CabinSensorService?> = _service.asStateFlow()

    // Separate from `service`: between bind() and onServiceConnected() we are bound but have no service
    private var isBound = false

    /** Returns at once. The service arrives later, in onServiceConnected(). */
    fun bind() {
        if (isBound) return
        val intent = Intent(context, CabinSensorService::class.java)
        // BIND_AUTO_CREATE: create the service if it is not running
        val accepted = context.bindService(intent, this, Context.BIND_AUTO_CREATE)
        ServiceLog.add(NAME, "bindService() = $accepted")
        // Even when it returns false, the connection must be released with unbindService()
        isBound = true
    }

    fun unbind() {
        if (!isBound) return // calling unbindService() twice throws an exception
        context.unbindService(this)
        isBound = false
        // onServiceDisconnected() is NOT called after a normal unbind, so clear it here
        _service.value = null
        ServiceLog.add(NAME, "unbindService()")
    }

    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
        ServiceLog.add(NAME, "onServiceConnected")
        _service.value = (binder as CabinSensorService.LocalBinder).getService()
    }

    /** Only when the connection is lost unexpectedly, for example because the service's process died. */
    override fun onServiceDisconnected(name: ComponentName) {
        ServiceLog.add(NAME, "onServiceDisconnected")
        _service.value = null
    }

    private companion object {
        const val NAME = "Client"
    }
}
