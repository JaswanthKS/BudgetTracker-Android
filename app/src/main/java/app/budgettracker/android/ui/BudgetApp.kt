package app.budgettracker.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.budgettracker.android.BudgetViewModel
import kotlinx.coroutines.launch

/** Whether the floating bar is open, driven by the scroll direction of whatever page is showing. */
private class NavState {
    var expanded by mutableStateOf(true)
    private var acc = 0f
    fun onScroll(dy: Float) {
        if (dy == 0f) return
        if ((acc > 0 && dy < 0) || (acc < 0 && dy > 0)) acc = 0f
        acc += dy
        if (acc < -90f && expanded) { expanded = false; acc = 0f }
        else if (acc > 50f && !expanded) { expanded = true; acc = 0f }
    }
}

/** Show a message, optionally with an Undo action. */
/** Set when the app is opened from the "Add expense" shortcut; the home screen then opens the add sheet. */
object QuickAdd {
    const val ACTION = "app.budgettracker.android.ACTION_ADD"
    var pending by mutableStateOf(false)
}

typealias Notify = (message: String, undo: (() -> Unit)?) -> Unit

private enum class Tab(val label: String, val icon: String) {
    HOME("Home", Icons24.HOME), ENTRIES("Entries", Icons24.LIST), INSIGHTS("Insights", Icons24.BARS), SETTINGS("Settings", Icons24.SLIDERS)
}

@Composable
fun BudgetApp(vm: BudgetViewModel = viewModel()) {
    val user by vm.user.collectAsStateWithLifecycle()
    val context = LocalContext.current
    remember { ProfilePrefs.load(context) }
    if (user == null) SignInScreen() else MainScaffold(vm)
}

@Composable
private fun MainScaffold(vm: BudgetViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    // which Settings page to open when Settings is entered from Home ("main" = the usual list)
    var settingsStart by rememberSaveable { mutableStateOf("main") }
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
    val sky = Appearance.sky
    // the bar folds into a single button while you scroll down, and opens again as you scroll up
    val nav = remember { NavState() }
    val scrollWatcher = remember {
        object : NestedScrollConnection {
            // only react to scrolling that really moved the page, so a swipe on a short page does nothing
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                nav.onScroll(consumed.y)
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(tab) { nav.expanded = true }
    Box(Modifier.fillMaxSize()) {
        if (sky != null) SkyBackdrop(sky, Modifier.fillMaxSize())
        Scaffold(
            containerColor = if (sky != null) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize().nestedScroll(scrollWatcher)) {
                if (!loaded) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(100)) },
                    label = "tab",
                ) { t ->
                    when (t) {
                        Tab.HOME -> HomeScreen(
                            vm, notify, onSeeAll = { tab = Tab.ENTRIES }, onOpenProfile = { tab = Tab.SETTINGS },
                            onEditButtons = { settingsStart = "budget"; tab = Tab.SETTINGS },
                        )
                        Tab.ENTRIES -> EntriesScreen(vm, notify)
                        Tab.INSIGHTS -> InsightsScreen(vm)
                        Tab.SETTINGS -> SettingsScreen(vm, notify, startPage = settingsStart, onStartPageUsed = { settingsStart = "main" })
                    }
                }
            }
        }

        // Messages: just above the keyboard when it is open, otherwise above the floating bar (and the + button).
        // The keyboard height is measured and applied directly so nothing can end up underneath it.
        val density = LocalDensity.current
        val imeHeight = with(density) { WindowInsets.ime.getBottom(density).toDp() }
        val navHeight = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
        val showFab = loaded && (tab == Tab.HOME || tab == Tab.ENTRIES) && nav.expanded
        val keyboardUp = imeHeight > 0.dp
        val lift = navHeight + if (showFab) 164.dp else 92.dp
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

        val expanded = nav.expanded
        val fabBottom by animateDpAsState(if (expanded) 92.dp else 20.dp, label = "fab")
        if (loaded && (tab == Tab.HOME || tab == Tab.ENTRIES)) {
            FloatingActionButton(
                onClick = { showAdd = true },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = fabBottom),
            ) { PathIcon(Icons24.PLUS, MaterialTheme.colorScheme.onPrimary, 26.dp, 2.4f) }
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
            AnimatedContent(
                targetState = expanded,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "nav",
            ) { open ->
                val bar = sheetColor()
                if (open) {
                    Row(
                        Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(36.dp)).clip(RoundedCornerShape(36.dp)).background(bar).padding(6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Tab.entries.forEach { t ->
                            val sel = t == tab
                            val fg = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(28.dp))
                                    .background(if (sel) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                                    .clickable { tab = t }.padding(vertical = 9.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                PathIcon(t.icon, fg, 24.dp, 1.9f)
                                Text(t.label, fontSize = 11.sp, color = fg, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                } else {
                    Box(
                        Modifier.size(58.dp).shadow(10.dp, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                            .clickable { nav.expanded = true },
                        contentAlignment = Alignment.Center,
                    ) { PathIcon(tab.icon, MaterialTheme.colorScheme.onPrimary, 24.dp, 1.9f) }
                }
            }
        }
    }
    if (showAdd) AddSheet(vm, notify) { showAdd = false }
}
