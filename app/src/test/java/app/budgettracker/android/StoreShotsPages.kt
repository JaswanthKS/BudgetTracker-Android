package app.budgettracker.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.budgettracker.android.data.LocalBudget
import app.budgettracker.android.data.Settings
import app.budgettracker.android.data.decodeBackup
import app.budgettracker.android.data.encodeBackup
import app.budgettracker.android.ui.Appearance
import app.budgettracker.android.ui.ProfilePrefs
import app.budgettracker.android.ui.ThemeMode
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Uses every page under You and checks that what was entered reaches the file on the phone.
 * It presses the app's own controls instead of using Compose's test rule: a dialog with a text field never counts as idle there, not even a plain one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class StoreShotsPages {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun go(ms: Long = 700) = repeat((ms / 20).toInt()) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS) }

    private fun roots(v: View): List<RootForTest> =
        listOfNotNull(v as? RootForTest) + if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()

    /** What is on screen, the topmost window first. */
    private fun nodes(): List<SemanticsNode> = WindowInspector.getGlobalWindowViews().reversed().flatMap { roots(it) }
        .flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }

    private fun says(n: SemanticsNode, text: String) =
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == text }

    /** Reports where the screen is stuck if one step takes far too long, then gives up. */
    @Volatile private var step = "start"
    @Volatile private var stepAt = System.currentTimeMillis()
    private fun mark(s: String) { step = s; stepAt = System.currentTimeMillis(); File("build/store-shots").mkdirs(); File("build/store-shots/steps.txt").appendText("$s\n") }
    private fun watch() {
        val main = Thread.currentThread()
        kotlin.concurrent.thread(isDaemon = true) {
            while (true) {
                Thread.sleep(2000)
                if (System.currentTimeMillis() - stepAt > 45_000) {
                    repeat(4) { File("build/store-shots/steps.txt").appendText("STUCK at $step\n" + main.stackTrace.take(70).joinToString("\n") { "  $it" } + "\n"); Thread.sleep(700) }
                    Runtime.getRuntime().halt(3)
                }
            }
        }
    }

    private fun tap(text: String) {
        mark("tap $text")
        val n = nodes().firstOrNull { says(it, text) && it.config.getOrNull(SemanticsActions.OnClick) != null }
            ?: error("Nothing to tap called $text. On screen: " + nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.joinToString(" | ") { it.text })
        n.config[SemanticsActions.OnClick].action!!.invoke()
        go()
    }

    private fun type(text: String) {
        nodes().first { it.config.getOrNull(SemanticsActions.SetText) != null }.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(text))
        go()
    }

    private fun scroll(by: Float) {
        nodes().filter { it.config.getOrNull(SemanticsActions.ScrollBy) != null }.forEach { it.config[SemanticsActions.ScrollBy].action!!.invoke(0f, by) }
        go()
    }

    private fun soon(what: String, ok: (Settings) -> Boolean) {
        repeat(80) {
            go(40); Thread.sleep(50)
            if (runCatching { ok(decodeBackup(LocalBudget.read(ctx)!!)!!.settings) }.getOrDefault(false)) { println("SHOT saved: $what"); return }
        }
        shoot("failed")
        error("Not saved: $what. File: ${LocalBudget.read(ctx)?.takeLast(900)}")
    }

    /** The library remembers the first test's application, which would send this test's saves to another folder. */
    private fun forgetEarlierApp() = androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory::class.java
        .getDeclaredField("_instance").apply { isAccessible = true }.set(null, null)

    private fun shoot(name: String) {
        mark("shoot $name")
        scenario.onActivity { a ->
            val px = a.resources.displayMetrics.density
            repeat(2) {
                WindowInspector.getGlobalWindowViews().forEach { v -> ViewCompat.dispatchApplyWindowInsets(v, WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (38 * px).toInt(), 0, 0))
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (20 * px).toInt())).build()) }
                go(200)
            }
            val decor = a.window.decorView
            val pic = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(pic)
            WindowInspector.getGlobalWindowViews().filter { it.isAttachedToWindow && it.width > 0 }.forEachIndexed { i, v ->
                // a dialog is its own smaller window: dim what is behind it and put it in the middle
                if (i > 0) canvas.drawColor(0x99000000.toInt())
                canvas.save()
                canvas.translate((decor.width - v.width) / 2f, (decor.height - v.height) / 2f)
                v.draw(canvas)
                canvas.restore()
            }
            val dir = File("build/store-shots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name")
        }
    }

    private fun walk(mode: ThemeMode) {
        val t = "p-" + mode.name.lowercase()
        com.google.firebase.FirebaseApp.initializeApp(ctx)
        forgetEarlierApp()
        LocalBudget.turnOn(ctx)
        LocalBudget.write(ctx, encodeBackup(StoreShots().sample()))
        ProfilePrefs.set(ctx, "Maya")
        Appearance.set(ctx, mode)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        repeat(100) { if (nodes().none { says(it, "Latest") }) { go(100); Thread.sleep(30) } }
        fun page(name: String, n: String, act: () -> Unit = {}) { tap(name); act(); go(5000); shoot("$t-$n"); tap("Back") }

        tap("You"); shoot("$t-02-you"); scroll(6000f); shoot("$t-03-you-end")
        page("Budget", "10-budget") {
            tap("Change the budget"); type("2500.50"); shoot("$t-10-dialog"); tap("Save")
            soon("budget") { it.budget == 2500.5 }
            tap("Month starts on"); shoot("$t-10-month"); tap("The 3rd")
            soon("month start") { it.monthStart == 3 }
            tap("Month starts on"); tap("The 1st, like the calendar")
            soon("month start back") { it.monthStart == 1 }
            tap("Carry over what’s left")
            soon("carry over") { it.rollover }
            tap("December only"); type("3000"); tap("Save")
            soon("this month only") { it.monthBudgets.values.toList() == listOf(3000.0) }
            tap("Change the budget"); type("2400"); tap("Save")
            soon("budget again") { it.budget == 2400.0 }
        }
        page("Category limits", "11-limits") {
            tap("Entertainment"); tap("Remove limit")
            soon("limit removed") { it.limits.keys == setOf("Food & drinks", "Groceries") }
            tap("Add a limit"); type("150"); shoot("$t-11-dialog"); tap("Add")
            soon("limit added") { it.limits.size == 3 }
        }
        page("One-tap buttons", "12-buttons") {
            tap("Bagel"); tap("Move up"); shoot("$t-12-dialog"); tap("Save")
            soon("button moved") { s -> s.presets.map { it.name } == listOf("Subway", "Bagel", "Iced coffee", "Laundry") }
            tap("Laundry"); tap("Remove button")
            soon("button removed") { it.presets.size == 3 }
            tap("Undo")
            soon("button back") { it.presets.size == 4 }
        }
        page("Savings goals", "13-goals") {
            tap("Lisbon trip"); type("60"); shoot("$t-13-dialog"); tap("Add")
            soon("goal") { it.goals.single().saved == 1000.0 }
        }
        page("Bills and subscriptions", "14-bills") { tap("Music"); shoot("$t-14-dialog"); tap("Cancel") }
        page("Categories", "15-categories") {
            tap("Add a category"); type("Plants"); shoot("$t-15-dialog"); tap("Add")
            soon("category") { s -> s.customCategories.map { it.name } == listOf("Plants") }
        }
        page("Payment methods", "16-payments") {
            tap("Debit card"); tap("Move up"); shoot("$t-16-dialog"); tap("Make it the default")
            soon("default payment") { it.defaultPaidWith == "Debit card" }
            tap("Rewards"); tap("Hide")
            soon("hidden payment") { s -> s.payMethods.any { it.hidden } }
        }
        page("Currency", "17-currency") {
            tap("Euro"); soon("currency") { it.currency == "EUR" }
            tap("US dollar"); soon("currency back") { it.currency == "USD" }
        }
        page("Currency converter", "18-converter")
        page("Alerts", "19-alerts")
        page("Data and backup", "20-data")
        page("Help and feedback", "21-help")
        tap("Maya"); shoot("$t-22-profile")
        scenario.close()
    }

    private fun fill(field: String, text: String) {
        mark("fill $field")
        nodes().first { it.config.getOrNull(SemanticsActions.SetText) != null &&
            (says(it, field) || it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text.startsWith(field) }) }
            .config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(text))
        go()
    }

    private fun entry(what: String, ok: (List<app.budgettracker.android.data.Expense>) -> Boolean) {
        repeat(80) {
            go(40); Thread.sleep(50)
            if (runCatching { ok(decodeBackup(LocalBudget.read(ctx)!!)!!.items) }.getOrDefault(false)) { println("SHOT saved: $what"); return }
        }
        shoot("failed"); error("Not saved: $what")
    }

    /** Opens an entry from Home, changes everything about it, and undoes a delete. */
    private fun edit(mode: ThemeMode) {
        val t = "e-" + mode.name.lowercase()
        mark("launch"); watch()
        // an open menu looks at its position on every frame; without a frame length that never ends
        org.robolectric.shadows.ShadowChoreographer.setPaused(true)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16))
        com.google.firebase.FirebaseApp.initializeApp(ctx)
        forgetEarlierApp()
        LocalBudget.turnOn(ctx)
        val before = StoreShots().sample()
        LocalBudget.write(ctx, encodeBackup(before))
        Appearance.set(ctx, mode)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        repeat(100) { if (nodes().none { says(it, "Latest") }) { go(100); Thread.sleep(30) } }
        val old = before.items.last { it.name == "Pharmacy" && it.date <= java.time.LocalDate.now().toString() }
        tap("Pharmacy"); shoot("$t-1-open")
        fill("Amount", "0"); shoot("$t-2-zero"); fill("Amount", "20.75"); fill("Item", "Pharmacy run")
        tap("Yesterday")
        tap("Category"); shoot("$t-3-category"); tap("Personal care")
        tap("Paid with"); shoot("$t-4-paid"); tap("Cash")
        tap("Note"); fill("Note", "vitamins"); tap("Tags"); fill("Tags", "health"); tap("Count in budget"); fill("Who will", "Sam")
        shoot("$t-5-changed"); tap("Save")
        entry("every change") { l -> l.single { it.id == old.id }.let { e ->
            e.name == "Pharmacy run" && e.amount == 20.75 && e.date == java.time.LocalDate.now().minusDays(1).toString() && e.category == "Personal care" &&
                e.paidWith == "Cash" && e.note == "vitamins" && e.tags == listOf("health") && e.unaccounted && e.owedBy == "Sam" } }
        entry("nothing else touched") { l -> l.size == before.items.size && l.filter { it.id != old.id }.toSet() == before.items.filter { it.id != old.id }.toSet() }
        tap("Groceries"); tap("Delete")
        entry("deleted") { it.size == before.items.size - 1 }
        tap("Undo")
        entry("undone") { it.size == before.items.size }
        tap("Groceries"); tap("Split this purchase"); shoot("$t-6-split"); tap("Cancel"); shoot("$t-7-back")
        scenario.close()
    }
    @Test fun editLight() = edit(ThemeMode.LIGHT)
    @Test fun editBlack() = edit(ThemeMode.BLACK)

    @Test fun light() = walk(ThemeMode.LIGHT)
    @Test fun black() = walk(ThemeMode.BLACK)
}
