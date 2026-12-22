package app.budgettracker.android.data

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/*
 * Reads a spreadsheet saved as CSV: this app's own export, another budget app's, a bank statement or a Google Sheet.
 * The columns are guessed from their headings, and the import screen lets the person fix a wrong guess
 * and see the first rows before anything is added.
 */

/** Rows of cells. Handles quotes, line breaks inside quotes, and comma, semicolon or tab separators. */
fun readCsv(raw: String): List<List<String>> {
    val text = raw.removePrefix("\uFEFF")
    val sep = guessSeparator(text)
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    fun endCell() { row += cell.toString().trim(); cell.setLength(0) }
    fun endRow() { endCell(); if (row.any { it.isNotEmpty() }) rows += row; row = mutableListOf() }
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
            quoted && c == '"' -> quoted = false
            quoted -> cell.append(c)
            c == '"' && cell.isBlank() -> { cell.setLength(0); quoted = true }
            c == sep -> endCell()
            c == '\n' -> endRow()
            c == '\r' -> if (text.getOrNull(i + 1) != '\n') endRow()
            else -> cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

private fun guessSeparator(text: String): Char {
    val line = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
    var quoted = false
    val counts = linkedMapOf(',' to 0, ';' to 0, '\t' to 0)
    for (c in line) { if (c == '"') quoted = !quoted else if (!quoted && c in counts) counts[c] = counts.getValue(c) + 1 }
    return counts.maxByOrNull { it.value }!!.key
}

/** "$1,234.50", "1.234,50", "(45.00)", "-45", "₹1,20,000" -> a signed number, or null. */
fun readAmount(s: String): Double? {
    var t = s.trim()
    if (t.isEmpty()) return null
    val negative = t.startsWith("(") && t.endsWith(")") || t.contains('-') || t.contains('−')
    t = t.filter { it.isDigit() || it == '.' || it == ',' }.trim('.', ',')
    if (t.none { it.isDigit() }) return null
    val dot = t.lastIndexOf('.')
    val comma = t.lastIndexOf(',')
    val decimal = when {
        dot >= 0 && comma >= 0 -> if (dot > comma) '.' else ','
        // one kind only: it is the decimal point unless it repeats or is followed by exactly three digits ("1,200")
        comma >= 0 -> if (t.count { it == ',' } == 1 && t.length - comma - 1 != 3) ',' else null
        dot >= 0 -> if (t.count { it == '.' } == 1) '.' else null
        else -> null
    }
    val plain = buildString { t.forEachIndexed { i, c -> if (c.isDigit()) append(c) else if (c == decimal && i == t.lastIndexOf(c)) append('.') } }
    val v = plain.toDoubleOrNull() ?: return null
    return if (negative) -v else v
}

private val MONTH_WORDS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/** Reads most written dates. [dayFirst] settles 03/04/2026. A time after the date is ignored. */
fun readDate(s: String, dayFirst: Boolean): LocalDate? {
    val t = s.trim()
    fun make(y: Int, m: Int, d: Int): LocalDate? {
        val year = if (y < 100) 2000 + y else y
        if (year !in 1990..2100) return null
        return runCatching { LocalDate.of(year, m, d) }.getOrNull()
    }
    Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})(?!\d)""").find(t)?.destructured?.let { (y, m, d) -> return make(y.toInt(), m.toInt(), d.toInt()) }
    Regex("""^(\d{4})(\d{2})(\d{2})$""").find(t)?.destructured?.let { (y, m, d) -> return make(y.toInt(), m.toInt(), d.toInt()) }
    Regex("""^(\d{1,2})[-/. ](\d{1,2})[-/. ](\d{4}|\d{2})(?!\d)""").find(t)?.destructured?.let { (a, b, y) ->
        return if (dayFirst) make(y.toInt(), b.toInt(), a.toInt()) else make(y.toInt(), a.toInt(), b.toInt())
    }
    // "Dec 5, 2026", "Sat, 5 December 2026", "5-Dec-26"
    val word = Regex("""(?i)(?<![a-z])(${MONTH_WORDS.joinToString("|")})[a-z]*""").find(t) ?: return null
    val month = MONTH_WORDS.indexOf(word.groupValues[1].lowercase()) + 1
    val before = Regex("""(\d{1,2})(?:st|nd|rd|th)?[\s,.\-/]*$""", RegexOption.IGNORE_CASE).find(t.substring(0, word.range.first))
    val rest = t.substring(word.range.last + 1)
    return if (before != null) {
        val y = Regex("""^[\s,.\-/']*(\d{4}|\d{2})(?!\d|:)""").find(rest) ?: return null
        make(y.groupValues[1].toInt(), month, before.groupValues[1].toInt())
    } else {
        val dy = Regex("""^[\s,.\-/]*(\d{1,2})(?:st|nd|rd|th)?[\s,.\-/]+(\d{4})(?!\d)""", RegexOption.IGNORE_CASE).find(rest) ?: return null
        make(dy.groupValues[2].toInt(), month, dy.groupValues[1].toInt())
    }
}

