# CleverKeyboard 2.0 - Comprehensive Repository & Architecture Audit

**Date**: November 27, 2026  
**Auditor**: Senior Android Engineer & Input Method Framework Specialist  
**Application ID**: `com.cleverkeyboard.app`  
**Target SDK**: 34 | **Min SDK**: 24 | **AGP**: 8.4.1 | **Kotlin**: 1.9.24  

---

## 1. Executive Summary

CleverKeyboard is a feature-rich Android Input Method Service (IME) built with classic Android `InputMethodService` and `KeyboardView` APIs for keyboard rendering, coupled with Jetpack Compose (BOM 2024.05.00) for the application dashboard and settings interface. It includes offline dictionary support, transliteration for English/Tamil/Tanglish, an offline grammar and context intelligence engine, Room database persistence, and an online integration with Google Gemini AI (`gemini-3.5-flash-lite`, `gemini-3.1-flash-lite`, etc.).

This audit provides a complete structural, architectural, and security evaluation of the codebase prior to undertaking the CleverKeyboard 2.0 transformation.

---

## 2. Repository & Build Configuration

| File | Status | Notes |
|---|---|---|
| `settings.gradle.kts` | Healthy | Repositories: Google, MavenCentral, GradlePluginPortal. Includes `:app`. |
| `build.gradle.kts` (Root) | Healthy | AGP `8.4.1`, Kotlin `1.9.24`. |
| `app/build.gradle.kts` | Healthy | `compileSdk = 34`, `minSdk = 24`, `targetSdk = 34`, `versionCode = 20`, `versionName = "2.0.0"`. Features `compose = true`, `viewBinding = true`, Kotlin compiler extension `1.5.14`. |
| `AndroidManifest.xml` | Healthy | Declares `CleverKeyboardApp`, `MainActivity` (Compose settings UI), `VoicePermissionActivity` (transparent activity for audio permission), and `MyKeyboardService` (InputMethodService with `BIND_INPUT_METHOD`). |
| Proguard Rules | Present | Basic optimize rules configured. |

---

## 3. Dependency Inventory

| Group / Artifact | Version | Purpose | Usage / Status |
|---|---|---|---|
| `androidx.core:core-ktx` | `1.13.1` | Android core Kotlin extensions | Active, essential |
| `androidx.lifecycle:*` | `2.8.1` | ViewModel, Compose lifecycle | Active, essential |
| `androidx.activity:activity-compose` | `1.9.0` | Compose Activity integration | Active, essential |
| `androidx.compose.bom` | `2024.05.00` | Jetpack Compose UI & Material 3 | Active, essential for dashboard |
| `androidx.appcompat:appcompat` | `1.7.0` | AppCompat support | Active, required by IME views |
| `com.google.android.material` | `1.12.0` | Material design components | Active |
| `com.squareup.retrofit2:retrofit` | `2.11.0` | REST API Client for Gemini | Active, essential for AI features |
| `com.squareup.okhttp3:okhttp` | `4.12.0` | Network transport & logging | Active |
| `org.jetbrains.kotlinx:coroutines-*`| `1.8.1` | Coroutines & Flow | Active, async dispatching |
| `androidx.security:security-crypto` | `1.1.0-alpha06`| EncryptedSharedPreferences | Active for safe API key storage |
| `androidx.room:room-*` | `2.6.1` | Room SQLite ORM | Active for dictionary, snippets, themes |
| `junit:junit` | `4.13.2` | Unit testing | Active (12 test classes) |

---

## 4. Architecture & Component Inventory

