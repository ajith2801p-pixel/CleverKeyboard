package com.cleverkeyboard.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleverkeyboard.app.data.KeyboardTheme
import com.cleverkeyboard.app.data.ThemeManager
import com.cleverkeyboard.app.data.db.entity.CustomThemeEntity
import com.cleverkeyboard.app.ui.components.KeyboardLivePreview
import com.cleverkeyboard.app.ui.design.*
import com.cleverkeyboard.app.ui.viewmodel.ColorTarget
import com.cleverkeyboard.app.ui.viewmodel.SettingsUiState
import com.cleverkeyboard.app.ui.viewmodel.SettingsViewModel
import java.io.File
import kotlin.math.roundToInt

@Composable
fun AppearanceScreen(
    viewModel: SettingsViewModel,
    uiState: SettingsUiState,
    onPickPhoto: () -> Unit,
    scrollState: ScrollState = rememberScrollState()
) {
    val context = LocalContext.current
    val customThemes by remember { ThemeManager.getCustomThemesFlow(context) }.collectAsState(initial = emptyList())
    val savedWallpapers = remember(customThemes) {
        customThemes.filter { !it.photoPath.isNullOrBlank() && File(it.photoPath).exists() }
    }
    val activeAppTheme = com.cleverkeyboard.app.ui.theme.AppThemeManager.currentAppTheme.value
    val appPresets = remember { com.cleverkeyboard.app.ui.theme.AppThemePreset.ALL_PRESETS }

    val isCustomWallpaperActive = !uiState.currentTheme.photoPath.isNullOrBlank()
    var showColorCustomizations by remember { mutableStateOf(false) }

    val curatedPresets = remember {
        listOf(
            KeyboardTheme.OBSIDIAN to "Refined dark graphite surface",
            KeyboardTheme.TITANIUM_LUXURY to "Brushed titanium contrast",
            KeyboardTheme.PORCELAIN to "Architectural light canvas",
            KeyboardTheme.AURORA to "Deep slate with teal accent",
            KeyboardTheme.ONYX_STEALTH to "True black high-contrast keys",
            KeyboardTheme.NORDIC_FROST_PREM to "Cool Nordic light blue"
        )
    }

    CkPageContainer(scrollState = scrollState) {
        // Live Keyboard Preview
        CkSection(
            title = "Live Preview",
            caption = uiState.currentTheme.name
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(CkRadius.md))
                    .border(1.dp, CkColors.borderSubtle, RoundedCornerShape(CkRadius.md))
            ) {
                KeyboardLivePreview(
                    theme = uiState.currentTheme,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Saved Custom Photo Wallpapers Library
        CkSection(
            title = "My Wallpapers",
            caption = if (savedWallpapers.isEmpty()) {
                "Create & save custom keyboard wallpapers to switch anytime"
            } else {
                "${savedWallpapers.size} saved • tap any wallpaper to apply"
            },
            trailingAction = {
                CkButton(
                    text = "New Photo",
                    icon = Icons.Rounded.AddPhotoAlternate,
                    onClick = onPickPhoto
                )
            }
        ) {
            if (savedWallpapers.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .ckClickable { onPickPhoto() }
                        .padding(CkSpace.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(CkRadius.sm))
                            .background(CkColors.surfaceSubtle)
                            .border(1.dp, CkColors.borderSubtle, RoundedCornerShape(CkRadius.sm)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = CkColors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No saved wallpapers yet",
                            style = CkType.cardHeading,
                            color = CkColors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Choose a gallery photo to crop, blur, tint keys and save to your library.",
                            style = CkType.caption,
                            color = CkColors.textSecondary
                        )
                    }
                }
            } else {
                savedWallpapers.forEachIndexed { index, entity ->
                    val isSelected = uiState.currentTheme.id == entity.themeId ||
                        (!uiState.currentTheme.photoPath.isNullOrBlank() && uiState.currentTheme.photoPath == entity.photoPath)

                    SavedWallpaperRow(
                        entity = entity,
                        isSelected = isSelected,
                        onSelect = { viewModel.selectSavedCustomTheme(entity) },
                        onDelete = { viewModel.deleteCustomTheme(entity.themeId) }
                    )
                    if (index < savedWallpapers.lastIndex) {
                        CkHairlineDivider()
                    }
                }

                if (isCustomWallpaperActive) {
                    CkHairlineDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CkSpace.md, vertical = CkSpace.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Switch to a solid preset without deleting saved wallpapers",
                            style = CkType.meta,
                            color = CkColors.textMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(CkSpace.sm))
                        CkButton(
                            text = "Use Obsidian",
                            variant = CkButtonVariant.Secondary,
                            onClick = { viewModel.selectPreset(KeyboardTheme.OBSIDIAN) }
                        )
                    }
                }
            }
        }

        // Curated Themes
        CkSection(title = "Curated Themes") {
            curatedPresets.forEachIndexed { index, (theme, subtitle) ->
                val isSelected = uiState.currentTheme.id == theme.id && uiState.currentTheme.photoPath.isNullOrBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSelected) CkColors.accent.copy(alpha = 0.06f) else Color.Transparent)
                        .ckClickable { viewModel.selectPreset(theme) }
                        .padding(horizontal = CkSpace.md, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SwatchDot(Color(theme.keyboardBgColor))
                        SwatchDot(Color(theme.keyBgColor))
                        SwatchDot(Color(theme.accentColor))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = theme.name,
                            style = CkType.cardHeading,
                            color = CkColors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            style = CkType.caption,
                            color = CkColors.textSecondary
                        )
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
                if (index < curatedPresets.lastIndex) {
                    CkHairlineDivider()
                }
            }
        }

        // Custom Palette (Progressive disclosure)
        CkSection(
            title = "Custom Palette",
            caption = "Override individual key and surface colors",
            trailingAction = {
                TextButton(onClick = { showColorCustomizations = !showColorCustomizations }) {
                    Text(
                        text = if (showColorCustomizations) "Hide" else "Customize",
                        style = CkType.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = CkColors.accent
                    )
                }
            }
        ) {
            if (showColorCustomizations) {
                val colorItems = listOf(
                    Triple("Keyboard Background", ColorTarget.KEYBOARD_BG, uiState.currentTheme.keyboardBgColor),
                    Triple("Key Surface", ColorTarget.KEY_BG, uiState.currentTheme.keyBgColor),
                    Triple("Key Text", ColorTarget.KEY_TEXT, uiState.currentTheme.keyTextColor),
                    Triple("Accent & Enter Key", ColorTarget.ACCENT, uiState.currentTheme.accentColor)
                )
                colorItems.forEachIndexed { index, (label, target, colorInt) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .ckClickable { viewModel.openColorPicker(target) }
                            .padding(horizontal = CkSpace.md, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, style = CkType.body, color = CkColors.textPrimary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(CkSpace.sm)
                        ) {
                            Text(
                                text = String.format("#%06X", 0xFFFFFF and colorInt),
                                style = CkType.meta,
                                color = CkColors.textSecondary
                            )
                            SwatchDot(Color(colorInt), size = 24)
                        }
                    }
                    if (index < colorItems.lastIndex) {
                        CkHairlineDivider()
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .ckClickable { showColorCustomizations = true }
                        .padding(horizontal = CkSpace.md, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Background, keycap, text & accent colors",
                        style = CkType.supporting,
                        color = CkColors.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SwatchDot(Color(uiState.currentTheme.keyboardBgColor), size = 18)
                        SwatchDot(Color(uiState.currentTheme.keyBgColor), size = 18)
                        SwatchDot(Color(uiState.currentTheme.keyTextColor), size = 18)
                        SwatchDot(Color(uiState.currentTheme.accentColor), size = 18)
                    }
                }
            }
        }

        // Shape & Layout
        CkSection(title = "Shape & Layout") {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.md)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(CkSpace.sm)) {
                    Text("Key Shape", style = CkType.cardHeading, color = CkColors.textPrimary)
                    CkSegmentedControl(
                        options = listOf(
                            KeyboardTheme.KEY_SHAPE_ROUNDED to "Rounded",
                            KeyboardTheme.KEY_SHAPE_SQUARE to "Square",
                            KeyboardTheme.KEY_SHAPE_PILL to "Pill",
                            KeyboardTheme.KEY_SHAPE_SUPER_ROUNDED to "Smooth"
                        ),
                        selected = uiState.currentTheme.keyShape,
                        onSelect = { viewModel.setKeyShape(it) }
                    )
                }

                CkHairlineDivider(insetStart = 0.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Number Row (1–0)", style = CkType.cardHeading, color = CkColors.textPrimary)
                        Text(
                            text = "Always show dedicated numbers above QWERTY",
                            style = CkType.caption,
                            color = CkColors.textSecondary
                        )
                    }
                    Switch(
                        checked = uiState.isNumberRowEnabled,
                        onCheckedChange = { viewModel.toggleNumberRow(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CkColors.onAccent,
                            checkedTrackColor = CkColors.accent,
                            uncheckedThumbColor = CkColors.textMuted,
                            uncheckedTrackColor = CkColors.surfaceSubtle,
                            uncheckedBorderColor = CkColors.border
                        )
                    )
                }

                CkHairlineDivider(insetStart = 0.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Key Borders", style = CkType.cardHeading, color = CkColors.textPrimary)
                        Text(
                            text = "Show crisp keycap outlines",
                            style = CkType.caption,
                            color = CkColors.textSecondary
                        )
                    }
                    Switch(
                        checked = uiState.isKeyBordersEnabled,
                        onCheckedChange = { viewModel.setKeyBordersEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CkColors.onAccent,
                            checkedTrackColor = CkColors.accent,
                            uncheckedThumbColor = CkColors.textMuted,
                            uncheckedTrackColor = CkColors.surfaceSubtle,
                            uncheckedBorderColor = CkColors.border
                        )
                    )
                }

                CkHairlineDivider(insetStart = 0.dp)

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Keyboard Height", style = CkType.cardHeading, color = CkColors.textPrimary)
                        Text(
                            text = "${uiState.keyboardHeightPercent}%",
                            style = CkType.supporting.copy(fontWeight = FontWeight.SemiBold),
                            color = CkColors.accent
                        )
                    }
                    Slider(
                        value = uiState.keyboardHeightPercent.toFloat(),
                        onValueChange = { viewModel.setKeyboardHeight(it.toInt()) },
                        valueRange = 80f..130f,
                        steps = 9,
                        colors = SliderDefaults.colors(
                            thumbColor = CkColors.accent,
                            activeTrackColor = CkColors.accent,
                            inactiveTrackColor = CkColors.border
                        )
                    )
                }

                CkHairlineDivider(insetStart = 0.dp)

                Column(verticalArrangement = Arrangement.spacedBy(CkSpace.sm)) {
                    Text("Keyboard Dismiss Button", style = CkType.cardHeading, color = CkColors.textPrimary)
                    CkSegmentedControl(
                        options = listOf(
                            KeyboardTheme.DISMISS_AUTO to "Auto",
                            KeyboardTheme.DISMISS_ALWAYS to "Always",
                            KeyboardTheme.DISMISS_NEVER to "Off"
                        ),
                        selected = uiState.currentTheme.dismissButtonMode,
                        onSelect = { viewModel.setDismissButtonMode(it) }
                    )
                }
            }
        }

        // App Appearance (single home inside Appearance tab)
        CkSection(
            title = "App Appearance",
            caption = "Companion app surface palette (${activeAppTheme.name})"
        ) {
            appPresets.forEachIndexed { index, preset ->
                val isSelected = activeAppTheme.id == preset.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSelected) CkColors.accent.copy(alpha = 0.06f) else Color.Transparent)
                        .ckClickable { com.cleverkeyboard.app.ui.theme.AppThemeManager.setAppTheme(context, preset) }
                        .padding(horizontal = CkSpace.md, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SwatchDot(preset.bgStart, size = 18)
                        SwatchDot(preset.cardBg, size = 18)
                        SwatchDot(preset.accent, size = 18)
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
                if (index < appPresets.lastIndex) {
                    CkHairlineDivider()
                }
            }
        }
    }
}

