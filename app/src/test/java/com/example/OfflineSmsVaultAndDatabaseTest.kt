package com.example

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PesaLensLocalDatabase
import com.example.data.repository.LocalMpesaSmsRepository
import com.example.domain.importparser.MpesaSmsInboxScanner
import com.example.domain.importparser.MpesaSmsTemplateType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineSmsVaultAndDatabaseTest {

    private lateinit var context: Context
    private lateinit var db: PesaLensLocalDatabase
    private lateinit var smsRepo: LocalMpesaSmsRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PesaLensLocalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        smsRepo = LocalMpesaSmsRepository(db.mpesaSmsDao())
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    @Suppress("DEPRECATION")
    fun manifestDeclaresReadSmsAndNetworkPermissionsForGeminiChat() {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
            )
        } else {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }
        val permissions = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertTrue("Expected READ_SMS permission in manifest", permissions.contains(Manifest.permission.READ_SMS))
        assertTrue("Expected INTERNET permission for Firebase AI Logic chat", permissions.contains(Manifest.permission.INTERNET))
        assertTrue("Expected ACCESS_NETWORK_STATE permission for Firebase AI Logic", permissions.contains(Manifest.permission.ACCESS_NETWORK_STATE))
    }

    @Test
    fun parseCursor_filtersOnlyMpesaSendersAndDeduplicatesTransactionCodes() {
        val cursor = MatrixCursor(
            arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )
        )
        cursor.addRow(
            arrayOf<Any>(
                101L,
                "MPESA",
                "QGH7A1B2C3 Confirmed. Ksh2,500.00 sent to BRIAN OTIENO 0712345678 on 9/12/26 at 2:15 PM New M-PESA balance is Ksh12,400.00. Transaction cost, Ksh28.00.",
                1_765_280_100_000L
            )
        )
        cursor.addRow(
            arrayOf<Any>(
                102L,
                "M-PESA",
                "QGH7A1B2C3 Confirmed. Ksh2,500.00 sent to BRIAN OTIENO 0712345678 on 9/12/26 at 2:15 PM New M-PESA balance is Ksh12,400.00. Transaction cost, Ksh28.00.",
                1_765_280_100_000L
            )
        )
        cursor.addRow(
            arrayOf<Any>(
                103L,
                "Safaricom",
                "UA94K7L2MP Confirmed. Ksh4,200.00 sent to KPLC PREPAID for account 1423901122 on 9/12/26 at 10:05 AM New M-PESA balance is Ksh10,120.00. Transaction cost, Ksh23.00.",
                1_765_265_100_000L
            )
        )
        cursor.addRow(
            arrayOf<Any>(
                104L,
                "MPESA",
                "Your M-PESA verification OTP is 445566. Do not share with anyone.",
                1_765_260_000_000L
            )
        )

        val batch = cursor.use { MpesaSmsInboxScanner.parseCursor(it, "Africa/Nairobi") }
        assertEquals(3, batch.totalMpesaSmsRead)
        assertEquals(1, batch.parsedEntities.size)
        assertEquals(1, batch.intraBatchDuplicatesSkipped)
        assertEquals(1, batch.unparsedCount)
        assertEquals("QGH7A1B2C3", batch.parsedEntities.first().transactionCode)
        assertEquals(MpesaSmsTemplateType.SENT_MONEY, batch.parsedEntities.first().resolvedTemplateType)
    }

    @Test
    fun scanAndStoreInbox_queriesContentProviderStoresInRoomAndSkipsDuplicatesOnRescan() = runTest {
        Robolectric.setupContentProvider(FakeSmsInboxContentProvider::class.java, "sms")

        val firstScan = smsRepo.scanAndStoreInbox(context.contentResolver, "Africa/Nairobi").getOrThrow()
        assertEquals(2, firstScan.totalMessagesRead)
        assertEquals(2, firstScan.parsedCount)
        assertEquals(2, firstScan.newlySavedCount)
        assertEquals(0, firstScan.duplicatesSkippedCount)

        val stored = smsRepo.allSmsRecords.first()
        assertEquals(2, stored.size)
        assertTrue(stored.any { it.transactionCode == "QGH7Z9Y8X7" && it.counterpartyIdentifier == "1423901122" })
        assertTrue(stored.any { it.transactionCode == "UB81M4P9QR" && it.amountKes == 1850.0 })

        // Re-scan identical inbox: Room UNIQUE index on transaction_code must reject duplicates cleanly
        val secondScan = smsRepo.scanAndStoreInbox(context.contentResolver, "Africa/Nairobi").getOrThrow()
        assertEquals(2, secondScan.totalMessagesRead)
        assertEquals(0, secondScan.newlySavedCount)
        assertEquals(2, secondScan.duplicatesSkippedCount)

        smsRepo.markAsImported(listOf("QGH7Z9Y8X7"), "acc_mpesa")
        val updated = smsRepo.allSmsRecords.first()
        val importedItem = updated.first { it.transactionCode == "QGH7Z9Y8X7" }
        assertTrue(importedItem.importedToLedger)
        assertEquals("acc_mpesa", importedItem.linkedAccountId)
    }
}

class FakeSmsInboxContentProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val cols = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        return MatrixCursor(cols).apply {
            addRow(
                arrayOf<Any>(
                    1L,
                    "MPESA",
                    "QGH7Z9Y8X7 Confirmed. Ksh4,200.00 sent to KPLC PREPAID for account 1423901122 on 9/12/26 at 10:05 AM New M-PESA balance is Ksh10,120.00. Transaction cost, Ksh23.00.",
                    1_765_265_100_000L
                )
            )
            addRow(
                arrayOf<Any>(
                    2L,
                    "MPESA",
                    "UB81M4P9QR Confirmed. Ksh1,850.00 paid to NAIVAS SUPERMARKET WESTLANDS. on 9/12/26 at 6:40 PM.New M-PESA balance is Ksh8,270.00. Transaction cost, Ksh0.00.",
                    1_765_296_000_000L
                )
            )
            addRow(
                arrayOf<Any>(
                    3L,
                    "+254700000111",
                    "QGH7FAKE99 Confirmed. Ksh999.00 sent to SCAMMER on 9/12/26 at 7:00 PM.",
                    1_765_297_000_000L
                )
            )
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
