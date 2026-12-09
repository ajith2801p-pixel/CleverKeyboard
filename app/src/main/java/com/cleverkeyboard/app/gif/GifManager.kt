package com.cleverkeyboard.app.gif

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class GifItem(
    val id: String,
    val title: String,
    val gifUrl: String,
    val previewUrl: String,
    val tags: List<String> = emptyList(),
    var isFavorite: Boolean = false
)

object GifManager {
    private const val PREFS_NAME = "clever_gif_prefs"
    private const val KEY_RECENTS = "recent_gifs_json"
    private const val KEY_FAVORITES = "favorite_gifs_json"
    private const val MAX_RECENTS = 40

    val CATEGORIES = listOf(
        "🔥 Trending",
        "🎭 Tamil Memes",
        "😂 Laugh & LOL",
        "❤️ Love & Cute",
        "🎉 Party & Dance",
        "👏 Applause & Yes",
        "😮 OMG & Shock",
        "😢 Sad & Cry",
        "☕ Morning & Tea",
        "🔥 Fire & Swag",
        "😴 Good Night",
        "⭐ Favorites",
        "🕒 Recent"
    )

    val CURATED_GIFS = listOf(
        // ==========================================
        // 1. TRENDING & VIRAL REACTION GIFS
        // ==========================================
        GifItem("1", "Cat Vibing Dancing", "https://media.giphy.com/media/jpbnoe3UIa8TU8LM13/giphy.gif", "https://media.giphy.com/media/jpbnoe3UIa8TU8LM13/200w.gif", listOf("cat", "vibe", "music", "dance", "trending", "party")),
        GifItem("2", "Minion Laughing", "https://media.giphy.com/media/MOWPkhJx7Mzx6/giphy.gif", "https://media.giphy.com/media/MOWPkhJx7Mzx6/200w.gif", listOf("minion", "laugh", "happy", "trending", "lol", "funny")),
        GifItem("3", "Gatsby Champagne Cheers", "https://media.giphy.com/media/g9582DNuQppxC/giphy.gif", "https://media.giphy.com/media/g9582DNuQppxC/200w.gif", listOf("party", "celebrate", "cheers", "gatsby", "trending", "yes", "drink")),
        GifItem("4", "Leo Pointing Screen", "https://media.giphy.com/media/kd9BlRovbPOykLBMqX/giphy.gif", "https://media.giphy.com/media/kd9BlRovbPOykLBMqX/200w.gif", listOf("pointing", "leo", "trending", "yes", "look", "meme")),
        GifItem("5", "Khaby Lame Easy Shrug", "https://media.giphy.com/media/AAsj7jdrHjtp6/giphy.gif", "https://media.giphy.com/media/AAsj7jdrHjtp6/200w.gif", listOf("khaby", "shrug", "easy", "obviously", "trending", "funny")),
        GifItem("6", "Drake Hotline Yes", "https://media.giphy.com/media/3o7TKF1fSIs1R19B8k/giphy.gif", "https://media.giphy.com/media/3o7TKF1fSIs1R19B8k/200w.gif", listOf("drake", "yes", "agree", "cool", "trending")),
        GifItem("7", "Roll Safe Smart Guy", "https://media.giphy.com/media/d3mlE7uhX8KFgEmY/giphy.gif", "https://media.giphy.com/media/d3mlE7uhX8KFgEmY/200w.gif", listOf("smart", "think", "brain", "meme", "trending", "clever")),
        GifItem("8", "Confused John Travolta", "https://media.giphy.com/media/g01ZnwAUvutuK8GIQn/giphy.gif", "https://media.giphy.com/media/g01ZnwAUvutuK8GIQn/200w.gif", listOf("confused", "where", "travolta", "lost", "trending", "meme")),
        GifItem("9", "Popcorn Drama Watching", "https://media.giphy.com/media/gl0mkIZOW6Nwc/giphy.gif", "https://media.giphy.com/media/gl0mkIZOW6Nwc/200w.gif", listOf("popcorn", "eating", "drama", "watching", "trending", "tea")),
        GifItem("10", "Mind Blown Galaxy", "https://media.giphy.com/media/26ufdipQqU2lhNA4g/giphy.gif", "https://media.giphy.com/media/26ufdipQqU2lhNA4g/200w.gif", listOf("mindblown", "shocked", "omg", "wow", "trending")),

        // ==========================================
        // 2. TAMIL & TANGLISH MEMES & COMEDY
        // ==========================================
        GifItem("t1", "Vadivelu Aahaa Laugh", "https://media.giphy.com/media/10yXFkBJ0MwGQg/giphy.gif", "https://media.giphy.com/media/10yXFkBJ0MwGQg/200w.gif", listOf("vadivelu", "tamil", "tanglish", "aahaa", "laugh", "meme", "comedy")),
        GifItem("t2", "Vadivelu Epdi Expression", "https://media.giphy.com/media/3o7btUg349PB8mAMNO/giphy.gif", "https://media.giphy.com/media/3o7btUg349PB8mAMNO/200w.gif", listOf("vadivelu", "tamil", "tanglish", "shock", "meme", "reaction")),
        GifItem("t3", "Rajinikanth Sunglasses Swag", "https://media.giphy.com/media/d4zHnLjdy48Cc/giphy.gif", "https://media.giphy.com/media/d4zHnLjdy48Cc/200w.gif", listOf("rajini", "rajinikanth", "thalaivar", "swag", "superstar", "tamil", "style", "mass")),
        GifItem("t4", "Vijay Mass Swag Smile", "https://media.giphy.com/media/3oEjI6SIIHBdRxXI40/giphy.gif", "https://media.giphy.com/media/3oEjI6SIIHBdRxXI40/200w.gif", listOf("vijay", "thalapathy", "tamil", "mass", "smile", "swag", "tanglish")),
        GifItem("t5", "Ajith Thala Salute Swag", "https://media.giphy.com/media/26AHONQ79FdWZhAI0/giphy.gif", "https://media.giphy.com/media/26AHONQ79FdWZhAI0/200w.gif", listOf("ajith", "thala", "tamil", "mass", "salute", "style", "ak")),
        GifItem("t6", "Santhanam Sarcastic Smile", "https://media.giphy.com/media/26n61r3OWsjNrxHQI/giphy.gif", "https://media.giphy.com/media/26n61r3OWsjNrxHQI/200w.gif", listOf("santhanam", "tamil", "comedy", "funny", "sarcasm", "tanglish")),
        GifItem("t7", "Goundamani Senthil Comedy", "https://media.giphy.com/media/l4pTfx2qLszoacZRS/giphy.gif", "https://media.giphy.com/media/l4pTfx2qLszoacZRS/200w.gif", listOf("goundamani", "senthil", "tamil", "comedy", "retro", "funny")),
        GifItem("t8", "Vivek Thinking Joke", "https://media.giphy.com/media/xT9IgzoKnwFNmISR8I/giphy.gif", "https://media.giphy.com/media/xT9IgzoKnwFNmISR8I/200w.gif", listOf("vivek", "tamil", "comedy", "thinking", "laugh", "tanglish")),
        GifItem("t9", "Vadivelu Naanum Rowdy Thaan", "https://media.giphy.com/media/l1J9EdzfOSgfyueLm/giphy.gif", "https://media.giphy.com/media/l1J9EdzfOSgfyueLm/200w.gif", listOf("vadivelu", "rowdy", "tamil", "meme", "comedy", "dialogue")),
        GifItem("t10", "Dhanush Kolaveri Swag", "https://media.giphy.com/media/3o6Zt481isNVuQI1l6/giphy.gif", "https://media.giphy.com/media/3o6Zt481isNVuQI1l6/200w.gif", listOf("dhanush", "kolaveri", "tamil", "music", "dance", "tanglish")),

        // ==========================================
        // 3. LAUGH & COMEDY GIFS
        // ==========================================
        GifItem("23", "Baby Laughing Hysterically", "https://media.giphy.com/media/26n6Gx9moCgs1qx9K/giphy.gif", "https://media.giphy.com/media/26n6Gx9moCgs1qx9K/200w.gif", listOf("laugh", "baby", "cute", "lol", "funny", "haha")),
        GifItem("24", "Shaq Shimmy Laugh", "https://media.giphy.com/media/UO5elnTqo4vSg/giphy.gif", "https://media.giphy.com/media/UO5elnTqo4vSg/200w.gif", listOf("shaq", "shimmy", "laugh", "happy", "funny", "cat")),
        GifItem("25", "Steve Carell Office Chuckle", "https://media.giphy.com/media/cXblnKXr2BQOaYnTni/giphy.gif", "https://media.giphy.com/media/cXblnKXr2BQOaYnTni/200w.gif", listOf("theoffice", "michael", "laugh", "giggle", "funny")),
        GifItem("26", "Ricky Gervais Hysterical", "https://media.giphy.com/media/hvq8ONQhQ1XLq/giphy.gif", "https://media.giphy.com/media/hvq8ONQhQ1XLq/200w.gif", listOf("laugh", "dead", "spit", "funny", "lol")),
        GifItem("27", "Ryan Gosling Giggle", "https://media.giphy.com/media/8fen5LSZcHQ5O/giphy.gif", "https://media.giphy.com/media/8fen5LSZcHQ5O/200w.gif", listOf("laugh", "evil", "gasp", "funny", "smile")),
        GifItem("28", "Dog Laughing Smirk", "https://media.giphy.com/media/9w9Z2ZOjODb96/giphy.gif", "https://media.giphy.com/media/9w9Z2ZOjODb96/200w.gif", listOf("dog", "smirk", "laugh", "funny", "pets")),
        GifItem("29", "Spongebob Laughing", "https://media.giphy.com/media/BQUITFiYVtNte/giphy.gif", "https://media.giphy.com/media/BQUITFiYVtNte/200w.gif", listOf("spongebob", "laugh", "funny", "cartoon")),

        // ==========================================
        // 4. LOVE, CUTE & ROMANCE
        // ==========================================
        GifItem("30", "Bubu Dudu Bear Hug", "https://media.giphy.com/media/KL7xA3fLx7bna/giphy.gif", "https://media.giphy.com/media/KL7xA3fLx7bna/200w.gif", listOf("love", "hug", "bear", "cute", "romance", "couple")),
        GifItem("31", "Heart Explosion Sparkling", "https://media.giphy.com/media/26BRv0ThflsHCqDrG/giphy.gif", "https://media.giphy.com/media/26BRv0ThflsHCqDrG/200w.gif", listOf("love", "heart", "cute", "kiss", "romance")),
        GifItem("32", "Baby Blowing Sweet Kiss", "https://media.giphy.com/media/l41lI4bYmcsPJX9Go/giphy.gif", "https://media.giphy.com/media/l41lI4bYmcsPJX9Go/200w.gif", listOf("kiss", "love", "baby", "sweet", "muah")),
        GifItem("33", "Pusheen Cat Heart", "https://media.giphy.com/media/S604D5NhkhPgSPpwta/giphy.gif", "https://media.giphy.com/media/S604D5NhkhPgSPpwta/200w.gif", listOf("pusheen", "cat", "love", "heart", "cute")),
        GifItem("34", "Cute Puppy Hearts", "https://media.giphy.com/media/uw0KpagtwEJtC/giphy.gif", "https://media.giphy.com/media/uw0KpagtwEJtC/200w.gif", listOf("puppy", "dog", "cute", "love", "heart")),
        GifItem("35", "Warm Tight Hug", "https://media.giphy.com/media/EvYHHSntaIl5m/giphy.gif", "https://media.giphy.com/media/EvYHHSntaIl5m/200w.gif", listOf("hug", "love", "comfort", "friends", "tight")),

        // ==========================================
        // 5. PARTY, DANCE & CELEBRATION
        // ==========================================
        GifItem("36", "Carlton Fresh Prince Dance", "https://media.giphy.com/media/pa37AAGzKXoek/giphy.gif", "https://media.giphy.com/media/pa37AAGzKXoek/200w.gif", listOf("dance", "carlton", "funny", "party", "celebrate")),
        GifItem("37", "Happy Kid Celebration Dance", "https://media.giphy.com/media/artj92V8o75VPL7AeQ/giphy.gif", "https://media.giphy.com/media/artj92V8o75VPL7AeQ/200w.gif", listOf("party", "dance", "happy", "excited", "yes")),
        GifItem("38", "Snoopy Happy Dance", "https://media.giphy.com/media/14qb1Uhf40ndw4/giphy.gif", "https://media.giphy.com/media/14qb1Uhf40ndw4/200w.gif", listOf("dance", "snoopy", "happy", "party", "cute")),
        GifItem("39", "Disco Dancing Rainbow", "https://media.giphy.com/media/blSTtZehjAZ8I/giphy.gif", "https://media.giphy.com/media/blSTtZehjAZ8I/200w.gif", listOf("dance", "disco", "music", "party", "club")),
        GifItem("40", "Champagne Bottle Spray", "https://media.giphy.com/media/26tOZ42Mg6pbTUPHW/giphy.gif", "https://media.giphy.com/media/26tOZ42Mg6pbTUPHW/200w.gif", listOf("champagne", "celebrate", "party", "winner")),

        // ==========================================
        // 6. APPLAUSE, THUMBS UP & YES
        // ==========================================
        GifItem("41", "Office Standing Ovation", "https://media.giphy.com/media/nbvFVPiEiJH6JOGIok/giphy.gif", "https://media.giphy.com/media/nbvFVPiEiJH6JOGIok/200w.gif", listOf("applause", "clap", "bravo", "yes", "respect")),
        GifItem("42", "Obama Double Thumbs Up", "https://media.giphy.com/media/3o7abKhOpu0NwenH3O/giphy.gif", "https://media.giphy.com/media/3o7abKhOpu0NwenH3O/200w.gif", listOf("thumbsup", "yes", "ok", "good", "obama")),
        GifItem("43", "Jack Nicholson Nodding Yes", "https://media.giphy.com/media/10Jpr9KSaXLchW/giphy.gif", "https://media.giphy.com/media/10Jpr9KSaXLchW/200w.gif", listOf("yes", "agree", "nod", "thumbsup", "creepy")),
        GifItem("44", "Rock Eyebrow Raise", "https://media.giphy.com/media/5zkHGrgdd5Hu6DsYuj/giphy.gif", "https://media.giphy.com/media/5zkHGrgdd5Hu6DsYuj/200w.gif", listOf("therock", "eyebrow", "sus", "look", "meme")),
        GifItem("45", "Epic High Five", "https://media.giphy.com/media/3oEjHV0z8S7WM4MwnK/giphy.gif", "https://media.giphy.com/media/3oEjHV0z8S7WM4MwnK/200w.gif", listOf("highfive", "yes", "team", "friends", "win")),

        // ==========================================
        // 7. OMG, SHOCKED & MIND BLOWN
        // ==========================================
        GifItem("46", "Dramatic Chipmunk Gopher", "https://media.giphy.com/media/kKdgdegbqyYZa/giphy.gif", "https://media.giphy.com/media/kKdgdegbqyYZa/200w.gif", listOf("omg", "shocked", "drama", "look", "meme")),
        GifItem("47", "Steve Carell NO GOD NO", "https://media.giphy.com/media/12XMGIWtrHBl5e/giphy.gif", "https://media.giphy.com/media/12XMGIWtrHBl5e/200w.gif", listOf("no", "stop", "never", "hate", "theoffice")),
        GifItem("48", "Pikachu Shocked Face", "https://media.giphy.com/media/6nWhy3NdSTmBQEDzdT/giphy.gif", "https://media.giphy.com/media/6nWhy3NdSTmBQEDzdT/200w.gif", listOf("pikachu", "shocked", "omg", "pokemon", "meme")),
        GifItem("49", "Cat Jaw Drop Shocked", "https://media.giphy.com/media/MDJ9IbxxvDUQM/giphy.gif", "https://media.giphy.com/media/MDJ9IbxxvDUQM/200w.gif", listOf("cat", "shock", "omg", "wow", "cute")),
        GifItem("50", "Jim Carrey Shocked Spit", "https://media.giphy.com/media/3o7WIwkSmw32NgXvTG/giphy.gif", "https://media.giphy.com/media/3o7WIwkSmw32NgXvTG/200w.gif", listOf("shocked", "spit", "omg", "funny", "carrey")),

        // ==========================================
        // 8. SAD, CRY & TEARS
        // ==========================================
        GifItem("51", "Crying River of Tears", "https://media.giphy.com/media/L95W4wvxxB1G8/giphy.gif", "https://media.giphy.com/media/L95W4wvxxB1G8/200w.gif", listOf("sad", "cry", "tears", "emotional", "sobbing")),
        GifItem("52", "Sad Puppy Dog Eyes", "https://media.giphy.com/media/OPU6wzx8JrHna/giphy.gif", "https://media.giphy.com/media/OPU6wzx8JrHna/200w.gif", listOf("sad", "please", "cry", "puppy", "cute")),
        GifItem("53", "Rainy Window Rainy Day", "https://media.giphy.com/media/d2lcHJTG5Tscg/giphy.gif", "https://media.giphy.com/media/d2lcHJTG5Tscg/200w.gif", listOf("sad", "rain", "window", "alone", "mood")),
        GifItem("54", "Cat Crying Thumbs Up", "https://media.giphy.com/media/9Y5BbDSkSTiY8/giphy.gif", "https://media.giphy.com/media/9Y5BbDSkSTiY8/200w.gif", listOf("cat", "cry", "thumbsup", "sad", "meme")),

        // ==========================================
        // 9. MORNING, COFFEE, TEA & THANKS
        // ==========================================
        GifItem("55", "Steaming Morning Coffee", "https://media.giphy.com/media/hPTZgtzfRIB5Nfb5rL/giphy.gif", "https://media.giphy.com/media/hPTZgtzfRIB5Nfb5rL/200w.gif", listOf("coffee", "tea", "morning", "drink", "cafe", "cup")),
        GifItem("56", "Namaste Thank You So Much", "https://media.giphy.com/media/BYoRqTmcgzHcL9TCy1/giphy.gif", "https://media.giphy.com/media/BYoRqTmcgzHcL9TCy1/200w.gif", listOf("thanks", "thank you", "grateful", "namaste", "blessed")),
        GifItem("57", "Good Morning Sunshine", "https://media.giphy.com/media/3o6Zt6KHxJTbXCnSvu/giphy.gif", "https://media.giphy.com/media/3o6Zt6KHxJTbXCnSvu/200w.gif", listOf("morning", "sunshine", "wakeup", "goodmorning")),
        GifItem("58", "Snoozing Sleeping Puppy", "https://media.giphy.com/media/mguPrVJAnEHIY/giphy.gif", "https://media.giphy.com/media/mguPrVJAnEHIY/200w.gif", listOf("sleep", "tired", "bed", "goodnight", "puppy")),
        GifItem("59", "Cat Sleeping Cozy", "https://media.giphy.com/media/13CoXDiaCcCoyk/giphy.gif", "https://media.giphy.com/media/13CoXDiaCcCoyk/200w.gif", listOf("sleep", "cat", "goodnight", "tired", "bed")),

        // ==========================================
        // 10. FIRE, LIT & COOL SWAG
        // ==========================================
        GifItem("60", "Elmo Fire Rise", "https://media.giphy.com/media/yr7n0u3qzO9nG/giphy.gif", "https://media.giphy.com/media/yr7n0u3qzO9nG/200w.gif", listOf("fire", "elmo", "flame", "lit", "chaos", "meme")),
        GifItem("61", "Deal With It 8-bit Glasses", "https://media.giphy.com/media/v9G3NGByE9x16/giphy.gif", "https://media.giphy.com/media/v9G3NGByE9x16/200w.gif", listOf("dealwithit", "sunglasses", "swag", "cool", "fire")),
        GifItem("62", "Snoop Dogg Smoking Swag", "https://media.giphy.com/media/10Le4bHgYBDuWA/giphy.gif", "https://media.giphy.com/media/10Le4bHgYBDuWA/200w.gif", listOf("snoop", "swag", "dance", "cool", "lit")),
        GifItem("63", "Boom Explosion Fire", "https://media.giphy.com/media/ceHKY8zdRO2OI/giphy.gif", "https://media.giphy.com/media/ceHKY8zdRO2OI/200w.gif", listOf("fire", "explosion", "boom", "lit", "action"))
    )

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getImmediateGifs(context: Context, queryOrCat: String): List<GifItem> {
        val catClean = queryOrCat.replace(Regex("[^a-zA-Z]"), "").lowercase().trim()
        if (catClean == "recent") {
            val recents = getRecentGifs(context)
            return if (recents.isNotEmpty()) recents else CURATED_GIFS.take(12)
        }
        if (catClean == "favorites" || catClean == "favorite") {
            val favs = getFavoriteGifs(context)
            return if (favs.isNotEmpty()) favs else CURATED_GIFS.take(12)
        }
        return searchGifs(queryOrCat)
    }

