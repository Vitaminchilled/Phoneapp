package com.example.phoneapp.api

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

object TokenManager {
    private const val PREF_NAME = "auth_prefs"
    private const val KEY_TOKEN = "jwt_token"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_ROLE = "user_role"
    private const val KEY_ESP32_MAC = "esp32_mac"
    private const val KEY_ESP32_NAME = "esp32_name"
    private const val KEY_API_BASE_URL = "api_base_url"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private fun requirePrefs(): SharedPreferences =
        requireNotNull(prefs) { "TokenManager.init(context) must be called before use" }

    fun isInitialized(): Boolean = prefs != null

    fun saveToken(token: String) = requirePrefs().edit { putString(KEY_TOKEN, token) }
    fun getToken(): String? = prefs?.getString(KEY_TOKEN, null)

    fun saveUserId(id: Int) = requirePrefs().edit { putInt(KEY_USER_ID, id) }
    fun getUserId(): Int = prefs?.getInt(KEY_USER_ID, -1) ?: -1

    fun saveRole(role: String) = requirePrefs().edit { putString(KEY_ROLE, role) }
    fun getRole(): String? = prefs?.getString(KEY_ROLE, null)

    fun isLoggedIn(): Boolean = !getToken().isNullOrEmpty()

    fun saveEsp32(macAddress: String, bluetoothName: String?) {
        requirePrefs().edit {
            putString(KEY_ESP32_MAC, macAddress)
            putString(KEY_ESP32_NAME, bluetoothName ?: "ESP32_Command_Node")
        }
    }

    fun getSavedEsp32Mac(): String? = prefs?.getString(KEY_ESP32_MAC, null)
    fun getSavedEsp32Name(): String? = prefs?.getString(KEY_ESP32_NAME, null)

    fun clearSavedEsp32() {
        prefs?.edit {
            remove(KEY_ESP32_MAC)
            remove(KEY_ESP32_NAME)
        }
    }

    fun saveApiBaseUrl(url: String) {
        val normalized = if (url.endsWith("/")) url else "$url/"
        requirePrefs().edit { putString(KEY_API_BASE_URL, normalized) }
    }

    fun getApiBaseUrl(): String? = prefs?.getString(KEY_API_BASE_URL, null)

    fun clearApiBaseUrl() {
        prefs?.edit { remove(KEY_API_BASE_URL) }
    }

    fun clear() {
        prefs?.edit {
            remove(KEY_TOKEN)
            remove(KEY_USER_ID)
            remove(KEY_ROLE)
            remove(KEY_ESP32_MAC)
            remove(KEY_ESP32_NAME)
        }
    }
}
