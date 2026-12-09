package com.cleverkeyboard.app.keyboard

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.provider.MediaStore
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.inputmethodservice.Keyboard
import android.inputmethodservice.KeyboardView
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.graphics.Typeface
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.cleverkeyboard.app.MainActivity
import com.cleverkeyboard.app.R
import com.cleverkeyboard.app.voice.VoicePermissionActivity
import com.cleverkeyboard.app.network.AiService
import com.cleverkeyboard.app.data.ApiKeyManager
import com.cleverkeyboard.app.autocorrect.AutoCorrectManager
import com.cleverkeyboard.app.autocorrect.SuggestionItem
import com.cleverkeyboard.app.clipboard.ClipboardHistoryManager
import com.cleverkeyboard.app.clipboard.ClipboardItem
import android.content.ClipDescription
import android.net.Uri
import android.util.Size
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.cleverkeyboard.app.clipboard.ScreenshotManager
import com.cleverkeyboard.app.clipboard.ScreenshotItem
import com.cleverkeyboard.app.autofill.UserAutofillManager
import com.cleverkeyboard.app.gif.GifManager
import com.cleverkeyboard.app.gif.GifItem

import com.cleverkeyboard.app.emoji.EmojiManager
import com.cleverkeyboard.app.data.KeyboardTheme
import com.cleverkeyboard.app.data.ThemeManager
import com.cleverkeyboard.app.util.ImageUtils
import com.cleverkeyboard.app.clipboard.MediaHelperActivity
import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.ArrayDeque

