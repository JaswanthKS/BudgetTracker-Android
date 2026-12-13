package app.budgettracker.android.data

import android.app.Activity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import app.budgettracker.android.R
import kotlinx.coroutines.tasks.await

/**
 * "Sign in with Google" → Firebase account. Each Google account gets its own private data,
 * and every phone signed in to the same account sees the same data.
 */
object Auth {
    private suspend fun googleCredential(activity: Activity, autoSelect: Boolean): AuthCredential {
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            // default_web_client_id is generated from google-services.json by the Google Services plugin
            .setServerClientId(activity.getString(R.string.default_web_client_id))
            .setAutoSelectEnabled(autoSelect)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activity).getCredential(activity, request).credential
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) error("Unexpected sign-in response")
        val google = GoogleIdTokenCredential.createFrom(credential.data)
        return GoogleAuthProvider.getCredential(google.idToken, null)
    }

    suspend fun signIn(activity: Activity): Result<FirebaseUser> = runCatching {
        Firebase.auth.signInWithCredential(googleCredential(activity, autoSelect = true)).await().user
            ?: error("Sign-in failed")
    }

    /** True when the person simply closed the account picker; nothing to report. */
    fun cancelled(t: Throwable): Boolean = t is GetCredentialCancellationException

    /**
     * A friendly message plus a short code, so a screenshot of the sign-in screen tells the
     * developer what went wrong. Uses exception types and framework strings (not class names),
     * which survive code shrinking.
     */
    fun describeFailure(t: Throwable): Pair<String, String> {
        val number = Regex("""\[(\d+)]""").find(t.message ?: "")?.groupValues?.get(1)
        val generic = "Couldn’t sign in. Check your connection and try again."
        val (msg, code) = when (t) {
            is NoCredentialException ->
                "No Google account found on this phone. Add one in your phone’s Settings, then try again." to "no-account"
            is GetCredentialException ->
                generic to t.type.substringAfterLast('.').removePrefix("TYPE_").lowercase().ifBlank { "credential" }
            is FirebaseNetworkException -> "No internet connection. Check it and try again." to "network"
            is FirebaseAuthException -> generic to t.errorCode.lowercase()
            else -> generic to "other"
        }
        return msg to (if (number != null) "$code-$number" else code)
    }

    suspend fun signOut(activity: Activity) {
        Firebase.auth.signOut()
        // receipt copies on this phone go too (they stay in the person's Drive)
        Receipts.clearCache(activity)
        runCatching { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
    }

    /**
     * Permanently deletes the person's data and their app account (Google Play requires apps with
     * sign-in to offer this). Google asks them to confirm their account once more if needed.
     */
    suspend fun deleteAccount(activity: Activity, deleteData: suspend (uid: String) -> Unit): Result<Unit> = runCatching {
        val user = Firebase.auth.currentUser ?: error("Not signed in")
        // Confirm the account first (fresh sign-in), so the account can't be left behind after its data is gone.
        // Picking a different Google account here fails, so nobody can delete the wrong account.
        user.reauthenticate(googleCredential(activity, autoSelect = false)).await()
        deleteData(user.uid)
        user.delete().await()
        runCatching { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
        Unit
    }
}
