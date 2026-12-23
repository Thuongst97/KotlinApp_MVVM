package com.example.climate

import android.app.NotificationManager
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.climate.service.PreCoolingService
import com.example.climate.service.ServiceLog
import com.example.climate.service.SimulatedCabin
import com.example.climate.ui.services.ServiceDemoActivity
import com.example.climate.ui.services.ServiceDemoTestTags
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the three real services on a device and reads their lifecycle from ServiceLog. */
@RunWith(AndroidJUnit4::class)
class ServicesTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ServiceDemoActivity>()

    @Before
    fun setUp() {
        ServiceLog.clear()
        SimulatedCabin.reset()
    }

    @After
    fun tearDown() {
        composeRule.activity.stopService(PreCoolingService.startIntent(composeRule.activity))
    }

    private fun logged(text: String) = ServiceLog.lines.value.any { text in it }
    private fun waitForLog(text: String) = composeRule.waitUntil(timeoutMillis = 10_000) { logged(text) }
    private fun tap(tag: String) { composeRule.onNodeWithTag(tag).performClick() }

    @Test
    fun background_twoRequests_shareOneService_andStopAfterTheLast() {
        tap(ServiceDemoTestTags.START_SELF_CHECK)
        tap(ServiceDemoTestTags.START_SELF_CHECK)

        waitForLog("SelfCheck: onDestroy")
        check(ServiceLog.lines.value.count { "SelfCheck: onCreate" in it } == 1)
        check(logged("stopSelfResult(1) = false"))
        check(logged("stopSelfResult(2) = true"))
        check(logged("request 2: filter OK"))
    }

    @Test
    fun foreground_showsNotification_andStopActionEndsIt() {
        // Started directly: the button may open the notification permission dialog
        val activity = composeRule.activity
        ContextCompat.startForegroundService(activity, PreCoolingService.startIntent(activity))
        waitForLog("PreCooling: startForeground")

        val manager = activity.getSystemService(NotificationManager::class.java)
        composeRule.waitUntil(timeoutMillis = 10_000) { SimulatedCabin.temperatureC.value < 35 }
        // Without the permission the notification is hidden, so only check it when it is allowed
        if (manager.areNotificationsEnabled()) {
            check(manager.activeNotifications.any { it.id == PreCoolingService.NOTIFICATION_ID })
        }

        activity.startService(PreCoolingService.stopIntent(activity))
        waitForLog("PreCooling: onDestroy")
    }

    @Test
    fun bound_showsTemperatureOnlyWhileBound() {
        composeRule.onNodeWithTag(ServiceDemoTestTags.RESET_CABIN).assertIsNotEnabled()

        tap(ServiceDemoTestTags.BIND)
        waitForLog("Client: onServiceConnected")
        composeRule.onNodeWithTag(ServiceDemoTestTags.CABIN_TEMPERATURE)
            .assertTextEquals(composeRule.activity.getString(R.string.bound_temperature, 35))

        tap(ServiceDemoTestTags.BIND)
        waitForLog("CabinSensor: onDestroy")
        composeRule.onNodeWithTag(ServiceDemoTestTags.CABIN_TEMPERATURE)
            .assertTextEquals(composeRule.activity.getString(R.string.bound_not_connected))
    }

    @Test
    fun bound_leavingTheScreen_unbinds() {
        tap(ServiceDemoTestTags.BIND)
        waitForLog("Client: onServiceConnected")

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)

        waitForLog("CabinSensor: onDestroy")
    }
}
