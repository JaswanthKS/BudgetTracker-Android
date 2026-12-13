package app.budgettracker.android

import app.budgettracker.android.data.Diagnostics
import app.budgettracker.android.ui.LockScreen
import app.budgettracker.android.ui.AppLock
import app.budgettracker.android.data.Alerts
import app.budgettracker.android.data.Reminder
import app.budgettracker.android.data.Weekly
import android.os.SystemClock
import app.budgettracker.android.data.CurrencyPref
import android.graphics.Color
import android.content.Intent
import android.os.Bundle
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.budgettracker.android.ui.QuickAdd
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import app.budgettracker.android.ui.Appearance
import app.budgettracker.android.ui.BudgetApp
import app.budgettracker.android.ui.BudgetTheme
import app.budgettracker.android.ui.isDarkAppearance

class MainActivity : FragmentActivity() {
    private var stoppedAt = 0L

    override fun onStop() { super.onStop(); stoppedAt = SystemClock.elapsedRealtime() }

    override fun onStart() {
        super.onStart()
        // lock again after a short time in the background (a quick app switch doesn't count);
        // up to 10 minutes away in the camera or a picker the app itself opened is fine too
        val allowed = if (AppLock.outForPicker) 10 * 60_000L else 30_000L
        AppLock.outForPicker = false
        if (AppLock.enabled && stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > allowed) AppLock.locked = true
        if (AppLock.locked) AppLock.prompt(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Appearance.load(this)
        Diagnostics.init(this)
        CurrencyPref.load(this)
        AppLock.load(this)
        Reminder.load(this)
        Reminder.schedule(this)
        Alerts.load(this)
        Alerts.schedule(this)
        Weekly.load(this)
        Weekly.schedule(this)
        // long-press the app icon for "Add expense"; it opens straight to the add sheet
        runCatching {
            val add = ShortcutInfoCompat.Builder(this, "add_expense")
                .setShortLabel("Add expense")
                .setLongLabel("Add an expense")
                .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
                .setIntent(Intent(this, MainActivity::class.java).setAction(QuickAdd.ACTION))
                .build()
            ShortcutManagerCompat.setDynamicShortcuts(this, listOf(add))
        }
        if (savedInstanceState == null && intent?.action == QuickAdd.ACTION) QuickAdd.pending = true
        enableEdgeToEdge()
        setContent {
            val dark = isDarkAppearance()
            // status/navigation bar icons follow the app's own light/dark choice, not just the phone's
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            BudgetTheme { if (AppLock.locked) LockScreen() else BudgetApp() }
        }
    }
}
