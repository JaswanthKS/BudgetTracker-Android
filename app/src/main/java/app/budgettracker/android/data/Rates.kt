package app.budgettracker.android.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Daily exchange rates for the currency converter. Rates come from a free public service (Frankfurter, which
 * publishes European Central Bank reference rates; open.er-api.com if that one is down). The only thing sent
 * is the pair of currency codes: none of your spending leaves the phone. The last rate for each pair is kept on
 * the phone, so the converter still works offline and says how old its rate is.
 */
object Rates {
    /** [date] is the day the rate was published (yyyy-MM-dd); [fresh] is false when this is a saved rate from earlier. */
    data class Quote(val rate: Double, val date: String, val fresh: Boolean)

    private const val PREFS = "rates"

    /** The rate for 1 [from] in [to]: the latest from the internet, else the last saved one, else null. */
    suspend fun get(context: Context, from: String, to: String): Quote? {
        if (from == to) return Quote(1.0, LocalDate.now().toString(), true)
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "$from>$to"
        val online = withContext(Dispatchers.IO) {
            runCatching { parseFrankfurter(httpGet("https://api.frankfurter.dev/v1/latest?base=$from&symbols=$to"), to) }.getOrNull()
                ?: runCatching { parseErApi(httpGet("https://open.er-api.com/v6/latest/$from"), to) }.getOrNull()
        }
        if (online != null) {
            prefs.edit().putString(key, "${online.rate}|${online.date}").apply()
            return online
        }
        val saved = prefs.getString(key, null)?.split('|') ?: return null
        val rate = saved.getOrNull(0)?.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        return Quote(rate, saved.getOrNull(1).orEmpty(), false)
    }

    private fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8_000
            c.readTimeout = 8_000
            c.requestMethod = "GET"
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** {"amount":1.0,"base":"USD","date":"2026-12-03","rates":{"INR":89.62}} */
    internal fun parseFrankfurter(body: String, to: String): Quote? {
        val o = JSONObject(body)
        val rate = o.optJSONObject("rates")?.optDouble(to, Double.NaN) ?: return null
        if (rate.isNaN() || rate.isInfinite() || rate <= 0) return null
        return Quote(rate, o.optString("date", LocalDate.now().toString()), true)
    }

    /** {"result":"success","time_last_update_unix":1764806400,"base_code":"USD","rates":{"INR":89.62,...}} */
    internal fun parseErApi(body: String, to: String): Quote? {
        val o = JSONObject(body)
        if (o.optString("result") != "success") return null
        val rate = o.optJSONObject("rates")?.optDouble(to, Double.NaN) ?: return null
        if (rate.isNaN() || rate.isInfinite() || rate <= 0) return null
        val unix = o.optLong("time_last_update_unix", 0L)
        val date = if (unix > 0) Instant.ofEpochSecond(unix).atZone(ZoneOffset.UTC).toLocalDate().toString() else LocalDate.now().toString()
        return Quote(rate, date, true)
    }
}
