package app.budgettracker.android.ui

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.budgettracker.android.R

/**
 * Optional lock: when on, the app asks for the phone's fingerprint, face or screen lock when it opens,
 * and again after it has been in the background for a little while. Kept on this phone only.
 */
object AppLock {
    private const val PREFS = "applock"
    private var loaded = false
    private var prompting = false

    var enabled by mutableStateOf(false)
        private set
    /** true while the lock screen is showing instead of the app */
    var locked by mutableStateOf(false)

    /**
     * Set just before the app opens the camera, a picker or Google's Drive "Allow" screen for itself,
     * so taking a little longer over a receipt photo doesn't lock the app on the way back.
     */
    var outForPicker = false

    /** Call once at start. Locks right away on a cold start; a rotation (same process) doesn't lock again. */
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        enabled = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", false)
        locked = enabled
    }

    fun set(context: Context, on: Boolean) {
        enabled = on
        if (!on) locked = false
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }

    private val authenticators: Int
        get() = if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_WEAK

    /** Does this phone have a fingerprint, face or screen lock set up that can be used? */
    fun available(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    /** Shows the phone's own unlock sheet; [onSuccess] runs only if the person passes it. */
    fun prompt(activity: FragmentActivity, onSuccess: () -> Unit = { locked = false }) {
        if (prompting) return
        prompting = true
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Budget Tracker")
            .setAllowedAuthenticators(authenticators)
            .apply { if (Build.VERSION.SDK_INT < 30) setNegativeButtonText("Cancel") }
            .build()
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { prompting = false; onSuccess() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { prompting = false }
        })
        p.authenticate(info)
    }
}

@Composable
fun LockScreen() {
    val activity = LocalContext.current as FragmentActivity
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                Modifier.size(88.dp).clip(RoundedCornerShape(24.dp)).background(Color.Black)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) { Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(88.dp)) }
            Spacer(Modifier.height(20.dp))
            Text("Budget Tracker is locked", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(24.dp))
            Button(onClick = { AppLock.prompt(activity) }) { Text("Unlock") }
        }
    }
}
