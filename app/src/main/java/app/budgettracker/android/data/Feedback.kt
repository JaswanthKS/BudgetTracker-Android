package app.budgettracker.android.data

import app.budgettracker.android.BuildConfig
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore

enum class FeedbackType(val label: String) { BUG("Bug"), IDEA("Idea"), OTHER("Other") }

/**
 * Feedback goes to a write-only collection: signed-in people can add a note but nobody can read the notes
 * back through the app (see firestore.rules). The developer reads them in the Firebase console.
 */
object Feedback {
    const val MAX = 2000

    fun send(
        type: FeedbackType, message: String, withDetails: Boolean,
        replyTo: Pair<String, String>?, // uid to email, only when the person agreed to be contacted
    ): Task<*> {
        val doc = mutableMapOf<String, Any>(
            "type" to type.label,
            "message" to message.trim().take(MAX),
            "installId" to Diagnostics.installId(),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        if (withDetails) {
            doc["app"] = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
            doc["phone"] = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
            doc["android"] = "Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})"
            doc["log"] = Diagnostics.recent().take(4000)
        }
        replyTo?.let { (uid, email) -> doc["uid"] = uid; doc["email"] = email }
        return Firebase.firestore.collection("feedback").add(doc).reportFailure("send feedback")
    }
}
