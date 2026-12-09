package com.example.phoneapp.sync

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ble.BleForegroundService
import com.example.phoneapp.ble.BleManager
import com.example.phoneapp.ble.BluetoothStateReceiver
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundSyncAndBleServiceTest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var mockBle: BleManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        TokenManager.init(context)
        TokenManager.clear()
        TokenManager.saveToken("fan-jwt")
        TokenManager.saveRole("FAN")

        mockBle = mockk(relaxed = true)
        BleForegroundService.setBleManagerForTesting(mockBle)

        server = MockWebServer()
        server.start()
        ApiClient.setBaseUrlForTesting(server.url("/").toString())
    }

    @After
    fun tearDown() {
        BleForegroundService.setBleManagerForTesting(null)
        ApiClient.resetForTesting()
        TokenManager.clear()
        server.shutdown()
    }

    @Test
    fun notificationSyncWorker_queuesBlinkWhenUnreadExists_andOffWhenAllRead() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""[{"notificationId":1,"artistId":2,"title":"Live!","message":"Join","linkUrl":null,"linkLabel":null,"createdAt":"2026-12-08","readStatus":false,"delivered":true}]"""),
        )

        val worker1 = TestListenableWorkerBuilder<NotificationSyncWorker>(context).build()
        val result1 = worker1.doWork()
        assertEquals(ListenableWorker.Result.success(), result1)
        verify(exactly = 1) { mockBle.queueWrite(BleManager.COMMAND_BLINK) }

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""[{"notificationId":1,"artistId":2,"title":"Live!","message":"Join","linkUrl":null,"linkLabel":null,"createdAt":"2026-12-08","readStatus":true,"delivered":true}]"""),
        )

        val worker2 = TestListenableWorkerBuilder<NotificationSyncWorker>(context).build()
        val result2 = worker2.doWork()
        assertEquals(ListenableWorker.Result.success(), result2)
        verify(exactly = 1) { mockBle.queueWrite(BleManager.COMMAND_OFF) }
    }

    @Test
    fun bluetoothStateReceiver_startsForegroundServiceWhenBluetoothTurnsOnWithPermission() {
        val app = context as android.app.Application
        shadowOf(app).grantPermissions(android.Manifest.permission.BLUETOOTH_CONNECT)
        TokenManager.saveEsp32("AA:BB:CC:DD:EE:FF", "ESP32_Command_Node")

        val intent = Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
            putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON)
        }
        BluetoothStateReceiver().onReceive(context, intent)

        val startedService = shadowOf(app).nextStartedService
        assertNotNull(startedService)
        assertEquals(BleForegroundService::class.java.name, startedService.component?.className)
        assertEquals("AA:BB:CC:DD:EE:FF", startedService.getStringExtra(BleForegroundService.EXTRA_MAC_ADDRESS))
    }

    @Test
    fun bluetoothStateReceiver_skipsForegroundServiceWhenBluetoothPermissionsDenied() {
        val app = context as android.app.Application
        TokenManager.saveEsp32("AA:BB:CC:DD:EE:FF", "ESP32_Command_Node")

        val intent = Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
            putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON)
        }
        BluetoothStateReceiver().onReceive(context, intent)

        org.junit.Assert.assertNull(shadowOf(app).nextStartedService)
    }
}
