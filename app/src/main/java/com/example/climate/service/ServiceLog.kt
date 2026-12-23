package com.example.climate.service

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Records every lifecycle callback of the three services so the screen can show them live.
 *
 * An `object` is a singleton: one instance per process. It works here because the services
 * and the screen run in the same process. It is lost when the process dies.
 */
object ServiceLog {
    const val TAG = "ServiceDemo"
    private const val MAX_LINES = 50

    private val _lines = MutableStateFlow<List<String>>(emptyList())

    /** Newest line first. */
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    /** Can be called from any thread: update() retries if two threads write at the same time. */
    fun add(source: String, message: String) {
        // The thread name shows which code runs on the main thread and which does not
        val line = "$source: $message [${Thread.currentThread().name}]"
        Log.i(TAG, line)
        _lines.update { old -> (listOf(line) + old).take(MAX_LINES) }
    }

    fun clear() {
        _lines.value = emptyList()
    }
}
