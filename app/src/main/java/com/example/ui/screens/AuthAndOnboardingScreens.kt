package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.FinancialAccount
import com.example.domain.importparser.MpesaSmsSyncPreferences
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.StatusBadge

@Composable
fun GuidedSetupCard(
    onSavePreferences: (currency: String, country: String, timezone: String, datePattern: String, done: Boolean) -> Unit,
    onAddAccount: (FinancialAccount) -> Unit,
    onSyncMpesaAfterOnboarding: () -> Unit,
    onOpenImportTab: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(1) }
    var currency by remember { mutableStateOf("KES") }
    var country by remember { mutableStateOf("KE") }
    var accountName by remember { mutableStateOf("M-PESA") }
    var accountType by remember { mutableStateOf(AccountType.MPESA) }
    var balanceInput by remember { mutableStateOf("") }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        MpesaSmsSyncPreferences.markAskedSmsPermission(context)
        onSavePreferences(currency, country, "Africa/Nairobi", "dd/MM/yyyy", true)
        if (grants[Manifest.permission.READ_SMS] == true || MpesaSmsSyncPreferences.hasReadSmsPermission(context)) {
            onSyncMpesaAfterOnboarding()
        }
    }

    EditorialCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(
                text = "GUIDED SETUP • STEP $step OF 3",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
            TextButton(
                onClick = { onSavePreferences(currency, country, "Africa/Nairobi", "dd/MM/yyyy", true) },
                modifier = Modifier.testTag("skip_onboarding_button")
            ) {
                Text("Skip")
            }
        }
        Spacer(Modifier.height(8.dp))

        when (step) {
            1 -> {
                Text("Confirm your regional defaults", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "PesaLens defaults to Kenyan Shillings (KSh), DD/MM/YYYY dates, and Africa/Nairobi time—configurable anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("KES" to "KE", "UGX" to "UG", "TZS" to "TZ", "USD" to "US").forEach { (cur, ctry) ->
                        GlassFilterChip(
                            selected = currency == cur,
                            onClick = {
                                currency = cur
                                country = ctry
                            },
                            label = { Text(cur) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { step = 2 },
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_step1_next")
                ) {
                    Text("Continue to Account Setup")
                }
            }

            2 -> {
                Text("Add your first account or import statements", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                GlassTextField(
                    value = accountName,
                    onValueChange = { accountName = it },
                    label = { Text("Account Name (e.g., M-PESA, KCB, Cash)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(AccountType.MPESA, AccountType.BANK, AccountType.CASH).forEach { type ->
                        GlassFilterChip(
                            selected = accountType == type,
                            onClick = { accountType = type },
                            label = { Text(type.label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                GlassTextField(
                    value = balanceInput,
                    onValueChange = { balanceInput = it },
                    label = { Text("Current Balance ($currency)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassOutlinedButton(
                        onClick = {
                            onOpenImportTab()
                            step = 3
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import SMS / CSV")
                    }
                    Button(
                        onClick = {
                            val bal = balanceInput.replace(",", "").toDoubleOrNull()
                            if (bal != null && accountName.isNotBlank()) {
                                onAddAccount(
                                    FinancialAccount(
                                        name = accountName.trim(),
                                        accountType = accountType.name,
                                        balance = bal,
                                        currency = currency,
                                        localeTag = com.example.domain.engine.LocaleFormatter.resolveLocaleTag(country, currency),
                                        includeInAvailableCash = true
                                    )
                                )
                            }
                            step = 3
                        },
                        modifier = Modifier.weight(1f).testTag("onboarding_step2_next")
                    ) {
                        Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (balanceInput.isNotBlank()) "Save & Next" else "Next")
                    }
                }
            }

            else -> {
                Text("Connect real M-PESA SMS or start clean", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Allow local SMS access so PesaLens can automatically scan your real Safaricom M-PESA history and capture new confirmation messages in your offline SQLite ledger—with zero mock data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        if (MpesaSmsSyncPreferences.hasReadSmsPermission(context)) {
                            onSavePreferences(currency, country, "Africa/Nairobi", "dd/MM/yyyy", true)
                            onSyncMpesaAfterOnboarding()
                        } else {
                            MpesaSmsSyncPreferences.markAskedSmsPermission(context)
                            smsPermissionLauncher.launch(MpesaSmsSyncPreferences.requiredSmsPermissions())
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("onboarding_connect_mpesa_button")
                ) {
                    Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Connect M-PESA SMS & Finish")
                }
                Spacer(Modifier.height(8.dp))
                GlassOutlinedButton(
                    onClick = {
                        onSavePreferences(currency, country, "Africa/Nairobi", "dd/MM/yyyy", true)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("finish_onboarding_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Finish Setup Clean")
                }
            }
        }
    }
}
