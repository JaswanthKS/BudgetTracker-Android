package app.budgettracker.android.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * A bill charged every month on [day] (e.g. rent on the 1st).
 * [lastAdded] is the last month (yyyy-MM) already charged, so a charge you delete stays deleted.
 */
data class Recurring(
    val id: String,
    val name: String,
    val amount: Double,
    val day: Int,
    val lastAdded: String,
) {
    fun toMap(): Map<String, Any> = mapOf("id" to id, "n" to name, "a" to amount, "day" to day, "last" to lastAdded)

    /** The date of the next charge that hasn't been added yet. */
    fun nextDue(): LocalDate {
        val m = YearMonth.parse(lastAdded).plusMonths(1)
        return m.atDay(minOf(day, m.lengthOfMonth()))
    }

    fun dayLabel(): String = "the " + day + when {
        day in 11..13 -> "th"
        day % 10 == 1 -> "st"
        day % 10 == 2 -> "nd"
        day % 10 == 3 -> "rd"
        else -> "th"
    }

    companion object {
        private val MONTH = Regex("""^\d{4}-\d\d$""")

        fun fromMap(m: Map<*, *>): Recurring? {
            val id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: return null
            val n = (m["n"] as? String)?.trim()?.take(40)?.takeIf { it.isNotEmpty() } ?: return null
            val a = (m["a"] as? Number)?.toDouble()?.takeIf { it > 0 && !it.isInfinite() } ?: return null
            val day = (m["day"] as? Number)?.toInt()?.takeIf { it in 1..31 } ?: return null
            val last = (m["last"] as? String)?.takeIf { MONTH.matches(it) } ?: return null
            return Recurring(id, n, a, day, last)
        }
    }
}

/**
 * Charges that have come due since [Recurring.lastAdded], up to [today] (at most 24 months of catch-up),
 * and the new lastAdded value.
 *
 * Each charge has a fixed id and timestamp (rec-<bill>-<yyyy-MM>), so two phones adding the same
 * charge produce identical entries and the cloud keeps just one.
 */
fun dueCharges(r: Recurring, today: LocalDate, learn: Map<String, String>): Pair<List<Expense>, String> {
    val out = mutableListOf<Expense>()
    var last = r.lastAdded
    var m = YearMonth.parse(r.lastAdded).plusMonths(1)
    val current = YearMonth.from(today)
    while (!m.isAfter(current) && out.size < 24) {
        val date = m.atDay(minOf(r.day, m.lengthOfMonth()))
        if (date.isAfter(today)) break
        out += Expense(
            id = "rec-${r.id}-$m",
            date = date.toString(),
            name = r.name,
            amount = r.amount,
            category = Categories.of(r.name, learn),
            createdAt = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        last = m.toString()
        m = m.plusMonths(1)
    }
    return out to last
}
