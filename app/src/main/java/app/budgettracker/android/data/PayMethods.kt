package app.budgettracker.android.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.YearMonth

/** What sort of payment a method is. [key] is what gets saved. */
enum class PayKind(val key: String, val label: String) {
    CREDIT("credit", "Credit card"), DEBIT("debit", "Debit card"), GIFT("gift", "Gift card"),
    REWARDS("rewards", "Rewards"), CASH("cash", "Cash"), OTHER("other", "Other");

    companion object {
        fun of(key: String?): PayKind = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

/**
 * One way of paying: a built-in one (Cash, Credit card, ...) or one the person added (Chase, HDFC, UPI, ...).
 * Entries store its [label], so they keep showing it even if the method is hidden or removed later.
 */
data class PayMethod(
    val id: String,
    val name: String,
    val kind: PayKind,
    val color: Long,
    /** last 4 digits, only to tell two similar cards apart; never the full number */
    val last4: String = "",
    /** day of the month the card's bill is due (1..31); 0 when not set */
    val dueDay: Int = 0,
    /** hidden methods aren't offered any more, but entries that used them keep their label */
    val hidden: Boolean = false,
) {
    val builtIn: Boolean get() = id.startsWith(BUILT_IN)

    /** "Chase", or "Chase 4417" when it has last digits. */
    val label: String get() = if (last4.isEmpty()) name else "$name $last4"

    fun toMap(): Map<String, Any> = buildMap {
        put("id", id); put("n", name); put("k", kind.key); put("c", color)
        if (last4.isNotEmpty()) put("l4", last4)
        if (dueDay > 0) put("due", dueDay)
        if (hidden) put("h", true)
    }

    companion object {
        const val BUILT_IN = "b-"
        const val MAX_NAME = 24
        private val LAST4 = Regex("""\d{4}""")

        /** Commas and line breaks separate items when typing, so names can't contain them. */
        fun cleanName(s: String): String = s.replace(Regex("""[,;\s]+"""), " ").trim().take(MAX_NAME).trim()

        fun fromMap(m: Map<*, *>): PayMethod? {
            val id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: return null
            val hidden = m["h"] == true
            // built-in ones only remember their place in the list and whether they're hidden
            if (id.startsWith(BUILT_IN)) return PaidWith.builtIn.firstOrNull { it.id == id }?.copy(hidden = hidden)
            val name = (m["n"] as? String)?.let(::cleanName)?.takeIf { it.isNotEmpty() } ?: return null
            val kind = PayKind.of(m["k"] as? String)
            return PayMethod(
                id, name, kind,
                color = (m["c"] as? Number)?.toLong() ?: CATEGORY_COLORS.first(),
                last4 = (m["l4"] as? String)?.takeIf { LAST4.matches(it) }.orEmpty(),
                dueDay = if (kind == PayKind.CREDIT) (m["due"] as? Number)?.toInt()?.takeIf { it in 1..31 } ?: 0 else 0,
                hidden = hidden,
            )
        }
    }
}

/** How an entry was paid. Optional; an empty label means not set. */
object PaidWith {
    /** Shown for an entry with no payment method. */
    const val NOT_SET = "Not set"
    const val MAX_CUSTOM = 30

    /** The methods that come with the app. They can be hidden and moved, but not renamed or removed. */
    val builtIn: List<PayMethod> = listOf(
        PayMethod("b-cash", "Cash", PayKind.CASH, 0xFF2FA05E),
        PayMethod("b-credit", "Credit card", PayKind.CREDIT, 0xFF3D7BE0),
        PayMethod("b-debit", "Debit card", PayKind.DEBIT, 0xFF17A2B8),
        PayMethod("b-gift", "Gift card", PayKind.GIFT, 0xFFD6457A),
        PayMethod("b-rewards", "Rewards", PayKind.REWARDS, 0xFFC79A12),
        PayMethod("b-other", "Other", PayKind.OTHER, 0xFF7A8088),
    )

    /** Every method in the person's order, hidden ones included. Observed by the screens, so lists update at once. */
    var methods: List<PayMethod> by mutableStateOf(builtIn)
        private set

    val visible: List<PayMethod> get() = methods.filterNot { it.hidden }

    fun replace(saved: List<PayMethod>) { methods = all(saved) }

    /** The saved list plus any built-in method it doesn't mention yet. */
    fun all(saved: List<PayMethod>): List<PayMethod> =
        saved + builtIn.filter { b -> saved.none { it.id == b.id } }

    /** Puts a new method after the person's other ones and ahead of the built-in ones that follow them. */
    fun insert(list: List<PayMethod>, m: PayMethod): List<PayMethod> {
        val at = (list.indexOfLast { !it.builtIn } + 1).takeIf { it > 0 } ?: 0
        return list.take(at) + m + list.drop(at)
    }

    fun byLabel(label: String): PayMethod? = methods.firstOrNull { it.label.equals(label, ignoreCase = true) }

    /** Tidies a stored label. Any label is kept: its method may not have loaded yet, or may have been removed. */
    fun clean(v: String?): String {
        val s = v?.replace(Regex("""[,;\s]+"""), " ")?.trim()?.take(40).orEmpty()
        return builtIn.firstOrNull { it.name.equals(s, ignoreCase = true) }?.name ?: s
    }
}

/** The next time a bill due on [day] of each month comes round, today included. Short months use their last day. */
fun nextDueDate(day: Int, today: LocalDate): LocalDate {
    fun on(m: YearMonth) = m.atDay(minOf(day, m.lengthOfMonth()))
    val m = YearMonth.from(today)
    return on(m).takeIf { !it.isBefore(today) } ?: on(m.plusMonths(1))
}

/** What the morning alert says about a card bill, or null on days with nothing to say (3 days before, 1 day before, the day). */
fun cardDueText(label: String, day: Int, today: LocalDate): String? =
    when (java.time.temporal.ChronoUnit.DAYS.between(today, nextDueDate(day, today)).toInt()) {
        0 -> "$label bill is due today"
        1 -> "$label bill is due tomorrow"
        3 -> "$label bill is due in 3 days"
        else -> null
    }
