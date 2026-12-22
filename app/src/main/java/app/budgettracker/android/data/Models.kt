package app.budgettracker.android.data

import java.util.UUID

/**
 * One expense. Field names in the stored map (id, d, n, a, c, t) match the web version's
 * backup file, so a backup from the browser tracker can be restored into the app.
 */
data class Expense(
    val id: String = UUID.randomUUID().toString(),
    val date: String,          // yyyy-MM-dd
    val name: String,
    val amount: Double,
    val category: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** true for money coming in (pay, refunds); kept out of all spending totals */
    val income: Boolean = false,
    /** true for spending the person chose to keep out of the budget and every total (e.g. reimbursed trips) */
    val unaccounted: Boolean = false,
    /** who will pay this back (only for unaccounted spending); empty when nobody owes it */
    val owedBy: String = "",
    /** true once [owedBy] has paid it back */
    val settled: Boolean = false,
    /** a short free-text note, e.g. "airport ride"; searchable */
    val note: String = "",
    /** receipt pictures kept for reference (stored in the person's own Google Drive, see Receipts) */
    val receipts: List<Receipt> = emptyList(),
    /** how it was paid: the label of a [PayMethod]; empty when not set */
    val paidWith: String = "",
    /** labels like "goa-trip" for adding up across categories (see [Tags]) */
    val tags: List<String> = emptyList(),
    /** the same short code on every part of one split purchase; empty when it wasn't split */
    val split: String = "",
) {
    val month: String get() = date.take(7)

    fun toMap(): Map<String, Any> {
        val m = mutableMapOf<String, Any>("id" to id, "d" to date, "n" to name, "a" to amount, "c" to category, "t" to createdAt)
        if (income) m["k"] = "in" else if (unaccounted) m["k"] = "un"
        if (owedBy.isNotBlank()) { m["ow"] = owedBy; if (settled) m["ws"] = true }
        if (note.isNotBlank()) m["nt"] = note
        if (receipts.isNotEmpty()) m["rc"] = receipts.map { it.toMap() }
        if (paidWith.isNotBlank()) m["pw"] = paidWith
        if (tags.isNotEmpty()) m["tg"] = tags
        if (split.isNotEmpty()) m["sp"] = split
        return m
    }

    companion object {
        private val DATE = Regex("""^\d{4}-\d\d-\d\d$""")

        fun fromMap(m: Map<*, *>): Expense? {
            val d = m["d"] as? String ?: return null
            if (!DATE.matches(d) || runCatching { java.time.LocalDate.parse(d) }.isFailure) return null // e.g. 2026-02-30
            val a = (m["a"] as? Number)?.toDouble() ?: return null
            if (a.isNaN() || a.isInfinite() || a <= 0) return null
            // any name is kept (a category the person added may not have loaded yet); it shows in grey until it does
            val c = (m["c"] as? String)?.trim()?.take(30)?.takeIf { it.isNotEmpty() } ?: Categories.OTHER
            return Expense(
                id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                date = d,
                name = ((m["n"] as? String) ?: "Misc").take(60),
                amount = a,
                category = c,
                createdAt = (m["t"] as? Number)?.toLong() ?: 0L,
                income = m["k"] == "in",
                unaccounted = m["k"] == "un",
                owedBy = (m["ow"] as? String)?.trim()?.take(30).orEmpty(),
                settled = m["ws"] == true,
                note = (m["nt"] as? String)?.trim()?.take(100).orEmpty(),
                receipts = (m["rc"] as? List<*>).orEmpty()
                    .mapNotNull { (it as? Map<*, *>)?.let(Receipt::fromMap) }
                    .distinctBy { it.id }.take(Receipt.MAX_PER_ENTRY),
                paidWith = PaidWith.clean(m["pw"] as? String),
                tags = Tags.cleanAll((m["tg"] as? List<*>).orEmpty().filterIsInstance<String>()),
                split = (m["sp"] as? String)?.take(12).orEmpty(),
            )
        }
    }
}

