package app.budgettracker.android

import app.budgettracker.android.data.CurrencyPref
import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.ListenerRegistration
import app.budgettracker.android.data.Alerts
import app.budgettracker.android.data.Auth
import app.budgettracker.android.data.BudgetData
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.CustomCategory
import app.budgettracker.android.data.DEFAULT_PRESETS
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.Goal
import app.budgettracker.android.data.PaidWith
import app.budgettracker.android.data.PayMethod
import app.budgettracker.android.data.Parsed
import app.budgettracker.android.data.Preset
import app.budgettracker.android.data.Receipt
import app.budgettracker.android.data.Receipts
import app.budgettracker.android.data.Report
import app.budgettracker.android.data.Recurring
import app.budgettracker.android.data.dueCharges
import app.budgettracker.android.data.money
import app.budgettracker.android.data.Repo
import app.budgettracker.android.data.Settings
import app.budgettracker.android.data.Weekly
import app.budgettracker.android.data.decodeBackup
import app.budgettracker.android.data.encodeBackup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import androidx.glance.appwidget.updateAll
import app.budgettracker.android.widget.BudgetWidget
import app.budgettracker.android.widget.WidgetStore
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import java.util.Locale

class BudgetViewModel(app: Application) : AndroidViewModel(app) {

    private val _user = MutableStateFlow<FirebaseUser?>(Firebase.auth.currentUser)
    val user: StateFlow<FirebaseUser?> = _user.asStateFlow()

    private val _items = MutableStateFlow<List<Expense>>(emptyList())
    val items: StateFlow<List<Expense>> = _items.asStateFlow()

    /** Money in (pay, refunds). Kept separate so every spending total stays spending-only. */
    private val _income = MutableStateFlow<List<Expense>>(emptyList())
    val income: StateFlow<List<Expense>> = _income.asStateFlow()

    /** Spending kept out of the budget and every total. Shown only when the person turns on "Show unaccounted" on Home. */
    private val _unaccounted = MutableStateFlow<List<Expense>>(emptyList())
    val unaccounted: StateFlow<List<Expense>> = _unaccounted.asStateFlow()

    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    /** True once both expenses and settings have arrived, so nothing is shown or saved from defaults. */
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private var itemsIn = false
    private var settingsIn = false

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private var repo: Repo? = null
    private var uid: String? = null
    private val listeners = mutableListOf<ListenerRegistration>()

    private val authListener = FirebaseAuth.AuthStateListener { a -> attach(a.currentUser) }

    init {
        Firebase.auth.addAuthStateListener(authListener) // also fires right away with the current user
        // keep the home-screen widget in step with today's total and the one-tap buttons
        viewModelScope.launch {
            combine(_user, _items, _settings, _loaded) { u, items, s, loaded -> Triple(u != null && loaded, items, s) }
                .collectLatest { (ready, items, s) ->
                    if (!ready && _user.value != null) return@collectLatest // still loading: keep the last widget data
                    delay(300)
                    val today = LocalDate.now().toString()
                    WidgetStore.save(
                        getApplication<Application>(), ready,
                        items.filter { it.date == today }.sumOf { it.amount },
                        s.presets.map { WidgetStore.Button(it.name, it.amount, Categories.of(it.name, s.learn)) },
                        s.defaultPaidWith,
                    )
                    runCatching { BudgetWidget().updateAll(getApplication<Application>()) }
                    if (ready) runCatching { Alerts.saveSnapshot(getApplication<Application>(), s, items) }
                    if (ready) runCatching { Weekly.saveSnapshot(getApplication<Application>(), items) }
                }
        }
    }

    private fun markLoaded() { _loaded.value = itemsIn && settingsIn }

