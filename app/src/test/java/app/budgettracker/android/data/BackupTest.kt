package app.budgettracker.android.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.lang.reflect.Modifier
import java.time.LocalDate

/** Everything a person saves must survive a backup, the no-account file and the cloud's map form. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BackupTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    /** Every field set to something other than its default. */
    private val settings = Settings(
        budget = 1500.5,
        presets = listOf(Preset("Bus fare", 2.9)),
        learn = mapOf("corner shop" to "Groceries"),
        recurring = listOf(
            Recurring.create("r1", "Rent", 1000.0, Every.MONTH, LocalDate.of(2026, 1, 31), false),
            Recurring.create("r2", "Gym", 12.5, Every.TWO_WEEKS, LocalDate.of(2026, 12, 4), true),
        ),
        limits = mapOf("Transport" to 80.0),
        goals = listOf(Goal("g1", "Trip", 900.0, 125.5)),
        currency = "INR",
        customCategories = listOf(CustomCategory("Pets", CATEGORY_COLORS[3])),
        rollover = true,
        monthBudgets = mapOf("2026-12" to 1800.0),
        payMethods = listOf(PayMethod("p1", "Chase", PayKind.CREDIT, CATEGORY_COLORS[5], last4 = "4417", dueDay = 12)),
        defaultPay = "p1",
        monthStart = 25,
    )

    private val expense = Expense(
        id = "e1", date = "2026-12-20", name = "Hotel", amount = 120.45, category = "Travel", createdAt = 1_797_000_000_000,
        unaccounted = true, owedBy = "Sam", settled = true, note = "two nights", receipts = listOf(Receipt("abcdefgh1234", pdf = true)),
        paidWith = "Chase 4417", tags = listOf("goa-trip"), split = "s1",
    )
    private val income = Expense(id = "e2", date = "2026-12-15", name = "Pay", amount = 2000.0, category = Categories.OTHER, createdAt = 5, income = true)

    @After fun cleanUp() = LocalBudget.clear(ctx, everything = true)

    /** Fails when a field is added to the app but not to the samples above, so the checks below can't miss it. */
    private fun assertEveryFieldDiffers(sample: Any, plain: Any, except: Set<String> = emptySet()) {
        sample.javaClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic && it.name !in except }.forEach {
            it.isAccessible = true
            assertNotEquals("Set ${it.name} in the sample in BackupTest", it.get(plain), it.get(sample))
        }
    }

    @Test fun samplesUseEveryField() {
        assertEveryFieldDiffers(settings, Settings())
        assertEveryFieldDiffers(expense, Expense("x", "2026-01-01", "x", 1.0, "x", 0), except = setOf("income"))
    }

    @Test fun nothingIsLostInTheCloudForm() {
        assertEquals(settings, Settings.fromMap(settings.toMap()))
        assertEquals(expense, Expense.fromMap(expense.toMap()))
        assertEquals(income, Expense.fromMap(income.toMap()))
    }

    @Test fun nothingIsLostInABackup() {
        val back = decodeBackup(encodeBackup(BudgetData(listOf(expense, income), settings)))!!
        assertEquals(listOf(expense, income), back.items)
        assertEquals(settings, back.settings)
        assertTrue(back.hasSettings)
    }

    @Test fun brokenEntriesAndOtherFilesAreRefused() {
        assertNull(decodeBackup("not a backup"))
        assertNull(decodeBackup("""{"hello":1}"""))
        val some = decodeBackup("""{"items":[{"id":"a","d":"2026-02-30","n":"x","a":5},{"id":"b","d":"2026-02-28","n":"ok","a":5},{"id":"c","d":"2026-02-28","n":"x","a":-1}]}""")!!
        assertEquals(listOf("b"), some.items.map { it.id })
    }

    @Test fun noAccountFileSurvivesAndDeletedMeansDeleted() {
        LocalBudget.turnOn(ctx)
        LocalBudget.write(ctx, encodeBackup(BudgetData(listOf(expense), settings)))
        assertEquals(listOf(expense), decodeBackup(LocalBudget.read(ctx)!!)!!.items)
        LocalBudget.clear(ctx)
        // a save that was already on its way
        LocalBudget.write(ctx, "late")
        assertNull(LocalBudget.read(ctx))
    }

    @Test fun anUnreadableFileIsKeptAside() {
        LocalBudget.turnOn(ctx)
        LocalBudget.write(ctx, "damaged")
        LocalBudget.setAside(ctx)
        assertNull(LocalBudget.read(ctx))
        assertEquals("damaged", File(ctx.filesDir, "local/budget-unreadable.json").readText())
    }

    @Test fun widgetEntriesWaitUntilTheyAreSaved() {
        LocalBudget.leave(ctx, expense)
        LocalBudget.leave(ctx, income)
        assertEquals(listOf(expense, income), LocalBudget.inbox(ctx))
        LocalBudget.taken(ctx, listOf(expense))
        assertEquals(listOf(income), LocalBudget.inbox(ctx))
    }
}
