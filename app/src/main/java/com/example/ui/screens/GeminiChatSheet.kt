package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.ai.ChatMessage
import com.example.domain.ai.ChatPersona
import com.example.domain.ai.ChatbotUiState
import com.example.domain.ai.VoiceSpeechLanguage
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassChromeDivider
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassTextField
import com.example.ui.components.GlassTonalButton
import com.example.ui.components.KenyanFlagRibbon
import com.example.ui.components.StatusBadge
import com.example.ui.components.rememberAskAiVoiceController
import com.example.ui.theme.PesaLensThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeminiChatSheet(
    chatState: ChatbotUiState,
    hasWorkspaceData: Boolean,
    onSelectPersona: (ChatPersona) -> Unit,
    onToggleFinancialSummary: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onClearChat: () -> Unit,
    onRetryLast: () -> Unit,
    onDismiss: () -> Unit
) {
    val glass = PesaLensThemeTokens.glass
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val voiceController = rememberAskAiVoiceController(
        currentDraft = draftText,
        onDraftChange = { updated -> draftText = updated }
    )

    LaunchedEffect(
        chatState.messages.size,
        chatState.messages.lastOrNull()?.text?.length
    ) {
        if (chatState.messages.isNotEmpty()) {
            listState.animateScrollToItem(chatState.messages.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            voiceController.stopListening()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = glass.glassDialog,
        contentColor = MaterialTheme.colorScheme.onSurface,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier.testTag("gemini_chat_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.chatbot_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${chatState.activePersona.title} • ${chatState.activePersona.badgeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (chatState.messages.isNotEmpty()) {
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear conversation"
                        )
                    }
                }
                IconButton(
                    onClick = {
                        voiceController.stopListening()
                        onDismiss()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close chat"
                    )
                }
            }

            KenyanFlagRibbon(height = 2.5.dp)

            // Persona Role Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ChatPersona.entries) { persona ->
                    GlassFilterChip(
                        selected = chatState.activePersona == persona,
                        onClick = { onSelectPersona(persona) },
                        label = { Text(persona.title, maxLines = 1) },
                        modifier = Modifier.testTag("chat_persona_${persona.name.lowercase()}")
                    )
                }
            }

            // Opt-in Anonymized Financial Context Toggle
            if (hasWorkspaceData) {
                Surface(
                    color = glass.glassChip.copy(alpha = 0.72f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = glass.positive,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Include Anonymized Summary",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(
                                    text = "KSh totals only • M-PESA SMS text stays local",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = chatState.includeFinancialSummary,
                            onCheckedChange = onToggleFinancialSummary,
                            modifier = Modifier.testTag("chat_summary_toggle")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            GlassChromeDivider()

            // Conversation Thread
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (chatState.messages.isEmpty()) {
                    item {
                        EditorialCard(
                            showKenyanRibbon = true,
                            showShieldWatermark = true
                        ) {
                            StatusBadge(
                                text = "FREE TIER • ZERO API KEY",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Ask ${chatState.activePersona.title}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Multi-turn financial coaching powered by Gemini Hydrogen & Flash-Lite. Conversation context stays active across follow-ups.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Try a quick prompt:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                chatState.activePersona.starterPrompts.forEachIndexed { idx, prompt ->
                                    GlassTonalButton(
                                        onClick = { onSendMessage(prompt) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("chat_starter_$idx")
                                    ) {
                                        Text(
                                            text = prompt,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(chatState.messages, key = { it.id }) { msg ->
                        ChatBubble(
                            message = msg,
                            onRetry = onRetryLast
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !chatState.errorBanner.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = chatState.errorBanner.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onRetryLast,
                        modifier = Modifier.testTag("chat_error_retry_button")
                    ) {
                        Text("Retry")
                    }
                }
            }

            AnimatedVisibility(visible = voiceController.isListening) {
                val animatedRms by animateFloatAsState(
                    targetValue = voiceController.rmsLevel.coerceIn(0.08f, 1f),
                    label = "voiceRmsLevel"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glass.crimsonAccent.copy(alpha = 0.14f))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("voice_listening_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = glass.crimsonAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "${stringResource(R.string.voice_listening_label)} (${voiceController.selectedLanguage.displayName})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.voice_review_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(
                            onClick = voiceController::stopListening,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("voice_stop_button")
                        ) {
                            Text(stringResource(R.string.voice_stop_label))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { animatedRms },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = glass.crimsonAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            AnimatedVisibility(visible = !voiceController.errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("voice_error_banner"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = voiceController.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (voiceController.permissionDeniedPermanently) {
                        TextButton(
                            onClick = voiceController::openAppSettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("voice_open_settings_button")
                        ) {
                            Text(stringResource(R.string.voice_open_settings))
                        }
                    }
                    IconButton(
                        onClick = voiceController::dismissError,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss voice notice",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            GlassChromeDivider()

            // Speech Language Toggle (English / Kiswahili)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Voice:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                VoiceSpeechLanguage.entries.forEach { lang ->
                    GlassFilterChip(
                        selected = voiceController.selectedLanguage == lang,
                        onClick = { voiceController.selectLanguage(lang) },
                        label = {
                            Text(
                                text = "${lang.shortLabel} • ${lang.displayName}",
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("voice_lang_${lang.shortLabel.lowercase()}")
                    )
                }
            }

            // Message Composer (Text + Voice Mic + Send)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    label = { Text(stringResource(R.string.chatbot_input_placeholder)) },
                    singleLine = false,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )
                FilledTonalIconButton(
                    onClick = voiceController::toggleMic,
                    enabled = !chatState.isSending,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (voiceController.isListening) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = if (voiceController.isListening) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    ),
                    modifier = Modifier
                        .size(50.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("chat_mic_button")
                ) {
                    Icon(
                        imageVector = if (voiceController.isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = stringResource(
                            if (voiceController.isListening) R.string.voice_mic_stop_cd else R.string.voice_mic_start_cd
                        )
                    )
                }
                FilledIconButton(
                    onClick = {
                        voiceController.stopListening()
                        val toSend = draftText.trim()
                        if (toSend.isNotBlank()) {
                            draftText = ""
                            onSendMessage(toSend)
                        }
                    },
                    enabled = !chatState.isSending && draftText.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("chat_send_button")
                ) {
                    if (chatState.isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send message"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    onRetry: () -> Unit
) {
    val glass = PesaLensThemeTokens.glass
    val align = if (message.isUser) Alignment.CenterEnd else Alignment.CenterStart
    val bubbleShape = if (message.isUser) {
        RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
    } else {
        RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    }
    val container = when {
        message.isUser -> MaterialTheme.colorScheme.secondaryContainer
        message.isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
        else -> glass.glassSurface
    }
    val contentColor = when {
        message.isUser -> MaterialTheme.colorScheme.onSecondaryContainer
        message.isError -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        message.isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
        message.isUser -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
        else -> glass.glassRimBorder
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = align
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .clip(bubbleShape)
                .background(container)
                .border(BorderStroke(1.dp, borderColor), bubbleShape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!message.isUser) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (message.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (message.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = message.modelBadge ?: "Gemini Coach",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (message.isStreaming && message.text.isBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Thinking…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor
                )
            }

            if (message.isError) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("chat_retry_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retry")
                }
            }
        }
    }
}
