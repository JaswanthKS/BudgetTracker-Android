package app.budgettracker.android.data

import java.time.LocalDate

/** What Home says about spending kept out of the budget. [owed] covers every month; [spent] only the current one. */
data class UnaccountedGlance(val spent: Double, val owed: Double, val owers: List<String>, val owedEarlier: Boolean) {
    /** "Sam owes you $85.00", "3 people owe you $120.00", or a reminder of what unaccounted means. */
    val line: String get() = when {
        owers.isEmpty() -> "Not in your budget"
        owers.size == 1 -> "${owers[0]} owes you ${money(owed)}"
        else -> "${owers.size} people owe you ${money(owed)}"
    }
}

/** Null when there is nothing to say: none this budget month, and nobody owes anything from before. */
fun unaccountedGlance(unaccounted: List<Expense>, today: LocalDate): UnaccountedGlance? {
    val from = monthStartOf(today)
    val month = unaccounted.inRange(from, today.plusDays(1))
    val owed = unaccounted.filter { it.owedBy.isNotBlank() && !it.settled }
    if (month.isEmpty() && owed.isEmpty()) return null
    return UnaccountedGlance(
        round2(month.sumOf { it.amount }), round2(owed.sumOf { it.amount }),
        owed.map { it.owedBy.trim() }.distinctBy { it.lowercase() }, owed.any { it.date < from.toString() },
    )
}
