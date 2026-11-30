package app.budgettracker.android.ui

import android.app.Activity
import app.budgettracker.android.data.Report
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.data.Auth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.budgettracker.android.BudgetViewModel
import kotlinx.coroutines.launch

/** Show a message, optionally with an Undo action. */
typealias Notify = (message: String, undo: (() -> Unit)?) -> Unit

private enum class Tab(val label: String) { HOME("Home"), INSIGHTS("Insights"), ENTRIES("Entries"), SETTINGS("Settings") }

@Composable
fun BudgetApp(vm: BudgetViewModel = viewModel()) {
    val user by vm.user.collectAsStateWithLifecycle()
    if (user == null) SignInScreen() else MainScaffold(vm)
}

@Composable
private fun MainScaffold(vm: BudgetViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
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
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.HOME -> Icons.Filled.Home
                                    Tab.INSIGHTS -> Icons.Filled.DateRange
                                    Tab.ENTRIES -> Icons.Filled.List
                                    Tab.SETTINGS -> Icons.Filled.Settings
                                }, contentDescription = null,
                            )
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (!loaded) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else when (tab) {
                Tab.HOME -> HomeScreen(vm, notify)
                Tab.INSIGHTS -> InsightsScreen(vm)
                Tab.ENTRIES -> EntriesScreen(vm, notify)
                Tab.SETTINGS -> SettingsScreen(vm, notify)
            }
        }
    }
}

@Composable
private fun SignInScreen() {
    val activity = LocalContext.current as Activity
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Budget Tracker", fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(
            "Type what you spent, like “coffee 4.50, groceries 32”. See it by day, week, month and year.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = {
                busy = true; error = null
                scope.launch {
                    Auth.signIn(activity).onFailure { Report.problem("sign in", it); error = "Couldn't sign in. ${it.message ?: ""}".trim() }
                    busy = false
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text("Sign in with Google", fontSize = 16.sp)
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Your data is saved to your own account and syncs to every phone you sign in on. Nobody else can see it.",
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let { Spacer(Modifier.height(12.dp)); Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
    }
}
