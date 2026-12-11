package com.example

import com.example.data.model.FinancialAccount
import com.example.data.model.TransactionType
import com.example.domain.engine.EastAfricanCurrency
import com.example.domain.engine.EastAfricanFxEngine
import com.example.domain.engine.FxRateSource
import com.example.domain.engine.FxRatesSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EastAfricanFxEngineTest {

    private val marketSnapshot = FxRatesSnapshot(
        ratesPerKes = mapOf(
            "KES" to 1.0,
            "TZS" to 20.0,
            "UGX" to 28.0,
            "RWF" to 10.5
        ),
        rateSource = FxRateSource.LIVE,
        lastUpdatedMillis = 1_700_000_000_000L
    )

    @Test
    fun `cross rate conversion works across KES TZS UGX RWF`() {
        val tzsToKes = EastAfricanFxEngine.convert(
            amount = 40_000.0,
            from = EastAfricanCurrency.TZS,
            to = EastAfricanCurrency.KES,
            snapshot = marketSnapshot
        )
        assertEquals(2_000.0, tzsToKes.convertedAmount, 0.01)
        assertEquals(0.05, tzsToKes.effectiveUnitRate, 0.0001)
        assertFalse(tzsToKes.isCustomRate)
        assertEquals(FxRateSource.LIVE, tzsToKes.source)

        val ugxToRwf = EastAfricanFxEngine.convert(
            amount = 28_000.0,
            from = EastAfricanCurrency.UGX,
            to = EastAfricanCurrency.RWF,
            snapshot = marketSnapshot
        )
        assertEquals(10_500.0, ugxToRwf.convertedAmount, 0.01)

        val sameCurrency = EastAfricanFxEngine.convert(
            amount = 1_500.0,
            from = EastAfricanCurrency.KES,
            to = EastAfricanCurrency.KES,
            snapshot = marketSnapshot
        )
        assertEquals(1_500.0, sameCurrency.convertedAmount, 0.01)
        assertEquals(1.0, sameCurrency.effectiveUnitRate, 0.0001)
    }

    @Test
    fun `custom pair override applies forward and reciprocal rate when swapped`() {
        val customSnapshot = marketSnapshot.copy(
            customPairOverrides = mapOf(
                EastAfricanFxEngine.pairKey(EastAfricanCurrency.KES, EastAfricanCurrency.TZS) to 21.5
            )
        )

        val forward = EastAfricanFxEngine.convert(
            amount = 1_000.0,
            from = EastAfricanCurrency.KES,
            to = EastAfricanCurrency.TZS,
            snapshot = customSnapshot
        )
        assertTrue(forward.isCustomRate)
        assertEquals(FxRateSource.CUSTOM, forward.source)
        assertEquals(21_500.0, forward.convertedAmount, 0.01)

        val swapped = EastAfricanFxEngine.convert(
            amount = 21_500.0,
            from = EastAfricanCurrency.TZS,
            to = EastAfricanCurrency.KES,
            snapshot = customSnapshot
        )
        assertTrue(swapped.isCustomRate)
        assertEquals(FxRateSource.CUSTOM, swapped.source)
        assertEquals(1_000.0, swapped.convertedAmount, 0.01)
    }

    @Test
    fun `sanitizes commas and handles invalid or empty input safely`() {
        val commaInput = EastAfricanFxEngine.convert(
            rawAmount = " 12,500.50 ",
            from = EastAfricanCurrency.KES,
            to = EastAfricanCurrency.TZS,
            snapshot = marketSnapshot
        )
        assertEquals(12_500.50, commaInput.amountInput, 0.001)
        assertEquals(250_010.0, commaInput.convertedAmount, 0.01)

        val emptyInput = EastAfricanFxEngine.convert(
            rawAmount = "",
            from = EastAfricanCurrency.KES,
            to = EastAfricanCurrency.UGX,
            snapshot = marketSnapshot
        )
        assertEquals(0.0, emptyInput.amountInput, 0.001)
        assertEquals(0.0, emptyInput.convertedAmount, 0.001)

        val garbageInput = EastAfricanFxEngine.convert(
            rawAmount = "abc...",
            from = EastAfricanCurrency.KES,
            to = EastAfricanCurrency.RWF,
            snapshot = marketSnapshot
        )
        assertEquals(0.0, garbageInput.amountInput, 0.001)
        assertEquals(0.0, garbageInput.convertedAmount, 0.001)
    }

    @Test
    fun `parseLiveRatesJson parses valid response and rejects incomplete payloads`() {
        val validJson = """
            {
              "result": "success",
              "base_code": "KES",
              "rates": {
                "KES": 1,
                "TZS": 20.45,
                "UGX": 28.92,
                "RWF": 10.74,
                "USD": 0.0077
              }
            }
        """.trimIndent()

        val success = EastAfricanFxEngine.parseLiveRatesJson(validJson)
        assertTrue(success.isSuccess)
        val rates = success.getOrThrow()
        assertEquals(1.0, rates.getValue("KES"), 0.0001)
        assertEquals(20.45, rates.getValue("TZS"), 0.0001)
        assertEquals(28.92, rates.getValue("UGX"), 0.0001)
        assertEquals(10.74, rates.getValue("RWF"), 0.0001)

        val missingCurrencyJson = """
            {
              "result": "success",
              "rates": {
                "KES": 1,
                "TZS": 20.45,
                "UGX": 28.92
              }
            }
        """.trimIndent()
        assertTrue(EastAfricanFxEngine.parseLiveRatesJson(missingCurrencyJson).isFailure)
        assertTrue(EastAfricanFxEngine.parseLiveRatesJson("").isFailure)
    }

    @Test
    fun `buildTransactionPrefill selects matching account or falls back to workspace currency`() {
        val kesAccount = FinancialAccount(
            id = "acc_kes",
            name = "M-PESA",
            currency = "KES",
            balance = 25_000.0
        )
        val ugxAccount = FinancialAccount(
            id = "acc_ugx",
            name = "Kampala Wallet",
            currency = "UGX",
            balance = 400_000.0
        )

        val conversionToUgx = EastAfricanFxEngine.convert(
            amount = 1_000.0,
            from = EastAfricanCurrency.KES,
            to = EastAfricanCurrency.UGX,
            snapshot = marketSnapshot
        )
        val prefillMatched = EastAfricanFxEngine.buildTransactionPrefill(
            conversion = conversionToUgx,
            accounts = listOf(kesAccount, ugxAccount),
            workspaceCurrencyCode = "KES",
            snapshot = marketSnapshot
        )
        assertEquals("acc_ugx", prefillMatched.preferredAccountId)
        assertEquals(28_000.0, prefillMatched.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, prefillMatched.txType)
        assertTrue(prefillMatched.description.contains("KES") && prefillMatched.description.contains("UGX"))
        assertNotNull(prefillMatched.notes)
        assertTrue(prefillMatched.notes!!.contains("Cross-border FX:"))

        // When no RWF account exists, falls back to workspace KES account and converts into KES
        val tzsToRwf = EastAfricanFxEngine.convert(
            amount = 20_000.0,
            from = EastAfricanCurrency.TZS,
            to = EastAfricanCurrency.RWF,
            snapshot = marketSnapshot
        )
        val prefillFallback = EastAfricanFxEngine.buildTransactionPrefill(
            conversion = tzsToRwf,
            accounts = listOf(kesAccount),
            workspaceCurrencyCode = "KES",
            snapshot = marketSnapshot
        )
        assertEquals("acc_kes", prefillFallback.preferredAccountId)
        assertEquals(1_000.0, prefillFallback.amount, 0.01)
        assertTrue(prefillFallback.notes!!.contains("TZS") && prefillFallback.notes.contains("RWF"))
    }
}
