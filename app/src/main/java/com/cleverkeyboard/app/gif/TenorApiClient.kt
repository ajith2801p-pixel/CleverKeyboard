package com.cleverkeyboard.app.gif

import android.content.Context
import android.util.Log
import com.cleverkeyboard.app.data.ApiKeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object TenorApiClient {
    private const val TAG = "TenorApiClient"
    private const val BASE_URL = "https://tenor.googleapis.com/v2"
    private const val CLIENT_KEY = "cleverkeyboard_android"

    // Default public client token (or user configured via ApiKeyManager)
    private var customApiKey: String? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    fun setApiKey(key: String?) {
        customApiKey = key?.trim()?.ifBlank { null }
    }

    fun getEffectiveApiKey(context: Context? = null): String? {
        if (!customApiKey.isNullOrBlank()) return customApiKey
        if (context != null) {
            val key = ApiKeyManager.getTenorApiKey(context)
            if (!key.isNullOrBlank()) return key
        }
        return null
    }

    suspend fun getTrendingGifs(context: Context? = null, limit: Int = 30): List<GifItem> = withContext(Dispatchers.IO) {
        val apiKey = getEffectiveApiKey(context) ?: return@withContext emptyList()
        val url = "$BASE_URL/featured?key=$apiKey&client_key=$CLIENT_KEY&limit=$limit&media_filter=gif,tinygif"
        fetchFromUrl(url)
    }

    suspend fun searchGifs(query: String, context: Context? = null, limit: Int = 30): List<GifItem> = withContext(Dispatchers.IO) {
        val apiKey = getEffectiveApiKey(context) ?: return@withContext emptyList()
        val encodedQuery = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        val url = "$BASE_URL/search?q=$encodedQuery&key=$apiKey&client_key=$CLIENT_KEY&limit=$limit&media_filter=gif,tinygif"
        fetchFromUrl(url)
    }

    private fun fetchFromUrl(url: String): List<GifItem> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "CleverKeyboard-Android/2.1")
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.d(TAG, "Tenor API call failed with code: ${response.code}")
                    return emptyList()
                }
                val body = response.body?.string() ?: return emptyList()
                parseTenorResponse(body)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Error fetching GIFs from Tenor: ${e.message}")
            emptyList()
        }
    }

    private fun parseTenorResponse(jsonString: String): List<GifItem> {
        val items = mutableListOf<GifItem>()
        try {
            val root = JSONObject(jsonString)
            val results = root.optJSONArray("results") ?: return emptyList()

            for (i in 0 until results.length()) {
                val obj = results.getJSONObject(i)
                val id = obj.optString("id", "")
                val title = obj.optString("content_description").ifBlank {
                    obj.optString("title", "GIF")
                }

                val mediaFormats = obj.optJSONObject("media_formats")
                val gifFormat = mediaFormats?.optJSONObject("gif")
                val tinyGifFormat = mediaFormats?.optJSONObject("tinygif")

                val fullUrl = gifFormat?.optString("url") ?: ""
                val previewUrl = tinyGifFormat?.optString("url")?.ifBlank { fullUrl } ?: fullUrl

                if (fullUrl.isNotBlank()) {
                    val tagsList = mutableListOf<String>()
                    val tagsArray = obj.optJSONArray("tags")
                    if (tagsArray != null) {
                        for (j in 0 until tagsArray.length()) {
                            tagsList.add(tagsArray.getString(j))
                        }
                    }
                    items.add(GifItem(id = id, title = title, gifUrl = fullUrl, previewUrl = previewUrl, tags = tagsList))
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Failed to parse Tenor JSON: ${e.message}")
        }
        return items
    }
}