```
app/src/main/java/com/cleverkeyboard/app/
├── CleverKeyboardApp.kt              [Application class, initializes ThemeManager]
├── MainActivity.kt                   [Jetpack Compose Dashboard & Settings Navigation]
├── autocorrect/
│   └── AutoCorrectManager.kt         [English/Tamil/Tanglish dictionaries, Bigrams, Autocorrect]
├── autofill/
│   └── UserAutofillManager.kt        [Quick credential/template autofill helper]
├── clipboard/
│   ├── ClipboardHistoryManager.kt    [50-item clipboard, PIN protection, sensitive auto-expire]
│   └── ScreenshotManager.kt          [Recent screenshot detection observer & preview chip]
├── data/
│   ├── ApiKeyManager.kt              [EncryptedSharedPreferences for Gemini API key]
│   ├── DictionaryManager.kt          [Word of the day, definition lookup, personal dictionary]
│   ├── KeyboardTheme.kt              [Theme definitions, metrics, color palettes]
│   ├── ThemeManager.kt               [Theme persistence & custom theme loader]
│   └── db/
│       ├── AppDatabase.kt            [Room DB, v1: UserDict, WordShortcut, CustomTheme, SavedSnippet]
│       ├── dao/                      [CustomThemeDao, SavedSnippetDao, UserDictionaryDao, WordShortcutDao]
│       └── entity/                   [Entities corresponding to above DAOs]
├── emoji/
│   └── EmojiManager.kt               [Curated emoji categories & semantic search]
├── gif/
│   └── GifManager.kt                 [Curated GIFs & category browser]
├── intelligence/
│   ├── CleverIntelligenceEngine.kt   [Facade orchestrator for typing intelligence]
│   ├── ContextAnalyzer.kt            [Sentence & semantic context analyzer]
│   ├── GrammarCorrectionEngine.kt    [Local rule-based grammar checks + Gemini fallback]
│   ├── IntelligenceSettingsManager.kt[Preferences for grammar, predictions, learning]
│   ├── PersonalVocabularyManager.kt  [Room DB learning wrapper with sensitive field guards]
│   ├── PredictionEngine.kt           [Contextual trigrams, bigrams, personal suggestions]
│   ├── PromptEngineeringEngine.kt    [Structured prompt generator]
│   ├── SentenceCompletionEngine.kt   [Prefix-based sentence completions]
│   ├── TanglishLanguageEngine.kt     [Tanglish conversion pipeline]
│   └── ToneTransformationEngine.kt   [Tone rewriting orchestration]
├── keyboard/
│   ├── CustomKeyboardView.kt         [Custom canvas drawing of keys, borders, gestures, popup]
│   ├── InputConnectionManager.kt     [Encapsulated InputConnection text commits, deletes, actions]
│   ├── KeyboardContainerLayout.kt    [Wrapper layout for keyboard frame]
│   ├── MyKeyboardService.kt          [InputMethodService lifecycle, UI controller, toolbar, numpad, emoji, clipboard]
│   └── NavigationUtils.kt            [Cursor movement utilities]
├── language/
│   └── TamilTransliterationEngine.kt [Phonetic Tanglish-to-Tamil conversion & colloquial mapping]
├── network/
│   ├── AiService.kt                  [Gemini API orchestrator with retry & multi-model fallback]
│   ├── GeminiApiService.kt           [Retrofit API interface for Google Generative Language]
│   └── GeminiModels.kt               [Request & Response data classes for Gemini API]
├── security/
│   └── SensitiveFieldGuard.kt        [Field inspector protecting passwords, PINs, OTPs, CVVs]
├── ui/
│   ├── components/
│   │   ├── ColorPickerDialog.kt      [HSV & Palette color picker dialog]
│   │   └── KeyboardLivePreview.kt    [Interactive Compose live keyboard preview]
│   ├── theme/
│   │   ├── AppThemeManager.kt        [8 Minimal & Luxury App Presets, Dynamic CompositionLocal]
│   │   ├── Color.kt                  [Dynamic theme color getters]
│   │   ├── Theme.kt                  [Jetpack Compose theme wrapper]
│   │   └── Type.kt                   [Typography definitions]
│   └── viewmodel/
│       └── SettingsViewModel.kt      [State holder for app settings & theme customization]
└── voice/
    └── VoicePermissionActivity.kt    [Transparent runtime permission request for audio]
```

---

## 5. Feature Classification & Inventory

