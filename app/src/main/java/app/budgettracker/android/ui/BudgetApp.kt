package app.budgettracker.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.budgettracker.android.BudgetViewModel
import kotlinx.coroutines.launch

/** Show a message, optionally with an Undo action. */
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
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val today = rememberToday()
    // add any recurring bills that came due (on open, and again when the date rolls over)
    LaunchedEffect(loaded, today) { if (loaded) vm.applyRecurring(today) }
    val notify: Notify = { msg, undo ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(msg, actionLabel = if (undo != null) "Undo" else null, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }
    val sky = Appearance.sky
    Box(Modifier.fillMaxSize()) {
    if (sky != null) SkyBackdrop(sky, Modifier.fillMaxSize())
    Scaffold(
        containerColor = if (sky != null) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (loaded && (tab == Tab.HOME || tab == Tab.ENTRIES)) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) { PathIcon(Icons24.PLUS, MaterialTheme.colorScheme.onPrimary, 26.dp, 2.4f) }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = cardColor(), tonalElevation = 0.dp) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { PathIcon(t.icon, MaterialTheme.colorScheme.onSurface, 24.dp, 1.9f) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (!loaded) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(100)) },
                label = "tab",
            ) { t ->
                when (t) {
                    Tab.HOME -> HomeScreen(vm, notify, onSeeAll = { tab = Tab.ENTRIES })
                    Tab.ENTRIES -> EntriesScreen(vm, notify)
                    Tab.INSIGHTS -> InsightsScreen(vm)
                    Tab.SETTINGS -> SettingsScreen(vm, notify)
                }
            }
        }
    }
    }
    if (showAdd) AddSheet(vm, notify) { showAdd = false }
}
