package com.cleverkeyboard.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleverkeyboard.app.ui.components.ColorPickerDialog
import com.cleverkeyboard.app.ui.design.*
import com.cleverkeyboard.app.ui.screens.*
import com.cleverkeyboard.app.ui.theme.AppThemeManager
import com.cleverkeyboard.app.ui.theme.CleverKeyboardTheme
import com.cleverkeyboard.app.ui.theme.WallpaperEditorScreen
import com.cleverkeyboard.app.ui.viewmodel.ColorTarget
import com.cleverkeyboard.app.ui.viewmodel.SettingsViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SettingsViewModel by viewModels()

    companion object {
        val openWallpaperTrigger = mutableStateOf(false)
        val requestedSubPage = mutableStateOf<String?>(null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppThemeManager.init(this)
        handleIntent(intent)

        setContent {
            CleverKeyboardTheme {
                CleverKeyboardShell(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshKeyboardStatus()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("EXTRA_OPEN_WALLPAPER", false) == true) {
            intent.removeExtra("EXTRA_OPEN_WALLPAPER")
            openWallpaperTrigger.value = true
        }
        when (intent?.getStringExtra("extra_screen")) {
            "themes" -> {
                viewModel.selectTab(1)
                requestedSubPage.value = null
            }
            "ai" -> {
                viewModel.selectTab(2)
                requestedSubPage.value = null
            }
            "settings" -> {
                viewModel.selectTab(3)
                requestedSubPage.value = null
            }
        }
        if (intent?.getIntExtra("open_tab", -1) == 1) {
            viewModel.selectTab(1)
            requestedSubPage.value = null
        }
    }
}

private data class NavTabItem(
    val index: Int,
    val label: String,
    val icon: ImageVector
)

@Composable
fun CleverKeyboardShell(viewModel: SettingsViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var currentSubPage by remember { mutableStateOf<String?>(null) }
    var activeWallpaperEditorUri by remember { mutableStateOf<Uri?>(null) }

    val overviewScroll = rememberScrollState()
    val appearanceScroll = rememberScrollState()
    val intelligenceScroll = rememberScrollState()
    val settingsScroll = rememberScrollState()

    LaunchedEffect(MainActivity.requestedSubPage.value) {
        val req = MainActivity.requestedSubPage.value
        if (req != null) {
            currentSubPage = when (req) {
                "themes" -> {
                    viewModel.selectTab(1)
                    null
                }
                "ai" -> {
                    viewModel.selectTab(2)
                    null
                }
                else -> req
            }
            MainActivity.requestedSubPage.value = null
        }
    }

    BackHandler(enabled = activeWallpaperEditorUri != null || currentSubPage != null || uiState.selectedTab != 0) {
        when {
            activeWallpaperEditorUri != null -> activeWallpaperEditorUri = null
            currentSubPage != null -> currentSubPage = null
            uiState.selectedTab != 0 -> viewModel.selectTab(0)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            activeWallpaperEditorUri = uri
        }
    }

    val fallbackFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            activeWallpaperEditorUri = uri
        }
    }

    val launchGalleryPhotoPicker: () -> Unit = {
        try {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: Exception) {
            fallbackFilePickerLauncher.launch("image/*")
        }
    }

    LaunchedEffect(MainActivity.openWallpaperTrigger.value) {
        if (MainActivity.openWallpaperTrigger.value) {
            MainActivity.openWallpaperTrigger.value = false
            launchGalleryPhotoPicker()
        }
    }

    // Color Picker Dialog
    uiState.activeColorTarget?.let { target ->
        val title = when (target) {
            ColorTarget.KEYBOARD_BG -> "Keyboard Background"
            ColorTarget.KEY_BG -> "Key Surface"
            ColorTarget.KEY_TEXT -> "Key Text"
            ColorTarget.ACCENT -> "Accent Color"
            ColorTarget.KEY_PRESSED -> "Key Pressed Color"
            ColorTarget.FUNCTION_KEYS -> "Function Keys"
            ColorTarget.TOOLBAR_TEXT -> "Toolbar & Suggestion Text"
            ColorTarget.KEY_POPUP -> "Key Popup Preview"
            ColorTarget.SWIPE_TRAIL -> "Swipe Trail"
        }
        val initialColor = when (target) {
            ColorTarget.KEYBOARD_BG -> uiState.currentTheme.keyboardBgColor
            ColorTarget.KEY_BG -> uiState.currentTheme.keyBgColor
            ColorTarget.KEY_TEXT -> uiState.currentTheme.keyTextColor
            ColorTarget.ACCENT -> uiState.currentTheme.accentColor
            ColorTarget.KEY_PRESSED -> uiState.currentTheme.keyPressedColor ?: uiState.currentTheme.accentColor
            ColorTarget.FUNCTION_KEYS -> uiState.currentTheme.functionKeyColor ?: uiState.currentTheme.keyBgColor
            ColorTarget.TOOLBAR_TEXT -> uiState.currentTheme.toolbarTextColor ?: uiState.currentTheme.keyTextColor
            ColorTarget.KEY_POPUP -> uiState.currentTheme.keyPopupColor ?: uiState.currentTheme.keyBgColor
            ColorTarget.SWIPE_TRAIL -> uiState.currentTheme.swipeTrailColor ?: uiState.currentTheme.accentColor
        }

        ColorPickerDialog(
            title = title,
            initialColorInt = initialColor,
            onColorSelected = { viewModel.onColorSelected(it) },
            onDismissRequest = { viewModel.closeColorPicker() }
        )
    }

    val navItems = remember {
        listOf(
            NavTabItem(0, "Overview", Icons.Rounded.SpaceDashboard),
            NavTabItem(1, "Appearance", Icons.Rounded.Palette),
            NavTabItem(2, "Intelligence", Icons.Rounded.AutoAwesome),
            NavTabItem(3, "Settings", Icons.Rounded.Tune)
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CkColors.canvas)
    ) {
        val isWideScreen = maxWidth >= 640.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Tablet / Desktop Navigation Rail
            if (isWideScreen && currentSubPage == null) {
                NavigationRail(
                    containerColor = CkColors.surface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    header = {
                        Box(
                            modifier = Modifier
                                .padding(vertical = CkSpace.md)
                                .size(38.dp)
                                .clip(RoundedCornerShape(CkRadius.sm))
                                .background(CkColors.accent.copy(alpha = 0.14f))
                                .border(1.dp, CkColors.accent.copy(alpha = 0.35f), RoundedCornerShape(CkRadius.sm)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Keyboard,
                                contentDescription = "CleverKeyboard",
                                tint = CkColors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                ) {
                    navItems.forEach { item ->
                        val selected = uiState.selectedTab == item.index
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(item.index) },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    style = CkType.meta.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = CkColors.accent,
                                selectedTextColor = CkColors.accent,
                                indicatorColor = CkColors.accent.copy(alpha = 0.12f),
                                unselectedIconColor = CkColors.textSecondary,
                                unselectedTextColor = CkColors.textSecondary
                            )
                        )
                    }
                }
                VerticalDivider(color = CkColors.borderSubtle, thickness = 1.dp)
            }

            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    if (currentSubPage != null) {
                        SubPageTopBar(
                            title = when (currentSubPage) {
                                "setup" -> "Keyboard Setup"
                                "typing" -> "Typing & Autocorrect"
                                "languages" -> "Languages"
                                "ai" -> "AI & Keys"
                                "voice" -> "Voice & Dictation"
                                "clipboard" -> "Clipboard & Screenshots"
                                "sound" -> "Sound & Haptics"
                                "privacy" -> "Privacy & Local Data"
                                "dictionary" -> "Dictionary & Shortcuts"
                                "app_theme" -> "App Appearance"
                                "about" -> "About"
                                else -> "Settings"
                            },
                            onBack = { currentSubPage = null }
                        )
                    } else if (!isWideScreen) {
                        // Subtle status bar spacing only on compact screens
                        Spacer(modifier = Modifier.statusBarsPadding())
                    }
                },
                bottomBar = {
                    if (!isWideScreen && currentSubPage == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CkColors.surface)
                                .navigationBarsPadding()
                        ) {
                            HorizontalDivider(color = CkColors.borderSubtle, thickness = 1.dp)
                            NavigationBar(
                                containerColor = CkColors.surface,
                                tonalElevation = 0.dp
                            ) {
                                navItems.forEach { item ->
                                    val selected = uiState.selectedTab == item.index
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(item.index) },
                                        icon = {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = item.label,
                                                style = CkType.meta.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                                ),
                                                maxLines = 1
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = CkColors.accent,
                                            selectedTextColor = CkColors.accent,
                                            indicatorColor = CkColors.accent.copy(alpha = 0.12f),
                                            unselectedIconColor = CkColors.textSecondary,
                                            unselectedTextColor = CkColors.textSecondary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .then(if (isWideScreen && currentSubPage == null) Modifier.statusBarsPadding() else Modifier)
                ) {
                    val navKey = currentSubPage ?: "tab_${uiState.selectedTab}"
                    AnimatedContent(
                        targetState = navKey,
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(150))
                        },
                        label = "shellNavTransition"
                    ) { destination ->
                        when (destination) {
                            "setup" -> KeyboardSetupSubPage(uiState = uiState)
                            "typing" -> IntelligenceScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                keyboardController = keyboardController,
                                scrollState = intelligenceScroll
                            )
                            "languages" -> LanguagesSubPage(viewModel = viewModel, uiState = uiState)
                            "ai" -> IntelligenceScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                keyboardController = keyboardController,
                                scrollState = intelligenceScroll
                            )
                            "voice" -> VoiceSubPage()
                            "clipboard" -> ClipboardSubPage(context = context)
                            "sound" -> SoundAndHapticSubPage(viewModel = viewModel, uiState = uiState)
                            "privacy" -> PrivacySubPage(context = context)
                            "dictionary" -> DictionarySubPage(context = context)
                            "app_theme" -> AppThemeSubPage(context = context)
                            "about" -> AboutSubPage()
                            "tab_1" -> AppearanceScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onPickPhoto = launchGalleryPhotoPicker,
                                scrollState = appearanceScroll
                            )
                            "tab_2" -> IntelligenceScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                keyboardController = keyboardController,
                                scrollState = intelligenceScroll
                            )
                            "tab_3" -> SettingsDirectoryScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                onOpenSubPage = { currentSubPage = it },
                                scrollState = settingsScroll
                            )
                            else -> OverviewScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                onOpenSubPage = { currentSubPage = it },
                                onSwitchTab = { tab -> viewModel.selectTab(tab) },
                                scrollState = overviewScroll
                            )
                        }
                    }
                }
            }
        }

        // Full-screen Wallpaper Studio modal overlay
        AnimatedVisibility(
            visible = activeWallpaperEditorUri != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 8 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 8 }
        ) {
            activeWallpaperEditorUri?.let { uri ->
                WallpaperEditorScreen(
                    sourceUri = uri,
                    viewModel = viewModel,
                    onDismiss = { activeWallpaperEditorUri = null },
                    onApplied = { activeWallpaperEditorUri = null }
                )
            }
        }
    }
}

@Composable
private fun SubPageTopBar(
    title: String,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CkColors.canvas)
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = CkSpace.md, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(CkColors.surface)
                        .border(1.dp, CkColors.borderSubtle, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = CkColors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = title,
                    style = CkType.screenTitle,
                    color = CkColors.textPrimary
                )
            }
        }
        HorizontalDivider(color = CkColors.borderSubtle.copy(alpha = 0.6f), thickness = 1.dp)
    }
}
