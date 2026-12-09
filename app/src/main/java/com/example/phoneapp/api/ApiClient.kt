package com.example.phoneapp.api

import com.example.phoneapp.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object ApiClient {

    const val PLACEHOLDER_BASE_URL = "https://api.phoneapp.example.com/prod/"

    private val defaultBaseUrl: String
        get() = normalizeUrl(BuildConfig.API_BASE_URL)

    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(logging)
        .addInterceptor { chain ->
            // Attach auth token to every request when logged in
            val token = TokenManager.getToken()
            val builder = chain.request().newBuilder()
            if (!token.isNullOrEmpty()) {
                builder.addHeader("Authorization", "Bearer $token")
            }
            chain.proceed(builder.build())
        }
        .addInterceptor(MockBackendInterceptor)
        .build()

    @Volatile
    private var overrideBaseUrl: String? = null

    @Volatile
    private var forceMockMode: Boolean? = null

    @Volatile
    private var service: ApiService? = null

    val currentBaseUrl: String
        get() = overrideBaseUrl ?: TokenManager.getApiBaseUrl() ?: defaultBaseUrl

    /**
     * Returns true when requests should be served by [MockBackendInterceptor].
     * Automatically active while using the placeholder URL and no test/live override
     * is configured; automatically disabled as soon as a real AWS endpoint is set.
     */
    fun isUsingMockBackend(): Boolean {
        forceMockMode?.let { return it }
        if (overrideBaseUrl != null) return false
        return currentBaseUrl.equals(PLACEHOLDER_BASE_URL, ignoreCase = true)
    }

    val instance: ApiService
        get() = service ?: synchronized(this) {
            service ?: createService(currentBaseUrl).also { service = it }
        }

    fun updateBaseUrl(url: String) {
        val normalized = normalizeUrl(url)
        synchronized(this) {
            if (TokenManager.isInitialized()) {
                TokenManager.saveApiBaseUrl(normalized)
            }
            overrideBaseUrl = normalized
            service = createService(normalized)
        }
    }

    internal fun setMockModeForTesting(enabled: Boolean?) {
        synchronized(this) {
            forceMockMode = enabled
            service = null
        }
    }

    internal fun setBaseUrlForTesting(url: String) {
        val normalized = normalizeUrl(url)
        synchronized(this) {
            overrideBaseUrl = normalized
            service = createService(normalized)
        }
    }

    internal fun resetForTesting() {
        synchronized(this) {
            overrideBaseUrl = null
            forceMockMode = null
            service = null
            MockBackendInterceptor.reset()
        }
    }

    private fun normalizeUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    private fun createService(url: String): ApiService =
        Retrofit.Builder()
            .baseUrl(url)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
}
