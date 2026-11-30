package app.budgettracker.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.data.Feedback
import app.budgettracker.android.data.FeedbackType

/** Write-up form for bugs and ideas. [email] is the signed-in address, offered as an optional way to reply. */
@Composable
fun FeedbackDialog(email: String?, onDismiss: () -> Unit, onSend: (FeedbackType, String, Boolean, Boolean) -> Unit) {
    var type by remember { mutableStateOf(FeedbackType.BUG) }
    var message by remember { mutableStateOf("") }
    var details by remember { mutableStateOf(true) }
    var reply by remember { mutableStateOf(email != null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Send feedback") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FeedbackType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(
                    message, { if (it.length <= Feedback.MAX) message = it }, Modifier.fillMaxWidth(), minLines = 4, maxLines = 8,
                    placeholder = { Text(if (type == FeedbackType.BUG) "What went wrong? What did you do just before?" else "What would you like to see?") },
                )
                Check("Include phone and app details, and recent errors. This helps fix bugs.", details) { details = it }
                if (email != null) Check("You can email me back at $email", reply) { reply = it }
                Text("Don't include passwords or anything private. Your spending entries are never attached.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSend(type, message, details, reply) }, enabled = message.trim().length >= 5) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Check(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null)
        Text(text, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp))
    }
}
