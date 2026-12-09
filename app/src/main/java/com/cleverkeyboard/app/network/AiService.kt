package com.cleverkeyboard.app.network

import android.util.Log
import com.cleverkeyboard.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class AiService private constructor() {

    private val api: GeminiApiService

    // gemini-3.5-flash-lite is the active, fast model supported on Google AI Studio
    private val candidateModels = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.6-flash",
        "gemini-3.8-flash",
        "gemini-3.1-flash-lite",
        "gemini-flash-lite-latest",
        "gemini-flash-latest"
    )

    init {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
            redactHeader("x-goog-api-key")
        }

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(loggingInterceptor)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        api = retrofit.create(GeminiApiService::class.java)
    }

    companion object {
        private const val TAG = "AiService"

        @Volatile
        private var instance: AiService? = null

        fun getInstance(): AiService {
            return instance ?: synchronized(this) {
                instance ?: AiService().also { instance = it }
            }
        }
    }

    private suspend fun executePrompt(
        promptText: String,
        apiKey: String,
        maxTokens: Int = 8192,
        temperature: Float = 0.3f
    ): Result<String> {
        return withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Gemini API Key is missing. Please set it in Settings."))
            }

            val request = GenerateContentRequest(
                contents = listOf(
                    Content(
                        parts = listOf(Part(text = promptText))
                    )
                ),
                generationConfig = GenerationConfig(temperature = temperature, maxOutputTokens = maxTokens)
            )

            var lastError: Exception? = null

            for (model in candidateModels) {
                var attempt = 0
                val maxAttempts = 2
                while (attempt < maxAttempts) {
                    attempt++
                    try {
                        Log.d(TAG, "Attempting generation with model: $model (attempt $attempt)")
                        val response = api.generateContent(model = model, apiKey = apiKey, request = request)

                        if (response.isSuccessful) {
                            val body = response.body()
                            val candidate = body?.candidates?.firstOrNull()
                            val generatedText = candidate?.content?.parts?.firstOrNull()?.text?.trim()

                            if (!generatedText.isNullOrBlank()) {
                                if (BuildConfig.DEBUG) {
                                    Log.d(TAG, "Generation succeeded with model: $model")
                                }
                                return@withContext Result.success(generatedText)
                            } else {
                                Log.w(TAG, "Model $model returned empty candidates/parts")
                                lastError = Exception("Gemini returned empty response")
                                break
                            }
                        } else {
                            val errorBody = response.errorBody()?.string() ?: response.message()
                            val code = response.code()
                            Log.w(TAG, "Model $model failed with code $code: $errorBody")
                            lastError = Exception("API Error ($code): $errorBody")

                            if (code == 429 || code >= 500) {
                                if (attempt < maxAttempts) {
                                    delay(600L * attempt)
                                    continue
                                }
                            } else if (code == 404) {
                                Log.i(TAG, "Model $model returned 404, falling back to next candidate model")
                                break
                            } else {
                                // Non-retryable error (e.g. invalid API key 400/403)
                                return@withContext Result.failure(lastError)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Network or execution error on model $model (attempt $attempt)", e)
                        lastError = e
                        if (attempt < maxAttempts) {
                            delay(500L * attempt)
                        }
                    }
                }
            }

            Result.failure(lastError ?: Exception("All Gemini model endpoints failed"))
        }
    }

    /**
     * Executes a raw caller-provided prompt (e.g. dictionary definition JSON lookup) without
     * wrapping it in a tone rewrite template.
     */
    suspend fun generateRawPrompt(promptText: String, apiKey: String, maxTokens: Int = 2048): Result<String> {
        return executePrompt(promptText, apiKey, maxTokens = maxTokens)
    }

    /**
     * 1. Fix Grammar
     */
    suspend fun fixGrammar(text: String, apiKey: String): Result<String> {
        val prompt = """
            Fix grammar, spelling, and punctuation in this message while keeping its exact meaning, sentence type, and language/script:
            "$text"
            Rules:
            - Return ONLY ONE single corrected message.
            - No options, no quotes, no markdown, no intro, no explanations.
        """.trimIndent()
        return executePrompt(prompt, apiKey, temperature = 0.1f).map { cleanResultText(it) }
    }

    /**
     * 2. Tone Change / AI Write
     */
    suspend fun changeTone(text: String, tone: String, apiKey: String): Result<String> {
        return rewriteWithTone(text, tone, apiKey)
    }

    suspend fun rewriteWithTone(text: String, tone: String, apiKey: String): Result<String> {
        val prompt = buildRewritePrompt(text, tone)
        return executePrompt(prompt, apiKey, temperature = 0.2f).map { cleanResultText(it) }
    }

    /**
     * 2b. AI Reply with Tone (Normal, Flirty, Funny, Cute, Cool, Formal)
     */
    suspend fun generateReplyWithTone(text: String, tone: String, apiKey: String): Result<String> {
        val prompt = buildReplyPrompt(text, tone)
        return executePrompt(prompt, apiKey).map { cleanResultText(it) }
    }

    /**
     * 2c. AI Write (Generate content based on user's topic/idea and style)
     */
    suspend fun aiWrite(promptText: String, style: String = "Professional", apiKey: String): Result<String> {
        val prompt = """
            You are an expert AI writing assistant for an Android keyboard.
            Write high-quality, engaging content based on the user's idea in a $style style.
            If the prompt is in Tanglish or requests Tanglish, write in natural Latin-script Tanglish.
            Return ONLY the final written content with zero conversational filler, introductions or explanations.

            Topic/Idea: $promptText
        """.trimIndent()
        return executePrompt(prompt, apiKey).map { cleanResultText(it) }
    }

    /**
     * 2d. AI Continue (Autocomplete unfinished thoughts or sentences smoothly)
     */
    suspend fun aiContinue(text: String, apiKey: String): Result<String> {
        val prompt = """
            You are an advanced keyboard text completion assistant.
            Continue and autocomplete the following unfinished thought or sentence smoothly, naturally and contextually.
            If the text is in Tanglish, continue in natural Latin-script Tanglish.
            Return ONLY the continuation text (do not repeat the prompt, do not add explanations, quotes or conversational filler).

            Text: $text
        """.trimIndent()
        return executePrompt(prompt, apiKey).map { cleanResultText(it) }
    }

    /**
     * Compact, Deterministic, and Executable 6-Section Prompt Generator.
     * Enforces the 5 refactoring rules:
     * 1. Single-Stack Lock-In (ONE modern tool per layer; zero "or" branching)
     * 2. Phase-1 MVP Scoping (3–4 critical runnable files; advanced features deferred to Phase 2)
     * 3. Zero-Dependency Runnability (Procedural geometry/textures + self-contained seed data; zero remote 404s)
     * 4. Compact 6-Section Structure (Role, Objective, Stack, Features, Guardrails, Execution Rules)
     * 5. Actionable Execution Rule (Complete runnable code, exact file paths, terminal run commands)
     */
    suspend fun generatePrompt(rawIdea: String, apiKey: String): Result<String> {
        val trimmed = rawIdea.trim()
        if (trimmed.isBlank()) {
            return Result.success(com.cleverkeyboard.app.intelligence.PromptEngineeringEngine.generateStructuredPrompt(""))
        }

        if (apiKey.isBlank()) {
            // Instant offline fallback engine
            return Result.success(com.cleverkeyboard.app.intelligence.PromptEngineeringEngine.generateStructuredPrompt(trimmed))
        }

        val metaPrompt = """
            You are an elite Principal AI Prompt Engineer and Lead Software Architect.
            Transform this raw user idea into a concise, deterministic, production-ready coding prompt:
            "$trimmed"

            You MUST structure the generated prompt into EXACTLY 6 COMPACT, NON-REPETITIVE SECTIONS adhering strictly to the following 5 rules:

            RULE 1: SINGLE-STACK LOCK-IN
            Commit decisively to ONE modern, cohesive technology per layer. Strictly forbid slash-separated or "or" alternatives (NEVER write "Express (or NestJS)" or "Tailwind / CSS Modules" or "PostgreSQL or MongoDB"). Choose the single best stack for the idea.

            RULE 2: PHASE-1 MVP SCOPING & UPCOMING ROADMAP
            For complex applications, scope the immediate deliverable strictly to a working "Phase 1 MVP" consisting of 3–4 critical runnable files.
            In Section 2 (Core Objective):
            - Explicitly specify the exact Phase 1 deliverables across 3–4 runnable files.
            - Include a concise 2-bullet "Upcoming Phases Roadmap" right below it (e.g., Phase 2: Backend API & Database; Phase 3: Payments, Admin & Polish).
            - Instruct the target AI: "After outputting Phase 1 code, end with a 1-sentence prompt the user can reply with to trigger Phase 2 (e.g., 'Reply with \"Proceed to Phase 2\" to scaffold the backend API, database schema, and server endpoints.')."

            RULE 3: ZERO-DEPENDENCY RUNNABILITY & DISPOSAL
            Strictly forbid un-hosted external assets (no remote .glb models, external CDN textures, or broken URLs). Require procedural generation (e.g. Three.js primitive geometries + canvas textures) and self-contained local seed data so code runs out of the box without 404s.

            RULE 4: COMPACT 6-SECTION STRUCTURE
            Structure the prompt strictly with these 6 markdown headers:
            # [Project Title] — Phase 1 MVP Specification

            ## 1. Role
            [Specific high-seniority engineering persona]

            ## 2. Core Objective (Phase 1 MVP Scope)
            [Clear primary deliverable for Phase 1 MVP, explicit list of 3-4 files to produce, 2-bullet Upcoming Phases Roadmap (Phase 2 & Phase 3), and 1-sentence prompt rule to trigger Phase 2]

            ## 3. Locked Tech Stack
            [Single, unambiguous tool per layer with exact package names]

            ## 4. Key Features & UX
            [Core interactive workflows, procedural assets, UI HUD, and embedded seed data]

            ## 5. Technical & Fallback Guardrails
            [Performance standards; for WebGL/3D: explicit viewport resize handling updating camera.aspect and renderer.setSize(), and resource disposal (geometry.dispose(), material.dispose(), texture.dispose()) strictly on component unmount in useEffect; zero external 404 dependencies; and 2D/accessible fallback]

            ## 6. Execution & Output Rules
            [Explicit instruction: output full runnable code with exact file paths and terminal setup commands, zero placeholders or truncations]

            RULE 5: CONCISE & DETERMINISTIC
            Keep the prompt dense, actionable, and strictly under 500 words. Do not repeat constraints across sections. Output ONLY the engineered prompt directly starting with `# `. Never wrap or prepend/append stray boundary characters such as 'B' or 'E'. Zero chatter, zero boundary markers.
        """.trimIndent()

        val apiResult = executePrompt(metaPrompt, apiKey, maxTokens = 4096)
        return if (apiResult.isSuccess && !apiResult.getOrNull().isNullOrBlank()) {
            val cleaned = cleanResultText(apiResult.getOrNull()!!)
            val verified = validateAndCleanPrompt(cleaned, trimmed)
            Result.success(verified)
        } else {
            // Graceful fallback to offline engine
            Result.success(com.cleverkeyboard.app.intelligence.PromptEngineeringEngine.generateStructuredPrompt(trimmed))
        }
    }

    /**
     * Backward-compatible aliases for existing callers.
     */
    suspend fun generate12FieldPrompt(rawIdea: String, apiKey: String): Result<String> {
        return generatePrompt(rawIdea, apiKey)
    }

    suspend fun generate6FieldPrompt(rawIdea: String, apiKey: String): Result<String> {
        return generatePrompt(rawIdea, apiKey)
    }

    /**
     * Validates that the generated prompt contains the necessary sections and strips stray boundary characters.
     * Falls back to the deterministic offline engine if the LLM output is malformed or truncated.
     */
    private fun validateAndCleanPrompt(text: String, rawIdea: String): String {
        val trimmed = cleanResultText(text)
        val hasRole = trimmed.contains("## 1.") || trimmed.contains("## 1 ")
        val hasObjective = trimmed.contains("## 2.") || trimmed.contains("## 2 ")
        val hasStack = trimmed.contains("## 3.") || trimmed.contains("## 3 ")
        val hasExecution = trimmed.contains("## 6.") || trimmed.contains("## 6 ")

        return if (hasRole && hasObjective && hasStack && hasExecution) {
            trimmed
        } else {
            // Fall back to the guaranteed offline engine
            com.cleverkeyboard.app.intelligence.PromptEngineeringEngine.generateStructuredPrompt(rawIdea)
        }
    }

    private fun buildReplyPrompt(inputText: String, tone: String): String {
        val baseRules = """
            CRITICAL LANGUAGE & SCRIPT RULES:
            1. Detect the language of the incoming message:
               - TANGLISH (Tamil words written in English/Latin letters, e.g. "machan", "enna da", "saptiya", "polama", "varen", "panren", "seri da", "epo varuva"):
                 * You MUST reply in natural, everyday conversational TANGLISH using ENGLISH/LATIN ALPHABET ONLY.
                 * NEVER use Tamil script (தமிழ்).
                 * NEVER use formal, literary, or archaic bookish Tamil. Use modern casual texting style.
                 * Example Tanglish replies: "Sari da, kandippa pannuvom 😊", "Varen bro, innum 10 mins la reach aagiduven", "Saptuten da, nee saptiya?", "Super da, meet pannalam!"
               - ENGLISH:
                 * Reply in modern, natural conversational English suitable for texting (not robotic or formal corporate speak).
               - TAMIL SCRIPT (தமிழ்):
                 * Reply in conversational Tamil script.
            2. Format: Exactly 1 natural line like a real WhatsApp/chat text message.
            3. Return ONLY the reply message text. Absolutely NO explanations, NO quotes, NO conversational prefixes (e.g. do NOT say 'Here is your reply:').
        """.trimIndent()

        return when (tone.trim().lowercase()) {
            "flirty" -> """
                Reply to this message in a light, playful, flirty tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Keep it cute, cheeky, and respectful.
                - Strictly NO vulgarity, NO double meaning, NO explicit content.
                - Use 1-2 emojis max (e.g. 😏, 😉, 🥺, ❤️).
                - English example: "Was waiting for your text all day 😏", "You always know how to make me smile 😉"
                - Tanglish example: "Un message ku dhaan wait pannitu irundhen 😏", "Nee sonna no solla mudiyuma? 😉"
            """.trimIndent()

            "funny" -> """
                Reply to this message in a witty, humorous, funny tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Witty banter with great humor.
                - Use 1-2 laughing emojis (e.g. 😂, 💀).
                - English example: "Well, that was unexpected! 😂", "Only if there's food involved 🍕"
                - Tanglish example: "Aaha enna oru kandupidippu 😂", "Adhellam mudiyadhu po da 😜"
            """.trimIndent()

            "cute" -> """
                Reply to this message in a soft, sweet, cute tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Soft, adorable, and sweet.
                - Use 1-2 cute emojis (e.g. 🥺, 🥰, ✨).
                - English example: "Aww that's so sweet of you 🥺✨", "Yay! Thank you so much 🥰"
                - Tanglish example: "Aww romba thanks da 🥺🥰", "Aww so sweet! Seekiram paapom ✨"
            """.trimIndent()

            "cool" -> """
                Reply to this message in a short, chill, confident, cool tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Confident, chill, and cool attitude.
                - Very short 1 line.
                - Use 0-1 emojis (e.g. 😎).
                - English example: "Chill, already on it 😎", "You know how we roll."
                - Tanglish example: "Cool bro, tension aagadhe 😎", "Namma paathukalam vidu."
            """.trimIndent()

            "casual" -> """
                Reply to this message in a relaxed, friendly, everyday casual conversational tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Relaxed, everyday chat with a friend or peer.
                - Use 0-1 friendly emoji (e.g. 😊, 👍).
                - English example: "Sounds great, let's do it! 👍", "I'm free then, see you soon!"
                - Tanglish example: "Sari da, kandippa pannuvom 😊", "Varen bro, innum konjam nerathula reach aagiduven."
            """.trimIndent()

            "professional" -> """
                Reply to this message in a polished, professional business tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Professional, courteous, business-ready, and respectful.
                - Strictly no emojis.
                - English example: "Understood, I will review and update you shortly.", "Thank you, I will take care of this today."
                - Tanglish example: "Kandippa, naan check pannitu seekiram update panren.", "Noted, today evening kulla mudichirren."
            """.trimIndent()

            "friendly" -> """
                Reply to this message in a warm, cheerful, and friendly tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Warm, kind, cheerful, and welcoming.
                - Use 1 warm emoji (e.g. 😊, ✨).
                - English example: "That's awesome! Really excited for this 😊", "Would love to! Let me know what time works."
                - Tanglish example: "Super da! Kandippa meet pannuvom 😊", "Romba santhosham bro! Always there for you ✨"
            """.trimIndent()

            "confident" -> """
                Reply to this message in a clear, decisive, and confident tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Confident, decisive, clear, and assured.
                - English example: "Consider it done, I'll have it ready today.", "Absolutely, I've got this handled."
                - Tanglish example: "Kavalaye padatha, naan paathukiren! Done da.", "Kandippa mass panniduvom, bayapadatha."
            """.trimIndent()

            "polite" -> """
                Reply to this message in a gentle, diplomatic, and exceptionally polite tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Courteous, diplomatic, gentle, and respectful.
                - English example: "Thank you so much, I truly appreciate your help.", "Certainly, please let me know if you need anything else."
                - Tanglish example: "Romba nandri! Kandippa naan paathu solren.", "Sure, ungalluku vera edhavadhu udhavi thevaiya?"
            """.trimIndent()

            "short and concise", "short & concise", "concise" -> """
                Reply to this message in an ultra-short, crisp, and concise tone with zero fluff: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Direct, compact, crisp, maximum brevity (1-4 words).
                - English example: "Sounds good.", "On it.", "Will do."
                - Tanglish example: "Sari da.", "Done bro.", "Varen."
            """.trimIndent()

            "formal" -> """
                Reply to this message in a professional, polite, formal tone suitable for work or a boss: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Professional, courteous, respectful, and concise.
                - Strictly no emojis.
                - English example: "Thank you for bringing this to my attention. I will attend to it promptly."
                - Tanglish example: "Nandri, idhai udanadiyaaga gavanithu thagaval therivikkiren."
            """.trimIndent()

            "persuasive" -> """
                Reply to this message in a convincing, compelling, and persuasive tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Convincing, articulate, and persuasive with strong rationale.
                - Use 0-1 emoji (e.g. 🎯, 👍).
                - English example: "Trust me on this, it'll make a huge difference for both of us.", "Let's do this now—it's definitely the best move."
                - Tanglish example: "Nee nambu da, idhu namma rendu perukkum dhaan nalladhu.", "Ippa pannitta aprom tension illa, let's go for it."
            """.trimIndent()

            "empathetic", "emphathetic" -> """
                Reply to this message in a deeply understanding, compassionate, warm empathetic tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Warm, compassionate, validating their feelings with care.
                - Use 1-2 warm emojis (e.g. 🫂, 🤍).
                - English example: "I completely understand how you feel. Take your time, I'm here for you 🫂"
                - Tanglish example: "Puriyudhu da, tension aagadha naan irukken 🫂", "Kavalapadadha bro, ellam seri aagidum."
            """.trimIndent()

            "sarcastic" -> """
                Reply to this message in a sharp, witty, dry, sarcastic tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Sarcastic banter and dry humor, clever without being hateful.
                - Use 1-2 sarcastic emojis (e.g. 😏, 🙄, 🙃).
                - English example: "Oh wow, what a groundbreaking revelation 🙄", "Sure, because that worked out so well last time 😏"
                - Tanglish example: "Aaha! Appdiya sangathi? Romba periya vishayam 😏", "Nee sonna seri dhaan irukkum 🙄"
            """.trimIndent()

            "humorous", "humourous" -> """
                Reply to this message in a hilarious, comical, and humorous tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Laugh-out-loud humor, funny twist, lighthearted fun.
                - Use 1-2 laughing emojis (e.g. 😂, 🤣).
                - English example: "Haha that's hilarious! You made my day 😂", "Don't tempt me with a good time 🤣"
                - Tanglish example: "Semma joke da idhu 😂🤣 Sirichu sirichu vayiru valikudhu", "Haha semma bro!"
            """.trimIndent()

            "mysterious" -> """
                Reply to this message in an intriguing, subtle, enigmatic, and mysterious tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Mysterious, subtle, leaving them curious and guessing.
                - Use 0-1 emoji (e.g. 🤫, 🕶️).
                - English example: "Maybe... or maybe you'll just have to wait and see 🤫", "Some secrets are worth keeping 🕶️"
                - Tanglish example: "Siladhai secret ah vachikitta dhaan interesting 🤫", "Seekiram therinjikkum, wait pannu 🕶️"
            """.trimIndent()

            "motivational" -> """
                Reply to this message in an inspiring, uplifting, high-energy motivational tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - High-energy, encouraging, confidence-boosting, and inspiring.
                - Use 1-2 energetic emojis (e.g. 🔥, 💪, 🚀).
                - English example: "You've got this! Give it your all and shine today 🔥💪", "Believe in yourself, great things are coming!"
                - Tanglish example: "Nee mass pannuva, tension illama kalakku! 🔥💪", "Unnala kandippa mudiyum bro, vitradha!"
            """.trimIndent()

            "assertive" -> """
                Reply to this message in a direct, firm, confident, and assertive tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Confident, firm, clear, stands ground respectfully without being rude.
                - Use 0-1 emoji (e.g. 🤝, ✔️).
                - English example: "Let's stick to our agreed plan.", "I need this finalized today so we can move forward."
                - Tanglish example: "Namma plan panna maariye mudipom.", "Idhu ippove mudichaganum bro, aprom delay aagum."
            """.trimIndent()

            "agree" -> """
                Reply to this message with enthusiastic or polite agreement: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Clear agreement, supportive, and affirmative.
                - English example: "Totally agree with you! Let's do that 👍", "Sounds like a solid plan, count me in!"
                - Tanglish example: "Sari da, naan full ah agree panren 👍", "Kandippa, idhu nalla plan!"
            """.trimIndent()

            "disagree" -> """
                Reply to this message with a respectful, diplomatic, yet clear disagreement: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Respectful, tactful, clear disagreement without hostility.
                - English example: "I see your point, but I'm not sure this is the best approach.", "I'd suggest a different route on this one."
                - Tanglish example: "Un point puriyudhu, aana idhu set aaguma nu therila da.", "Enakku ennamo idhu work out aagadhu nu thonudhu bro."
            """.trimIndent()

            "thank", "thanks" -> """
                Reply to this message expressing heartfelt gratitude and appreciation: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Warm, sincere, and appreciative.
                - English example: "Thank you so much! Really appreciate your help 🙏", "Thanks a ton, this means a lot!"
                - Tanglish example: "Romba romba thanks da! 🙏", "Semma help bro, romba nandri!"
            """.trimIndent()

            "followup", "follow-up" -> """
                Reply to this message by asking a smart, relevant follow-up question or asking for the next step: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Action-oriented, asks about next steps, deadline, or status.
                - English example: "Got it! What are the next steps on this?", "Sounds good, when do you think we can finalize it?"
                - Tanglish example: "Super, next enna pannanum nu sollu da?", "Noted bro, idhukku next update eppo kedaikkum?"
            """.trimIndent()

            else -> """
                Reply to this message in a natural, friendly, direct everyday conversational tone: "$inputText"
                $baseRules
                Specific Tone Rules:
                - Natural, friendly, casual direct reply.
                - English example: "Sounds good, see you then!", "Thanks for reaching out!"
                - Tanglish example: "Sari da, kandippa!", "Aama bro, pesalam."
            """.trimIndent()
        }
    }

    private fun buildRewritePrompt(inputText: String, tone: String): String {
        val rewriteRules = """
            CRITICAL REWRITE RULES:
            1. STRICT MEANING & SENTENCE-TYPE PRESERVATION: You MUST paraphrase the EXACT input text below in the requested tone.
               * NEVER answer or reply to the input text, and NEVER substitute generic cliché greetings (for example, do NOT replace a question like "How are you doing today?" with a statement like "I hope this message finds you well.").
               * If the input is a question (e.g. asks how someone is, what/when/where/why/how, or ends with '?'), the rewritten output MUST remain a question asking the exact same thing in the requested tone.
               * Preserve every subject, recipient, action, and factual detail verbatim in meaning — never invent excuses, extra facts, or unrelated sentences.
            2. Language & Script Consistency:
               - If input is in TANGLISH (Tamil in English letters, e.g. "naan varen", "sari da", "epdi irukka"):
                 Rewrite in natural TANGLISH using ENGLISH/LATIN ALPHABET ONLY. Never use Tamil script.
               - If input is in ENGLISH:
                 Rewrite in natural, fluent English in the requested tone.
               - If input is in TAMIL SCRIPT (தமிழ்):
                 Rewrite in conversational Tamil script.
            3. Length: 1 concise line matching the scope of the original message.
            4. Return ONLY the rewritten text, with NO explanations, NO quotes, NO prefixes (e.g. do NOT say 'Rewritten text:').
        """.trimIndent()

        return when (tone.trim().lowercase()) {
            "casual" -> """
                Rewrite this text in a relaxed, friendly, everyday casual conversational tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Relaxed, everyday chat with a friend or peer.
                - Use 0-1 friendly emoji (e.g. 😊).
                - English example: "I am going to office today" -> "Heading into the office today! 😊"
                - Tanglish example: "naan office poren" -> "Office kelambaren da 😊"
            """.trimIndent()

            "professional" -> """
                Rewrite this text in a polished, professional business tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Professional, courteous, business-ready, and respectful.
                - Strictly no emojis.
                - English example: "I will finish this soon" -> "I will complete this task shortly."
                - Tanglish example: "seekiram mudichirren" -> "Indha velaiyai seekiramaaga mudithu vidukiren."
            """.trimIndent()

            "friendly" -> """
                Rewrite this text in a warm, cheerful, and friendly tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Warm, kind, cheerful, and welcoming.
                - Use 1 warm emoji (e.g. 😊, ✨).
                - English example: "See you tomorrow" -> "Looking forward to seeing you tomorrow! 😊"
                - Tanglish example: "naalaiki paapom" -> "Naalaiki meet pannalam da, excited! 😊"
            """.trimIndent()

            "confident" -> """
                Rewrite this text in a clear, decisive, and confident tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Confident, decisive, clear, and assured.
                - English example: "I think I can do it" -> "I will definitely get this done."
                - Tanglish example: "naan try panren" -> "Kandippa idhai naan nalla padiya mudipen."
            """.trimIndent()

            "polite" -> """
                Rewrite this text in a gentle, diplomatic, and exceptionally polite tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Courteous, diplomatic, gentle, and respectful.
                - English example: "Give me the file" -> "Could you please share the file with me when possible?"
                - Tanglish example: "file anupu" -> "Dhayavu seidhu andha file-ai share panna mudiyuma?"
            """.trimIndent()

            "short and concise", "short & concise", "concise" -> """
                Rewrite this text in an ultra-short, crisp, and concise tone with zero fluff: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Direct, compact, crisp, maximum brevity (1-4 words).
                - English example: "I am letting you know that I am going to be there" -> "On my way."
                - Tanglish example: "naan anga varadhukku kelambiten" -> "Kelambiten, varen."
            """.trimIndent()

            "formal" -> """
                Rewrite this text in a polite, formal tone suitable for professional or respectful communication: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Courteous, polished, elevated wording without changing the sentence's core question/statement or inventing excuses.
                - Strictly no emojis.
                - English examples: "Can't come today" -> "I will be unable to attend today." | "How are you doing today?" -> "How are you faring today?" | "Send me the report" -> "Could you please share the report with me?"
                - Tanglish example: "epdi irukka iniku" -> "Indru eppadi irukkireergal?"
            """.trimIndent()

            "flirty" -> """
                Rewrite this text in a light, playful, flirty tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Cute, cheeky, and respectful.
                - Strictly NO vulgar, NO explicit content.
                - Use 1-2 emojis max (e.g. 😏, 😉, 🥺, ❤️).
            """.trimIndent()

            "funny" -> """
                Rewrite this text in a witty, humorous, funny tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Witty, funny banter with great humor.
                - Use 1-2 emojis (e.g. 😂, 😜).
            """.trimIndent()

            "cute" -> """
                Rewrite this text in a soft, sweet, innocent, cute tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Soft, adorable, and sweet.
                - Use 1-2 cute emojis (e.g. 🥺, 🥰, ✨).
            """.trimIndent()

            "cool" -> """
                Rewrite this text in a short, chill, attitude, cool tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Confident, chill, and cool.
                - Use 0-1 emojis (e.g. 😎).
            """.trimIndent()

            "persuasive" -> """
                Rewrite this text in a convincing, compelling, and persuasive tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Persuasive, strong rationale, convincing and influential.
                - Use 0-1 emoji (e.g. 🎯).
            """.trimIndent()

            "empathetic", "emphathetic" -> """
                Rewrite this text in a deeply understanding, compassionate, warm, empathetic tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Warm, compassionate, understanding, and kind.
                - Use 1 warm emoji (e.g. 🫂, 🤍).
            """.trimIndent()

            "sarcastic" -> """
                Rewrite this text in a sharp, witty, dry, sarcastic tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Sarcastic, witty, and clever banter.
                - Use 1-2 sarcastic emojis (e.g. 😏, 🙄).
            """.trimIndent()

            "humorous", "humourous" -> """
                Rewrite this text in a lighthearted, comical, and humorous tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Funny, humorous, and entertaining.
                - Use 1-2 emojis (e.g. 😂, 🤣).
            """.trimIndent()

            "mysterious" -> """
                Rewrite this text in an intriguing, subtle, enigmatic, and mysterious tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Subtle, intriguing, and mysterious.
                - Use 0-1 emoji (e.g. 🤫, 🕶️).
            """.trimIndent()

            "motivational" -> """
                Rewrite this text in an inspiring, empowering, and motivational tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Uplifting, inspiring, full of positive energy and drive.
                - Use 1-2 energetic emojis (e.g. 🔥, 💪).
            """.trimIndent()

            "assertive" -> """
                Rewrite this text in a confident, direct, firm, and assertive tone: "$inputText"
                $rewriteRules
                Specific Tone Guidance:
                - Confident, firm, clear, and direct without hesitation or rudeness.
            """.trimIndent()

            else -> """
                Rewrite this text in a clear, friendly, natural, and polished tone: "$inputText"
                $rewriteRules
            """.trimIndent()
        }
    }

    /**
     * 3. Translate
     */
    suspend fun translate(text: String, targetLang: String, apiKey: String): Result<String> {
        val prompt = """
            Translate the following text naturally into $targetLang:
            "$text"
            Rules:
            - Return ONLY ONE single translated text.
            - No alternatives, no quotes, no markdown, no intro, no explanations.
        """.trimIndent()
        return executePrompt(prompt, apiKey, temperature = 0.2f).map { cleanResultText(it) }
    }

    /**
     * 4. Smart Reply
     */
    suspend fun smartReply(text: String, apiKey: String): Result<List<String>> {
        val prompt = """
            Given this incoming chat message: "$text"
            Generate exactly 3 smart, natural, contextual replies suitable for a fast WhatsApp/SMS response:
            1. An enthusiastic/positive response.
            2. A polite/casual acknowledgment.
            3. A short question or helpful follow-up.
            Rules:
            - Keep each reply very short (under 8 words).
            - Language & Script Consistency (CRITICAL):
              * If input is in TANGLISH (Tamil words in English letters, e.g. "machan", "enna da", "saptiya", "polama", "varen", "panren", "seri da"):
                Generate replies in NATURAL CONVERSATIONAL TANGLISH using ENGLISH/LATIN ALPHABET ONLY.
                NEVER use Tamil script (தமிழ்). NEVER use formal Tamil.
                Examples: ["Sari da, kandippa!", "Aama bro, ready", "Epo meet pannalam?"]
              * If input is in ENGLISH:
                Generate replies in modern, natural conversational English (e.g. ["Sure, let's do it!", "Sounds good to me", "What time works for you?"]).
              * If input is in TAMIL SCRIPT (தமிழ்):
                Generate replies in conversational Tamil script.
            - Return ONLY a valid JSON array of 3 strings, e.g. ["Sure, let's do it!", "Sounds good to me", "What time works for you?"] with no markdown formatting and no explanations.
        """.trimIndent()
        val rawResult = executePrompt(prompt, apiKey)

        return rawResult.mapCatching { rawText ->
            parseJsonArrayReplies(rawText)
        }
    }

    /**
     * 5. Make Short / Make Long
     * Guarantees ONE single ready-to-send rewrite (never multiple options or markdown).
     */
    suspend fun changeLength(text: String, makeLonger: Boolean, apiKey: String): Result<String> {
        val prompt = if (makeLonger) {
            """
                You are an inline text editor inside a mobile keyboard.
                Expand and elaborate the following text smoothly into ONE natural, helpful, ready-to-send message (roughly 1.5x to 2.5x longer, 1-3 clear sentences) while keeping its exact meaning and intent:
                "$text"

                STRICT RULES:
                1. Output ONLY ONE single rewritten message. NEVER give "Option 1 / Option 2 / Option 3" or multiple alternatives.
                2. NEVER include any intro, explanation, label, or commentary (never say "Here are a few ways..." or "Here is a longer version:").
                3. NEVER use Markdown formatting (no **bold**, no > blockquotes, no bullets, no numbered lists, no wrapping quotes).
                4. Keep the exact language & script (English, Tanglish in Latin letters, or Tamil script) and preserve all questions/requests naturally without inventing fake details.
            """.trimIndent()
        } else {
            """
                You are an inline text editor inside a mobile keyboard.
                Shorten the following text into ONE crisp, concise, ready-to-send message (roughly 35%-65% shorter) while keeping all essential meaning and intent:
                "$text"

                STRICT RULES:
                1. Output ONLY ONE single shortened message. NEVER give multiple options or alternatives.
                2. NEVER include any intro, explanation, label, or commentary.
                3. NEVER use Markdown formatting (no **bold**, no > blockquotes, no bullets, no numbered lists, no wrapping quotes).
                4. Keep the exact language & script (English, Tanglish in Latin letters, or Tamil script) and keep questions as questions.
            """.trimIndent()
        }
        return executePrompt(prompt, apiKey, temperature = 0.25f).map { cleanResultText(it) }
    }

    /**
     * 5b. Summarize Text
     * Prompt: "Summarize this text clearly and concisely in 1-2 sentences: {text}"
     */
    suspend fun summarize(text: String, apiKey: String): Result<String> {
        val prompt = """
            Summarize this text clearly, concisely, and accurately in 1-2 sentences: "$text"
            Rules:
            - Keep meaning identical.
            - Match user's language (English, Tanglish, or Tamil).
            - Return ONLY the summary, no explanations, no quotes.
        """.trimIndent()
        return executePrompt(prompt, apiKey).map { cleanResultText(it) }
    }

    /**
     * 5c. Explain Text Simply
     * Prompt: "Explain this text simply and clearly in everyday language: {text}"
     */
    suspend fun explain(text: String, apiKey: String): Result<String> {
        val prompt = """
            Explain this text simply and clearly in everyday language: "$text"
            Rules:
            - Clear, easy to understand.
            - Short 2 lines maximum.
            - Match user's language (English, Tanglish, or Tamil).
            - Return ONLY the explanation, no explanations, no quotes.
        """.trimIndent()
        return executePrompt(prompt, apiKey).map { cleanResultText(it) }
    }

    /**
     * 5d. Email Assistant
     */
    suspend fun emailAssistant(points: String, tone: String, apiKey: String): Result<String> {
        val prompt = """
            Compose a clean, professional email based on these points: "$points"
            Tone: $tone
            Rules:
            - Include Subject: and Body.
            - Concise and well-formatted.
            - Return ONLY the email, no meta-chatter.
        """.trimIndent()
        return executePrompt(prompt, apiKey).map { cleanResultText(it) }
    }

    /**
     * 6. Voice Typing: Tanglish to English & Tamil conversion
     * Prompt: "Convert this Tanglish speech to proper English and Tamil: {text}"
     */
    suspend fun convertTanglish(speechText: String, apiKey: String): Result<TanglishConversionResult> {
        val prompt = "Convert this Tanglish speech to proper English and Tamil: $speechText. Return JSON object with keys english and tamil, only valid JSON, no explanation"
        val rawResult = executePrompt(prompt, apiKey)
        return rawResult.mapCatching { raw ->
            parseTanglishResult(raw, speechText)
        }
    }

    internal fun cleanResultText(raw: String): String {
        var text = com.cleverkeyboard.app.intelligence.PromptEngineeringEngine.stripBoundaryMarkers(raw).trim()

        // Strip markdown code fences if present
        if (text.startsWith("```")) {
            text = text.lines().filterNot { it.trim().startsWith("```") }.joinToString("\n").trim()
        }

        // If the model still emitted intro chatter + multiple options ("Here are a few ways... **Option 1...** > ..."),
        // extract the first actual message body cleanly instead of dumping markdown options into the user's chat.
        val hasMultiOptionStructure = Regex("(?im)^\\s*(?:\\*{0,2}\\s*)?(?:option|version|variation)\\s*1\\b|\\bhere\\s+are\\s+(?:a\\s+few|some|several|\\d+)\\s+(?:ways|options|versions)")
            .containsMatchIn(text)
        if (hasMultiOptionStructure) {
            val extracted = extractFirstCleanOption(text)
            if (!extracted.isNullOrBlank()) {
                text = extracted
            }
        }

        // Strip single-line conversational filler prefixes
        text = text.replace(
            Regex("^(?i)(here('?s|\\s+is)\\s+(a|the)?\\s*(casual|formal|professional|friendly|polite|concise|flirty|cute|cool|funny|smart|short|longer|shorter|corrected|translated|rewritten)?\\s*(reply|rewrite|rewritten text|version|translation|summary|text)?\\s*:\\s*)"),
            ""
        )
        text = text.replace(Regex("^(?i)(reply|rewritten text|rewrite|result|output|longer version|shorter version)\\s*:\\s*"), "")
        text = text.lines().joinToString("\n") { line ->
            line.trimStart().removePrefix(">").trimStart()
        }.trim()

        if (text.length >= 2 && text.startsWith("\"") && text.endsWith("\"") && text.count { it == '"' } == 2) {
            text = text.substring(1, text.length - 1).trim()
        }

        return com.cleverkeyboard.app.intelligence.PromptEngineeringEngine.stripBoundaryMarkers(text).trim()
    }

    private fun extractFirstCleanOption(text: String): String? {
        val lines = text.lines()
        val collected = mutableListOf<String>()
        var insideOption1 = false
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                if (insideOption1 && collected.isNotEmpty()) break
                continue
            }
            if (Regex("(?i)^\\*{0,2}\\s*(?:option|version|variation)\\s*2\\b").containsMatchIn(trimmed)) {
                break
            }
            if (Regex("(?i)^here\\s+(are|is)\\b").containsMatchIn(trimmed) && trimmed.endsWith(":")) {
                continue
            }
            if (Regex("(?i)^\\*{0,2}\\s*(?:option|version|variation)\\s*1\\b").containsMatchIn(trimmed)) {
                insideOption1 = true
                // Check if text follows a colon on the same line (ignoring parenthetical description)
                val afterBold = trimmed.replace(Regex("^\\*{1,2}|\\*{1,2}$"), "").trim()
                val colonIdx = afterBold.indexOf(':')
                if (colonIdx >= 0 && colonIdx + 1 < afterBold.length) {
                    val trailing = afterBold.substring(colonIdx + 1).trim()
                    if (trailing.isNotEmpty() && !trailing.contains("Best for", ignoreCase = true) && trailing.length > 25) {
                        collected.add(trailing.removePrefix(">").trim())
                    }
                }
                continue
            }
            if (insideOption1 || trimmed.startsWith(">")) {
                val cleanedLine = trimmed.removePrefix(">").trim()
                if (cleanedLine.isNotEmpty()) {
                    collected.add(cleanedLine)
                }
            }
        }
        if (collected.isEmpty()) return null
        return collected.joinToString(" ").trim()
    }

    private fun parseJsonArrayReplies(rawText: String): List<String> {
        var clean = rawText.trim()
        // Strip markdown code fences e.g. ```json [...] ```
        if (clean.startsWith("```")) {
            val lines = clean.lines()
            clean = lines.filterNot { it.trim().startsWith("```") }.joinToString("\n").trim()
        }

        // Try extracting array via regex or brackets
        val match = Regex("\\[([\\s\\S]*?)\\]").find(clean)
        if (match != null) {
            val jsonSub = match.value
            try {
                val jsonArray = JSONArray(jsonSub)
                val list = mutableListOf<String>()
                for (i in 0 until jsonArray.length()) {
                    val item = jsonArray.optString(i, "")
                    if (item.isNotBlank()) {
                        list.add(cleanResultText(item))
                    }
                }
                if (list.isNotEmpty()) {
                    return list
                }
            } catch (e: Exception) {
                Log.w(TAG, "JSONArray parsing failed, falling back to line parsing", e)
            }
        }

        // Fallback: Split by lines, remove numbering (1., 2., 3. or -)
        return clean.lines()
            .map { it.trim().replace(Regex("^(\\d+[.)]|[-*•])\\s*"), "") }
            .filter { it.isNotBlank() && !it.startsWith("[") && !it.endsWith("]") }
            .take(3)
    }

    private fun parseTanglishResult(rawText: String, originalSpoken: String): TanglishConversionResult {
        var clean = rawText.trim()
        if (clean.startsWith("```")) {
            val lines = clean.lines()
            clean = lines.filterNot { it.trim().startsWith("```") }.joinToString("\n").trim()
        }

        val start = clean.indexOf('{')
        val end = clean.lastIndexOf('}')
        if (start != -1 && end != -1 && end > start) {
            val jsonStr = clean.substring(start, end + 1)
            try {
                val json = org.json.JSONObject(jsonStr)
                val en = json.optString("english", "").trim()
                val ta = json.optString("tamil", "").trim()
                if (en.isNotBlank() || ta.isNotBlank()) {
                    return TanglishConversionResult(
                        english = cleanResultText(if (en.isNotBlank()) en else originalSpoken),
                        tamil = cleanResultText(if (ta.isNotBlank()) ta else originalSpoken),
                        originalSpoken = originalSpoken
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed parsing tanglish JSON", e)
            }
        }

        return TanglishConversionResult(
            english = originalSpoken,
            tamil = originalSpoken,
            originalSpoken = originalSpoken
        )
    }
}

data class TanglishConversionResult(
    val english: String,
    val tamil: String,
    val originalSpoken: String
)
