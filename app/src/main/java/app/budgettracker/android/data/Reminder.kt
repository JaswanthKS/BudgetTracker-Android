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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Optional daily nudge to log spending. It is a setting of this phone (time and on/off are kept on the device),
 * and it stays quiet on days when something has already been logged.
 */
object Reminder {
    private const val PREFS = "reminder"
    private const val CHANNEL = "daily_reminder"

    var enabled by mutableStateOf(false)
        private set
    var hour by mutableStateOf(20)
        private set
    var minute by mutableStateOf(0)
        private set

    fun load(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean("on", false)
        hour = p.getInt("hour", 20).coerceIn(0, 23)
        minute = p.getInt("minute", 0).coerceIn(0, 59)
    }

    fun set(context: Context, enabled: Boolean = this.enabled, hour: Int = this.hour, minute: Int = this.minute) {
        val c = context.applicationContext
        this.enabled = enabled; this.hour = hour; this.minute = minute
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("on", enabled).putInt("hour", hour).putInt("minute", minute).apply()
        if (enabled) schedule(c) else cancel(c)
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 1, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Arms the next reminder (today if the time is still ahead, otherwise tomorrow). */
    fun schedule(context: Context) {
        if (!enabled) return
        val c = context.applicationContext
        var at = LocalDate.now().atTime(hour, minute)
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // inexact on purpose: no special permission, and a few minutes either way doesn't matter here
        c.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(c))
    }

    private fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
    }

    internal fun notifyNow(context: Context) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "A nudge to log your spending" },
            )
        }
        val open = PendingIntent.getActivity(
            context, 2, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Log today's spending")
            .setContentText("It takes a few seconds. Type what you spent.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(1001, n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminder.load(context)
        Reminder.schedule(context) // line up tomorrow's first, so a failure below never ends the daily reminder
        if (!Reminder.enabled) return
        val today = WidgetStore.read(context)
        if (today.signedIn && today.todayTotal <= 0.0) Reminder.notifyNow(context)
    }
}

/** Re-arms the reminder after the phone restarts or the app is updated. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminder.load(context)
        Reminder.schedule(context)
        Alerts.load(context)
        Alerts.schedule(context)
        Weekly.load(context)
        Weekly.schedule(context)
    }
}
