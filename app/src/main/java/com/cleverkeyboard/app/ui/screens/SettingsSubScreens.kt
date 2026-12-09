package com.cleverkeyboard.app.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleverkeyboard.app.BuildConfig
import com.cleverkeyboard.app.clipboard.ClipboardHistoryManager
import com.cleverkeyboard.app.clipboard.ScreenshotManager
import com.cleverkeyboard.app.data.ApiKeyManager
import com.cleverkeyboard.app.data.DictionaryManager
import com.cleverkeyboard.app.data.WordDefinition
import com.cleverkeyboard.app.intelligence.PersonalVocabularyManager
import com.cleverkeyboard.app.ui.design.*
import com.cleverkeyboard.app.ui.theme.AppThemeManager
import com.cleverkeyboard.app.ui.theme.AppThemePreset
import com.cleverkeyboard.app.ui.viewmodel.SettingsUiState
import com.cleverkeyboard.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsDirectoryScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenSubPage: (String) -> Unit,
    scrollState: ScrollState = rememberScrollState()
) {
    val isActivated = uiState.isKeyboardEnabled && uiState.isKeyboardSelected

    CkPageContainer(scrollState = scrollState) {
        CkSection(title = "Feedback") {
            CkToggleRow(
                icon = Icons.Rounded.Vibration,
                title = "Keypress Vibration",
                subtitle = "Subtle haptic pulse when tapping keys",
                checked = uiState.isVibrationEnabled,
                onCheckedChange = { viewModel.toggleVibration(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                title = "Keypress Sound",
                subtitle = "Audible click sound on key press",
                checked = uiState.isSoundEnabled,
                onCheckedChange = { viewModel.toggleSound(it) }
            )
        }

        CkSection(title = "System & Privacy") {
            CkNavRow(
                icon = Icons.Rounded.Keyboard,
                title = "Keyboard Setup & Sandbox",
                subtitle = "System activation and live typing test field",
                badgeText = if (isActivated) "Active" else "Setup",
                badgeTone = if (isActivated) CkTone.Success else CkTone.Warning,
                onClick = { onOpenSubPage("setup") }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkNavRow(
                icon = Icons.Rounded.Shield,
                title = "Privacy & Local Data",
                subtitle = "On-device processing and clear clipboard / dictionary",
                onClick = { onOpenSubPage("privacy") }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkNavRow(
                icon = Icons.Rounded.Info,
                title = "About CleverKeyboard",
                subtitle = "Version ${BuildConfig.VERSION_NAME}",
                onClick = { onOpenSubPage("about") }
            )
        }
    }
}

@Composable
fun KeyboardSetupSubPage(uiState: SettingsUiState) {
    val context = LocalContext.current
    var testText by remember { mutableStateOf("") }

    CkPageContainer {
        CkSection(title = "Activation Steps") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(CkSpace.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("1. Enable Keyboard", style = CkType.cardHeading, color = CkColors.textPrimary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (uiState.isKeyboardEnabled) "Enabled in Android settings" else "Turn on CleverKeyboard in system settings",
                        style = CkType.caption,
                        color = if (uiState.isKeyboardEnabled) CkColors.success else CkColors.textSecondary
                    )
                }
                CkButton(
                    text = if (uiState.isKeyboardEnabled) "Recheck" else "Enable",
                    variant = if (uiState.isKeyboardEnabled) CkButtonVariant.Secondary else CkButtonVariant.Primary,
                    onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                )
            }

            CkHairlineDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(CkSpace.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("2. Set as Default", style = CkType.cardHeading, color = CkColors.textPrimary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (uiState.isKeyboardSelected) "Active input method" else "Choose CleverKeyboard from picker",
                        style = CkType.caption,
                        color = if (uiState.isKeyboardSelected) CkColors.success else CkColors.textSecondary
                    )
                }
                CkButton(
                    text = if (uiState.isKeyboardSelected) "Switch" else "Select",
                    variant = if (uiState.isKeyboardSelected) CkButtonVariant.Secondary else CkButtonVariant.Primary,
                    onClick = {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.showInputMethodPicker()
                    }
                )
            }
        }

        CkSection(
            title = "Typing Sandbox",
            caption = "Test layouts, AI rewrite, clipboard and numpad right here"
        ) {
            Box(modifier = Modifier.padding(CkSpace.md)) {
                CkTextField(
                    value = testText,
                    onValueChange = { testText = it },
                    placeholder = "Type a message to test CleverKeyboard...",
                    singleLine = false
                )
            }
        }
    }
}

@Composable
fun LanguagesSubPage(
    viewModel: SettingsViewModel,
    uiState: SettingsUiState
) {
    val languages = listOf(
        Triple("EN", "English (India)", "Standard QWERTY layout with intelligent autocorrect"),
        Triple("TA", "தமிழ் (Tamil)", "Native Tamil script keyboard layout"),
        Triple("TANG", "Tanglish", "Type phonetically in English letters with Tamil transliteration")
    )

    CkPageContainer {
        CkSection(
            title = "Primary Keyboard Language",
            caption = "Switch anytime by holding Space or opening Languages in the keyboard menu"
        ) {
            languages.forEachIndexed { index, (code, title, desc) ->
                val isSelected = uiState.activeLanguage == code || (code == "TANG" && uiState.activeLanguage == "TANGLISH")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSelected) CkColors.accent.copy(alpha = 0.06f) else Color.Transparent)
                        .ckClickable { viewModel.setActiveLanguage(code) }
                        .padding(CkSpace.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = CkType.cardHeading, color = CkColors.textPrimary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(desc, style = CkType.caption, color = CkColors.textSecondary)
                    }
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(CkColors.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = CkColors.onAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                if (index < languages.lastIndex) {
                    CkHairlineDivider()
                }
            }
        }
    }
}

