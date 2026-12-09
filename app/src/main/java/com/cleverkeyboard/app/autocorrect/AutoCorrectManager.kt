package com.cleverkeyboard.app.autocorrect

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.view.inputmethod.EditorInfo
import com.cleverkeyboard.app.data.db.AppDatabase
import com.cleverkeyboard.app.data.db.entity.UserDictionaryEntity
import com.cleverkeyboard.app.language.TamilTransliterationEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap

data class SuggestionItem(
    val text: String,
    val isCorrection: Boolean = false,
    val isPrimary: Boolean = false
)

object AutoCorrectManager {
    private const val TAG = "AutoCorrectManager"
    private const val PREFS_NAME = "clever_keyboard_autocorrect_prefs"
    private const val KEY_AUTO_CORRECT_ENABLED = "auto_correct_enabled"
    private const val KEY_ACTIVE_LANGUAGE = "autocorrect_active_language"
    private const val KEY_NEXT_WORD_PREDICTION = "next_word_prediction"
    private const val KEY_PERSONALIZED_SUGGESTIONS = "personalized_suggestions"
    private const val KEY_SWIPE_TYPING = "swipe_typing_enabled"
    private const val KEY_SMART_PUNCTUATION = "smart_punctuation_enabled"
    private const val PREFS_PERSONAL_DICT = "clever_personal_dict_prefs"

    const val LANG_EN = "EN"
    const val LANG_TA = "TA"
    const val LANG_TANG = "TANG"

    private var sharedPreferences: SharedPreferences? = null
    private var personalPrefs: SharedPreferences? = null

    // In-memory fast cache for personal vocabulary & frequently typed words
    private val frequentWordsMap = ConcurrentHashMap<String, Int>()

    init {
        // Seed technical and app-related terms into fast in-memory map
        frequentWordsMap["cleverkeyboard"] = 25
        frequentWordsMap["crearemind"] = 25
        frequentWordsMap["kubernetes"] = 20
        frequentWordsMap["cybersecurity"] = 20
        frequentWordsMap["aws"] = 20
        frequentWordsMap["linux"] = 20
        frequentWordsMap["cloud computing"] = 20
        frequentWordsMap["gm"] = 20
        frequentWordsMap["bro"] = 20
        frequentWordsMap["btw"] = 20
        frequentWordsMap["idk"] = 20
        frequentWordsMap["gonna"] = 20
        frequentWordsMap["development"] = 15
        frequentWordsMap["project"] = 15
        frequentWordsMap["technology"] = 15
    }

    // In-memory cached dictionary maps
    private var englishDict: Map<String, String>? = null
    private var tanglishDict: Map<String, String>? = null
    private var tamilDict: Map<String, String>? = null

    // Next-Word Predictions Bigram Map (5 predictions each)
    private val ENGLISH_BIGRAMS = mapOf(
        "how" to listOf("are", "are you", "do", "can", "is"),
        "i" to listOf("am", "will", "have", "can", "think"),
        "i am" to listOf("going", "fine", "good", "ready", "here"),
        "im" to listOf("going", "fine", "good", "ready", "here"),
        "i'm" to listOf("going", "fine", "good", "ready", "here"),
        "what" to listOf("are", "is", "about", "do", "time"),
        "where" to listOf("are", "is", "have", "did", "were"),
        "who" to listOf("is", "are", "was", "will", "can"),
        "why" to listOf("are", "did", "not", "is", "would"),
        "thank" to listOf("you", "you so much", "god", "everyone", "all"),
        "thanks" to listOf("a lot", "bro", "so much", "for the update", "again"),
        "good" to listOf("morning", "night", "afternoon", "evening", "job"),
        "can" to listOf("you", "i", "we", "they", "this"),
        "let" to listOf("me", "us", "know", "them", "it"),
        "see" to listOf("you", "you soon", "later", "tomorrow", "this"),
        "call" to listOf("me", "you", "back", "him", "later"),
        "do" to listOf("you", "not", "it", "this", "that"),
        "are" to listOf("you", "there", "ready", "we", "they"),
        "will" to listOf("be", "do", "call", "come", "send"),
        "have" to listOf("a", "to", "you", "done", "been"),
        "nice" to listOf("to meet you", "one", "day", "work", "job"),
        "happy" to listOf("birthday", "to you", "anniversary", "diwali", "new year"),
        "clever" to listOf("keyboard", "type", "ai", "app", "tech"),
        "crearemind" to listOf("technologies", "team", "project", "app", "dev"),
        "going" to listOf("to", "home", "there", "out", "now"),
        "going to" to listOf("college", "work", "sleep", "the", "meet"),
        "i am going" to listOf("to", "home", "there", "out", "now"),
        "am going" to listOf("to", "home", "there", "out", "now"),
        "where are you" to listOf("going", "now", "heading", "from", "at"),
        "how are you" to listOf("doing", "feeling", "today", "holding up", "now"),
        "what are you" to listOf("doing", "thinking", "planning", "working on", "eating"),
        "project" to listOf("details", "update", "status", "deadline", "work"),
        "development" to listOf("team", "project", "work", "process", "app"),
        "technology" to listOf("stack", "solutions", "trends", "company", "hub")
    )

    private val TANGLISH_BIGRAMS = mapOf(
        "eppadi" to listOf("iruka", "irukiya", "irukinga", "sollu", "irundhadhu"),
        "epdi" to listOf("iruka", "irukiya", "irukinga", "sollu", "irundhadhu"),
        "enna" to listOf("panra", "da", "achu", "vishayam", "solreenga"),
        "illa" to listOf("da", "ma", "illaye", "pa", "bro"),
        "sapadu" to listOf("polaama", "mudinjidha", "va", "saapten", "edhuvum"),
        "saapadu" to listOf("polaama", "mudinjidha", "va", "saapten", "edhuvum"),
        "romba" to listOf("nalla", "thanks", "kashtam", "happy", "super"),
        "naan" to listOf("varen", "kelambren", "solren", "saapten", "irukken"),
        "enga" to listOf("iruka", "pora", "irukinga", "irukanga", "irundha"),
        "seri" to listOf("da", "ma", "pa", "bro", "ok"),
        "apdiya" to listOf("seri", "super", "ok", "appo", "apdiye"),
        "vaanga" to listOf("polam", "sapdalama", "pesalam", "paakalam", "seekiram"),
        "seekiram" to listOf("va", "varen", "mudikanum", "kelambu", "polaam"),
        "iniku" to listOf("enna", "plan", "meet", "leave", "office"),
        "naalaiki" to listOf("paakalam", "varen", "pesalam", "meet", "panna"),
        "thalaiva" to listOf("epdi", "super", "vanakkam", "va", "solra"),
        "machi" to listOf("epdi", "va", "da", "enna", "seri"),
        "super" to listOf("thala", "bro", "machan", "matter", "nalla")
    )

    fun getBigramPredictions(word: String, lang: String = LANG_EN): List<String> {
        val clean = word.trim().lowercase()
        val list = when (lang) {
            LANG_TANG -> TANGLISH_BIGRAMS[clean] ?: ENGLISH_BIGRAMS[clean]
            else -> ENGLISH_BIGRAMS[clean] ?: TANGLISH_BIGRAMS[clean]
        }
        return list ?: emptyList()
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return sharedPreferences ?: context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also {
            sharedPreferences = it
        }
    }

    private fun getPersonalPrefs(context: Context): SharedPreferences {
        return personalPrefs ?: context.applicationContext.getSharedPreferences(PREFS_PERSONAL_DICT, Context.MODE_PRIVATE).also {
            personalPrefs = it
        }
    }