@Composable
private fun SavedWallpaperRow(
    entity: CustomThemeEntity,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val thumbBitmap = remember(entity.photoPath) {
        val path = entity.photoPath
        if (!path.isNullOrBlank()) {
            try {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, opts)
                var sample = 1
                while (opts.outWidth / sample > 240) {
                    sample *= 2
                }
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) CkColors.accent.copy(alpha = 0.06f) else Color.Transparent)
            .ckClickable(onClick = onSelect)
            .padding(horizontal = CkSpace.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Wallpaper thumbnail + key tint preview
        Box(
            modifier = Modifier
                .width(68.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(CkRadius.xs))
                .background(Color.Black)
                .border(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) CkColors.accent else CkColors.border,
                    shape = RoundedCornerShape(CkRadius.xs)
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            thumbBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = entity.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = entity.photoDarkness.coerceIn(0f, 0.7f)))
            )
            // Mini key strip hint at bottom of thumbnail
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .weight(if (idx == 1) 1.6f else 1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if (idx == 2) Color(entity.accentColor)
                                else Color(entity.keyBgColor).copy(alpha = entity.keyOpacity.coerceIn(0.25f, 1f))
                            )
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CkSpace.sm)
            ) {
                Text(
                    text = entity.name,
                    style = CkType.cardHeading,
                    color = CkColors.textPrimary
                )
                if (isSelected) {
                    CkStatusBadge(label = "Active", tone = CkTone.Accent)
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Dim ${(entity.photoDarkness * 100).roundToInt()}% • Key opacity ${(entity.keyOpacity * 100).roundToInt()}%",
                style = CkType.meta,
                color = CkColors.textSecondary
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete wallpaper",
                tint = CkColors.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SwatchDot(color: Color, size: Int = 20) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, CkColors.border, CircleShape)
    )
}