@Composable
fun SoundAndHapticSubPage(
    viewModel: SettingsViewModel,
    uiState: SettingsUiState
) {
    CkPageContainer {
        CkSection(title = "Tactile & Audio Feedback") {
            CkToggleRow(
                icon = Icons.Rounded.Vibration,
                title = "Keypress Vibration",
                subtitle = "Subtle haptic pulse when tapping keys",
                checked = uiState.isVibrationEnabled,
                onCheckedChange = { viewModel.toggleVibration(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                title = "Keypress Sound",
                subtitle = "Audible click sound on key press",
                checked = uiState.isSoundEnabled,
                onCheckedChange = { viewModel.toggleSound(it) }
            )
        }
    }
}

@Composable
fun VoiceSubPage() {
    CkPageContainer {
        CkSection(
            title = "Voice & Dictation",
            caption = "Tap the microphone icon on the keyboard toolbar to start dictating"
        ) {
            val capabilities = listOf(
                Icons.Rounded.Translate to ("English & Tamil speech" to "Switch dictation language or auto-detect from keyboard"),
                Icons.Rounded.GraphicEq to ("Live waveform HUD" to "Real-time audio visualization while listening"),
                Icons.Rounded.AutoAwesome to ("Tanglish smart conversion" to "Converts spoken Tanglish into Tamil & clean English options")
            )
            capabilities.forEachIndexed { index, (icon, copy) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(CkSpace.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(CkRadius.sm))
                            .background(CkColors.surfaceSubtle)
                            .border(1.dp, CkColors.borderSubtle, RoundedCornerShape(CkRadius.sm)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = CkColors.accent, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(copy.first, style = CkType.cardHeading, color = CkColors.textPrimary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(copy.second, style = CkType.caption, color = CkColors.textSecondary)
                    }
                }
                if (index < capabilities.lastIndex) {
                    CkHairlineDivider(insetStart = 66.dp)
                }
            }
        }
    }
}

@Composable
fun ClipboardSubPage(context: Context) {
    var hasPerm by remember { mutableStateOf(ScreenshotManager.hasMediaPermission(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasPerm = results.values.any { it } || ScreenshotManager.hasMediaPermission(context)
    }

    CkPageContainer {
        CkSection(
            title = "Smart Screenshot Strip",
            trailingAction = {
                CkStatusBadge(
                    label = if (hasPerm) "Active" else "Permission needed",
                    tone = if (hasPerm) CkTone.Success else CkTone.Neutral
                )
            }
        ) {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
            ) {
                Text(
                    text = "Recent screenshots appear in your suggestion bar for 2 minutes for one-tap pasting. All detection runs strictly on-device.",
                    style = CkType.supporting,
                    color = CkColors.textSecondary
                )
                if (!hasPerm) {
                    CkButton(
                        text = "Grant Media Access",
                        onClick = {
                            val permissions = when {
                                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                                    android.Manifest.permission.READ_MEDIA_IMAGES,
                                    android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                                )
                                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU -> arrayOf(
                                    android.Manifest.permission.READ_MEDIA_IMAGES
                                )
                                else -> arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                            }
                            permissionLauncher.launch(permissions)
                        }
                    )
                }
            }
        }

        CkSection(title = "Clipboard Retention") {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
            ) {
                Text(
                    text = "Up to 50 recent clips are kept for quick access. Pinned clips remain until removed; sensitive OTP/password clips expire within 1 hour. You can clear history from Privacy & Local Data in Settings.",
                    style = CkType.supporting,
                    color = CkColors.textSecondary
                )
            }
        }
    }
}

@Composable
fun DictionarySubPage(context: Context) {
    val coroutineScope = rememberCoroutineScope()
    var searchWord by remember { mutableStateOf("") }
    var definitionResult by remember { mutableStateOf<WordDefinition?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var newCustomWord by remember { mutableStateOf("") }
    var newShortcutKey by remember { mutableStateOf("") }
    var newShortcutExpansion by remember { mutableStateOf("") }
    var actionMessage by remember { mutableStateOf<String?>(null) }

    val wordOfTheDay = remember { DictionaryManager.getWordOfTheDay() }
    val vocabMgr = remember { PersonalVocabularyManager.getInstance(context) }
    val personalWords by DictionaryManager.getPersonalWordsFlow(context).collectAsState(initial = emptyList())
    val shortcuts by vocabMgr.getAllShortcutsFlow().collectAsState(initial = emptyList())

    CkPageContainer {
        // Word of the Day
        CkSection(
            title = "Word of the Day",
            trailingAction = { CkStatusBadge(label = wordOfTheDay.partOfSpeech, tone = CkTone.Accent) }
        ) {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(wordOfTheDay.word, style = CkType.screenTitle, color = CkColors.textPrimary)
                Text(wordOfTheDay.definition, style = CkType.body, color = CkColors.textSecondary)
                if (wordOfTheDay.synonyms.isNotEmpty()) {
                    Text(
                        text = "Synonyms: ${wordOfTheDay.synonyms.joinToString(", ")}",
                        style = CkType.caption,
                        color = CkColors.textMuted
                    )
                }
                if (wordOfTheDay.example.isNotBlank()) {
                    Text(
                        text = "\"${wordOfTheDay.example}\"",
                        style = CkType.caption.copy(fontStyle = FontStyle.Italic),
                        color = CkColors.textSecondary
                    )
                }
            }
        }

        // Dictionary Lookup
        CkSection(title = "Word Lookup") {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CkSpace.sm)
                ) {
                    CkTextField(
                        value = searchWord,
                        onValueChange = { searchWord = it },
                        placeholder = "Look up any word",
                        modifier = Modifier.weight(1f)
                    )
                    CkButton(
                        text = if (isSearching) "..." else "Search",
                        enabled = !isSearching && searchWord.isNotBlank(),
                        onClick = {
                            isSearching = true
                            coroutineScope.launch {
                                val apiKey = ApiKeyManager.getApiKey(context)
                                definitionResult = DictionaryManager.lookupWord(searchWord, apiKey)
                                isSearching = false
                            }
                        }
                    )
                }

                definitionResult?.let { def ->
                    Surface(
                        shape = RoundedCornerShape(CkRadius.md),
                        color = CkColors.surfaceSubtle,
                        border = BorderStroke(1.dp, CkColors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(CkSpace.sm)
                            ) {
                                Text(
                                    text = def.word.replaceFirstChar { it.uppercase() },
                                    style = CkType.cardHeading,
                                    color = CkColors.textPrimary
                                )
                                CkStatusBadge(label = def.partOfSpeech, tone = CkTone.Accent)
                            }
                            Text(def.definition, style = CkType.supporting, color = CkColors.textSecondary)
                            if (def.example.isNotBlank()) {
                                Text(
                                    text = "\"${def.example}\"",
                                    style = CkType.caption.copy(fontStyle = FontStyle.Italic),
                                    color = CkColors.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        // Personal Vocabulary
        CkSection(
            title = "Learned Vocabulary",
            caption = "${personalWords.size} saved terms suggested after typing 2 characters"
        ) {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CkSpace.sm)
                ) {
                    CkTextField(
                        value = newCustomWord,
                        onValueChange = { newCustomWord = it },
                        placeholder = "Add custom word (e.g. Vanakkam)",
                        modifier = Modifier.weight(1f)
                    )
                    CkButton(
                        text = "Add",
                        enabled = newCustomWord.trim().length >= 2,
                        onClick = {
                            val clean = newCustomWord.trim()
                            coroutineScope.launch {
                                DictionaryManager.addPersonalWord(context, clean)
                                newCustomWord = ""
                                actionMessage = "Added \"$clean\""
                            }
                        }
                    )
                }

                CkInlineNotice(message = actionMessage, tone = CkTone.Success)

                if (personalWords.isEmpty()) {
                    CkEmptyState(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        title = "No learned words yet",
                        description = "Words you type on CleverKeyboard are stored here automatically."
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(CkSpace.xs)) {
                        for (entry in personalWords.take(40)) {
                            Surface(
                                shape = RoundedCornerShape(CkRadius.sm),
                                color = CkColors.surfaceSubtle,
                                border = BorderStroke(1.dp, CkColors.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.word, style = CkType.body, color = CkColors.textPrimary)
                                        Text(
                                            text = "${entry.language} • Used ${entry.frequency}x",
                                            style = CkType.meta,
                                            color = CkColors.textSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                DictionaryManager.deletePersonalWord(context, entry.word)
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Delete word",
                                            tint = CkColors.textMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Text Expansion Shortcuts
        CkSection(
            title = "Text Shortcuts",
            caption = "Expand shortcuts like ;mail directly from the suggestion strip (${shortcuts.size})"
        ) {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
            ) {
                CkTextField(
                    value = newShortcutKey,
                    onValueChange = { newShortcutKey = it },
                    placeholder = "Shortcut (e.g. ;mail)"
                )
                CkTextField(
                    value = newShortcutExpansion,
                    onValueChange = { newShortcutExpansion = it },
                    placeholder = "Expanded text (e.g. name@domain.com)"
                )
                CkButton(
                    text = "Add Shortcut",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = newShortcutKey.isNotBlank() && newShortcutExpansion.isNotBlank(),
                    onClick = {
                        coroutineScope.launch {
                            vocabMgr.addShortcut(newShortcutKey, newShortcutExpansion)
                            newShortcutKey = ""
                            newShortcutExpansion = ""
                        }
                    }
                )

                for (sc in shortcuts) {
                    Surface(
                        shape = RoundedCornerShape(CkRadius.sm),
                        color = CkColors.surfaceSubtle,
                        border = BorderStroke(1.dp, CkColors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sc.shortcut, style = CkType.caption.copy(fontWeight = FontWeight.SemiBold), color = CkColors.accent)
                                Text(sc.expansion, style = CkType.supporting, color = CkColors.textPrimary)
                            }
                            IconButton(
                                onClick = {
                                    coroutineScope.launch { vocabMgr.deleteShortcut(sc.shortcut) }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Delete shortcut",
                                    tint = CkColors.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacySubPage(context: Context) {
    var clearMessage by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    CkPageContainer {
        CkSection(title = "On-Device Privacy") {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.md)
            ) {
                Text(
                    text = "Keystrokes, learned vocabulary, clipboard items, and preferences are stored locally on your device. Only explicit AI actions you trigger (AI Write, Smart Reply, Fix Grammar, Translate, or Dictionary cloud lookup) communicate with Google Gemini using your own API key.",
                    style = CkType.supporting,
                    color = CkColors.textSecondary
                )

                CkInlineNotice(message = clearMessage, tone = CkTone.Success)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CkSpace.sm)
                ) {
                    CkButton(
                        text = "Clear Clipboard",
                        variant = CkButtonVariant.Danger,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            ClipboardHistoryManager.clearAll(context)
                            clearMessage = "Clipboard history cleared"
                        }
                    )
                    CkButton(
                        text = "Reset Dictionary",
                        variant = CkButtonVariant.Secondary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            coroutineScope.launch {
                                DictionaryManager.clearPersonalDictionary(context)
                                clearMessage = "Learned vocabulary reset"
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AppThemeSubPage(context: Context) {
    val activeTheme = AppThemeManager.currentAppTheme.value
    val presets = remember { AppThemePreset.ALL_PRESETS }

    CkPageContainer {
        CkSection(
            title = "Companion Surface Palette",
            caption = "Applies immediately across the CleverKeyboard settings workspace"
        ) {
            presets.forEachIndexed { index, preset ->
                val isSelected = activeTheme.id == preset.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSelected) CkColors.accent.copy(alpha = 0.06f) else Color.Transparent)
                        .ckClickable { AppThemeManager.setAppTheme(context, preset) }
                        .padding(CkSpace.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(preset.bgStart)
                                .border(1.dp, preset.cardStroke, CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(preset.cardBg)
                                .border(1.dp, preset.cardStroke, CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(preset.accent)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(CkSpace.sm)
                        ) {
                            Text(preset.name, style = CkType.cardHeading, color = CkColors.textPrimary)
                            CkStatusBadge(
                                label = if (preset.isDark) "Dark" else "Light",
                                tone = CkTone.Neutral
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(preset.subtitle, style = CkType.caption, color = CkColors.textSecondary)
                    }

                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(CkColors.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Active",
                                tint = CkColors.onAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                if (index < presets.lastIndex) {
                    CkHairlineDivider()
                }
            }
        }
    }
}

@Composable
fun AboutSubPage() {
    CkPageContainer {
        CkSection(title = "CleverKeyboard") {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CkSpace.sm)
                ) {
                    Text("CleverKeyboard AI", style = CkType.screenTitle, color = CkColors.textPrimary)
                    CkStatusBadge(label = "v${BuildConfig.VERSION_NAME}", tone = CkTone.Accent)
                }
                Text(
                    text = "A calm, fast Android keyboard pairing private local intelligence with Gemini-powered writing tools, bilingual English/Tamil/Tanglish typing, clipboard management, and a custom wallpaper studio.",
                    style = CkType.supporting,
                    color = CkColors.textSecondary
                )
            }
        }

        CkSection(title = "Core Capabilities") {
            val features = listOf(
                "Curated dark/light keyboard themes & gallery Wallpaper Studio",
                "Native Tamil (தமிழ்) and real-time Tanglish phonetic transliteration",
                "13+ AI Write & AI Reply tones, Fix Grammar, Short/Long & Translate",
                "On-device personal dictionary, shortcuts & smart autocorrect undo",
                "50-item clipboard with pins, screenshot strip & auto-expiring secrets",
                "Spacebar trackpad cursor glide & voice dictation HUD"
            )
            features.forEachIndexed { idx, line ->
                Text(
                    text = line,
                    style = CkType.supporting,
                    color = CkColors.textSecondary,
                    modifier = Modifier.padding(horizontal = CkSpace.md, vertical = 12.dp)
                )
                if (idx < features.lastIndex) {
                    CkHairlineDivider()
                }
            }
        }
    }
}
