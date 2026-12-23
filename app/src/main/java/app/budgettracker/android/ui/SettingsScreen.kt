package app.budgettracker.android.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.BuildConfig
import app.budgettracker.android.data.Auth
import app.budgettracker.android.data.CurrencyPref
import app.budgettracker.android.data.moneyShort
import kotlinx.coroutines.launch

/** 1 -> "1st", 22 -> "22nd", 13 -> "13th". */
internal fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
}

/** A dropdown that looks like a text field, so it lines up with the fields beside it. */
@Composable
internal fun DropdownField(text: String, options: List<String>, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = MaterialTheme.shapes.extraSmall,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            Text(text, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) }) }
        }
    }
}

/**
 * You: who this is, the theme, and a list of pages. The pages are in SettingsPages.kt, BillsPage.kt and PaymentMethods.kt.
 * [startPage] opens one of them straight away, by its name in the list below.
 */
@Composable
fun SettingsScreen(vm: BudgetViewModel, notify: Notify, startPage: String = "main", onStartPageUsed: () -> Unit = {}) {
    var page by rememberSaveable { mutableStateOf(startPage) }
    // the shortcut is used once; the next visit starts at the list again
    LaunchedEffect(Unit) { onStartPageUsed() }
    val back = { page = "main" }
    BackHandler(enabled = page != "main", onBack = back)

    AnimatedContent(
        targetState = page,
        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(90)) },
        label = "settings page",
    ) { pg ->
        when (pg) {
            "budget" -> BudgetPage(vm, notify, back)
            "limits" -> LimitsPage(vm, notify, back)
            "buttons" -> ButtonsPage(vm, notify, back)
            "goals" -> GoalsPage(vm, notify, back)
            "bills" -> BillsPage(vm, notify, back)
            "categories" -> CategoriesPage(vm, notify, back)
            "payments" -> PaymentMethodsPage(vm, notify, back)
            "currency" -> CurrencyPage(vm, notify, back)
            "converter" -> ConverterPage(back)
            "alerts" -> AlertsPage(notify, back)
            "data" -> DataPage(vm, notify, back)
            "help" -> HelpPage(vm, notify, back)
            "profile" -> ProfilePage(vm, notify, back)
            else -> YouPage(vm, notify) { page = it }
        }
    }
}

@Composable
private fun YouPage(vm: BudgetViewModel, notify: Notify, open: (String) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val user by vm.user.collectAsStateWithLifecycle()
    val local by vm.local.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as Activity
    val scope = rememberCoroutineScope()
    val ember = LocalEmber.current
    val shown = ProfilePrefs.name.ifBlank { user?.displayName?.substringBefore(' ').orEmpty() }
    fun count(n: Int) = if (n == 0) "None yet" else "$n"

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // ----- who this is: tap for the profile -----
            Hero(Modifier.clickable(onClickLabel = "Open your profile") { open("profile") }) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 14.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        PageTitle(shown.ifBlank { "You" })
                        Text(if (local) "On this phone only. Tap to sign in" else "Signed in with Google", fontSize = 16.sp, maxLines = 1)
                    }
                    Avatar(user?.photoUrl?.toString(), shown.firstOrNull() ?: user?.email?.firstOrNull() ?: '?', 56.dp, ember.pill, ember.pillInk)
                }
            }
            SheetColumn {
                Column(Modifier.padding(horizontal = 22.dp).padding(top = 24.dp)) {
                    // ----- the two themes (saved on this phone) -----
                    val nowDark = isDarkAppearance()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ThemeMode.entries.forEach { m ->
                            ThemeCard(m, (m == ThemeMode.BLACK) == nowDark, Modifier.weight(1f)) { Appearance.set(context, m) }
                        }
                    }

                    SettingsHeader("Your money")
                    SettingRow("Budget", value = if (settings.budget > 0) moneyShort(settings.budget) else "Not set", lead = { TintTile(Icons24.WALLET, Tint.orange) }) { open("budget") }
                    SettingRow("Category limits", value = count(settings.limits.size), lead = { TintTile(Icons24.TARGET, Tint.green) }) { open("limits") }
                    SettingRow("One-tap buttons", value = count(settings.presets.size), lead = { TintTile(Icons24.BOLT, Tint.blue) }) { open("buttons") }
                    SettingRow("Savings goals", value = count(settings.goals.size), lead = { TintTile(Icons24.STAR, Tint.purple) }) { open("goals") }
                    SettingRow("Bills and subscriptions", value = count(settings.recurring.size), lead = { TintTile(Icons24.REPEAT, Tint.gold) }) { open("bills") }

                    SettingsHeader("Set up")
                    SettingRow("Categories", lead = { SettingIcon(Icons24.TAG, size = 44.dp) }) { open("categories") }
                    SettingRow("Payment methods", value = settings.defaultPaidWith, lead = { SettingIcon(Icons24.CARD, size = 44.dp) }) { open("payments") }
                    SettingRow("Currency", value = CurrencyPref.current.code, lead = { SettingIcon(Icons24.GLOBE, size = 44.dp) }) { open("currency") }
                    SettingRow("Currency converter", lead = { SettingIcon(Icons24.SWAP, size = 44.dp) }) { open("converter") }

                    SettingsHeader("The app")
                    val on = alertsOn()
                    SettingRow("Alerts", value = if (on == 0) "Off" else "$on on", lead = { SettingIcon(Icons24.BELL, size = 44.dp) }) { open("alerts") }
                    SwitchRow("App lock", "Fingerprint or screen lock", AppLock.enabled, { SettingIcon(Icons24.LOCK, size = 44.dp) }) { turnOn ->
                        val a = context as? androidx.fragment.app.FragmentActivity
                        if (a == null || !AppLock.available(context)) notify("Set up a fingerprint or screen lock on this phone first", null)
                        // confirm it's really the owner before turning the lock on or off
                        else AppLock.prompt(a) { AppLock.set(context, turnOn) }
                    }
                    SettingRow("Data and backup", lead = { SettingIcon(Icons24.DOWNLOAD, size = 44.dp) }) { open("data") }
                    SettingRow("Help and feedback", value = "v${BuildConfig.VERSION_NAME}", lead = { SettingIcon(Icons24.HELP, size = 44.dp) }) { open("help") }

                    if (!local) {
                        Gap(22)
                        PageButton("Sign out", main = false) { scope.launch { Auth.signOut(activity) } }
                    }
                    BottomSpace()
                }
            }
        }
        StatusStrip()
    }
}

/** One of the two themes, in its own colors. */
@Composable
private fun ThemeCard(mode: ThemeMode, chosen: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val black = mode == ThemeMode.BLACK
    val shape = RoundedCornerShape(20.dp)
    val ink = if (black) Color.White else Color(0xFF1C1614)
    val ember = if (black) EmberOnBlack else Color(0xFFCF400C)
    Row(
        modifier.height(54.dp).clip(shape).background(if (black) Color.Black else Color.White)
            .border(if (chosen) 3.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, shape)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onPick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(ember))
        Text(mode.label, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
        if (chosen) PathIcon(Icons24.CHECK, ember, 20.dp, 2.6f)
    }
}