    private fun attach(u: FirebaseUser?) {
        _user.value = u
        if (u?.uid == uid) return
        listeners.forEach { it.remove() }
        listeners.clear()
        _items.value = emptyList(); _income.value = emptyList(); _unaccounted.value = emptyList(); _settings.value = Settings(); Categories.replaceCustom(emptyList()); PaidWith.replace(emptyList()); _syncError.value = null
        itemsIn = false; settingsIn = false; markLoaded()
        uid = u?.uid
        if (u == null) { repo = null; return }
        val r = Repo(u.uid)
        repo = r
        listeners += r.listenItems(
            onChange = { all ->
                _items.value = all.filterNot { it.income || it.unaccounted }
                _income.value = all.filter { it.income }
                _unaccounted.value = all.filter { it.unaccounted }
                _syncError.value = null; itemsIn = true; markLoaded()
            },
            onError = { Report.problem("sync entries", it); _syncError.value = it.message; itemsIn = true; markLoaded() },
        )
        listeners += r.listenSettings(
            onChange = {
                _settings.value = it; settingsIn = true; markLoaded()
                if (it.currency.isNotEmpty()) CurrencyPref.set(it.currency)
                Categories.replaceCustom(it.customCategories)
                PaidWith.replace(it.payMethods)
            },
            onError = { Report.problem("sync settings", it); settingsIn = true; markLoaded() },
        )
    }

    override fun onCleared() {
        Firebase.auth.removeAuthStateListener(authListener)
        listeners.forEach { it.remove() }
    }

    /**
     * Runs in the ViewModel's scope so switching tabs can't cut it off halfway.
     * Listening stops first so the deletion doesn't flash an empty screen with errors.
     */
    fun deleteAccount(activity: Activity, onFailed: () -> Unit) {
        viewModelScope.launch {
            Auth.deleteAccount(activity) { id ->
                listeners.forEach { it.remove() }
                listeners.clear()
                // receipts in the person's Drive folder first (needs them still signed in); best effort
                runCatching { Receipts.deleteAll(getApplication<Application>()) }.onFailure { Report.problem("delete receipts", it) }
                Repo.deleteAll(id)
            }.onFailure {
                Report.problem("delete account", it)
                // Didn't finish: re-attach so the app keeps working normally
                uid = null; attach(Firebase.auth.currentUser)
                onFailed()
            }
        }
    }

    // ---------- writes: update the screen immediately, then save just the change ----------

    fun categoryFor(name: String): String = Categories.of(name, _settings.value.learn)

    /**
     * Returns the new expenses so the caller can offer Undo. A day or payment method typed with an item
     * beats [date] and [paidWith]. [unaccounted] keeps them out of the budget and all totals.
     */
    fun add(
        parsed: List<Parsed>, date: LocalDate, unaccounted: Boolean = false, owedBy: String = "", note: String = "",
        receipts: List<Receipt> = emptyList(), paidWith: String = "",
    ): List<Expense> {
        val made = parsed.filter { it.ok }.map {
            Expense(date = (it.date ?: date).toString(), name = it.name, amount = it.amount, category = it.category,
                unaccounted = unaccounted, owedBy = if (unaccounted) owedBy.trim().take(30) else "", note = note.trim().take(100),
                receipts = receipts, paidWith = PaidWith.clean(it.paidWith.ifBlank { paidWith }))
        }
        if (made.isNotEmpty()) { put(made); repo?.add(made) }
        return made
    }

    fun addPreset(
        p: Preset, date: LocalDate, unaccounted: Boolean = false, owedBy: String = "", note: String = "",
        receipts: List<Receipt> = emptyList(), paidWith: String = "",
    ): List<Expense> {
        val e = Expense(date = date.toString(), name = p.name, amount = p.amount, category = categoryFor(p.name),
            unaccounted = unaccounted, owedBy = if (unaccounted) owedBy.trim().take(30) else "", note = note.trim().take(100),
            receipts = receipts, paidWith = PaidWith.clean(paidWith))
        put(listOf(e))
        repo?.add(listOf(e))
        return listOf(e)
    }

    /** Marks an unaccounted entry as paid back (or not). Returns the updated entry so the caller can offer Undo. */
    fun setSettled(e: Expense, settled: Boolean): Expense {
        val new = e.copy(settled = settled)
        if (new == e) return e
        _unaccounted.value = _unaccounted.value.map { if (it.id == e.id) new else it }
        repo?.replace(listOf(e to new))
        return new
    }

    /** Puts new spending in the right list: counted spending, or unaccounted spending. */
    private fun put(list: List<Expense>) {
        _items.value = _items.value + list.filterNot { it.unaccounted }
        _unaccounted.value = _unaccounted.value + list.filter { it.unaccounted }
    }

