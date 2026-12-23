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
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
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

    private fun tap(text: String) {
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
        val now = runCatching { decodeBackup(LocalBudget.read(ctx)!!)!!.settings }
        scenario.onActivity { a ->
            val vm = androidx.lifecycle.ViewModelProvider(a)[BudgetViewModel::class.java]
            println("SHOT vm budget=${vm.settings.value.budget} error=${vm.syncError.value} local=${vm.local.value} loaded=${vm.loaded.value} export=${decodeBackup(vm.exportBackup())?.settings?.budget}")
            println("SHOT files " + a.filesDir + " vs " + ctx.filesDir + " " + File(a.filesDir, "local").listFiles()?.joinToString { it.name + ":" + it.length() + ":" + it.lastModified() })
            val f = BudgetViewModel::class.java.getDeclaredField("localSaves").apply { isAccessible = true }.get(vm)
            println("SHOT channel $f")
            println("SHOT main ${kotlinx.coroutines.Dispatchers.Main} immediate=${kotlinx.coroutines.Dispatchers.Main.immediate}")
            val steps = java.util.Collections.synchronizedList(mutableListOf<String>())
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate).launch {
                steps += "start"
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { steps += "io" }
                steps += "back"
            }
            repeat(20) { go(40); Thread.sleep(20) }
            println("SHOT steps $steps")
            val scope = androidx.lifecycle.ViewModel::class.java.methods.map { it.name }.take(3)
            println("SHOT jobs " + vm.viewModelScope.coroutineContext[kotlinx.coroutines.Job]!!.children.joinToString { it.toString() } + " ctx=" + vm.viewModelScope.coroutineContext + scope)
            Thread.getAllStackTraces().filter { "Default" in it.key.name }.forEach { (t, st) -> println("SHOT thread ${t.name} ${t.state} " + st.take(6).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName }) }
            fun field(n: String) = BudgetViewModel::class.java.getDeclaredField(n).apply { isAccessible = true }.get(vm)
            fun onDisk() = decodeBackup(LocalBudget.read(a)!!)?.settings?.budget
            println("SHOT repo ${field("repo")} uid=${field("uid")} disk=${onDisk()}")
            vm.setBudget(2600.0)
            println("SHOT at once ${onDisk()}")
            repeat(10) { Thread.sleep(50) }; println("SHOT after sleep ${onDisk()}")
            go(400); println("SHOT after looper ${onDisk()}")
            repeat(10) { go(40); Thread.sleep(50) }; println("SHOT after both ${onDisk()} error=${vm.syncError.value}")
            org.robolectric.shadows.ShadowLog.getLogs().filter { "tomic" in it.tag }.takeLast(4).forEach { println("SHOT log ${it.tag} ${it.msg} ${it.throwable}") }
            println("SHOT direct " + runCatching { LocalBudget.write(a, vm.exportBackup()); decodeBackup(LocalBudget.read(a)!!)?.settings?.budget })
        }
        error("Not saved: $what. File: ${now.exceptionOrNull() ?: now.getOrNull()?.budget}, on=${LocalBudget.isOn(ctx)}")
    }

    private fun shoot(name: String) {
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

    @Test fun light() = walk(ThemeMode.LIGHT)
    @Test fun black() = walk(ThemeMode.BLACK)
}
