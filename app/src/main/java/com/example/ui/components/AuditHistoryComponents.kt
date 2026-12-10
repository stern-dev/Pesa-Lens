package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AuditAction
import com.example.data.model.AuditTrailEntry
import com.example.domain.engine.LocaleFormatter
import com.example.ui.theme.PesaLensThemeTokens

@Composable
fun CurrencyLocaleSelectorRow(
    selectedCurrency: String,
    selectedLocaleTag: String,
    onSelect: (currency: String, localeTag: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val presets = LocaleFormatter.currencyPresets
    val matchedPreset = presets.firstOrNull {
        it.currencyCode.equals(selectedCurrency, ignoreCase = true) &&
            it.localeTag.equals(selectedLocaleTag, ignoreCase = true)
    } ?: presets.firstOrNull { it.currencyCode.equals(selectedCurrency, ignoreCase = true) }

    Column(modifier = modifier.fillMaxWidth()) {
        GlassOutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("currency_locale_selector")
        ) {
            Icon(
                imageVector = Icons.Rounded.Language,
                contentDescription = "Select currency and locale",
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Currency & Locale: ${matchedPreset?.label ?: "$selectedCurrency ($selectedLocaleTag)"}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        GlassDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            presets.forEach { preset ->
                DropdownMenuItem(
                    text = { Text("${preset.label} • ${LocaleFormatter.currencyPrefix(preset.currencyCode)}") },
                    onClick = {
                        onSelect(preset.currencyCode, preset.localeTag)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun AuditHistorySection(
    revision: Int,
    lastModifiedAction: AuditAction,
    lastModifiedSummary: String,
    auditTrail: List<AuditTrailEntry>,
    datePattern: String,
    timezoneId: String,
    localeTag: String,
    modifier: Modifier = Modifier
) {
    val glass = PesaLensThemeTokens.glass
    var expanded by remember { mutableStateOf(false) }
    val orderedEntries = remember(auditTrail) {
        auditTrail.sortedByDescending { it.revision }
    }
    val shape = MaterialTheme.shapes.medium

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(glass.glassChip.copy(alpha = 0.72f))
            .border(BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.65f)), shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("audit_history_toggle"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = "Audit history",
                    tint = glass.goldAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusBadge(
                            text = "Rev #${revision.coerceAtLeast(1)}",
                            containerColor = glass.goldAccent.copy(alpha = 0.22f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = lastModifiedAction.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (lastModifiedSummary.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = lastModifiedSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (expanded) 3 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse change history" else "Expand change history",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassChromeDivider()
                if (orderedEntries.isEmpty()) {
                    Text(
                        text = "No detailed audit entries yet. Saving changes will start recording revision history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                } else {
                    orderedEntries.forEach { entry ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(glass.glassSurface.copy(alpha = 0.58f))
                                .border(
                                    BorderStroke(0.75.dp, glass.glassRimBorder.copy(alpha = 0.45f)),
                                    MaterialTheme.shapes.small
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Rev #${entry.revision} • ${entry.resolvedAction.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = LocaleFormatter.formatDateTime(
                                            epochMillis = entry.timestampMillis,
                                            datePattern = datePattern,
                                            timezoneId = timezoneId,
                                            localeTag = localeTag
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = entry.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (entry.actorLabel.isNotBlank()) {
                                    Text(
                                        text = "By ${entry.actorLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
