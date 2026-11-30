package app.budgettracker.android.data

import java.util.UUID

/**
 * One expense. Field names in the stored map (id, d, n, a, c, t) match the web version's
 * backup file, so a backup from the browser tracker can be restored into the app.
 */
data class Expense(
    val id: String = UUID.randomUUID().toString(),
    val date: String,          // yyyy-MM-dd
    val name: String,
    val amount: Double,
    val category: String,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val month: String get() = date.take(7)

    fun toMap(): Map<String, Any> =
        mapOf("id" to id, "d" to date, "n" to name, "a" to amount, "c" to category, "t" to createdAt)

    companion object {
        private val DATE = Regex("""^\d{4}-\d\d-\d\d$""")

        fun fromMap(m: Map<*, *>): Expense? {
            val d = m["d"] as? String ?: return null
            if (!DATE.matches(d) || runCatching { java.time.LocalDate.parse(d) }.isFailure) return null // e.g. 2026-02-30
            val a = (m["a"] as? Number)?.toDouble() ?: return null
            if (a.isNaN() || a.isInfinite() || a <= 0) return null
            val c = (m["c"] as? String)?.takeIf { it in Categories.names } ?: Categories.OTHER
            return Expense(
                id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                date = d,
                name = ((m["n"] as? String) ?: "Misc").take(60),
                amount = a,
                category = c,
                createdAt = (m["t"] as? Number)?.toLong() ?: 0L,
            )
        }
    }
}

/** A one-tap button with a fixed price, e.g. Bus fare $2.90. Each person adds their own. */
data class Preset(val name: String, val amount: Double)

/** New users start with no buttons; they add their own in Settings. */
val DEFAULT_PRESETS: List<Preset> = emptyList()

data class Settings(
    val budget: Double = 0.0,
    val presets: List<Preset> = DEFAULT_PRESETS,
    /** item name (lowercase) -> category the user chose; beats the keyword rules */
    val learn: Map<String, String> = emptyMap(),
    val recurring: List<Recurring> = emptyList(),
    /** category -> monthly limit in dollars */
    val limits: Map<String, Double> = emptyMap(),
) {
    fun toMap(): Map<String, Any> = mapOf(
        "budget" to budget,
        "presets" to presets.map { mapOf("n" to it.name, "a" to it.amount) },
        "learn" to learn,
        "recurring" to recurring.map { it.toMap() },
        "limits" to limits,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): Settings {
            if (m == null) return Settings()
            val budget = (m["budget"] as? Number)?.toDouble()?.takeIf { it >= 0 } ?: 0.0
            val presets = (m["presets"] as? List<*>)?.mapNotNull { p ->
                val pm = p as? Map<*, *> ?: return@mapNotNull null
                val n = (pm["n"] as? String)?.trim()?.take(40) ?: return@mapNotNull null
                val a = (pm["a"] as? Number)?.toDouble() ?: return@mapNotNull null
                if (n.isEmpty() || a <= 0) null else Preset(n, a)
            } ?: DEFAULT_PRESETS
            val learn = (m["learn"] as? Map<*, *>)?.mapNotNull { (k, v) ->
                val key = (k as? String)?.take(60) ?: return@mapNotNull null
                val cat = (v as? String)?.takeIf { it in Categories.names } ?: return@mapNotNull null
                key to cat
            }?.toMap() ?: emptyMap()
            val recurring = (m["recurring"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(Recurring::fromMap) }
                ?.distinctBy { it.id } ?: emptyList()
            val limits = (m["limits"] as? Map<*, *>)?.mapNotNull { (k, v) ->
                val cat = (k as? String)?.takeIf { it in Categories.names } ?: return@mapNotNull null
                val amt = (v as? Number)?.toDouble()?.takeIf { it > 0 && !it.isInfinite() } ?: return@mapNotNull null
                cat to amt
            }?.toMap() ?: emptyMap()
            return Settings(budget, presets, learn, recurring, limits)
        }
    }
}