/**
 * A receipt kept with an entry, just for reference (the app doesn't read it).
 * [id] is the file's id in the person's own Google Drive (the app's hidden folder); [pdf] is false for a photo.
 */
data class Receipt(val id: String, val pdf: Boolean = false) {
    fun toMap(): Map<String, Any> = if (pdf) mapOf("i" to id, "p" to true) else mapOf("i" to id)

    companion object {
        const val MAX_PER_ENTRY = 5
        private val ID = Regex("""^[A-Za-z0-9_-]{8,200}$""")

        fun fromMap(m: Map<*, *>): Receipt? {
            val id = (m["i"] as? String)?.takeIf { ID.matches(it) } ?: return null
            return Receipt(id, pdf = m["p"] == true)
        }
    }
}

/** A category the person added themselves. [color] is an ARGB value from [CATEGORY_COLORS]. */
data class CustomCategory(val name: String, val color: Long) {
    fun toMap(): Map<String, Any> = mapOf("n" to name, "c" to color)

    companion object {
        fun fromMap(m: Map<*, *>): CustomCategory? {
            val n = (m["n"] as? String)?.trim()?.take(24)?.takeIf { it.isNotEmpty() } ?: return null
            val c = (m["c"] as? Number)?.toLong() ?: CATEGORY_COLORS.first()
            return CustomCategory(n, c)
        }
    }
}

val CATEGORY_COLORS: List<Long> = listOf(
    0xFFE0524D, 0xFFE08A2B, 0xFFC79A12, 0xFF2FA05E, 0xFF17A2B8,
    0xFF3D7BE0, 0xFF5B6CE0, 0xFF8B5CD6, 0xFFC455C4, 0xFFD6457A,
)

/** A one-tap button with a fixed price, e.g. Bus fare $2.90. Each person adds their own. */
data class Preset(val name: String, val amount: Double)

/** New users start with no buttons; they add their own in Settings. */
val DEFAULT_PRESETS: List<Preset> = emptyList()

/** Money put aside toward a target, e.g. an emergency fund. */
data class Goal(val id: String, val name: String, val target: Double, val saved: Double) {
    fun toMap(): Map<String, Any> = mapOf("id" to id, "n" to name, "target" to target, "saved" to saved)

    companion object {
        fun fromMap(m: Map<*, *>): Goal? {
            val id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: return null
            val n = (m["n"] as? String)?.trim()?.take(40)?.takeIf { it.isNotEmpty() } ?: return null
            val target = (m["target"] as? Number)?.toDouble()?.takeIf { it > 0 && !it.isInfinite() } ?: return null
            val saved = (m["saved"] as? Number)?.toDouble()?.takeIf { !it.isNaN() && !it.isInfinite() }?.coerceAtLeast(0.0) ?: 0.0
            return Goal(id, n, target, saved)
        }
    }
}

