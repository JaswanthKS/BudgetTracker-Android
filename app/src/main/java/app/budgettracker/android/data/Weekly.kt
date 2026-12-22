package app.budgettracker.android.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.budgettracker.android.MainActivity
import app.budgettracker.android.R
import app.budgettracker.android.widget.WidgetStore
import org.json.JSONArray
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Optional Sunday-evening note on how the week went: total, against last week, the biggest category and
 * the no-spend days. Like the other notifications it is a setting of this phone, off by default, and works
 * from a small copy of your recent entries kept on this phone (the app refreshes it whenever entries change).
 */
object Weekly {
    private const val PREFS = "weekly"
    private const val CHANNEL = "weekly_summary"
    private const val HOUR = 18
    private const val KEEP_DAYS = 20L

    var enabled by mutableStateOf(false)
        private set

    fun load(context: Context) {
        enabled = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", false)
    }

    fun set(context: Context, on: Boolean) {
        val c = context.applicationContext
        enabled = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        if (on) schedule(c) else cancel(c)
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 5, Intent(context, WeeklyReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(context: Context) {
        if (!enabled) return
        val c = context.applicationContext
        val millis = nextSunday(LocalDateTime.now(), HOUR).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        c.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(c))
    }

    private fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
    }

    /** Keeps the last few weeks of entries (date, amount, category only) so the Sunday note can be worked out offline. */
    fun saveSnapshot(context: Context, items: List<Expense>, today: LocalDate = LocalDate.now()) {
        val from = today.minusDays(KEEP_DAYS).toString()
        val arr = JSONArray()
        items.filter { it.date >= from }.forEach { arr.put(JSONArray().put(it.date).put(it.amount).put(it.category)) }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("recent", arr.toString()).putString("saved", today.toString()).apply()
    }

    /** Removes the copy of recent entries kept for the summary. The on/off switch stays. */
    fun forget(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("recent").remove("saved").apply()
    }

    internal fun check(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now()
        val saved = runCatching { LocalDate.parse(p.getString("saved", null)) }.getOrNull() ?: return
        if (saved.isBefore(today.minusDays(8))) return // the app hasn't been opened for over a week: the numbers would be stale
        val entries = runCatching {
            val a = JSONArray(p.getString("recent", "[]"))
            (0 until a.length()).map { i -> a.getJSONArray(i).let { Slim(it.getString(0), it.getDouble(1), it.getString(2)) } }
        }.getOrNull() ?: return
        val w = weekSummary(entries, today)
        if (w.thisWeek <= 0.0) return // nothing logged this week: stay quiet
        val compare = when {
            w.lastWeek <= 0.0 -> null
            w.thisWeek < w.lastWeek -> "${money(w.lastWeek - w.thisWeek)} less than last week."
            w.thisWeek > w.lastWeek -> "${money(w.thisWeek - w.lastWeek)} more than last week."
            else -> "The same as last week."
        }
        val lines = listOfNotNull(
            compare,
            w.topCategory?.let { "Biggest category: $it (${money(w.topAmount)})." },
            if (w.noSpendDays > 0) "${w.noSpendDays} no-spend day${if (w.noSpendDays > 1) "s" else ""} this week." else null,
        )
        notify(context, "This week: ${money(w.thisWeek)} spent", lines)
    }

    private fun notify(context: Context, title: String, lines: List<String>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Weekly summary", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "How your week went, on Sunday evening" },
            )
        }
        val open = PendingIntent.getActivity(
            context, 6, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(lines.firstOrNull() ?: "Tap to open Budget Tracker")
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n").ifEmpty { "Tap to open Budget Tracker" }))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(1003, n) }
    }
}

class WeeklyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        CurrencyPref.load(context) // a cold start by the alarm must still show the person's currency
        Weekly.load(context)
        Weekly.schedule(context) // line up next Sunday first, so a failure below never ends the summaries
        if (!Weekly.enabled) return
        if (WidgetStore.read(context).signedIn) Weekly.check(context)
    }
}
