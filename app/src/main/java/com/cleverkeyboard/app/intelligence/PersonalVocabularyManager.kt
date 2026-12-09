package com.cleverkeyboard.app.intelligence

import android.content.Context
import android.util.Log
import android.view.inputmethod.EditorInfo
import com.cleverkeyboard.app.data.db.AppDatabase
import com.cleverkeyboard.app.data.db.entity.UserDictionaryEntity
import com.cleverkeyboard.app.security.SensitiveFieldGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class PersonalVocabularyManager private constructor(private val context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val dao = db.userDictionaryDao()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val settings = IntelligenceSettingsManager.getInstance(context)

    // Ultra-fast in-memory frequency & recency caches
    private val memoryCache = ConcurrentHashMap<String, Int>()
    private val lastUsedMsCache = ConcurrentHashMap<String, Long>()
    private val shortcutsCache = ConcurrentHashMap<String, String>()
    private val shortcutDao = db.wordShortcutDao()

    init {
        // Pre-populate lightweight frequent personal words (avoid hijacking short 1-3 letter everyday prefixes)
        memoryCache["cleverkeyboard"] = 10
        memoryCache["crearemind"] = 10
        memoryCache["kubernetes"] = 8
        memoryCache["cybersecurity"] = 8
        memoryCache["development"] = 15
        memoryCache["project"] = 15

        // Asynchronously load all saved words from Room into in-memory cache
        scope.launch {
            try {
                val words = dao.getWordsForLanguage("EN") + dao.getWordsForLanguage("TANG") + dao.getWordsForLanguage("TA")
                for (w in words) {
                    val key = w.word.lowercase()
                    memoryCache[key] = maxOf(memoryCache[key] ?: 0, w.frequency)
                    lastUsedMsCache[key] = maxOf(lastUsedMsCache[key] ?: 0L, w.updatedAt)
                    com.cleverkeyboard.app.autocorrect.AutoCorrectManager.registerPersonalWordInMemory(key, w.frequency)
                }
                shortcutDao.getAllShortcutsFlow().collect { shortcuts ->
                    shortcutsCache.clear()
                    for (s in shortcuts) {
                        val key = s.shortcut.lowercase().trim()
                        if (key.isNotEmpty() && s.expansion.isNotBlank()) {
                            shortcutsCache[key] = s.expansion
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading user dictionary into memory", e)
            }
        }
    }

    companion object {
        private const val TAG = "PersonalVocabMgr"

        private val DEFAULT_SEEDED_KEYS = setOf(
            "cleverkeyboard", "crearemind", "kubernetes", "cybersecurity", "development", "project"
        )

        private val ABBREVIATIONS = mapOf(
            "gm" to "Good morning",
            "gn" to "Good night",
            "btw" to "By the way",
            "idk" to "I don't know",
            "tbh" to "To be honest",
            "omg" to "Oh my god",
            "brb" to "Be right back",
            "imo" to "In my opinion",
            "afaik" to "As far as I know",
            "tysm" to "Thank you so much",
            "np" to "No problem"
        )

        @Volatile
        private var instance: PersonalVocabularyManager? = null

        fun getInstance(context: Context): PersonalVocabularyManager {
            return instance ?: synchronized(this) {
                instance ?: PersonalVocabularyManager(context.applicationContext).also { instance = it }
            }
        }
    }

    /**
     * Learns a typed word or phrase into personal vocabulary with frequency + recency tracking.
     * Guaranteed to skip sensitive/password/credit card/OTP fields.
     */
    fun learnWord(word: String, language: String = "EN", editorInfo: EditorInfo? = null) {
        val autoCorrectPersonalEnabled = com.cleverkeyboard.app.autocorrect.AutoCorrectManager.isPersonalizedSuggestionsEnabled(context)
        if (!settings.isPersonalizedLearningEnabled && !autoCorrectPersonalEnabled) return

        // Sensitive field guard: Never learn passwords, credit cards, or OTPs
        if (editorInfo != null && SensitiveFieldGuard.isSensitiveField(editorInfo)) {
            Log.d(TAG, "Sensitive field detected. Skipping word learning for privacy.")
            return
        }

        val cleaned = word.trim().replace("""[.,!?;:"()\[\]{}]""".toRegex(), "")
        if (cleaned.length < 2 || cleaned.all { it.isDigit() }) return

        val key = cleaned.lowercase()
        val now = System.currentTimeMillis()
        val updatedFreq = (memoryCache[key] ?: 0) + 1
        memoryCache[key] = updatedFreq
        lastUsedMsCache[key] = now
        com.cleverkeyboard.app.autocorrect.AutoCorrectManager.registerPersonalWordInMemory(key, updatedFreq)

        // Persist normalized key to Room database asynchronously so DAO lookups & Flow updates match cleanly
        scope.launch {
            try {
                val existing = dao.findWord(key) ?: dao.findWord(cleaned)
                if (existing != null) {
                    dao.incrementFrequency(existing.word, now)
                } else {
                    dao.insertOrUpdate(
                        UserDictionaryEntity(
                            word = key,
                            frequency = updatedFreq,
                            language = language,
                            updatedAt = now
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving learned word: $key", e)
            }
        }
    }

    /**
     * Gets a frequency boost factor for ranking suggestions.
     * Returns a multiplier between 1.0f (new/standard) and 3.0f (frequently typed).
     */
    fun getBoostMultiplier(word: String): Float {
        val freq = memoryCache[word.lowercase()] ?: return 1.0f
        return when {
            freq >= 20 -> 2.5f
            freq >= 10 -> 2.0f
            freq >= 5 -> 1.5f
            freq >= 2 -> 1.2f
            else -> 1.0f
        }
    }

    /**
     * Checks if a word is in personal vocabulary (learned or seeded).
     */
    fun isKnownWord(word: String): Boolean {
        return memoryCache.containsKey(word.lowercase().trim())
    }

    /**
     * Returns personal vocabulary matching a prefix for instant autocomplete.
     * Supports 2-letter prefixes for any user-learned words while gating static seed words at >= 4 chars.
     */
    fun getMatchingWords(prefix: String, limit: Int = 3): List<String> {
        if (prefix.isBlank()) return emptyList()
        val lowerPrefix = prefix.lowercase()
        val results = mutableListOf<String>()

        // 0. Check user-defined Word Shortcuts first (e.g. ";mail" -> "user@example.com")
        shortcutsCache[lowerPrefix]?.let { results.add(it) }
        for ((shortcut, expansion) in shortcutsCache) {
            if (results.size >= limit) break
            if (shortcut != lowerPrefix && shortcut.startsWith(lowerPrefix) && !results.contains(expansion)) {
                results.add(expansion)
            }
        }

        // 1. Check abbreviation expansions (e.g. "gm" -> "Good morning", "btw" -> "By the way")
        val expansion = ABBREVIATIONS[lowerPrefix]
        if (expansion != null) {
            results.add(expansion)
        }

        // 2. Prefix matches from personal cache: prioritize recently used + higher-frequency learned words
        val matches = memoryCache.entries
            .asSequence()
            .filter { entry ->
                val isStaticSeed = DEFAULT_SEEDED_KEYS.contains(entry.key) && !lastUsedMsCache.containsKey(entry.key)
                entry.key.startsWith(lowerPrefix) &&
                    entry.key.length >= lowerPrefix.length &&
                    (!isStaticSeed || lowerPrefix.length >= 4)
            }
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { lastUsedMsCache[it.key] ?: 0L }
                    .thenByDescending { it.value }
            )
            .take(limit)
            .map { entry ->
                formatPersonalWord(entry.key, prefix)
            }
            .toList()

        for (m in matches) {
            if (!results.contains(m)) {
                results.add(m)
            }
        }

        return results.take(limit)
    }

    private fun formatPersonalWord(word: String, inputPrefix: String): String {
        return when (word) {
            "crearemind" -> "Crearemind"
            "cleverkeyboard" -> "CleverKeyboard"
            "kubernetes" -> "Kubernetes"
            "cybersecurity" -> "Cybersecurity"
            "aws" -> "AWS"
            "linux" -> "Linux"
            "cloud computing" -> "Cloud Computing"
            else -> {
                if (inputPrefix.isNotEmpty() && inputPrefix[0].isUpperCase()) {
                    word.replaceFirstChar { it.uppercase() }
                } else {
                    word
                }
            }
        }
    }

    /**
     * Observes all user dictionary entries for settings / UI management.
     */
    fun getAllWordsFlow(): Flow<List<UserDictionaryEntity>> {
        return dao.getAllWordsFlow()
    }

    fun getAllShortcutsFlow(): Flow<List<com.cleverkeyboard.app.data.db.entity.WordShortcutEntity>> {
        return shortcutDao.getAllShortcutsFlow()
    }

    suspend fun addShortcut(shortcut: String, expansion: String) = withContext(Dispatchers.IO) {
        val cleanKey = shortcut.trim().lowercase()
        val cleanExp = expansion.trim()
        if (cleanKey.isBlank() || cleanExp.isBlank()) return@withContext
        shortcutsCache[cleanKey] = cleanExp
        shortcutDao.insertShortcut(
            com.cleverkeyboard.app.data.db.entity.WordShortcutEntity(
                shortcut = cleanKey,
                expansion = cleanExp
            )
        )
    }

    suspend fun deleteShortcut(shortcut: String) = withContext(Dispatchers.IO) {
        val cleanKey = shortcut.trim().lowercase()
        shortcutsCache.remove(cleanKey)
        shortcutDao.deleteByShortcut(cleanKey)
    }

    /**
     * Deletes a specific word from personal vocabulary.
     */
    suspend fun deleteWord(word: String) = withContext(Dispatchers.IO) {
        val lower = word.lowercase().trim()
        memoryCache.remove(lower)
        lastUsedMsCache.remove(lower)
        com.cleverkeyboard.app.autocorrect.AutoCorrectManager.removePersonalWordFromMemory(lower)
        dao.deleteWord(lower)
    }

    /**
     * Clears all learned words and resets personal vocabulary.
     */
    suspend fun resetVocabulary() = withContext(Dispatchers.IO) {
        memoryCache.clear()
        lastUsedMsCache.clear()
        com.cleverkeyboard.app.autocorrect.AutoCorrectManager.clearPersonalWordsInMemory(context)
        dao.clearAll()
    }
}
