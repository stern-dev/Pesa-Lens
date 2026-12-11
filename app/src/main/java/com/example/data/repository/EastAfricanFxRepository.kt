package com.example.data.repository

import android.content.Context
import com.example.domain.engine.EastAfricanCurrency
import com.example.domain.engine.EastAfricanFxEngine
import com.example.domain.engine.FxRateSource
import com.example.domain.engine.FxRatesSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class EastAfricanFxRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSnapshot(): FxRatesSnapshot {
        val lastUpdated = prefs.getLong(KEY_LAST_UPDATED, 0L).takeIf { it > 0L }
        val cachedRates = LinkedHashMap<String, Double>()
        var allCachedValid = lastUpdated != null
        EastAfricanCurrency.entries.forEach { cur ->
            val raw = prefs.getString("$KEY_RATE_PREFIX${cur.code}", null)?.toDoubleOrNull()
            if (raw != null && raw.isFinite() && raw > 0.0) {
                cachedRates[cur.code] = raw
            } else {
                allCachedValid = false
                cachedRates[cur.code] = EastAfricanFxEngine.baselineRatesPerKes.getValue(cur.code)
            }
        }

        val overrides = loadCustomOverrides()
        val source = if (allCachedValid) FxRateSource.CACHED else FxRateSource.OFFLINE_BASELINE

        return FxRatesSnapshot(
            ratesPerKes = cachedRates,
            customPairOverrides = overrides,
            rateSource = source,
            lastUpdatedMillis = lastUpdated
        )
    }

    fun isCacheStale(
        snapshot: FxRatesSnapshot,
        nowMillis: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = DEFAULT_CACHE_MAX_AGE_MILLIS
    ): Boolean {
        val updated = snapshot.lastUpdatedMillis ?: return true
        return (nowMillis - updated) >= maxAgeMillis
    }

    suspend fun refreshLiveRates(): Result<FxRatesSnapshot> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(LIVE_ENDPOINT_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("FX service returned HTTP $code"))
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsedRates = EastAfricanFxEngine.parseLiveRatesJson(body).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val now = System.currentTimeMillis()
            val editor = prefs.edit().putLong(KEY_LAST_UPDATED, now)
            parsedRates.forEach { (currencyCode, value) ->
                editor.putString("$KEY_RATE_PREFIX$currencyCode", value.toString())
            }
            editor.apply()

            Result.success(
                FxRatesSnapshot(
                    ratesPerKes = parsedRates,
                    customPairOverrides = loadCustomOverrides(),
                    rateSource = FxRateSource.LIVE,
                    lastUpdatedMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    fun setCustomPairRate(from: EastAfricanCurrency, to: EastAfricanCurrency, rate: Double): FxRatesSnapshot {
        require(from != to) { "Source and target currencies must differ" }
        require(rate.isFinite() && rate > 0.0) { "Custom rate must be positive" }
        val forwardKey = "$KEY_CUSTOM_PREFIX${EastAfricanFxEngine.pairKey(from, to)}"
        val reverseKey = "$KEY_CUSTOM_PREFIX${EastAfricanFxEngine.pairKey(to, from)}"
        prefs.edit()
            .putString(forwardKey, rate.toString())
            .remove(reverseKey)
            .apply()
        return loadSnapshot()
    }

    fun clearCustomPairRate(from: EastAfricanCurrency, to: EastAfricanCurrency): FxRatesSnapshot {
        val forwardKey = "$KEY_CUSTOM_PREFIX${EastAfricanFxEngine.pairKey(from, to)}"
        val reverseKey = "$KEY_CUSTOM_PREFIX${EastAfricanFxEngine.pairKey(to, from)}"
        prefs.edit()
            .remove(forwardKey)
            .remove(reverseKey)
            .apply()
        return loadSnapshot()
    }

    private fun loadCustomOverrides(): Map<String, Double> {
        val out = LinkedHashMap<String, Double>()
        prefs.all.forEach { (key, value) ->
            if (key.startsWith(KEY_CUSTOM_PREFIX)) {
                val pair = key.removePrefix(KEY_CUSTOM_PREFIX)
                val parsed = (value as? String)?.toDoubleOrNull()
                if (parsed != null && parsed.isFinite() && parsed > 0.0) {
                    out[pair] = parsed
                }
            }
        }
        return out
    }

    private companion object {
        const val PREFS_NAME = "pesalens_fx_prefs"
        const val KEY_LAST_UPDATED = "fx_last_updated_millis"
        const val KEY_RATE_PREFIX = "fx_rate_"
        const val KEY_CUSTOM_PREFIX = "fx_custom_"
        const val LIVE_ENDPOINT_URL = "https://open.er-api.com/v6/latest/KES"
        const val DEFAULT_CACHE_MAX_AGE_MILLIS = 24L * 60L * 60L * 1000L
    }
}