    suspend fun fetchGifs(context: Context, queryOrCat: String): List<GifItem> {
        val catClean = queryOrCat.replace(Regex("[^a-zA-Z]"), "").lowercase().trim()

        if (catClean == "recent") {
            val recents = getRecentGifs(context)
            return if (recents.isNotEmpty()) recents else CURATED_GIFS.take(12)
        }

        if (catClean == "favorites" || catClean == "favorite") {
            val favs = getFavoriteGifs(context)
            return if (favs.isNotEmpty()) favs else CURATED_GIFS.take(12)
        }

        // Live Tenor integration when online
        try {
            val online = if (catClean == "trending" || queryOrCat.isBlank()) {
                TenorApiClient.getTrendingGifs(context, limit = 30)
            } else {
                TenorApiClient.searchGifs(queryOrCat, context, limit = 30)
            }
            if (online.isNotEmpty()) return online
        } catch (_: Exception) {}

        // Immediate high-speed curated fallback
        return searchGifs(queryOrCat)
    }

    fun getGifsForCategory(category: String): List<GifItem> {
        val catClean = category.replace(Regex("[^a-zA-Z]"), "").lowercase().trim()
        if (catClean.contains("trending") || catClean.isBlank()) {
            return CURATED_GIFS
        }
        val matches = CURATED_GIFS.filter { gif ->
            gif.tags.any { tag -> tag.contains(catClean) || catClean.contains(tag) }
        }
        return matches
    }