    fun remove(list: List<Expense>) {
        val ids = list.map { it.id }.toSet()
        _items.value = _items.value.filterNot { it.id in ids }
        _unaccounted.value = _unaccounted.value.filterNot { it.id in ids }
        repo?.remove(list)
        cleanupReceipts(list.flatMap { it.receipts })
    }

    fun restore(list: List<Expense>) {
        val have = (_items.value + _unaccounted.value).map { it.id }.toSet()
        val back = list.filterNot { it.id in have }
        if (back.isEmpty()) return
        put(back)
        repo?.add(back)
    }

    /** Saves an edited entry. If it was switched to or from unaccounted, it moves to the other list. */
    fun update(old: Expense, new: Expense) {
        if (old == new) return
        if (old.unaccounted == new.unaccounted) {
            if (new.unaccounted) _unaccounted.value = _unaccounted.value.map { if (it.id == old.id) new else it }
            else _items.value = _items.value.map { if (it.id == old.id) new else it }
        } else {
            _items.value = _items.value.filterNot { it.id == old.id }
            _unaccounted.value = _unaccounted.value.filterNot { it.id == old.id }
            put(listOf(new))
        }
        repo?.replace(listOf(old to new))
        cleanupReceipts(old.receipts.filter { r -> new.receipts.none { it.id == r.id } })
    }

    /**
     * Receipts that may no longer belong to any entry (deleted entry, receipt removed in Edit, or picked
     * in a form that was closed without saving). After a short wait — long enough for Undo — any of them
     * still not used by an entry is deleted from the person's Drive. Skipped if the account changed meanwhile.
     */
    fun cleanupReceipts(list: List<Receipt>) {
        if (list.isEmpty()) return
        val owner = uid ?: return
        viewModelScope.launch {
            delay(15_000)
            if (uid != owner || !_loaded.value) return@launch
            val inUse = (_items.value + _income.value + _unaccounted.value).flatMap { e -> e.receipts.map { it.id } }.toSet()
            val unused = list.distinctBy { it.id }.filterNot { it.id in inUse }
            if (unused.isNotEmpty()) Receipts.deleteQuietly(getApplication<Application>(), unused)
        }
    }

    /**
     * Remember that this item name belongs to this category, and fix past entries with the same name.
     * Returns how many past entries changed.
     */
    fun learn(name: String, category: String): Int {
        val key = name.lowercase().trim()
        _settings.value = _settings.value.copy(learn = _settings.value.learn + (key to category))
        repo?.learn(key, category)
        val pairs = _items.value.filter { it.name.lowercase().trim() == key && it.category != category }
            .map { it to it.copy(category = category) }
        if (pairs.isNotEmpty()) {
            val byId = pairs.associate { it.first.id to it.second }
            _items.value = _items.value.map { byId[it.id] ?: it }
            repo?.replace(pairs)
        }
        return pairs.size
    }

    fun forget(name: String) {
        _settings.value = _settings.value.copy(learn = _settings.value.learn - name)
        repo?.forget(name)
    }

    fun setCurrency(code: String) {
        CurrencyPref.set(code)
        _settings.value = _settings.value.copy(currency = code)
        repo?.setCurrency(code)
    }

    fun setBudget(b: Double) {
        val v = maxOf(0.0, b)
        _settings.value = _settings.value.copy(budget = v)
        repo?.setBudget(v)
    }

    fun setRollover(on: Boolean) {
        _settings.value = _settings.value.copy(rollover = on)
        repo?.setRollover(on)
    }

    /** A budget for just this month; amount <= 0 goes back to the usual budget. */
    fun setMonthBudget(month: YearMonth, amount: Double) {
        val key = month.toString()
        val cur = _settings.value.monthBudgets
        _settings.value = _settings.value.copy(monthBudgets = if (amount > 0) cur + (key to amount) else cur - key)
        repo?.setMonthBudget(key, amount)
    }

    // ---------- income ----------

