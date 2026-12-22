package app.budgettracker.android.data

import java.util.Locale

/*
 * Turns what the phone's speech recognizer heard into the text you'd have typed:
 *   "coffee 4 dollars 50 and taxi twenty yesterday"  ->  "coffee 4.50, taxi 20 yesterday"
 * The result goes into the text box for a look before saving, so a misheard word is easy to fix.
 */

private val SMALL = mapOf(
    "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
    "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
    "eighteen" to 18, "nineteen" to 19,
)
private val TENS = mapOf(
    "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
)
private const val MONEY_WORD = "dollars?|bucks?|rupees?|rs\\.?|euros?|pounds?"
private val IS_NUMBER = Regex("""[$₹€£]?\d+(?:\.\d+)?""")
private val PAY = setOf("with", "on", "using", "via", "by")
private val LEAD_IN = setOf("and", "then", "plus", "also", "spent", "paid", "i", "for", "add", "at")

/** "twenty five" -> 25, "two hundred" -> 200. Other words are left alone. */
private fun digits(words: List<String>): List<String> {
    val out = mutableListOf<String>()
    var i = 0
    while (i < words.size) {
        val w = words[i].lowercase()
        var n = TENS[w]
        if (n != null) {
            i++
            val unit = words.getOrNull(i)?.lowercase()?.let { SMALL[it] }
            if (unit != null && unit < 10) { n += unit; i++ }
        } else {
            n = SMALL[w]
            if (n == null) { out += words[i]; i++; continue }
            i++
        }
        if (words.getOrNull(i)?.lowercase() == "hundred") {
            n *= 100
            i++
            // "two hundred (and) fifty"
            val skip = if (words.getOrNull(i)?.lowercase() == "and") 1 else 0
            val more = words.getOrNull(i + skip)?.lowercase()
            val add = more?.let { TENS[it] ?: SMALL[it] }
            if (add != null) {
                n += add
                i += skip + 1
                val unit = if (TENS[more] != null) words.getOrNull(i)?.lowercase()?.let { SMALL[it] } else null
                if (unit != null && unit < 10) { n += unit; i++ }
            }
        }
        out += n.toString()
    }
    return out
}

fun spokenToEntry(heard: String, methods: List<PayMethod> = emptyList()): String {
    var t = heard.trim().replace(Regex("""(\d),(?=\d{3}\b)"""), "$1").replace('-', ' ')
    t = t.replace(Regex("""\s+"""), " ")
    t = digits(t.split(' ')).joinToString(" ")
    val opt = RegexOption.IGNORE_CASE
    // "4 dollars and 50 cents", "4 dollars 50"
    t = Regex("""(\d+)\s*(?:$MONEY_WORD)\s*(?:and\s+)?(\d{1,2})\s*cents?\b""", opt).replace(t) { m -> cents(m.groupValues[1], m.groupValues[2]) }
    t = Regex("""(\d+)\s*(?:$MONEY_WORD)\s+(\d{2})(?=\s|,|$)(?!\s*(?:$MONEY_WORD))""", opt).replace(t) { m -> cents(m.groupValues[1], m.groupValues[2]) }
    // "50 cents"
    t = Regex("""(?<![\d.])(\d{1,2})\s*cents?\b""", opt).replace(t) { m -> cents("0", m.groupValues[1]) }
    // "4 point 5"
    t = Regex("""(\d+)\s+point\s+(\d+)""", opt).replace(t, "$1.$2")
    t = Regex("""(\d)\s*(?:$MONEY_WORD)(?=\s|,|$)""", opt).replace(t, "$1")

    val labels = methods.filterNot { it.hidden || it.id == "b-other" }.flatMap { listOf(it.label, it.name) }.distinct()
        .map { it.lowercase().split(' ') }.sortedByDescending { it.size }
    return t.split(',', ';', '\n').flatMap { splitItems(it.trim().split(' ').filter { w -> w.isNotEmpty() }, labels) }
        .joinToString(", ")
}

private fun cents(whole: String, part: String): String = "$whole." + String.format(Locale.US, "%02d", part.toInt())

/** "20 for taxi", "25 on groceries": the small word is only grammar, unless it says how it was paid ("20 on amex"). */
private fun isFiller(word: String, next: List<String>, labels: List<List<String>>): Boolean = when (word.lowercase()) {
    "for" -> true
    "on" -> labels.none { it == next.take(it.size).map { w -> w.lowercase() } }
    else -> false
}

/** Cuts a run of words into items, each with one amount. */
private fun splitItems(words: List<String>, labels: List<List<String>>): List<String> {
    fun trimmed(w: List<String>) = w.dropWhile { it.lowercase() in LEAD_IN }.dropLastWhile { it.lowercase() in setOf("and", "then", "plus", "for") }
    val list = trimmed(words)
    if (list.count { IS_NUMBER.matches(it) } <= 1) return if (list.isEmpty()) emptyList() else listOf(list.filterIndexed { i, w ->
        !(i > 0 && IS_NUMBER.matches(list[i - 1]) && isFiller(w, list.drop(i + 1), labels))
    }.joinToString(" "))

    // "20 for taxi 5 for tea": the amount comes first, so a new item starts at each number
    val amountFirst = IS_NUMBER.matches(list.first())
    val out = mutableListOf<List<String>>()
    var cur = mutableListOf<String>()
    var i = 0
    fun flush() { trimmed(cur).let { if (it.isNotEmpty()) out += it }; cur = mutableListOf() }
    while (i < list.size) {
        val w = list[i]
        if (IS_NUMBER.matches(w)) {
            if (amountFirst && cur.isNotEmpty()) flush()
            cur += w
            i++
            if (amountFirst) { if (list.getOrNull(i)?.let { isFiller(it, list.drop(i + 1), labels) } == true) i++; continue }
            // how it was paid and the day still belong to this item
            while (true) {
                val rest = list.drop(i).map { it.lowercase() }
                if (rest.firstOrNull() == "yesterday" || rest.firstOrNull() == "today") { cur += list[i]; i++; continue }
                val said = if (rest.firstOrNull() in PAY) 1 else 0
                val hit = labels.firstOrNull { it == rest.drop(said).take(it.size) } ?: break
                cur += list.subList(i, i + said + hit.size)
                i += said + hit.size
            }
            flush()
        } else { cur += w; i++ }
    }
    // words after the last amount with no amount of their own stay with it rather than getting lost
    if (cur.isNotEmpty()) {
        if (amountFirst || out.isEmpty()) flush() else trimmed(cur).let { if (it.isNotEmpty()) out[out.lastIndex] = out.last() + it }
    }
    return out.map { it.joinToString(" ") }
}