    fun searchGifs(query: String): List<GifItem> {
        val q = query.lowercase().trim()
        if (q.isBlank() || q == "trending") return CURATED_GIFS

        val tokens = q.split(" ", "_", "-", ",", "/").filter { it.isNotBlank() }
        return CURATED_GIFS.filter { gif ->
            val titleLower = gif.title.lowercase()
            tokens.any { token ->
                titleLower.contains(token) ||
                gif.tags.any { tag -> tag.contains(token) || (tag.length >= 4 && token.contains(tag)) }
            }
        }
    }

    // =========================================================================
    // Recently Used & Favorite GIFs Persistence
    // =========================================================================

    @Synchronized
    fun saveRecentGif(context: Context, item: GifItem) {
        try {
            val list = getRecentGifs(context).toMutableList()
            list.removeAll { it.id == item.id || it.gifUrl == item.gifUrl }
            list.add(0, item)
            val trimmed = list.take(MAX_RECENTS)

            val array = JSONArray()
            for (gif in trimmed) {
                array.put(JSONObject().apply {
                    put("id", gif.id)
                    put("title", gif.title)
                    put("gifUrl", gif.gifUrl)
                    put("previewUrl", gif.previewUrl)
                })
            }
            getPrefs(context).edit().putString(KEY_RECENTS, array.toString()).apply()
        } catch (_: Exception) {}
    }