/** Which column holds what; -1 when there is none. */
data class CsvColumns(
    val date: Int = -1, val amount: Int = -1, val name: Int = -1, val category: Int = -1, val type: Int = -1, val note: Int = -1,
    val paidWith: Int = -1, val tags: Int = -1, val unaccounted: Int = -1, val owedBy: Int = -1, val paidBack: Int = -1,
)

private fun find(head: List<String>, vararg names: String): Int {
    val h = head.map { it.lowercase().replace(Regex("""[_\-/]+"""), " ").replace(Regex("""\s+"""), " ").trim() }
    names.forEach { n -> h.indexOf(n).let { if (it >= 0) return it } }
    names.forEach { n -> h.indexOfFirst { n.length > 3 && it.startsWith("$n ") }.let { if (it >= 0) return it } }
    return -1
}

fun guessColumns(head: List<String>): CsvColumns {
    val note = find(head, "note", "notes", "comment", "memo", "remarks")
    val name = find(head, "item", "title", "name", "merchant", "payee", "description", "narration", "details", "expense", "transaction")
    return CsvColumns(
        date = find(head, "date", "transaction date", "posted date", "posting date", "day", "time", "datetime", "period"),
        amount = find(head, "amount", "value", "cost", "price", "total", "sum", "debit", "withdrawal", "spent", "usd", "inr"),
        // some apps have only a note: use it as the item's name
        name = if (name >= 0) name else note,
        category = find(head, "category", "category name", "envelope", "group"),
        type = find(head, "type", "income expense", "income", "transaction type"),
        note = if (name >= 0) note else -1,
        paidWith = find(head, "paid with", "payment method", "payment type", "account", "account name", "wallet", "card"),
        tags = find(head, "tags", "labels", "label", "tag"),
        unaccounted = find(head, "unaccounted"), owedBy = find(head, "owed by"), paidBack = find(head, "paid back"),
    )
}

/** true = day first, false = month first, null = the file doesn't say (every day is 12 or less) or uses clear dates. */
fun guessDayFirst(dates: List<String>): Boolean? {
    val re = Regex("""^(\d{1,2})[-/. ](\d{1,2})[-/. ](?:\d{4}|\d{2})(?!\d)""")
    dates.forEach { s ->
        val (a, b) = re.find(s.trim())?.destructured ?: return@forEach
        if (a.toInt() > 12) return true
        if (b.toInt() > 12) return false
    }
    return null
}

/** True if swapping day and month would change anything, so the choice is worth showing. */
fun hasNumericDates(dates: List<String>): Boolean = dates.any { Regex("""^\d{1,2}[-/. ]\d{1,2}[-/. ]\d{2}""").containsMatchIn(it.trim()) }

data class CsvResult(
    val entries: List<Expense>,
    /** rows that are already in the app */
    val duplicates: Int,
    /** rows without a usable date or amount, transfers, and zero amounts */
    val skipped: Int,
    /** categories in the file that this app doesn't have, most used first */
    val unknownCategories: List<String>,
)

private val YES = setOf("yes", "true", "1", "y", "x")

/** Names other apps use for the same thing. */
private fun matchCategory(text: String, extra: Set<String>): String? {
    if (text.isBlank()) return null
    Categories.names.firstOrNull { it.equals(text, ignoreCase = true) }?.let { return it }
    if (text.lowercase() in extra) return text
    return Categories.of(text, emptyMap()).takeIf { it != Categories.OTHER }
}

/**
 * Turns rows into entries. Rows matching something in [existing] (same day, amount and name) are skipped, so
 * importing a file twice adds nothing the second time. [keepCategories]: use the file's own categories as they are.
 */
