package app.budgettracker.android.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Using the app without an account: everything stays in one private file on this phone, in the same
 * format as a backup. If the person signs in later, the file is merged into their account and removed.
 */
object LocalBudget {
    private const val PREFS = "local_budget"
    private const val INBOX = "inbox"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun file(c: Context) = AtomicFile(File(File(c.applicationContext.filesDir, "local").apply { mkdirs() }, "budget.json"))

    /** True once the person chose to continue without an account on this phone. */
    fun isOn(c: Context): Boolean = prefs(c).getBoolean("on", false)

    fun turnOn(c: Context) { prefs(c).edit().putBoolean("on", true).apply() }

    /** What is saved here, or null when there is no file yet or it can't be read. */
    @Synchronized
    fun read(c: Context): String? {
        val f = file(c)
        if (!f.baseFile.exists()) return null
        return f.openRead().bufferedReader().use { it.readText() }
    }

    /** Swaps the whole file in one step, so a phone that dies halfway keeps the previous version. */
    @Synchronized
    fun write(c: Context, text: String) {
        // a save that was already on its way when the data was deleted must not bring it back
        println("SHOT write on=${isOn(c)} thread=${Thread.currentThread().name} dir=${c.applicationContext.filesDir}")
        if (!isOn(c)) return
        val f = file(c)
        val out = f.startWrite()
        try {
            out.write(text.toByteArray())
            f.finishWrite(out)
            println("SHOT finish " + f.baseFile.parentFile?.listFiles()?.joinToString { it.name + ":" + it.length() } + " has " + Regex("\"budget\":[0-9.]+").find(f.baseFile.readText())?.value)
        } catch (e: Exception) {
            f.failWrite(out); throw e
        }
    }

    /** Keeps an unreadable file under another name, so a new one can start without destroying it. */
    @Synchronized
    fun setAside(c: Context) {
        val f = file(c).baseFile
        if (f.exists()) f.renameTo(File(f.parentFile, "budget-unreadable.json"))
    }

    /** Removes the budget kept here and leaves this mode. [everything] also removes a file that was put aside. */
    @Synchronized
    fun clear(c: Context, everything: Boolean = false) {
        prefs(c).edit().clear().commit()
        file(c).delete()
        if (everything) file(c).baseFile.parentFile?.deleteRecursively()
    }

    // ---------- entries added by the home-screen widget ----------

    private val _arrivals = MutableStateFlow(0)
    /** Goes up when the widget adds something, so an open app picks it up at once. */
    val arrivals: StateFlow<Int> = _arrivals.asStateFlow()

    /** The app owns the file, so the widget leaves new entries here instead of writing to it. */
    @Synchronized
    fun leave(c: Context, e: Expense) {
        val list = JSONArray(prefs(c).getString(INBOX, "[]")).put(JSONObject(e.toMap()))
        prefs(c).edit().putString(INBOX, list.toString()).commit()
        _arrivals.value += 1
    }

    @Synchronized
    fun inbox(c: Context): List<Expense> = decodeBackup("""{"items":${prefs(c).getString(INBOX, "[]")}}""")?.items.orEmpty()

    /** Forgets these once they are safely in the file. */
    @Synchronized
    fun taken(c: Context, list: List<Expense>) {
        val ids = list.map { it.id }.toSet()
        val rest = inbox(c).filterNot { it.id in ids }
        prefs(c).edit().putString(INBOX, JSONArray(rest.map { JSONObject(it.toMap()) }).toString()).commit()
    }
}

/**
 * Where changes are saved: the person's account ([Repo]) or this phone ([LocalStore]).
 * The ViewModel updates the screen first, then calls one of these with just the change.
 */
interface Store {
    fun add(list: List<Expense>)
    fun remove(list: List<Expense>)
    /** Edit entries: old version to new version. */
    fun replace(pairs: List<Pair<Expense, Expense>>)
    /** Takes some entries out and puts others in as one step (a split, or its undo). */
    fun swap(out: List<Expense>, into: List<Expense>)
    fun setCurrency(code: String)
    fun setBudget(b: Double)
    fun setRollover(on: Boolean)
    fun setMonthStart(day: Int)
    fun setMonthBudget(month: String, amount: Double)
    fun setPresets(list: List<Preset>)
    fun setRecurring(list: List<Recurring>)
    fun setLimit(category: String, amount: Double)
    fun setCustomCategories(list: List<CustomCategory>)
    fun setPayMethods(list: List<PayMethod>)
    fun setDefaultPay(id: String)
    fun setGoals(list: List<Goal>)
    fun learn(name: String, category: String)
    fun forget(name: String)
}

/** On this phone the whole (small) file is written after every change, so each call just asks for a save. */
class LocalStore(private val save: () -> Unit) : Store {
    override fun add(list: List<Expense>) = save()
    override fun remove(list: List<Expense>) = save()
    override fun replace(pairs: List<Pair<Expense, Expense>>) = save()
    override fun swap(out: List<Expense>, into: List<Expense>) = save()
    override fun setCurrency(code: String) = save()
    override fun setBudget(b: Double) = save()
    override fun setRollover(on: Boolean) = save()
    override fun setMonthStart(day: Int) = save()
    override fun setMonthBudget(month: String, amount: Double) = save()
    override fun setPresets(list: List<Preset>) = save()
    override fun setRecurring(list: List<Recurring>) = save()
    override fun setLimit(category: String, amount: Double) = save()
    override fun setCustomCategories(list: List<CustomCategory>) = save()
    override fun setPayMethods(list: List<PayMethod>) = save()
    override fun setDefaultPay(id: String) = save()
    override fun setGoals(list: List<Goal>) = save()
    override fun learn(name: String, category: String) = save()
    override fun forget(name: String) = save()
}
