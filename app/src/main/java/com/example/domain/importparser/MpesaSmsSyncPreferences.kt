package com.example.domain.importparser

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object MpesaSmsSyncPreferences {

    private const val PREFS_NAME = "pesalens_sms_prefs"
    private const val KEY_ASKED_READ_SMS = "asked_read_sms"
    private const val KEY_AUTO_IMPORT_ENABLED = "auto_import_sms_enabled"
    private const val KEY_COMBINE_SMS_FEE = "combine_sms_fee"
    private const val KEY_LAST_AUTO_SYNC_MILLIS = "last_auto_sync_millis"

    const val DEFAULT_AUTO_SYNC_COOLDOWN_MILLIS = 30_000L

    fun requiredSmsPermissions(): Array<String> = arrayOf(
        Manifest.permission.READ_SMS,
        Manifest.permission.RECEIVE_SMS
    )

    fun hasReadSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

    fun hasReceiveSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED

    fun hasAllSmsSyncPermissions(context: Context): Boolean =
        hasReadSmsPermission(context) && hasReceiveSmsPermission(context)

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAskedSmsPermission(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ASKED_READ_SMS, false)

    fun markAskedSmsPermission(context: Context) {
        prefs(context).edit().putBoolean(KEY_ASKED_READ_SMS, true).apply()
    }

    fun isAutoImportEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_IMPORT_ENABLED, true)

    fun setAutoImportEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_IMPORT_ENABLED, enabled).apply()
    }

    fun isCombineFeeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_COMBINE_SMS_FEE, false)

    fun setCombineFeeEnabled(context: Context, combine: Boolean) {
        prefs(context).edit().putBoolean(KEY_COMBINE_SMS_FEE, combine).apply()
    }

    fun getLastAutoSyncMillis(context: Context): Long =
        prefs(context).getLong(KEY_LAST_AUTO_SYNC_MILLIS, 0L)

    fun recordAutoSyncMillis(context: Context, millis: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_AUTO_SYNC_MILLIS, millis).apply()
    }

    fun shouldRunAutoSync(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        cooldownMillis: Long = DEFAULT_AUTO_SYNC_COOLDOWN_MILLIS
    ): Boolean {
        if (!hasReadSmsPermission(context) || !isAutoImportEnabled(context)) return false
        val last = getLastAutoSyncMillis(context)
        return (nowMillis - last) >= cooldownMillis
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