fun csvToEntries(
    rows: List<List<String>>, cols: CsvColumns, dayFirst: Boolean, existing: List<Expense>, learn: Map<String, String>,
    keepCategories: Set<String> = emptySet(), newId: () -> String = { java.util.UUID.randomUUID().toString() },
    now: Long = System.currentTimeMillis(),
): CsvResult {
    fun List<String>.at(i: Int) = if (i < 0) "" else getOrNull(i).orEmpty().trim()
    val keep = keepCategories.map { it.lowercase() }.toSet()
    fun key(d: String, a: Double, n: String, income: Boolean) = "$d|${Math.round(a * 100)}|${n.lowercase().trim()}|$income"
    val have = HashMap<String, Int>()
    existing.forEach { have.merge(key(it.date, it.amount, it.name, it.income), 1, Int::plus) }

    val amounts = rows.map { readAmount(it.at(cols.amount)) }
    // spending written as minus and income as plus only means something when the file has both
    val signed = amounts.any { it != null && it < 0 } && amounts.any { it != null && it > 0 }
    val out = mutableListOf<Expense>()
    val unknown = LinkedHashMap<String, Int>()
    var duplicates = 0
    var skipped = 0
    rows.forEachIndexed { i, r ->
        val date = readDate(r.at(cols.date), dayFirst)
        val amount = amounts[i]
        val type = r.at(cols.type).lowercase()
        val catText = r.at(cols.category)
        if (date == null || amount == null || Math.abs(amount) < 0.005 || type.contains("transfer")) { skipped++; return@forEachIndexed }
        val income = when {
            catText.equals("income", true) || type.startsWith("inc") || type in YES || type == "credit" || type == "deposit" -> true
            type.startsWith("exp") || type == "false" || type == "0" || type == "debit" || type == "no" -> false
            else -> signed && amount > 0
        }
        val name = r.at(cols.name).ifEmpty { catText }.ifEmpty { if (income) "Income" else "Misc" }
            .replace(Regex("""\s+"""), " ").take(60)
        val value = round2(Math.abs(amount))
        val k = key(date.toString(), value, name, income)
        if ((have[k] ?: 0) > 0) { have[k] = have.getValue(k) - 1; duplicates++; return@forEachIndexed }
        val category = if (income) Categories.OTHER else matchCategory(catText, keep) ?: run {
            if (catText.isNotEmpty()) unknown.merge(catText.replace(Regex("""\s+"""), " ").take(24), 1, Int::plus)
            Categories.of(name, learn)
        }
        val un = !income && r.at(cols.unaccounted).lowercase() in YES
        val owed = if (un) r.at(cols.owedBy).take(30) else ""
        out += Expense(
            id = newId(), date = date.toString(), name = name, amount = value, category = category,
            createdAt = now - i, income = income, unaccounted = un, owedBy = owed,
            settled = owed.isNotEmpty() && r.at(cols.paidBack).lowercase() in YES,
            note = r.at(cols.note).replace(Regex("""\s+"""), " ").take(100),
            paidWith = if (income) "" else PaidWith.clean(r.at(cols.paidWith)),
            tags = Tags.cleanAll(r.at(cols.tags).split(',', ';', '|')),
        )
    }
    return CsvResult(out, duplicates, skipped, unknown.entries.sortedByDescending { it.value }.map { it.key })
}

/** One cell, quoted when it needs to be. */
fun csvCell(s: String): String =
    if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' || it == ';' }) "\"${s.replace("\"", "\"\"")}\"" else s

/** Every entry as a spreadsheet, in a form [readCsv] and [guessColumns] read back exactly. */
fun entriesToCsv(entries: List<Expense>): String = buildString {
    appendLine("date,item,category,amount,unaccounted,owed_by,paid_back,note,paid_with,tags")
    entries.sortedBy { it.date }.forEach {
        appendLine(listOf(
            it.date, it.name, if (it.income) "Income" else it.category, String.format(Locale.US, "%.2f", it.amount),
            if (it.unaccounted) "yes" else "", it.owedBy, if (it.owedBy.isNotBlank() && it.settled) "yes" else "",
            it.note, it.paidWith, it.tags.joinToString(";"),
        ).joinToString(",", transform = ::csvCell))
    }
}