    fun isAutoCorrectEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_AUTO_CORRECT_ENABLED, true)
    }

    fun setAutoCorrectEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_AUTO_CORRECT_ENABLED, enabled).apply()
    }

    fun isNextWordPredictionEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_NEXT_WORD_PREDICTION, true)
    }

    fun setNextWordPredictionEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_NEXT_WORD_PREDICTION, enabled).apply()
    }

    fun isPersonalizedSuggestionsEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_PERSONALIZED_SUGGESTIONS, true)
    }

    fun setPersonalizedSuggestionsEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_PERSONALIZED_SUGGESTIONS, enabled).apply()
    }

    fun getActiveLanguage(context: Context): String {
        return getPrefs(context).getString(KEY_ACTIVE_LANGUAGE, LANG_EN) ?: LANG_EN
    }

    fun setActiveLanguage(context: Context, lang: String) {
        getPrefs(context).edit().putString(KEY_ACTIVE_LANGUAGE, lang).apply()
    }

    fun isAutoCorrectAllowed(info: EditorInfo?): Boolean {
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isSuggestionsAllowed(info)) {
            return false
        }
        if (info == null) return false
        val inputType = info.inputType
        val classType = inputType and EditorInfo.TYPE_MASK_CLASS
        val variation = inputType and EditorInfo.TYPE_MASK_VARIATION

        if (classType != EditorInfo.TYPE_CLASS_TEXT) {
            return false
        }

        if (variation == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD) {
            return false
        }

        if (variation == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) {
            return false
        }

        if (variation == EditorInfo.TYPE_TEXT_VARIATION_URI ||
            variation == EditorInfo.TYPE_TEXT_VARIATION_PERSON_NAME) {
            return false
        }

        if ((inputType and EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) {
            return false
        }

        return true
    }

    private fun loadJsonMap(context: Context, filename: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        try {
            context.assets.open(filename).use { stream ->
                BufferedReader(InputStreamReader(stream)).use { reader ->
                    val content = reader.readText()
                    val json = JSONObject(content)
                    val keys = json.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = json.optString(key)
                        if (!value.isNullOrBlank()) {
                            map[key.lowercase().trim()] = value.trim()
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading dictionary $filename", e)
        }
        return map
    }

    private var wordsList: List<String>? = null
    private var wordsSet: Set<String>? = null
    private var wordFrequencyRank: Map<String, Int>? = null
    private var wordsByFirstChar: Map<Char, List<String>>? = null
    private var wordsByPrefix2: Map<String, List<String>>? = null
    private val wordsLock = Any()

    private val COMMON_TWO_LETTER_ENGLISH = setOf(
        "am", "an", "as", "at", "be", "by", "do", "go", "he", "hi", "if",
        "in", "is", "it", "me", "my", "no", "of", "oh", "ok", "on", "or",
        "so", "to", "up", "us", "we"
    )

    private val COMMON_TANGLISH_WORDS = listOf(
        "eppadi", "epdi", "enna", "panra", "panren", "pannu", "pannunga",
        "saapadu", "saapten", "saptiya", "saaptiya", "sapten", "sapadu",
        "vanakkam", "nandri", "seri", "sari", "illa", "illaye", "aama", "aamam",
        "naan", "neenga", "nee", "unaku", "enakku", "enaku", "inga", "enga", "anga",
        "ippo", "appo", "eppo", "iniku", "naalaiki", "nethu", "vaanga", "varen",
        "varren", "ponga", "poren", "polam", "polaama", "kelambu", "kelambren",
        "romba", "nalla", "nalladhu", "semma", "super", "paravala", "theriyum",
        "theriyala", "therla", "puriyum", "puriyala", "kandippa", "seekiram",
        "konjam", "podhum", "machan", "machi", "nanba", "thala", "thalaiva",
        "anna", "akka", "amma", "appa", "thambi", "thangachi", "sollu", "solren",
        "sollunga", "kelu", "paaru", "paathen", "kudu", "kudunga", "thoongu",
        "thoongiten", "veetla", "veedu", "kashtam", "santhosham", "kavalapadatha",
        "mudiyum", "mudiyala", "mudiyadhu", "ethuku", "edhana", "venuma", "summa",
        "yaaru", "yaar", "adhu", "idhu", "edhu", "apdi", "ipdi", "appadi", "ippadi",
        "apdiya", "mari", "maari", "varanum", "aguthu", "viduthu", "iruka",
        "irukken", "irukku", "irukinga", "irukom", "panna", "poga", "varala"
    )

    private val TAMIL_COMMON_WORDS = listOf(
        "வணக்கம்", "நன்றி", "எப்படி", "இருக்கீங்க", "நல்லா", "இருக்கேன்",
        "என்ன", "பண்றீங்க", "சாப்பிட்டீங்களா", "சாப்பாடு", "சரி", "ஆமாம்",
        "இல்லை", "வாங்க", "போகலாம்", "எங்கே", "இங்கே", "அங்கே", "நான்", "நீங்கள்",
        "ரொம்ப", "சந்தோஷம்", "தெரியும்", "தெரியாது", "முடியும்", "முடியாது",
        "கொஞ்சம்", "சீக்கிரம்", "காலை", "இரவு", "வாழ்த்துகள்", "மன்னிக்கவும்"
    )

    fun isCleanDictionaryWord(raw: String): Boolean {
        if (raw.isEmpty() || raw.length > 22) return false
        for (ch in raw) {
            if (ch !in 'a'..'z') return false
        }
        return when (raw.length) {
            1 -> raw == "a" || raw == "i"
            2 -> COMMON_TWO_LETTER_ENGLISH.contains(raw)
            else -> true
        }
    }

    /**
     * Filters out auto-generated synthetic Tanglish suffix combinations (e.g. "epdiu", "sapaduu").
     */
    fun isNaturalTanglishWord(word: String): Boolean {
        val lower = word.lowercase().trim()
        if (lower.length < 2 || !lower.all { it in 'a'..'z' }) return false
        if (COMMON_TANGLISH_WORDS.contains(lower)) return true
        val syntheticSuffix = Regex(
            ".*(aa|ia|iu|ua|uu|au|iitu|uitu|aitu|ialam|ualam|aalam|aaalam|iunga|uunga|aunga|iodu|ioda|uodu|uoda|aodu|aoda|kaga|kulla|raraen|raen|naren|tanga|kooda|mattum|ichu)$"
        )
        if (syntheticSuffix.matches(lower)) return false
        if (lower.startsWith("epdi") && lower !in setOf("epdi", "epdiya", "epdiye", "epdiyo")) return false
        return true
    }

    /**
     * Preloads dictionaries in background on keyboard start.
     */
    fun preload(context: Context) {
        getEnglishMap(context)
        getTanglishMap(context)
        getTamilMap(context)
        getWordsList(context)

        // Load learned user vocabulary from SharedPreferences & Room DB into fast in-memory map
        try {
            val prefs = getPersonalPrefs(context)
            for ((k, v) in prefs.all) {
                val w = k.lowercase().trim()
                val freq = (v as? Int) ?: 1
                if (w.length >= 2) {
                    frequentWordsMap[w] = maxOf(frequentWordsMap[w] ?: 0, freq)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error loading initial personal prefs dictionary", e)
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context)
                val words = db.userDictionaryDao().getWordsForLanguage("EN") +
                        db.userDictionaryDao().getWordsForLanguage("TA") +
                        db.userDictionaryDao().getWordsForLanguage("TANG")
                for (entry in words) {
                    val w = entry.word.lowercase().trim()
                    if (w.isNotEmpty()) {
                        frequentWordsMap[w] = maxOf(frequentWordsMap[w] ?: 0, entry.frequency)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error loading initial Room dictionary", e)
            }
        }
    }

    private fun buildWordIndexes(list: List<String>, set: Set<String>, rankMap: Map<String, Int>) {
        val byChar = HashMap<Char, MutableList<String>>(26)
        val byPrefix2 = HashMap<String, MutableList<String>>(512)
        for (w in list) {
            if (w.isEmpty()) continue
            byChar.getOrPut(w[0]) { ArrayList() }.add(w)
            if (w.length >= 2) {
                val p2 = w.substring(0, 2)
                byPrefix2.getOrPut(p2) { ArrayList() }.add(w)
            }
        }
        wordsList = list
        wordsSet = set
        wordFrequencyRank = rankMap
        wordsByFirstChar = byChar
        wordsByPrefix2 = byPrefix2
    }

    @Synchronized
    fun getWordsList(context: Context): List<String> {
        wordsList?.let { return it }
        val list = mutableListOf<String>()
        val set = HashSet<String>(16384)
        val rankMap = HashMap<String, Int>(16384)
        try {
            context.assets.open("words.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val w = line.trim().lowercase()
                    if (isCleanDictionaryWord(w) && set.add(w)) {
                        rankMap[w] = list.size
                        list.add(w)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading words.txt", e)
        }
        buildWordIndexes(list, set, rankMap)
        return list
    }

    internal fun setTestWordsList(words: List<String>) {
        val list = mutableListOf<String>()
        val set = HashSet<String>()
        val rankMap = HashMap<String, Int>()
        for (raw in words) {
            val w = raw.trim().lowercase()
            if (w.isNotEmpty() && set.add(w)) {
                rankMap[w] = list.size
                list.add(w)
            }
        }
        buildWordIndexes(list, set, rankMap)
    }

    @Synchronized
    private fun getEnglishMap(context: Context): Map<String, String> {
        return englishDict ?: loadJsonMap(context, "english_dict.json").also {
            englishDict = it
        }
    }

    @Synchronized
    private fun getTanglishMap(context: Context): Map<String, String> {
        return tanglishDict ?: loadJsonMap(context, "tanglish_dict.json").also {
            tanglishDict = it
        }
    }

    @Synchronized
    private fun getTamilMap(context: Context): Map<String, String> {
        return tamilDict ?: loadJsonMap(context, "tamil_dict.json").also {
            tamilDict = it
        }
    }

    /**
     * Records when user taps/selects a suggestion.
     * Updates fast in-memory map and persists to Room Database asynchronously.
     * Strictly blocked on password and sensitive fields.
     */
    fun recordWordSelection(context: Context, word: String, info: EditorInfo? = null) {
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isLearningAllowed(info)) {
            return
        }
        val clean = word.lowercase().trim()
        if (clean.length < 2) return

        val newFreq = frequentWordsMap.compute(clean) { _, v -> (v ?: 0) + 1 } ?: 1

        val prefs = getPersonalPrefs(context)
        val count = prefs.getInt(clean, 0) + 1
        prefs.edit().putInt(clean, count).apply()

        // Persist to Room UserDictionaryEntity
        val lang = getActiveLanguage(context)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context)
                val dao = db.userDictionaryDao()
                val updated = dao.incrementFrequency(clean)
                if (updated == 0) {
                    dao.insertOrUpdate(
                        UserDictionaryEntity(
                            word = clean,
                            frequency = newFreq,
                            language = lang
                        )
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error persisting word to UserDictionary Room DB", e)
            }
        }
    }

    fun registerPersonalWordInMemory(word: String, frequency: Int = 1) {
        val lower = word.lowercase().trim()
        if (lower.length < 2) return
        frequentWordsMap.compute(lower) { _, existing -> maxOf(existing ?: 0, frequency) }
    }

    fun removePersonalWordFromMemory(word: String) {
        val lower = word.lowercase().trim()
        if (lower.isNotEmpty()) {
            frequentWordsMap.remove(lower)
            personalPrefs?.edit()?.remove(lower)?.apply()
        }
    }

    fun clearPersonalWordsInMemory(context: Context? = null) {
        frequentWordsMap.clear()
        val prefs = if (context != null) getPersonalPrefs(context) else personalPrefs
        prefs?.edit()?.clear()?.apply()
    }

    fun isPersonalWord(word: String): Boolean {
        val lower = word.lowercase().trim()
        return (frequentWordsMap[lower] ?: 0) >= 1
    }

    fun getPersonalWordsInMemory(prefix: String): List<String> {
        val list = mutableListOf<String>()
        for ((w, freq) in frequentWordsMap) {
            if (w.startsWith(prefix) && freq >= 1) {
                list.add(w)
            }
        }
        return list.sortedByDescending { frequentWordsMap[it] ?: 0 }
    }

    private fun getPersonalWords(context: Context, prefix: String): List<String> {
        val list = mutableListOf<String>()
        // From fast in-memory cache
        for ((w, freq) in frequentWordsMap) {
            if (w.startsWith(prefix) && freq >= 1) {
                list.add(w)
            }
        }
        // From shared prefs fallback
        val prefs = getPersonalPrefs(context)
        for ((word, count) in prefs.all) {
            if (word.startsWith(prefix) && (count as? Int ?: 0) >= 2 && !list.contains(word)) {
                list.add(word)
            }
        }
        return list.sortedByDescending { frequentWordsMap[it] ?: prefs.getInt(it, 0) }
    }

    // QWERTY physical key neighbors mapping for touch-typo scoring
    private val QWERTY_NEIGHBORS = mapOf(
        'q' to listOf('w', 'a', 's'),
        'w' to listOf('q', 'e', 'a', 's', 'd'),
        'e' to listOf('w', 'r', 's', 'd', 'f'),
        'r' to listOf('e', 't', 'd', 'f', 'g'),
        't' to listOf('r', 'y', 'f', 'g', 'h'),
        'y' to listOf('t', 'u', 'g', 'h', 'j'),
        'u' to listOf('y', 'i', 'h', 'j', 'k'),
        'i' to listOf('u', 'o', 'j', 'k', 'l'),
        'o' to listOf('i', 'p', 'k', 'l'),
        'p' to listOf('o', 'l'),
        'a' to listOf('q', 'w', 's', 'z'),
        's' to listOf('a', 'd', 'w', 'e', 'z', 'x'),
        'd' to listOf('s', 'f', 'e', 'r', 'x', 'c'),
        'f' to listOf('d', 'g', 'r', 't', 'c', 'v'),
        'g' to listOf('f', 'h', 't', 'y', 'v', 'b'),
        'h' to listOf('g', 'j', 'y', 'u', 'b', 'n'),
        'j' to listOf('h', 'k', 'u', 'i', 'n', 'm'),
        'k' to listOf('j', 'l', 'i', 'o', 'm'),
        'l' to listOf('k', 'o', 'p'),
        'z' to listOf('a', 's', 'x'),
        'x' to listOf('z', 's', 'd', 'c'),
        'c' to listOf('x', 'd', 'f', 'v'),
        'v' to listOf('c', 'f', 'g', 'b'),
        'b' to listOf('v', 'g', 'h', 'n'),
        'n' to listOf('b', 'h', 'j', 'm'),
        'm' to listOf('n', 'j', 'k')
    )

    /**
     * Determines whether a given word or context is Tanglish.
     */
    fun isTanglishWord(context: Context?, rawWord: String): Boolean {
        if (rawWord.isEmpty()) return false
        val lower = rawWord.lowercase().trim()

        // 0. Quick check for common short Tanglish grammatical markers and daily conversational words
        val commonShortTanglish = setOf(
            "na", "la", "ku", "nu", "da", "di", "pa", "ma", "oru", "mari", "maari",
            "athu", "itha", "atha", "than", "dhan", "nee", "ava", "avan", "enna",
            "epdi", "apdi", "ipdi", "inga", "enga", "anga", "seri", "sari", "romba",
            "nalla", "illa", "dha", "paru", "kudu", "panra", "panranga", "vandhuruken",
            "keten", "tharamatinguthu", "varanum", "kadupu", "iruku", "mattu", "vai",
            "ulla", "ponale", "theriyala", "maridanum", "iruka", "theva", "illadha",
            "viduthu", "aguthu", "ethana", "naal", "mudiyum", "therla", "ethuku",
            "edhana", "venuma", "polam", "plan", "solren", "kelambu", "machan", "nanba",
            "kuduthu", "solliyo", "naala", "epo", "leave", "summa", "unaku", "enakku",
            "enaku", "edhuku", "ethukku", "tharla", "delhi", "friends", "kochi", "clg",
            "vanthutan", "vandhuten", "poga", "varala", "padikiren", "sapadu", "saapadu",
            "thoongu", "saptiya", "pesu", "pesuren", "kuduka", "kudunga", "pannunga",
            "vaanga", "ponga", "irukken", "irukom", "theriyum", "puriyala", "purinjidha",
            "aachu", "aama", "aamam", "semma", "vera", "level", "mass", "thala", "bro",
            "mapla", "epudi", "apudi", "ipudi", "yenga", "yepdi", "yenna", "yaru", "yaaru",
            "adhu", "idhu", "edhu", "poren", "porom", "varom", "sollu", "solunga",
            "kudunga", "panrom", "panreenga", "panriya"
        )
        if (commonShortTanglish.contains(lower)) return true

        // 1. Check ContextAnalyzer cues
        if (com.cleverkeyboard.app.intelligence.ContextAnalyzer.isTanglishCue(lower)) {
            return true
        }

        // 2. Check known Tanglish dictionary
        if (context != null) {
            try {
                if (getTanglishMap(context).containsKey(lower)) {
                    return true
                }
            } catch (_: Exception) {}
        }

        // 3. Tanglish grammatical morphology & suffix heuristics (distinctly Tamil verbal/case suffixes):
        val tanglishRegex = Regex(
            ".*(anga|unga|enga|inga|aachu|achu|poren|panren|panra|panranga|irukku|irukken|iruken|irukiya|irukom|mudiyum|mudiyadhu|mudiyala|theriyum|theriyala|puriyala|koodathu|koodadhu|matinguthu|viduthu|aguthu|kuduthu|solliyo|vandhuruken)$",
            RegexOption.IGNORE_CASE
        )
        if (tanglishRegex.matches(lower)) return true

        // 4. Tamil digraphs unique to Tamil transliteration (zh)
        if (lower.contains("zh")) {
            return true
        }

        return false
    }

    /**
     * Checks if current typing context is Tanglish or Tamil.
     */
    fun isTanglishOrTamilContext(context: Context?, rawWord: String, beforeText: String = ""): Boolean {
        val lang = if (context != null) getActiveLanguage(context) else LANG_EN
        if (lang == LANG_TANG || lang == LANG_TA) {
            return true
        }
        if (isTanglishWord(context, rawWord)) {
            return true
        }
        if (beforeText.isNotEmpty()) {
            val words = beforeText.trim().split("\\s+".toRegex()).takeLast(4)
            if (words.any { isTanglishWord(context, it) }) {
                return true
            }
        }
        return false
    }

    private val NON_AUTOCORRECT_WORDS = setOf(
        "omw", "idk", "brb", "asap", "tbh", "btw", "fyi", "probly",
        "gonna", "wanna", "gotta", "kinda", "dunno", "lemme", "gimme",
        "alright", "allot", "anywayz", "comin", "doin", "sayin", "playin",
        "workin", "somethin", "nothin", "gud", "mornin", "tym", "gr8",
        "bday", "congts", "congrats", "fav", "favourite", "bro", "sis",
        "thx", "pls", "plz", "wat", "hw", "ur", "u", "r", "gm", "gn",
        "ty", "np", "gg", "wp", "lol", "lmao", "rofl", "omg", "wtf",
        "ok", "okay", "yea", "yeah", "yep", "nope", "nah", "wats"
    )

    private fun getCuratedCorrectionTarget(lower: String): String? {
        return when (lower) {
            "teh" -> "the"
            "recieve" -> "receive"
            "becuase" -> "because"
            "beacuse" -> "because"
            "thier" -> "their"
            "helllo" -> "hello"
            "hellow" -> "hello"
            "helo" -> "hello"
            "wierd" -> "weird"
            "wrld" -> "world"
            "goverment" -> "government"
            "goin" -> "going"
            "corrcg" -> "correct"
            "seperate" -> "separate"
            "definately" -> "definitely"
            "untill" -> "until"
            "truely" -> "truly"
            "dont" -> "don't"
            "cant" -> "can't"
            "wont" -> "won't"
            "im" -> "I'm"
            "i'm" -> "I'm"
            "ive" -> "I've"
            "i've" -> "I've"
            "i'll" -> "I'll"
            "i'd" -> "I'd"
            "youre" -> "you're"
            "youve" -> "you've"
            "youll" -> "you'll"
            "theyre" -> "they're"
            "theyve" -> "they've"
            "theyll" -> "they'll"
            "weve" -> "we've"
            "doesnt" -> "doesn't"
            "didnt" -> "didn't"
            "isnt" -> "isn't"
            "arent" -> "aren't"
            "wasnt" -> "wasn't"
            "werent" -> "weren't"
            "hasnt" -> "hasn't"
            "havent" -> "haven't"
            "hadnt" -> "hadn't"
            "wouldnt" -> "wouldn't"
            "couldnt" -> "couldn't"
            "shouldnt" -> "shouldn't"
            "mustnt" -> "mustn't"
            "neednt" -> "needn't"
            "whats" -> "what's"
            "thats" -> "that's"
            "theres" -> "there's"
            "heres" -> "here's"
            "wheres" -> "where's"
            "whos" -> "who's"
            "hes" -> "he's"
            "shes" -> "she's"
            "itll" -> "it'll"
            "aint" -> "ain't"
            "neccessary" -> "necessary"
            "necesary" -> "necessary"
            "tommorrow" -> "tomorrow"
            "tomorow" -> "tomorrow"
            "accross" -> "across"
            "beleive" -> "believe"
            "suprise" -> "surprise"
            "grammer" -> "grammar"
            "goodmorning" -> "good morning"
            "thankyou" -> "thank you"
            "alot" -> "a lot"
            "occured" -> "occurred"
            "adress" -> "address"
            "calender" -> "calendar"
            "embarass" -> "embarrass"
            "enviroment" -> "environment"
            "wich" -> "which"
            "writting" -> "writing"
            "freind" -> "friend"
            "pronounciation" -> "pronunciation"
            "buisness" -> "business"
            "collegue" -> "colleague"
            "comming" -> "coming"
            "dissapoint" -> "disappoint"
            "happend" -> "happened"
            "independant" -> "independent"
            "knowlege" -> "knowledge"
            "millenium" -> "millennium"
            "noticable" -> "noticeable"
            "ocasion" -> "occasion"
            "persue" -> "pursue"
            "posession" -> "possession"
            "publically" -> "publicly"
            "realy" -> "really"
            "relly" -> "really"
            "rember" -> "remember"
            "succesful" -> "successful"
            "sucessful" -> "successful"
            "unfortunatly" -> "unfortunately"
            "basicly" -> "basically"
            "welcom" -> "welcome"
            else -> null
        }
    }

    /**
     * Looks up correction for a word for Space / punctuation / Enter auto-replace
     * modeled closely on Gboard's confidence-gated autocorrect.
     */
    fun getCorrection(context: Context? = null, rawWord: String): String? {
        if (context != null && !isAutoCorrectEnabled(context)) return null
        if (rawWord.isEmpty()) return null

        val lang = if (context != null) getActiveLanguage(context) else LANG_EN

        // Gboard rule: standalone lowercase "i" -> "I" in English mode
        if (rawWord == "i" && lang == LANG_EN) {
            return "I"
        }
        if (rawWord.length < 2) return null

        val lower = rawWord.lowercase().trim()
        if (lower.isEmpty()) return null

        // Never autocorrect user-learned personal words, company names, or intentional chat slang
        if (isPersonalWord(lower) || NON_AUTOCORRECT_WORDS.contains(lower)) return null

        // 1. Universal curated primary corrections & contractions (e.g. "teh" -> "the", "dont" -> "don't", "im" -> "I'm")
        val curatedTarget = getCuratedCorrectionTarget(lower)
        if (curatedTarget != null) {
            return matchCase(rawWord, curatedTarget)
        }

        // IF TYPING IN TANGLISH OR WORD IS TANGLISH:
        // NEVER autocorrect to random English dictionary words or force Tamil script on space!
        if (lang == LANG_TANG || isTanglishWord(context, lower)) {
            val tanglishMap = if (context != null) getTanglishMap(context) else tanglishDict
            val tanglishCorrection = tanglishMap?.get(lower)
            if (tanglishCorrection != null && !tanglishCorrection.equals(lower, ignoreCase = true)) {
                if (tanglishCorrection.none { it in '\u0B80'..'\u0BFF' } && isNaturalTanglishWord(tanglishCorrection)) {
                    return matchCase(rawWord, tanglishCorrection)
                }
            }
            return null
        }

        if (lang == LANG_TA) {
            val target = if (context != null) getTamilMap(context)[lower] else tamilDict?.get(lower)
            if (target != null && !target.equals(lower, ignoreCase = true)) {
                return matchCase(rawWord, target)
            }
            return null
        }

        // Keep intentional contractions with apostrophes and words containing digits untouched
        if (lower.contains('\'') || lower.any { !it.isLetter() }) {
            return null
        }

        // Ensure dictionary is loaded when context is available, or fall back to preloaded/test wordsList
        val allWords = if (context != null) getWordsList(context) else (wordsList ?: emptyList())

        // If already a valid word in dictionary, never autocorrect
        if (wordsSet?.contains(lower) == true) {
            return null
        }

        // Check curated typo map in english_dict.json (ignoring slang/valid words already filtered above)
        val dictMap = if (context != null) getEnglishMap(context) else englishDict
        val dictTarget = dictMap?.get(lower)
        if (dictTarget != null && !dictTarget.equals(lower, ignoreCase = true) && !dictTarget.contains(' ')) {
            return matchCase(rawWord, dictTarget)
        }

        // Gboard rule: do not aggressively autocorrect 2-letter strings via fuzzy edit distance
        if (lower.length < 3 || allWords.isEmpty()) {
            return null
        }

        // If a 3-letter token is already a prefix of a top-1500 common English word (e.g. "wri" -> "write"),
        // treat it as an incomplete prefix rather than replacing it with an unrelated 3-letter dist=1 word.
        if (lower.length == 3) {
            val prefixBucket = wordsByPrefix2?.get(lower.substring(0, 2))
            val rankMap = wordFrequencyRank
            if (prefixBucket != null && rankMap != null) {
                for (w in prefixBucket) {
                    if (w.length > 3 && w.startsWith(lower) && (rankMap[w] ?: Int.MAX_VALUE) < 1500) {
                        return null
                    }
                }
            }
        }

        val rankedMatches = findScoredFuzzyMatches(lower, allWords, limit = 2)
        val best = rankedMatches.firstOrNull() ?: return null
        val minConfidenceScore = if (lower.length == 3) 165 else 145
        if (best.second >= minConfidenceScore) {
            return matchCase(rawWord, best.first)
        }

        return null
    }

    private fun collectCandidateBuckets(lower: String, fallbackWords: List<String>): List<String> {
        val byChar = wordsByFirstChar ?: return fallbackWords
        val seenChars = HashSet<Char>(8)
        val combined = ArrayList<String>(1024)

        fun addBucket(ch: Char) {
            if (seenChars.add(ch)) {
                byChar[ch]?.let { combined.addAll(it) }
            }
        }

        addBucket(lower[0])
        QWERTY_NEIGHBORS[lower[0]]?.forEach { addBucket(it) }
        if (lower.length >= 2) {
            addBucket(lower[1])
        }
        return combined
    }

    private fun frequencyRankBonus(rank: Int): Int {
        return when {
            rank < 150 -> 85
            rank < 500 -> 72
            rank < 1500 -> 58
            rank < 4000 -> 42
            rank < 8000 -> 24
            else -> 8
        }
    }

    private fun isAdjacentTransposition(s1: String, s2: String): Boolean {
        if (s1.length != s2.length || s1.length < 2) return false
        for (i in s1.indices) {
            if (s1[i] != s2[i]) {
                if (i + 1 >= s1.length || s1[i] != s2[i + 1] || s1[i + 1] != s2[i]) {
                    return false
                }
                for (j in i + 2 until s1.length) {
                    if (s1[j] != s2[j]) return false
                }
                return true
            }
        }
        return false
    }

    private fun scoreCandidateTypo(lower: String, candidate: String, rank: Int): Int? {
        val qLen = lower.length
        val wLen = candidate.length
        val lenDiff = kotlin.math.abs(wLen - qLen)
        if (lenDiff > 1 && (qLen < 5 || lenDiff > 2)) return null
        if (candidate == lower) return null

        val dist = damerauLevenshteinDistance(lower, candidate)
        val maxDist = if (qLen >= 5) 2 else 1
        if (dist > maxDist) return null

        // For 2-edit candidates on longer words, restrict to relatively common words to avoid gibberish corrections
        if (dist == 2 && rank > 6000) return null

        var score = frequencyRankBonus(rank)
        if (candidate[0] == lower[0]) score += 25
        if (candidate.last() == lower.last()) score += 12

        if (dist == 1) {
            when {
                qLen == wLen -> {
                    if (isAdjacentTransposition(lower, candidate)) {
                        score += 130
                    } else {
                        var isNeighborSub = false
                        for (idx in 0 until qLen) {
                            if (lower[idx] != candidate[idx]) {
                                isNeighborSub = QWERTY_NEIGHBORS[lower[idx]]?.contains(candidate[idx]) == true
                                break
                            }
                        }
                        score += if (isNeighborSub) 115 else 35
                    }
                }
                wLen == qLen + 1 -> {
                    // Missing letter: find first mismatch position to detect double-letter omission
                    var mismatchIdx = qLen
                    for (idx in 0 until qLen) {
                        if (lower[idx] != candidate[idx]) {
                            mismatchIdx = idx
                            break
                        }
                    }
                    val missedChar = candidate[mismatchIdx]
                    val isDoubleCollapse = (mismatchIdx > 0 && candidate[mismatchIdx - 1] == missedChar) ||
                        (mismatchIdx + 1 < wLen && candidate[mismatchIdx + 1] == missedChar)
                    score += if (isDoubleCollapse) 120 else 95
                }
                else -> {
                    // Extra letter (wLen == qLen - 1): accidental double-tap or fat-finger neighbor key
                    var mismatchIdx = wLen
                    for (idx in 0 until wLen) {
                        if (lower[idx] != candidate[idx]) {
                            mismatchIdx = idx
                            break
                        }
                    }
                    val extraChar = lower[mismatchIdx]
                    val prevChar = if (mismatchIdx > 0) lower[mismatchIdx - 1] else null
                    val nextChar = if (mismatchIdx + 1 < qLen) lower[mismatchIdx + 1] else null
                    val isDoubleTap = (prevChar == extraChar) || (nextChar == extraChar)
                    val isFatFinger = (prevChar != null && QWERTY_NEIGHBORS[prevChar]?.contains(extraChar) == true) ||
                        (nextChar != null && QWERTY_NEIGHBORS[nextChar]?.contains(extraChar) == true)
                    score += when {
                        isDoubleTap -> 125
                        isFatFinger -> 115
                        else -> 75
                    }
                }
            }
        } else {
            // dist == 2 (qLen >= 5)
            score += 40
        }

        return score
    }

    private fun findScoredFuzzyMatches(
        lower: String,
        allWords: List<String>,
        limit: Int
    ): List<Pair<String, Int>> {
        val candidates = collectCandidateBuckets(lower, allWords)
        val rankMap = wordFrequencyRank
        val scored = ArrayList<Pair<String, Int>>(16)

        for (i in candidates.indices) {
            val w = candidates[i]
            val rank = rankMap?.get(w) ?: i
            val score = scoreCandidateTypo(lower, w, rank) ?: continue
            scored.add(w to score)
        }

        return scored
            .sortedByDescending { it.second }
            .take(limit)
    }

    /**
     * Optimal String Alignment / Damerau-Levenshtein distance (adjacent transposition counts as 1 edit).
     */
    fun damerauLevenshteinDistance(s1: String, s2: String): Int {
        if (s1 == s2) return 0
        val len1 = s1.length
        val len2 = s2.length
        if (len1 == 0) return len2
        if (len2 == 0) return len1
        if (kotlin.math.abs(len1 - len2) > 2) return 99

        val dp = Array(len1 + 1) { IntArray(len2 + 1) }
        for (i in 0..len1) dp[i][0] = i
        for (j in 0..len2) dp[0][j] = j

        for (i in 1..len1) {
            val c1 = s1[i - 1]
            for (j in 1..len2) {
                val c2 = s2[j - 1]
                val cost = if (c1 == c2) 0 else 1
                var best = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && c1 == s2[j - 2] && s1[i - 2] == c2) {
                    best = minOf(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[len1][len2]
    }

    /**
     * Fast Levenshtein Edit Distance calculation.
     */
    fun levenshteinDistance(s1: String, s2: String): Int {
        if (s1 == s2) return 0
        val len1 = s1.length
        val len2 = s2.length
        if (len1 == 0) return len2
        if (len2 == 0) return len1
        if (Math.abs(len1 - len2) > 2) return 99

        var prev = IntArray(len2 + 1) { it }
        var curr = IntArray(len2 + 1)

        for (i in 0 until len1) {
            curr[0] = i + 1
            val c1 = s1[i]
            for (j in 0 until len2) {
                val c2 = s2[j]
                val cost = if (c1 == c2) 0 else 1
                curr[j + 1] = minOf(
                    curr[j] + 1,
                    prev[j + 1] + 1,
                    prev[j] + cost
                )
            }
            val temp = prev
            prev = curr
            curr = temp
        }
        return prev[len2]
    }

    private fun getCuratedTypoSuggestions(query: String): List<String>? {
        return when (query) {
            "wrld" -> listOf("world", "word", "would", "worth", "work")
            "helo" -> listOf("hello", "help", "held", "hero", "helm")
            "helllo" -> listOf("hello", "help", "held", "hell", "helicopter")
            "goverment" -> listOf("government", "governments", "governing", "governor", "govern")
            "teh" -> listOf("the", "they", "them", "then", "their")
            "recieve" -> listOf("receive", "received", "receiver", "receiving", "receives")
            "becuase" -> listOf("because", "become", "became", "causes", "cause")
            "thier" -> listOf("their", "there", "they're", "theirs", "them")
            "wierd" -> listOf("weird", "wired", "wider", "wild", "wind")
            "goin" -> listOf("going", "gone", "goes", "good", "got")
            "wats" -> listOf("whats", "what", "watch", "water", "wait")
            "corrcg" -> listOf("correct", "corrected", "correcting", "corrections", "corrector")
            "sapadu" -> listOf("saapadu", "sapten", "saptiya", "seri", "polam")
            "epdi" -> listOf("eppadi", "eppo", "epdiya", "enna", "enga")
            "seperate" -> listOf("separate", "separated", "separates", "separation", "separating")
            "definately" -> listOf("definitely", "definite", "definition", "definitive", "defined")
            "untill" -> listOf("until", "unit", "united", "unite", "unity")
            "truely" -> listOf("truly", "true", "trust", "truth", "trusted")
            "dont" -> listOf("don't", "done", "down", "doing", "does")
            "cant" -> listOf("can't", "can", "cannot", "came", "call")
            "wont" -> listOf("won't", "want", "went", "work", "word")
            "im" -> listOf("I'm", "in", "is", "it", "into")
            "youre" -> listOf("you're", "your", "yours", "you", "young")
            "doesnt" -> listOf("doesn't", "does", "done", "do", "down")
            "didnt" -> listOf("didn't", "did", "do", "doing", "done")
            "isnt" -> listOf("isn't", "is", "it", "in", "into")
            "goodmorning" -> listOf("good morning", "morning", "good", "great", "day")
            "thankyou" -> listOf("thank you", "thanks", "thank", "you", "great")
            "vaazhkai" -> listOf("vaazhkai", "vaazhga", "vaazhvom", "vaazha", "vaazhndhu")
            else -> null
        }
    }

    /**
     * Returns clean, usefulness-ranked word candidates in descending priority [best, second, third...]
     * without non-word junk, fake suffixes, or unsolicited emoji noise.
     */
    fun getRankedWordCandidates(
        context: Context? = null,
        rawWord: String,
        maxCount: Int = 3
    ): List<SuggestionItem> {
        val currentWord = rawWord.trim()
        if (currentWord.isEmpty()) return emptyList()

        val lower = currentWord.lowercase()
        val lang = if (context != null) getActiveLanguage(context) else LANG_EN

        val results = mutableListOf<SuggestionItem>()
        val seen = HashSet<String>()

        fun addCandidate(text: String, isCorrection: Boolean = false, isPrimary: Boolean = false) {
            val clean = text.trim()
            if (clean.isBlank()) return
            if (seen.add(clean.lowercase())) {
                results.add(SuggestionItem(text = clean, isCorrection = isCorrection, isPrimary = isPrimary))
            }
        }

        // Tamil Script Mode: Pure Tamil suggestions (never English/Tanglish junk)
        if (lang == LANG_TA) {
            val taDict = if (context != null) getTamilMap(context) else emptyMap()
            addCandidate(currentWord, isCorrection = false, isPrimary = true)
            for (v in taDict.values) {
                if (results.size >= maxCount) break
                if (v.startsWith(currentWord) && v != currentWord) {
                    addCandidate(v)
                }
            }
            for (w in TAMIL_COMMON_WORDS) {
                if (results.size >= maxCount) break
                if (w.startsWith(currentWord) && w != currentWord) {
                    addCandidate(w)
                }
            }
            for (w in TAMIL_COMMON_WORDS) {
                if (results.size >= maxCount) break
                addCandidate(w)
            }
            return results.take(maxCount)
        }

        val allWords = if (context != null) getWordsList(context) else (wordsList ?: emptyList())
        val isExactValidEnglish = (wordsSet?.contains(lower) == true) || allWords.contains(lower)
        val isExactValidTanglish = (lang == LANG_TANG) && (COMMON_TANGLISH_WORDS.contains(lower) || isTanglishWord(context, lower))

        // 1. Check high-confidence curated typo corrections (e.g. teh -> the, recieve -> receive)
        val curatedTypo = getCuratedTypoSuggestions(lower)
        if (curatedTypo != null && curatedTypo.isNotEmpty()) {
            val primaryTypo = matchCase(currentWord, curatedTypo[0])
            addCandidate(primaryTypo, isCorrection = true, isPrimary = true)
            for (i in 1 until curatedTypo.size) {
                if (results.size >= maxCount) break
                addCandidate(matchCase(currentWord, curatedTypo[i]))
            }
            return results.take(maxCount)
        }

        // 2. Tanglish Mode: Natural Tanglish words + clean English completions (no Tamil gibberish or "epdiu" suffixes)
        if (lang == LANG_TANG) {
            val tangDict = if (context != null) getTanglishMap(context) else emptyMap()
            val curatedTangCorrection = tangDict[lower]?.takeIf { isNaturalTanglishWord(it) && !it.equals(lower, true) }
            if (curatedTangCorrection != null) {
                addCandidate(matchCase(currentWord, curatedTangCorrection), isCorrection = true, isPrimary = true)
            } else if (isExactValidTanglish || isExactValidEnglish) {
                addCandidate(currentWord, isCorrection = false, isPrimary = true)
            }

            // Priority curated Tanglish prefixes
            for (w in COMMON_TANGLISH_WORDS) {
                if (results.size >= maxCount) break
                if (w.startsWith(lower) && !w.equals(lower, true)) {
                    addCandidate(matchCase(currentWord, w), isPrimary = results.isEmpty())
                }
            }

            // Natural Tanglish dict prefixes (strictly filtered against synthetic junk)
            for ((k, v) in tangDict) {
                if (results.size >= maxCount) break
                if (k.startsWith(lower) && isNaturalTanglishWord(v) && !v.equals(lower, true)) {
                    addCandidate(matchCase(currentWord, v), isPrimary = results.isEmpty())
                }
            }

            // Common clean English prefixes (so writing English words inside Tanglish works smoothly)
            for (w in allWords) {
                if (results.size >= maxCount) break
                if (w.startsWith(lower) && !w.equals(lower, true)) {
                    addCandidate(matchCase(currentWord, w), isPrimary = results.isEmpty())
                }
            }

            // If still short and not a known word/prefix, fuzzy match within COMMON_TANGLISH_WORDS + top English words
            if (results.isEmpty()) {
                addCandidate(currentWord, isPrimary = true)
            }
            if (results.size < maxCount && !isExactValidTanglish && !isExactValidEnglish && lower.length >= 3) {
                val fuzzy = findRankedFuzzyMatches(lower, allWords, limit = maxCount - results.size)
                for (f in fuzzy) {
                    addCandidate(matchCase(currentWord, f), isCorrection = results.isEmpty())
                }
            }

            for (fb in COMMON_TANGLISH_WORDS) {
                if (results.size >= maxCount) break
                if (fb.startsWith(lower.take(1))) addCandidate(matchCase(currentWord, fb))
            }
            return results.take(maxCount)
        }

        // 3. English Mode:
        // Unify suggestion bar primary correction with getCorrection() so what is highlighted is ALWAYS what Space commits!
        val activeAutoCorr = getCorrection(context, currentWord)
        if (activeAutoCorr != null) {
            addCandidate(activeAutoCorr, isCorrection = true, isPrimary = true)
        } else if (isExactValidEnglish) {
            addCandidate(currentWord, isCorrection = false, isPrimary = true)
        } else {
            val exactDictCorr = (if (context != null) getEnglishMap(context)[lower] else englishDict?.get(lower))
                ?.takeIf { !NON_AUTOCORRECT_WORDS.contains(lower) }
            if (exactDictCorr != null && !exactDictCorr.equals(lower, true)) {
                addCandidate(matchCase(currentWord, exactDictCorr), isCorrection = false, isPrimary = true)
            }
        }

        // Collect clean frequency-ordered prefix matches FIRST (crucial so "wri" -> "write", "writing", "written", NOT "sri"!)
        val prefixMatches = mutableListOf<String>()
        val curPrefixes = getCuratedPrefixMatches(lower, lang)
        if (curPrefixes != null) {
            for (p in curPrefixes) {
                if (!p.equals(lower, true) && !p.contains(" ")) {
                    prefixMatches.add(p)
                }
            }
        }
        val prefixBucket = when {
            lower.length >= 2 -> wordsByPrefix2?.get(lower.substring(0, 2))
            lower.length == 1 -> wordsByFirstChar?.get(lower[0])
            else -> null
        } ?: allWords

        for (w in prefixBucket) {
            if (w.length > lower.length && w.startsWith(lower)) {
                if (!prefixMatches.contains(w)) {
                    prefixMatches.add(w)
                    if (prefixMatches.size >= 8) break
                }
            }
        }

        // If user hasn't typed a valid complete word yet, check whether this looks like a typo or an incomplete prefix
        if (!isExactValidEnglish && prefixMatches.isEmpty() && lower.length >= 2) {
            val fuzzy = findRankedFuzzyMatches(lower, allWords, limit = maxCount)
            for ((idx, f) in fuzzy.withIndex()) {
                val isBestCorrection = idx == 0 && results.isEmpty()
                addCandidate(matchCase(currentWord, f), isCorrection = isBestCorrection, isPrimary = isBestCorrection)
            }
        } else {
            // Add top prefix completions (ranked by frequency in words.txt)
            for (p in prefixMatches) {
                if (results.size >= maxCount) break
                addCandidate(matchCase(currentWord, p), isCorrection = false, isPrimary = results.isEmpty())
            }
            // Also check single-edit typo candidates ONLY if fewer than maxCount prefix matches exist
            if (results.size < maxCount && lower.length >= 3 && !isExactValidEnglish) {
                val fuzzy = findRankedFuzzyMatches(lower, allWords, limit = maxCount - results.size)
                for (f in fuzzy) {
                    if (results.size >= maxCount) break
                    addCandidate(matchCase(currentWord, f), isCorrection = false, isPrimary = results.isEmpty())
                }
            }
        }

        // Keep user's typed word available if still under maxCount
        if (results.size < maxCount) {
            addCandidate(currentWord, isCorrection = false, isPrimary = results.isEmpty())
        }

        // Fill remaining slots only if genuinely needed with top clean English words
        val cleanFallbacks = listOf("the", "and", "you", "that", "with", "this", "for")
        for (fb in cleanFallbacks) {
            if (results.size >= maxCount) break
            addCandidate(matchCase(currentWord, fb))
        }

        return results.take(maxCount)
    }

    private fun findRankedFuzzyMatches(
        lower: String,
        allWords: List<String>,
        limit: Int
    ): List<String> {
        if (lower.isEmpty() || allWords.isEmpty()) return emptyList()
        return findScoredFuzzyMatches(lower, allWords, limit).map { it.first }
    }

    /**
     * Dynamic Smart Suggestions on EVERY keypress!
     * Returns 5 distinct items shaped [s1, s2, s3 (Center Primary), s4, s5].
     */
    fun getDynamicSuggestions(
        context: Context? = null,
        textBeforeCursor: String
    ): List<SuggestionItem> {
        val lang = if (context != null) getActiveLanguage(context) else LANG_EN

        // 1. Check if user is in middle of typing a word
        val currentWordMatch = Regex("[\\p{L}\\p{M}\\p{N}']+$").find(textBeforeCursor)
        val currentWord = currentWordMatch?.value ?: ""

        // Case A: No active word typing (blank field or space) -> Next-Word Prediction (5 items)
        if (currentWord.isEmpty()) {
            if (context == null || isNextWordPredictionEnabled(context)) {
                val wordsBefore = textBeforeCursor.trim().split(Regex("\\s+"))
                val lastWord = wordsBefore.lastOrNull()?.lowercase() ?: ""
                val lastTwo = if (wordsBefore.size >= 2) {
                    "${wordsBefore[wordsBefore.size - 2].lowercase()} $lastWord"
                } else null

                val predictions = when (lang) {
                    LANG_TANG -> {
                        (lastTwo?.let { TANGLISH_BIGRAMS[it] } ?: TANGLISH_BIGRAMS[lastWord])
                            ?: (lastTwo?.let { ENGLISH_BIGRAMS[it] } ?: ENGLISH_BIGRAMS[lastWord])
                    }
                    else -> {
                        (lastTwo?.let { ENGLISH_BIGRAMS[it] } ?: ENGLISH_BIGRAMS[lastWord])
                            ?: (lastTwo?.let { TANGLISH_BIGRAMS[it] } ?: TANGLISH_BIGRAMS[lastWord])
                    }
                }

                if (!predictions.isNullOrEmpty()) {
                    val distinctPreds = mutableListOf<String>()
                    for (p in predictions) {
                        if (p.isNotBlank() && !distinctPreds.any { it.equals(p, ignoreCase = true) }) {
                            distinctPreds.add(p)
                        }
                        if (distinctPreds.size >= 5) break
                    }

                    val defaultFallbacks = when (lang) {
                        LANG_TA -> TAMIL_COMMON_WORDS.take(7)
                        LANG_TANG -> listOf("naan", "enna", "eppadi", "seri", "apdiya", "super", "vaanga")
                        else -> listOf("I", "you", "the", "and", "to", "in", "it", "for")
                    }
                    for (fb in defaultFallbacks) {
                        if (distinctPreds.size >= 5) break
                        if (!distinctPreds.any { it.equals(fb, ignoreCase = true) }) {
                            distinctPreds.add(fb)
                        }
                    }

                    if (distinctPreds.size >= 5) {
                        return listOf(
                            SuggestionItem(text = distinctPreds[1], isPrimary = false),
                            SuggestionItem(text = distinctPreds[2], isPrimary = false),
                            SuggestionItem(text = distinctPreds[0], isPrimary = true),
                            SuggestionItem(text = distinctPreds[3], isPrimary = false),
                            SuggestionItem(text = distinctPreds[4], isPrimary = false)
                        )
                    }
                }
            }

            // Defaults based on language (5 items each)
            return when (lang) {
                LANG_TA -> listOf(
                    SuggestionItem("ஆமாம்"),
                    SuggestionItem("நான்"),
                    SuggestionItem("நீங்கள்", isPrimary = true),
                    SuggestionItem("என்ன"),
                    SuggestionItem("இல்லை")
                )
                LANG_TANG -> listOf(
                    SuggestionItem("seri"),
                    SuggestionItem("naan"),
                    SuggestionItem("enna", isPrimary = true),
                    SuggestionItem("eppadi"),
                    SuggestionItem("apdiya")
                )
                else -> listOf(
                    SuggestionItem("and"),
                    SuggestionItem("I"),
                    SuggestionItem("you", isPrimary = true),
                    SuggestionItem("the"),
                    SuggestionItem("to")
                )
            }
        }

        // Case B: User is actively typing `currentWord` -> fetch 5 cleanly ranked items & center best
        val ranked = getRankedWordCandidates(context, currentWord, maxCount = 5)
        val center = ranked.firstOrNull() ?: SuggestionItem(currentWord, isPrimary = true)
        val others = ranked.drop(1).toMutableList()

        val fallbacks = when (lang) {
            LANG_TA -> TAMIL_COMMON_WORDS
            LANG_TANG -> listOf("naan", "enna", "eppadi", "seri", "apdiya", "super")
            else -> listOf("the", "and", "you", "that", "to", "good")
        }
        if (!others.any { it.text.equals(currentWord, true) } && !center.text.equals(currentWord, true)) {
            others.add(0, SuggestionItem(currentWord))
        }
        for (fb in fallbacks) {
            if (others.size >= 4) break
            val formatted = matchCase(currentWord, fb)
            if (!formatted.equals(center.text, true) && !others.any { it.text.equals(formatted, true) }) {
                others.add(SuggestionItem(formatted))
            }
        }

        return listOf(
            SuggestionItem(text = others.getOrElse(0) { SuggestionItem(currentWord) }.text, isPrimary = false),
            SuggestionItem(text = others.getOrElse(1) { SuggestionItem("the") }.text, isPrimary = false),
            SuggestionItem(text = center.text, isCorrection = center.isCorrection, isPrimary = true),
            SuggestionItem(text = others.getOrElse(2) { SuggestionItem("and") }.text, isPrimary = false),
            SuggestionItem(text = others.getOrElse(3) { SuggestionItem("you") }.text, isPrimary = false)
        )
    }

    private fun getCuratedPrefixMatches(prefix: String, lang: String): List<String>? {
        if (lang == LANG_TANG) {
            when (prefix) {
                "ep" -> return listOf("eppadi", "eppo", "eppovum")
                "sap" -> return listOf("saapadu", "saptiya", "sapten")
                "enna" -> return listOf("enna panra", "enna da", "enna achu")
                "illa" -> return listOf("illa da", "illa ma", "illaye")
                "pan" -> return listOf("panra", "panren", "panniten")
                "va" -> return listOf("vaanga", "varen", "varriya")
            }
        }
        if (lang == LANG_EN) {
            when (prefix) {
                "th" -> return listOf("the", "this", "that")
                "go" -> return listOf("good", "going", "got")
                "wh" -> return listOf("what", "where", "when")
                "pl" -> return listOf("please", "plan", "play")
                "wr" -> return listOf("write", "writing", "wrong")
                "wri" -> return listOf("write", "writing", "written")
            }
        }
        return null
    }

    private fun findPrefixMatches(context: Context, prefix: String, lang: String): List<String> {
        val results = mutableListOf<String>()

        val primaryMap = when (lang) {
            LANG_TA -> getTamilMap(context)
            LANG_TANG -> getTanglishMap(context)
            else -> getEnglishMap(context)
        }

        for (key in primaryMap.keys) {
            if (key.startsWith(prefix)) {
                val value = primaryMap[key] ?: key
                if (!results.contains(value)) {
                    results.add(value)
                }
            }
            if (results.size >= 5) return results
        }

        // Secondary fallback
        if (lang == LANG_TANG) {
            val enMap = getEnglishMap(context)
            for (key in enMap.keys) {
                if (key.startsWith(prefix)) {
                    val value = enMap[key] ?: key
                    if (!results.contains(value)) results.add(value)
                }
                if (results.size >= 5) break
            }
        } else if (lang == LANG_EN) {
            val tangMap = getTanglishMap(context)
            for (key in tangMap.keys) {
                if (key.startsWith(prefix)) {
                    val value = tangMap[key] ?: key
                    if (!results.contains(value)) results.add(value)
                }
                if (results.size >= 5) break
            }
        }

        return results
    }

    fun isSwipeTypingEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_SWIPE_TYPING, false)
    }

    fun setSwipeTypingEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SWIPE_TYPING, enabled).apply()
    }

    fun isSmartPunctuationEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_SMART_PUNCTUATION, true)
    }

    fun setSmartPunctuationEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SMART_PUNCTUATION, enabled).apply()
    }

    fun matchSwipeTrajectory(context: Context?, visitedChars: List<Char>): List<String> {
        if (visitedChars.size < 2) return emptyList()

        val startChar = visitedChars.first().lowercaseChar()
        val endChar = visitedChars.last().lowercaseChar()
        val words = wordsByFirstChar?.get(startChar)
            ?: wordsList
            ?: if (context != null) {
                getWordsList(context)
                wordsByFirstChar?.get(startChar) ?: wordsList ?: emptyList()
            } else emptyList()

        // Deduplicate consecutive letters in visitedChars
        val collapsedVisited = mutableListOf<Char>()
        for (c in visitedChars) {
            val lower = c.lowercaseChar()
            if (collapsedVisited.isEmpty() || collapsedVisited.last() != lower) {
                collapsedVisited.add(lower)
            }
        }

        fun isSubsequence(w: String, visited: List<Char>): Boolean {
            var vIdx = 0
            for (i in w.indices) {
                val c = w[i]
                var found = false
                while (vIdx < visited.size) {
                    if (visited[vIdx] == c) {
                        found = true
                        vIdx++
                        break
                    }
                    vIdx++
                }
                if (!found) return false
            }
            return true
        }

        val rankMap = wordFrequencyRank
        val directMatches = mutableListOf<String>()
        for (word in words) {
            if (word.length < 2) continue
            if (word.first() != startChar || word.last() != endChar) continue

            // Collapse consecutive letters in candidate word (e.g. "hello" -> "helo")
            val collapsedWord = StringBuilder()
            for (ch in word) {
                if (collapsedWord.isEmpty() || collapsedWord.last() != ch) {
                    collapsedWord.append(ch)
                }
            }

            if (isSubsequence(collapsedWord.toString(), collapsedVisited)) {
                directMatches.add(word)
                if (directMatches.size >= 40) break
            }
        }

        // Rank by length closeness first, then dictionary frequency rank (most common words win ties)
        directMatches.sortWith(
            compareBy<String> { kotlin.math.abs(it.length - collapsedVisited.size) }
                .thenBy { rankMap?.get(it) ?: Int.MAX_VALUE }
        )
        return directMatches.take(5)
    }

    fun matchCase(original: String, target: String): String {
        return when {
            original.all { it.isUpperCase() } -> target.uppercase()
            original.firstOrNull()?.isUpperCase() == true -> target.replaceFirstChar { it.uppercase() }
            else -> target
        }
    }
}