    fun addIncome(name: String, amount: Double, date: LocalDate): Expense {
        val e = Expense(date = date.toString(), name = name.trim().ifEmpty { "Income" }, amount = amount,
            category = Categories.OTHER, income = true)
        _income.value = _income.value + e
        repo?.add(listOf(e))
        return e
    }

    fun removeIncome(e: Expense) {
        _income.value = _income.value.filterNot { it.id == e.id }
        repo?.remove(listOf(e))
    }

    fun restoreIncome(e: Expense) {
        if (_income.value.any { it.id == e.id }) return
        _income.value = _income.value + e
        repo?.add(listOf(e))
    }

    // ---------- savings goals ----------

    fun addGoal(name: String, target: Double) =
        setGoals(_settings.value.goals + Goal(UUID.randomUUID().toString().take(8), name.trim(), target, 0.0))

    /** Negative amounts take money back out; the balance never goes below zero. */
    fun addToGoal(id: String, amount: Double) = setGoals(_settings.value.goals.map {
        if (it.id == id) it.copy(saved = (it.saved + amount).coerceAtLeast(0.0)) else it
    })

    fun removeGoal(id: String) = setGoals(_settings.value.goals.filterNot { it.id == id })

    private fun setGoals(list: List<Goal>) {
        _settings.value = _settings.value.copy(goals = list)
        repo?.setGoals(list)
    }

    // ---------- your own categories ----------

    /** Adds a category of the person's own. Returns a message to show if it can't be added, or null when it was. */
    fun addCustomCategory(name: String, color: Long): String? {
        val n = name.trim().replace(Regex("\\s+"), " ").take(24)
        if (n.isEmpty()) return "Enter a name"
        if (Categories.names.any { it.equals(n, ignoreCase = true) }) return "That category already exists"
        if (Categories.custom.size >= 20) return "You can add up to 20 categories"
        setCustomCategories(_settings.value.customCategories + CustomCategory(n, color))
        return null
    }

    /** Removes one of the person's own categories. Entries that used it move to Other, so nothing disappears. */
    fun removeCustomCategory(name: String) {
        val moved = _items.value.filter { it.category == name }.map { it to it.copy(category = Categories.OTHER) }
        if (moved.isNotEmpty()) {
            val byId = moved.associate { it.first.id to it.second }
            _items.value = _items.value.map { byId[it.id] ?: it }
            repo?.replace(moved)
        }
        _settings.value.learn.filterValues { it == name }.keys.toList().forEach { forget(it) }
        if (name in _settings.value.limits) setLimit(name, 0.0)
        setCustomCategories(_settings.value.customCategories.filterNot { it.name == name })
    }

    private fun setCustomCategories(list: List<CustomCategory>) {
        _settings.value = _settings.value.copy(customCategories = list)
        Categories.replaceCustom(list)
        repo?.setCustomCategories(list)
    }

    // ---------- payment methods ----------

    /** Adds a payment method of the person's own. Returns a message to show if it can't be added, or null when it was. */
    fun addPayMethod(m: PayMethod): String? {
        val list = PaidWith.all(_settings.value.payMethods)
        if (list.count { !it.builtIn } >= PaidWith.MAX_CUSTOM) return "You can add up to ${PaidWith.MAX_CUSTOM} payment methods"
        payMethodProblem(m, list)?.let { return it }
        setPayMethods(PaidWith.insert(list, m))
        return null
    }

    /** Saves changes to a method. Entries that used it follow a new name. Returns a message if it can't be saved. */
    fun updatePayMethod(m: PayMethod): String? {
        val list = PaidWith.all(_settings.value.payMethods)
        val old = list.firstOrNull { it.id == m.id } ?: return "That payment method was removed"
        payMethodProblem(m, list)?.let { return it }
        setPayMethods(list.map { if (it.id == m.id) m else it })
        if (old.label != m.label) {
            val pairs = (_items.value + _unaccounted.value).filter { it.paidWith.equals(old.label, ignoreCase = true) }
                .map { it to it.copy(paidWith = m.label) }
            if (pairs.isNotEmpty()) {
                val byId = pairs.associate { it.first.id to it.second }
                _items.value = _items.value.map { byId[it.id] ?: it }
                _unaccounted.value = _unaccounted.value.map { byId[it.id] ?: it }
                repo?.replace(pairs)
            }
        }
        return null
    }

