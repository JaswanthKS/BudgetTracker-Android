package app.budgettracker.android.widget

import app.budgettracker.android.data.CurrencyPref
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.budgettracker.android.MainActivity
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.LocalBudget
import app.budgettracker.android.data.Repo
import app.budgettracker.android.data.money
import app.budgettracker.android.ui.Appearance
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.time.LocalDate

private val Ink = Color(0xFF111111)
private val White = ColorProvider(Color.White)
private val Faded = ColorProvider(Color(0xCCFFFFFF))

private val KeyName = ActionParameters.Key<String>("name")
private val KeyAmount = ActionParameters.Key<Double>("amount")
private val KeyCategory = ActionParameters.Key<String>("category")

/** Home-screen widget: today's total plus up to four one-tap buttons. */
class BudgetWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        CurrencyPref.load(context)
        val snap = WidgetStore.read(context)
        val accent = Appearance.storedDarkShade(context)
        provideContent { Content(snap, accent) }
    }

    @Composable
    private fun Content(s: WidgetStore.Snapshot, accent: Color) {
        Column(
            GlanceModifier.fillMaxSize().background(Color.Black).cornerRadius(18.dp).padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            Text("Spent today", style = TextStyle(color = Faded, fontSize = 12.sp))
            Text(money(s.todayTotal), style = TextStyle(color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.height(8.dp))
            when {
                !s.signedIn -> Text("Open Budget Tracker to get started", style = TextStyle(color = Faded, fontSize = 13.sp))
                s.buttons.isEmpty() -> Text("Add one-tap buttons in the app's Settings", style = TextStyle(color = Faded, fontSize = 13.sp))
                else -> s.buttons.take(4).chunked(2).forEach { row ->
                    Row(GlanceModifier.fillMaxWidth()) {
                        row.forEach { b ->
                            Box(GlanceModifier.defaultWeight().padding(2.dp)) {
                                Box(
                                    GlanceModifier.fillMaxWidth().background(accent).cornerRadius(10.dp)
                                        .padding(vertical = 8.dp, horizontal = 4.dp)
                                        .clickable(actionRunCallback<AddFromWidget>(actionParametersOf(
                                            KeyName to b.name, KeyAmount to b.amount, KeyCategory to b.category,
                                        ))),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "${b.name} ${money(b.amount)}", maxLines = 1,
                                        style = TextStyle(color = ColorProvider(if (accent.luminance() > 0.42f) Ink else Color.White), fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Runs when a widget button is tapped: saves the expense to the signed-in account, or on this phone without one. */
class AddFromWidget : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val name = parameters[KeyName] ?: return
        val amount = parameters[KeyAmount] ?: return
        val uid = Firebase.auth.currentUser?.uid
        if (uid == null && !LocalBudget.isOn(context)) return
        val e = Expense(date = LocalDate.now().toString(), name = name, amount = amount,
            category = parameters[KeyCategory] ?: "Other", paidWith = WidgetStore.read(context).paidWith)
        WidgetStore.addToToday(context, amount)
        BudgetWidget().update(context, glanceId)
        if (uid != null) Repo(uid).addAndWait(listOf(e)) else LocalBudget.leave(context, e)
    }
}

class BudgetWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BudgetWidget()
}
