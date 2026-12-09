package com.example.phoneapp.api

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ApiClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TokenManager.init(context)
        TokenManager.clear()

        server = MockWebServer()
        server.start()
        ApiClient.setBaseUrlForTesting(server.url("/").toString())
    }

    @After
    fun tearDown() {
        ApiClient.resetForTesting()
        TokenManager.clear()
        server.shutdown()
    }

    @Test
    fun login_postsCredentialsWithoutAuthHeaderAndParsesResponse() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"token":"jwt-999","userId":7,"role":"FAN"}"""),
        )

        val response = ApiClient.instance.login(LoginRequest("user@example.com", "secret"))
        val recorded = server.takeRequest()

        assertTrue(response.isSuccessful)
        assertEquals("POST", recorded.method)
        assertEquals("/auth/login", recorded.path)
        assertNull(recorded.getHeader("Authorization"))
        assertTrue(recorded.body.readUtf8().contains("user@example.com"))
        assertEquals("jwt-999", response.body()?.token)
        assertEquals(7, response.body()?.userId)
        assertEquals("FAN", response.body()?.role)
    }

    @Test
    fun authenticatedEndpoints_attachBearerTokenAndParseBodies() = runTest {
        TokenManager.saveToken("my-jwt-token")

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"fanId":1,"displayName":"Alex","esp32MacAddress":"AA:BB:CC:DD:EE:FF","bluetoothName":"ESP32-Lamp"}"""),
        )
        val profileResp = ApiClient.instance.getFanProfile()
        val profileReq = server.takeRequest()
        assertEquals("GET", profileReq.method)
        assertEquals("/fan/profile", profileReq.path)
        assertEquals("Bearer my-jwt-token", profileReq.getHeader("Authorization"))
        assertEquals("AA:BB:CC:DD:EE:FF", profileResp.body()?.esp32MacAddress)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"fanId":1,"displayName":"Alex","esp32MacAddress":"11:22:33:44:55:66","bluetoothName":"ESP32-New"}"""),
        )
        val updateResp = ApiClient.instance.updateEsp32(Esp32UpdateRequest("11:22:33:44:55:66", "ESP32-New"))
        val updateReq = server.takeRequest()
        assertEquals("PUT", updateReq.method)
        assertEquals("/fan/profile/esp32", updateReq.path)
        assertEquals("Bearer my-jwt-token", updateReq.getHeader("Authorization"))
        assertEquals("ESP32-New", updateResp.body()?.bluetoothName)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""[{"notificationId":10,"artistId":2,"title":"New Drop","message":"Listen now","linkUrl":"https://example.com","linkLabel":"Play","createdAt":"2026-12-08","readStatus":false,"delivered":true}]"""),
        )
        val notifResp = ApiClient.instance.getNotifications()
        val notifReq = server.takeRequest()
        assertEquals("GET", notifReq.method)
        assertEquals("/fan/notifications", notifReq.path)
        assertEquals(1, notifResp.body()?.size)
        assertEquals("New Drop", notifResp.body()?.first()?.title)

        server.enqueue(MockResponse().setResponseCode(200))
        val readResp = ApiClient.instance.markAsRead(10)
        val readReq = server.takeRequest()
        assertTrue(readResp.isSuccessful)
        assertEquals("PUT", readReq.method)
        assertEquals("/fan/notifications/10/read", readReq.path)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""[{"artistId":2,"stageName":"DJ Pulse","bio":"Beats","profilePicture":null,"subscribedAt":"2026-01-01"}]"""),
        )
        val subResp = ApiClient.instance.getSubscriptions()
        val subReq = server.takeRequest()
        assertEquals("GET", subReq.method)
        assertEquals("/fan/subscriptions", subReq.path)
        assertEquals("DJ Pulse", subResp.body()?.first()?.stageName)

        server.enqueue(MockResponse().setResponseCode(200))
        val joinResp = ApiClient.instance.joinWithInviteCode(InviteCodeRequest("INVITE-123"))
        val joinReq = server.takeRequest()
        assertTrue(joinResp.isSuccessful)
        assertEquals("POST", joinReq.method)
        assertEquals("/fan/subscriptions/join", joinReq.path)
        assertTrue(joinReq.body.readUtf8().contains("INVITE-123"))

        server.enqueue(MockResponse().setResponseCode(200))
        val unsubResp = ApiClient.instance.unsubscribe(2)
        val unsubReq = server.takeRequest()
        assertTrue(unsubResp.isSuccessful)
        assertEquals("DELETE", unsubReq.method)
        assertEquals("/fan/subscriptions/2", unsubReq.path)

        server.enqueue(MockResponse().setResponseCode(200))
        val forgetResp = ApiClient.instance.forgetEsp32()
        val forgetReq = server.takeRequest()
        assertTrue(forgetResp.isSuccessful)
        assertEquals("DELETE", forgetReq.method)
        assertEquals("/fan/profile/esp32", forgetReq.path)
    }

    @Test
    fun updateBaseUrl_normalizesTrailingSlashAndResetsToBuildConfig() {
        val rawUrl = server.url("/").toString().trimEnd('/')
        ApiClient.updateBaseUrl(rawUrl)
        assertTrue(ApiClient.currentBaseUrl.endsWith("/"))
        assertEquals("$rawUrl/", ApiClient.currentBaseUrl)

        TokenManager.clearApiBaseUrl()
        ApiClient.resetForTesting()
        assertTrue(ApiClient.currentBaseUrl.startsWith("https://"))
        assertTrue(ApiClient.currentBaseUrl.endsWith("/"))
    }
}
