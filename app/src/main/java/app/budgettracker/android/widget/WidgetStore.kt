package app.budgettracker.android.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * The little bit of data the home-screen widget shows, kept on the phone so the widget can draw
 * instantly without loading the whole budget. The app refreshes it whenever your data changes.
 */
object WidgetStore {
    private const val PREFS = "budget_widget"

    data class Button(val name: String, val amount: Double, val category: String)
    data class Snapshot(val signedIn: Boolean, val todayTotal: Double, val buttons: List<Button>, val paidWith: String = "")

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(context: Context, signedIn: Boolean, todayTotal: Double, buttons: List<Button>, paidWith: String = "") {
        prefs(context).edit()
            .putBoolean("signedIn", signedIn)
            .putString("date", LocalDate.now().toString())
            .putString("total", todayTotal.toString())
            .putString("buttons", JSONArray(buttons.map {
                JSONObject().put("n", it.name).put("a", it.amount).put("c", it.category)
            }).toString())
            .putString("paidWith", paidWith)
            .apply()
    }

    fun read(context: Context): Snapshot {
        val p = prefs(context)
        val total = if (p.getString("date", null) == LocalDate.now().toString())
            p.getString("total", null)?.toDoubleOrNull() ?: 0.0 else 0.0
        val buttons = runCatching {
            val arr = JSONArray(p.getString("buttons", "[]"))
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Button(o.getString("n"), o.getDouble("a"), o.optString("c", "Other"))
            }
        }.getOrDefault(emptyList())
        return Snapshot(p.getBoolean("signedIn", false), total, buttons, p.getString("paidWith", null).orEmpty())
    }

    /** Bumps today's total right away after a tap, before the app has synced. */
    fun addToToday(context: Context, amount: Double) {
        val now = read(context).todayTotal
        prefs(context).edit()
            .putString("date", LocalDate.now().toString())
            .putString("total", (now + amount).toString())
            .apply()
    }
}
