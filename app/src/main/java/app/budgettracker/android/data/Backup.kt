package app.budgettracker.android.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Backup file format — the same as the browser version's, so files move between the two. */
data class BudgetData(
    val items: List<Expense> = emptyList(),
    val settings: Settings = Settings(),
    /** Only meaningful for imported files: whether they carried settings at all. */
    val hasSettings: Boolean = false,
)

fun encodeBackup(data: BudgetData): String {
    val s = data.settings
    return JSONObject()
        .put("app", "budget-tracker").put("version", 1).put("exported", Instant.now().toString())
        .put("items", JSONArray(data.items.map { JSONObject(it.toMap()) }))
        .put("settings", JSONObject()
            .put("budget", s.budget)
            .put("presets", JSONArray(s.presets.map { JSONObject().put("n", it.name).put("a", it.amount) }))
            .put("learn", JSONObject(s.learn))
            .put("limits", JSONObject(s.limits))
            .put("recurring", JSONArray(s.recurring.filter { it.every == Every.MONTH }.map { JSONObject(it.toMap()) }))
            .put("otherBills", JSONArray(s.recurring.filter { it.every != Every.MONTH }.map { JSONObject(it.toMap()) }))
            .put("goals", JSONArray(s.goals.map { JSONObject(it.toMap()) }))
            .put("currency", s.currency)
            .put("customCategories", JSONArray(s.customCategories.map { JSONObject(it.toMap()) }))
            .put("rollover", s.rollover)
            .put("monthBudgets", JSONObject(s.monthBudgets))
            .put("payMethods", JSONArray(s.payMethods.map { JSONObject(it.toMap()) }))
            .put("defaultPay", s.defaultPay)
            .put("monthStart", s.monthStart))
        .toString(1)
}

/** Reads a saved file or a backup (from this app or the browser version). Null if it isn't one. */
fun decodeBackup(text: String): BudgetData? = runCatching {
    val j = JSONObject(text)
    val arr = j.optJSONArray("items") ?: JSONArray()
    val items = (0 until arr.length())
        .mapNotNull { i -> arr.optJSONObject(i)?.let { Expense.fromMap(it.toMapDeep()) } }
        .distinctBy { it.id }
    val so = j.optJSONObject("settings")
    if (items.isEmpty() && so == null && !j.has("items")) return@runCatching null
    BudgetData(items, Settings.fromMap(so?.toMapDeep()), hasSettings = so != null)
}.getOrNull()

private fun JSONObject.toMapDeep(): Map<String, Any?> = keys().asSequence().associateWith { k ->
    when (val v = get(k)) {
        is JSONObject -> v.toMapDeep()
        is JSONArray -> (0 until v.length()).map { i -> (v.get(i) as? JSONObject)?.toMapDeep() ?: v.get(i) }
        JSONObject.NULL -> null
        else -> v
    }
}
