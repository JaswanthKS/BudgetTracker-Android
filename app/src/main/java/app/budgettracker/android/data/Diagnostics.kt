package app.budgettracker.android.data

import android.content.Context
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Small, private bookkeeping that helps fix bugs:
 *  - a random ID for this install (not linked to the Google account) so crash reports and feedback can be matched,
 *  - the last few errors the app hit, kept on the phone and only sent if the person attaches them to feedback.
 * Errors are stored as "when, where, error type, short message"; never entry names, amounts or account IDs.
 */
object Diagnostics {
    private const val PREFS = "diagnostics"
    private const val KEEP = 20
    private var app: Context? = null

    fun init(context: Context) {
        app = context.applicationContext
        runCatching { FirebaseCrashlytics.getInstance().setUserId(installId()) }
    }

    fun installId(): String {
        val p = app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return "unknown"
        p.getString("id", null)?.let { return it }
        val id = UUID.randomUUID().toString().take(12)
        p.edit().putString("id", id).apply()
        return id
    }

    @Synchronized
    fun add(where: String, t: Throwable) {
        val p = app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        val at = LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
        val line = "$at $where: ${t.javaClass.simpleName}: ${t.message.orEmpty().replace('\n', ' ').take(100)}"
        val all = (p.getString("log", "").orEmpty().lines().filter { it.isNotBlank() } + line).takeLast(KEEP)
        p.edit().putString("log", all.joinToString("\n")).apply()
    }

    fun recent(): String = app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.getString("log", "").orEmpty()
}
