package com.cleverkeyboard.app.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.GeneralSecurityException

object ApiKeyManager {
    private const val TAG = "ApiKeyManager"
    private const val SECURE_PREFS_NAME = "clever_keyboard_secure_prefs"
    private const val FALLBACK_PREFS_NAME = "clever_keyboard_fallback_prefs"
    private const val LEGACY_PREFS_NAME = "clever_keyboard_prefs"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_TENOR_API_KEY = "tenor_api_key"

    private fun getEncryptedPreferencesOrNull(context: Context): SharedPreferences? {
        val appCtx = context.applicationContext
        return try {
            val masterKey = MasterKey.Builder(appCtx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                appCtx,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "EncryptedSharedPreferences keystore mismatch, resetting encrypted store", e)
            try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                    appCtx.deleteSharedPreferences(SECURE_PREFS_NAME)
                }
            } catch (_: Exception) {}
            null
        } catch (e: Exception) {
            Log.e(TAG, "EncryptedSharedPreferences initialization failed", e)
            null
        }
    }

    private fun getFallbackPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun readKey(context: Context, prefKey: String): String? {
        val appCtx = context.applicationContext
        val encrypted = getEncryptedPreferencesOrNull(appCtx)
        val encVal = try {
            encrypted?.getString(prefKey, null)
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading encrypted key $prefKey", e)
            null
        }
        if (!encVal.isNullOrBlank()) return encVal

        val fallbackVal = getFallbackPrefs(appCtx).getString(prefKey, null)
        if (!fallbackVal.isNullOrBlank()) {
            // Migrate recovered key into encrypted storage when healthy
            try {
                encrypted?.edit()?.putString(prefKey, fallbackVal)?.apply()
            } catch (_: Exception) {}
            return fallbackVal
        }

        val legacyVal = appCtx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(prefKey, null)
        if (!legacyVal.isNullOrBlank()) {
            try {
                encrypted?.edit()?.putString(prefKey, legacyVal)?.apply()
            } catch (_: Exception) {}
            return legacyVal
        }
        return null
    }

    private fun writeKey(context: Context, prefKey: String, value: String) {
        val appCtx = context.applicationContext
        val trimmed = value.trim()
        val encrypted = getEncryptedPreferencesOrNull(appCtx)
        var savedEncrypted = false
        if (encrypted != null) {
            try {
                encrypted.edit().putString(prefKey, trimmed).commit()
                savedEncrypted = true
            } catch (e: Exception) {
                Log.w(TAG, "Failed writing encrypted key $prefKey, using fallback prefs", e)
            }
        }
        if (!savedEncrypted) {
            getFallbackPrefs(appCtx).edit().putString(prefKey, trimmed).commit()
        } else {
            // Remove any stale copy in fallback once encrypted storage succeeds
            getFallbackPrefs(appCtx).edit().remove(prefKey).apply()
        }
    }

    fun saveApiKey(context: Context, apiKey: String) {
        writeKey(context, KEY_GEMINI_API_KEY, apiKey)
    }

    fun getApiKey(context: Context): String? {
        return readKey(context, KEY_GEMINI_API_KEY)
    }

    fun hasApiKey(context: Context): Boolean {
        return !getApiKey(context).isNullOrBlank()
    }

    fun clearApiKey(context: Context) {
        val appCtx = context.applicationContext
        try {
            getEncryptedPreferencesOrNull(appCtx)?.edit()?.remove(KEY_GEMINI_API_KEY)?.apply()
        } catch (_: Exception) {}
        getFallbackPrefs(appCtx).edit().remove(KEY_GEMINI_API_KEY).apply()
    }

    fun saveTenorApiKey(context: Context, apiKey: String) {
        writeKey(context, KEY_TENOR_API_KEY, apiKey)
    }

    fun getTenorApiKey(context: Context): String? {
        return readKey(context, KEY_TENOR_API_KEY)
    }
}
