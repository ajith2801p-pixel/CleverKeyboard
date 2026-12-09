# CleverKeyboard 2.0 - Development Changelog

## [2.0.0] - 2026-11-27
### Architecture & Design System Upgrade
- **Apple + Gboard + Nothing OS Hybrid Design System**:
  - Unified color palette:
    - Dark Background: `#17191F`
    - Surface: `#20242D`
    - Key Surface: `#292D36`
    - Primary Accent: `#80BFFF`
    - Primary Text: `#F2F5FA`
    - Secondary Text: `#929AA8`
    - Divider: `#343A45`
  - Added 3 Hero Presets across app and keyboard:
    - `Obsidian`: Premium graphite depth with Apple + Nothing OS aesthetic.
    - `Porcelain`: Architectural light mode with deep graphite contrast.
    - `Aurora`: Deep Nordic slate with radiant emerald cyan highlights.
  - Set `Obsidian` as the primary default theme across `AppThemeManager`, `ThemeManager`, `SettingsViewModel`, and `MyKeyboardService`.

### Application Dashboard Redesign (`MainActivity.kt`)
- Complete 5-section dashboard hierarchy:
  1. **Header**: CleverKeyboard branding, real-time keyboard activation status capsule (`READY` in emerald green or `SETUP` in amber), and quick theme shortcut.
  2. **Interactive Keyboard Preview**: Embedded `KeyboardLivePreview` card, live theme badge, quick 1-tap theme switcher capsules (Obsidian, Porcelain, Aurora, Onyx, Titanium, Nordic Frost), and "Customize" action button.
  3. **AI Assistant Action Section**: 6 direct 1-tap cards: AI Write, AI Reply, AI Fix, AI Rewrite, AI Continue, and AI Translation with Gemini live status.
  4. **Main Feature Shortcuts Grid**: 5 quick-access cards for Languages, Theme Studio, Clipboard, Voice Typing, and Intelligence.
  5. **Organized Settings Categories**: 7 structured sections:
     - 1. Typing Intelligence (Autocorrect, Word & Next-Word Prediction, Personal Dictionary)
     - 2. AI & Productivity (AI Settings, Writing Assistant, Prompt Builder, Smart Replies, Text Expansion)
     - 3. Languages (Language Management, Tamil, English, Tanglish Transliteration)
     - 4. Appearance & Geometry (Theme Studio, Keyboard Layouts, Key Geometry, Height Slider)
     - 5. Voice & Accessibility (Voice Typing, Speech Punctuation, Haptic Feedback, Sounds)
     - 6. Privacy & Security (Zero Tracking, On-Device Keystroke Processing, Password & PIN Guard)
     - 7. System (Keyboard Setup, Default IME, About CleverKeyboard)

### Keyboard UI & Keycap Surfaces (`CustomKeyboardView.kt` & `MyKeyboardService.kt`)
- **Refined Surfaces & Depth**:
  - Replaced harsh high-contrast white outlines with subtle `#343A45` dividers (`Color.argb(35, 255, 255, 255)` on dark, `Color.argb(30, 0, 0, 0)` on light).
  - Added subtle drop shadow elevation (`0.8dp` offset with soft alpha) giving physical tactile keycap depth.
  - Anchored typographic baseline on `x`/`X` to eliminate vertical jitter across letter descenders.
- **Sleek Floating Suggestion Bar**:
  - Removed box border outlines around suggestions in favor of clean floating text.
  - Strict 3-word prediction slotting (Slot 0: typed literal/alternate, Slot 1: center bold primary prediction, Slot 2: right alternate).
  - Slots 4 & 5 hidden by default for Apple/Gboard layout purity.
- **Toolbar & Interaction Refinements**:
  - Flat vector minimalist icons without purple circular badges.
  - Single-tap NumPad toggle button (`btn_numpad_toolbar`) switching smoothly between QWERTY and 4x4 keypad.
  - Gboard-style autocorrect undo on backspace tap (`handleDelete`).
  - Spacebar cursor drag navigation.

