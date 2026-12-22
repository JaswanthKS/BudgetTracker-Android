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
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Optional morning heads-up (about 9:00) when a bill is due today or tomorrow, a credit card bill is coming up, or a category is close to or
 * over its monthly limit. It works from a small copy of your budget that the app keeps on this phone, so it
 * reflects what the app last knew. Each alert is sent once. Off by default; a setting of this phone.
 */
object Alerts {
    private const val PREFS = "alerts"
    private const val CHANNEL = "budget_alerts"
    private const val HOUR = 9

    /** Heads-up when a bill is due today or tomorrow. */
    var bills by mutableStateOf(false)
        private set

    /** Heads-up when a category reaches 80% or 100% of its limit. */
    var limits by mutableStateOf(false)
        private set

    val enabled: Boolean get() = bills || limits

    fun load(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = p.getBoolean("on", false) // earlier builds had one switch for both
        bills = p.getBoolean("bills_on", old)
        limits = p.getBoolean("limits_on", old)
    }

    fun setBills(context: Context, on: Boolean) {
        bills = on
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("bills_on", on).apply()
        refresh(context.applicationContext)
    }

    fun setLimits(context: Context, on: Boolean) {
        limits = on
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("limits_on", on).apply()
        refresh(context.applicationContext)
    }

    private fun refresh(c: Context) { if (enabled) schedule(c) else cancel(c) }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 3, Intent(context, AlertsReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(context: Context) {
        if (!enabled) return
        val c = context.applicationContext
        var at = LocalDate.now().atTime(HOUR, 0)
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        c.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(c))
    }

    private fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
    }

    /** The app calls this whenever the budget changes, so the morning check has fresh numbers. */
    fun saveSnapshot(context: Context, s: Settings, items: List<Expense>, today: LocalDate = LocalDate.now()) {
        val bills = JSONArray(s.recurring.map {
            JSONObject().put("n", it.name).put("a", it.amount).put("due", it.nextDue().toString())
        })
        val limits = JSONArray(limitStatuses(items, s.limits, today).map {
            JSONObject().put("c", it.category).put("s", it.spent).put("l", it.limit)
        })
        val cards = JSONArray(s.payMethods.filter { it.dueDay > 0 && !it.hidden }.map {
            JSONObject().put("id", it.id).put("n", it.label).put("day", it.dueDay)
        })
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("bills", bills.toString())
            .putString("limits", limits.toString())
            .putString("cards", cards.toString())
            // the numbers only hold for the budget month they were worked out in
            .putString("month", monthStartOf(today).toString())
            .putString("until", monthStartOf(today).plusMonths(1).toString())
            .apply()
    }

    /** Removes the copy of the budget kept for alerts. The on/off switches stay. */
    fun forget(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("bills").remove("limits").remove("cards").remove("sent").remove("month").remove("until").apply()
    }

    /** Works out what is worth saying today and posts one notification, skipping anything already sent. */
    internal fun check(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now()
        val sent = p.getStringSet("sent", emptySet())!!.toMutableSet()
        if (sent.size > 200) sent.clear()
        val lines = mutableListOf<String>()

        if (this.bills) runCatching {
            val bills = JSONArray(p.getString("bills", "[]"))
            for (i in 0 until bills.length()) {
                val o = bills.getJSONObject(i)
                val due = LocalDate.parse(o.getString("due"))
                val key = "bill|${o.getString("n")}|$due"
                val whenText = when (due) { today -> "today"; today.plusDays(1) -> "tomorrow"; else -> null }
                if (whenText != null && key !in sent) {
                    lines += "${o.getString("n")} (${money(o.getDouble("a"))}) is due $whenText"
                    sent += key
                }
            }
        }
        // credit card bills: 3 days before, the day before, and on the day
        if (this.bills) runCatching {
            val cards = JSONArray(p.getString("cards", "[]"))
            for (i in 0 until cards.length()) {
                val o = cards.getJSONObject(i)
                val text = cardDueText(o.getString("n"), o.getInt("day"), today) ?: continue
                val key = "card|${o.getString("id")}|$today"
                if (key !in sent) { lines += text; sent += key }
            }
        }
        val month = p.getString("month", null).orEmpty()
        if (this.limits && today.toString() < p.getString("until", null).orEmpty()) runCatching {
            val limits = JSONArray(p.getString("limits", "[]"))
            for (i in 0 until limits.length()) {
                val o = limits.getJSONObject(i)
                val spent = o.getDouble("s"); val lim = o.getDouble("l")
                val level = if (lim <= 0) 0 else if (spent > lim) 100 else if (spent >= lim * 0.8) 80 else 0
                val key = "lim|${o.getString("c")}|$month|$level"
                if (level > 0 && key !in sent) {
                    lines += if (level == 100) "${o.getString("c")} is over its limit: ${money(spent)} of ${money(lim)}"
                    else "${o.getString("c")} is at ${(spent / lim * 100).toInt()}% of its ${money(lim)} limit"
                    sent += key
                }
            }
        }
        p.edit().putStringSet("sent", sent).apply()
        if (lines.isNotEmpty()) notify(context, lines)
    }

    private fun notify(context: Context, lines: List<String>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Bills and limits", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Bills coming due and categories close to their limit" },
            )
        }
        val open = PendingIntent.getActivity(
            context, 4, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (lines.size == 1) lines[0] else "${lines.size} budget alerts")
            .setContentText(if (lines.size == 1) "Tap to open Budget Tracker" else lines[0])
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(1002, n) }
    }
}

class AlertsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Alerts.load(context)
        Alerts.schedule(context) // line up tomorrow's first, so a failure below never ends the alerts
        if (!Alerts.enabled) return
        if (WidgetStore.read(context).signedIn) Alerts.check(context)
    }
}
