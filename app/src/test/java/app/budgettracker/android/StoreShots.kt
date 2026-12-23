package app.budgettracker.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.budgettracker.android.data.BudgetData
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.Goal
import app.budgettracker.android.data.LocalBudget
import app.budgettracker.android.data.Preset
import app.budgettracker.android.data.Settings
import app.budgettracker.android.data.decodeBackup
import app.budgettracker.android.data.encodeBackup
import app.budgettracker.android.ui.Appearance
import app.budgettracker.android.ui.ProfilePrefs
import app.budgettracker.android.ui.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** Opens the real app with an invented New Yorker's budget and saves a picture of each screen. Nothing here is anyone's data. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class StoreShots {
    @get:Rule val rule = createEmptyComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now()

    private fun spend(ym: YearMonth, day: Int, name: String, amount: Double, cat: String, paid: String = "Credit card") =
        Expense(date = ym.atDay(day).toString(), name = name, amount = amount, category = cat, paidWith = paid, createdAt = ym.atDay(day).toEpochDay() * 1000 + (seq++))
    private var seq = 0L

    private fun month(ym: YearMonth, k: Double): List<Expense> {
        val food = "Food & drinks"; val go = "Transport"; val fun_ = "Entertainment"
        fun r(x: Double) = Math.round(x * k * 100) / 100.0
        return listOf(
            spend(ym, 1, "Rent share", 1180.0, "Bills & rent", "Debit card"),
            spend(ym, 1, "Subway", 3.0, go), spend(ym, 1, "Subway", 3.0, go),
            spend(ym, 2, "Groceries", r(64.18), "Groceries"),
            spend(ym, 3, "Phone bill", 45.0, "Bills & rent", "Debit card"), spend(ym, 3, "Iced coffee", 5.25, food),
            spend(ym, 4, "Subway", 3.0, go), spend(ym, 4, "Subway", 3.0, go), spend(ym, 4, "Ramen night", r(27.4), food),
            spend(ym, 4, "Drinks", r(18.0), food), spend(ym, 5, "Museum ticket", 25.0, fun_), spend(ym, 5, "Bagel", 4.5, food, "Cash"),
            spend(ym, 7, "Laundry", 4.0, "Laundry", "Cash"), spend(ym, 7, "Laundry", 4.0, "Laundry", "Cash"),
            spend(ym, 8, "Iced coffee", 5.25, food), spend(ym, 8, "Subway", 3.0, go),
            spend(ym, 9, "Groceries", r(58.72), "Groceries"),
            spend(ym, 10, "Yoga class", 24.0, "Health & fitness"), spend(ym, 10, "Halal cart", 11.0, food, "Cash"),
            spend(ym, 11, "Pizza with friends", r(24.35), food), spend(ym, 11, "Taxi home", r(19.8), go),
            spend(ym, 12, "Winter boots", r(89.0), "Shopping"), spend(ym, 12, "Brunch", r(36.8), food),
            spend(ym, 14, "Subway", 3.0, go), spend(ym, 14, "Subway", 3.0, go), spend(ym, 14, "Haircut", 45.0, "Personal care"),
            spend(ym, 15, "Iced coffee", 5.25, food),
            spend(ym, 16, "Groceries", r(71.05), "Groceries"),
            spend(ym, 18, "Comedy show", 28.0, fun_), spend(ym, 18, "Tacos", r(16.75), food),
            spend(ym, 19, "Ferry", 4.5, go), spend(ym, 19, "Bookstore", r(21.99), "Education"), spend(ym, 19, "Dumplings", 13.5, food, "Cash"),
            spend(ym, 20, "Holiday gifts", r(54.0), "Gifts & giving"),
            spend(ym, 21, "Laundry", 4.0, "Laundry", "Cash"), spend(ym, 21, "Laundry", 4.0, "Laundry", "Cash"), spend(ym, 21, "Subway", 3.0, go), spend(ym, 21, "Iced coffee", 5.25, food),
            spend(ym, 22, "Groceries", r(48.36), "Groceries"), spend(ym, 22, "Bagel", 4.5, food, "Cash"),
            spend(ym, 23, "Subway", 3.0, go), spend(ym, 23, "Subway", 3.0, go), spend(ym, 23, "Iced coffee", 5.25, food), spend(ym, 23, "Pharmacy", r(12.4), "Health & fitness"),
            spend(ym, 26, "Sushi", r(34.0), food), spend(ym, 27, "Groceries", r(52.9), "Groceries"), spend(ym, 28, "Movie", 17.5, fun_),
        )
    }

    private fun sample(): BudgetData {
        val now = YearMonth.from(today)
        val items = listOf(3L to 1.12, 2L to 0.93, 1L to 1.2, 0L to 1.0).flatMap { (back, k) -> month(now.minusMonths(back), k) } +
            listOf(1, 15).map { d -> Expense(date = now.atDay(d).toString(), name = "Paycheck", amount = 2150.0, category = "Other", income = true) } +
            Expense(date = now.atDay(17).toString(), name = "Concert tickets", amount = 68.0, category = "Entertainment", unaccounted = true, owedBy = "Sam", paidWith = "Credit card")
        return BudgetData(
            items.filter { it.date <= today.toString() },
            Settings(
                budget = 2400.0, currency = "USD",
                presets = listOf(Preset("Subway", 3.0), Preset("Iced coffee", 5.25), Preset("Bagel", 4.5), Preset("Laundry", 4.0)),
                limits = mapOf("Food & drinks" to 250.0, "Groceries" to 300.0, "Entertainment" to 120.0),
                goals = listOf(Goal("g", "Lisbon trip", 1500.0, 940.0)),
                recurring = listOf(
                    app.budgettracker.android.data.Recurring.create("r1", "Rent share", 1180.0, app.budgettracker.android.data.Every.MONTH, now.plusMonths(1).atDay(1), false),
                    app.budgettracker.android.data.Recurring.create("r2", "Phone bill", 45.0, app.budgettracker.android.data.Every.MONTH, now.plusMonths(1).atDay(3), false),
                    app.budgettracker.android.data.Recurring.create("r3", "Music", 10.99, app.budgettracker.android.data.Every.MONTH, now.plusMonths(1).atDay(9), true),
                ),
            ),
        )
    }

    private fun shoot(scenario: ActivityScenario<MainActivity>, name: String) {
        bars(scenario); bars(scenario)
        scenario.onActivity { a ->
            val decor = a.window.decorView
            val pic = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(pic)
            val views: List<View> = WindowInspector.getGlobalWindowViews().filter { it.isAttachedToWindow && it.width > 0 }
            println("SHOT $name windows=" + views.joinToString { "${it.width}x${it.height}" } + " light=" +
                androidx.core.view.WindowCompat.getInsetsController(a.window, decor).isAppearanceLightStatusBars)
            views.forEach { v -> v.draw(canvas) }
            val dir = File("build/store-shots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun bars(scenario: ActivityScenario<MainActivity>) {
        scenario.onActivity { a ->
            val px = a.resources.displayMetrics.density
            WindowInspector.getGlobalWindowViews().forEach { v -> ViewCompat.dispatchApplyWindowInsets(v, WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (38 * px).toInt(), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (20 * px).toInt())).build()) }
        }
        rule.waitForIdle()
    }

    private fun tour(mode: ThemeMode) {
        val t = mode.name.lowercase()
        com.google.firebase.FirebaseApp.initializeApp(ctx)
        LocalBudget.turnOn(ctx)
        LocalBudget.write(ctx, encodeBackup(sample()))
        ProfilePrefs.set(ctx, "Maya")
        Appearance.set(ctx, mode)
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            rule.waitUntil(20_000) { rule.onAllNodesWithText("Latest").fetchSemanticsNodes().isNotEmpty() }
            shoot(s, "$t-1-home")
            rule.onNodeWithText("Entries").performClick()
            shoot(s, "$t-2-entries")
            rule.onNodeWithText("Calendar").performClick()
            shoot(s, "$t-3-calendar")
            rule.onNodeWithText("Insights").performClick()
            shoot(s, "$t-4-insights")
            rule.onAllNodesWithText("Over time").onFirst().performScrollTo()
            shoot(s, "$t-5-limits")
            rule.onAllNodesWithText("Rewind").onLast().performScrollTo()
            shoot(s, "$t-6-money")
            rule.onNodeWithText("You").performClick()
            shoot(s, "$t-7-you")
            rule.onNodeWithText("Home").performClick()
            rule.onNodeWithContentDescription("Add spending").performClick()
            rule.waitForIdle()
            rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("bagel 4.50, subway 3, groceries 46")
            shoot(s, "$t-8-add")
        }
    }

    /** Every page under You, plus the end of Home. Not store pictures: for judging the design. */
    @Test fun pages() {
        val t = "x"
        com.google.firebase.FirebaseApp.initializeApp(ctx)
        LocalBudget.turnOn(ctx)
        LocalBudget.write(ctx, encodeBackup(sample()))
        ProfilePrefs.set(ctx, "Maya")
        Appearance.set(ctx, ThemeMode.LIGHT)
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            rule.waitUntil(20_000) { rule.onAllNodesWithText("Latest").fetchSemanticsNodes().isNotEmpty() }
            bars(s)
            rule.onNodeWithText("Unaccounted").performScrollTo()
            shoot(s, "$t-00-home")
            rule.onNodeWithText("Unaccounted").performClick()
            shoot(s, "$t-01-unaccounted")
            rule.onNodeWithText("You").tap()
            shoot(s, "$t-02-you")
            rule.onNodeWithText("Help and feedback").performScrollTo()
            shoot(s, "$t-03-you-end")
            fun page(name: String, n: String, act: () -> Unit = {}) {
                rule.onNodeWithText(name).performScrollTo().tap()
                go()
                act()
                shoot(s, "$t-$n")
                rule.onNodeWithContentDescription("Back").performScrollTo().tap()
                go()
            }
            page("Budget", "10-budget") {
                // the pencil, a new amount, Save
                form(rule.onNodeWithContentDescription("Change the budget")) {
                    type("2500.50")
                    shoot(s, "$t-10-dialog")
                    rule.onNodeWithText("Save").tap()
                }
                go()
                soon { saved().budget == 2500.5 }
                rule.onNodeWithText("Month starts on").tap()
                shoot(s, "$t-10-month")
                rule.onNodeWithText("Close").tap()
            }
            page("Category limits", "11-limits") {
                form(rule.onNodeWithText("Groceries")) {
                    rule.onNodeWithText("Remove limit").tap()
                }
                go()
                soon { saved().limits.keys == setOf("Food & drinks", "Entertainment") }
                form(rule.onNodeWithText("Add a limit")) {
                    type("150")
                    shoot(s, "$t-11-dialog")
                    rule.onNodeWithText("Add").tap()
                }
                go()
                soon { saved().limits.size == 3 }
            }
            page("One-tap buttons", "12-buttons") {
                form(rule.onNodeWithText("Bagel")) {
                    rule.onNodeWithText("Move up").tap()
                    shoot(s, "$t-12-dialog")
                    rule.onNodeWithText("Save").tap()
                }
                go()
                soon { saved().presets.map { it.name } == listOf("Subway", "Bagel", "Iced coffee", "Laundry") }
                form(rule.onNodeWithText("Laundry")) {
                    rule.onNodeWithText("Remove button").tap()
                }
                go()
                soon { saved().presets.size == 3 }
            }
            page("Savings goals", "13-goals") {
                form(rule.onNodeWithText("Lisbon trip")) {
                    type("60")
                    rule.onNodeWithText("Add").tap()
                }
                go()
                soon { saved().goals.single().saved == 1000.0 }
            }
            page("Bills and subscriptions", "14-bills")
            page("Categories", "15-categories") {
                form(rule.onNodeWithText("Add a category")) {
                    type("Plants")
                    shoot(s, "$t-15-dialog")
                    rule.onNodeWithText("Add").tap()
                }
                go()
                soon { saved().customCategories.map { it.name } == listOf("Plants") }
            }
            page("Payment methods", "16-payments") {
                rule.onNodeWithText("Debit card").tap()
                rule.onNodeWithText("Move up").tap()
                shoot(s, "$t-16-dialog")
                rule.onNodeWithText("Make it the default").tap()
                go()
                soon { saved().defaultPaidWith == "Debit card" }
            }
            page("Currency", "17-currency")
            page("Currency converter", "18-converter")
            page("Alerts", "19-alerts")
            page("Data and backup", "20-data")
            page("Help and feedback", "21-help")
            rule.onNodeWithText("Maya").performScrollTo().tap()
            shoot(s, "$t-22-profile")
        }
    }

    private fun go() { if (rule.mainClock.autoAdvance) rule.waitForIdle() else repeat(4) {
        rule.mainClock.advanceTimeBy(200)
        org.robolectric.shadows.ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS)
    } }

    /** Fills the first field of the open form. */
    private fun type(text: String) {
        rule.onAllNodes(hasSetTextAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString(text)) }
        go()
    }

    /** A dialog with a text field never settles in this simulator, not even a plain one, so time is moved by hand while it is open. */
    private fun form(open: androidx.compose.ui.test.SemanticsNodeInteraction, use: () -> Unit) {
        rule.mainClock.autoAdvance = false
        open.tap()
        use()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.tap() { performClick(); go() }

    /** Saving happens in the background, so give it a moment. */
    private fun soon(ok: () -> Boolean) = rule.waitUntil(8_000) { ok() }.also { go() }

    /** What is on the phone right now, not only on screen. */
    private fun saved(): Settings = decodeBackup(LocalBudget.read(ctx)!!)!!.settings
}
