package com.cleverkeyboard.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cleverkeyboard.app.autofill.UserAutofillManager
import com.cleverkeyboard.app.intelligence.TanglishOutputMode
import com.cleverkeyboard.app.ui.design.*
import com.cleverkeyboard.app.ui.viewmodel.SettingsUiState
import com.cleverkeyboard.app.ui.viewmodel.SettingsViewModel

@Composable
fun IntelligenceScreen(
    viewModel: SettingsViewModel,
    uiState: SettingsUiState,
    keyboardController: SoftwareKeyboardController?,
    scrollState: ScrollState = rememberScrollState()
) {
    val context = LocalContext.current
    var isApiKeyVisible by remember { mutableStateOf(false) }
    var showQuickFillEditor by remember { mutableStateOf(false) }

    var firstName by remember { mutableStateOf(UserAutofillManager.getSavedFirstName(context)) }
    var fullName by remember { mutableStateOf(UserAutofillManager.getSavedFullName(context)) }
    var phoneNumber by remember { mutableStateOf(UserAutofillManager.getSavedPhone(context)) }
    var profileSavedMsg by remember { mutableStateOf<String?>(null) }

    CkPageContainer(scrollState = scrollState) {
        // 1. API Keys & Cloud AI
        CkSection(
            title = "Cloud AI & Keys",
            caption = "Powers AI Write, Smart Reply, Fix Grammar, Short/Long & Translate",
            trailingAction = {
                CkStatusBadge(
                    label = if (uiState.hasApiKey) "Connected" else "Optional",
                    tone = if (uiState.hasApiKey) CkTone.Success else CkTone.Neutral
                )
            }
        ) {
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
            ) {
                CkTextField(
                    value = uiState.apiKey,
                    onValueChange = { viewModel.onApiKeyChanged(it) },
                    label = "Gemini API Key",
                    placeholder = "AIzaSy...",
                    visualTransformation = if (isApiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { isApiKeyVisible = !isApiKeyVisible }) {
                            Icon(
                                imageVector = if (isApiKeyVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = "Toggle key visibility",
                                tint = CkColors.textSecondary
                            )
                        }
                    }
                )

                CkTextField(
                    value = uiState.tenorApiKey,
                    onValueChange = { viewModel.onTenorApiKeyChanged(it) },
                    label = "Tenor GIF API Key (Optional)",
                    placeholder = "Live online GIF search key",
                    visualTransformation = if (isApiKeyVisible) VisualTransformation.None else PasswordVisualTransformation()
                )

                CkInlineNotice(message = uiState.apiKeySavedMessage, tone = CkTone.Success)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey"))
                            context.startActivity(intent)
                        }
                    ) {
                        Text(
                            text = "Get Gemini Key",
                            style = CkType.supporting.copy(fontWeight = FontWeight.Medium),
                            color = CkColors.accent
                        )
                    }

                    CkButton(
                        text = "Save Keys",
                        onClick = {
                            keyboardController?.hide()
                            viewModel.saveApiKey()
                        }
                    )
                }
            }
        }

        // 2. Smart Intelligence Engines
        CkSection(
            title = "AI & Language Intelligence",
            caption = "On-device predictions, grammar fixes & Tanglish behavior"
        ) {
            CkToggleRow(
                icon = Icons.Rounded.Psychology,
                title = "Context-Aware Prediction",
                subtitle = "Analyze recent sentence context for next-word suggestions",
                checked = uiState.isContextPredictionEnabled,
                onCheckedChange = { viewModel.toggleContextPrediction(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.Rounded.AutoStories,
                title = "Vocabulary Learning",
                subtitle = "Learn typed words locally (paused in password fields)",
                checked = uiState.isPersonalizedLearningEnabled,
                onCheckedChange = { viewModel.togglePersonalizedLearning(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.Rounded.Spellcheck,
                title = "Real-Time Grammar Check",
                subtitle = "Suggest grammar and punctuation fixes inline",
                checked = uiState.isGrammarCheckEnabled,
                onCheckedChange = { viewModel.toggleGrammarCheck(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.Rounded.AutoFixHigh,
                title = "Sentence Completion",
                subtitle = "Offer quick phrase completions as you type",
                checked = uiState.isSentenceCompletionEnabled,
                onCheckedChange = { viewModel.toggleSentenceCompletion(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.AutoMirrored.Rounded.Label,
                title = "Show AI Toolbar Labels",
                subtitle = "Display text captions underneath top keyboard icons",
                checked = uiState.isAiToolbarLabelsEnabled,
                onCheckedChange = { viewModel.toggleAiToolbarLabels(it) }
            )
            CkHairlineDivider()
            Column(
                modifier = Modifier.padding(CkSpace.md),
                verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
            ) {
                Text(
                    text = "Tanglish Translation Output",
                    style = CkType.cardHeading,
                    color = CkColors.textPrimary
                )
                CkSegmentedControl(
                    options = listOf(
                        TanglishOutputMode.ENGLISH.name to "English",
                        TanglishOutputMode.TAMIL.name to "தமிழ்",
                        TanglishOutputMode.TANGLISH.name to "Tanglish"
                    ),
                    selected = uiState.tanglishOutputMode,
                    onSelect = { modeName ->
                        val resolved = TanglishOutputMode.values().firstOrNull { it.name == modeName }
                            ?: TanglishOutputMode.ENGLISH
                        viewModel.setTanglishOutputMode(resolved)
                    }
                )
            }
        }

        // 3. Typing & Autocorrect Behavior
        CkSection(title = "Typing & Autocorrect") {
            CkToggleRow(
                icon = Icons.Rounded.CheckCircleOutline,
                title = "Smart Auto-Correct",
                subtitle = "Correct typos for English, Tamil & Tanglish",
                checked = uiState.isAutoCorrectEnabled,
                onCheckedChange = { viewModel.toggleAutoCorrect(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.Rounded.Lightbulb,
                title = "Next Word Prediction",
                subtitle = "Suggest likely next words across the top strip",
                checked = uiState.isNextWordPredictionEnabled,
                onCheckedChange = { viewModel.toggleNextWordPrediction(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.Rounded.KeyboardCapslock,
                title = "Auto Capitalization",
                subtitle = "Capitalize the first letter of new sentences",
                checked = uiState.isAutoCapitalizationEnabled,
                onCheckedChange = { viewModel.toggleAutoCapitalization(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.Rounded.SpaceBar,
                title = "Smart Punctuation",
                subtitle = "Double-tap Space for period and clean spacing",
                checked = uiState.isSmartPunctuationEnabled,
                onCheckedChange = { viewModel.toggleSmartPunctuation(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.Rounded.Gesture,
                title = "Swipe Typing",
                subtitle = "Slide across keys to form words rapidly",
                checked = uiState.isSwipeTypingEnabled,
                onCheckedChange = { viewModel.toggleSwipeTyping(it) }
            )
            CkHairlineDivider(insetStart = 66.dp)
            CkToggleRow(
                icon = Icons.Rounded.Pin,
                title = "Auto Number Pad for OTP",
                subtitle = "Open calculator keypad automatically on PIN & phone fields",
                checked = uiState.isAutoNumPadEnabled,
                onCheckedChange = { viewModel.toggleAutoNumPad(it) }
            )
        }

        // 4. Progressive disclosure: Quick-Fill Profile
        CkSection(
            title = "Quick-Fill Profile",
            caption = "Suggest your own name or phone on empty form fields",
            trailingAction = {
                TextButton(onClick = { showQuickFillEditor = !showQuickFillEditor }) {
                    Text(
                        text = if (showQuickFillEditor) "Hide" else "Configure",
                        style = CkType.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = CkColors.accent
                    )
                }
            }
        ) {
            if (showQuickFillEditor) {
                Column(
                    modifier = Modifier.padding(CkSpace.md),
                    verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
                ) {
                    CkTextField(
                        value = firstName,
                        onValueChange = { firstName = it; profileSavedMsg = null },
                        label = "First Name / Nickname"
                    )
                    CkTextField(
                        value = fullName,
                        onValueChange = { fullName = it; profileSavedMsg = null },
                        label = "Full Name"
                    )
                    CkTextField(
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it; profileSavedMsg = null },
                        label = "Phone Number"
                    )
                    CkInlineNotice(message = profileSavedMsg, tone = CkTone.Success)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        CkButton(
                            text = "Clear",
                            variant = CkButtonVariant.Danger,
                            onClick = {
                                firstName = ""
                                fullName = ""
                                phoneNumber = ""
                                UserAutofillManager.saveUserName(context, "", "")
                                UserAutofillManager.saveUserPhone(context, "")
                                profileSavedMsg = "Quick-fill profile cleared"
                            }
                        )
                        CkButton(
                            text = "Save Profile",
                            onClick = {
                                UserAutofillManager.saveUserName(context, firstName, fullName)
                                UserAutofillManager.saveUserPhone(context, phoneNumber)
                                profileSavedMsg = "Quick-fill profile saved"
                            }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .ckClickable { showQuickFillEditor = true }
                        .padding(horizontal = CkSpace.md, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val configured = listOf(firstName, fullName, phoneNumber).any { it.isNotBlank() }
                    Text(
                        text = if (configured) "Personal quick-fill details configured" else "Not configured (optional)",
                        style = CkType.supporting,
                        color = CkColors.textSecondary
                    )
                    CkStatusBadge(
                        label = if (configured) "Saved" else "Empty",
                        tone = if (configured) CkTone.Success else CkTone.Neutral
                    )
                }
            }
        }
    }
}
