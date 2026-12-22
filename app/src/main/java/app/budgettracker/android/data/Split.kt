package app.budgettracker.android.data

import java.util.UUID

/** One extra part of a split purchase. The first part always keeps whatever is left over. */
data class SplitPart(val name: String, val amount: Double, val category: String, /** who owes this part; empty when it's yours */ val owedBy: String = "")

const val MAX_SPLIT_PARTS = 6

/** What is left for the first part, in cents-exact money. */
fun splitRest(total: Double, parts: List<SplitPart>): Double = round2(total - parts.sumOf { round2(it.amount) })

/** True when every part has an amount and something is left for the first one. */
fun canSplit(total: Double, parts: List<SplitPart>): Boolean =
    parts.isNotEmpty() && parts.size < MAX_SPLIT_PARTS && parts.all { round2(it.amount) > 0 } && splitRest(total, parts) > 0

/**
 * Turns one purchase into several entries that add up to exactly the same amount. The first keeps the
 * original's id and takes the rest; each part keeps the day, note, tags, payment method and receipts.
 * A part someone owes you is saved as unaccounted, so it stays out of your budget until they pay you back.
 */
fun splitExpense(e: Expense, parts: List<SplitPart>, newId: () -> String = { UUID.randomUUID().toString() }): List<Expense> {
    require(canSplit(e.amount, parts)) { "Parts don't fit the total" }
    val group = e.split.ifEmpty { newId().take(8) }
    val first = e.copy(amount = splitRest(e.amount, parts), split = group)
    return listOf(first) + parts.mapIndexed { i, p ->
        val owed = p.owedBy.trim().take(30)
        e.copy(
            id = newId(), name = p.name.trim().ifEmpty { e.name }.take(60), amount = round2(p.amount), category = p.category,
            // keeps the parts in order under the first one
            createdAt = e.createdAt - (i + 1),
            unaccounted = e.unaccounted || owed.isNotEmpty(), owedBy = owed, settled = false, split = group,
        )
    }
}