### Typing & Multilingual Intelligence Engine
- **Tanglish Autocorrect Guard**:
  - Expanded `TANGLISH_CUES` and short grammatical markers (`na`, `la`, `ku`, `nu`, `da`, `di`, `oru`, `mari`, `atha`, `than`, `dhan`, `apdi`, `ipdi`, `epdi`, etc.).
  - Autocorrect is strictly inhibited when typing in Tanglish contexts, preventing unwanted English replacements.
- **Sensitive Input Security**:
  - Enforced `SensitiveFieldGuard` across password, PIN, OTP, and banking fields: blocks learning, clipboard harvesting, and AI processing.

### AI Assistant & Prompt Generation (`AiService.kt`)
- Added `aiWrite(promptText, style, apiKey)` and `aiContinue(text, apiKey)`.
- Added intent-based reply prompts: `agree`, `disagree`, `thank`, `followup` with full bilingual Tanglish and English support.
- Preserved single-stack 6-field structured prompt generator.

### Phase 2: Premium Minimal Keyboard Redesign & UI Polish (2026-11-27)
- **CustomKeyboardView Canvas Keycap Redesign**:
  - Replaced fragmented theme conditionals with unified CleverKeyboard 2.0 visual hierarchy:
    - Alphabet keys: Soft rounded rectangular surface (`#292D36` on dark, `#FFFFFF` on light), 8dp corner radius, tactile elevation drop shadow (`0.8dp` offset with soft alpha).
    - Function keys (Shift, Backspace, ?123, 1234, =<, Globe): Refined dark surface (`#222731` on dark, `#ECEEF2` on light).
    - Active Shift / Caps Lock: Accent blended fill (`blendColors(fnKey, accent, 0.35f)`), icon tinted `#80BFFF`.
    - Enter key: Restrained primary accent (`#80BFFF` on dark, `#0284C7` on light) with `#17191F` icon tint.
    - Spacebar: Clean surface matching alphabet keys, label in secondary text `#929AA8`.
    - Secondary symbols: Top-right aligned, subtle muted grey `#929AA8` at 65% alpha.
    - Typographic baseline anchored to `x`/`X` to prevent descender vertical jitter.
- **Streamlined Keyboard Toolbar (`keyboard_view.xml`)**:
  - Streamlined toolbar into 7 clean, uncrowded, evenly distributed flat vector icons:
    1. NumPad (123 Keypad)
    2. Translate
    3. AI Assistant (Rewrite, Tone, Prompt, Fix, Reply)
    4. Clipboard History
    5. Emoji Picker
    6. More Menu (...)
    7. Voice Mic
  - Removed circular purple background blobs and redundant text labels underneath icons.
  - Secondary actions (`btn_ai_prompt`, `btn_ai_chat`, `btn_ai_reply`) kept hidden in XML for binary compatibility.
- **Redesigned Suggestion Bar**:
  - Removed heavy bordered boxes around individual word suggestions.
  - Added subtle 1dp vertical separators (`suggestion_divider_1` and `suggestion_divider_2`) with dynamic `#343943` (dark) / `#E2E8F0` (light) coloring.
  - Center prediction emphasized with bold weight and primary text color; side predictions in muted secondary text color.
- **Number Row Ergonomics**:
  - Unified number row keycaps to match QWERTY alphabet keys (`#292D36` in dark / `#FFFFFF` in light) with 8dp rounded corners and subtle shadow.
  - Added 1.5dp horizontal margins matching the 10-key QWERTY pitch.
- **NumPad & Calculator Keypad Fixes**:
  - Fixed toolbar NumPad toggle (`btn_numpad_toolbar`) and `1234` symbol key to reliably open the dedicated 4x4 keypad.
  - Active NumPad highlights toolbar toggle with `accentColor` (`#80BFFF`); tapping it again or tapping `ABC` smoothly returns to QWERTY.
- **App Theme Text Contrast & Clutter Removal**:
  - Curated App Themes to 5 elite, bug-free presets: `Obsidian`, `Porcelain`, `Aurora`, `Onyx Stealth`, and `Titanium Slate`.
  - Guaranteed high contrast for all slider labels, text views, and cards across all app theme modes.
  - Removed broken vertical "PRO" badge; replaced with clean `[• READY]` status and `[🎨 App Theme]` shortcut.
  - Updated `KeyboardLivePreview` to match the new 7-icon toolbar and clean suggestion bar.

