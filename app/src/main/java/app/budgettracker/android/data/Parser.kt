package app.budgettracker.android.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
)

private val NUMBER = Regex("""[$₹€£]?\s*(\d+(?:\.\d+)?|\.\d+)""")

fun round2(x: Double): Double = (x * 100).roundToLong() / 100.0

/**
 * "path 3.25, washing 5, nyc subway" -> items.
 * Amount can go before or after the name; a name with no amount uses its one-tap price.
 */
fun parseEntry(text: String, presets: List<Preset>, learn: Map<String, String>): List<Parsed> =
    text.split(',', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { raw ->
        val matches = NUMBER.findAll(raw).toList()
        if (matches.isEmpty()) {
            val key = raw.lowercase().replace(Regex("""\s+"""), " ")
            val p = presets.firstOrNull { it.name.lowercase() == key }
            if (p != null) Parsed(raw, true, p.name, p.amount, Categories.of(p.name, learn))
            else Parsed(raw, false)
        } else {
            val m = matches.last()
            val amount = round2(m.groupValues[1].toDouble())
            val rest = (raw.substring(0, m.range.first) + " " + raw.substring(m.range.last + 1))
                .replace("$", "").replace(Regex("""\s+"""), " ").trim()
            val name = niceName(rest.ifEmpty { "Misc" })
            Parsed(raw, amount > 0, name, amount, Categories.of(name, learn))
        }
    }
