package app.budgettracker.android.ui

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.budgettracker.android.BudgetViewModel
import kotlinx.coroutines.launch

/** Set when the app is opened from the "Add expense" shortcut; the home screen then opens the add sheet. */
object QuickAdd {
    const val ACTION = "app.budgettracker.android.ACTION_ADD"
    var pending by mutableStateOf(false)
}

/** Show a message, optionally with an Undo action. */
typealias Notify = (message: String, undo: (() -> Unit)?) -> Unit

private enum class Tab(val label: String, val icon: String) {
    HOME("Home", Icons24.HOME), ENTRIES("Entries", Icons24.LIST), INSIGHTS("Insights", Icons24.BARS), SETTINGS("You", Icons24.PERSON)
}

@Composable
fun BudgetApp(vm: BudgetViewModel = viewModel()) {
    val user by vm.user.collectAsStateWithLifecycle()
    val context = LocalContext.current
    remember { ProfilePrefs.load(context) }
    val local by vm.local.collectAsStateWithLifecycle()
    if (user == null && !local) SignInScreen(onUseWithoutAccount = vm::startLocal) else MainScaffold(vm)
}

@Composable
private fun MainScaffold(vm: BudgetViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    // the day to start the add sheet on, when it was opened from the calendar
    var addDate by rememberSaveable { mutableStateOf<String?>(null) }
    // which Settings page to open when Settings is entered from Home ("main" = the usual list)
    var settingsStart by rememberSaveable { mutableStateOf("main") }
    // how Entries should open when it is entered from Home: "search", "calendar", "unaccounted", "unaccounted-all" or "" (the usual list)
    var entriesStart by rememberSaveable { mutableStateOf("") }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val today = rememberToday()
    // add any recurring bills that came due (on open, and again when the date rolls over)
    LaunchedEffect(loaded, today) { if (loaded) vm.applyRecurring(today) }
    LaunchedEffect(QuickAdd.pending, loaded) { if (QuickAdd.pending && loaded) { showAdd = true; QuickAdd.pending = false } }
    val notify: Notify = { msg, undo ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(msg, actionLabel = if (undo != null) "Undo" else null, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }
    // white status bar icons over the orange top, dark ones over a white page
    val dark = isDarkAppearance()
    val overHero = HeroBar.shown > 0
    val window = (LocalContext.current as Activity).window
    val view = LocalView.current
    DisposableEffect(dark, overHero) {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = !dark && !overHero
        onDispose { bars.isAppearanceLightStatusBars = !dark }
    }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            bottomBar = { BottomBar(tab, { tab = it }, onAdd = { if (loaded) showAdd = true }) },
        ) { pad ->
            // the top is left to each page, so a hero can reach behind the status bar
            val below = PaddingValues(bottom = pad.calculateBottomPadding())
            Box(Modifier.padding(below).consumeWindowInsets(below).fillMaxSize()) {
                if (!loaded) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(100)) },
                    label = "tab",
                ) { t ->
                    when (t) {
                        Tab.HOME -> HomeScreen(
                            vm, notify,
                            onSeeAll = { tab = Tab.ENTRIES },
                            onSearch = { entriesStart = "search"; tab = Tab.ENTRIES },
                            onCalendar = { entriesStart = "calendar"; tab = Tab.ENTRIES },
                            onEditButtons = { settingsStart = "buttons"; tab = Tab.SETTINGS },
                            onSetBudget = { settingsStart = "budget"; tab = Tab.SETTINGS },
                            onUnaccounted = { allTime -> entriesStart = if (allTime) "unaccounted-all" else "unaccounted"; tab = Tab.ENTRIES },
                        )
                        Tab.ENTRIES -> EntriesScreen(
                            vm, notify, start = entriesStart, onStartUsed = { entriesStart = "" },
                            onAddOn = { addDate = it.toString(); showAdd = true },
                        )
                        Tab.INSIGHTS -> InsightsScreen(
                            vm, notify,
                            onOpenBills = { settingsStart = "bills"; tab = Tab.SETTINGS },
                            onOpenBudget = { settingsStart = "budget"; tab = Tab.SETTINGS },
                        )
                        Tab.SETTINGS -> SettingsScreen(vm, notify, startPage = settingsStart, onStartPageUsed = { settingsStart = "main" })
                    }
                }
            }
        }

        // Messages: just above the keyboard when it is open, otherwise above the bar.
        // The keyboard height is measured and applied directly so nothing can end up underneath it.
        val density = LocalDensity.current
        val imeHeight = with(density) { WindowInsets.ime.getBottom(density).toDp() }
        val navHeight = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
        val keyboardUp = imeHeight > 0.dp
        val lift = navHeight + BarHeight + 10.dp
        val tint = MaterialTheme.colorScheme.primary
        SnackbarHost(
            snackbar,
            // keyboard open: at the top, where it can never end up underneath the keyboard
            if (keyboardUp) Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 16.dp).padding(top = 8.dp)
            else Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp).padding(bottom = lift),
        ) { data ->
            // follows the theme: a card-colored bubble with a hint of the accent, accent-colored Undo
            Snackbar(
                data,
                shape = RoundedCornerShape(18.dp),
                containerColor = lerp(sheetColor(), tint, 0.18f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                actionColor = tint,
                dismissActionContentColor = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    if (showAdd) AddSheet(vm, notify, addDate) { showAdd = false; addDate = null }
}

private val BarHeight = 76.dp

/** The tabs, with the + button in the middle. */
@Composable
private fun BottomBar(tab: Tab, onTab: (Tab) -> Unit, onAdd: () -> Unit) {
    val e = LocalEmber.current
    Column(Modifier.background(MaterialTheme.colorScheme.background)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.navigationBarsPadding().fillMaxWidth().height(BarHeight).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEachIndexed { i, t ->
                if (i == 2) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(58.dp).clip(RoundedCornerShape(21.dp)).background(e.add).clickable(role = Role.Button, onClick = onAdd)
                            .semantics { contentDescription = "Add spending" },
                        contentAlignment = Alignment.Center,
                    ) { PathIcon(Icons24.PLUS, e.addInk, 26.dp, 2.4f) }
                }
                val on = t == tab
                val ink = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(18.dp))
                        .selectable(selected = on, role = Role.Tab, onClick = { onTab(t) }),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    PathIcon(t.icon, ink, 23.dp, 2f)
                    Text(t.label, Modifier.padding(top = 3.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
                }
            }
        }
    }
}