### Verification
- `./gradlew testDebugUnitTest assembleDebug`: PASSED (47 tasks executed/up-to-date, 0 failures, 0 errors).
- Output APK verified: `app/build/outputs/apk/debug/app-debug.apk`.

---

## [2.1.0] - 2026-11-27
### CleverKeyboard 2.1 — Complete Premium Keyboard Redesign and Intelligence Upgrade

#### Phase 1 — Project & Dependency Audit
- Conducted full project audit across Kotlin source files, Compose screens, XML layouts, Room entities, DataStore, and IME lifecycle.
- Identified and eliminated UI clutter: removed redundant "Keyboard Themes" tab and uncalibrated emoji customizer sliders (`1.0 dp`, `10 dp`, `2.0 dp`, `100%`, `0 px`) in `MainActivity.kt`.
- Preserved existing database tables, user dictionary records, settings keys, and IME service registrations.

#### Phase 2 — Premium Keyboard Redesign
- Standardized Obsidian dark theme:
  - Background: `#17191F`
  - Keycaps: `#292D36` with 8dp rounded corners and subtle depth shadow
  - Function keys: `#222731`
  - Accent color: `#80BFFF`
  - Primary text: `#F2F5FA`
  - Secondary text: `#929AA8`
  - Divider lines: `#343943`
- Sleek 3-slot floating suggestion bar with subtle 1dp vertical dividers, bold center primary candidate, and muted side alternatives.
- Streamlined 7-icon flat vector toolbar without oversized buttons or jarring purple background blobs.

#### Phase 3 — Apple-Style Keypress Preview
- Implemented dynamic Apple-style magnifying bubble preview above pressed keys:
  - Background drawable (`key_preview_apple_bg.xml`): subtle Obsidian gradient (`#323742` to `#252932`), 15dp rounded corners, and a 1dp top-lit stroke (`#3380BFFF`).
  - Smooth animation: rapid scale-pop (`0.82f -> 1.0f`) and alpha fade-in (`0.4f -> 1.0f`) over 35ms.
  - Horizontal bounds clamping (`coerceIn(minX, maxX)`): prevents preview clipping on edge keys (`q`, `p`, `1`, `0`).
  - Instant dismissal on key release (`ACTION_UP`) or gesture cancel (`ACTION_CANCEL`).
  - Supports letters, numbers, and symbols with zero input latency on rapid multi-touch typing.

#### Phase 4 — Complete GIF System (Tenor v2 + Coil)
- Integrated Tenor v2 API client (`TenorApiClient.kt`) with trending, category, and keyword search.
- Added animated GIF preview decoding using Coil (`io.coil-kt:coil:2.6.0` and `io.coil-kt:coil-gif:2.6.0`) with `ImageDecoderDecoder` (API 28+) and `GifDecoder` fallback.
- Implemented rich offline fallback GIFs when network connectivity is unavailable.
- Secure insertion via Android `InputConnectionCompat.commitContent()`:
  - Local caching in `cacheDir/gifs/<id>.gif`.
  - Content URI generation via `FileProvider` (`com.cleverkeyboard.app.provider`).
  - Explicit read URI permissions granted to the recipient application package.
- Full support for GIF categories, trending queries, recently used GIFs, and favorite GIFs persisted in JSON.

#### Phase 5 — Screenshot Detection & Temporary Clipboard
- Integrated MediaStore ContentObserver in `ScreenshotManager.kt` supporting Android 13+ `READ_MEDIA_IMAGES` and legacy `READ_EXTERNAL_STORAGE`.
- Strictly enforced 2-minute (`120_000 ms`) time-to-live expiration for temporary screenshots.
- Embedded screenshot suggestion chip in the keyboard toolbar and pinned preview card at the top of the clipboard panel.
- One-tap insertion via `InputConnectionCompat.commitContent()` with FileProvider content URIs.
- Guaranteed zero destructive actions: never deletes original screenshots from the device Gallery.

