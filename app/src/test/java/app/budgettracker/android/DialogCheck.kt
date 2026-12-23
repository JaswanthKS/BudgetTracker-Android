package app.budgettracker.android

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import app.budgettracker.android.ui.DialogAction
import app.budgettracker.android.ui.OneAmountDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class StoreShotsDialogCheck {
    @get:Rule val rule = createEmptyComposeRule()
    private fun settles(name: String, content: @Composable () -> Unit) {
        com.google.firebase.FirebaseApp.initializeApp(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Class.forName("androidx.test.espresso.IdlingPolicies").getMethod("setMasterPolicyTimeout", Long::class.javaPrimitiveType, java.util.concurrent.TimeUnit::class.java).invoke(null, 8L, java.util.concurrent.TimeUnit.SECONDS)
        val s = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
        val ok = runCatching { s.onActivity { a -> a.setContent { MaterialTheme { content() } } }; rule.waitForIdle() }
        println("SHOT check $name -> " + (if (ok.isSuccess) "settles" else "never settles"))
    }
    @Composable private fun Field(m: Modifier) { var t by remember { mutableStateOf("1") }; OutlinedTextField(t, { t = it }, m, label = { Text("x") }) }

    @Test fun plainNoField() = settles("plain dialog, no field") { AlertDialog({}, {}, text = { Text("hi") }) }
    @Test fun plainField() = settles("plain dialog with a field") { AlertDialog({}, {}, text = { Field(Modifier) }) }
    @Test fun wideField() = settles("plain dialog, full-width field") { AlertDialog({}, {}, text = { Field(Modifier.fillMaxWidth()) }) }
    @Test fun action() = settles("dialog with my action rows") { AlertDialog({}, {}, text = { Column { DialogAction("a") {} } }) }
    @Test fun mine() = settles("my amount dialog") { OneAmountDialog("t", "note", 5.0, {}) {} }
    @Test fun fieldAlone() = settles("a field without a dialog") { Field(Modifier) }
}
