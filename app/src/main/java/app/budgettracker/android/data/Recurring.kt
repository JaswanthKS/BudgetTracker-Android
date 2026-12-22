package app.budgettracker.android.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/** How often a bill is charged. [key] is what gets saved. */
enum class Every(val key: String, val label: String, val unit: String, val perYear: Int) {
    WEEK("w", "Every week", "week", 52),
    TWO_WEEKS("2w", "Every 2 weeks", "2 weeks", 26),
    MONTH("m", "Every month", "month", 12),
    QUARTER("q", "Every 3 months", "3 months", 4),
    YEAR("y", "Every year", "year", 1);

    /** The [k]th charge after [start]. Always counted from the start, so a Jan 31 or Feb 29 bill never drifts. */
    fun occurrence(start: LocalDate, k: Long): LocalDate = when (this) {
        WEEK -> start.plusWeeks(k)
        TWO_WEEKS -> start.plusWeeks(2 * k)
        MONTH -> start.plusMonths(k)
        QUARTER -> start.plusMonths(3 * k)
        YEAR -> start.plusYears(k)
    }

    companion object {
        fun of(key: String?): Every = entries.firstOrNull { it.key == key } ?: MONTH
    }
}

private val SUBSCRIPTION_WORDS = Regex(
    """(?:^|[^a-z])(?:netflix|spotify|youtube|hulu|disney|hbo|max\b|prime\b|hotstar|peacock|paramount|apple (?:one|tv|music)|icloud|google one|audible|kindle|dropbox|notion|canva|adobe|office 365|microsoft 365|chatgpt|openai|claude|github|playstation|ps plus|xbox|nintendo|crunchyroll|patreon|substack|proton|nord ?vpn|vpn\b|a-?list|gym\b|planet fitness|membership|subscription)""",
    RegexOption.IGNORE_CASE,
)

/** A first guess for a new bill, so most people never touch the switch. */
fun looksLikeSubscription(name: String): Boolean = SUBSCRIPTION_WORDS.containsMatchIn(name)

/**
 * A bill that repeats.
 *
 * Monthly bills are charged on [day], and [lastAdded] is the last month (yyyy-MM) already charged, so a charge
 * you delete stays deleted. Every other rhythm counts from [start] (yyyy-MM-dd), and [lastAdded] is the last
 * date already charged ("" for none yet).
 */
data class Recurring(
    val id: String,
    val name: String,
    val amount: Double,
    val day: Int,
    val lastAdded: String,
    val every: Every = Every.MONTH,
    val start: String = "",
    /** something you could cancel (Netflix, gym), as opposed to rent or the phone bill */
    val subscription: Boolean = false,
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("id", id); put("n", name); put("a", amount); put("day", day); put("last", lastAdded); put("sub", subscription)
        if (every != Every.MONTH) { put("ev", every.key); put("st", start) }
    }

    /** The date of the next charge that hasn't been added yet. */
    fun nextDue(): LocalDate {
        if (every == Every.MONTH) return monthly(YearMonth.parse(lastAdded).plusMonths(1))
        val from = LocalDate.parse(start)
        if (lastAdded.isEmpty()) return from
        val last = LocalDate.parse(lastAdded)
        var k = 0L
        while (!every.occurrence(from, k).isAfter(last)) k++
        return every.occurrence(from, k)
    }

    private fun monthly(m: YearMonth): LocalDate = m.atDay(minOf(day, m.lengthOfMonth()))

    /** This bill once its charge on [due] has been added. */
    fun charged(due: LocalDate): Recurring =
        copy(lastAdded = if (every == Every.MONTH) YearMonth.from(due).toString() else due.toString())

    /** Charges not added yet that fall on or before [until], soonest first. */
    fun dueThrough(until: LocalDate, max: Int = 60): List<LocalDate> {
        val out = mutableListOf<LocalDate>()
        var r = this
        while (out.size < max) {
            val due = r.nextDue()
            if (due.isAfter(until)) break
            out += due
            r = r.charged(due)
        }
        return out
    }

    val yearly: Double get() = amount * every.perYear

    /** "on the 5th", "every week", "every year" */
    fun rhythm(): String = if (every == Every.MONTH) "on ${dayLabel()}" else every.label.lowercase()

    fun dayLabel(): String = "the " + day + when {
        day in 11..13 -> "th"
        day % 10 == 1 -> "st"
        day % 10 == 2 -> "nd"
        day % 10 == 3 -> "rd"
        else -> "th"
    }

    companion object {
        private val MONTH = Regex("""^\d{4}-(0[1-9]|1[0-2])$""")
        private fun isDate(s: String) = runCatching { LocalDate.parse(s) }.isSuccess

        /** A bill whose first (or next) charge is on [first]. */
        fun create(id: String, name: String, amount: Double, every: Every, first: LocalDate, subscription: Boolean): Recurring =
            if (every == Every.MONTH)
                Recurring(id, name, amount, first.dayOfMonth, YearMonth.from(first).minusMonths(1).toString(), every, "", subscription)
            else Recurring(id, name, amount, first.dayOfMonth, "", every, first.toString(), subscription)

        fun fromMap(m: Map<*, *>): Recurring? {
            val id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: return null
            val n = (m["n"] as? String)?.trim()?.take(40)?.takeIf { it.isNotEmpty() } ?: return null
            val a = (m["a"] as? Number)?.toDouble()?.takeIf { it > 0 && !it.isInfinite() } ?: return null
            val day = (m["day"] as? Number)?.toInt()?.takeIf { it in 1..31 } ?: return null
            val every = Every.of(m["ev"] as? String)
            val last = m["last"] as? String ?: ""
            val start = m["st"] as? String ?: ""
            if (every == Every.MONTH) { if (!MONTH.matches(last)) return null }
            else if (!isDate(start) || (last.isNotEmpty() && !isDate(last))) return null
            // bills saved before 1.1.0 have no answer yet, so start from a guess
            val sub = m["sub"] as? Boolean ?: looksLikeSubscription(n)
            return Recurring(id, n, a, day, last, every, if (every == Every.MONTH) "" else start, sub)
        }
    }
}

/**
 * Charges that have come due since the last one, up to [today] (at most 60 at a time), and the bill moved forward.
 *
 * Each charge has a fixed id and timestamp (rec-<bill>-<yyyy-MM>, or the full date when it isn't monthly), so two
 * phones adding the same charge produce identical entries and the cloud keeps just one.
 */
fun dueCharges(r: Recurring, today: LocalDate, learn: Map<String, String>): Pair<List<Expense>, Recurring> {
    var bill = r
    val out = r.dueThrough(today).map { date ->
        bill = bill.charged(date)
        Expense(
            id = "rec-${r.id}-${if (r.every == Every.MONTH) YearMonth.from(date) else date}",
            date = date.toString(),
            name = r.name,
            amount = r.amount,
            category = Categories.of(r.name, learn),
            createdAt = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
    }
    return out to bill
}