    fun getRecentGifs(context: Context): List<GifItem> {
        val json = getPrefs(context).getString(KEY_RECENTS, null) ?: return emptyList()
        val list = mutableListOf<GifItem>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    GifItem(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        gifUrl = obj.getString("gifUrl"),
                        previewUrl = obj.getString("previewUrl")
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    @Synchronized
    fun toggleFavorite(context: Context, item: GifItem): Boolean {
        val list = getFavoriteGifs(context).toMutableList()
        val exists = list.any { it.id == item.id || it.gifUrl == item.gifUrl }
        val newFav = !exists
        if (exists) {
            list.removeAll { it.id == item.id || it.gifUrl == item.gifUrl }
        } else {
            list.add(0, item.copy(isFavorite = true))
        }

        try {
            val array = JSONArray()
            for (gif in list) {
                array.put(JSONObject().apply {
                    put("id", gif.id)
                    put("title", gif.title)
                    put("gifUrl", gif.gifUrl)
                    put("previewUrl", gif.previewUrl)
                })
            }
            getPrefs(context).edit().putString(KEY_FAVORITES, array.toString()).apply()
        } catch (_: Exception) {}
        return newFav
    }

    fun getFavoriteGifs(context: Context): List<GifItem> {
        val json = getPrefs(context).getString(KEY_FAVORITES, null) ?: return emptyList()
        val list = mutableListOf<GifItem>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    GifItem(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        gifUrl = obj.getString("gifUrl"),
                        previewUrl = obj.getString("previewUrl"),
                        isFavorite = true
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }
}
