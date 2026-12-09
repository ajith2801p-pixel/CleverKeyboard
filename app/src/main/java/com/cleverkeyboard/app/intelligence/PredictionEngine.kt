package com.cleverkeyboard.app.intelligence

import android.content.Context
import com.cleverkeyboard.app.autocorrect.AutoCorrectManager
import com.cleverkeyboard.app.autocorrect.SuggestionItem

class PredictionEngine private constructor(private val context: Context) {

    private val personalVocab = PersonalVocabularyManager.getInstance(context)
    private val grammarEngine = GrammarCorrectionEngine.getInstance(context)
    private val sentenceEngine = SentenceCompletionEngine.getInstance(context)
    private val settings = IntelligenceSettingsManager.getInstance(context)

    companion object {
        @Volatile
        private var instance: PredictionEngine? = null

        fun getInstance(context: Context): PredictionEngine {
            return instance ?: synchronized(this) {
                instance ?: PredictionEngine(context.applicationContext).also { instance = it }
            }
        }

        // Contextual Trigrams (Two previous words -> list of next words)
        private val ENGLISH_TRIGRAMS = mapOf(
            "i am" to listOf("going", "fine", "ready", "here", "happy"),
            "am going" to listOf("to", "home", "there", "out", "now"),
            "i was" to listOf("thinking", "going", "wondering", "saying", "there"),
            "going to" to listOf("college", "work", "sleep", "the", "meet"),
            "thank you" to listOf("so much", "for", "very much", "again"),
            "thanks for" to listOf("the update", "your help", "sharing", "everything"),
            "how are" to listOf("you", "things", "you today"),
            "where are" to listOf("you", "we", "you going"),
            "what are" to listOf("you", "the plans", "your thoughts"),
            "where are you" to listOf("going", "now", "heading", "from", "at"),
            "how are you" to listOf("doing", "feeling", "today", "now"),
            "what are you" to listOf("doing", "thinking", "planning", "working on"),
            "what time" to listOf("is it", "will you", "should we"),
            "let me" to listOf("know", "check", "see", "call you"),
            "let me know" to listOf("when you are free", "if needed", "once done"),
            "could you" to listOf("please", "share", "help me", "send", "check"),
            "can you" to listOf("please", "send", "help", "call me", "check"),
            "nice to" to listOf("meet you", "see you", "hear from you"),
            "call me" to listOf("later", "back", "tonight"),
            "looking forward" to listOf("to hearing", "to seeing you", "to working"),
            "i would" to listOf("like to", "love to", "prefer", "suggest"),
            "i will" to listOf("send", "call you", "be there", "let you know"),
            "hope you" to listOf("are well", "are fine", "liked it"),
            "on my" to listOf("way", "side", "phone"),
            "on the" to listOf("way", "phone", "other hand"),
            "talk to" to listOf("you", "you later", "you soon"),
            "see you" to listOf("soon", "later", "tomorrow")
        )

        private val TAMIL_BIGRAMS = mapOf(
            "எப்படி" to listOf("இருக்கீங்க", "இருக்க", "போகுது"),
            "என்ன" to listOf("பண்ற", "ஆச்சு", "விஷயம்"),
            "நான்" to listOf("வர்றேன்", "நல்லா", "இருக்கேன்"),
            "ரொம்ப" to listOf("நன்றி", "நல்லா", "சந்தோஷம்"),
            "நீங்கள்" to listOf("எப்படி", "எங்க", "வந்தீங்களா"),
            "சாப்பாடு" to listOf("ஆச்சா", "சாப்பிட்டீங்களா", "நல்லா")
        )

        private val FALLBACK_WORDS_EN = listOf("I", "the", "you", "and", "to", "is")
        private val FALLBACK_WORDS_TANG = listOf("enna", "eppadi", "seri", "naan", "apdiya", "super")
        private val FALLBACK_WORDS_TA = listOf("நான்", "எப்படி", "நன்றி", "சரி", "ஆமாம்", "இல்லை")
    }