data class Settings(
    val budget: Double = 0.0,
    val presets: List<Preset> = DEFAULT_PRESETS,
    /** item name (lowercase) -> category the user chose; beats the keyword rules */
    val learn: Map<String, String> = emptyMap(),
    val recurring: List<Recurring> = emptyList(),
    /** category -> monthly limit in dollars */
    val limits: Map<String, Double> = emptyMap(),
    val goals: List<Goal> = emptyList(),
    /** currency code the person chose (see Cur); empty until they choose */
    val currency: String = "",
    val customCategories: List<CustomCategory> = emptyList(),
    /** carry unspent budget from one month into the next */
    val rollover: Boolean = false,
    /** "yyyy-MM" -> a budget set just for that month, instead of the usual one */
    val monthBudgets: Map<String, Double> = emptyMap(),
    /** the person's payment methods in their order; built-in ones appear here once moved or hidden (see PaidWith.all) */
    val payMethods: List<PayMethod> = emptyList(),
    /** id of the payment method new spending starts with; empty for none */
    val defaultPay: String = "",
    /** day the budget month starts on (1..28); 1 = calendar months */
    val monthStart: Int = 1,
) {
    /** Label of the default payment method, or "" when there is none (or it's hidden). */
    val defaultPaidWith: String
        get() = PaidWith.all(payMethods).firstOrNull { it.id == defaultPay && !it.hidden }?.label.orEmpty()

    fun toMap(): Map<String, Any> = mapOf(
        "budget" to budget,
        "presets" to presets.map { mapOf("n" to it.name, "a" to it.amount) },
        "learn" to learn,
        "recurring" to recurring.filter { it.every == Every.MONTH }.map { it.toMap() },
        "otherBills" to recurring.filter { it.every != Every.MONTH }.map { it.toMap() },
        "limits" to limits,
        "goals" to goals.map { it.toMap() },
        "currency" to currency,
        "customCategories" to customCategories.map { it.toMap() },
        "rollover" to rollover,
        "monthBudgets" to monthBudgets,
        "payMethods" to payMethods.map { it.toMap() },
        "defaultPay" to defaultPay,
        "monthStart" to monthStart,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): Settings {
            if (m == null) return Settings()
            val budget = (m["budget"] as? Number)?.toDouble()?.takeIf { it >= 0 } ?: 0.0
            val presets = (m["presets"] as? List<*>)?.mapNotNull { p ->
                val pm = p as? Map<*, *> ?: return@mapNotNull null
                val n = (pm["n"] as? String)?.trim()?.take(40) ?: return@mapNotNull null
                val a = (pm["a"] as? Number)?.toDouble() ?: return@mapNotNull null
                if (n.isEmpty() || a <= 0) null else Preset(n, a)
            } ?: DEFAULT_PRESETS
            val learn = (m["learn"] as? Map<*, *>)?.mapNotNull { (k, v) ->
                val key = (k as? String)?.take(60) ?: return@mapNotNull null
                val cat = (v as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                key to cat
            }?.toMap() ?: emptyMap()
            // bills that aren't monthly are stored apart: versions before 1.1.0 would charge them every month
            val recurring = ((m["recurring"] as? List<*>).orEmpty() + (m["otherBills"] as? List<*>).orEmpty())
                .mapNotNull { (it as? Map<*, *>)?.let(Recurring::fromMap) }.distinctBy { it.id }
            val limits = (m["limits"] as? Map<*, *>)?.mapNotNull { (k, v) ->
                val cat = (k as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val amt = (v as? Number)?.toDouble()?.takeIf { it > 0 && !it.isInfinite() } ?: return@mapNotNull null
                cat to amt
            }?.toMap() ?: emptyMap()
            val goals = (m["goals"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(Goal::fromMap) }
                ?.distinctBy { it.id } ?: emptyList()
            val currency = (m["currency"] as? String)?.takeIf { c -> Cur.entries.any { it.code == c } } ?: ""
            val customCategories = (m["customCategories"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(CustomCategory::fromMap) }
                ?.filter { c -> c.name !in Categories.builtIn }?.distinctBy { it.name.lowercase() }?.take(20) ?: emptyList()
            val monthKey = Regex("""\d{4}-\d\d""")
            val monthBudgets = (m["monthBudgets"] as? Map<*, *>)?.mapNotNull { (k, v) ->
                val key = (k as? String)?.takeIf { monthKey.matches(it) } ?: return@mapNotNull null
                val amt = (v as? Number)?.toDouble()?.takeIf { it > 0 && !it.isInfinite() } ?: return@mapNotNull null
                key to amt
            }?.toMap() ?: emptyMap()
            val payMethods = (m["payMethods"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(PayMethod::fromMap) }
                ?.distinctBy { it.id } ?: emptyList()
            return Settings(budget, presets, learn, recurring, limits, goals, currency, customCategories,
                rollover = m["rollover"] == true, monthBudgets = monthBudgets,
                payMethods = payMethods, defaultPay = (m["defaultPay"] as? String).orEmpty(),
                monthStart = (m["monthStart"] as? Number)?.toInt()?.takeIf { it in 1..MonthStart.MAX } ?: 1)
        }
    }
}
