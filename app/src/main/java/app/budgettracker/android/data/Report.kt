package app.budgettracker.android.data

import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.gms.tasks.Task
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.CancellationException

/**
 * Sends problems that didn't crash the app (a failed sync or save) to Crashlytics, so they can be fixed.
 * Only the error and where it happened are sent: never entry names, amounts, emails or account IDs.
 * Crashlytics is switched off in debug builds (see firebase_crashlytics_collection_enabled).
 */
object Report {
    fun problem(where: String, t: Throwable) {
        // The user backing out of sign-in, or a screen closing mid-task, isn't a bug
        if (t is GetCredentialCancellationException || t is CancellationException) return
        Diagnostics.add(where, t)
        runCatching {
            val c = FirebaseCrashlytics.getInstance()
            c.setCustomKey("where", where)
            c.recordException(t)
        }
    }
}

/** Reports a failed Firestore write. */
fun <T> Task<T>.reportFailure(where: String): Task<T> = addOnFailureListener { Report.problem(where, it) }
