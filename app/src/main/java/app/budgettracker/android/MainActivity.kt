package app.budgettracker.android

import app.budgettracker.android.data.CurrencyPref
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import app.budgettracker.android.ui.Appearance
import app.budgettracker.android.ui.BudgetApp
import app.budgettracker.android.ui.BudgetTheme
import app.budgettracker.android.ui.isDarkAppearance

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Appearance.load(this)
        CurrencyPref.load(this)
        enableEdgeToEdge()
        setContent {
            val dark = isDarkAppearance()
            // status/navigation bar icons follow the app's own light/dark choice, not just the phone's
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            BudgetTheme { BudgetApp() }
        }
    }
}
