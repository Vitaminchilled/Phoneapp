package com.example.phoneapp.api

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TokenManagerTest {

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TokenManager.init(context)
        TokenManager.clear()
    }

    @Test
    fun initialState_isLoggedOut() {
        assertFalse(TokenManager.isLoggedIn())
        assertNull(TokenManager.getToken())
        assertEquals(-1, TokenManager.getUserId())
        assertNull(TokenManager.getRole())
    }

    @Test
    fun saveAndReadValues_persistsSessionData() {
        TokenManager.saveToken("jwt-abc-123")
        TokenManager.saveUserId(42)
        TokenManager.saveRole("FAN")

        assertTrue(TokenManager.isLoggedIn())
        assertEquals("jwt-abc-123", TokenManager.getToken())
        assertEquals(42, TokenManager.getUserId())
        assertEquals("FAN", TokenManager.getRole())
    }

    @Test
    fun clear_removesAllStoredValues() {
        TokenManager.saveToken("jwt-abc-123")
        TokenManager.saveUserId(42)
        TokenManager.saveRole("ARTIST")

        TokenManager.clear()

        assertFalse(TokenManager.isLoggedIn())
        assertNull(TokenManager.getToken())
        assertEquals(-1, TokenManager.getUserId())
        assertNull(TokenManager.getRole())
    }

    @Test
    fun esp32AndApiBaseUrl_persistAndClearProperly() {
        TokenManager.saveEsp32("AA:BB:CC:11:22:33", "ESP32_Command_Node")
        assertEquals("AA:BB:CC:11:22:33", TokenManager.getSavedEsp32Mac())
        assertEquals("ESP32_Command_Node", TokenManager.getSavedEsp32Name())

        TokenManager.clearSavedEsp32()
        assertNull(TokenManager.getSavedEsp32Mac())
        assertNull(TokenManager.getSavedEsp32Name())

        TokenManager.saveApiBaseUrl("https://live.example.amazonaws.com/prod")
        assertEquals("https://live.example.amazonaws.com/prod/", TokenManager.getApiBaseUrl())

        // Session logout should clear token & paired device without wiping endpoint config
        TokenManager.saveToken("tok")
        TokenManager.saveEsp32("11:22:33:44:55:66", "ESP32")
        TokenManager.clear()
        assertNull(TokenManager.getToken())
        assertNull(TokenManager.getSavedEsp32Mac())
        assertEquals("https://live.example.amazonaws.com/prod/", TokenManager.getApiBaseUrl())

        TokenManager.clearApiBaseUrl()
        assertNull(TokenManager.getApiBaseUrl())
    }
}
