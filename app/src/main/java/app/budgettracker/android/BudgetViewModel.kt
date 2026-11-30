package app.budgettracker.android

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.ListenerRegistration
import app.budgettracker.android.data.Auth
import app.budgettracker.android.data.BudgetData
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.DEFAULT_PRESETS
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.Parsed
import app.budgettracker.android.data.Preset
import app.budgettracker.android.data.Repo
import app.budgettracker.android.data.Settings
import app.budgettracker.android.data.decodeBackup
import app.budgettracker.android.data.encodeBackup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

class BudgetViewModel(app: Application) : AndroidViewModel(app) {

    private val _user = MutableStateFlow<FirebaseUser?>(Firebase.auth.currentUser)
    val user: StateFlow<FirebaseUser?> = _user.asStateFlow()

    private val _items = MutableStateFlow<List<Expense>>(emptyList())
    val items: StateFlow<List<Expense>> = _items.asStateFlow()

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
    }

    private fun markLoaded() { _loaded.value = itemsIn && settingsIn }

    private fun attach(u: FirebaseUser?) {
        _user.value = u
        if (u?.uid == uid) return
        listeners.forEach { it.remove() }
        listeners.clear()
        _items.value = emptyList(); _settings.value = Settings(); _syncError.value = null
        itemsIn = false; settingsIn = false; markLoaded()
        uid = u?.uid
        if (u == null) { repo = null; return }
        val r = Repo(u.uid)
        repo = r
        listeners += r.listenItems(
            onChange = { _items.value = it; _syncError.value = null; itemsIn = true; markLoaded() },
            onError = { _syncError.value = it.message; itemsIn = true; markLoaded() },
        )
        listeners += r.listenSettings(
            onChange = { _settings.value = it; settingsIn = true; markLoaded() },
            onError = { settingsIn = true; markLoaded() },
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
                Repo.deleteAll(id)
            }.onFailure {
                // Didn't finish: re-attach so the app keeps working normally
                uid = null; attach(Firebase.auth.currentUser)
                onFailed()
            }
        }
    }

    // ---------- writes: update the screen immediately, then save just the change ----------

    fun categoryFor(name: String): String = Categories.of(name, _settings.value.learn)

    /** Returns the new expenses so the caller can offer Undo. */
    fun add(parsed: List<Parsed>, date: LocalDate): List<Expense> {
        val made = parsed.filter { it.ok }.map {
            Expense(date = date.toString(), name = it.name, amount = it.amount, category = it.category)
        }
        if (made.isNotEmpty()) { _items.value = _items.value + made; repo?.add(made) }
        return made
    }

    fun addPreset(p: Preset, date: LocalDate): List<Expense> {
        val e = Expense(date = date.toString(), name = p.name, amount = p.amount, category = categoryFor(p.name))
        _items.value = _items.value + e
        repo?.add(listOf(e))
        return listOf(e)
    }

    fun remove(list: List<Expense>) {
        val ids = list.map { it.id }.toSet()
        _items.value = _items.value.filterNot { it.id in ids }
        repo?.remove(list)
    }

    fun restore(list: List<Expense>) {
        val have = _items.value.map { it.id }.toSet()
        val back = list.filterNot { it.id in have }
        if (back.isEmpty()) return
        _items.value = _items.value + back
        repo?.add(back)
    }

    fun update(old: Expense, new: Expense) {
        if (old == new) return
        _items.value = _items.value.map { if (it.id == old.id) new else it }
        repo?.replace(listOf(old to new))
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

    fun setBudget(b: Double) {
        val v = maxOf(0.0, b)
        _settings.value = _settings.value.copy(budget = v)
        repo?.setBudget(v)
    }

    fun setPresets(list: List<Preset>) {
        _settings.value = _settings.value.copy(presets = list)
        repo?.setPresets(list)
    }

    // ---------- export / backup ----------

    fun exportCsv(): String = buildString {
        appendLine("date,item,category,amount")
        _items.value.sortedBy { it.date }.forEach {
            appendLine("${it.date},\"${it.name.replace("\"", "\"\"")}\",${it.category},${String.format(Locale.US, "%.2f", it.amount)}")
        }
    }

    /** Same format as the browser tracker's backup, so files move between the two. */
    fun exportBackup(): String = encodeBackup(BudgetData(_items.value, _settings.value))

    /** Merges a backup in; entries already here are skipped. Returns entries added, or -1 if the file isn't a backup. */
    fun importBackup(text: String): Int {
        val d = decodeBackup(text) ?: return -1
        if (d.hasSettings) {
            val cur = _settings.value
            val s = d.settings
            if (cur.budget <= 0 && s.budget > 0) setBudget(s.budget)
            if (cur.presets == DEFAULT_PRESETS && s.presets != DEFAULT_PRESETS) setPresets(s.presets)
            s.learn.filterKeys { it !in cur.learn }.forEach { (k, c) ->
                _settings.value = _settings.value.copy(learn = _settings.value.learn + (k to c))
                repo?.learn(k, c)
            }
        }
        val have = _items.value.map { it.id }.toSet()
        val add = d.items.filterNot { it.id in have }
        if (add.isNotEmpty()) { _items.value = _items.value + add; repo?.add(add) }
        return add.size
    }
}
