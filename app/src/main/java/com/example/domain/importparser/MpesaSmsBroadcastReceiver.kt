package com.example.domain.importparser

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.data.repository.MpesaSmsAutoImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MpesaSmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val smsMessages = runCatching {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        }.getOrNull() ?: return

        if (smsMessages.isEmpty()) return

        val rawPairs = smsMessages.mapNotNull { msg ->
            val sender = msg.displayOriginatingAddress ?: msg.originatingAddress ?: ""
            val body = msg.displayMessageBody ?: msg.messageBody ?: ""
            if (body.isBlank()) null else sender to body
        }
        if (rawPairs.isEmpty()) return

        val timestamp = smsMessages.firstOrNull()?.timestampMillis?.takeIf { it > 0L }
            ?: System.currentTimeMillis()

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MpesaSmsAutoImporter.handleIncomingBroadcastMessages(
                    context = appContext,
                    rawMessages = rawPairs,
                    timestampMillis = timestamp
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Failed processing incoming M-PESA SMS broadcast", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "MpesaSmsReceiver"
    }
}