    private fun payMethodProblem(m: PayMethod, list: List<PayMethod>): String? = when {
        m.name.isBlank() -> "Enter a name"
        list.any { it.id != m.id && it.label.equals(m.label, ignoreCase = true) } -> "You already have “${m.label}”. Add its last 4 digits to tell them apart"
        else -> null
    }

    /** Moves a method one place up or down the list. */
    fun movePayMethod(id: String, up: Boolean) {
        val list = PaidWith.all(_settings.value.payMethods).toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in list.indices) return
        java.util.Collections.swap(list, i, j)
        setPayMethods(list)
    }

    fun setPayHidden(id: String, hidden: Boolean) =
        setPayMethods(PaidWith.all(_settings.value.payMethods).map { if (it.id == id) it.copy(hidden = hidden) else it })

    /** Removes one of the person's own methods. Entries that used it keep its name. */
    fun removePayMethod(id: String) = setPayMethods(_settings.value.payMethods.filterNot { it.id == id && !it.builtIn })

    /** The method new spending starts with; "" for none. */
    fun setDefaultPay(id: String) {
        _settings.value = _settings.value.copy(defaultPay = id)
        repo?.setDefaultPay(id)
    }

    fun setPayMethods(list: List<PayMethod>) {
        _settings.value = _settings.value.copy(payMethods = list)
        PaidWith.replace(list)
        repo?.setPayMethods(list)
    }

    // ---------- category limits ----------

    /** amount <= 0 removes the limit */
    fun setLimit(category: String, amount: Double) {
        val cur = _settings.value.limits
        _settings.value = _settings.value.copy(limits = if (amount > 0) cur + (category to amount) else cur - category)
        repo?.setLimit(category, amount)
    }

    /**
     * After adding [added], a warning if any of their categories just passed 80% or 100% of its
     * monthly limit (only counts entries dated this month). Null if nothing crossed a line.
     */
    fun limitWarning(added: List<Expense>, today: LocalDate = LocalDate.now()): String? {
        val limits = _settings.value.limits
        val month = today.toString().take(7)
        val now = added.filter { it.date.startsWith(month) }
        if (limits.isEmpty() || now.isEmpty()) return null
        val warnings = now.map { it.category }.distinct().mapNotNull { cat ->
            val lim = limits[cat] ?: return@mapNotNull null
            val after = _items.value.filter { it.category == cat && it.date.startsWith(month) }.sumOf { it.amount }
            val before = after - now.filter { it.category == cat }.sumOf { it.amount }
            when {
                after > lim && before <= lim -> "$cat is over its limit: ${money(after)} of ${money(lim)}"
                after >= lim * 0.8 && before < lim * 0.8 -> "$cat at ${(after / lim * 100).toInt()}% of its ${money(lim)} limit"
                else -> null
            }
        }
        return warnings.firstOrNull()
    }

    // ---------- recurring bills ----------

    /**
     * Adds any bill charges that have come due. Safe to call often: each charge has a fixed id,
     * and lastAdded moves forward so a charge you delete isn't added again.
     */
    fun applyRecurring(today: LocalDate = LocalDate.now()) {
        val s = _settings.value
        if (!_loaded.value || s.recurring.isEmpty()) return
        val have = _items.value.map { it.id }.toMutableSet()
        var changed = false
        val updated = s.recurring.map { r ->
            val (charges, last) = dueCharges(r, today, s.learn)
            if (last == r.lastAdded) return@map r
            changed = true
            val fresh = charges.filterNot { it.id in have }
            if (fresh.isNotEmpty()) {
                have += fresh.map { it.id }
                _items.value = _items.value + fresh
                repo?.add(fresh)
            }
            r.copy(lastAdded = last)
        }
        if (changed) setRecurring(updated)
    }

    /** Returns true if this month's charge was added right away (its day has already come). */
    fun addRecurring(name: String, amount: Double, day: Int): Boolean {
        val r = Recurring(
            id = UUID.randomUUID().toString().take(8),
            name = name.trim(),
            amount = amount,
            day = day.coerceIn(1, 31),
            lastAdded = YearMonth.now().minusMonths(1).toString(),
        )
        setRecurring(_settings.value.recurring + r)
        val before = _items.value.size
        applyRecurring()
        return _items.value.size > before
    }

    /** Stops future charges. Charges already added stay in your entries. */
    fun removeRecurring(id: String) = setRecurring(_settings.value.recurring.filterNot { it.id == id })

    private fun setRecurring(list: List<Recurring>) {
        _settings.value = _settings.value.copy(recurring = list)
        repo?.setRecurring(list)
    }

    fun setPresets(list: List<Preset>) {
        _settings.value = _settings.value.copy(presets = list)
        repo?.setPresets(list)
    }

    // ---------- export / backup ----------

    fun exportCsv(): String = buildString {
        appendLine("date,item,category,amount,unaccounted,owed_by,paid_back,note,paid_with")
        (_items.value + _income.value + _unaccounted.value).sortedBy { it.date }.forEach {
            val cat = if (it.income) "Income" else it.category
            val flag = if (it.unaccounted) "yes" else ""
            val owed = "\"${it.owedBy.replace("\"", "\"\"")}\""
            val paid = if (it.owedBy.isNotBlank() && it.settled) "yes" else ""
            appendLine("${it.date},\"${it.name.replace("\"", "\"\"")}\",$cat,${String.format(Locale.US, "%.2f", it.amount)},$flag,$owed,$paid,\"${it.note.replace("\"", "\"\"")}\",\"${it.paidWith.replace("\"", "\"\"")}\"")
        }
    }

    /** Same format as the browser tracker's backup, so files move between the two. */
    fun exportBackup(): String = encodeBackup(BudgetData(_items.value + _income.value + _unaccounted.value, _settings.value))

    /** Merges a backup in; entries already here are skipped. Returns entries added, or -1 if the file isn't a backup. */
    fun importBackup(text: String): Int {
        val d = decodeBackup(text) ?: return -1
        if (d.hasSettings) {
            val cur = _settings.value
            val s = d.settings
            if (cur.budget <= 0 && s.budget > 0) setBudget(s.budget)
            if (!cur.rollover && s.rollover) setRollover(true)
            s.monthBudgets.filterKeys { it !in cur.monthBudgets }.forEach { (k, v) -> setMonthBudget(YearMonth.parse(k), v) }
            if (cur.presets == DEFAULT_PRESETS && s.presets != DEFAULT_PRESETS) setPresets(s.presets)
            s.learn.filterKeys { it !in cur.learn }.forEach { (k, c) ->
                _settings.value = _settings.value.copy(learn = _settings.value.learn + (k to c))
                repo?.learn(k, c)
            }
            // your own categories first, so limits and entries that use them find them
            s.customCategories.forEach { addCustomCategory(it.name, it.color) }
            s.payMethods.filterNot { it.builtIn }.forEach { m -> if (cur.payMethods.none { it.id == m.id }) addPayMethod(m) }
            if (cur.defaultPay.isEmpty() && s.defaultPay.isNotEmpty()) setDefaultPay(s.defaultPay)
            s.limits.filterKeys { it !in _settings.value.limits }.forEach { (cat, amount) -> setLimit(cat, amount) }
            val newBills = s.recurring.filter { r -> cur.recurring.none { it.id == r.id } }
            if (newBills.isNotEmpty()) setRecurring(_settings.value.recurring + newBills)
            val newGoals = s.goals.filter { g -> cur.goals.none { it.id == g.id } }
            if (newGoals.isNotEmpty()) setGoals(_settings.value.goals + newGoals)
            if (cur.currency.isEmpty() && s.currency.isNotEmpty()) setCurrency(s.currency)
        }
        val have = (_items.value + _income.value + _unaccounted.value).map { it.id }.toSet()
        val add = d.items.filterNot { it.id in have }
        if (add.isNotEmpty()) {
            _items.value = _items.value + add.filterNot { it.income || it.unaccounted }
            _income.value = _income.value + add.filter { it.income }
            _unaccounted.value = _unaccounted.value + add.filter { it.unaccounted }
            repo?.add(add)
        }
        return add.size
    }
}
