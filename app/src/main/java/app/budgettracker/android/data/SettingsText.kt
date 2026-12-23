package app.budgettracker.android.data

/** An amount as it is put in a text field: "800", or "850.50" when there are cents. */
fun amountText(x: Double): String =
    if (x % 1.0 == 0.0) x.toLong().toString() else String.format(java.util.Locale.US, "%.2f", x)

/** What was typed in an amount field, or null when it isn't an amount above zero. */
fun typedAmount(text: String): Double? =
    text.trim().let { if (GROUPED.matches(it)) it.replace(",", "") else it }.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { round2(it) }?.takeIf { it > 0 }

/** "2,400" and "1,00,000": commas between groups of digits. "1,5" is left alone, since it may mean one and a half. */
private val GROUPED = Regex("""\d{1,3}(,\d{2,3})*,\d{3}(\.\d*)?""")

/** The list with [item] one place up or down; unchanged when it is already at that end or isn't there. */
fun <T> List<T>.moved(item: T, up: Boolean): List<T> {
    val i = indexOf(item)
    val j = if (up) i - 1 else i + 1
    if (i < 0 || j !in indices) return this
    return toMutableList().also { it[i] = this[j]; it[j] = item }
}
