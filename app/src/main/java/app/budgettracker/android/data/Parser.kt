package app.budgettracker.android.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import kotlin.math.roundToLong

/**
 * Keyword → category rules. Order matters ("uber eats" must be Food before "uber" is Transport).
 * A category the user picks for an item name always wins over these (Settings.learn).
 */
object Categories {
    const val OTHER = "Other"

    private val rules: List<Pair<String, String>> = listOf(
        "Food & drinks" to """uber ?eats|doordash|grubhub|seamless|snack|coffee|tea\b|chai|lunch|dinner|breakfast|brunch|restaurant|pizza|starbucks|dunkin|food|biryani|burger|juice|cafe|chipotle|drink|samosa|mcdonald|kfc|taco|sandwich|bagel|boba|ice ?cream|dosa|beer|wine|soda|chips|halal|wings|noodle|ramen|sushi|dessert|cake|swiggy|zomato|tiffin|thali|chaat|pani ?puri|idli|vada|paratha|canteen|mess\b|meal|pastry|donut|cookie|chocolate|candy|lassi|kulfi|mithai|sweets""",
        "Transport" to """path\b|nj ?transit|njt\b|subway|mta\b|metro|uber|lyft|bus\b|train|taxi|cab\b|citi ?bike|gas\b(?! ?cylinder| ?bill)|fuel|toll|parking|ferry|amtrak|light ?rail|omny|e-?zpass|ola\b|rapido|auto\b(?! ?insurance)|rickshaw|petrol|diesel|cng\b|irctc|local train|namma""",
        "Groceries" to """grocer|patel|walmart|costco|trader ?joe|aldi|shoprite|whole ?foods|bazaar|apna|h ?mart|vegetable|veggie|fruit|milk|rice|atta|dal\b|eggs|bread|stop ?& ?shop|key ?food|acme|subzi|blinkit|zepto|instamart|big ?basket|d ?mart|kirana|reliance fresh|sabzi|sabji|banana|apple\b|mango|orange|grape|berr(?:y|ies)|onion|tomato|potato|aloo|lemon|cucumber|spinach|carrot|chicken|mutton|fish\b|meat|paneer|tofu|ghee|curd|yogurt|butter|cheese|flour|sugar|salt\b|masala|spice|cereal|oats|egg\b""",
        "Laundry" to """wash|laundry|dry ?clean|dryer|detergent""",
        "Bills & rent" to """rent\b|phone|mobile|internet|wifi|electric|pseg|utilit|bill\b|insurance|verizon|t-?mobile|at&t|mint\b|water bill|recharge|jio\b|airtel|broadband|dth\b|tata ?play|gas cylinder|cylinder|lpg|gas bill|emi\b|loan""",
        "Entertainment" to """movie|theat(?:re|er)|cinema|amc\b|regal|imax|fandango|popcorn|netflix|spotify|youtube|game|concert|prime video|hulu|disney|ticket|bowling|museum|club|show\b|hotstar|jio ?cinema|bookmyshow|pvr\b|inox""",
        "Shopping" to """amazon|cloth|shirt|pant|jeans|shoe|target|ikea|best ?buy|shopping|uniqlo|h&m|zara|mall|electronic|charger|headphone|flipkart|myntra|meesho|ajio|croma|reliance digital""",
        "Health & fitness" to """gym|pharmacy|medicine|tablet|cvs|walgreens|doctor|dental|dentist|vitamin|protein|copay|clinic|planet fitness|apollo|practo|1mg|pharmeasy|hospital|lab test|medical""",
        "Personal care" to """hair ?cut|barber|salon|shampoo|soap|toiletr|razor|lotion|perfume|nykaa""",
        "Travel" to """flight|airline|hotel|airbnb|trip\b|luggage|visa fee|vacation|makemytrip|goibibo|oyo\b|indigo|air india|redbus""",
        "Education" to """book|course|exam|comptia|udemy|class\b|tuition|certif|study""",
        "Gifts & giving" to """gift|donation|temple|church|charity""",
    )

    private val compiled = rules.map { (cat, words) ->
        cat to Regex("""(?:^|[^a-z])(?:$words)""", RegexOption.IGNORE_CASE)
    }

    /** The categories that come with the app. */
    val builtIn: List<String> = rules.map { it.first } + OTHER

    /** Categories this person added (from their settings). Observed by the screens, so lists update at once. */
    var custom: List<CustomCategory> by mutableStateOf(emptyList())
        private set

    fun replaceCustom(list: List<CustomCategory>) { custom = list }

    /** Built-in categories, then the person's own, then Other last. */
    val names: List<String> get() = rules.map { it.first } + custom.map { it.name } + OTHER

    fun of(name: String, learn: Map<String, String>): String {
        val key = name.lowercase().trim()
        learn[key]?.takeIf { it in names }?.let { return it }
        for ((cat, re) in compiled) if (re.containsMatchIn(key)) return cat
        return OTHER
    }
}

private val UPPER_WORDS = setOf("nj", "nyc", "path", "mta", "amc", "cvs", "atm", "usa", "njt")

/** "nj transit" -> "NJ Transit", "patel groceries" -> "Patel Groceries" */
fun niceName(s: String): String = s.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { w ->
    if (w.lowercase() in UPPER_WORDS) w.uppercase() else w.replaceFirstChar { it.uppercaseChar() }
}

data class Parsed(
    val raw: String,
    val ok: Boolean,
    val name: String = "",
    val amount: Double = 0.0,
    val category: String = Categories.OTHER,
    /** payment method typed with this item, e.g. "uber 20 amex"; empty when none was */
    val paidWith: String = "",
    /** day typed with this item ("yesterday"); null when none was */
    val date: LocalDate? = null,
    /** tags typed with this item, e.g. "hotel 120 #goa" */
    val tags: List<String> = emptyList(),
)