    /**
     * Generates 3 to 5 ranked, context-aware suggestions for the keyboard suggestion bar.
     * Execution time: < 10ms.
     */
    fun getContextualSuggestions(
        typingContext: TypingContext,
        maxSuggestions: Int = 5
    ): List<SuggestionItem> {
        val results = mutableListOf<SuggestionItem>()
        val seen = mutableSetOf<String>()

        fun addSuggestion(text: String, isCorrection: Boolean = false, isPrimary: Boolean = false) {
            val normalized = text.trim()
            if (normalized.isNotBlank() && !seen.contains(normalized.lowercase())) {
                seen.add(normalized.lowercase())
                results.add(SuggestionItem(text = normalized, isCorrection = isCorrection, isPrimary = isPrimary))
            }
        }

        val currWord = typingContext.currentWord
        val prevWord = typingContext.previousWord.lowercase()
        val twoBack = typingContext.twoWordsBack.lowercase()

        // 1. Real-Time Grammar Correction (Module 3) - show at word boundary so active-word autocorrect stays primary
        if (currWord.isEmpty() && settings.isGrammarCheckEnabled && typingContext.currentSentence.isNotBlank()) {
            val grammarFix = grammarEngine.checkLocalGrammar(typingContext.currentSentence)
            if (grammarFix != null && grammarFix.correctedText.isNotBlank() && grammarFix.correctedText.length <= 24) {
                addSuggestion(grammarFix.correctedText, isCorrection = true, isPrimary = true)
            }
        }

        // 2. Active Typing Mode (user is typing a word)
        if (currWord.isNotEmpty()) {
            // A. Check Personal Vocabulary first (user's own learned words & exact abbreviations, works from 2+ letters)
            if (settings.isPersonalizedLearningEnabled && AutoCorrectManager.isPersonalizedSuggestionsEnabled(context)) {
                val personalMatches = personalVocab.getMatchingWords(currWord, limit = 2)
                for (p in personalMatches) {
                    if (results.size >= maxSuggestions) break
                    addSuggestion(p, isCorrection = false, isPrimary = results.isEmpty())
                }
            }

            // B. Fetch strictly ranked word completions & typo fixes (no dist1 junk, no 🙏 transliteration noise)
            val rankedList = AutoCorrectManager.getRankedWordCandidates(context, currWord, maxSuggestions)
            for (item in rankedList) {
                if (results.size >= maxSuggestions) break
                addSuggestion(item.text, isCorrection = item.isCorrection, isPrimary = item.isPrimary && results.isEmpty())
            }
        }
        // 3. Next-Word Prediction Mode (user finished word or typed space)
        else {
            // A. Check Sentence Completion Engine only for concise phrases that fit cleanly without ellipsis clipping
            if (settings.isSentenceCompletionEnabled && typingContext.currentSentence.isNotBlank()) {
                val sentenceCompletions = sentenceEngine.findSentenceCompletions(typingContext.currentSentence)
                for (completion in sentenceCompletions) {
                    if (results.size >= maxSuggestions) break
                    if (completion.length <= 22) {
                        addSuggestion(completion, isCorrection = false, isPrimary = results.isEmpty())
                    }
                }
            }

            // B. Context-Aware Word Prediction (Module 1: Semantic understanding, Trigrams & Bigrams)
            if (settings.isContextPredictionEnabled && results.size < maxSuggestions) {
                val cleanSent = typingContext.currentSentence.lowercase().trim()
                    .replace(Regex("""[,:;?!]+"""), " ")
                    .replace(Regex("""\s+"""), " ")

                // 0) Tamil script bigrams when active language is Tamil
                if (typingContext.detectedLanguage == AutoCorrectManager.LANG_TA && prevWord.isNotEmpty()) {
                    val tamilNext = TAMIL_BIGRAMS[prevWord]
                    if (tamilNext != null) {
                        for (t in tamilNext) {
                            if (results.size >= maxSuggestions) break
                            addSuggestion(t, isCorrection = false, isPrimary = results.isEmpty())
                        }
                    }
                }

                // 1) Contextual semantic patterns
                val semanticSuggestions = when {
                    typingContext.semanticKeywords.contains("HUNGRY") &&
                            (cleanSent.endsWith("something to") || cleanSent.endsWith("need something to") || cleanSent.endsWith("want to")) ->
                        listOf("eat", "drink", "cook")

                    typingContext.semanticKeywords.contains("EXAM") &&
                            (cleanSent.endsWith("need to") || cleanSent.endsWith("have to") || cleanSent.endsWith("want to")) ->
                        listOf("study", "prepare", "revise")

                    typingContext.semanticKeywords.contains("TIRED") &&
                            (cleanSent.endsWith("want to") || cleanSent.endsWith("need to") || cleanSent.endsWith("going to")) ->
                        listOf("sleep", "rest", "relax")

                    cleanSent.endsWith("i am going") || cleanSent.endsWith("am going") || cleanSent.endsWith("im going") || cleanSent.endsWith("going") ->
                        listOf("to", "home", "there", "out", "now")

                    cleanSent.endsWith("going to") || cleanSent.endsWith("am going to") || cleanSent.endsWith("i am going to") || cleanSent.endsWith("im going to") ->
                        listOf("college", "work", "sleep", "the", "meet")

                    cleanSent.endsWith("where are you") ->
                        listOf("going", "now", "heading", "from", "at")

                    cleanSent.endsWith("how are you") ->
                        listOf("doing", "feeling", "today", "holding up")

                    cleanSent.endsWith("what are you") ->
                        listOf("doing", "thinking", "planning", "working on")

                    cleanSent.endsWith("an important") || cleanSent.endsWith("important") ->
                        listOf("meeting", "exam", "project", "presentation")

                    cleanSent.endsWith("i am feeling") || cleanSent.endsWith("feeling") ->
                        listOf("hungry", "tired", "good", "happy", "sick")

                    cleanSent.endsWith("need to") ->
                        listOf("talk", "check", "know", "go", "prepare")

                    cleanSent.endsWith("want to") ->
                        listOf("go", "know", "see", "talk", "try")

                    cleanSent.endsWith("how are") ->
                        listOf("you", "things", "you doing", "your projects")

                    cleanSent.endsWith("what are") ->
                        listOf("you doing", "the plans", "your thoughts")

                    cleanSent.endsWith("where are") ->
                        listOf("you", "we heading", "the files", "you going")

                    cleanSent.endsWith("let me") ->
                        listOf("know", "check", "see", "call you")

                    cleanSent.endsWith("can you") || cleanSent.endsWith("could you") ->
                        listOf("please", "send", "help", "call me")

                    cleanSent.endsWith("looking forward to") ->
                        listOf("hearing from you", "seeing you", "working with you")

                    cleanSent.endsWith("i would") ->
                        listOf("like to", "love to", "prefer", "suggest")

                    cleanSent.endsWith("i will") ->
                        listOf("call you", "send you", "be there", "let you know")

                    cleanSent.endsWith("hope you") ->
                        listOf("are doing well", "are fine", "had a great day")

                    cleanSent.endsWith("thank you") ->
                        listOf("so much", "for your help", "very much")

                    else -> null
                }

                if (semanticSuggestions != null) {
                    for (s in semanticSuggestions) {
                        if (results.size >= maxSuggestions) break
                        addSuggestion(s, isCorrection = false, isPrimary = results.isEmpty())
                    }
                }

                // 2) Trigram predictions (e.g. "thank you" -> "so much", "for your help")
                if (results.size < maxSuggestions && twoBack.isNotEmpty() && prevWord.isNotEmpty()) {
                    val trigramKey = "$twoBack $prevWord"
                    val trigramMatches = ENGLISH_TRIGRAMS[trigramKey]
                    if (trigramMatches != null) {
                        for (m in trigramMatches) {
                            if (results.size >= maxSuggestions) break
                            addSuggestion(m, isCorrection = false, isPrimary = results.isEmpty())
                        }
                    }
                }

                // 3) Bigram predictions (e.g. "how" -> "are", "are you", "do")
                if (results.size < maxSuggestions && prevWord.isNotEmpty()) {
                    val bigramMatches = AutoCorrectManager.getBigramPredictions(prevWord, typingContext.detectedLanguage)
                    for (b in bigramMatches) {
                        if (results.size >= maxSuggestions) break
                        addSuggestion(b, isCorrection = false, isPrimary = results.isEmpty())
                    }
                }
            }

            // Fallback: If still under 3 suggestions, provide language-appropriate common words
            if (results.size < 3) {
                val fallbacks = when (typingContext.detectedLanguage) {
                    AutoCorrectManager.LANG_TA -> FALLBACK_WORDS_TA
                    AutoCorrectManager.LANG_TANG -> FALLBACK_WORDS_TANG
                    else -> FALLBACK_WORDS_EN
                }
                for (fallback in fallbacks) {
                    if (results.size >= 3) break
                    addSuggestion(fallback, isCorrection = false, isPrimary = false)
                }
            }
        }

        return results.take(maxSuggestions)
    }
}