| Feature | Classification | Description & Current State |
|---|---|---|
| **IME Service Lifecycle** | Working | Properly declared in Manifest, handles `onStartInputView`, `onFinishInput`, `onDestroy`, and switching between input modes. |
| **QWERTY Layout** | Working | Fast rendering, responsive keycaps, shift state handling, long-press symbols. |
| **Numeric & NumPad Layout** | Working | Numpad with calculator rail (`+`, `-`, `*`, `/`), central digit grid, percentage, backspace, and accent enter pill. |
| **Tamil & Shift Layout** | Working | Native Tamil character grid with vowel modifiers and conjuncts. |
| **Tanglish Transliteration** | Working | Real-time phonetic transliteration ("vanakkam" -> "வணக்கம்", "epdi" -> "எப்படி") with colloquial vocabulary. |
| **Undo Autocorrect on Backspace**| Working | Gboard-style undo: pressing backspace immediately reverts an auto-correction. |
| **Prediction & Suggestion Bar** | Working | 3-case suggestions bar with autocorrect candidate, prefix matches, and grammar suggestions. |
| **Gemini AI Features** | Working | AI Write, AI Reply, Fix Grammar, Tone Rewrite (13 tones), 6-Field Structured Prompt Builder, Translation. |
| **Sensitive Field Protection** | Working | `SensitiveFieldGuard` reliably shuts down learning, AI processing, and suggestions on passwords, PINs, and banking fields. |
| **Clipboard History & PIN** | Working | Capped at 50 items, sensitive OTP/PIN detection auto-expires after 1 hour, manual PIN protection. |
| **Screenshot Observer** | Working | MediaStore content observer detects new screenshots and shows an instant quick-insert chip. |
| **Voice Typing** | Working | Integrated `SpeechRecognizer` with live audio waveform callback and transparent permission request. |
| **Emoji & GIF Keyboard** | Working | Emoji categories and search; GIF grid with CommitContent support. |
| **Swipe / Glide Typing** | Partially Working | Basic geometric touch trail tracking exists, but requires a more comprehensive dictionary matching model. |
| **App Dashboard (Settings)** | Needs Architectural Improvement | Requires redesign into unified Apple + Gboard + Nothing OS design system with Obsidian, Porcelain, and Aurora themes. |
| **Theme Studio** | Needs Architectural Improvement | Extensive theme presets exist, but need consolidation into official Obsidian, Porcelain, and Aurora hero themes alongside real-time live preview. |

---

## 6. Known Risks & Architectural Considerations

1. **Monolithic Service Complexity**:
   * `MyKeyboardService.kt` is currently 4,241 lines long. While fully functional and passing all unit tests, its UI panels (clipboard, emoji, more menu, subpanels) can benefit from modular helper extraction to avoid regressions during UI refreshes.
2. **Main Thread Safety**:
   * Word prediction and dictionary queries run on in-memory collections and Coroutines (`Dispatchers.IO`), ensuring `< 10ms` response times. Heavy database queries must continue using background threads.
3. **Database Migration Safety**:
   * Current Room Database is version 1 (`AppDatabase`). Any future schema changes must use explicit migration strategies instead of destructive drops.
4. **Theme Contrast Across App**:
   * Hardcoded `Color.White` was recently removed and unified under `LocalAppThemeColors` to guarantee light theme readability. This dynamic pattern must be preserved strictly.

---

## 7. Recommended CleverKeyboard 2.0 Roadmap

* **Phase 1: Architecture Stabilization**: Establish unified Apple + Gboard + Nothing OS theme palette (`#17191F`, `#20242D`, `#292D36`, `#80BFFF`, `#F2F5FA`, `#929AA8`, `#343A45`) and ensure Android system light/dark mode support.
* **Phase 2: Dashboard Redesign**: Implement the 5 required dashboard sections (Header, Interactive Preview, AI Assistant, Feature Shortcuts, Organized Categories).
* **Phase 3: Keyboard UI Redesign**: Polish keycap surfaces, toolbar customization, and 3-word suggestion bar.
* **Phase 4: Typing Intelligence**: Reinforce offline autocorrect, 3-word prediction, and sensitive input protection.
* **Phase 5: AI Intelligence**: Strengthen AI Write, AI Reply, Fix, Rewrite, Continue, Translation, and 6-Field Prompt Builder.
* **Phase 6: Multilingual & Transliteration**: Ensure seamless English, Tamil, and Tanglish mixed-mode typing.
* **Phase 7: Clipboard & Productivity**: Polish 50-item clipboard history, PIN protection, and snippet shortcuts (`;mail`).
* **Phase 8: Theme Studio**: Standardize on Obsidian, Porcelain, and Aurora themes with live preview.
* **Phase 9: Voice & Accessibility**: Verify microphone integration, TalkBack accessibility, and 48dp touch targets.
* **Phase 10: Performance & Privacy**: Zero sensitive leaks, verify memory usage and battery drain.
* **Phase 11: Testing & Release**: Complete unit test execution, debug build, and changelog finalization.
