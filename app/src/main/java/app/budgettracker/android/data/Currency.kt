package app.budgettracker.android.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.NumberFormat
import java.util.Locale

/** Currencies a person can pick. Only changes how amounts are shown; nothing is converted. */
enum class Cur(val code: String, val label: String, tag: String) {
    USD("USD", "US dollar", "en-US"),
    INR("INR", "Indian rupee", "en-IN"),
    EUR("EUR", "Euro", "en-IE"),
    GBP("GBP", "British pound", "en-GB"),
    CAD("CAD", "Canadian dollar", "en-CA"),
    AUD("AUD", "Australian dollar", "en-AU"),
    AED("AED", "UAE dirham", "en-AE");

    val locale: Locale = Locale.forLanguageTag(tag)
    val symbol: String get() = java.util.Currency.getInstance(code).getSymbol(locale)

    private fun make(digits: Int?): NumberFormat = NumberFormat.getCurrencyInstance(locale).apply {
        currency = java.util.Currency.getInstance(code)
        if (digits != null) maximumFractionDigits = digits
    }
    private val full = make(null)
    private val whole = make(0)

    fun format(x: Double): String = synchronized(this) { full.format(x) }
    fun formatWhole(x: Double): String = synchronized(this) { whole.format(x) }
}

/**
 * The currency this person chose. It is saved with their settings (so it follows them to every phone) and
 * remembered on this phone too, so the widget and the first screen already use it. Before anyone chooses,
 * it follows the phone's region, so a phone set to India starts in rupees.
 */
object CurrencyPref {
    private const val PREFS = "currency"
    private var app: Context? = null

    var current by mutableStateOf(Cur.USD)
        private set

    fun load(context: Context) {
        val c = context.applicationContext
        app = c
        val saved = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("code", null)
        current = Cur.entries.firstOrNull { it.code == saved } ?: fromPhone()
    }

    private fun fromPhone(): Cur {
        val code = runCatching { java.util.Currency.getInstance(Locale.getDefault()).currencyCode }.getOrNull()
        return Cur.entries.firstOrNull { it.code == code } ?: Cur.USD
    }

    /** Use [code] and remember it on this phone. Unknown codes are ignored. */
    fun set(code: String) {
        val c = Cur.entries.firstOrNull { it.code == code } ?: return
        current = c
        app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString("code", c.code)?.apply()
    }
}
