package app.budgettracker.android.data

/** Free labels on entries, for adding up something that crosses categories: a trip, a project, a party. */
object Tags {
    const val MAX_PER_ENTRY = 5
    const val MAX_LENGTH = 24

    /** "#goa-trip" anywhere in a typed item, on its own (so "room #2b" style text in a word is left alone). */
    val TYPED = Regex("""(?:^|\s)#([\p{L}\p{N}_-]+)(?=\s|$)""")

    /** "Goa Trip", "#goa-trip" -> "goa-trip". Empty when nothing usable is left. */
    fun clean(s: String): String =
        s.trim().trimStart('#').lowercase().replace(Regex("""\s+"""), "-").replace(Regex("""[^\p{L}\p{N}_-]"""), "")
            .trim('-').take(MAX_LENGTH).trim('-')

    fun cleanAll(list: List<String>): List<String> = list.map(::clean).filter { it.isNotEmpty() }.distinct().take(MAX_PER_ENTRY)

    /** What someone wrote in the Tags box: commas (or #) separate tags, spaces inside one become dashes. */
    fun fromText(text: String): List<String> = cleanAll(text.split(',', ';', '#', '\n'))

    /** Tags in use, most recently used first. */
    fun recent(entries: List<Expense>): List<String> =
        entries.sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt }).flatMap { it.tags }.distinct()
}

/** Everything spent under one tag, across categories. */
data class TagTotal(
    val tag: String, val total: Double, val count: Int, val from: String, val to: String,
    /** biggest first */
    val byCategory: List<Pair<String, Double>>,
)

/** Most recent tag first. [items] are counted spending only, like every other total. */
fun tagTotals(items: List<Expense>): List<TagTotal> =
    items.flatMap { e -> e.tags.map { it to e } }.groupBy({ it.first }, { it.second }).map { (tag, list) ->
        TagTotal(
            tag, round2(list.sumOf { it.amount }), list.size, list.minOf { it.date }, list.maxOf { it.date },
            list.groupBy { it.category }.map { (c, l) -> c to round2(l.sumOf { it.amount }) }.sortedByDescending { it.second },
        )
    }.sortedByDescending { it.to }