@Suppress("DEPRECATION")
class MyKeyboardService : InputMethodService(), KeyboardView.OnKeyboardActionListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val aiService = AiService.getInstance()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var keyboardView: CustomKeyboardView? = null
    private var qwertyKeyboard: Keyboard? = null
    private var symbolsKeyboard: Keyboard? = null
    private var symbolsShiftKeyboard: Keyboard? = null
    private var tamilKeyboard: Keyboard? = null
    private var tamilShiftKeyboard: Keyboard? = null

    // Undo Autocorrect state (Gboard style)
    private var lastAutocorrectOriginal: String? = null
    private var lastAutocorrectReplacement: String? = null
    private var lastAutocorrectTrailing: String = " "
    private var undoneAutocorrectWord: String? = null
    private var justCommittedSuggestionWithSpace: Boolean = false
    private var suggestionCorrectionPillDrawable: GradientDrawable? = null

    // Real-Time Intelligence & Grammar state
    private var activeGrammarFix: com.cleverkeyboard.app.intelligence.GrammarFix? = null
    private var activeTypingContext: com.cleverkeyboard.app.intelligence.TypingContext? = null

    // Shift & Auto-Capitalization state
    private var isShifted = false
    private var isShiftLocked = false
    private var isAutoCapitalized = false
    private var lastShiftPressTime = 0L
    private var lastSpacePressTime = 0L

    // UI elements from keyboard_view.xml
    private var keyboardBgImage: ImageView? = null
    private var keyboardBgOverlay: View? = null
    private var keyboardRoot: LinearLayout? = null
    private var aiToolbarContainer: LinearLayout? = null

    // Row 0 AI buttons & labels
    private var btnNumpadToolbar: View? = null
    private var iconNumpadToolbar: ImageView? = null
    private var btnAiTranslate: View? = null
    private var btnAiPrompt: View? = null
    private var btnAiSparkle: View? = null
    private var btnAiChat: View? = null
    private var btnClipboard: View? = null
    private var btnAiReply: View? = null
    private var btnEmoji: View? = null
    private var btnMoreDots: View? = null
    private var btnMicToolbar: View? = null

    private var textNumpadToolbar: TextView? = null
    private var textAiTranslate: TextView? = null
    private var textAiPrompt: TextView? = null
    private var textAiSparkle: TextView? = null
    private var textAiChat: TextView? = null
    private var textClipboard: TextView? = null
    private var textAiReply: TextView? = null
    private var textEmoji: TextView? = null
    private var textMoreDots: TextView? = null
    private var textMicToolbar: TextView? = null

    // Specialized Mode Panels
    private var numPadContainer: View? = null
    private var emojiContainer: View? = null
    private var clipboardContainer: View? = null
    private var moreMenuContainer: View? = null
    private var moreSubpanelContainer: LinearLayout? = null
    private var keyboardBottomDismissBar: LinearLayout? = null
    private var btnKeyboardDismiss: View? = null
    private var btnBottomSwitchKb: View? = null
    private var iconKeyboardDismiss: ImageView? = null
    private var iconBottomSwitchKb: ImageView? = null

    // Mode States
    private var isOneHanded = false
    private var oneHandedSideLeft = true
    private var isFloating = false

    // Undo / Redo Stacks
    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()

    // Clipboard & Helper Broadcast Listeners
    private var clipboardManager: ClipboardManager? = null
    private var primaryClipChangedListener: ClipboardManager.OnPrimaryClipChangedListener? = null
    private var mediaHelperReceiver: BroadcastReceiver? = null
    private var gifSearchJob: kotlinx.coroutines.Job? = null
    private val gifHttpClient: okhttp3.OkHttpClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }
    private val repeatedDeleteHandler = Handler(Looper.getMainLooper())
    private var isHoldingPanelDelete = false
    private val repeatedDeleteRunnable = object : Runnable {
        override fun run() {
            if (isHoldingPanelDelete) {
                playKeyFeedback()
                handleDelete()
                repeatedDeleteHandler.postDelayed(this, 50L)
            }
        }
    }

    // Emoji search & category state
    private var currentEmojiCategory = 0
    private var isEmojiSearchMode = false
    private var emojiGrid: GridLayout? = null
    private var emojiCategoriesContainer: LinearLayout? = null
    private var emojiCategoriesScroll: View? = null
    private var emojiSearchInput: EditText? = null
    private var emojiBottomBar: View? = null

    // Clipboard view references
    private var clipboardItemsContainer: LinearLayout? = null
    private var clipboardEmptyView: View? = null
    private var clipboardScrollView: ScrollView? = null

    // Row 1 Suggestion Bar (3 Main Suggestions + Dividers)
    private var suggestionScrollView: View? = null
    private var suggestionBarContainer: LinearLayout? = null
    private var suggestion1: TextView? = null
    private var suggestion2: TextView? = null
    private var suggestion3: TextView? = null
    private var suggestion4: TextView? = null
    private var suggestion5: TextView? = null
    private var suggestionDivider1: View? = null
    private var suggestionDivider2: View? = null

    // Row 2 Number Row
    private var numberRowContainer: LinearLayout? = null
    // Key Preview Bubble (0.25s popup)
    private var keyboardContainerLayout: ViewGroup? = null
    private var keyPreviewBubble: TextView? = null
    private val keyLocArray = IntArray(2)
    private val contLocArray = IntArray(2)
    private val keyPreviewDismissHandler = Handler(Looper.getMainLooper())
    private val keyPreviewDismissRunnable = Runnable {
        keyPreviewBubble?.animate()
            ?.alpha(0f)
            ?.scaleX(0.85f)
            ?.scaleY(0.85f)
            ?.setDuration(55L)
            ?.withEndAction {
                keyPreviewBubble?.visibility = View.GONE
            }
            ?.start()
    }

    // Recent Screenshot detection in Suggestion Bar
    private var screenshotChipContainer: View? = null
    private var screenshotChipThumbnail: ImageView? = null
    private var btnScreenshotChipClose: ImageView? = null
    private var latestScreenshotItem: ScreenshotItem? = null
    private var lastDismissedScreenshotUri: String? = null
    private val screenshotChipHandler = Handler(Looper.getMainLooper())
    private var screenshotObserver: ContentObserver? = null

    @Volatile
    private var lastInternalClipboardCopyMs: Long = 0L

    // Wallpaper caching to avoid decoding on main thread
    private var cachedWallpaperPath: String? = null
    private var cachedWallpaperBitmap: Bitmap? = null
    private var cachedWallpaperLastModified: Long = 0L

    // Real-time clipboard refresh countdown handler (updates countdown labels in-place without rebuilding views)
    private val screenshotCountdownEntries = mutableListOf<Pair<TextView, Long>>()
    private var clipboardPopulateGeneration: Long = 0L
    private val clipboardRefreshHandler = Handler(Looper.getMainLooper())
    private val clipboardRefreshRunnable = object : Runnable {
        override fun run() {
            if (clipboardContainer?.visibility == View.VISIBLE) {
                var needsRebuild = false
                val nowMs = System.currentTimeMillis()
                for ((tv, dateAddedMs) in screenshotCountdownEntries) {
                    val ageSec = Math.max(0L, (nowMs - dateAddedMs) / 1000L)
                    val remaining = (ScreenshotManager.EXPIRY_SECONDS - ageSec).coerceAtLeast(0L)
                    if (remaining <= 0L) {
                        needsRebuild = true
                        break
                    }
                    val formattedAge = when {
                        ageSec <= 5 -> "Just now"
                        ageSec < 60 -> "${ageSec}s ago"
                        else -> "${ageSec / 60}m ${ageSec % 60}s ago"
                    }
                    tv.text = "$formattedAge • Expires in ${remaining}s"
                }
                if (needsRebuild) {
                    populateClipboardList()
                }
                clipboardRefreshHandler.postDelayed(this, 1000L)
            }
        }
    }

    // GIF Keyboard
    private var isGifSearchMode = false
    private var gifContainer: LinearLayout? = null
    private var gifSearchInput: EditText? = null
    private var btnGifClearSearch: ImageView? = null
    private var btnGifBackAbc: View? = null
    private var gifCategoriesScroll: View? = null
    private var gifCategoriesContainer: LinearLayout? = null
    private var gifGridContainer: LinearLayout? = null

    // Dedicated Translation Extension Panel
    private var translateContainer: View? = null
    private var btnTranslateBackKeyboard: View? = null
    private var btnTranslateSourceLang: TextView? = null
    private var btnTranslateSwapLang: View? = null
    private var btnTranslateTargetLang: TextView? = null
    private var translateQuickChipsContainer: LinearLayout? = null
    private var textTranslateSource: TextView? = null
    private var textTranslateResult: TextView? = null
    private var btnTranslateCopy: View? = null
    private var btnTranslateInsert: View? = null
    private var currentSourceLang = "English"
    private var currentTargetLang = "Tamil"
    private var currentTranslatedResultText = ""


    // Sub-panels & Loaders
    private var aiLoadingContainer: LinearLayout? = null
    private var aiLoadingText: TextView? = null
    private var subOptionsPanel: LinearLayout? = null
    private var subOptionsModeLabel: TextView? = null
    private var subOptionsScrollView: android.widget.HorizontalScrollView? = null
    private var subOptionsContainer: LinearLayout? = null
    private var btnCloseSubPanel: Button? = null
    private var aiResultPanel: LinearLayout? = null
    private var aiResultText: TextView? = null
    private var btnAiCopy: Button? = null
    private var btnAiSend: Button? = null

    // AI Tone Selector state
    private var currentAiToneMode: String = "REPLY"
    private var currentAiToneInputText: String = ""
    private var currentAiToneRawTarget: String = ""
    private var currentAiToneResult: String = ""
    private var toneAiJob: kotlinx.coroutines.Job? = null
    private var toneAiGeneration: Long = 0L

    // Clipboard clear confirmation state
    private var lastClearAllClickTime: Long = 0L

    private var currentTheme: KeyboardTheme = KeyboardTheme.OBSIDIAN
    private var audioManager: AudioManager? = null
    private var vibrator: Vibrator? = null
    private var cachedSoundEnabled: Boolean = false
    private var cachedVibrationEnabled: Boolean = true

    // Suggestion deduplication & async job tracking (prevents double work on onKey + onUpdateSelection)
    private var suggestionJob: kotlinx.coroutines.Job? = null
    private var suggestionGeneration: Long = 0L
    private var lastSuggestionContextKey: String? = null
    private var lastSuggestionsCommitTimeMs: Long = 0L

    // Voice Typing
    private var speechRecognizer: SpeechRecognizer? = null

    companion object {
        private const val TAG = "MyKeyboardService"
        private const val CODE_SYMBOL_SHIFT = -6
        private const val CODE_GLOBE = -100
        private const val CODE_EMOJI = -101
        private const val CODE_MIC = -10
        private const val CODE_NUMPAD = -200
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        ThemeManager.init(this)
        refreshFeedbackPrefs()

        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        try {
            val listener = ClipboardManager.OnPrimaryClipChangedListener {
                val clip = clipboardManager?.primaryClip
                if (clip != null && clip.itemCount > 0) {
                    val item = clip.getItemAt(0)
                    val uri = item?.uri
                    val desc = clip.description
                    if (com.cleverkeyboard.app.security.SensitiveFieldGuard.isClipSensitive(desc)) {
                        return@OnPrimaryClipChangedListener
                    }
                    val isImageClip = desc != null && (0 until desc.mimeTypeCount).any { i ->
                        desc.getMimeType(i).startsWith("image/", ignoreCase = true)
                    }

                    if (isImageClip && uri != null) {
                        val isOwnCopy = uri.authority == "${packageName}.provider" ||
                            (System.currentTimeMillis() - lastInternalClipboardCopyMs < 1500L)
                        if (!isOwnCopy) {
                            val label = desc?.label?.toString() ?: "Screenshot"
                            serviceScope.launch(Dispatchers.IO) {
                                val cachedUri = ScreenshotManager.cacheUriToFileProvider(this@MyKeyboardService, uri, "images")
                                ClipboardHistoryManager.addImageItem(this@MyKeyboardService, cachedUri, label)
                                checkRecentScreenshot()
                            }
                        }
                    } else {
                        val text = item?.coerceToText(this)?.toString()
                        if (!text.isNullOrBlank()) {
                            val info = currentInputEditorInfo
                            if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isSensitiveField(info)) {
                                ClipboardHistoryManager.addItem(this, text)
                            }
                        }
                    }
                }
            }
            primaryClipChangedListener = listener
            clipboardManager?.addPrimaryClipChangedListener(listener)
        } catch (e: Exception) {
            Log.e(TAG, "Error adding clipboard listener", e)
        }

        try {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    when (intent?.action) {
                        MediaHelperActivity.ACTION_MEDIA_PERMISSION_RESULT -> {
                            checkRecentScreenshot()
                            if (clipboardContainer?.visibility == View.VISIBLE) {
                                populateClipboardList()
                            }
                        }
                        MediaHelperActivity.ACTION_IMAGE_PICKED -> {
                            if (clipboardContainer?.visibility == View.VISIBLE) {
                                populateClipboardList()
                            }
                        }
                    }
                }
            }
            mediaHelperReceiver = receiver
            val filter = IntentFilter().apply {
                addAction(MediaHelperActivity.ACTION_MEDIA_PERMISSION_RESULT)
                addAction(MediaHelperActivity.ACTION_IMAGE_PICKED)
            }
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (e: Exception) {
            Log.w(TAG, "Error registering MediaHelper receiver", e)
        }

        // Live observation of Theme & Key Borders changes
        serviceScope.launch {
            ThemeManager.currentTheme.collect { newTheme ->
                applyTheme(newTheme)
            }
        }

        // Preload dictionaries in background
        serviceScope.launch(Dispatchers.IO) {
            AutoCorrectManager.preload(this@MyKeyboardService)
        }
    }

    override fun onCreateInputView(): View {
        val view = layoutInflater.inflate(R.layout.keyboard_view, null)

        // Background views
        keyboardBgImage = view.findViewById(R.id.keyboard_bg_image)
        keyboardBgOverlay = view.findViewById(R.id.keyboard_bg_overlay)
        keyboardRoot = view.findViewById(R.id.keyboard_root)

        // Row 0 AI Toolbar
        aiToolbarContainer = view.findViewById(R.id.ai_toolbar_container)
        btnNumpadToolbar = view.findViewById(R.id.btn_numpad_toolbar)
        iconNumpadToolbar = view.findViewById(R.id.icon_numpad_toolbar)
        btnNumpadToolbar?.setOnClickListener {
            playKeyFeedback()
            if (numPadContainer?.visibility == View.VISIBLE) {
                showQwertyKeyboard()
            } else {
                showNumPad()
            }
        }
        btnAiTranslate = view.findViewById(R.id.btn_ai_translate)
        btnAiPrompt = view.findViewById(R.id.btn_ai_prompt)
        btnAiSparkle = view.findViewById(R.id.btn_ai_sparkle)
        btnAiChat = view.findViewById(R.id.btn_ai_chat)
        btnClipboard = view.findViewById(R.id.btn_clipboard)
        btnAiReply = view.findViewById(R.id.btn_ai_reply)
        btnEmoji = view.findViewById(R.id.btn_emoji)
        btnMoreDots = view.findViewById(R.id.btn_more_dots)
        btnMicToolbar = view.findViewById(R.id.btn_mic_toolbar)

        textNumpadToolbar = view.findViewById(R.id.text_numpad_toolbar)
        textAiTranslate = view.findViewById(R.id.text_ai_translate)
        textAiPrompt = view.findViewById(R.id.text_ai_prompt)
        textAiSparkle = view.findViewById(R.id.text_ai_sparkle)
        textAiChat = view.findViewById(R.id.text_ai_chat)
        textClipboard = view.findViewById(R.id.text_clipboard)
        textAiReply = view.findViewById(R.id.text_ai_reply)
        textEmoji = view.findViewById(R.id.text_emoji)
        textMoreDots = view.findViewById(R.id.text_more_dots)
        textMicToolbar = view.findViewById(R.id.text_mic_toolbar)

        // Specialized Panels
        numPadContainer = view.findViewById(R.id.num_pad_container)
        emojiContainer = view.findViewById(R.id.emoji_container)
        clipboardContainer = view.findViewById(R.id.clipboard_container)
        moreMenuContainer = view.findViewById(R.id.more_menu_container)
        moreSubpanelContainer = view.findViewById(R.id.more_subpanel_container)

        // Status & Sub-options
        aiLoadingContainer = view.findViewById(R.id.ai_loading_container)
        aiLoadingText = view.findViewById(R.id.ai_loading_text)
        subOptionsPanel = view.findViewById(R.id.sub_options_panel)
        subOptionsModeLabel = view.findViewById(R.id.sub_options_mode_label)
        subOptionsScrollView = view.findViewById(R.id.sub_options_scroll)
        subOptionsContainer = view.findViewById(R.id.sub_options_container)
        btnCloseSubPanel = view.findViewById(R.id.btn_close_sub_panel)
        aiResultPanel = view.findViewById(R.id.ai_result_panel)
        aiResultText = view.findViewById(R.id.ai_result_text)
        btnAiCopy = view.findViewById(R.id.btn_ai_copy)
        btnAiSend = view.findViewById(R.id.btn_ai_send)

        btnAiCopy?.setOnClickListener {
            playKeyFeedback()
            if (currentAiToneResult.isNotBlank()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("AI Result", currentAiToneResult))
                ClipboardHistoryManager.addItem(this, currentAiToneResult)
                Toast.makeText(this, "Copied to clipboard!", Toast.LENGTH_SHORT).show()
            }
        }

        btnAiSend?.setOnClickListener {
            playKeyFeedback()
            commitAiToneResult()
        }

        aiResultText?.setOnClickListener {
            playKeyFeedback()
            commitAiToneResult()
        }

        // Row 1 Suggestion Bar (3 Main Suggestions + Dividers)
        suggestionScrollView = view.findViewById(R.id.suggestion_scroll_view)
        suggestionBarContainer = view.findViewById(R.id.suggestion_bar_container)
        suggestion1 = view.findViewById(R.id.suggestion_1)
        suggestion2 = view.findViewById(R.id.suggestion_2)
        suggestion3 = view.findViewById(R.id.suggestion_3)
        suggestion4 = view.findViewById(R.id.suggestion_4)
        suggestion5 = view.findViewById(R.id.suggestion_5)
        suggestionDivider1 = view.findViewById(R.id.suggestion_divider_1)
        suggestionDivider2 = view.findViewById(R.id.suggestion_divider_2)

        // Row 2 Number Row
        numberRowContainer = view.findViewById(R.id.number_row_container)

        // Custom Keyboard View (Rows 3-6)
        keyboardView = view.findViewById(R.id.keyboard_view)

        keyboardContainerLayout = view.findViewById(R.id.keyboard_container_layout)
        keyPreviewBubble = view.findViewById(R.id.key_preview_bubble)
        screenshotChipContainer = view.findViewById(R.id.screenshot_chip_container)
        screenshotChipThumbnail = view.findViewById(R.id.screenshot_chip_thumbnail)
        btnScreenshotChipClose = view.findViewById(R.id.btn_screenshot_chip_close)

        btnScreenshotChipClose?.setOnClickListener {
            playKeyFeedback()
            lastDismissedScreenshotUri = latestScreenshotItem?.uri?.toString()
            dismissScreenshotChip()
        }

        screenshotChipContainer?.setOnClickListener {
            playKeyFeedback()
            val shot = latestScreenshotItem
            val primaryUri = shot?.shareableUri ?: shot?.uri
            val fallbackUri = shot?.uri
            lastDismissedScreenshotUri = shot?.uri?.toString()
            if (primaryUri != null) {
                commitScreenshot(primaryUri, fallbackUri = fallbackUri, closeClipboardAfter = false)
            }
            dismissScreenshotChip()
        }

        gifContainer = view.findViewById(R.id.gif_container)
        gifSearchInput = view.findViewById(R.id.gif_search_input)
        btnGifClearSearch = view.findViewById(R.id.btn_gif_clear_search)
        btnGifBackAbc = view.findViewById(R.id.btn_gif_back_abc)
        gifCategoriesScroll = view.findViewById(R.id.gif_categories_scroll)
        gifCategoriesContainer = view.findViewById(R.id.gif_categories_container)
        gifGridContainer = view.findViewById(R.id.gif_grid_container)

        view.findViewById<Button>(R.id.btn_emoji_to_gif)?.setOnClickListener {
            playKeyFeedback()
            showGifKeyboard()
        }

        setupGifKeyboard(view)
        setupTranslatePanel(view)


        // Initialize Keyboard layouts
        qwertyKeyboard = Keyboard(this, R.xml.qwerty)
        symbolsKeyboard = Keyboard(this, R.xml.symbols)
        symbolsShiftKeyboard = Keyboard(this, R.xml.symbols_shift)
        tamilKeyboard = Keyboard(this, R.xml.tamil)
        tamilShiftKeyboard = Keyboard(this, R.xml.tamil_shift)

        val activeLang = AutoCorrectManager.getActiveLanguage(this)
        keyboardView?.keyboard = if (activeLang == AutoCorrectManager.LANG_TA) tamilKeyboard else qwertyKeyboard
        keyboardView?.setOnKeyboardActionListener(this)

        
        keyboardView?.onKeyPreviewListener = preview@ { key, label, isDown ->
            val bubble = keyPreviewBubble ?: return@preview
            if (isDown && key != null && !label.isNullOrEmpty()) {
                keyPreviewDismissHandler.removeCallbacks(keyPreviewDismissRunnable)
                val kbView = keyboardView ?: return@preview
                val container = keyboardContainerLayout ?: return@preview

                kbView.getLocationInWindow(keyLocArray)
                container.getLocationInWindow(contLocArray)

                val keyLeftInCont = (keyLocArray[0] - contLocArray[0]) + key.x
                val keyTopInCont = (keyLocArray[1] - contLocArray[1]) + key.y

                val density = resources.displayMetrics.density
                val bubbleWidth = if (bubble.width > 0) bubble.width else (56 * density).toInt()
                val bubbleHeight = if (bubble.height > 0) bubble.height else (64 * density).toInt()

                val contWidth = if (container.width > 0) container.width.toFloat() else resources.displayMetrics.widthPixels.toFloat()
                val minX = 4f * density
                val maxX = contWidth - bubbleWidth - (4f * density)
                val rawTargetX = keyLeftInCont + (key.width - bubbleWidth) / 2f
                val targetX = rawTargetX.coerceIn(minX, maxX)
                val targetY = (keyTopInCont - bubbleHeight + (6 * density)).coerceAtLeast(2f * density)

                bubble.translationX = targetX
                bubble.translationY = targetY
                if (bubble.text?.toString() != label) {
                    bubble.text = label
                }

                bubble.animate().cancel()
                if (bubble.visibility != View.VISIBLE) {
                    bubble.visibility = View.VISIBLE
                    bubble.scaleX = 0.86f
                    bubble.scaleY = 0.86f
                    bubble.alpha = 0.6f
                    bubble.pivotX = bubbleWidth / 2f
                    bubble.pivotY = bubbleHeight.toFloat()
                    bubble.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .alpha(1.0f)
                        .setDuration(25L)
                        .setInterpolator(android.view.animation.DecelerateInterpolator())
                        .start()
                } else {
                    bubble.alpha = 1.0f
                    bubble.scaleX = 1.0f
                    bubble.scaleY = 1.0f
                }
            } else if (!isDown) {
                keyPreviewDismissHandler.removeCallbacks(keyPreviewDismissRunnable)
                keyPreviewDismissHandler.postDelayed(keyPreviewDismissRunnable, 40L)
            }
        }

        keyboardView?.onSpaceLongPressListener = {
            playKeyFeedback()
            showLanguageSelectorPanel()
        }
        keyboardView?.onGlobeLongPressListener = {
            playKeyFeedback()
            showLanguageSelectorPanel()
        }
        keyboardView?.onCursorMoveListener = { direction ->
            moveCursor(direction)
        }
        keyboardView?.onSwipeWordListener = { visitedChars ->
            val candidates = AutoCorrectManager.matchSwipeTrajectory(this, visitedChars)
            if (candidates.isNotEmpty()) {
                val topCandidate = candidates.first()
                lastAutocorrectOriginal = ""
                lastAutocorrectReplacement = topCandidate
                lastAutocorrectTrailing = " "
                justCommittedSuggestionWithSpace = true
                currentInputConnection?.commitText(topCandidate + " ", 1)
                val activeLang = AutoCorrectManager.getActiveLanguage(this)
                com.cleverkeyboard.app.intelligence.CleverIntelligenceEngine.getInstance(this)
                    .onWordCommitted(topCandidate, activeLang, currentInputEditorInfo)
                updateSuggestions()
            }
        }
        keyboardView?.onContinuousDeleteListener = {
            handleDelete()
        }
        keyboardView?.onKeyModeChangeLongPress = {
            playKeyFeedback()
            showNumPad()
        }
        keyboardView?.onKeySecondaryCharacter = { secondaryChar ->
            val ic = currentInputConnection
            if (ic != null) {
                lastAutocorrectOriginal = null
                lastAutocorrectReplacement = null
                ic.commitText(secondaryChar.toString(), 1)
                updateSuggestions()
            }
        }

        try {
            window?.window?.decorView?.setBackgroundColor(ThemeManager.getTheme(this).keyboardBgColor)
        } catch (_: Exception) {}

        setupNumberRow(view)
        setupAiButtons()
        setupSuggestionBar()
        setupNumPad(view)
        setupEmojiKeyboard(view)
        setupClipboard(view)
        setupMoreMenu(view)
        setupBottomDismissBar(view)
        applyTheme(ThemeManager.getTheme(this))

        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)

        // Refresh theme & feedback caches
        refreshFeedbackPrefs()
        lastSuggestionContextKey = null
        hideSubPanel()
        applyTheme(ThemeManager.getTheme(this))
        keyboardView?.isSwipeTypingEnabled = AutoCorrectManager.isSwipeTypingEnabled(this)

        // Security & Privacy Guard: Protect passwords, PINs and sensitive fields
        val isSensitive = com.cleverkeyboard.app.security.SensitiveFieldGuard.isSensitiveField(info)
        if (isSensitive) {
            suggestionScrollView?.visibility = View.GONE
            suggestionBarContainer?.visibility = View.GONE
            btnAiTranslate?.isEnabled = false
            btnAiTranslate?.alpha = 0.35f
            btnAiPrompt?.isEnabled = false
            btnAiPrompt?.alpha = 0.35f
            btnAiSparkle?.isEnabled = false
            btnAiSparkle?.alpha = 0.35f
            btnAiChat?.isEnabled = false
            btnAiChat?.alpha = 0.35f
            btnAiReply?.isEnabled = false
            btnAiReply?.alpha = 0.35f
            btnClipboard?.isEnabled = false
            btnClipboard?.alpha = 0.35f
        } else {
            btnAiTranslate?.isEnabled = true
            btnAiTranslate?.alpha = 1.0f
            btnAiPrompt?.isEnabled = true
            btnAiPrompt?.alpha = 1.0f
            btnAiSparkle?.isEnabled = true
            btnAiSparkle?.alpha = 1.0f
            btnAiChat?.isEnabled = true
            btnAiChat?.alpha = 1.0f
            btnAiReply?.isEnabled = true
            btnAiReply?.alpha = 1.0f
            btnClipboard?.isEnabled = true
            btnClipboard?.alpha = 1.0f
        }

        // BUG 1 FIX: Default mode is ALWAYS full QWERTY keyboard.
        // Show Number Pad ONLY when TYPE_CLASS_NUMBER or TYPE_CLASS_PHONE is present,
        // and NEVER for TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE.
        val theme = ThemeManager.getTheme(this)
        if (com.cleverkeyboard.app.clipboard.MediaHelperActivity.pendingReopenClipboard) {
            com.cleverkeyboard.app.clipboard.MediaHelperActivity.pendingReopenClipboard = false
            showClipboard()
        } else if (theme.autoNumPadForOtp && isNumericInputType(info)) {
            showNumPad()
        } else {
            showQwertyKeyboard()
        }
        hideSubPanel()

        // Enter key action configuration (App-aware icon: Send / Search / Done / Next / Newline)
        updateEnterKeyAction(info)

        // Update language label on spacebar
        updateLanguageDisplay(showToast = false)
        registerScreenshotObserver()
        checkRecentScreenshot()

        // Auto-Capitalization for First Letter / Empty Field
        if (shouldAutoCapitalize(info)) {
            val textBefore = currentInputConnection?.getTextBeforeCursor(100, 0)?.toString() ?: ""
            val needsCapital = textBefore.isBlank() || textBefore.endsWith("\n") || Regex("[.?!]\\s+$").containsMatchIn(textBefore)
            setShiftState(shifted = needsCapital, auto = needsCapital)
        } else {
            setShiftState(shifted = false, auto = false)
        }

        updateSuggestions()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateSuggestions(skipIfSameContext = true)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        isHoldingPanelDelete = false
        repeatedDeleteHandler.removeCallbacks(repeatedDeleteRunnable)
        keyPreviewDismissHandler.removeCallbacks(keyPreviewDismissRunnable)
        keyPreviewBubble?.animate()?.cancel()
        keyPreviewBubble?.visibility = View.GONE
        dismissScreenshotChip()
        speechRecognizer?.stopListening()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        dismissScreenshotChip()
        unregisterScreenshotObserver()
        showQwertyKeyboard()
        deactivateEmojiSearchMode()
        deactivateGifSearchMode()
        resetDefaultSuggestions()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    private fun isNumericInputType(info: EditorInfo?): Boolean {
        if (info == null) return false
        val cls = info.inputType and EditorInfo.TYPE_MASK_CLASS
        // If it is text or multi-line, NEVER treat as numeric! Always QWERTY!
        if (cls == EditorInfo.TYPE_CLASS_TEXT) return false
        if ((info.inputType and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0) return false

        return cls == EditorInfo.TYPE_CLASS_NUMBER || cls == EditorInfo.TYPE_CLASS_PHONE || cls == EditorInfo.TYPE_CLASS_DATETIME
    }

    override fun onDestroy() {
        super.onDestroy()
        isHoldingPanelDelete = false
        repeatedDeleteHandler.removeCallbacksAndMessages(null)
        clipboardRefreshHandler.removeCallbacksAndMessages(null)
        keyPreviewDismissHandler.removeCallbacksAndMessages(null)
        screenshotChipHandler.removeCallbacksAndMessages(null)
        mainHandler.removeCallbacksAndMessages(null)
        gifSearchJob?.cancel()
        suggestionJob?.cancel()
        try {
            primaryClipChangedListener?.let { clipboardManager?.removePrimaryClipChangedListener(it) }
            primaryClipChangedListener = null
        } catch (_: Exception) {}
        try {
            mediaHelperReceiver?.let { unregisterReceiver(it) }
            mediaHelperReceiver = null
        } catch (_: Exception) {}
        deactivateGifSearchMode()
        dismissScreenshotChip()
        unregisterScreenshotObserver()
        speechRecognizer?.destroy()
        speechRecognizer = null
        serviceScope.cancel()
    }

    // =========================================================================
    // FIX 1: Auto Capitalization Logic
    // =========================================================================

    private fun shouldAutoCapitalize(info: EditorInfo?): Boolean {
        if (info == null) return false
        val theme = ThemeManager.getTheme(this)
        if (!theme.autoCapitalization) return false

        // Do not auto-capitalize on Tamil keyboard
        val lang = AutoCorrectManager.getActiveLanguage(this)
        if (lang == AutoCorrectManager.LANG_TA) return false

        val inputType = info.inputType
        val classType = inputType and EditorInfo.TYPE_MASK_CLASS
        if (classType != EditorInfo.TYPE_CLASS_TEXT) return false

        val variation = inputType and EditorInfo.TYPE_MASK_VARIATION
        if (variation == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == EditorInfo.TYPE_TEXT_VARIATION_URI) {
            return false
        }

        return true
    }

    private fun setShiftState(shifted: Boolean, auto: Boolean = false) {
        isShifted = shifted
        isAutoCapitalized = auto
        if (!shifted) isShiftLocked = false
        val activeLang = AutoCorrectManager.getActiveLanguage(this)
        if (activeLang == AutoCorrectManager.LANG_TA) {
            val targetKb = if (shifted) tamilShiftKeyboard else tamilKeyboard
            if (keyboardView?.keyboard != targetKb) {
                keyboardView?.keyboard = targetKb
            }
        } else {
            qwertyKeyboard?.isShifted = shifted
            if (keyboardView?.keyboard != qwertyKeyboard) {
                keyboardView?.keyboard = qwertyKeyboard
            }
            keyboardView?.isShifted = shifted
        }
        keyboardView?.isShiftLocked = isShiftLocked
        keyboardView?.keyboard?.keys?.forEach { k ->
            if (k.codes.isNotEmpty() && k.codes[0] == -1) {
                k.on = shifted && isShiftLocked
            }
        }
        keyboardView?.invalidate()
    }

    private fun handleShift() {
        val now = System.currentTimeMillis()
        if (isShiftLocked) {
            // Caps Lock is active -> Tap Shift toggles directly to Lowercase
            isShiftLocked = false
            setShiftState(shifted = false, auto = false)
        } else if (isShifted) {
            // Shift is already active (either single-shot or auto-capitalized):
            if (now - lastShiftPressTime < 500) {
                // Double tap within 500ms activates Caps Lock (all caps)
                isShiftLocked = true
                setShiftState(shifted = true, auto = false)
            } else {
                // Tapping again after 500ms toggles off to Lowercase
                isShiftLocked = false
                setShiftState(shifted = false, auto = false)
            }
        } else {
            // Lowercase -> Single tap activates One-shot Uppercase for exactly one letter
            isShiftLocked = false
            setShiftState(shifted = true, auto = false)
        }
        lastShiftPressTime = now
    }

    // =========================================================================
    // Theme & Borders Handling
    // =========================================================================

    private fun applyTheme(theme: KeyboardTheme) {
        currentTheme = theme
        val isPhotoTheme = !theme.photoPath.isNullOrBlank() && File(theme.photoPath ?: "").exists()
        val bordersActive = theme.isBordersActive()
        val density = resources.displayMetrics.density

        try {
            window?.window?.decorView?.setBackgroundColor(if (isPhotoTheme) Color.BLACK else theme.keyboardBgColor)
        } catch (_: Exception) {}

        // 1. Photo Theme handling
        if (isPhotoTheme) {
            val photoFile = File(theme.photoPath!!)
            val currentCachedBmp = cachedWallpaperBitmap
            val fileModified = photoFile.lastModified()
            if (cachedWallpaperPath == theme.photoPath && cachedWallpaperLastModified == fileModified && currentCachedBmp != null) {
                keyboardBgImage?.setImageBitmap(currentCachedBmp)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && theme.photoBlur > 0.5f) {
                    val radius = theme.photoBlur.coerceIn(1f, 100f)
                    keyboardBgImage?.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP))
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    keyboardBgImage?.setRenderEffect(null)
                }
                keyboardBgImage?.visibility = View.VISIBLE
                keyboardBgOverlay?.visibility = View.VISIBLE
                keyboardBgOverlay?.setBackgroundColor(theme.keyboardBgColor)
                keyboardBgOverlay?.alpha = theme.photoDarkness.coerceIn(0f, 0.90f)
                keyboardRoot?.setBackgroundColor(Color.TRANSPARENT)
            } else {
                val targetW = resources.displayMetrics.widthPixels
                val targetH = (280 * density).toInt()
                serviceScope.launch(Dispatchers.IO) {
                    val decoded = ImageUtils.decodeSampledBitmap(photoFile, targetW, targetH)
                    val finalBitmap = if (decoded != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.S && theme.photoBlur > 1f) {
                        ImageUtils.fastSoftwareBlur(decoded, theme.photoBlur.toInt().coerceIn(1, 25))
                    } else decoded

                    withContext(Dispatchers.Main) {
                        if (finalBitmap != null) {
                            cachedWallpaperPath = theme.photoPath
                            cachedWallpaperLastModified = fileModified
                            cachedWallpaperBitmap = finalBitmap
                            keyboardBgImage?.setImageBitmap(finalBitmap)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && theme.photoBlur > 0.5f) {
                                val radius = theme.photoBlur.coerceIn(1f, 100f)
                                keyboardBgImage?.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP))
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                keyboardBgImage?.setRenderEffect(null)
                            }
                            keyboardBgImage?.visibility = View.VISIBLE
                            keyboardBgOverlay?.visibility = View.VISIBLE
                            keyboardBgOverlay?.setBackgroundColor(theme.keyboardBgColor)
                            keyboardBgOverlay?.alpha = theme.photoDarkness.coerceIn(0f, 0.90f)
                            keyboardRoot?.setBackgroundColor(Color.TRANSPARENT)
                            keyboardView?.invalidate()
                            keyboardRoot?.requestLayout()
                        } else {
                            keyboardBgImage?.visibility = View.GONE
                            keyboardBgOverlay?.visibility = View.GONE
                            keyboardRoot?.setBackgroundColor(theme.keyboardBgColor)
                        }
                    }
                }
            }
        } else {
            cachedWallpaperPath = null
            cachedWallpaperBitmap = null
            cachedWallpaperLastModified = 0L
            keyboardBgImage?.visibility = View.GONE
            keyboardBgOverlay?.visibility = View.GONE
            if (theme.hasGradient) {
                val grad = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(theme.gradientStartColor!!, theme.gradientEndColor!!)
                )
                keyboardRoot?.background = grad
            } else {
                keyboardRoot?.setBackgroundColor(theme.keyboardBgColor)
            }
        }

        // 2. Number Row visibility (only show in QWERTY mode, hide in ?123 symbol mode and all overlay panels)
        val isOverlayOpen = emojiContainer?.visibility == View.VISIBLE ||
                numPadContainer?.visibility == View.VISIBLE ||
                clipboardContainer?.visibility == View.VISIBLE ||
                gifContainer?.visibility == View.VISIBLE ||
                moreMenuContainer?.visibility == View.VISIBLE
        val isSymbolsActive = keyboardView?.keyboard != null && keyboardView?.keyboard != qwertyKeyboard
        numberRowContainer?.visibility = if (theme.showNumberRow && !isSymbolsActive && !isEmojiSearchMode && !isOverlayOpen) View.VISIBLE else View.GONE

        // 2b. AI Toolbar styling & Labels visibility
        val isAppleTheme = theme.id.contains("apple", ignoreCase = true)
        val isLight = isColorLight(theme.keyboardBgColor)
        val showLabels = theme.showAiToolbarLabels
        val toolbarHeight = if (showLabels) (48f * density).toInt() else (40f * density).toInt()
        aiToolbarContainer?.layoutParams?.height = toolbarHeight
        aiToolbarContainer?.requestLayout()

        val labelsVisibility = if (showLabels) View.VISIBLE else View.GONE
        val toolbarLabels = listOf(
            textNumpadToolbar, textAiTranslate, textAiPrompt, textAiSparkle, textAiChat,
            textClipboard, textAiReply, textEmoji, textMoreDots, textMicToolbar
        )

        val secondaryBarTextColor = theme.toolbarTextColor ?: when {
            isAppleTheme -> Color.BLACK
            isPhotoTheme -> adjustAlpha(theme.keyTextColor, 0.85f)
            isLight -> Color.parseColor("#5F6368")
            else -> Color.parseColor("#929AA8")
        }

        for (label in toolbarLabels) {
            label?.visibility = labelsVisibility
            label?.setTextColor(secondaryBarTextColor)
            if (isPhotoTheme) {
                val shadow = if (isColorLight(theme.keyTextColor)) Color.argb(180, 0, 0, 0) else Color.argb(140, 255, 255, 255)
                label?.setShadowLayer(2f * density, 0f, 1f * density, shadow)
            } else {
                label?.setShadowLayer(0f, 0f, 0f, 0)
            }
        }

        // Gboard-Style Flat Vector Toolbar Icons Styling
        val gboardIconTint = secondaryBarTextColor

        val allToolbarIconIds = listOf(
            R.id.icon_numpad_toolbar,
            R.id.icon_ai_translate,
            R.id.icon_ai_prompt,
            R.id.icon_ai_sparkle,
            R.id.icon_ai_chat,
            R.id.icon_clipboard,
            R.id.icon_ai_reply,
            R.id.icon_emoji,
            R.id.icon_more_dots,
            R.id.icon_mic_toolbar
        )

        val iconPx = (if (showLabels) 18f else 22f) * density
        for (iconId in allToolbarIconIds) {
            keyboardRoot?.findViewById<ImageView>(iconId)?.apply {
                background = null // Minimalist flat style
                layoutParams?.let { lp ->
                    lp.width = iconPx.toInt()
                    lp.height = iconPx.toInt()
                    layoutParams = lp
                }
                if (iconId == R.id.icon_numpad_toolbar && numPadContainer?.visibility == View.VISIBLE) {
                    setColorFilter(theme.accentColor)
                } else {
                    setColorFilter(gboardIconTint)
                }
            }
        }

        // 3. Key styling for Number Row (Matches active keyShape, heightScale, keyTextColor, and wallpaper opacity)
        val numTextColor = theme.keyTextColor
        val heightScale = theme.keyboardHeightPercent.coerceIn(75, 135) / 100f
        numberRowContainer?.layoutParams?.let { lp ->
            lp.height = (38f * heightScale * density).toInt()
            numberRowContainer?.layoutParams = lp
        }
        val numCornerRadius = when (theme.keyShape) {
            KeyboardTheme.KEY_SHAPE_SQUARE -> 2f * density
            KeyboardTheme.KEY_SHAPE_SUPER_ROUNDED -> 13f * density
            KeyboardTheme.KEY_SHAPE_PILL -> 24f * density
            else -> theme.keyCornerRadius * density
        }

        val numIds = listOf(
            R.id.btn_num_1 to R.id.text_num_1,
            R.id.btn_num_2 to R.id.text_num_2,
            R.id.btn_num_3 to R.id.text_num_3,
            R.id.btn_num_4 to R.id.text_num_4,
            R.id.btn_num_5 to R.id.text_num_5,
            R.id.btn_num_6 to R.id.text_num_6,
            R.id.btn_num_7 to R.id.text_num_7,
            R.id.btn_num_8 to R.id.text_num_8,
            R.id.btn_num_9 to R.id.text_num_9,
            R.id.btn_num_0 to R.id.text_num_0
        )

        for ((btnId, txtId) in numIds) {
            val btn = keyboardRoot?.findViewById<View>(btnId)
            val txt = keyboardRoot?.findViewById<TextView>(txtId)
            val bgDrawable: Drawable = if (isPhotoTheme) {
                val base = theme.keyBgColor
                val effAlpha = if (theme.keyOpacity >= 0.99f) 0.55f else theme.keyOpacity
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = numCornerRadius
                    setColor(Color.argb((effAlpha * 255).toInt().coerceIn(0, 255), Color.red(base), Color.green(base), Color.blue(base)))
                }
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = numCornerRadius
                    setColor(theme.keyBgColor)
                    if (bordersActive) {
                        val stroke = if (isLight) Color.argb(25, 0, 0, 0) else Color.argb(25, 255, 255, 255)
                        setStroke((1f * density).toInt(), stroke)
                    }
                }
            }
            btn?.background = bgDrawable
            txt?.setTextColor(numTextColor)
            txt?.setShadowLayer(0f, 0f, 0f, 0)
            txt?.typeface = Typeface.create("sans-serif", if (isPhotoTheme) Typeface.BOLD else Typeface.NORMAL)
        }

        // 4. Suggestion Bar styling (3 clean suggestions + subtle vertical dividers)
        val suggAccent = theme.accentColor
        suggestionCorrectionPillDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(Color.argb(38, Color.red(suggAccent), Color.green(suggAccent), Color.blue(suggAccent)))
        }

        suggestion1?.background = null
        suggestion1?.setTextColor(secondaryBarTextColor)
        suggestion1?.typeface = Typeface.create("sans-serif", Typeface.NORMAL)

        suggestion2?.background = null
        suggestion2?.setTextColor(theme.keyTextColor)
        suggestion2?.typeface = Typeface.create("sans-serif", Typeface.BOLD)

        suggestion3?.background = null
        suggestion3?.setTextColor(secondaryBarTextColor)
        suggestion3?.typeface = Typeface.create("sans-serif", Typeface.NORMAL)

        val suggDividerColor = if (isLight) Color.parseColor("#E2E8F0") else Color.parseColor("#343943")
        suggestionDivider1?.setBackgroundColor(suggDividerColor)
        suggestionDivider2?.setBackgroundColor(suggDividerColor)

        // Key popup bubble styling
        keyPreviewBubble?.let { bubble ->
            val popupBg = theme.keyPopupColor ?: if (isAppleTheme) Color.WHITE else theme.keyBgColor
            val popupText = if (theme.keyPopupColor != null) {
                if (isColorLight(theme.keyPopupColor)) Color.BLACK else Color.WHITE
            } else {
                if (isAppleTheme) Color.BLACK else theme.keyTextColor
            }
            val bubbleDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10f * density
                setColor(popupBg)
                setStroke((1f * density).toInt(), if (isAppleTheme) Color.parseColor("#B8BCC6") else Color.argb(80, 255, 255, 255))
            }
            bubble.background = bubbleDrawable
            bubble.setTextColor(popupText)
            bubble.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }

        keyboardView?.applyTheme(theme)
        updateLanguageDisplay(showToast = false)
        checkRecentScreenshot()

        // 5. NumPad dynamic theming
        numPadContainer?.let { container ->
            if (isPhotoTheme || theme.hasGradient) {
                container.setBackgroundColor(Color.TRANSPARENT)
            } else {
                container.setBackgroundColor(theme.keyboardBgColor)
            }
            val numPadTextIds = listOf(
                R.id.num_key_plus, R.id.num_key_minus, R.id.num_key_mul, R.id.num_key_div,
                R.id.num_key_1, R.id.num_key_2, R.id.num_key_3, R.id.num_key_percent,
                R.id.num_key_4, R.id.num_key_5, R.id.num_key_6,
                R.id.num_key_7, R.id.num_key_8, R.id.num_key_9,
                R.id.num_key_comma, R.id.num_key_sym, R.id.num_key_0, R.id.num_key_equal, R.id.num_key_dot
            )
            val numColor = if (isAppleTheme) Color.BLACK else if (isLight) Color.parseColor("#1F2937") else Color.WHITE
            for (id in numPadTextIds) {
                container.findViewById<TextView>(id)?.setTextColor(numColor)
            }
            container.findViewById<ImageView>(R.id.num_icon_backspace)?.setColorFilter(numColor)
            container.findViewById<ImageView>(R.id.num_icon_space)?.setColorFilter(numColor)

            val dividerColor = if (isAppleTheme || isLight) Color.argb(45, 0, 0, 0) else Color.argb(35, 255, 255, 255)
            container.findViewById<View>(R.id.num_pad_v_divider_left)?.setBackgroundColor(dividerColor)
            container.findViewById<View>(R.id.num_pad_v_divider_right)?.setBackgroundColor(dividerColor)

            val abcBtn = container.findViewById<TextView>(R.id.num_key_abc)
            abcBtn?.let {
                val pill = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = if (isAppleTheme) 8f * density else 19f * density
                    val pillBg = when {
                        isAppleTheme -> Color.parseColor("#B0B5BF")
                        isPhotoTheme -> Color.argb(80, 255, 255, 255)
                        isLight -> Color.parseColor("#E0E3E8")
                        else -> adjustAlpha(theme.keyBgColor, 0.9f)
                    }
                    setColor(pillBg)
                }
                it.background = pill
                it.setTextColor(if (isAppleTheme || isLight) Color.parseColor("#1F2937") else Color.WHITE)
            }

            val enterBtn = container.findViewById<View>(R.id.num_key_enter)
            enterBtn?.let {
                val pill = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = if (isAppleTheme) 8f * density else 19f * density
                    setColor(theme.accentColor)
                }
                it.background = pill
                val enterTint = if (isColorLight(theme.accentColor)) Color.BLACK else Color.WHITE
                container.findViewById<ImageView>(R.id.num_icon_enter)?.setColorFilter(enterTint)
            }
        }

        // 6. Bottom Dismiss Bar visibility & styling
        val showDismiss = theme.shouldShowDismissButton(this)
        keyboardBottomDismissBar?.visibility = if (showDismiss) View.VISIBLE else View.GONE
        val dismissIconColor = if (isColorLight(theme.keyboardBgColor) && theme.photoPath == null) Color.parseColor("#444444") else Color.parseColor("#CCCCCC")
        iconKeyboardDismiss?.setColorFilter(dismissIconColor)
        iconBottomSwitchKb?.setColorFilter(dismissIconColor)

        // 7. Consistent surface colors across extension panels (Light & Dark themes)
        val panelBg = if (isPhotoTheme) Color.parseColor("#17191F") else theme.keyboardBgColor
        val panelText = if (isPhotoTheme) Color.parseColor("#F2F5FA") else theme.keyTextColor
        val panelSubText = theme.toolbarTextColor ?: if (isLight && !isPhotoTheme) Color.parseColor("#64748B") else Color.parseColor("#929AA8")
        val panelCardBg = if (isPhotoTheme) Color.parseColor("#20242D") else (theme.functionKeyColor ?: theme.keyBgColor)
        clipboardContainer?.setBackgroundColor(panelBg)
        moreMenuContainer?.setBackgroundColor(panelBg)
        translateContainer?.setBackgroundColor(panelBg)
        emojiContainer?.setBackgroundColor(panelBg)
        gifContainer?.setBackgroundColor(panelBg)
        keyboardRoot?.findViewById<TextView>(R.id.text_translate_source)?.setTextColor(panelSubText)
        keyboardRoot?.findViewById<TextView>(R.id.text_translate_result)?.setTextColor(panelText)
        btnTranslateSourceLang?.setTextColor(panelText)
        btnTranslateTargetLang?.setTextColor(theme.accentColor)
        btnTranslateCopy?.let { if (it is TextView) it.setTextColor(panelText) }
        keyboardRoot?.findViewById<View>(R.id.card_translate_result)?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(panelCardBg)
        }
    }

    private fun isColorLight(color: Int): Boolean {
        val darkness = 1 - (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255
        return darkness < 0.5
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)
        return Color.argb(alpha, red, green, blue)
    }

    // =========================================================================
    // Row 2: Number Row Key Listeners
    // =========================================================================

    private fun setupNumberRow(view: View) {
        val numberMap = listOf(
            Triple(R.id.btn_num_1, "1", "!"),
            Triple(R.id.btn_num_2, "2", "@"),
            Triple(R.id.btn_num_3, "3", "#"),
            Triple(R.id.btn_num_4, "4", "$"),
            Triple(R.id.btn_num_5, "5", "%"),
            Triple(R.id.btn_num_6, "6", "^"),
            Triple(R.id.btn_num_7, "7", "&"),
            Triple(R.id.btn_num_8, "8", "*"),
            Triple(R.id.btn_num_9, "9", "("),
            Triple(R.id.btn_num_0, "0", ")")
        )

        for ((btnId, num, sym) in numberMap) {
            val btn = view.findViewById<View>(btnId) ?: continue
            btn.setOnClickListener {
                playKeyFeedback()
                currentInputConnection?.commitText(num, 1)
                updateSuggestions()
            }
            btn.setOnLongClickListener {
                playKeyFeedback()
                currentInputConnection?.commitText(sym, 1)
                updateSuggestions()
                true
            }
        }
    }

    // =========================================================================
    // Row 1: Suggestion Bar & Language Toggles
    // =========================================================================

    private fun getDefaultSuggestions(): List<String> {
        return when (AutoCorrectManager.getActiveLanguage(this)) {
            AutoCorrectManager.LANG_TA -> listOf("நான்", "ஆமாம்", "இல்லை")
            AutoCorrectManager.LANG_TANG -> listOf("naan", "seri", "apdiya")
            else -> listOf("I", "the", "you")
        }
    }

    private fun resetDefaultSuggestions() {
        val defaults = getDefaultSuggestions()
        val views = listOf(suggestion1, suggestion2, suggestion3)
        suggestion4?.visibility = View.GONE
        suggestion5?.visibility = View.GONE
        for (i in views.indices) {
            val v = views[i]
            v?.text = defaults.getOrElse(i) { "" }
            v?.visibility = View.VISIBLE
            if (i == 1) {
                v?.setTypeface(null, android.graphics.Typeface.BOLD)
                v?.setTextColor(currentTheme.keyTextColor)
            } else {
                v?.setTypeface(null, android.graphics.Typeface.NORMAL)
                v?.setTextColor(currentTheme.toolbarTextColor ?: Color.parseColor("#929AA8"))
            }
        }
        suggestionDivider1?.visibility = View.VISIBLE
        suggestionDivider2?.visibility = View.VISIBLE
    }

    private fun setupSuggestionBar() {
        val views = listOf(suggestion1, suggestion2, suggestion3)
        suggestion4?.visibility = View.GONE
        suggestion5?.visibility = View.GONE
        for (v in views) {
            v?.setOnClickListener {
                val text = v.text?.toString() ?: ""
                if (text.isNotEmpty()) {
                    playKeyFeedback()
                    handleSuggestionCommit(text)
                }
            }
        }

        resetDefaultSuggestions()
    }

    private fun handleSuggestionCommit(chosenText: String) {
        val ic = currentInputConnection ?: return
        val word = getCurrentWordFromInput()
        val activeLang = AutoCorrectManager.getActiveLanguage(this)
        val before = ic.getTextBeforeCursor(120, 0)?.toString() ?: ""

        if (chosenText.startsWith("👤 ")) {
            val cleanName = chosenText.removePrefix("👤 ")
            if (word.isNotEmpty()) {
                ic.deleteSurroundingText(word.length, 0)
            }
            ic.commitText(cleanName, 1)
            updateSuggestions()
            return
        } else if (chosenText.startsWith("📞 ")) {
            val cleanPhone = chosenText.removePrefix("📞 ")
            if (word.isNotEmpty()) {
                ic.deleteSurroundingText(word.length, 0)
            }
            ic.commitText(cleanPhone, 1)
            updateSuggestions()
            return
        }

        // Case 0: Undo Autocorrect via tapping original candidate in suggestion bar
        val undoOrig = lastAutocorrectOriginal
        val undoRepl = lastAutocorrectReplacement
        val undoTrailing = lastAutocorrectTrailing
        if (undoOrig != null && undoRepl != null && chosenText.equals(undoOrig, ignoreCase = true)) {
            val replWithTrailing = "$undoRepl$undoTrailing"
            if (before.endsWith(replWithTrailing, ignoreCase = true)) {
                ic.deleteSurroundingText(replWithTrailing.length, 0)
                ic.commitText(undoOrig, 1)
                lastAutocorrectOriginal = null
                lastAutocorrectReplacement = null
                lastAutocorrectTrailing = " "
                undoneAutocorrectWord = undoOrig.lowercase()
                justCommittedSuggestionWithSpace = false
                updateSuggestions()
                return
            } else if (before.endsWith(undoRepl, ignoreCase = true)) {
                ic.deleteSurroundingText(undoRepl.length, 0)
                ic.commitText(undoOrig, 1)
                lastAutocorrectOriginal = null
                lastAutocorrectReplacement = null
                lastAutocorrectTrailing = " "
                undoneAutocorrectWord = undoOrig.lowercase()
                justCommittedSuggestionWithSpace = false
                updateSuggestions()
                return
            }
        }

        // Case 1: Check if chosenText is a Grammar Fix
        val fix = activeGrammarFix
        if (fix != null && (chosenText.equals(fix.correctedText, ignoreCase = true) || chosenText.equals(fix.fullCorrectedSentence, ignoreCase = true))) {
            val currentSent = activeTypingContext?.currentSentence ?: ""
            if (currentSent.isNotBlank() && before.endsWith(currentSent)) {
                ic.deleteSurroundingText(currentSent.length, 0)
                val replacement = if (before.endsWith(" ") && !fix.fullCorrectedSentence.endsWith(" ")) {
                    fix.fullCorrectedSentence + " "
                } else {
                    fix.fullCorrectedSentence
                }
                ic.commitText(replacement, 1)
                activeGrammarFix = null
                updateSuggestions()
                return
            }
        }

        // Case 2: Check if chosenText is a full-phrase / sentence completion
        val isSentenceCompletion = chosenText.contains(" ") || chosenText.endsWith(".") || chosenText.endsWith("?") || chosenText.endsWith("!")
        if (isSentenceCompletion && word.isEmpty()) {
            val completionText = if (!before.endsWith(" ") && !chosenText.startsWith(" ")) {
                " $chosenText"
            } else {
                chosenText
            }
            ic.commitText(completionText, 1)
            updateSuggestions()
            return
        }

        // Case 3: Standard word or personal prefix replacement
        if (word.isNotEmpty()) {
            ic.deleteSurroundingText(word.length, 0)
        }
        ic.commitText(chosenText + " ", 1)
        justCommittedSuggestionWithSpace = true

        // Track for Undo Autocorrect if user committed a correction
        if (word.isNotEmpty() && !word.equals(chosenText, ignoreCase = false)) {
            lastAutocorrectOriginal = word
            lastAutocorrectReplacement = chosenText
            lastAutocorrectTrailing = " "
        } else {
            lastAutocorrectOriginal = null
            lastAutocorrectReplacement = null
        }

        com.cleverkeyboard.app.intelligence.CleverIntelligenceEngine.getInstance(this).onWordCommitted(chosenText, activeLang, currentInputEditorInfo)
        AutoCorrectManager.recordWordSelection(this, chosenText, currentInputEditorInfo)
        updateSuggestions()

        if (shouldAutoCapitalize(currentInputEditorInfo)) {
            setShiftState(shifted = false, auto = false)
        }
    }

    private fun updateSuggestions(skipIfSameContext: Boolean = false) {
        if (screenshotChipContainer?.visibility == View.VISIBLE) {
            return
        }

        if (isEmojiSearchMode ||
            emojiContainer?.visibility == View.VISIBLE ||
            numPadContainer?.visibility == View.VISIBLE ||
            clipboardContainer?.visibility == View.VISIBLE ||
            gifContainer?.visibility == View.VISIBLE ||
            moreMenuContainer?.visibility == View.VISIBLE) {
            suggestionScrollView?.visibility = View.GONE
            suggestionBarContainer?.visibility = View.GONE
            return
        }

        val info = currentInputEditorInfo
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isSuggestionsAllowed(info)) {
            suggestionScrollView?.visibility = View.GONE
            suggestionBarContainer?.visibility = View.GONE
            return
        }

        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(120, 0)?.toString() ?: ""
        val activeLang = AutoCorrectManager.getActiveLanguage(this)
        val contextKey = "$activeLang|$before"

        // Deduplicate onUpdateSelection right after onKey when text hasn't changed
        if (skipIfSameContext && contextKey == lastSuggestionContextKey) {
            return
        }
        lastSuggestionContextKey = contextKey

        // 0. Check for Name or Phone autofill fields ONLY when the field is empty
        if (before.isBlank()) {
            if (com.cleverkeyboard.app.autofill.UserAutofillManager.isNameField(info)) {
                val names = com.cleverkeyboard.app.autofill.UserAutofillManager.getUserNames(this)
                val views = listOf(suggestion1, suggestion2, suggestion3, suggestion4, suggestion5)
                for (i in views.indices) {
                    val v = views[i]
                    val name = names.getOrNull(i)
                    if (name != null) {
                        v?.text = "👤 $name"
                        v?.visibility = View.VISIBLE
                        v?.setTypeface(null, android.graphics.Typeface.BOLD)
                        v?.setTextColor(currentTheme.accentColor)
                    } else {
                        v?.visibility = View.GONE
                    }
                }
                return
            } else if (com.cleverkeyboard.app.autofill.UserAutofillManager.isPhoneOrNumberField(info)) {
                val phones = com.cleverkeyboard.app.autofill.UserAutofillManager.getUserPhoneNumbers(this)
                val views = listOf(suggestion1, suggestion2, suggestion3, suggestion4, suggestion5)
                for (i in views.indices) {
                    val v = views[i]
                    val phone = phones.getOrNull(i)
                    if (phone != null) {
                        v?.text = "📞 $phone"
                        v?.visibility = View.VISIBLE
                        v?.setTypeface(null, android.graphics.Typeface.BOLD)
                        v?.setTextColor(currentTheme.accentColor)
                    } else {
                        v?.visibility = View.GONE
                    }
                }
                return
            }
        }

        val currWordMatch = Regex("[\\p{L}\\p{M}\\p{N}';]+$").find(before)
        val currWord = currWordMatch?.value?.trim() ?: ""
        val gen = ++suggestionGeneration
        val orig = lastAutocorrectOriginal
        val repl = lastAutocorrectReplacement
        val replTrailing = lastAutocorrectTrailing
        val undoneWord = undoneAutocorrectWord

        suggestionJob?.cancel()
        suggestionJob = serviceScope.launch(Dispatchers.Default) {
            val intelligence = com.cleverkeyboard.app.intelligence.CleverIntelligenceEngine.getInstance(this@MyKeyboardService)
            val typingContext = intelligence.analyzeContext(before, activeLang)
            val grammarFix = intelligence.checkLocalGrammar(typingContext.currentSentence)

            val intelligentSuggestions = intelligence.getSuggestions(typingContext, maxSuggestions = 3)
            val rawSuggestions = if (intelligentSuggestions.isNotEmpty()) {
                intelligentSuggestions
            } else {
                AutoCorrectManager.getRankedWordCandidates(this@MyKeyboardService, currWord, 3)
            }

            val isUndoShowingForWordBoundary = currWord.isEmpty() &&
                orig != null &&
                repl != null &&
                before.endsWith("$repl$replTrailing", ignoreCase = true)

            val isUndoneCurrentWord = undoneWord != null && currWord.equals(undoneWord, ignoreCase = true)

            val suggestions = mutableListOf<SuggestionItem>()
            for (item in rawSuggestions) {
                if (suggestions.size >= 3) break
                if (suggestions.none { it.text.equals(item.text, ignoreCase = true) }) {
                    val effectiveCorrection = if (isUndoneCurrentWord) false else item.isCorrection
                    suggestions.add(item.copy(isCorrection = effectiveCorrection))
                }
            }

            val finalThree = mutableListOf<SuggestionItem>()
            if (isUndoShowingForWordBoundary && orig != null) {
                // Gboard pattern: show original typed word on Left for 1-tap revert, keep predictions in Center & Right
                finalThree.add(SuggestionItem(text = orig, isCorrection = false, isPrimary = false))
                val preds = suggestions.filter { !it.text.equals(orig, ignoreCase = true) }
                if (preds.isNotEmpty()) {
                    finalThree.add(preds[0].copy(isPrimary = true, isCorrection = false))
                }
                if (preds.size >= 2) {
                    finalThree.add(preds[1].copy(isPrimary = false, isCorrection = false))
                }
            } else if (currWord.isNotEmpty() && suggestions.isNotEmpty()) {
                val primary = if (isUndoneCurrentWord) {
                    SuggestionItem(text = currWord, isCorrection = false, isPrimary = true)
                } else {
                    suggestions.firstOrNull { it.isPrimary } ?: suggestions.first()
                }
                val remaining = suggestions.filter { !it.text.equals(primary.text, ignoreCase = true) }

                if (!currWord.equals(primary.text, ignoreCase = true)) {
                    finalThree.add(SuggestionItem(text = currWord, isCorrection = false, isPrimary = false))
                } else if (remaining.isNotEmpty()) {
                    finalThree.add(remaining[0])
                }

                finalThree.add(primary)

                val rightCandidate = remaining.firstOrNull {
                    !it.text.equals(currWord, ignoreCase = true) && !it.text.equals(finalThree.firstOrNull()?.text ?: "", ignoreCase = true)
                }
                if (rightCandidate != null) {
                    finalThree.add(rightCandidate)
                }
            } else if (suggestions.size >= 2) {
                finalThree.add(suggestions[1])
                finalThree.add(suggestions[0].copy(isPrimary = true))
                if (suggestions.size >= 3) {
                    finalThree.add(suggestions[2])
                }
            } else {
                finalThree.addAll(suggestions)
            }

            withContext(Dispatchers.Main) {
                if (gen != suggestionGeneration) return@withContext
                activeTypingContext = typingContext
                activeGrammarFix = grammarFix

                suggestion4?.visibility = View.GONE
                suggestion5?.visibility = View.GONE

                val views = listOf(suggestion1, suggestion2, suggestion3)
                for (i in views.indices) {
                    val item = finalThree.getOrNull(i)
                    val v = views[i]
                    if (item != null) {
                        if (v?.text?.toString() != item.text) {
                            v?.text = item.text
                        }
                        v?.visibility = View.VISIBLE
                        val isCenter = (i == 1 && finalThree.size >= 2) || (i == 0 && finalThree.size == 1) || item.isPrimary
                        if (isCenter) {
                            v?.setTypeface(null, android.graphics.Typeface.BOLD)
                            if (item.isCorrection && currWord.isNotEmpty()) {
                                v?.background = suggestionCorrectionPillDrawable
                                v?.setTextColor(currentTheme.accentColor)
                            } else {
                                v?.background = null
                                v?.setTextColor(if (item.isCorrection) currentTheme.accentColor else currentTheme.keyTextColor)
                            }
                        } else {
                            v?.background = null
                            v?.setTypeface(null, android.graphics.Typeface.NORMAL)
                            val sideColor = currentTheme.toolbarTextColor ?: if (!currentTheme.photoPath.isNullOrBlank() || isColorLight(currentTheme.keyboardBgColor)) {
                                adjustAlpha(currentTheme.keyTextColor, 0.78f)
                            } else {
                                Color.parseColor("#929AA8")
                            }
                            v?.setTextColor(sideColor)
                        }
                    } else {
                        v?.background = null
                        v?.visibility = View.GONE
                    }
                }

                val showDiv1 = suggestion1?.visibility == View.VISIBLE && suggestion2?.visibility == View.VISIBLE && !suggestion1?.text.isNullOrBlank() && !suggestion2?.text.isNullOrBlank()
                val showDiv2 = suggestion2?.visibility == View.VISIBLE && suggestion3?.visibility == View.VISIBLE && !suggestion2?.text.isNullOrBlank() && !suggestion3?.text.isNullOrBlank()
                suggestionDivider1?.visibility = if (showDiv1) View.VISIBLE else View.GONE
                suggestionDivider2?.visibility = if (showDiv2) View.VISIBLE else View.GONE
            }
        }
    }

    private fun getCurrentWordFromInput(): String {
        val before = currentInputConnection?.getTextBeforeCursor(50, 0)?.toString() ?: ""
        val match = Regex("[\\p{L}\\p{M}\\p{N}';]+$").find(before)
        return match?.value ?: ""
    }

    private fun updateLanguageDisplay(showToast: Boolean = false) {
        val lang = AutoCorrectManager.getActiveLanguage(this)
        val spaceText = when (lang) {
            AutoCorrectManager.LANG_EN -> "English"
            AutoCorrectManager.LANG_TA -> "தமிழ்"
            AutoCorrectManager.LANG_TANG -> "Tanglish"
            else -> "English"
        }
        val toastText = when (lang) {
            AutoCorrectManager.LANG_EN -> "English"
            AutoCorrectManager.LANG_TA -> "தமிழ்"
            AutoCorrectManager.LANG_TANG -> "Tanglish"
            else -> "English"
        }
        keyboardView?.spaceLabel = spaceText
        val targetKeyboard = if (lang == AutoCorrectManager.LANG_TA) {
            if (isShifted) tamilShiftKeyboard else tamilKeyboard
        } else {
            qwertyKeyboard
        }
        if (keyboardView?.keyboard !== targetKeyboard) {
            keyboardView?.keyboard = targetKeyboard
        }
        updateEnterKeyAction(currentInputEditorInfo)
        resetDefaultSuggestions()
        updateSuggestions()
        keyboardView?.invalidate()
        if (showToast) {
            Toast.makeText(this, toastText, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showLanguageSelectorPanel() {
        val current = AutoCorrectManager.getActiveLanguage(this)
        val options = listOf(
            (if (current == AutoCorrectManager.LANG_EN) "✓ English" else "English") to AutoCorrectManager.LANG_EN,
            (if (current == AutoCorrectManager.LANG_TANG) "✓ Tanglish" else "Tanglish") to AutoCorrectManager.LANG_TANG,
            (if (current == AutoCorrectManager.LANG_TA) "✓ தமிழ்" else "தமிழ்") to AutoCorrectManager.LANG_TA,
            "More Keyboards..." to "SYSTEM_IME"
        )
        displaySubOptions("Language:", options) { chosen ->
            playKeyFeedback()
            if (chosen == "SYSTEM_IME") {
                showKeyboardPicker()
            } else {
                AutoCorrectManager.setActiveLanguage(this, chosen)
                setShiftState(shifted = false, auto = false)
                updateLanguageDisplay(showToast = true)
            }
        }
    }

    // =========================================================================
    // Row 0: AI Toolbar Actions
    // =========================================================================

    private fun setupAiButtons() {
        btnAiTranslate?.setOnClickListener {
            playKeyFeedback()
            showTranslatePanel()
        }

        btnAiPrompt?.setOnClickListener {
            playKeyFeedback()
            generatePromptFromInput()
        }

        btnAiSparkle?.setOnClickListener {
            showToneSelector("WRITE")
        }

        btnAiChat?.setOnClickListener {
            hideSubPanel()
            val text = getTargetText() ?: return@setOnClickListener
            runFixGrammarAction(text)
        }

        btnClipboard?.setOnClickListener {
            showClipboard()
        }

        btnAiReply?.setOnClickListener {
            showToneSelector("REPLY")
        }

        btnEmoji?.setOnClickListener {
            showEmojiKeyboard()
        }

        btnMoreDots?.setOnClickListener {
            showMoreMenu()
        }

        btnMicToolbar?.setOnClickListener {
            startVoiceTyping()
        }
        btnMicToolbar?.setOnLongClickListener {
            playKeyFeedback()
            showVoiceModePicker()
            true
        }

        btnCloseSubPanel?.setOnClickListener {
            hideSubPanel()
        }

        setupAiButtonTooltips()
    }

    private fun setupAiButtonTooltips() {
        val tooltips = listOf(
            btnAiTranslate to "Translate text between English, Tamil, Tanglish & more",
            btnAiPrompt to "Convert raw ideas into structured 6-section AI prompts",
            btnAiSparkle to "AI Write & Rewrite with 13+ tone presets",
            btnAiChat to "Fix grammar and spelling instantly",
            btnClipboard to "Clipboard history, pinned clips & recent screenshots",
            btnAiReply to "Generate smart contextual replies",
            btnEmoji to "Open Emoji picker",
            btnMoreDots to "Extensions: Fix Grammar, AI Continue, Dictionary, Cursor & Themes",
            btnMicToolbar to "Voice typing (long press to switch language)"
        )

        for ((btn, tooltip) in tooltips) {
            btn?.setOnLongClickListener {
                playKeyFeedback()
                showStatusBanner("ℹ️ $tooltip", 3500L)
                Toast.makeText(this@MyKeyboardService, tooltip, Toast.LENGTH_SHORT).show()
                true
            }
        }
    }

    private val hideLoadingRunnable = Runnable {
        aiLoadingContainer?.visibility = View.GONE
    }

    private fun showStatusBanner(text: String, autoHideMs: Long = 2000L) {
        mainHandler.post {
            aiLoadingContainer?.visibility = View.VISIBLE
            aiLoadingText?.text = text
            mainHandler.removeCallbacks(hideLoadingRunnable)
            if (autoHideMs > 0) {
                mainHandler.postDelayed(hideLoadingRunnable, autoHideMs)
            }
        }
    }

    private fun getTargetText(): String? {
        val ic = currentInputConnection
        if (ic == null) {
            showStatusBanner("⚠️ Input connection lost", 2000L)
            return null
        }

        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrBlank()) {
            return selected.trim()
        }

        val before = ic.getTextBeforeCursor(1000, 0)?.toString()?.trim()
        if (!before.isNullOrBlank()) {
            val lastLine = before.lines().lastOrNull { it.isNotBlank() }?.trim()
            if (!lastLine.isNullOrBlank()) {
                return lastLine
            }
            return before
        }

        try {
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            val fullText = extracted?.text?.toString()?.trim()
            if (!fullText.isNullOrBlank()) {
                val lastLine = fullText.lines().lastOrNull { it.isNotBlank() }?.trim()
                return lastLine ?: fullText
            }
        } catch (_: Exception) {}

        Toast.makeText(this, getString(R.string.select_text_prompt), Toast.LENGTH_SHORT).show()
        showStatusBanner("⚠️ Please select or type text first", 2500L)
        return null
    }

    private fun replaceTargetTextInConnection(
        ic: android.view.inputmethod.InputConnection,
        rawTarget: String,
        trimmedTarget: String,
        replacementText: String
    ) {
        ic.beginBatchEdit()
        try {
            ic.finishComposingText()
            val sel = ic.getSelectedText(0)?.toString()
            if (!sel.isNullOrEmpty()) {
                ic.commitText(replacementText, 1)
                return
            }

            val before = ic.getTextBeforeCursor(2000, 0)?.toString() ?: ""
            val after = ic.getTextAfterCursor(2000, 0)?.toString() ?: ""

            when {
                rawTarget.isNotEmpty() && before.endsWith(rawTarget) -> {
                    ic.deleteSurroundingText(rawTarget.length, 0)
                }
                trimmedTarget.isNotEmpty() && before.trimEnd().endsWith(trimmedTarget) -> {
                    val idx = before.lastIndexOf(trimmedTarget)
                    if (idx >= 0) {
                        ic.deleteSurroundingText(before.length - idx, 0)
                    }
                }
                trimmedTarget.isNotEmpty() -> {
                    // Handle cursor placed at index 0 (before text) or in the middle of the target text
                    val combined = before + after
                    val idx = combined.lastIndexOf(trimmedTarget)
                    if (idx >= 0) {
                        val deleteBefore = (before.length - idx).coerceAtLeast(0)
                        val deleteAfter = (idx + trimmedTarget.length - before.length).coerceAtLeast(0)
                        if (deleteBefore > 0 || deleteAfter > 0) {
                            ic.deleteSurroundingText(deleteBefore, deleteAfter)
                        }
                    }
                }
            }
            ic.commitText(replacementText, 1)
        } finally {
            ic.endBatchEdit()
        }
    }

    private fun executeAiTask(
        inputText: String,
        apiKey: String,
        task: suspend (input: String, key: String) -> Result<String>
    ) {
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isAiAllowed(currentInputEditorInfo)) {
            showStatusBanner("🔒 AI is disabled in password/sensitive fields", 2000L)
            return
        }
        showStatusBanner("✨ Generating with Gemini...", 0L)

        serviceScope.launch(Dispatchers.IO) {
            try {
                // Instant local grammar engine check as immediate rule-based fallback
                val localFix = com.cleverkeyboard.app.intelligence.GrammarCorrectionEngine.findGrammarIssue(inputText)

                val callResult = task(inputText, apiKey)
                val cloudResult = callResult.getOrNull()?.trim() ?: ""
                val result = if (cloudResult.isNotBlank()) cloudResult else (localFix?.correctedText ?: "")

                withContext(Dispatchers.Main) {
                    mainHandler.removeCallbacks(hideLoadingRunnable)
                    aiLoadingContainer?.visibility = View.GONE

                    if (result.isNotBlank()) {
                        val ic = currentInputConnection
                        if (ic != null) {
                            replaceTargetTextInConnection(ic, inputText, inputText.trim(), result)
                            Toast.makeText(this@MyKeyboardService, "Updated with AI ✓", Toast.LENGTH_SHORT).show()
                            showStatusBanner("✓ Text updated", 2000L)
                        }
                    } else {
                        val err = callResult.exceptionOrNull()?.message ?: "AI could not process text"
                        Toast.makeText(this@MyKeyboardService, err, Toast.LENGTH_SHORT).show()
                        showStatusBanner("⚠️ $err", 3000L)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "AI Task failed", e)
                withContext(Dispatchers.Main) {
                    mainHandler.removeCallbacks(hideLoadingRunnable)
                    aiLoadingContainer?.visibility = View.GONE
                    Toast.makeText(this@MyKeyboardService, "AI error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Deterministic Executable Prompt Generator
    // Converts raw user thoughts/ideas into concise, deterministic Phase 1 MVP
    // prompts with locked single-stack, zero-dependency procedural assets, and
    // actionable execution rules.
    // -------------------------------------------------------------------------

    private fun generatePromptFromInput() {
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isAiAllowed(currentInputEditorInfo)) {
            showStatusBanner("🔒 AI is disabled in password/sensitive fields", 2000L)
            return
        }
        hideSubPanel()
        val ic = currentInputConnection
        var rawText = ic?.getSelectedText(0)?.toString()?.trim()
        if (rawText.isNullOrBlank()) {
            val before = ic?.getTextBeforeCursor(300, 0)?.toString()?.trim()
            if (!before.isNullOrBlank()) {
                val lastLine = before.lines().lastOrNull { it.isNotBlank() }?.trim()
                rawText = lastLine ?: before
            }
        }

        if (rawText.isNullOrBlank()) {
            Toast.makeText(this, "💡 Type an idea first (e.g. 'build a restaurant website')", Toast.LENGTH_SHORT).show()
            showPromptIdeasSubpanel()
            return
        }

        val apiKey = ApiKeyManager.getApiKey(this) ?: ""
        showStatusBanner("💡 Engineering executable prompt...", 0L)

        serviceScope.launch(Dispatchers.IO) {
            try {
                val callResult = aiService.generatePrompt(rawText, apiKey)
                val structuredPrompt = callResult.getOrNull()?.let {
                    com.cleverkeyboard.app.intelligence.PromptEngineeringEngine.stripBoundaryMarkers(it)
                }?.trim() ?: ""

                withContext(Dispatchers.Main) {
                    mainHandler.removeCallbacks(hideLoadingRunnable)
                    aiLoadingContainer?.visibility = View.GONE

                    if (structuredPrompt.isNotBlank()) {
                        currentAiToneResult = structuredPrompt
                        val conn = currentInputConnection
                        if (conn != null) {
                            conn.beginBatchEdit()
                            try {
                                conn.finishComposingText()
                                val sel = conn.getSelectedText(0)?.toString()
                                if (!sel.isNullOrEmpty()) {
                                    conn.commitText(structuredPrompt, 1)
                                } else {
                                    val actualBefore = conn.getTextBeforeCursor(rawText.length, 0)?.toString()
                                    if (actualBefore == rawText) {
                                        conn.deleteSurroundingText(rawText.length, 0)
                                    }
                                    conn.commitText(structuredPrompt, 1)
                                }
                            } finally {
                                conn.endBatchEdit()
                            }
                        }

                        // Also copy to clipboard for convenience
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("AI Prompt", structuredPrompt))
                        ClipboardHistoryManager.addItem(this@MyKeyboardService, structuredPrompt)

                        // Show preview in aiResultPanel
                        aiResultText?.text = structuredPrompt
                        aiResultPanel?.visibility = View.VISIBLE
                        showStatusBanner("✓ Executable Prompt pasted & copied!", 2500L)
                    } else {
                        val err = callResult.exceptionOrNull()?.message ?: "Could not engineer prompt"
                        Toast.makeText(this@MyKeyboardService, err, Toast.LENGTH_SHORT).show()
                        showStatusBanner("⚠️ $err", 3000L)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Prompt Gen failed", e)
                withContext(Dispatchers.Main) {
                    mainHandler.removeCallbacks(hideLoadingRunnable)
                    aiLoadingContainer?.visibility = View.GONE
                    Toast.makeText(this@MyKeyboardService, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showPromptIdeasSubpanel() {
        subOptionsContainer?.removeAllViews()
        subOptionsModeLabel?.text = "💡 Prompt"
        subOptionsModeLabel?.setTextColor(currentTheme.accentColor)
        subOptionsModeLabel?.visibility = View.VISIBLE
        val density = resources.displayMetrics.density
        val ideas = listOf(
            "Build website for restaurant",
            "Python crypto price tracker",
            "Request salary hike email",
            "Workout plan for muscle gain"
        )
        for (idea in ideas) {
            val btn = TextView(this).apply {
                text = "💡 $idea"
                textSize = 12f
                setTextColor(Color.WHITE)
                background = ContextCompat.getDrawable(this@MyKeyboardService, R.drawable.key_pill_background)
                setPadding((12 * density).toInt(), (6 * density).toInt(), (12 * density).toInt(), (6 * density).toInt())
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (6 * density).toInt()
                }
                layoutParams = lp
                setOnClickListener {
                    playKeyFeedback()
                    currentInputConnection?.commitText(idea, 1)
                    hideSubPanel()
                    generatePromptFromInput()
                }
            }
            subOptionsContainer?.addView(btn)
        }
        subOptionsPanel?.visibility = View.VISIBLE
    }

    private fun showToneOptions() {
        showToneSelector("WRITE")
    }

    private fun captureTargetInputSlice(): Pair<String, String>? {
        val ic = currentInputConnection ?: return null
        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrBlank()) {
            return selected.trim() to selected
        }
        val before = ic.getTextBeforeCursor(1000, 0)?.toString()
        if (!before.isNullOrBlank()) {
            val lastNewline = before.lastIndexOf('\n')
            val rawTail = if (lastNewline >= 0) before.substring(lastNewline + 1) else before
            val trimmed = rawTail.trim()
            if (trimmed.isNotEmpty()) {
                return trimmed to rawTail
            }
            val fallbackLine = before.lines().lastOrNull { it.isNotBlank() }?.trim()
            if (!fallbackLine.isNullOrBlank()) {
                return fallbackLine to fallbackLine
            }
        }
        val fallback = getTargetText() ?: return null
        return fallback to fallback
    }

    private fun showToneSelector(mode: String) {
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isAiAllowed(currentInputEditorInfo)) {
            showStatusBanner("🔒 AI is disabled in password/sensitive fields", 2000L)
            return
        }
        if (moreMenuContainer?.visibility == View.VISIBLE) {
            showQwertyKeyboard()
        }
        val captured = captureTargetInputSlice()
        var text = captured?.first
        var rawTarget = captured?.second ?: ""
        if (mode == "WRITE") {
            if (text.isNullOrBlank()) {
                showStatusBanner("✍️ Type text first to rewrite its tone", 2800L)
                return
            }
        } else {
            if (text.isNullOrBlank()) {
                val clipItem = ClipboardHistoryManager.getItems(this).firstOrNull()?.text
                if (!clipItem.isNullOrBlank()) {
                    text = clipItem.trim()
                    rawTarget = ""
                    showStatusBanner("📋 Replying to copied message", 1800L)
                }
            }
            if (text.isNullOrBlank()) {
                showStatusBanner("💬 Type or copy a message to reply to", 2800L)
                return
            }
        }
        val apiKey = checkOrPromptApiKey("Add Gemini API Key to use AI ${if (mode == "REPLY") "Reply" else "Write"}")
        if (apiKey == null) {
            if (mode == "REPLY") {
                showOfflineQuickRepliesInline(text)
            }
            return
        }

        currentAiToneMode = mode
        currentAiToneInputText = text
        currentAiToneRawTarget = rawTarget
        currentAiToneResult = ""

        val tones = if (mode == "REPLY") {
            listOf(
                "Agree",
                "Disagree",
                "Thank",
                "Follow-up",
                "Casual",
                "Professional",
                "Formal",
                "Friendly",
                "Confident",
                "Polite",
                "Short & Concise",
                "Persuasive",
                "Flirty",
                "Funny",
                "Cute",
                "Cool"
            )
        } else {
            listOf(
                "Casual",
                "Professional",
                "Formal",
                "Friendly",
                "Confident",
                "Polite",
                "Short & Concise",
                "Persuasive",
                "Empathetic",
                "Sarcastic",
                "Humorous",
                "Motivational",
                "Assertive"
            )
        }
        val prefs = getSharedPreferences("clever_keyboard_prefs", Context.MODE_PRIVATE)
        val tonePrefKey = if (mode == "REPLY") "saved_ai_reply_tone" else "saved_ai_write_tone"
        var selectedTone = prefs.getString(tonePrefKey, "Casual") ?: "Casual"
        if (!tones.any { it.equals(selectedTone, ignoreCase = true) }) {
            selectedTone = "Casual"
        }

        btnAiSend?.text = if (mode == "REPLY") "Insert ✓" else "Apply ✓"
        renderTonePills(tones, selectedTone, apiKey)
        subOptionsPanel?.visibility = View.VISIBLE
        aiResultPanel?.visibility = View.VISIBLE

        executeToneAiTask(currentAiToneInputText, selectedTone, currentAiToneMode, apiKey)
    }

    private fun renderTonePills(tones: List<String>, selectedTone: String, apiKey: String) {
        val container = subOptionsContainer ?: return
        container.removeAllViews()
        val density = resources.displayMetrics.density

        subOptionsModeLabel?.text = if (currentAiToneMode == "REPLY") "💬 AI Reply" else "✨ AI Write"
        subOptionsModeLabel?.setTextColor(currentTheme.accentColor)
        subOptionsModeLabel?.visibility = View.VISIBLE

        if (currentAiToneMode == "REPLY") {
            // Quick 3 Replies Pill
            val quickPill = Button(this).apply {
                text = "⚡ Quick 3"
                textSize = 11f
                isAllCaps = false
                setTextColor(Color.WHITE)
                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14f * density
                    setColor(Color.parseColor("#6200EA"))
                }
                background = bg
                setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
                minHeight = 0
                minimumHeight = 0
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (28 * density).toInt()
                ).apply {
                    marginEnd = (6 * density).toInt()
                }
                layoutParams = params
                setOnClickListener {
                    playKeyFeedback()
                    hideSubPanel()
                    processSmartReply()
                }
            }
            container.addView(quickPill)
        }

        var selectedPillView: View? = null
        val tonePrefKey = if (currentAiToneMode == "REPLY") "saved_ai_reply_tone" else "saved_ai_write_tone"

        for (tone in tones) {
            val isSelected = tone.equals(selectedTone, ignoreCase = true)
            val pill = Button(this).apply {
                text = tone
                textSize = 11f
                isAllCaps = false
                setTextColor(Color.WHITE)
                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14f * density
                    if (isSelected) {
                        val pillColor = when (tone.lowercase()) {
                            "casual" -> Color.parseColor("#26A69A") // Teal
                            "professional" -> Color.parseColor("#1E88E5") // Sapphire Blue
                            "formal" -> Color.parseColor("#3949AB") // Indigo/Navy
                            "friendly" -> Color.parseColor("#FFA000") // Amber
                            "confident" -> Color.parseColor("#7B1FA2") // Deep Purple
                            "polite" -> Color.parseColor("#00897B") // Sea Green
                            "short & concise", "concise" -> Color.parseColor("#546E7A") // Slate Grey
                            "flirty" -> Color.parseColor("#E91E63") // Pink
                            "funny" -> Color.parseColor("#FB8C00") // Amber
                            "cute" -> Color.parseColor("#F06292") // Soft Rose
                            "cool" -> Color.parseColor("#00ACC1") // Cyan
                            "persuasive" -> Color.parseColor("#8E24AA") // Purple
                            "empathetic" -> Color.parseColor("#00897B") // Teal
                            "sarcastic" -> Color.parseColor("#D81B60") // Ruby Magenta
                            "humorous" -> Color.parseColor("#F57C00") // Warm Orange
                            "mysterious" -> Color.parseColor("#5E35B1") // Deep Violet
                            "motivational" -> Color.parseColor("#43A047") // Emerald Green
                            "assertive" -> Color.parseColor("#E53935") // Crimson Red
                            else -> Color.parseColor("#5B5BF0") // Accent Blue
                        }
                        setColor(pillColor)
                    } else {
                        setColor(Color.parseColor("#2C2C32"))
                    }
                }
                background = bg
                setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
                minHeight = 0
                minimumHeight = 0

                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (28 * density).toInt()
                ).apply {
                    marginEnd = (6 * density).toInt()
                }
                layoutParams = params

                setOnClickListener {
                    playKeyFeedback()
                    getSharedPreferences("clever_keyboard_prefs", Context.MODE_PRIVATE)
                        .edit()
                        .putString(tonePrefKey, tone)
                        .apply()

                    renderTonePills(tones, tone, apiKey)
                    executeToneAiTask(currentAiToneInputText, tone, currentAiToneMode, apiKey)
                }
            }
            if (isSelected) selectedPillView = pill
            container.addView(pill)
        }

        // Scroll active tone pill smoothly into view without hiding the sticky AI mode badge
        selectedPillView?.let { targetView ->
            subOptionsScrollView?.post {
                val scroll = subOptionsScrollView ?: return@post
                val targetX = (targetView.left - (scroll.width - targetView.width) / 2).coerceAtLeast(0)
                scroll.smoothScrollTo(targetX, 0)
            }
        }
    }

    private fun executeToneAiTask(inputText: String, tone: String, mode: String, apiKey: String) {
        toneAiJob?.cancel()
        val gen = ++toneAiGeneration
        currentAiToneResult = ""

        aiResultText?.text = when (mode) {
            "REPLY" -> "💬 Generating $tone reply..."
            "LENGTH" -> if (tone.equals("Longer", ignoreCase = true)) "✨ Expanding text concisely..." else "✂️ Shortening text..."
            else -> "✨ Rewriting ($tone): \"$inputText\""
        }
        btnAiCopy?.isEnabled = false
        btnAiSend?.isEnabled = false
        btnAiCopy?.alpha = 0.5f
        btnAiSend?.alpha = 0.5f

        toneAiJob = serviceScope.launch(Dispatchers.IO) {
            val callResult = when (mode) {
                "REPLY" -> aiService.generateReplyWithTone(inputText, tone, apiKey)
                "LENGTH" -> aiService.changeLength(inputText, tone.equals("Longer", ignoreCase = true), apiKey)
                else -> aiService.rewriteWithTone(inputText, tone, apiKey)
            }
            val result = callResult.getOrNull()?.trim() ?: ""

            withContext(Dispatchers.Main) {
                if (gen != toneAiGeneration) return@withContext
                if (result.isNotBlank()) {
                    currentAiToneResult = result
                    aiResultText?.text = result
                    btnAiCopy?.isEnabled = true
                    btnAiSend?.isEnabled = true
                    btnAiCopy?.alpha = 1.0f
                    btnAiSend?.alpha = 1.0f
                } else {
                    currentAiToneResult = ""
                    val err = callResult.exceptionOrNull()?.message ?: "AI generation failed"
                    aiResultText?.text = "⚠️ $err. Tap pill to retry."
                    btnAiCopy?.isEnabled = false
                    btnAiSend?.isEnabled = false
                }
            }
        }
    }

    private fun commitAiToneResult() {
        if (currentAiToneResult.isBlank()) return
        val ic = currentInputConnection ?: return
        val rawTarget = if (currentAiToneMode == "REPLY") {
            currentAiToneRawTarget
        } else {
            currentAiToneRawTarget.ifEmpty { currentAiToneInputText }
        }
        replaceTargetTextInConnection(ic, rawTarget, currentAiToneInputText, currentAiToneResult)
        val msg = if (currentAiToneMode == "REPLY") "Reply inserted!" else "Updated text applied!"
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        hideSubPanel()
    }

    private fun setupTranslatePanel(view: View) {
        translateContainer = view.findViewById(R.id.translate_container)
        btnTranslateBackKeyboard = view.findViewById(R.id.btn_translate_back_keyboard)
        btnTranslateSourceLang = view.findViewById(R.id.btn_translate_source_lang)
        btnTranslateSwapLang = view.findViewById(R.id.btn_translate_swap_lang)
        btnTranslateTargetLang = view.findViewById(R.id.btn_translate_target_lang)
        translateQuickChipsContainer = view.findViewById(R.id.translate_quick_chips_container)
        textTranslateSource = view.findViewById(R.id.text_translate_source)
        textTranslateResult = view.findViewById(R.id.text_translate_result)
        btnTranslateCopy = view.findViewById(R.id.btn_translate_copy)
        btnTranslateInsert = view.findViewById(R.id.btn_translate_insert)

        btnTranslateBackKeyboard?.setOnClickListener {
            playKeyFeedback()
            showQwertyKeyboard()
        }

        btnTranslateSourceLang?.setOnClickListener {
            playKeyFeedback()
            val langs = listOf("Auto Detect", "English", "Tamil", "Tanglish", "Hindi", "Telugu", "Malayalam", "Kannada", "Spanish", "French", "German", "Japanese", "Arabic")
            val nextIdx = (langs.indexOfFirst { it.equals(currentSourceLang, ignoreCase = true) } + 1) % langs.size
            currentSourceLang = langs[nextIdx]
            btnTranslateSourceLang?.text = currentSourceLang
        }

        btnTranslateTargetLang?.setOnClickListener {
            playKeyFeedback()
            val langs = listOf("Tamil", "Tanglish", "English", "Hindi", "Telugu", "Malayalam", "Kannada", "Spanish", "French", "German", "Japanese", "Arabic")
            val nextIdx = (langs.indexOfFirst { it.equals(currentTargetLang, ignoreCase = true) } + 1) % langs.size
            currentTargetLang = langs[nextIdx]
            btnTranslateTargetLang?.text = currentTargetLang
            populateTranslateQuickChips()
            val text = getTargetText() ?: textTranslateSource?.text?.toString() ?: ""
            if (text.isNotBlank() && text != "Type or paste text to translate...") {
                performTranslation(text, currentTargetLang)
            }
        }

        btnTranslateSwapLang?.setOnClickListener {
            playKeyFeedback()
            if (currentSourceLang.equals("Auto Detect", ignoreCase = true)) {
                currentSourceLang = "English"
            }
            val temp = currentSourceLang
            currentSourceLang = currentTargetLang
            currentTargetLang = temp
            btnTranslateSourceLang?.text = currentSourceLang
            btnTranslateTargetLang?.text = currentTargetLang
            populateTranslateQuickChips()
            val text = getTargetText() ?: textTranslateSource?.text?.toString() ?: ""
            if (text.isNotBlank() && text != "Type or paste text to translate...") {
                performTranslation(text, currentTargetLang)
            }
        }

        btnTranslateCopy?.setOnClickListener {
            playKeyFeedback()
            if (currentTranslatedResultText.isNotBlank()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Translation", currentTranslatedResultText))
                Toast.makeText(this, "Copied translation to clipboard", Toast.LENGTH_SHORT).show()
            }
        }

        btnTranslateInsert?.setOnClickListener {
            playKeyFeedback()
            if (currentTranslatedResultText.isNotBlank()) {
                val ic = currentInputConnection
                ic?.commitText(currentTranslatedResultText, 1)
                Toast.makeText(this, "Translation inserted", Toast.LENGTH_SHORT).show()
                showQwertyKeyboard()
            }
        }
    }

    private fun showTranslatePanel() {
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isAiAllowed(currentInputEditorInfo)) {
            showStatusBanner("🔒 Translate is disabled in password/sensitive fields", 2000L)
            return
        }
        deactivateEmojiSearchMode()
        numPadContainer?.visibility = View.GONE
        emojiContainer?.visibility = View.GONE
        gifContainer?.visibility = View.GONE
        clipboardContainer?.visibility = View.GONE
        moreMenuContainer?.visibility = View.GONE
        keyboardView?.visibility = View.GONE
        hideNonKeyboardOverlays()
        keyPreviewBubble?.visibility = View.GONE
        translateContainer?.visibility = View.VISIBLE
        animatePanelIn(translateContainer)

        val input = getTargetText() ?: ClipboardHistoryManager.getItems(this).firstOrNull()?.text ?: ""
        textTranslateSource?.text = input.ifBlank { "Type or paste text to translate..." }
        btnTranslateSourceLang?.text = currentSourceLang
        btnTranslateTargetLang?.text = currentTargetLang

        populateTranslateQuickChips()

        if (input.isNotBlank()) {
            performTranslation(input, currentTargetLang)
        }
    }

    private fun populateTranslateQuickChips() {
        val container = translateQuickChipsContainer ?: return
        container.removeAllViews()
        val density = resources.displayMetrics.density

        val popular = listOf("Tamil", "Tanglish", "Hindi", "Telugu", "Malayalam", "Kannada", "Spanish", "French", "German", "Japanese", "Arabic")
        for (lang in popular) {
            val chip = TextView(this).apply {
                text = lang
                textSize = 11.5f
                setTextColor(if (lang.equals(currentTargetLang, ignoreCase = true)) Color.parseColor("#80BFFF") else Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14f * density
                    setColor(Color.parseColor("#292D36"))
                    if (lang.equals(currentTargetLang, ignoreCase = true)) {
                        setStroke((1 * density).toInt(), Color.parseColor("#80BFFF"))
                    }
                }
                setPadding((12 * density).toInt(), (4 * density).toInt(), (12 * density).toInt(), (4 * density).toInt())
                isClickable = true
                isFocusable = false
                setOnClickListener {
                    playKeyFeedback()
                    currentTargetLang = lang
                    btnTranslateTargetLang?.text = lang
                    populateTranslateQuickChips()
                    val text = getTargetText() ?: textTranslateSource?.text?.toString() ?: ""
                    if (text.isNotBlank() && text != "Type or paste text to translate...") {
                        performTranslation(text, currentTargetLang)
                    }
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = (6 * density).toInt()
            }
            container.addView(chip, lp)
        }
    }

    private fun performTranslation(text: String, targetLang: String) {
        val apiKey = ApiKeyManager.getApiKey(this)
        textTranslateResult?.text = "Translating to $targetLang..."
        currentTranslatedResultText = ""
        serviceScope.launch(Dispatchers.IO) {
            val apiResult = if (!apiKey.isNullOrBlank()) {
                aiService.translate(text, targetLang, apiKey)
            } else {
                null
            }
            val translated = apiResult?.getOrNull()?.takeIf { it.isNotBlank() }
                ?: if (targetLang.equals("Tamil", ignoreCase = true)) {
                    com.cleverkeyboard.app.language.TamilTransliterationEngine.transliterateSentence(text)
                } else null

            withContext(Dispatchers.Main) {
                if (!translated.isNullOrBlank()) {
                    currentTranslatedResultText = translated
                    textTranslateResult?.text = translated
                } else {
                    currentTranslatedResultText = ""
                    textTranslateResult?.text = if (apiKey.isNullOrBlank()) {
                        "⚠️ Add a Gemini API Key in Settings to translate to $targetLang"
                    } else {
                        "⚠️ ${apiResult?.exceptionOrNull()?.message ?: "Translation failed. Tap a language chip to retry."}"
                    }
                }
            }
        }
    }

    private fun processSmartReply() {
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isAiAllowed(currentInputEditorInfo)) {
            showStatusBanner("🔒 AI Reply is disabled in password/sensitive fields", 2000L)
            return
        }
        var text = getTargetText()
        if (text.isNullOrBlank()) {
            val clipItem = ClipboardHistoryManager.getItems(this).firstOrNull()?.text
            if (!clipItem.isNullOrBlank()) {
                text = clipItem.trim()
                Toast.makeText(this, "Generating replies for copied message 📋", Toast.LENGTH_SHORT).show()
            }
        }
        if (text.isNullOrBlank()) {
            showStatusBanner("💬 Please type or copy a message to reply to", 2600L)
            return
        }
        val apiKey = checkOrPromptApiKey("Add Gemini API Key for Smart Replies")
        if (apiKey == null) {
            showOfflineQuickRepliesInline(text)
            return
        }

        showStatusBanner("✨ Generating smart replies...", 0L)

        serviceScope.launch(Dispatchers.IO) {
            try {
                val result = aiService.smartReply(text, apiKey)
                val replies = result.getOrNull() ?: emptyList()

                withContext(Dispatchers.Main) {
                    mainHandler.removeCallbacks(hideLoadingRunnable)
                    aiLoadingContainer?.visibility = View.GONE

                    if (replies.isNotEmpty()) {
                        val pairs = replies.map { Pair(it, it) }
                        displaySubOptions("Smart Replies:", pairs) { chosenReply ->
                            val ic = currentInputConnection
                            if (ic != null) {
                                ic.beginBatchEdit()
                                try {
                                    ic.finishComposingText()
                                    val sel = ic.getSelectedText(0)?.toString()
                                    if (!sel.isNullOrEmpty()) {
                                        ic.commitText(chosenReply, 1)
                                    } else {
                                        val currentText = ic.getTextBeforeCursor(text.length, 0)?.toString()
                                        if (currentText == text && text.isNotEmpty()) {
                                            ic.deleteSurroundingText(text.length, 0)
                                        }
                                        ic.commitText(chosenReply, 1)
                                    }
                                } finally {
                                    ic.endBatchEdit()
                                }
                            }
                        }
                    } else {
                        Toast.makeText(this@MyKeyboardService, "AI could not generate replies, try again", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    mainHandler.removeCallbacks(hideLoadingRunnable)
                    aiLoadingContainer?.visibility = View.GONE
                    Toast.makeText(this@MyKeyboardService, "AI error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showLengthOptions() {
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isAiAllowed(currentInputEditorInfo)) {
            showStatusBanner("🔒 AI is disabled in password/sensitive fields", 2000L)
            return
        }
        val captured = captureTargetInputSlice()
        val text = captured?.first
        val rawTarget = captured?.second ?: ""
        if (text.isNullOrBlank()) {
            showStatusBanner("↔️ Type or select text first for Short / Long", 2600L)
            return
        }
        val apiKey = checkOrPromptApiKey("Add Gemini API Key for Short / Long rewrite") ?: return

        currentAiToneMode = "LENGTH"
        currentAiToneInputText = text
        currentAiToneRawTarget = rawTarget
        currentAiToneResult = ""
        btnAiSend?.text = "Apply ✓"

        renderLengthPills(selectedOption = "Shorter", apiKey = apiKey)
        subOptionsPanel?.visibility = View.VISIBLE
        aiResultPanel?.visibility = View.VISIBLE
        executeToneAiTask(currentAiToneInputText, "Shorter", "LENGTH", apiKey)
    }

    private fun renderLengthPills(selectedOption: String, apiKey: String) {
        val container = subOptionsContainer ?: return
        container.removeAllViews()
        val density = resources.displayMetrics.density

        subOptionsModeLabel?.text = "↔️ Length"
        subOptionsModeLabel?.setTextColor(currentTheme.accentColor)
        subOptionsModeLabel?.visibility = View.VISIBLE

        for (opt in listOf("Shorter", "Longer")) {
            val isSelected = opt.equals(selectedOption, ignoreCase = true)
            val pill = Button(this).apply {
                text = if (opt == "Shorter") "✂️ Make Shorter" else "📝 Make Longer"
                textSize = 11.5f
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14f * density
                    setColor(if (isSelected) Color.parseColor("#1E88E5") else Color.parseColor("#2C2C32"))
                }
                setPadding((14 * density).toInt(), 0, (14 * density).toInt(), 0)
                minHeight = 0
                minimumHeight = 0
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (28 * density).toInt()
                ).apply {
                    marginEnd = (8 * density).toInt()
                }
                setOnClickListener {
                    playKeyFeedback()
                    renderLengthPills(opt, apiKey)
                    executeToneAiTask(currentAiToneInputText, opt, "LENGTH", apiKey)
                }
            }
            container.addView(pill)
        }
        subOptionsScrollView?.post { subOptionsScrollView?.scrollTo(0, 0) }
    }

    private var selectedVoiceLanguage: String? = null

    private fun showVoiceModePicker() {
        val options = listOf(
            Pair("Auto Detect (From Keyboard)", null),
            Pair("English (India)", "en-IN"),
            Pair("English (US)", "en-US"),
            Pair("Tamil (தமிழ்)", "ta-IN"),
            Pair("Tanglish (AI Convert)", "ta-IN")
        )
        displaySubOptions("Voice Mode:", options) { lang ->
            selectedVoiceLanguage = lang
            val label = when (lang) {
                "en-IN" -> "English (India)"
                "en-US" -> "English (US)"
                "ta-IN" -> "Tamil"
                else -> "Auto Detect"
            }
            Toast.makeText(this, "Voice Mode: $label", Toast.LENGTH_SHORT).show()
            startVoiceTyping()
        }
    }

    private fun startVoiceTyping() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            val intent = Intent(this, VoicePermissionActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
            showStatusBanner("🎙️ Grant microphone permission to use voice typing", 3000L)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showStatusBanner("⚠️ Speech recognition not available", 2500L)
            Toast.makeText(this, "Speech recognition not available", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val activeLang = AutoCorrectManager.getActiveLanguage(this)
            val recognitionLang = selectedVoiceLanguage ?: when (activeLang) {
                AutoCorrectManager.LANG_TA -> "ta-IN"
                AutoCorrectManager.LANG_TANG -> "ta-IN"
                else -> "en-IN"
            }

            val promptTitle = when (recognitionLang) {
                "ta-IN" -> "🎙️ Listening Tamil... பேசுங்கள்"
                "en-US" -> "🎙️ Listening English (US)..."
                else -> "🎙️ Listening... Speak English / Tanglish"
            }

            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    showStatusBanner(promptTitle, 0L)
                }
                override fun onBeginningOfSpeech() {
                    showStatusBanner("🎙️ Listening...", 0L)
                }
                override fun onRmsChanged(rmsdB: Float) {
                    val level = (rmsdB / 2f).toInt().coerceIn(1, 6)
                    val wave = when (level) {
                        1 -> " ▂ "
                        2 -> " ▂▃ "
                        3 -> " ▂▃▅ "
                        4 -> " ▂▃▅▆ "
                        5 -> " ▂▃▅▆▇ "
                        else -> " ▂▃▅▆▇█ "
                    }
                    showStatusBanner("🎙️ Listening $wave", 0L)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    showStatusBanner("⏳ Processing speech...", 0L)
                }
                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error"
                        else -> "Voice input error ($error)"
                    }
                    showStatusBanner("⚠️ $msg", 2500L)
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spokenText = matches?.firstOrNull()?.trim()
                    if (spokenText.isNullOrBlank()) {
                        showStatusBanner("⚠️ No speech recognized", 2000L)
                        return
                    }
                    processVoiceResult(spokenText)
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val live = matches?.firstOrNull()?.trim()
                    if (!live.isNullOrBlank()) {
                        showStatusBanner("🎙️ $live", 0L)
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognitionLang)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            speechRecognizer?.startListening(intent)
            showStatusBanner(promptTitle, 0L)
        } catch (e: Exception) {
            showStatusBanner("⚠️ Failed to start mic: ${e.message}", 2500L)
        }
    }

    private fun processVoiceResult(spokenText: String) {
        val hasTamil = spokenText.any { it in '\u0B80'..'\u0BFF' }
        if (hasTamil) {
            currentInputConnection?.commitText(spokenText + " ", 1)
            showStatusBanner("✓ Tamil text inserted", 1500L)
            return
        }

        val apiKey = ApiKeyManager.getApiKey(this)
        if (apiKey.isNullOrBlank()) {
            currentInputConnection?.commitText(spokenText + " ", 1)
            showStatusBanner("✓ Text inserted (Add Gemini Key for Tanglish conversion)", 2500L)
            return
        }

        showStatusBanner("✨ Converting Tanglish speech...", 0L)

        serviceScope.launch(Dispatchers.IO) {
            val result = aiService.convertTanglish(spokenText, apiKey)
            val conversion = result.getOrNull()
            val english = conversion?.english ?: ""
            val tamil = conversion?.tamil ?: ""

            withContext(Dispatchers.Main) {
                mainHandler.removeCallbacks(hideLoadingRunnable)
                aiLoadingContainer?.visibility = View.GONE

                val options = mutableListOf<Pair<String, String>>()
                if (english.isNotBlank()) options.add(Pair("English: $english", english))
                if (tamil.isNotBlank()) options.add(Pair("Tamil: $tamil", tamil))

                if (options.isNotEmpty()) {
                    displaySubOptions("Voice Result - Tap to insert:", options) { chosenText ->
                        currentInputConnection?.commitText(chosenText + " ", 1)
                    }
                } else {
                    currentInputConnection?.commitText(spokenText + " ", 1)
                }
            }
        }
    }

    private fun <T> displaySubOptions(
        header: String,
        items: List<Pair<String, T>>,
        onSelected: (T) -> Unit
    ) {
        val container = subOptionsContainer ?: return
        container.removeAllViews()

        val badge = header.trim().removeSuffix(":")
        if (badge.isNotEmpty()) {
            subOptionsModeLabel?.text = badge
            subOptionsModeLabel?.setTextColor(currentTheme.accentColor)
            subOptionsModeLabel?.visibility = View.VISIBLE
        } else {
            subOptionsModeLabel?.visibility = View.GONE
        }

        for ((title, value) in items) {
            val chip = Button(this).apply {
                text = title
                textSize = 12f
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = ContextCompat.getDrawable(this@MyKeyboardService, R.drawable.key_background)
                setPadding(24, 0, 24, 0)
                minHeight = 0
                minimumHeight = 0

                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = 12
                }
                layoutParams = params

                setOnClickListener {
                    hideSubPanel()
                    onSelected(value)
                }
            }
            container.addView(chip)
        }

        aiResultPanel?.visibility = View.GONE
        subOptionsPanel?.visibility = View.VISIBLE
        subOptionsScrollView?.post { subOptionsScrollView?.scrollTo(0, 0) }
    }

    private fun hideSubPanel() {
        toneAiJob?.cancel()
        toneAiGeneration++
        subOptionsPanel?.visibility = View.GONE
        subOptionsModeLabel?.visibility = View.GONE
        aiResultPanel?.visibility = View.GONE
        subOptionsContainer?.removeAllViews()
        currentAiToneResult = ""
        currentAiToneRawTarget = ""
    }

    private fun runFixGrammarAction(text: String) {
        if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isAiAllowed(currentInputEditorInfo)) {
            showStatusBanner("🔒 AI is disabled in password/sensitive fields", 2000L)
            return
        }
        val apiKey = ApiKeyManager.getApiKey(this)
        if (!apiKey.isNullOrBlank()) {
            executeAiTask(text, apiKey) { input, key -> aiService.fixGrammar(input, key) }
            return
        }
        // Offline grammar fallback when no Gemini API key is configured
        val localFix = com.cleverkeyboard.app.intelligence.GrammarCorrectionEngine.findGrammarIssue(text)
        if (localFix != null && localFix.fullCorrectedSentence.isNotBlank() && localFix.fullCorrectedSentence != text) {
            commitReplacedTargetText(text, localFix.fullCorrectedSentence)
            showStatusBanner("✓ Fixed locally (${localFix.ruleType})", 2200L)
        } else {
            checkOrPromptApiKey("No local grammar errors • Add Gemini key for full AI polish")
        }
    }

    private fun commitReplacedTargetText(originalText: String, replacementText: String) {
        val ic = currentInputConnection ?: return
        replaceTargetTextInConnection(ic, originalText, originalText.trim(), replacementText)
    }

    private fun showOfflineQuickRepliesInline(incomingText: String) {
        val quickReplies = listOf(
            "Sounds good, thanks!" to "Sounds good, thanks!",
            "Got it, I'll check and get back to you." to "Got it, I'll check and get back to you.",
            "Yes, please go ahead." to "Yes, please go ahead.",
            "Sorry, I'm a bit busy right now." to "Sorry, I'm a bit busy right now."
        )
        val container = subOptionsContainer ?: return
        container.removeAllViews()
        val density = resources.displayMetrics.density

        subOptionsModeLabel?.text = "💬 Replies"
        subOptionsModeLabel?.setTextColor(currentTheme.accentColor)
        subOptionsModeLabel?.visibility = View.VISIBLE

        val setupBtn = createInlineActionPill("🔑 Add Gemini Key", "#1E3A5F", "#80BFFF") {
            hideSubPanel()
            openAiKeySettingsPage()
        }
        container.addView(setupBtn)

        for ((label, reply) in quickReplies) {
            val pill = createInlineActionPill(label, "#292D36", "#F2F5FA") {
                hideSubPanel()
                commitReplacedTargetText(incomingText, reply)
                showStatusBanner("✓ Quick reply inserted", 1600L)
            }
            container.addView(pill)
        }
        aiResultPanel?.visibility = View.GONE
        subOptionsPanel?.visibility = View.VISIBLE
        subOptionsScrollView?.post { subOptionsScrollView?.scrollTo(0, 0) }
    }

    private fun createInlineActionPill(
        label: String,
        bgHex: String,
        textHex: String,
        onClickAction: () -> Unit
    ): Button {
        val density = resources.displayMetrics.density
        return Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.parseColor(textHex))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14f * density
                setColor(Color.parseColor(bgHex))
                setStroke((1 * density).toInt(), Color.parseColor("#3E4A5C"))
            }
            setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
            minHeight = 0
            minimumHeight = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (30 * density).toInt()
            ).apply {
                marginEnd = (6 * density).toInt()
            }
            setOnClickListener {
                playKeyFeedback()
                onClickAction()
            }
        }
    }

    private fun openAiKeySettingsPage() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("extra_screen", "ai")
        }
        startActivity(intent)
    }

    private fun checkOrPromptApiKey(reason: String = "Gemini API Key required for Cloud AI"): String? {
        val key = ApiKeyManager.getApiKey(this)
        if (key.isNullOrBlank()) {
            // Stay inline inside the keyboard instead of yanking user out of their current app
            showStatusBanner("🔑 $reason", 3200L)
            val container = subOptionsContainer
            if (container != null) {
                container.removeAllViews()
                subOptionsModeLabel?.text = "🔑 AI Key"
                subOptionsModeLabel?.setTextColor(currentTheme.accentColor)
                subOptionsModeLabel?.visibility = View.VISIBLE
                val density = resources.displayMetrics.density
                val label = TextView(this).apply {
                    text = reason
                    textSize = 11f
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setPadding((4 * density).toInt(), 0, (8 * density).toInt(), 0)
                }
                container.addView(label)
                container.addView(
                    createInlineActionPill("🔑 Set Gemini Key", "#80BFFF", "#17191F") {
                        hideSubPanel()
                        openAiKeySettingsPage()
                    }
                )
                container.addView(
                    createInlineActionPill("Dismiss", "#292D36", "#929AA8") {
                        hideSubPanel()
                    }
                )
                aiResultPanel?.visibility = View.GONE
                subOptionsPanel?.visibility = View.VISIBLE
                subOptionsScrollView?.post { subOptionsScrollView?.scrollTo(0, 0) }
            }
            return null
        }
        return key
    }

    // =========================================================================
    // Keyboard Event Callbacks
    // =========================================================================

    override fun onKey(primaryCode: Int, keyCodes: IntArray?) {
        val ic = currentInputConnection ?: return
        playKeyFeedback()
        dismissScreenshotChip()

        // BUG 4 FIX: When in Emoji Search mode, route typing into emojiSearchInput
        if (isEmojiSearchMode) {
            when (primaryCode) {
                // Delete Key: delete last char in search input without abruptly exiting search
                Keyboard.KEYCODE_DELETE, -5 -> {
                    val text = emojiSearchInput?.text?.toString() ?: ""
                    if (text.isNotEmpty()) {
                        emojiSearchInput?.setText(text.substring(0, text.length - 1))
                        emojiSearchInput?.setSelection(emojiSearchInput?.text?.length ?: 0)
                    }
                    return
                }

                // Mode Change Key (?123 / ABC)
                Keyboard.KEYCODE_MODE_CHANGE, -2 -> {
                    deactivateEmojiSearchMode()
                    showQwertyKeyboard()
                    return
                }

                // Shift Key
                Keyboard.KEYCODE_SHIFT, -1 -> {
                    handleShift()
                    return
                }

                // Space Key
                32 -> {
                    emojiSearchInput?.append(" ")
                    emojiSearchInput?.setSelection(emojiSearchInput?.text?.length ?: 0)
                    return
                }

                // Enter Key / Done: close search and return to QWERTY
                Keyboard.KEYCODE_DONE, -4 -> {
                    deactivateEmojiSearchMode()
                    showQwertyKeyboard()
                    return
                }

                // Normal character / letter
                else -> {
                    if (primaryCode > 0) {
                        val char = if (isShifted) primaryCode.toChar().uppercaseChar() else primaryCode.toChar().lowercaseChar()
                        emojiSearchInput?.append(char.toString())
                        emojiSearchInput?.setSelection(emojiSearchInput?.text?.length ?: 0)
                    }
                    return
                }
            }
        }

        // When in GIF Search mode, route typing into gifSearchInput
        if (isGifSearchMode) {
            when (primaryCode) {
                // Delete Key: delete last char in gif search input
                Keyboard.KEYCODE_DELETE, -5 -> {
                    val text = gifSearchInput?.text?.toString() ?: ""
                    if (text.isNotEmpty()) {
                        gifSearchInput?.setText(text.substring(0, text.length - 1))
                        gifSearchInput?.setSelection(gifSearchInput?.text?.length ?: 0)
                    }
                    return
                }

                // Mode Change Key (?123 / ABC)
                Keyboard.KEYCODE_MODE_CHANGE, -2 -> {
                    deactivateGifSearchMode()
                    showQwertyKeyboard()
                    return
                }

                // Shift Key
                Keyboard.KEYCODE_SHIFT, -1 -> {
                    handleShift()
                    return
                }

                // Space Key
                32 -> {
                    gifSearchInput?.append(" ")
                    gifSearchInput?.setSelection(gifSearchInput?.text?.length ?: 0)
                    return
                }

                // Enter Key / Done: dismiss keyboard and expand GIF container to full height to view results
                Keyboard.KEYCODE_DONE, -4 -> {
                    keyboardView?.visibility = View.GONE
                    val density = resources.displayMetrics.density
                    val lp = gifContainer?.layoutParams
                    if (lp != null) {
                        lp.height = (265 * density).toInt()
                        gifContainer?.layoutParams = lp
                    }
                    gifCategoriesScroll?.visibility = View.VISIBLE
                    gifSearchInput?.clearFocus()
                    return
                }

                // Normal character / letter
                else -> {
                    if (primaryCode > 0) {
                        val char = if (isShifted) primaryCode.toChar().uppercaseChar() else primaryCode.toChar().lowercaseChar()
                        gifSearchInput?.append(char.toString())
                        gifSearchInput?.setSelection(gifSearchInput?.text?.length ?: 0)
                    }
                    return
                }
            }
        }

        when (primaryCode) {
            // Delete Key
            Keyboard.KEYCODE_DELETE, -5 -> {
                handleDelete()
            }

            // Shift Key
            Keyboard.KEYCODE_SHIFT, -1 -> {
                handleShift()
            }

            // Enter / Search Key (-4, 10)
            Keyboard.KEYCODE_DONE, -4, 10 -> {
                handleEnter()
            }

            // Mode Change Key (?123 / ABC)
            Keyboard.KEYCODE_MODE_CHANGE, -2 -> {
                resetDefaultSuggestions()
                toggleSymbolsMode()
            }

            // Additional Symbols Shift (=< / ?123)
            CODE_SYMBOL_SHIFT -> {
                resetDefaultSuggestions()
                toggleSymbolsShiftMode()
            }

            // Globe Key (-100): Cycle Language cleanly (English -> Tanglish -> தமிழ் -> English)
            CODE_GLOBE -> {
                val current = AutoCorrectManager.getActiveLanguage(this)
                val next = when (current) {
                    AutoCorrectManager.LANG_EN -> AutoCorrectManager.LANG_TANG
                    AutoCorrectManager.LANG_TANG -> AutoCorrectManager.LANG_TA
                    else -> AutoCorrectManager.LANG_EN
                }
                AutoCorrectManager.setActiveLanguage(this, next)
                setShiftState(shifted = false, auto = false)
                updateLanguageDisplay(showToast = true)
            }

            // Emoji Key (-101)
            CODE_EMOJI -> {
                resetDefaultSuggestions()
                showEmojiKeyboard()
            }

            // Voice Typing Key (-10)
            CODE_MIC -> {
                resetDefaultSuggestions()
                startVoiceTyping()
            }

            // NumPad Key (-200) from Symbols page
            CODE_NUMPAD -> {
                resetDefaultSuggestions()
                showNumPad()
            }

            // Spacebar (32): Auto-correct typo + Auto Capitalization check + Double-space period
            32 -> {
                val now = System.currentTimeMillis()
                val theme = ThemeManager.getTheme(this)
                justCommittedSuggestionWithSpace = false

                // Double space to period (". ")
                if (theme.isDoubleSpacePeriodEnabled &&
                    AutoCorrectManager.isAutoCorrectAllowed(currentInputEditorInfo) &&
                    (now - lastSpacePressTime < 400)
                ) {
                    val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
                    if (before.endsWith(" ") && !before.endsWith(". ") && !before.endsWith("? ") && !before.endsWith("! ")) {
                        ic.deleteSurroundingText(1, 0)
                        ic.commitText(". ", 1)
                        lastAutocorrectOriginal = null
                        lastAutocorrectReplacement = null
                        lastSpacePressTime = 0L
                        if (shouldAutoCapitalize(currentInputEditorInfo)) {
                            setShiftState(shifted = true, auto = true)
                        }
                        return
                    }
                }
                lastSpacePressTime = now

                val word = getCurrentWordFromInput()
                val correction = commitAutoCorrectionWithSeparator(ic, word, " ")
                undoneAutocorrectWord = null

                if (word.isNotBlank()) {
                    val activeLang = AutoCorrectManager.getActiveLanguage(this)
                    val learnedWord = correction ?: word
                    com.cleverkeyboard.app.intelligence.CleverIntelligenceEngine.getInstance(this).onWordCommitted(learnedWord, activeLang, currentInputEditorInfo)
                }

                updateSuggestions()

                // FIX 1: Auto-capitalize after ". ", "? ", "! "
                if (shouldAutoCapitalize(currentInputEditorInfo)) {
                    val before = ic.getTextBeforeCursor(20, 0)?.toString() ?: ""
                    if (Regex("[.?!]\\s+$").containsMatchIn(before)) {
                        setShiftState(shifted = true, auto = true)
                    } else {
                        setShiftState(shifted = false, auto = false)
                    }
                }
            }

            // Normal Character & Punctuation Autocorrect (Gboard behavior)
            else -> {
                val code = primaryCode
                val char = code.toChar()
                val isSeparatingPunctuation = char in charArrayOf('.', ',', '!', '?', ';', ':')

                if (isSeparatingPunctuation) {
                    // Gboard Smart Space Removal: if user tapped a suggestion chip then punctuation, remove auto trailing space
                    if (justCommittedSuggestionWithSpace && AutoCorrectManager.isSmartPunctuationEnabled(this)) {
                        val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
                        if (before.endsWith(" ")) {
                            ic.deleteSurroundingText(1, 0)
                        }
                    }
                    justCommittedSuggestionWithSpace = false

                    val word = getCurrentWordFromInput()
                    val correction = commitAutoCorrectionWithSeparator(ic, word, char.toString())
                    undoneAutocorrectWord = null

                    if (word.isNotBlank()) {
                        val activeLang = AutoCorrectManager.getActiveLanguage(this)
                        val learnedWord = correction ?: word
                        com.cleverkeyboard.app.intelligence.CleverIntelligenceEngine.getInstance(this)
                            .onWordCommitted(learnedWord, activeLang, currentInputEditorInfo)
                    }
                    if (!isShiftLocked && isShifted) {
                        setShiftState(shifted = false, auto = false)
                    }
                    updateSuggestions()
                } else {
                    justCommittedSuggestionWithSpace = false
                    lastAutocorrectOriginal = null
                    lastAutocorrectReplacement = null
                    undoneAutocorrectWord = null
                    val textToCommit = if (isShifted) {
                        char.uppercaseChar().toString()
                    } else {
                        char.lowercaseChar().toString()
                    }

                    ic.commitText(textToCommit, 1)

                    // Gboard Rule: If Shift is active (one-shot or auto-capitalized) and not locked, return to lowercase
                    if (isShifted && !isShiftLocked) {
                        setShiftState(shifted = false, auto = false)
                    }

                    if (char.isLetter() || Character.isLetter(code) || code > 127) {
                        updateSuggestions()
                    } else {
                        resetDefaultSuggestions()
                    }
                }
            }
        }
    }

    private fun toggleSymbolsMode() {
        val theme = ThemeManager.getTheme(this)
        val activeLang = AutoCorrectManager.getActiveLanguage(this)
        val defaultTextKeyboard = if (activeLang == AutoCorrectManager.LANG_TA) tamilKeyboard else qwertyKeyboard

        if (keyboardView?.keyboard == symbolsKeyboard || keyboardView?.keyboard == symbolsShiftKeyboard) {
            keyboardView?.keyboard = defaultTextKeyboard
            numberRowContainer?.visibility = if (theme.showNumberRow) View.VISIBLE else View.GONE
        } else {
            keyboardView?.keyboard = symbolsKeyboard
            numberRowContainer?.visibility = View.GONE
        }
        isShifted = false
        isShiftLocked = false
        keyboardView?.isShifted = false
        keyboardView?.isShiftLocked = false
        keyboardView?.invalidate()
    }

    private fun toggleSymbolsShiftMode() {
        if (keyboardView?.keyboard == symbolsKeyboard) {
            keyboardView?.keyboard = symbolsShiftKeyboard
        } else {
            keyboardView?.keyboard = symbolsKeyboard
        }
        numberRowContainer?.visibility = View.GONE
        keyboardView?.invalidate()
    }

    private fun refreshFeedbackPrefs() {
        cachedSoundEnabled = ThemeManager.isSoundEnabled(this)
        cachedVibrationEnabled = ThemeManager.isVibrationEnabled(this)
    }

    private fun playKeyFeedback() {
        if (cachedSoundEnabled) {
            try {
                audioManager?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
            } catch (_: Exception) {}
        }

        if (cachedVibrationEnabled) {
            val kb = keyboardView
            val didHaptic = kb?.performHapticFeedback(
                android.view.HapticFeedbackConstants.KEYBOARD_TAP,
                android.view.HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            ) == true
            if (!didHaptic) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator?.vibrate(VibrationEffect.createOneShot(10, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator?.vibrate(10)
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun animatePanelIn(panel: View?) {
        panel ?: return
        panel.animate().cancel()
        panel.alpha = 0.65f
        panel.translationY = 12f * resources.displayMetrics.density
        panel.animate()
            .alpha(1.0f)
            .translationY(0f)
            .setDuration(130L)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }

    // =========================================================================
    // Panel Navigation & Specialized Mode Panels
    // =========================================================================

    private fun hideNonKeyboardOverlays() {
        suggestionScrollView?.visibility = View.GONE
        suggestionBarContainer?.visibility = View.GONE
        numberRowContainer?.visibility = View.GONE
        subOptionsPanel?.visibility = View.GONE
        aiResultPanel?.visibility = View.GONE
        aiLoadingContainer?.visibility = View.GONE
    }

    private fun showQwertyKeyboard() {
        clipboardRefreshHandler.removeCallbacksAndMessages(null)
        deactivateEmojiSearchMode()
        deactivateGifSearchMode()
        numPadContainer?.visibility = View.GONE
        emojiContainer?.visibility = View.GONE
        gifContainer?.visibility = View.GONE
        translateContainer?.visibility = View.GONE
        keyPreviewBubble?.visibility = View.GONE
        clipboardContainer?.visibility = View.GONE
        moreMenuContainer?.visibility = View.GONE
        keyboardView?.visibility = View.VISIBLE
        val activeLang = AutoCorrectManager.getActiveLanguage(this)
        val defaultTextKeyboard = if (activeLang == AutoCorrectManager.LANG_TA) tamilKeyboard else qwertyKeyboard
        if (keyboardView?.keyboard !== defaultTextKeyboard) {
            keyboardView?.keyboard = defaultTextKeyboard
        }
        val theme = ThemeManager.getTheme(this)
        val isSymbolsActive = keyboardView?.keyboard != null && keyboardView?.keyboard != qwertyKeyboard && keyboardView?.keyboard != tamilKeyboard
        numberRowContainer?.visibility = if (theme.showNumberRow && !isSymbolsActive) View.VISIBLE else View.GONE
        suggestionScrollView?.visibility = View.VISIBLE
        suggestionBarContainer?.visibility = View.VISIBLE
        val gboardIconTint = theme.toolbarTextColor ?: when {
            theme.id.contains("apple", ignoreCase = true) -> Color.parseColor("#1C1C1E")
            !theme.photoPath.isNullOrBlank() -> Color.WHITE
            isColorLight(theme.keyboardBgColor) -> Color.parseColor("#5F6368")
            else -> Color.parseColor("#BDC1C6")
        }
        iconNumpadToolbar?.setColorFilter(gboardIconTint)
        keyboardView?.invalidate()
        keyboardRoot?.requestLayout()
        updateSuggestions()
    }

    
    // =========================================================================
    // Screenshot & GIF Handlers
    // =========================================================================

    private fun registerScreenshotObserver() {
        if (screenshotObserver != null) return
        try {
            screenshotObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    super.onChange(selfChange, uri)
                    checkRecentScreenshot()
                }
            }
            contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                screenshotObserver!!
            )
        } catch (e: Exception) {
            Log.d(TAG, "Unable to register screenshot observer: ${e.message}")
        }
    }

    private fun unregisterScreenshotObserver() {
        try {
            val obs = screenshotObserver
            if (obs != null) {
                contentResolver.unregisterContentObserver(obs)
            }
            screenshotObserver = null
        } catch (_: Exception) {}
    }

    private fun checkRecentScreenshot(retryCount: Int = 0) {
        serviceScope.launch(Dispatchers.IO) {
            val shot = ScreenshotManager.getLatestScreenshot(this@MyKeyboardService)
            // Strictly 2-minute expiration (120 seconds) for temporary screenshot clipboard
            if (shot != null && shot.uri != null && ScreenshotManager.isScreenshotVeryRecent(shot, maxSeconds = ScreenshotManager.EXPIRY_SECONDS)) {
                latestScreenshotItem = shot
                val shotUri = shot.uri
                val shareableOrRaw = shot.shareableUri ?: shotUri
                // Add screenshot into clipboard history so it's also available in clipboard
                ClipboardHistoryManager.addImageItem(this@MyKeyboardService, shareableOrRaw, shot.displayName)

                // If user already dismissed or inserted this specific screenshot chip, keep it in Clipboard without re-popping chip
                if (lastDismissedScreenshotUri == shotUri.toString()) {
                    return@launch
                }

                // Decode thumbnail safely off the main thread
                var thumbBitmap: Bitmap?
                try {
                    thumbBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && shotUri.authority == "media") {
                        contentResolver.loadThumbnail(shotUri, Size(120, 120), null)
                    } else {
                        ImageUtils.decodeSampledBitmapFromUri(this@MyKeyboardService, shareableOrRaw, 120, 120)
                    }
                } catch (_: Exception) {
                    thumbBitmap = ImageUtils.decodeSampledBitmapFromUri(this@MyKeyboardService, shareableOrRaw, 120, 120)
                }

                // Ensure shareableUri is actually backed by FileProvider before showing the chip
                val providerAuthority = "${packageName}.provider"
                val preparedUri = if (shareableOrRaw.authority == providerAuthority) {
                    shareableOrRaw
                } else {
                    ScreenshotManager.cacheUriToFileProvider(this@MyKeyboardService, shotUri, "screenshots")
                }

                if ((thumbBitmap == null || preparedUri.authority != providerAuthority) && retryCount < 2) {
                    withContext(Dispatchers.Main) {
                        screenshotChipHandler.postDelayed({
                            checkRecentScreenshot(retryCount + 1)
                        }, 300L)
                    }
                    return@launch
                }

                if (preparedUri.authority != providerAuthority && thumbBitmap == null) {
                    return@launch
                }

                latestScreenshotItem = shot.copy(shareableUri = preparedUri)

                withContext(Dispatchers.Main) {
                    if (thumbBitmap != null) {
                        screenshotChipThumbnail?.setImageBitmap(thumbBitmap)
                    } else {
                        screenshotChipThumbnail?.setImageURI(preparedUri)
                    }
                    showScreenshotChip()
                }
            } else {
                withContext(Dispatchers.Main) {
                    if (screenshotChipContainer?.visibility == View.VISIBLE &&
                        (shot == null || !ScreenshotManager.isScreenshotVeryRecent(shot, maxSeconds = ScreenshotManager.EXPIRY_SECONDS))
                    ) {
                        dismissScreenshotChip()
                    }
                }
            }
        }
    }

    private fun showScreenshotChip() {
        screenshotChipHandler.removeCallbacksAndMessages(null)
        // Only show floating chip when normal keyboard is visible (never steal layout inside panels)
        val isPanelOpen = emojiContainer?.visibility == View.VISIBLE ||
            numPadContainer?.visibility == View.VISIBLE ||
            clipboardContainer?.visibility == View.VISIBLE ||
            gifContainer?.visibility == View.VISIBLE ||
            moreMenuContainer?.visibility == View.VISIBLE
        if (!isPanelOpen) {
            suggestionScrollView?.visibility = View.VISIBLE
            suggestionBarContainer?.visibility = View.VISIBLE
        }
        screenshotChipContainer?.visibility = View.VISIBLE

        // Temporarily hide suggestion buttons and dividers so the screenshot chip has full prominence
        suggestion1?.visibility = View.GONE
        suggestion2?.visibility = View.GONE
        suggestion3?.visibility = View.GONE
        suggestion4?.visibility = View.GONE
        suggestion5?.visibility = View.GONE
        suggestionDivider1?.visibility = View.GONE
        suggestionDivider2?.visibility = View.GONE

        // User requirement: show for 15 seconds, then revert to standard suggestions
        screenshotChipHandler.postDelayed({
            dismissScreenshotChip()
        }, 15000L)
    }

    private fun dismissScreenshotChip() {
        screenshotChipHandler.removeCallbacksAndMessages(null)
        if (screenshotChipContainer?.visibility == View.VISIBLE) {
            screenshotChipContainer?.visibility = View.GONE
            updateSuggestions()
        }
    }

    private fun commitScreenshot(
        rawUri: Uri,
        fallbackUri: Uri? = null,
        closeClipboardAfter: Boolean = false
    ) {
        val ic = currentInputConnection
        val info = currentInputEditorInfo
        if (ic == null || info == null) {
            Toast.makeText(this, "Tap a text box first to insert screenshot", Toast.LENGTH_SHORT).show()
            return
        }

        val acceptedMimes = EditorInfoCompat.getContentMimeTypes(info)
        serviceScope.launch(Dispatchers.IO) {
            val prepared = ScreenshotManager.prepareShareableImage(
                context = this@MyKeyboardService,
                primaryUri = rawUri,
                fallbackUri = fallbackUri,
                acceptedEditorMimes = acceptedMimes
            )
            if (prepared == null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@MyKeyboardService,
                        "Unable to read screenshot — check Photos permission or take a new screenshot",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@launch
            }

            withContext(Dispatchers.Main) {
                val liveIc = currentInputConnection ?: ic
                val liveInfo = currentInputEditorInfo ?: info
                performCommitScreenshot(liveIc, liveInfo, prepared, acceptedMimes, closeClipboardAfter)
            }
        }
    }

    private fun commitContentWithGrant(
        ic: android.view.inputmethod.InputConnection,
        info: EditorInfo,
        content: com.cleverkeyboard.app.clipboard.PreparedImageContent
    ): Boolean {
        if (!info.packageName.isNullOrBlank()) {
            try {
                grantUriPermission(info.packageName, content.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
        }
        return try {
            // linkUri MUST be null for local images
            val description = ClipDescription("Screenshot", arrayOf(content.mimeType))
            val contentInfo = InputContentInfoCompat(content.uri, description, null)
            val flags = InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
            InputConnectionCompat.commitContent(ic, info, contentInfo, flags, null)
        } catch (e: Exception) {
            Log.w(TAG, "commitContent failed for ${content.mimeType}: ${e.message}")
            false
        }
    }

    private fun performCommitScreenshot(
        ic: android.view.inputmethod.InputConnection,
        info: EditorInfo,
        prepared: com.cleverkeyboard.app.clipboard.PreparedImageContent,
        editorAcceptedMimes: Array<String>,
        closeClipboardAfter: Boolean
    ) {
        val mimeTypes = if (editorAcceptedMimes.isNotEmpty()) editorAcceptedMimes else EditorInfoCompat.getContentMimeTypes(info)
        val imageSupported = mimeTypes.any {
            it.startsWith("image/", ignoreCase = true) || it.equals("*/*", ignoreCase = true)
        }
        val acceptsJpeg = mimeTypes.any {
            it.equals("image/jpeg", ignoreCase = true) ||
                it.equals("image/*", ignoreCase = true) ||
                it.equals("*/*", ignoreCase = true)
        }

        if (imageSupported) {
            if (commitContentWithGrant(ic, info, prepared)) {
                Toast.makeText(this, "Screenshot inserted ✓", Toast.LENGTH_SHORT).show()
                if (closeClipboardAfter) showQwertyKeyboard()
                return
            }

            // Some apps accept image/* but fail decoding large PNGs over commitContent; retry once as JPEG off main thread
            if (acceptsJpeg && prepared.mimeType != "image/jpeg") {
                serviceScope.launch(Dispatchers.IO) {
                    val jpegFallback = ScreenshotManager.transcodeToJpegFallback(this@MyKeyboardService, prepared)
                    withContext(Dispatchers.Main) {
                        val liveIc = currentInputConnection ?: ic
                        val liveInfo = currentInputEditorInfo ?: info
                        val retriedOk = jpegFallback != null && commitContentWithGrant(liveIc, liveInfo, jpegFallback)

                        if (retriedOk) {
                            Toast.makeText(this@MyKeyboardService, "Screenshot inserted ✓", Toast.LENGTH_SHORT).show()
                        } else {
                            // Rich-paste fallback: only safe when editor advertised rich image content support
                            setClipboardImageUri(jpegFallback?.uri ?: prepared.uri)
                            val pasted = try {
                                liveIc.performContextMenuAction(android.R.id.paste)
                            } catch (_: Exception) {
                                false
                            }
                            Toast.makeText(
                                this@MyKeyboardService,
                                if (pasted) "Screenshot pasted ✓" else "Screenshot copied — tap Paste in field",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        if (closeClipboardAfter) showQwertyKeyboard()
                    }
                }
                return
            }

            // Last rich-paste attempt when editor already supports image MIME types
            setClipboardImageUri(prepared.uri)
            val pasted = try {
                ic.performContextMenuAction(android.R.id.paste)
            } catch (_: Exception) {
                false
            }
            Toast.makeText(
                this,
                if (pasted) "Screenshot pasted ✓" else "Screenshot copied — tap Paste in field",
                Toast.LENGTH_SHORT
            ).show()
            if (closeClipboardAfter) showQwertyKeyboard()
        } else {
            // Target field only declares text input (no image commitContent support): copy FileProvider image cleanly
            setClipboardImageUri(prepared.uri)
            Toast.makeText(this, "App doesn't allow direct image insert — copied to clipboard, tap Paste", Toast.LENGTH_SHORT).show()
            if (closeClipboardAfter) showQwertyKeyboard()
        }
    }

    private fun setClipboardImageUri(shareUri: Uri) {
        lastInternalClipboardCopyMs = System.currentTimeMillis()
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = ClipData.newUri(contentResolver, "Screenshot", shareUri)
        cm?.setPrimaryClip(clip)
    }

    private fun copyImageUriToClipboard(uri: Uri) {
        if (uri.authority == "${packageName}.provider") {
            setClipboardImageUri(uri)
            Toast.makeText(this, "Screenshot copied — tap Paste in field", Toast.LENGTH_SHORT).show()
        } else {
            serviceScope.launch(Dispatchers.IO) {
                val shareUri = ScreenshotManager.cacheUriToFileProvider(this@MyKeyboardService, uri, "images")
                withContext(Dispatchers.Main) {
                    setClipboardImageUri(shareUri)
                    Toast.makeText(this@MyKeyboardService, "Screenshot copied — tap Paste in field", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private var coilImageLoader: ImageLoader? = null
    private fun getImageLoader(): ImageLoader {
        return coilImageLoader ?: ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .crossfade(true)
            .build().also { coilImageLoader = it }
    }

    private fun commitGif(gifItem: GifItem) {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo ?: return

        val mimeTypes = EditorInfoCompat.getContentMimeTypes(info)
        val gifSupported = mimeTypes.any { it.equals("image/gif", ignoreCase = true) || it.equals("image/*", ignoreCase = true) || it.equals("*/*", ignoreCase = true) }

        if (!gifSupported) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("GIF", gifItem.gifUrl))
            Toast.makeText(this, "GIF link copied to clipboard", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(this, "Sending GIF...", Toast.LENGTH_SHORT).show()
        serviceScope.launch(Dispatchers.IO) {
            try {
                val gifsDir = File(cacheDir, "gifs").apply { if (!exists()) mkdirs() }
                val safeId = gifItem.id.ifBlank { System.currentTimeMillis().toString() }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                val localFile = File(gifsDir, "$safeId.gif")

                if (!localFile.exists() || localFile.length() == 0L) {
                    val req = okhttp3.Request.Builder().url(gifItem.gifUrl).build()
                    gifHttpClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            res.body?.byteStream()?.use { input ->
                                localFile.outputStream().use { output ->
                                    input.copyTo(output)
                                }
                            }
                        }
                    }
                }

                if (!localFile.exists() || localFile.length() == 0L) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@MyKeyboardService, "Failed to download GIF", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val contentUri = FileProvider.getUriForFile(
                    this@MyKeyboardService,
                    "${packageName}.provider",
                    localFile
                )

                try {
                    grantUriPermission(info.packageName, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {}

                withContext(Dispatchers.Main) {
                    val description = ClipDescription(gifItem.title, arrayOf("image/gif"))
                    val contentInfo = InputContentInfoCompat(contentUri, description, Uri.parse(gifItem.gifUrl))
                    val flags = InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
                    val success = InputConnectionCompat.commitContent(ic, info, contentInfo, flags, null)
                    if (success) {
                        GifManager.saveRecentGif(this@MyKeyboardService, gifItem)
                    } else {
                        copyImageUriToClipboard(contentUri)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error committing GIF: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("GIF", gifItem.gifUrl))
                    Toast.makeText(this@MyKeyboardService, "GIF link copied to clipboard", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun setupGifKeyboard(view: View) {
        view.findViewById<View>(R.id.btn_gif_back_abc)?.setOnClickListener {
            playKeyFeedback()
            deactivateGifSearchMode()
            showQwertyKeyboard()
        }
        val clearBtn = view.findViewById<View>(R.id.btn_gif_clear_search)
        val searchInput = view.findViewById<EditText>(R.id.gif_search_input)

        clearBtn?.setOnClickListener {
            searchInput?.text?.clear()
            clearBtn.visibility = View.GONE
            loadGifGrid("Trending")
        }

        searchInput?.setOnClickListener {
            activateGifSearchMode()
        }

        searchInput?.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                activateGifSearchMode()
            }
        }

        searchInput?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s?.toString()?.trim() ?: ""
                clearBtn?.visibility = if (q.isNotEmpty()) View.VISIBLE else View.GONE
                loadGifGrid(if (q.isNotEmpty()) q else "Trending")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun showGifKeyboard() {
        deactivateEmojiSearchMode()
        deactivateGifSearchMode()
        numPadContainer?.visibility = View.GONE
        emojiContainer?.visibility = View.GONE
        clipboardContainer?.visibility = View.GONE
        moreMenuContainer?.visibility = View.GONE
        keyboardView?.visibility = View.GONE
        hideNonKeyboardOverlays()
        keyPreviewBubble?.visibility = View.GONE
        gifContainer?.visibility = View.VISIBLE
        animatePanelIn(gifContainer)
        loadGifCategories()
        loadGifGrid("Trending")
    }

    private fun activateGifSearchMode() {
        if (isGifSearchMode) return
        isGifSearchMode = true

        val density = resources.displayMetrics.density

        // Hide number row, suggestions and all AI subpanels
        hideNonKeyboardOverlays()

        // Hide categories scroll to give maximum room to GIF search results
        gifCategoriesScroll?.visibility = View.GONE

        // Make GIF container compact so QWERTY keyboard fits below
        val lp = gifContainer?.layoutParams
        if (lp != null) {
            lp.height = (125 * density).toInt()
            gifContainer?.layoutParams = lp
        }

        // Show QWERTY keyboard view below GIF container
        keyboardView?.visibility = View.VISIBLE
        keyboardView?.keyboard = qwertyKeyboard
        keyboardView?.invalidate()

        gifSearchInput?.isFocusableInTouchMode = true
        gifSearchInput?.requestFocus()
    }

    private fun deactivateGifSearchMode() {
        if (!isGifSearchMode) return
        isGifSearchMode = false

        val density = resources.displayMetrics.density

        val lp = gifContainer?.layoutParams
        if (lp != null) {
            lp.height = (265 * density).toInt()
            gifContainer?.layoutParams = lp
        }

        gifCategoriesScroll?.visibility = View.VISIBLE
        gifSearchInput?.text?.clear()
        gifSearchInput?.clearFocus()
    }

    private fun loadGifCategories() {
        val container = gifCategoriesContainer ?: return
        container.removeAllViews()
        val density = resources.displayMetrics.density

        for (cat in GifManager.CATEGORIES) {
            val chip = TextView(this).apply {
                text = cat
                textSize = 12f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14f * density
                    setColor(Color.parseColor("#262A30"))
                }
                setPadding((12 * density).toInt(), (4 * density).toInt(), (12 * density).toInt(), (4 * density).toInt())
                isClickable = true
                isFocusable = false
                setOnClickListener {
                    playKeyFeedback()
                    loadGifGrid(cat)
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = (6 * density).toInt()
            }
            container.addView(chip, lp)
        }
    }

    private fun loadGifGrid(queryOrCat: String) {
        val container = gifGridContainer ?: return
        val density = resources.displayMetrics.density
        gifSearchJob?.cancel()

        // Show immediate cached, recent, favorite or curated items first
        val initialItems = GifManager.getImmediateGifs(this@MyKeyboardService, queryOrCat)
        container.removeAllViews()
        if (initialItems.isNotEmpty()) {
            renderGifCardsIntoGrid(initialItems, container, density)
        } else {
            val emptyTv = TextView(this).apply {
                text = "Searching GIFs for \"$queryOrCat\"..."
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(currentTheme.toolbarTextColor ?: Color.parseColor("#929AA8"))
                setPadding(0, (24 * density).toInt(), 0, (24 * density).toInt())
            }
            container.addView(emptyTv)
        }

        // Asynchronously query Tenor API online with debounce while typing
        gifSearchJob = serviceScope.launch {
            if (isGifSearchMode && queryOrCat != "Trending") {
                kotlinx.coroutines.delay(220L)
            }
            val freshItems = withContext(Dispatchers.IO) {
                GifManager.fetchGifs(this@MyKeyboardService, queryOrCat)
            }
            if (freshItems.isNotEmpty()) {
                if (freshItems != initialItems) {
                    container.removeAllViews()
                    renderGifCardsIntoGrid(freshItems, container, density)
                }
            } else if (initialItems.isEmpty()) {
                container.removeAllViews()
                val noResTv = TextView(this@MyKeyboardService).apply {
                    text = "No matching GIFs found"
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(currentTheme.toolbarTextColor ?: Color.parseColor("#929AA8"))
                    setPadding(0, (24 * density).toInt(), 0, (24 * density).toInt())
                }
                container.addView(noResTv)
            }
        }
    }

    private fun renderGifCardsIntoGrid(items: List<GifItem>, container: LinearLayout, density: Float) {
        for (i in items.indices step 2) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (76 * density).toInt()
                ).apply {
                    bottomMargin = (6 * density).toInt()
                }
            }

            val item1 = items[i]
            val card1 = createGifCard(item1, density)
            val lp1 = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = (3 * density).toInt()
            }
            row.addView(card1, lp1)

            if (i + 1 < items.size) {
                val item2 = items[i + 1]
                val card2 = createGifCard(item2, density)
                val lp2 = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = (3 * density).toInt()
                }
                row.addView(card2, lp2)
            } else {
                val dummy = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                }
                row.addView(dummy)
            }

            container.addView(row)
        }
    }

    private fun createGifCard(item: GifItem, density: Float): View {
        return FrameLayout(this).apply {
            background = ContextCompat.getDrawable(this@MyKeyboardService, R.drawable.bg_gif_placeholder)
            clipToOutline = true
            isClickable = true
            isFocusable = false
            setOnClickListener {
                playKeyFeedback()
                commitGif(item)
            }

            val imageView = ImageView(this@MyKeyboardService).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            }
            addView(imageView)

            // Asynchronously load animated GIF preview with Coil
            val imageLoader = getImageLoader()
            val request = ImageRequest.Builder(this@MyKeyboardService)
                .data(item.previewUrl)
                .target(imageView)
                .crossfade(true)
                .placeholder(R.drawable.bg_gif_placeholder)
                .error(R.drawable.bg_gif_placeholder)
                .build()
            imageLoader.enqueue(request)
        }
    }

    private fun showNumPad() {
        deactivateEmojiSearchMode()
        deactivateGifSearchMode()
        emojiContainer?.visibility = View.GONE
        clipboardContainer?.visibility = View.GONE
        gifContainer?.visibility = View.GONE
        keyPreviewBubble?.visibility = View.GONE
        moreMenuContainer?.visibility = View.GONE
        keyboardView?.visibility = View.GONE
        hideNonKeyboardOverlays()
        numPadContainer?.visibility = View.VISIBLE
        animatePanelIn(numPadContainer)
        val theme = ThemeManager.getTheme(this)
        applyTheme(theme)
        iconNumpadToolbar?.setColorFilter(theme.accentColor)
    }

    private fun showEmojiKeyboard() {
        deactivateEmojiSearchMode()
        deactivateGifSearchMode()
        numPadContainer?.visibility = View.GONE
        clipboardContainer?.visibility = View.GONE
        gifContainer?.visibility = View.GONE
        keyPreviewBubble?.visibility = View.GONE
        moreMenuContainer?.visibility = View.GONE
        keyboardView?.visibility = View.GONE
        hideNonKeyboardOverlays()
        emojiContainer?.visibility = View.VISIBLE
        animatePanelIn(emojiContainer)

        val density = resources.displayMetrics.density
        val lp = emojiContainer?.layoutParams
        if (lp != null) {
            lp.height = (310 * density).toInt()
            emojiContainer?.layoutParams = lp
        }
        emojiBottomBar?.visibility = View.VISIBLE
        emojiCategoriesScroll?.visibility = View.VISIBLE
        emojiCategoriesContainer?.visibility = View.VISIBLE

        setupEmojiCategories()
        loadEmojiGrid(currentEmojiCategory)
    }

    private fun activateEmojiSearchMode() {
        if (isEmojiSearchMode) return
        isEmojiSearchMode = true

        val density = resources.displayMetrics.density

        // Hide number row, suggestions and all AI subpanels
        hideNonKeyboardOverlays()

        // Make emoji container compact so QWERTY keyboard fits below
        val lp = emojiContainer?.layoutParams
        if (lp != null) {
            lp.height = (115 * density).toInt()
            emojiContainer?.layoutParams = lp
        }

        emojiBottomBar?.visibility = View.GONE

        // Show QWERTY keyboard view below emoji search
        keyboardView?.visibility = View.VISIBLE
        keyboardView?.keyboard = qwertyKeyboard
        keyboardView?.invalidate()

        emojiSearchInput?.isFocusableInTouchMode = true
        emojiSearchInput?.requestFocus()
    }

    private fun deactivateEmojiSearchMode() {
        if (!isEmojiSearchMode) return
        isEmojiSearchMode = false

        val density = resources.displayMetrics.density

        val lp = emojiContainer?.layoutParams
        if (lp != null) {
            lp.height = (250 * density).toInt()
            emojiContainer?.layoutParams = lp
        }

        emojiBottomBar?.visibility = View.VISIBLE
        emojiCategoriesScroll?.visibility = View.VISIBLE
        emojiCategoriesContainer?.visibility = View.VISIBLE

        emojiSearchInput?.text?.clear()
        emojiSearchInput?.clearFocus()
    }

    private fun syncCurrentSystemClipboard() {
        try {
            val clip = clipboardManager?.primaryClip ?: return
            if (clip.itemCount <= 0) return
            val item = clip.getItemAt(0)
            val uri = item?.uri
            val desc = clip.description
            if (com.cleverkeyboard.app.security.SensitiveFieldGuard.isClipSensitive(desc)) return
            val isImageClip = desc != null && (0 until desc.mimeTypeCount).any { i ->
                desc.getMimeType(i).startsWith("image/", ignoreCase = true)
            }
            if (isImageClip && uri != null) {
                val isOwnCopy = uri.authority == "${packageName}.provider" ||
                    (System.currentTimeMillis() - lastInternalClipboardCopyMs < 1500L)
                if (!isOwnCopy) {
                    val label = desc?.label?.toString() ?: "Screenshot"
                    serviceScope.launch(Dispatchers.IO) {
                        val cachedUri = ScreenshotManager.cacheUriToFileProvider(this@MyKeyboardService, uri, "images")
                        ClipboardHistoryManager.addImageItem(this@MyKeyboardService, cachedUri, label)
                        withContext(Dispatchers.Main) {
                            if (clipboardContainer?.visibility == View.VISIBLE) {
                                populateClipboardList()
                            }
                        }
                    }
                }
            } else {
                val text = item?.coerceToText(this)?.toString()
                if (!text.isNullOrBlank()) {
                    val info = currentInputEditorInfo
                    if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isSensitiveField(info)) {
                        ClipboardHistoryManager.addItem(this, text)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun showClipboard() {
        if (com.cleverkeyboard.app.security.SensitiveFieldGuard.isSensitiveField(currentInputEditorInfo)) {
            showStatusBanner("🔒 Clipboard history is disabled in password/sensitive fields", 2000L)
            return
        }
        deactivateEmojiSearchMode()
        deactivateGifSearchMode()
        numPadContainer?.visibility = View.GONE
        emojiContainer?.visibility = View.GONE
        gifContainer?.visibility = View.GONE
        keyPreviewBubble?.visibility = View.GONE
        moreMenuContainer?.visibility = View.GONE
        keyboardView?.visibility = View.GONE
        hideNonKeyboardOverlays()
        clipboardContainer?.visibility = View.VISIBLE
        animatePanelIn(clipboardContainer)
        syncCurrentSystemClipboard()
        populateClipboardList()
        clipboardRefreshHandler.removeCallbacksAndMessages(null)
        clipboardRefreshHandler.postDelayed(clipboardRefreshRunnable, 1000L)
    }

    private fun showMoreMenu() {
        deactivateEmojiSearchMode()
        deactivateGifSearchMode()
        numPadContainer?.visibility = View.GONE
        emojiContainer?.visibility = View.GONE
        gifContainer?.visibility = View.GONE
        keyPreviewBubble?.visibility = View.GONE
        clipboardContainer?.visibility = View.GONE
        translateContainer?.visibility = View.GONE
        keyboardView?.visibility = View.GONE
        hideNonKeyboardOverlays()
        moreMenuContainer?.visibility = View.VISIBLE
        animatePanelIn(moreMenuContainer)
        populateMoreMenu()
    }

    // -------------------------------------------------------------------------
    // Helper Delete and Enter
    // -------------------------------------------------------------------------

    /**
     * Commits pending Gboard-style autocorrection (if confident) before inserting [separator],
     * or commits [separator] as-is. Returns the committed correction or null.
     */
    private fun commitAutoCorrectionWithSeparator(
        ic: android.view.inputmethod.InputConnection,
        word: String,
        separator: String
    ): String? {
        val activeLang = AutoCorrectManager.getActiveLanguage(this)
        val beforeContext = ic.getTextBeforeCursor(60, 0)?.toString() ?: ""
        val isTanglish = activeLang == AutoCorrectManager.LANG_TANG ||
            activeLang == AutoCorrectManager.LANG_TA ||
            AutoCorrectManager.isTanglishOrTamilContext(this, word, beforeContext)
        val allowed = AutoCorrectManager.isAutoCorrectEnabled(this) &&
            AutoCorrectManager.isAutoCorrectAllowed(currentInputEditorInfo) &&
            !isTanglish
        val isUndoneWord = undoneAutocorrectWord != null && word.equals(undoneAutocorrectWord, ignoreCase = true)

        val correction = if (allowed && word.isNotEmpty() && !isUndoneWord) {
            AutoCorrectManager.getCorrection(this, word)
        } else null

        if (correction != null && !correction.equals(word, ignoreCase = false)) {
            lastAutocorrectOriginal = word
            lastAutocorrectReplacement = correction
            lastAutocorrectTrailing = separator
            ic.deleteSurroundingText(word.length, 0)
            ic.commitText(correction + separator, 1)
            return correction
        } else {
            lastAutocorrectOriginal = null
            lastAutocorrectReplacement = null
            lastAutocorrectTrailing = " "
            if (separator.isNotEmpty()) {
                ic.commitText(separator, 1)
            }
            return null
        }
    }

    private fun handleDelete() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        justCommittedSuggestionWithSpace = false

        // Undo Autocorrect (Gboard behavior):
        // If a word was auto-corrected, tapping backspace reverts to original typed word!
        val orig = lastAutocorrectOriginal
        val repl = lastAutocorrectReplacement
        val trailing = lastAutocorrectTrailing
        if (selected.isNullOrEmpty() && orig != null && repl != null) {
            val before = ic.getTextBeforeCursor(maxOf(repl.length + 20, 100), 0)?.toString() ?: ""
            val replWithTrailing = "$repl$trailing"
            if (before.endsWith(replWithTrailing, ignoreCase = true)) {
                ic.deleteSurroundingText(replWithTrailing.length, 0)
                ic.commitText(orig, 1)
                lastAutocorrectOriginal = null
                lastAutocorrectReplacement = null
                lastAutocorrectTrailing = " "
                undoneAutocorrectWord = orig.lowercase()
                updateSuggestions()
                return
            } else if (before.endsWith(repl, ignoreCase = true)) {
                ic.deleteSurroundingText(repl.length, 0)
                ic.commitText(orig, 1)
                lastAutocorrectOriginal = null
                lastAutocorrectReplacement = null
                lastAutocorrectTrailing = " "
                undoneAutocorrectWord = orig.lowercase()
                updateSuggestions()
                return
            }
        }
        lastAutocorrectOriginal = null
        lastAutocorrectReplacement = null
        lastAutocorrectTrailing = " "

        if (selected.isNullOrEmpty()) {
            ic.deleteSurroundingText(1, 0)
        } else {
            ic.commitText("", 1)
        }
        updateSuggestions()

        if (!isShiftLocked && shouldAutoCapitalize(currentInputEditorInfo)) {
            val before = ic.getTextBeforeCursor(20, 0)?.toString() ?: ""
            val isSentenceStart = before.isBlank() || before.endsWith("\n") || Regex("[.?!]\\s+$").containsMatchIn(before)
            if (isSentenceStart) {
                setShiftState(shifted = true, auto = true)
            } else if (isAutoCapitalized) {
                setShiftState(shifted = false, auto = false)
            }
        }
    }

    private fun updateEnterKeyAction(info: EditorInfo?) {
        val iconType = EnterActionResolver.resolveIconType(info)
        keyboardView?.enterIconType = iconType
        keyboardView?.isActionSearch = (iconType == EnterIconType.SEARCH)
        keyboardView?.invalidate()
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val isExplicitShift = isShifted && !isAutoCapitalized
        justCommittedSuggestionWithSpace = false

        // Autocorrect active word right before Send / Newline just like Gboard & learn final word into vocabulary
        val currentWord = getCurrentWordFromInput()
        var enterCorrection: String? = null
        if (currentWord.isNotEmpty()) {
            enterCorrection = commitAutoCorrectionWithSeparator(ic, currentWord, "")
            val activeLang = AutoCorrectManager.getActiveLanguage(this)
            com.cleverkeyboard.app.intelligence.CleverIntelligenceEngine.getInstance(this)
                .onWordCommitted(enterCorrection ?: currentWord, activeLang, info)
        }

        val decision = EnterActionResolver.resolveDecision(info, isExplicitShift)
        when (decision) {
            EnterDecision.NEWLINE -> {
                ic.commitText("\n", 1)
                if (enterCorrection != null) {
                    lastAutocorrectOriginal = currentWord
                    lastAutocorrectReplacement = enterCorrection
                    lastAutocorrectTrailing = "\n"
                }
                if (!isShiftLocked) {
                    setShiftState(shifted = false, auto = false)
                }
            }

            EnterDecision.EDITOR_ACTION -> {
                val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
                var handled = sendDefaultEditorAction(true)
                if (!handled && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                    handled = ic.performEditorAction(action)
                }
                if (!handled) {
                    val inputType = info?.inputType ?: 0
                    val isMultiLine = (inputType and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0 ||
                        (inputType and EditorInfo.TYPE_TEXT_FLAG_IME_MULTI_LINE) != 0
                    if (isMultiLine) {
                        ic.commitText("\n", 1)
                    } else {
                        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                    }
                }
                lastAutocorrectOriginal = null
                lastAutocorrectReplacement = null
            }

            EnterDecision.KEY_EVENT_ENTER -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                lastAutocorrectOriginal = null
                lastAutocorrectReplacement = null
            }
        }

        undoneAutocorrectWord = null
        updateSuggestions()

        if (shouldAutoCapitalize(info)) {
            val textBefore = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
            val needsCapital = textBefore.isBlank() || textBefore.endsWith("\n") || Regex("[.?!]\\s+$").containsMatchIn(textBefore)
            setShiftState(shifted = needsCapital, auto = needsCapital)
        }
    }

    // -------------------------------------------------------------------------
    // NumPad Implementation
    // -------------------------------------------------------------------------

    private fun setupNumPad(view: View) {
        val numKeys = listOf(
            R.id.num_key_1 to "1",
            R.id.num_key_2 to "2",
            R.id.num_key_3 to "3",
            R.id.num_key_4 to "4",
            R.id.num_key_5 to "5",
            R.id.num_key_6 to "6",
            R.id.num_key_7 to "7",
            R.id.num_key_8 to "8",
            R.id.num_key_9 to "9",
            R.id.num_key_0 to "0",
            R.id.num_key_plus to "+",
            R.id.num_key_minus to "-",
            R.id.num_key_mul to "*",
            R.id.num_key_div to "/",
            R.id.num_key_percent to "%",
            R.id.num_key_space to " ",
            R.id.num_key_comma to ",",
            R.id.num_key_equal to "=",
            R.id.num_key_dot to "."
        )

        for ((id, char) in numKeys) {
            val btn = view.findViewById<View>(id) ?: continue
            btn.setOnClickListener {
                playKeyFeedback()
                currentInputConnection?.commitText(char, 1)
                updateSuggestions()
            }
            if (char == "0") {
                btn.setOnLongClickListener {
                    playKeyFeedback()
                    currentInputConnection?.commitText("+", 1)
                    true
                }
            }
        }

        val numBackspace = view.findViewById<View>(R.id.num_key_backspace)
        numBackspace?.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    isHoldingPanelDelete = true
                    playKeyFeedback()
                    handleDelete()
                    repeatedDeleteHandler.removeCallbacks(repeatedDeleteRunnable)
                    repeatedDeleteHandler.postDelayed(repeatedDeleteRunnable, 380L)
                    v.isPressed = true
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isHoldingPanelDelete = false
                    repeatedDeleteHandler.removeCallbacks(repeatedDeleteRunnable)
                    v.isPressed = false
                    v.performClick()
                    true
                }
                else -> false
            }
        }

        view.findViewById<View>(R.id.num_key_abc)?.setOnClickListener {
            playKeyFeedback()
            showQwertyKeyboard()
        }

        view.findViewById<View>(R.id.num_key_sym)?.setOnClickListener {
            playKeyFeedback()
            numPadContainer?.visibility = View.GONE
            keyboardView?.visibility = View.VISIBLE
            suggestionScrollView?.visibility = View.VISIBLE
            suggestionBarContainer?.visibility = View.VISIBLE
            keyboardView?.keyboard = symbolsKeyboard
            numberRowContainer?.visibility = View.GONE
            isShifted = false
            isShiftLocked = false
            keyboardView?.isShifted = false
            keyboardView?.isShiftLocked = false
            val theme = ThemeManager.getTheme(this)
            val gboardIconTint = theme.toolbarTextColor ?: when {
                theme.id.contains("apple", ignoreCase = true) -> Color.parseColor("#1C1C1E")
                !theme.photoPath.isNullOrBlank() -> Color.WHITE
                isColorLight(theme.keyboardBgColor) -> Color.parseColor("#5F6368")
                else -> Color.parseColor("#BDC1C6")
            }
            iconNumpadToolbar?.setColorFilter(gboardIconTint)
            keyboardView?.invalidate()
            keyboardRoot?.requestLayout()
        }

        view.findViewById<View>(R.id.num_key_enter)?.setOnClickListener {
            playKeyFeedback()
            handleEnter()
        }
    }

    // -------------------------------------------------------------------------
    // Emoji Keyboard Implementation
    // -------------------------------------------------------------------------

    private fun setupEmojiKeyboard(view: View) {
        emojiGrid = view.findViewById(R.id.emoji_grid)
        emojiCategoriesContainer = view.findViewById(R.id.emoji_categories_container)
        emojiCategoriesScroll = view.findViewById(R.id.emoji_categories_scroll)
        emojiSearchInput = view.findViewById(R.id.emoji_search_input)
        emojiBottomBar = view.findViewById(R.id.emoji_bottom_bar)

        val clearSearchBtn = view.findViewById<ImageView>(R.id.btn_emoji_clear_search)
        clearSearchBtn?.setOnClickListener {
            playKeyFeedback()
            emojiSearchInput?.text?.clear()
            loadEmojiGrid(currentEmojiCategory)
        }

        emojiSearchInput?.setOnClickListener {
            activateEmojiSearchMode()
        }

        emojiSearchInput?.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                activateEmojiSearchMode()
            }
        }

        emojiSearchInput?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString()?.trim() ?: ""
                clearSearchBtn?.visibility = if (query.isNotEmpty()) View.VISIBLE else View.GONE
                if (query.isNotEmpty()) {
                    emojiCategoriesScroll?.visibility = View.GONE
                    val searchResults = EmojiManager.searchEmojis(query)
                    renderEmojisInGrid(searchResults)
                } else {
                    if (!isEmojiSearchMode) {
                        emojiCategoriesScroll?.visibility = View.VISIBLE
                    }
                    loadEmojiGrid(currentEmojiCategory)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        view.findViewById<View>(R.id.btn_emoji_back_abc)?.setOnClickListener {
            playKeyFeedback()
            showQwertyKeyboard()
        }

        view.findViewById<Button>(R.id.btn_emoji_space)?.setOnClickListener {
            playKeyFeedback()
            currentInputConnection?.commitText(" ", 1)
        }

        val emojiBackspace = view.findViewById<View>(R.id.btn_emoji_backspace)
        emojiBackspace?.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    isHoldingPanelDelete = true
                    playKeyFeedback()
                    handleDelete()
                    repeatedDeleteHandler.removeCallbacks(repeatedDeleteRunnable)
                    repeatedDeleteHandler.postDelayed(repeatedDeleteRunnable, 380L)
                    v.isPressed = true
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isHoldingPanelDelete = false
                    repeatedDeleteHandler.removeCallbacks(repeatedDeleteRunnable)
                    v.isPressed = false
                    v.performClick()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupEmojiCategories() {
        val container = emojiCategoriesContainer ?: return
        container.removeAllViews()
        val density = resources.displayMetrics.density

        EmojiManager.CATEGORIES.forEachIndexed { index, catName ->
            val tab = TextView(this).apply {
                text = catName
                textSize = 12f
                setTextColor(if (index == currentEmojiCategory) Color.WHITE else Color.parseColor("#888888"))
                setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
                background = if (index == currentEmojiCategory) {
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 12f * density
                        setColor(Color.parseColor("#333338"))
                    }
                } else null
                isClickable = true
                isFocusable = false
                setOnClickListener {
                    currentEmojiCategory = index
                    setupEmojiCategories()
                    loadEmojiGrid(index)
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = (6 * density).toInt()
            }
            container.addView(tab, lp)
        }
    }

    private fun loadEmojiGrid(categoryIndex: Int) {
        val emojis = EmojiManager.getEmojisForCategory(this, categoryIndex)
        renderEmojisInGrid(emojis)
    }

    private fun renderEmojisInGrid(emojis: List<String>) {
        val grid = emojiGrid ?: return
        grid.removeAllViews()
        val density = resources.displayMetrics.density

        for (emoji in emojis) {
            val tv = TextView(this).apply {
                text = emoji
                textSize = 23f
                gravity = Gravity.CENTER
                setPadding((2 * density).toInt(), (2 * density).toInt(), (2 * density).toInt(), (2 * density).toInt())
                isClickable = true
                isFocusable = false
                setOnClickListener {
                    playKeyFeedback()
                    currentInputConnection?.commitText(emoji, 1)
                    EmojiManager.addRecentEmoji(this@MyKeyboardService, emoji)
                }
            }
            val param = GridLayout.LayoutParams().apply {
                width = 0
                height = (38 * density).toInt()
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            }
            grid.addView(tv, param)
        }
    }

    // -------------------------------------------------------------------------
    // Clipboard Implementation
    // -------------------------------------------------------------------------

    private fun setupClipboard(view: View) {
        clipboardItemsContainer = view.findViewById(R.id.clipboard_items_container)
        clipboardEmptyView = view.findViewById(R.id.clipboard_empty_view)
        clipboardScrollView = view.findViewById(R.id.clipboard_scroll_view)

        // Manual Gallery Picker Button (direct fallback for any image selection)
        view.findViewById<Button>(R.id.btn_clipboard_pick_gallery)?.setOnClickListener {
            playKeyFeedback()
            MediaHelperActivity.launchGalleryPicker(this)
        }

        view.findViewById<Button>(R.id.btn_clipboard_clear_all)?.setOnClickListener {
            playKeyFeedback()
            val now = System.currentTimeMillis()
            if (now - lastClearAllClickTime < 3000L) {
                ClipboardHistoryManager.clearAll(this)
                populateClipboardList()
                Toast.makeText(this, "Cleared unpinned items (Pinned kept 📌)", Toast.LENGTH_SHORT).show()
                lastClearAllClickTime = 0L
            } else {
                lastClearAllClickTime = now
                Toast.makeText(this, "Tap Clear again to confirm", Toast.LENGTH_SHORT).show()
            }
        }

        view.findViewById<View>(R.id.btn_clipboard_close)?.setOnClickListener {
            playKeyFeedback()
            showQwertyKeyboard()
        }
    }

    private fun loadClipboardThumbnailAsync(imageView: ImageView, mediaUri: Uri?, fallbackUri: Uri, targetSizePx: Int) {
        serviceScope.launch(Dispatchers.IO) {
            var bmp: Bitmap? = null
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && mediaUri != null && mediaUri.authority == "media") {
                    bmp = contentResolver.loadThumbnail(mediaUri, Size(targetSizePx, targetSizePx), null)
                }
            } catch (_: Exception) {}

            if (bmp == null) {
                bmp = ImageUtils.decodeSampledBitmapFromUri(this@MyKeyboardService, fallbackUri, targetSizePx, targetSizePx)
            }
            if (bmp == null && mediaUri != null && mediaUri != fallbackUri) {
                bmp = ImageUtils.decodeSampledBitmapFromUri(this@MyKeyboardService, mediaUri, targetSizePx, targetSizePx)
            }

            if (bmp != null) {
                withContext(Dispatchers.Main) {
                    imageView.setImageBitmap(bmp)
                }
            }
        }
    }

    private fun populateClipboardList() {
        val container = clipboardItemsContainer ?: return
        val density = resources.displayMetrics.density
        val generation = ++clipboardPopulateGeneration

        serviceScope.launch(Dispatchers.IO) {
            val hasPermission = ScreenshotManager.hasMediaPermission(this@MyKeyboardService)
            val screenshots = ScreenshotManager.getRecentScreenshots(
                this@MyKeyboardService,
                maxSeconds = ScreenshotManager.EXPIRY_SECONDS
            )
            val allItems = ClipboardHistoryManager.getItems(this@MyKeyboardService)
            val screenshotUriSet = screenshots.flatMap { listOfNotNull(it.uri?.toString(), it.shareableUri?.toString()) }.toSet()
            // Avoid duplicating a screenshot that is already displayed in RECENT SCREENSHOTS right above
            val imageItems = allItems.filter { it.isImage && (it.uriString !in screenshotUriSet || it.isPinned) }
            val textItems = allItems.filter { !it.isImage }

            withContext(Dispatchers.Main) {
                if (generation != clipboardPopulateGeneration) return@withContext
                container.removeAllViews()
                screenshotCountdownEntries.clear()

                val hasAnyContent = screenshots.isNotEmpty() || imageItems.isNotEmpty() || textItems.isNotEmpty()

                if (!hasAnyContent && hasPermission) {
                    clipboardEmptyView?.visibility = View.VISIBLE
                    clipboardScrollView?.visibility = View.GONE
                    return@withContext
                }

                clipboardEmptyView?.visibility = View.GONE
                clipboardScrollView?.visibility = View.VISIBLE

                val isPhoto = !currentTheme.photoPath.isNullOrBlank()
                val isLightTheme = !isPhoto && isColorLight(currentTheme.keyboardBgColor)
                val clipCardBg = if (isLightTheme) currentTheme.keyBgColor else Color.parseColor("#20242D")
                val clipCardStroke = if (isLightTheme) Color.parseColor("#CBD5E1") else Color.parseColor("#343943")
                val clipTextPrimary = if (isLightTheme) currentTheme.keyTextColor else Color.parseColor("#F2F5FA")
                val clipTextSecondary = currentTheme.toolbarTextColor ?: if (isLightTheme) Color.parseColor("#64748B") else Color.parseColor("#929AA8")
                val clipAccent = currentTheme.accentColor

                // 1. Permission Notice Banner (if media permission is not yet granted)
                if (!hasPermission) {
                    val bannerCard = LinearLayout(this@MyKeyboardService).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 10f * density
                            setColor(clipCardBg)
                            setStroke((1 * density).toInt(), clipCardStroke)
                        }
                        setPadding((12 * density).toInt(), (10 * density).toInt(), (12 * density).toInt(), (10 * density).toInt())
                        val lp = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = (10 * density).toInt()
                        }
                        layoutParams = lp
                    }

                    val iconTv = TextView(this@MyKeyboardService).apply {
                        text = "📸"
                        textSize = 20f
                        setPadding(0, 0, (10 * density).toInt(), 0)
                    }

                    val textCol = LinearLayout(this@MyKeyboardService).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val bannerTitle = TextView(this@MyKeyboardService).apply {
                        text = "Enable Screenshot Auto-Detect"
                        textSize = 12.5f
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(clipTextPrimary)
                    }

                    val bannerSub = TextView(this@MyKeyboardService).apply {
                        text = "Detects screenshots for 2 minutes for 1-tap pasting. 100% on-device."
                        textSize = 10.5f
                        setTextColor(clipTextSecondary)
                    }

                    textCol.addView(bannerTitle)
                    textCol.addView(bannerSub)

                    val grantBtn = Button(this@MyKeyboardService).apply {
                        text = "Enable"
                        textSize = 11f
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(if (isColorLight(clipAccent)) Color.parseColor("#17191F") else Color.WHITE)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 8f * density
                            setColor(clipAccent)
                        }
                        setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            (32 * density).toInt()
                        )
                        setOnClickListener {
                            playKeyFeedback()
                            MediaHelperActivity.requestMediaPermission(this@MyKeyboardService)
                        }
                    }

                    bannerCard.addView(iconTv)
                    bannerCard.addView(textCol)
                    bannerCard.addView(grantBtn)
                    container.addView(bannerCard)
                }

                // 2. SECTION: RECENT SCREENSHOTS (2-MINUTE TTL)
                if (screenshots.isNotEmpty()) {
                    val sectionHeader = createClipboardSectionHeader("📸 RECENT SCREENSHOTS (Tap to insert)", density)
                    container.addView(sectionHeader)

                    for (shot in screenshots) {
                        val shotUri = shot.shareableUri ?: shot.uri ?: continue
                        val onInsertShot: () -> Unit = {
                            playKeyFeedback()
                            commitScreenshot(shotUri, fallbackUri = shot.uri, closeClipboardAfter = true)
                        }

                        val card = LinearLayout(this@MyKeyboardService).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            isClickable = true
                            isFocusable = false
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 10f * density
                                setColor(clipCardBg)
                                setStroke((1 * density).toInt(), clipCardStroke)
                            }
                            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
                            val lp = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                bottomMargin = (6 * density).toInt()
                            }
                            layoutParams = lp
                            setOnClickListener { onInsertShot() }
                        }

                        // Thumbnail
                        val thumb = ImageView(this@MyKeyboardService).apply {
                            val s = (44 * density).toInt()
                            layoutParams = LinearLayout.LayoutParams(s, s).apply {
                                marginEnd = (10 * density).toInt()
                            }
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            clipToOutline = true
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 6f * density
                                setColor(Color.parseColor("#292D36"))
                            }
                        }
                        loadClipboardThumbnailAsync(thumb, shot.uri, shotUri, 120)

                        // Metadata Column
                        val textCol = LinearLayout(this@MyKeyboardService).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }

                        val titleTv = TextView(this@MyKeyboardService).apply {
                            text = shot.displayName
                            textSize = 12.5f
                            setTypeface(typeface, Typeface.BOLD)
                            setTextColor(clipTextPrimary)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }

                        val timeTv = TextView(this@MyKeyboardService).apply {
                            text = "${shot.getFormattedTime()} • Expires in ${shot.getRemainingSeconds()}s"
                            textSize = 10f
                            setTextColor(clipAccent)
                        }
                        screenshotCountdownEntries.add(timeTv to shot.dateAddedMs)

                        textCol.addView(titleTv)
                        textCol.addView(timeTv)

                        // 1-Tap Insert Button
                        val insertBtn = Button(this@MyKeyboardService).apply {
                            text = "Insert ↵"
                            textSize = 11f
                            setTypeface(typeface, Typeface.BOLD)
                            setTextColor(if (isColorLight(clipAccent)) Color.parseColor("#17191F") else Color.WHITE)
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 8f * density
                                setColor(clipAccent)
                            }
                            setPadding((10 * density).toInt(), (2 * density).toInt(), (10 * density).toInt(), (2 * density).toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                (30 * density).toInt()
                            ).apply {
                                marginEnd = (6 * density).toInt()
                            }
                            setOnClickListener { onInsertShot() }
                        }

                        card.addView(thumb)
                        card.addView(textCol)
                        card.addView(insertBtn)
                        container.addView(card)
                    }
                }

                // 3. SECTION: RECENT IMAGES
                if (imageItems.isNotEmpty()) {
                    val sectionHeader = createClipboardSectionHeader("🖼️ RECENT IMAGES (Tap to insert)", density)
                    container.addView(sectionHeader)

                    for (item in imageItems) {
                        val itemUriStr = item.uriString ?: continue
                        val itemUri = Uri.parse(itemUriStr)
                        val onInsertImage: () -> Unit = {
                            playKeyFeedback()
                            commitScreenshot(itemUri, fallbackUri = null, closeClipboardAfter = true)
                        }

                        val card = LinearLayout(this@MyKeyboardService).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            isClickable = true
                            isFocusable = false
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 10f * density
                                setColor(clipCardBg)
                                setStroke((1 * density).toInt(), clipCardStroke)
                            }
                            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
                            val lp = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                bottomMargin = (6 * density).toInt()
                            }
                            layoutParams = lp
                            setOnClickListener { onInsertImage() }
                        }

                        val thumb = ImageView(this@MyKeyboardService).apply {
                            val s = (40 * density).toInt()
                            layoutParams = LinearLayout.LayoutParams(s, s).apply {
                                marginEnd = (10 * density).toInt()
                            }
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            clipToOutline = true
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 6f * density
                                setColor(Color.parseColor("#292D36"))
                            }
                        }
                        loadClipboardThumbnailAsync(thumb, itemUri, itemUri, 100)

                        val textCol = LinearLayout(this@MyKeyboardService).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }

                        val titleTv = TextView(this@MyKeyboardService).apply {
                            text = item.text.ifBlank { "Image" }
                            textSize = 12.5f
                            setTypeface(typeface, Typeface.BOLD)
                            setTextColor(clipTextPrimary)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }

                        val timeTv = TextView(this@MyKeyboardService).apply {
                            text = ClipboardHistoryManager.formatRelativeTime(item.timestamp)
                            textSize = 10f
                            setTextColor(clipTextSecondary)
                        }

                        textCol.addView(titleTv)
                        textCol.addView(timeTv)

                        val insertBtn = Button(this@MyKeyboardService).apply {
                            text = "Insert ↵"
                            textSize = 11f
                            setTypeface(typeface, Typeface.BOLD)
                            setTextColor(if (isColorLight(clipAccent)) Color.parseColor("#17191F") else Color.WHITE)
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 8f * density
                                setColor(clipAccent)
                            }
                            setPadding((10 * density).toInt(), (2 * density).toInt(), (10 * density).toInt(), (2 * density).toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                (30 * density).toInt()
                            ).apply {
                                marginEnd = (4 * density).toInt()
                            }
                            setOnClickListener { onInsertImage() }
                        }

                        val pinBtn = TextView(this@MyKeyboardService).apply {
                            text = if (item.isPinned) "📌" else "📍"
                            textSize = 15f
                            setPadding((6 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
                            isClickable = true
                            setOnClickListener {
                                playKeyFeedback()
                                serviceScope.launch(Dispatchers.IO) {
                                    if (!item.isPinned) {
                                        // Copy into persistent images folder before pinning so 120s screenshot cleaner never removes it
                                        val persistentUri = ScreenshotManager.cacheUriToFileProvider(this@MyKeyboardService, itemUri, "images")
                                        ClipboardHistoryManager.updateItemUriAndPin(this@MyKeyboardService, item.id, persistentUri.toString())
                                    } else {
                                        ClipboardHistoryManager.togglePin(this@MyKeyboardService, item.id)
                                    }
                                    withContext(Dispatchers.Main) {
                                        populateClipboardList()
                                    }
                                }
                            }
                        }

                        val delBtn = TextView(this@MyKeyboardService).apply {
                            text = "✕"
                            textSize = 14f
                            setTextColor(Color.parseColor("#FF6B6B"))
                            setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
                            isClickable = true
                            setOnClickListener {
                                playKeyFeedback()
                                ClipboardHistoryManager.deleteItem(this@MyKeyboardService, item.id)
                                populateClipboardList()
                            }
                        }

                        card.addView(thumb)
                        card.addView(textCol)
                        card.addView(insertBtn)
                        card.addView(pinBtn)
                        card.addView(delBtn)
                        container.addView(card)
                    }
                }

                // 4. SECTION: RECENT TEXT
                if (textItems.isNotEmpty()) {
                    val sectionHeader = createClipboardSectionHeader("📋 RECENT TEXT", density)
                    container.addView(sectionHeader)

                    for (item in textItems) {
                        val card = LinearLayout(this@MyKeyboardService).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 10f * density
                                setColor(clipCardBg)
                                setStroke((1 * density).toInt(), clipCardStroke)
                            }
                            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
                            isClickable = true
                            isFocusable = false
                            setOnClickListener {
                                playKeyFeedback()
                                currentInputConnection?.commitText(item.text, 1)
                                Toast.makeText(this@MyKeyboardService, "Pasted!", Toast.LENGTH_SHORT).show()
                            }
                            setOnLongClickListener {
                                playKeyFeedback()
                                ClipboardHistoryManager.togglePin(this@MyKeyboardService, item.id)
                                populateClipboardList()
                                val msg = if (!item.isPinned) "Pinned to top 📌" else "Unpinned"
                                Toast.makeText(this@MyKeyboardService, msg, Toast.LENGTH_SHORT).show()
                                true
                            }
                            val lp = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                bottomMargin = (6 * density).toInt()
                            }
                            layoutParams = lp
                        }

                        val contentLayout = LinearLayout(this@MyKeyboardService).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }

                        val metaRow = LinearLayout(this@MyKeyboardService).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }

                        val timeTv = TextView(this@MyKeyboardService).apply {
                            text = ClipboardHistoryManager.formatRelativeTime(item.timestamp)
                            textSize = 10f
                            setTextColor(clipTextSecondary)
                        }
                        metaRow.addView(timeTv)

                        if (item.isSensitive) {
                            val sensitiveBadgeTv = TextView(this@MyKeyboardService).apply {
                                text = "  ${ClipboardHistoryManager.formatSensitiveBadge(item.timestamp)}"
                                textSize = 10f
                                setTextColor(Color.parseColor("#FFA726"))
                            }
                            metaRow.addView(sensitiveBadgeTv)
                        }

                        if (item.isPinned) {
                            val pinBadgeTv = TextView(this@MyKeyboardService).apply {
                                text = "  📌 Pinned"
                                textSize = 10f
                                setTextColor(clipAccent)
                            }
                            metaRow.addView(pinBadgeTv)
                        }

                        val textTv = TextView(this@MyKeyboardService).apply {
                            text = item.text
                            textSize = 13f
                            setTextColor(clipTextPrimary)
                            maxLines = 2
                            ellipsize = TextUtils.TruncateAt.END
                        }

                        contentLayout.addView(metaRow)
                        contentLayout.addView(textTv)
                        card.addView(contentLayout)

                        // Pin Button
                        val pinBtn = TextView(this@MyKeyboardService).apply {
                            text = if (item.isPinned) "📌" else "📍"
                            textSize = 16f
                            setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
                            isClickable = true
                            setOnClickListener {
                                playKeyFeedback()
                                ClipboardHistoryManager.togglePin(this@MyKeyboardService, item.id)
                                populateClipboardList()
                            }
                        }
                        card.addView(pinBtn)

                        // Delete Button
                        val delBtn = TextView(this@MyKeyboardService).apply {
                            text = "✕"
                            textSize = 14f
                            setTextColor(Color.parseColor("#FF6B6B"))
                            setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
                            isClickable = true
                            setOnClickListener {
                                playKeyFeedback()
                                ClipboardHistoryManager.deleteItem(this@MyKeyboardService, item.id)
                                populateClipboardList()
                            }
                        }
                        card.addView(delBtn)
                        container.addView(card)
                    }
        }
            }
        }
    }

    private fun createClipboardSectionHeader(title: String, density: Float): TextView {
        return TextView(this).apply {
            text = title
            textSize = 10.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(currentTheme.accentColor)
            setPadding((4 * density).toInt(), (8 * density).toInt(), 0, (4 * density).toInt())
        }
    }

    // -------------------------------------------------------------------------
    // More Menu Implementation (Gboard 2-Column Cards matching Screenshot)
    // -------------------------------------------------------------------------

    private fun setupMoreMenu(view: View) {
        view.findViewById<View>(R.id.btn_more_menu_close)?.setOnClickListener {
            playKeyFeedback()
            showQwertyKeyboard()
        }
        view.findViewById<View>(R.id.btn_more_menu_settings)?.setOnClickListener {
            playKeyFeedback()
            openSettingsActivity()
        }
    }

    private fun populateMoreMenu() {
        val gridContainer = keyboardRoot?.findViewById<LinearLayout>(R.id.more_grid_container) ?: return
        val subpanel = keyboardRoot?.findViewById<LinearLayout>(R.id.more_subpanel_container) ?: return
        gridContainer.removeAllViews()
        subpanel.visibility = View.GONE
        subpanel.removeAllViews()

        val density = resources.displayMetrics.density

        // Extension Modules (12 distinct tools not already on the top toolbar)
        val modules = listOf(
            ExtensionModule("Fix Grammar", R.drawable.ic_grammar) {
                showQwertyKeyboard()
                val text = getTargetText() ?: return@ExtensionModule
                runFixGrammarAction(text)
            },
            ExtensionModule("AI Reply", R.drawable.ic_reply) { showToneSelector("REPLY") },
            ExtensionModule("AI Continue", R.drawable.ic_next) {
                showQwertyKeyboard()
                val text = getTargetText() ?: return@ExtensionModule
                if (!com.cleverkeyboard.app.security.SensitiveFieldGuard.isAiAllowed(currentInputEditorInfo)) {
                    showStatusBanner("🔒 AI is disabled in password/sensitive fields", 2000L)
                    return@ExtensionModule
                }
                val apiKey = ApiKeyManager.getApiKey(this)
                if (apiKey.isNullOrBlank()) {
                    val completions = com.cleverkeyboard.app.intelligence.SentenceCompletionEngine
                        .getInstance(this)
                        .findSentenceCompletions(text)
                    if (completions.isNotEmpty()) {
                        val pairs = completions.map { Pair(it, it) }
                        displaySubOptions("Continue:", pairs) { chosen ->
                            val ic = currentInputConnection ?: return@displaySubOptions
                            val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
                            val prefix = if (before.isNotEmpty() && !before.endsWith(" ") && !chosen.startsWith(" ")) " " else ""
                            ic.commitText("$prefix$chosen", 1)
                            showStatusBanner("✓ Continuation inserted", 1800L)
                        }
                    } else {
                        checkOrPromptApiKey("Add Gemini API Key for open-ended AI Continue")
                    }
                    return@ExtensionModule
                }
                showStatusBanner("✨ Continuing text...", 0L)
                serviceScope.launch(Dispatchers.IO) {
                    val res = aiService.aiContinue(text, apiKey)
                    val continuation = res.getOrNull()?.trim() ?: ""
                    withContext(Dispatchers.Main) {
                        mainHandler.removeCallbacks(hideLoadingRunnable)
                        aiLoadingContainer?.visibility = View.GONE
                        if (continuation.isNotBlank()) {
                            val ic = currentInputConnection
                            val before = ic?.getTextBeforeCursor(2, 0)?.toString() ?: ""
                            val prefix = if (before.isNotEmpty() && !before.endsWith(" ") && !continuation.startsWith(" ")) " " else ""
                            ic?.commitText("$prefix$continuation", 1)
                            showStatusBanner("✓ Continuation inserted", 1800L)
                        } else {
                            showStatusBanner("⚠️ ${res.exceptionOrNull()?.message ?: "Could not continue text"}", 2500L)
                        }
                    }
                }
            },
            ExtensionModule("Prompt Generator", R.drawable.ic_prompt) {
                showQwertyKeyboard()
                generatePromptFromInput()
            },
            ExtensionModule("Short / Long", R.drawable.ic_short_long) {
                showQwertyKeyboard()
                showLengthOptions()
            },
            ExtensionModule("GIF", R.drawable.ic_gif) { showGifKeyboard() },
            ExtensionModule("Dictionary", R.drawable.ic_search) { showDictionarySubpanel(subpanel) },
            ExtensionModule("Cursor & Edit", R.drawable.ic_cursor) { showCursorSubpanel(subpanel) },
            ExtensionModule("Languages", R.drawable.ic_globe) { showLanguageSubpanel(subpanel) },
            ExtensionModule("Quick Themes", R.drawable.ic_palette) { showThemesSubpanel(subpanel) },
            ExtensionModule("One-Handed", R.drawable.ic_one_handed) { toggleOneHanded() },
            ExtensionModule("My Wallpaper", R.drawable.ic_wallpaper) { openWallpaperStudio() }
        )

        for (i in modules.indices step 2) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (6 * density).toInt()
                }
            }
            val mod1 = modules[i]
            row.addView(createLuxuryModuleCard(mod1.title, mod1.iconRes, mod1.action, density))

            if (i + 1 < modules.size) {
                val mod2 = modules[i + 1]
                row.addView(createLuxuryModuleCard(mod2.title, mod2.iconRes, mod2.action, density))
            } else {
                val spacer = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
                }
                row.addView(spacer)
            }
            gridContainer.addView(row)
        }
    }

    private data class ExtensionModule(
        val title: String,
        val iconRes: Int,
        val action: () -> Unit
    )

    private fun openWallpaperStudio() {
        MainActivity.openWallpaperTrigger.value = true
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("EXTRA_OPEN_WALLPAPER", true)
        }
        startActivity(intent)
    }

    private fun openSettingsActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }

    private fun createLuxuryModuleCard(
        title: String,
        iconRes: Int,
        action: () -> Unit,
        density: Float
    ): View {
        val isPhoto = !currentTheme.photoPath.isNullOrBlank()
        val isLight = !isPhoto && isColorLight(currentTheme.keyboardBgColor)
        val cardBg = if (isLight) currentTheme.keyBgColor else Color.parseColor("#20242D")
        val cardStroke = if (isLight) Color.parseColor("#CBD5E1") else Color.parseColor("#343943")
        val pillBg = if (isLight) (currentTheme.functionKeyColor ?: Color.parseColor("#ECEEF2")) else Color.parseColor("#292D36")
        val titleColor = if (isLight) currentTheme.keyTextColor else Color.parseColor("#F2F5FA")
        val chevronColor = if (isLight) Color.parseColor("#64748B") else Color.parseColor("#929AA8")

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12f * density
                setColor(cardBg)
                setStroke((1 * density).toInt(), cardStroke)
            }
            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
            isClickable = true
            isFocusable = false
            setOnClickListener {
                playKeyFeedback()
                action()
            }
            val lp = LinearLayout.LayoutParams(0, (50 * density).toInt(), 1f).apply {
                setMargins((4 * density).toInt(), 0, (4 * density).toInt(), 0)
            }
            layoutParams = lp
        }

        // Icon inside rounded pill
        val iconContainer = FrameLayout(this).apply {
            val s = (32 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(s, s).apply {
                marginEnd = (10 * density).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8f * density
                setColor(pillBg)
            }
        }

        val iconView = ImageView(this).apply {
            setImageResource(iconRes)
            setColorFilter(currentTheme.accentColor)
            val iconSize = (18 * density).toInt()
            layoutParams = FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
        }
        iconContainer.addView(iconView)

        val titleView = TextView(this).apply {
            text = title
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(titleColor)
            val titleLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            layoutParams = titleLp
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val chevronView = TextView(this).apply {
            text = "›"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(chevronColor)
            setPadding((4 * density).toInt(), 0, (2 * density).toInt(), 0)
        }

        card.addView(iconContainer)
        card.addView(titleView)
        card.addView(chevronView)
        return card
    }

    private fun showCursorSubpanel(subpanel: LinearLayout) {
        subpanel.visibility = View.VISIBLE
        subpanel.removeAllViews()
        val density = resources.displayMetrics.density

        val editingActions = listOf(
            "◀" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT) },
            "▲" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP) },
            "▼" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN) },
            "▶" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT) },
            "Select" to { currentInputConnection?.performContextMenuAction(android.R.id.selectAll) },
            "Copy" to { 
                currentInputConnection?.performContextMenuAction(android.R.id.copy)
                Toast.makeText(this@MyKeyboardService, "Copied", Toast.LENGTH_SHORT).show()
            },
            "Cut" to { currentInputConnection?.performContextMenuAction(android.R.id.cut) },
            "Paste" to { currentInputConnection?.performContextMenuAction(android.R.id.paste) }
        )

        for ((label, action) in editingActions) {
            val btn = Button(this).apply {
                text = label
                textSize = if (label.length == 1) 14f else 10f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 6f * density
                    setColor(Color.parseColor("#3A3A3E"))
                }
                setOnClickListener {
                    playKeyFeedback()
                    action()
                }
            }
            val lp = LinearLayout.LayoutParams(
                if (label.length == 1) (40 * density).toInt() else LinearLayout.LayoutParams.WRAP_CONTENT,
                (34 * density).toInt()
            ).apply {
                marginEnd = (5 * density).toInt()
            }
            subpanel.addView(btn, lp)
        }

        val doneBtn = Button(this).apply {
            text = "✕"
            textSize = 12f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 6f * density
                setColor(Color.parseColor("#5B5BF0"))
            }
            setOnClickListener {
                playKeyFeedback()
                subpanel.visibility = View.GONE
            }
        }
        val doneLp = LinearLayout.LayoutParams((36 * density).toInt(), (34 * density).toInt())
        subpanel.addView(doneBtn, doneLp)
    }

    private fun showLanguageSubpanel(subpanel: LinearLayout) {
        subpanel.visibility = View.VISIBLE
        subpanel.removeAllViews()
        val density = resources.displayMetrics.density

        val langs = listOf(
            AutoCorrectManager.LANG_EN to "English",
            AutoCorrectManager.LANG_TA to "Tamil",
            AutoCorrectManager.LANG_TANG to "Tanglish"
        )

        for ((code, label) in langs) {
            val btn = Button(this).apply {
                text = label
                textSize = 11f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 6f * density
                    setColor(Color.parseColor("#3A3A3E"))
                }
                setOnClickListener {
                    playKeyFeedback()
                    AutoCorrectManager.setActiveLanguage(this@MyKeyboardService, code)
                    updateLanguageDisplay(showToast = true)
                    subpanel.visibility = View.GONE
                }
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (34 * density).toInt()).apply {
                marginEnd = (6 * density).toInt()
            }
            subpanel.addView(btn, lp)
        }
    }

    private fun showThemesSubpanel(subpanel: LinearLayout) {
        subpanel.visibility = View.VISIBLE
        subpanel.removeAllViews()
        val density = resources.displayMetrics.density

        serviceScope.launch(Dispatchers.IO) {
            val savedEntities = try {
                ThemeManager.getSavedCustomThemes(this@MyKeyboardService)
                    .filter { !it.photoPath.isNullOrBlank() && File(it.photoPath).exists() }
            } catch (_: Exception) {
                emptyList()
            }
            withContext(Dispatchers.Main) {
                if (subpanel.visibility != View.VISIBLE) return@withContext
                renderThemesSubpanel(subpanel, savedEntities, density)
            }
        }
    }

    private fun renderThemesSubpanel(
        subpanel: LinearLayout,
        savedWallpapers: List<com.cleverkeyboard.app.data.db.entity.CustomThemeEntity>,
        density: Float
    ) {
        subpanel.removeAllViews()
        val baseTheme = ThemeManager.getTheme(this)
        val currentThemeId = baseTheme.id

        val savedPairs = savedWallpapers.map { entity ->
            ThemeManager.buildThemeFromCustomEntity(baseTheme, entity) to "🖼️ ${entity.name}"
        }

        val themes = savedPairs + listOf(
            KeyboardTheme.ONYX_STEALTH to "✨ Onyx Stealth",
            KeyboardTheme.TITANIUM_LUXURY to "✨ Titanium",
            KeyboardTheme.NORDIC_FROST_PREM to "✨ Nordic Frost",
            KeyboardTheme.ESPRESSO_GOLD to "✨ Espresso & Gold",
            KeyboardTheme.CHAMPAGNE_LUXE to "✨ Champagne",
            KeyboardTheme.EMERALD_HERITAGE to "✨ Emerald",
            KeyboardTheme.MONOCHROME_SWISS to "✨ Swiss Minimal",
            KeyboardTheme.TOKYO_MIDNIGHT to "✨ Tokyo Night",
            KeyboardTheme.APPLE_PORCELAIN to "✨ Porcelain",
            KeyboardTheme.DESERT_DUNE to "✨ Desert Dune",
            KeyboardTheme.BORDEAUX_VELVET to "✨ Bordeaux",
            KeyboardTheme.CYBER_MINIMAL to "✨ Cyber Minimal",
            KeyboardTheme.DARK_THEME to "Deep Black",
            KeyboardTheme.LIGHT_THEME to "Pure White"
        )

        for ((th, label) in themes) {
            val isCurrent = (th.id == currentThemeId) ||
                (!th.photoPath.isNullOrBlank() && th.photoPath == baseTheme.photoPath)
            val btn = Button(this).apply {
                text = if (isCurrent) "$label ✓" else label
                textSize = 11f
                isAllCaps = false
                setTextColor(if (isCurrent) Color.BLACK else Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14f * density
                    if (isCurrent) {
                        setColor(Color.parseColor("#80BFFF"))
                    } else {
                        setColor(Color.parseColor("#26282E"))
                        setStroke((1 * density).toInt(), Color.parseColor("#3D414D"))
                    }
                }
                setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
                setOnClickListener {
                    playKeyFeedback()
                    ThemeManager.saveTheme(this@MyKeyboardService, th)
                    applyTheme(th)
                    Toast.makeText(this@MyKeyboardService, "Theme: ${th.name} applied", Toast.LENGTH_SHORT).show()
                    renderThemesSubpanel(subpanel, savedWallpapers, density)
                }
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (30 * density).toInt()).apply {
                marginEnd = (6 * density).toInt()
            }
            subpanel.addView(btn, lp)
        }

        val allThemesBtn = Button(this).apply {
            text = "🎨 All Themes in App..."
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14f * density
                setColor(Color.parseColor("#5B5BF0"))
            }
            setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
            setOnClickListener {
                playKeyFeedback()
                val intent = Intent(this@MyKeyboardService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra("open_tab", 1)
                    putExtra("extra_screen", "themes")
                }
                startActivity(intent)
                hideSubPanel()
            }
        }
        val lpAll = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (30 * density).toInt())
        subpanel.addView(allThemesBtn, lpAll)
    }

    private fun showDictionarySubpanel(subpanel: LinearLayout) {
        subpanel.visibility = View.VISIBLE
        subpanel.removeAllViews()
        val density = resources.displayMetrics.density

        val targetWord = getCurrentWordFromInput().ifBlank {
            getTargetText()?.split(Regex("\\s+"))?.firstOrNull() ?: ""
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8f * density
                setColor(Color.parseColor("#1C1C22"))
            }
            setPadding((12 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (8 * density).toInt())
        }

        val loadingTv = TextView(this).apply {
            text = "📖 Looking up definition..."
            textSize = 12f
            setTextColor(Color.WHITE)
        }
        card.addView(loadingTv)
        subpanel.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        serviceScope.launch(Dispatchers.IO) {
            val apiKey = ApiKeyManager.getApiKey(this@MyKeyboardService)
            val def = if (targetWord.isNotBlank()) {
                com.cleverkeyboard.app.data.DictionaryManager.lookupWord(targetWord, apiKey)
            } else {
                com.cleverkeyboard.app.data.DictionaryManager.getWordOfTheDay()
            }

            withContext(Dispatchers.Main) {
                card.removeAllViews()

                val headerLayout = LinearLayout(this@MyKeyboardService).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val titleTv = TextView(this@MyKeyboardService).apply {
                    text = "${def.word.replaceFirstChar { it.uppercase() }} "
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                }
                headerLayout.addView(titleTv)

                val posTv = TextView(this@MyKeyboardService).apply {
                    text = "(${def.partOfSpeech})"
                    textSize = 11f
                    setTextColor(Color.parseColor("#9999FF"))
                }
                headerLayout.addView(posTv)
                card.addView(headerLayout)

                val defTv = TextView(this@MyKeyboardService).apply {
                    text = def.definition
                    textSize = 12f
                    setTextColor(Color.parseColor("#E0E0E0"))
                    setPadding(0, (4 * density).toInt(), 0, (4 * density).toInt())
                }
                card.addView(defTv)

                if (def.synonyms.isNotEmpty()) {
                    val synTv = TextView(this@MyKeyboardService).apply {
                        text = "Synonyms: ${def.synonyms.joinToString(", ")}"
                        textSize = 11f
                        setTextColor(Color.parseColor("#80D8FF"))
                    }
                    card.addView(synTv)
                }

                if (def.example.isNotBlank()) {
                    val exTv = TextView(this@MyKeyboardService).apply {
                        text = "\"${def.example}\""
                        textSize = 11f
                        setTextColor(Color.parseColor("#B0BEC5"))
                        setTypeface(null, Typeface.ITALIC)
                        setPadding(0, (2 * density).toInt(), 0, (6 * density).toInt())
                    }
                    card.addView(exTv)
                }

                // Action buttons row
                val actionsLayout = LinearLayout(this@MyKeyboardService).apply {
                    orientation = LinearLayout.HORIZONTAL
                }

                val insertBtn = Button(this@MyKeyboardService).apply {
                    text = "Insert Word"
                    textSize = 10f
                    setTextColor(Color.WHITE)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 6f * density
                        setColor(Color.parseColor("#5B5BF0"))
                    }
                    setOnClickListener {
                        playKeyFeedback()
                        currentInputConnection?.commitText(def.word + " ", 1)
                        subpanel.visibility = View.GONE
                    }
                }
                actionsLayout.addView(insertBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (30 * density).toInt()).apply {
                    marginEnd = (6 * density).toInt()
                })

                val wotdBtn = Button(this@MyKeyboardService).apply {
                    text = "Word of the Day"
                    textSize = 10f
                    setTextColor(Color.WHITE)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 6f * density
                        setColor(Color.parseColor("#3A3A3E"))
                    }
                    setOnClickListener {
                        playKeyFeedback()
                        val wotd = com.cleverkeyboard.app.data.DictionaryManager.getWordOfTheDay()
                        titleTv.text = "${wotd.word} "
                        posTv.text = "(${wotd.partOfSpeech})"
                        defTv.text = wotd.definition
                        insertBtn.setOnClickListener {
                            playKeyFeedback()
                            currentInputConnection?.commitText(wotd.word + " ", 1)
                            subpanel.visibility = View.GONE
                        }
                    }
                }
                actionsLayout.addView(wotdBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (30 * density).toInt()))

                card.addView(actionsLayout)
            }
        }
    }

    private fun toggleOneHanded() {
        isOneHanded = !isOneHanded
        val root = keyboardRoot ?: return
        val lp = root.layoutParams as? FrameLayout.LayoutParams ?: return
        if (isOneHanded) {
            val width = (resources.displayMetrics.widthPixels * 0.78f).toInt()
            lp.width = width
            lp.gravity = if (oneHandedSideLeft) Gravity.START or Gravity.BOTTOM else Gravity.END or Gravity.BOTTOM
            Toast.makeText(this, "One-Handed ON", Toast.LENGTH_SHORT).show()
        } else {
            lp.width = FrameLayout.LayoutParams.MATCH_PARENT
            lp.gravity = Gravity.BOTTOM
            Toast.makeText(this, "One-Handed OFF", Toast.LENGTH_SHORT).show()
        }
        root.layoutParams = lp
        root.requestLayout()
    }

    fun showKeyboardPicker() {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show keyboard picker", e)
        }
    }

    fun moveCursor(direction: Int) {
        try {
            if (direction < 0) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            } else if (direction > 0) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to move cursor", e)
        }
    }

    private fun setupBottomDismissBar(view: View) {
        keyboardBottomDismissBar = view.findViewById(R.id.keyboard_bottom_dismiss_bar)
        btnKeyboardDismiss = view.findViewById(R.id.btn_keyboard_dismiss)
        btnBottomSwitchKb = view.findViewById(R.id.btn_bottom_switch_kb)
        iconKeyboardDismiss = view.findViewById(R.id.icon_keyboard_dismiss)
        iconBottomSwitchKb = view.findViewById(R.id.icon_bottom_switch_kb)

        btnKeyboardDismiss?.setOnClickListener {
            playKeyFeedback()
            requestHideSelf(0)
        }

        btnBottomSwitchKb?.setOnClickListener {
            playKeyFeedback()
            showKeyboardPicker()
        }
    }

    override fun onPress(primaryCode: Int) {}
    override fun onRelease(primaryCode: Int) {}
    override fun onText(text: CharSequence?) {
        dismissScreenshotChip()
        currentInputConnection?.commitText(text, 1)
    }
    override fun swipeLeft() {}
    override fun swipeRight() {}
    override fun swipeDown() {
        requestHideSelf(0)
    }
    override fun swipeUp() {}
}
