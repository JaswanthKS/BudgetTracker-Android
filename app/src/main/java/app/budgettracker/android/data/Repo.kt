package app.budgettracker.android.data

import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Cloud storage, private per person:
 *   users/{uid}/months/{yyyy-MM}   { items: [ {id,d,n,a,c,t}, ... ] }   one document per month
 *   users/{uid}/meta/settings      { budget, presets, learn }
 *
 * One document per month keeps reads tiny, which keeps a family group well inside Firebase's free tier.
 * Firestore keeps a copy on the phone, so the app works offline and syncs when it's back online.
 *
 * SAFE WRITES: nothing here ever replaces a whole month or the whole settings document.
 * Expenses are added/removed individually (arrayUnion / arrayRemove) and settings fields are
 * merged one at a time. So two phones on the same account, or a phone that was offline, can't
 * wipe out each other's entries; Firestore combines the changes when it syncs.
 */
class Repo(uid: String) : Store {
    private val db = Firebase.firestore
    private val user = db.collection("users").document(uid)
    private val months = user.collection("months")
    private val settingsDoc = user.collection("meta").document("settings")

    /** Exactly what the server holds for each entry, so arrayRemove always matches it. */
    private val stored = HashMap<String, Map<*, *>>()
    private fun storedForm(e: Expense): Any = stored[e.id] ?: e.toMap()

    fun listenItems(onChange: (List<Expense>) -> Unit, onError: (Exception) -> Unit): ListenerRegistration =
        months.addSnapshotListener { snap, err ->
            if (err != null) { onError(err); return@addSnapshotListener }
            stored.clear()
            val list = snap?.documents.orEmpty().flatMap { doc ->
                (doc.get("items") as? List<*>).orEmpty().mapNotNull { raw ->
                    val m = raw as? Map<*, *> ?: return@mapNotNull null
                    Expense.fromMap(m)?.also { e -> if (m["id"] == e.id) stored[e.id] = m }
                }
            }.distinctBy { it.id }
            onChange(list)
        }

    fun listenSettings(onChange: (Settings) -> Unit, onError: (Exception) -> Unit): ListenerRegistration =
        settingsDoc.addSnapshotListener { snap, err ->
            if (err != null) { onError(err); return@addSnapshotListener }
            onChange(Settings.fromMap(snap?.data))
        }

    // ---------- expenses ----------

    override fun add(list: List<Expense>) {
        list.forEach { stored[it.id] = it.toMap() }
        list.groupBy { it.month }.forEach { (m, l) ->
            l.chunked(200).forEach { chunk ->
                months.document(m).set(
                    mapOf("items" to FieldValue.arrayUnion(*chunk.map { it.toMap() }.toTypedArray())),
                    SetOptions.merge(),
                ).reportFailure("add entries")
            }
        }
    }

    /** Like [add], but waits (up to 5 s) for the write — used by the widget, which may be closed right after. */
    suspend fun addAndWait(list: List<Expense>) {
        list.groupBy { it.month }.forEach { (m, l) ->
            try {
                withTimeoutOrNull(5_000) {
                    months.document(m).set(
                        mapOf("items" to FieldValue.arrayUnion(*l.map { it.toMap() }.toTypedArray())),
                        SetOptions.merge(),
                    ).await()
                }
            } catch (e: Exception) {
                Report.problem("widget add", e); throw e
            }
        }
    }

    override fun remove(list: List<Expense>) {
        list.groupBy { it.month }.forEach { (m, l) ->
            l.chunked(200).forEach { chunk ->
                months.document(m).update("items", FieldValue.arrayRemove(*chunk.map { storedForm(it) }.toTypedArray()))
                    .reportFailure("delete entries")
            }
        }
        list.forEach { stored.remove(it.id) }
    }

