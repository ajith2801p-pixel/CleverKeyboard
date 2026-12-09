package com.cleverkeyboard.app.ui.screens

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
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleverkeyboard.app.ui.components.KeyboardLivePreview
import com.cleverkeyboard.app.ui.design.*
import com.cleverkeyboard.app.ui.viewmodel.SettingsUiState
import com.cleverkeyboard.app.ui.viewmodel.SettingsViewModel

@Composable
fun OverviewScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenSubPage: (String) -> Unit,
    onSwitchTab: (Int) -> Unit,
    scrollState: ScrollState = rememberScrollState()
) {
    val isActivated = uiState.isKeyboardEnabled && uiState.isKeyboardSelected

    CkPageContainer(scrollState = scrollState) {
        // Editorial header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CkSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CleverKeyboard",
                    style = CkType.pageTitle,
                    color = CkColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isActivated) CkColors.success else CkColors.warning)
                    )
                    Text(
                        text = if (isActivated) "Active input method" else "Setup required to type",
                        style = CkType.supporting,
                        color = CkColors.textSecondary
                    )
                }
            }
        }

        // Progressive disclosure: shown ONLY when keyboard is not enabled/selected
        if (!isActivated) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CkRadius.lg),
                color = CkColors.warning.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, CkColors.warning.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(CkSpace.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Finish keyboard activation",
                            style = CkType.cardHeading,
                            color = CkColors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Enable CleverKeyboard and set it as your default input method.",
                            style = CkType.caption,
                            color = CkColors.textSecondary
                        )
                    }
                    CkButton(
                        text = "Activate",
                        onClick = { onOpenSubPage("setup") }
                    )
                }
            }
        }

        // Primary Language Selector (single home across the companion app)
        CkSection(
            title = "Typing Language",
            caption = "Switch layout & predictive dictionary"
        ) {
            Box(modifier = Modifier.padding(CkSpace.md)) {
                CkSegmentedControl(
                    options = listOf(
                        "EN" to "English",
                        "TANG" to "Tanglish",
                        "TA" to "தமிழ்"
                    ),
                    selected = uiState.activeLanguage.uppercase().let {
                        if (it == "TANGLISH") "TANG" else it
                    },
                    onSelect = { viewModel.setActiveLanguage(it) }
                )
            }
        }

        // Clean Live Keyboard Snapshot (tap to customize in Appearance tab)
        CkSection(
            title = "Active Keyboard",
            caption = "${uiState.currentTheme.name} • Tap to customize"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(CkRadius.md))
                    .border(1.dp, CkColors.borderSubtle, RoundedCornerShape(CkRadius.md))
                    .ckClickable { onSwitchTab(1) }
            ) {
                KeyboardLivePreview(
                    theme = uiState.currentTheme,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 148.dp)
                )
            }
        }

        // Dedicated Tools (each listed only once here)
        CkSection(title = "Tools") {
            CkNavRow(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                title = "Dictionary & Shortcuts",
                subtitle = "Word lookup, learned vocabulary & text expansions",
                onClick = { onOpenSubPage("dictionary") }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkNavRow(
                icon = Icons.Rounded.ContentPaste,
                title = "Clipboard & Screenshots",
                subtitle = "History rules & recent screenshot strip",
                onClick = { onOpenSubPage("clipboard") }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkNavRow(
                icon = Icons.Rounded.Mic,
                title = "Voice & Dictation",
                subtitle = "Speech recognition & Tanglish voice capabilities",
                onClick = { onOpenSubPage("voice") }
            )
        }
    }
}