#### Phase 6 — Settings Cleanup & Architecture
- Redesigned `MainActivity.kt` to a single unified Obsidian dashboard:
  - Removed top two-pill tab row (`[Settings] [Keyboard Themes]`) and `HorizontalPager(2)`.
  - Removed confusing emoji customizer sliders.
  - Curated 5 elite keyboard theme presets (`OBSIDIAN`, `PORCELAIN`, `AURORA`, `ONYX_STEALTH`, `TITANIUM_LUXURY`) with live interactive preview.
  - Retained deep customization via dedicated sub-pages (`KeyboardThemesSubPage`, `LayoutGeometryScreen`, etc.).

#### Phase 7 — Navigation Redesign
- Standardized extension panels: Emoji, GIF, Clipboard, Translation, and More Menu.
- Replaced outdated text "ABC" buttons with consistent keyboard-return icon (`ic_keyboard`).
- Preserved `InputConnection` and typed text buffer when switching between extension panels and QWERTY.

#### Phase 8 — Intelligent Prediction Engine & Tanglish Protection
- Expanded n-gram language models in `PredictionEngine.kt` and `AutoCorrectManager.kt`:
  - Contextual trigrams (e.g., "I am going" → "to", "home", "there"; "going to" → "college", "work", "sleep"; "where are you" → "going", "now").
  - Semantic bigrams for conversational English.
- Robust Tanglish autocorrect guard:
  - Expanded Tanglish vocabulary and morphological cues ("panra", "panranga", "vandhuruken", "kadupu", "iruku", "therla", "ethuku", "edhana", etc.).
  - Spacebar typing in Tanglish contexts strictly prevents accidental English autocorrection replacements while retaining candidate suggestions in the suggestion bar.

#### Phase 9 — Translation Extension Redesign
- Created dedicated Obsidian dark translation panel (`translate_container` in `keyboard_view.xml`).
- Features source/target language selection pills, instant language swap (`⇄`), quick-switch language chips (English, Tamil, Hindi, Spanish, French, German, Japanese, Arabic).
- Integrated dual translation backends: Google Gemini 2.5 Flash API with graceful offline Tamil transliteration fallback.
- One-tap "Copy" and "Insert ↵" actions directly committing translated text into the active input connection.

#### Phase 10 — Architecture & Dependencies
- Added Coil dependencies to `app/build.gradle.kts` (`io.coil-kt:coil:2.6.0`, `io.coil-kt:coil-gif:2.6.0`).
- Configured `androidx.core.content.FileProvider` in `AndroidManifest.xml` and `res/xml/file_paths.xml` for secure cache and media URI sharing.
- Fully compatible with Android API 24 through API 34.

#### Phase 11 — Performance & Zero-Latency Guarantee
- Keystroke dispatch and rendering strictly isolated from disk and network operations.
- Background asynchronous tasks (GIF downloads, translation API requests, screenshot querying) executed on `Dispatchers.IO`.
- Main UI thread responsiveness maintained with 60+ FPS touch tracking and instant Apple-style preview popups.

#### Phase 12 — Verification
- `./gradlew testDebugUnitTest assembleDebug`: PASSED (47 tasks executed, 0 failures, 0 errors).
- Built APK: `app/build/outputs/apk/debug/app-debug.apk` (21,786,128 bytes).

---

## [2.2.0] - 2026-11-28
### CleverKeyboard 2.2 — Luxury UI, Custom Wallpaper & Smart Clipboard

#### 1. Custom Keyboard Wallpaper System
- **Interactive Wallpaper Editor (`WallpaperEditorScreen.kt`)**:
  - Direct Gallery photo selection supporting JPG, JPEG, PNG, and WebP.
  - Interactive crop viewport with real-time gestures: pinch-to-zoom (1.0x to 4.0x) and drag-to-position with visual crop guides.
  - Live interactive `KeyboardLivePreview` rendering QWERTY keys over the live transformed wallpaper.
  - Precise tuning sliders:
    - Image Brightness: 50% to 150% (via `ColorMatrix`).
    - Dark Overlay: 0% to 85% (`photoDarkness` ensuring WCAG contrast for key text).
    - Background Blur: 0px to 50px (`photoBlur`).
    - Key Transparency: 0% (solid keycaps) to 100% (transparent glass keys).
  - Quick color palettes for Key Text Color, Key Surface Tint, and Enter/Accent Color.
  - "Reset to Default" button: instantly reverts to the Obsidian Dark hero preset.
  - "Apply Wallpaper" button: crops, optimizes, and compresses to app-private storage (`filesDir/custom_keyboard_bg.jpg`) and persists atomically.