    /** Edit entries: each old version is removed and the new one added, together in one batch. */
    override fun replace(pairs: List<Pair<Expense, Expense>>) {
        pairs.chunked(200).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (old, _) -> batch.update(months.document(old.month), "items", FieldValue.arrayRemove(storedForm(old))) }
            chunk.forEach { (_, new) ->
                batch.set(months.document(new.month), mapOf("items" to FieldValue.arrayUnion(new.toMap())), SetOptions.merge())
            }
            batch.commit().reportFailure("save edit")
            chunk.forEach { (_, new) -> stored[new.id] = new.toMap() }
        }
    }

    override fun swap(out: List<Expense>, into: List<Expense>) {
        val batch = db.batch()
        out.forEach { batch.update(months.document(it.month), "items", FieldValue.arrayRemove(storedForm(it))) }
        into.forEach { batch.set(months.document(it.month), mapOf("items" to FieldValue.arrayUnion(it.toMap())), SetOptions.merge()) }
        batch.commit().reportFailure("save split")
        out.forEach { stored.remove(it.id) }
        into.forEach { stored[it.id] = it.toMap() }
    }

    /** The settings as the server has them now (not the phone's copy). Fails without a connection. */
    suspend fun settingsFromServer(): Settings {
        months.get(Source.SERVER).await() // also brings the entries up to date
        return Settings.fromMap(settingsDoc.get(Source.SERVER).await().data)
    }

    // ---------- settings: each field merged on its own ----------

    override fun setCurrency(code: String) { settingsDoc.set(mapOf("currency" to code), SetOptions.merge()).reportFailure("save settings") }

    override fun setBudget(b: Double) { settingsDoc.set(mapOf("budget" to b), SetOptions.merge()).reportFailure("save settings") }

    override fun setRollover(on: Boolean) { settingsDoc.set(mapOf("rollover" to on), SetOptions.merge()).reportFailure("save settings") }

    override fun setMonthStart(day: Int) { settingsDoc.set(mapOf("monthStart" to day), SetOptions.merge()).reportFailure("save settings") }

    /** amount <= 0 removes the one-month budget, so the usual budget applies again */
    override fun setMonthBudget(month: String, amount: Double) {
        val v: Any = if (amount > 0) amount else FieldValue.delete()
        settingsDoc.set(mapOf("monthBudgets" to mapOf(month to v)), SetOptions.merge()).reportFailure("save settings")
    }

    override fun setPresets(list: List<Preset>) {
        settingsDoc.set(mapOf("presets" to list.map { mapOf("n" to it.name, "a" to it.amount) }), SetOptions.merge()).reportFailure("save settings")
    }

    override fun setRecurring(list: List<Recurring>) {
        // kept in two lists so older versions of the app never see (and overcharge) bills that aren't monthly
        val (monthly, other) = list.partition { it.every == Every.MONTH }
        settingsDoc.set(mapOf("recurring" to monthly.map { it.toMap() }, "otherBills" to other.map { it.toMap() }), SetOptions.merge())
            .reportFailure("save settings")
    }

    /** amount <= 0 removes the limit */
    override fun setLimit(category: String, amount: Double) {
        val v: Any = if (amount > 0) amount else FieldValue.delete()
        settingsDoc.set(mapOf("limits" to mapOf(category to v)), SetOptions.merge()).reportFailure("save settings")
    }

    override fun setCustomCategories(list: List<CustomCategory>) {
        settingsDoc.set(mapOf("customCategories" to list.map { it.toMap() }), SetOptions.merge()).reportFailure("save settings")
    }

    override fun setPayMethods(list: List<PayMethod>) {
        settingsDoc.set(mapOf("payMethods" to list.map { it.toMap() }), SetOptions.merge()).reportFailure("save settings")
    }

    override fun setDefaultPay(id: String) { settingsDoc.set(mapOf("defaultPay" to id), SetOptions.merge()).reportFailure("save settings") }

    override fun setGoals(list: List<Goal>) {
        settingsDoc.set(mapOf("goals" to list.map { it.toMap() }), SetOptions.merge()).reportFailure("save settings")
    }

    override fun learn(name: String, category: String) {
        settingsDoc.set(mapOf("learn" to mapOf(name to category)), SetOptions.merge()).reportFailure("save settings")
    }

    override fun forget(name: String) {
        settingsDoc.set(mapOf("learn" to mapOf(name to FieldValue.delete())), SetOptions.merge()).reportFailure("save settings")
    }

    companion object {
        /** Deletes every document this person has. Needs a connection (asks the server, not the cache). */
        suspend fun deleteAll(uid: String) {
            val user = Firebase.firestore.collection("users").document(uid)
            user.collection("months").get().await().documents.forEach { it.reference.delete().await() }
            user.collection("meta").document("settings").delete().await()
        }
    }
}