private val NUMBER = Regex("""[$₹€£]?\s*(\d+(?:\.\d+)?|\.\d+)""")

fun round2(x: Double): Double = (x * 100).roundToLong() / 100.0

/** Words that say "the next word is how I paid". */
private const val PAY_WORDS = "with|on|using|via|by"

/** Text with any payment method and day taken off its end. */
private class Tail(val rest: String, val pay: String, val date: LocalDate?)

/** The typed words that mean each method, longest first so "chase 4417" wins over "chase". */
private fun payWords(methods: List<PayMethod>): List<Pair<String, PayMethod>> =
    methods.filterNot { it.hidden || it.id == "b-other" }
        .flatMap { m -> listOf(m.label, m.name).distinct().map { it.lowercase() to m } }
        .sortedByDescending { it.first.length }

/**
 * Takes "amex", "on amex", "yesterday" and so on off the end of [text], in any order.
 * A method the person added counts on its own. The built-in ones are everyday words (cash, gift card), so they
 * only count right after the amount or after a word like "with". [strict] is for text before the amount: every method needs such a word, and "today" stays (USA Today 5).
 */
private fun takeTail(text: String, words: List<Pair<String, PayMethod>>, today: LocalDate, strict: Boolean): Tail {
    var rest = text
    var pay = ""
    var date: LocalDate? = null
    while (true) {
        val low = rest.lowercase()
        if (date == null) {
            val d = Regex(if (strict) """\s(yesterday)$""" else """\s(yesterday|today)$""").find(low)
            if (d != null) {
                date = if (d.groupValues[1] == "today") today else today.minusDays(1)
                rest = rest.substring(0, d.range.first).trimEnd()
                continue
            }
        }
        if (pay.isEmpty()) {
            val hit = words.firstNotNullOfOrNull { (w, m) ->
                val at = Regex("""\s(?:($PAY_WORDS)\s)?${Regex.escape(w)}$""").find(low) ?: return@firstNotNullOfOrNull null
                val said = at.groupValues[1].isNotEmpty()
                val before = rest.substring(0, at.range.first).trimEnd()
                val afterAmount = before.lastOrNull()?.isDigit() == true
                if (said || (!strict && (!m.builtIn || afterAmount))) before to m else null
            }
            if (hit != null) {
                rest = hit.first
                pay = hit.second.label
                continue
            }
        }
        return Tail(rest, pay, date)
    }
}

/**
 * "path 3.25, washing 5, nyc subway" -> items.
 * Amount can go before or after the name; a name with no amount uses its one-tap price.
 * An item can end with how it was paid and the day: "uber 20 amex yesterday". The preview shows what was understood.
 * "#goa" anywhere in an item tags it.
 */
fun parseEntry(
    text: String, presets: List<Preset>, learn: Map<String, String>,
    methods: List<PayMethod> = emptyList(), today: LocalDate = LocalDate.now(),
): List<Parsed> {
    val words = payWords(methods)
    return text.split(',', '\n', ';').map { it.trim().replace(Regex("""\s+"""), " ") }.filter { it.isNotEmpty() }
        .map { typed ->
            val tags = Tags.cleanAll(Tags.TYPED.findAll(typed).map { it.groupValues[1] }.toList())
            if (tags.isEmpty()) parseItem(typed, presets, learn, words, today)
            else parseItem(typed.replace(Tags.TYPED, " ").replace(Regex("""\s+"""), " ").trim(), presets, learn, words, today)
                .copy(raw = typed, tags = tags)
        }
}

private fun parseItem(
    raw: String, presets: List<Preset>, learn: Map<String, String>, words: List<Pair<String, PayMethod>>, today: LocalDate,
): Parsed {
    fun preset(key: String) = presets.firstOrNull { it.name.equals(key, ignoreCase = true) }

    // a one-tap name on its own always wins, even if it ends like a payment method
    preset(raw)?.let { return Parsed(raw, true, it.name, it.amount, Categories.of(it.name, learn)) }

    val end = takeTail(raw, words, today, strict = false)
    val number = NUMBER.findAll(end.rest).lastOrNull()
    if (number == null) {
        val p = preset(end.rest)
        if (p != null) return Parsed(raw, true, p.name, p.amount, Categories.of(p.name, learn), end.pay, end.date)
    } else {
        var before = end.rest.substring(0, number.range.first).trim()
        val after = end.rest.substring(number.range.last + 1).trim()
        var pay = end.pay
        var date = end.date
        if (after.isEmpty()) {
            // "uber yesterday 20", "uber on amex 20"
            val mid = takeTail(before, words, today, strict = true)
            if (pay.isEmpty() || mid.pay.isEmpty()) {
                before = mid.rest
                pay = pay.ifEmpty { mid.pay }
                date = date ?: mid.date
            }
        }
        val name = "$before $after".replace("$", "").trim()
        // if nothing is left to name the item ("20 amex"), the words were the item itself
        if (name.isNotEmpty()) return item(raw, name, number, learn, pay, date)
    }

    // read it plainly, without a payment method or day
    val m = NUMBER.findAll(raw).lastOrNull() ?: return Parsed(raw, false)
    val rest = (raw.substring(0, m.range.first) + " " + raw.substring(m.range.last + 1))
        .replace("$", "").replace(Regex("""\s+"""), " ").trim()
    return item(raw, rest.ifEmpty { "Misc" }, m, learn, "", null)
}

private fun item(raw: String, name: String, number: MatchResult, learn: Map<String, String>, pay: String, date: LocalDate?): Parsed {
    val amount = round2(number.groupValues[1].toDouble())
    val nice = niceName(name)
    return Parsed(raw, amount > 0, nice, amount, Categories.of(nice, learn), pay, date)
}