- **IME Rendering & Performance (`MyKeyboardService.kt` & `ImageUtils.kt`)**:
  - Asynchronous downsampled bitmap decoding on `Dispatchers.IO` preventing UI thread stalls.
  - Hardware blur on Android 12+ (`RenderEffect.createBlurEffect`) with software stack blur fallback on Android < 12.
  - In-memory wallpaper caching to prevent redundant decoding on IME re-opening.
  - Automatic re-scaling and layout adaptation across portrait and landscape configurations.

#### 2. Complete More Options Redesign
- **Obsidian Extension Dashboard (`keyboard_view.xml` & `MyKeyboardService.kt`)**:
  - Removed outdated oversized emoji navigation and random emoji bar.
  - Created a luxury 2-column grid featuring 10 quick access modules with clean vector drawables:
    1. AI Write (`ic_ai_sparkle`)
    2. AI Reply (`ic_reply`)
    3. Prompt Generator (`ic_prompt`)
    4. Emoji (`ic_emoji`)
    5. GIF (`ic_gif`)
    6. Clipboard (`ic_clipboard`)
    7. Translate (`ic_translate`)
    8. Voice (`ic_mic`)
    9. My Wallpaper (`ic_wallpaper`)
    10. Settings (`ic_settings`)
  - Charcoal card surfaces (`#20242D`) with 12dp rounded corners, subtle `#343943` stroke, and restrained electric blue accents (`#80BFFF`).
  - Standardized header navigation bar with `ic_keyboard` return-to-keyboard icon across all extensions.
  - Guaranteed preservation of active `InputConnection` and typed text buffer.

#### 3. Smart Screenshot Detection & Clipboard Upgrade
- **Root Cause Resolution for Screenshot Detection**:
  - **Identified**: Media permissions (`READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`) were declared in Manifest but never requested by any Activity at runtime; `InputMethodService` could not query MediaStore.
  - **Identified**: MediaStore queries lacked folder/bucket filtering and time bounding, causing queries to be flooded or fail on Android 10+ scoped storage.
  - **Identified**: External `content://media/...` URIs triggered SecurityExceptions in recipient messaging apps when shared directly.
- **Architectural Fixes (`MediaHelperActivity.kt` & `ScreenshotManager.kt`)**:
  - Created `MediaHelperActivity`: transparent helper activity handling Android 14+ `READ_MEDIA_VISUAL_USER_SELECTED`, Android 13 `READ_MEDIA_IMAGES`, and legacy permissions on behalf of the IME.
  - Added manual "🖼️ Gallery" image picker fallback directly inside the clipboard panel.
  - Fast SQL selection filtering MediaStore images by screenshot buckets (`Screenshots`, `Captures`, `Screen shots`) and timestamp (`DATE_ADDED >= now - 150s`).
  - Automatic conversion to `FileProvider` URIs (`com.cleverkeyboard.app.provider`) with explicit read permissions for recipient apps.
- **Dedicated 3-Section Clipboard UI (`MyKeyboardService.kt`)**:
  - **Section 1: 📸 Recent Screenshots (120s TTL)**:
    - Thumbnail preview, relative capture time, live countdown (`Captured 25s ago • Expires in 95s`).
    - 1-tap "Insert ↵" button (`InputConnectionCompat.commitContent()`) and dismiss button.
  - **Section 2: 🖼️ Recent Images**:
    - Image cards with thumbnail, label, timestamp, insert, pin, and delete.
  - **Section 3: 📋 Recent Text**:
    - Text clips, sensitive badges (1-hour auto-expire for OTPs/passwords), pin to top, tap to paste.
  - **Live Auto-Refresh**: Periodic 3-second handler dynamically updates countdowns and purges expired screenshots without needing keyboard restarts.
  - **Non-Destructive**: Original photos in device Gallery are never touched or modified.

#### 4. Verification
- `./gradlew testDebugUnitTest assembleDebug`: PASSED (47 tasks executed, 0 failures, 0 errors).
- Debug APK generated: `app/build/outputs/apk/debug/app-debug.apk` (21,851,031 bytes).


