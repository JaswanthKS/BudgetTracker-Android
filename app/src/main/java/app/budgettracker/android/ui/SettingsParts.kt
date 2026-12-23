package app.budgettracker.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.data.CurrencyPref
import app.budgettracker.android.data.amountText
import app.budgettracker.android.data.typedAmount

// What the You page and the pages behind it are made of.

/**
 * A page behind You: a back button, the title and a [line] about it on the hero, and the rest on the sheet.
 * With [big], the title is small and the figure is the headline.
 */
@Composable
fun SubPage(
    title: String, line: String, onBack: () -> Unit,
    big: String? = null, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
            Hero {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp)) {
                    HeroButton(Icons24.BACK, "Back", onClick = onBack)
                    Spacer(Modifier.weight(1f))
                    action()
                }
                Column(Modifier.padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 20.dp)) {
                    if (big == null) PageTitle(title)
                    else {
                        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        val size = when { big.length > 12 -> 34; big.length > 8 -> 44; else -> 54 }
                        Text(big, fontSize = size.sp, fontWeight = FontWeight.Bold, letterSpacing = (-size * 0.04f).sp, maxLines = 1, softWrap = false)
                    }
                    Text(line, Modifier.padding(top = 2.dp), fontSize = 16.sp)
                }
            }
            SheetColumn {
                Column(Modifier.padding(horizontal = 22.dp).padding(top = 18.dp), content = content)
                BottomSpace()
            }
        }
        StatusStrip()
    }
}

/** Title above a group of rows. */
@Composable
fun SettingsHeader(text: String, first: Boolean = false) = BlockTitle(text, Modifier.padding(top = if (first) 6.dp else 26.dp, bottom = 6.dp))

/** An icon on a tile in its own color. */
@Composable
fun TintTile(path: String, color: Color, size: Dp = 44.dp) {
    val dark = isDarkAppearance()
    val ink = if (dark) lerp(color, Color.White, 0.25f) else lerp(color, Color.Black, 0.2f)
    Box(
        Modifier.size(size).clip(RoundedCornerShape(35)).background(color.copy(alpha = if (dark) 0.24f else 0.16f)),
        contentAlignment = Alignment.Center,
    ) { PathIcon(path, ink, size * 0.5f, 1.9f) }
}

/** The colors settings icons can have, taken from the category colors. */
object Tint {
    val orange = Color(0xFFE0500F)
    val green = Color(0xFF1F9D6B)
    val blue = Color(0xFF3E7BFA)
    val purple = Color(0xFF8B5CD6)
    val gold = Color(0xFFC79A12)
}

@Composable
private fun RowText(title: String, detail: String, modifier: Modifier) {
    Column(modifier) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (detail.isNotEmpty()) Text(detail, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A row that opens something. [value] is quiet text before the arrow; it gives way to the title when space is short. */
@Composable
fun SettingRow(
    title: String, detail: String = "", value: String = "", strong: Boolean = false,
    lead: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        lead?.invoke()
        RowText(title, detail, Modifier.weight(1f))
        if (value.isNotEmpty()) Text(
            value, Modifier.widthIn(max = 130.dp), fontSize = if (strong) 16.sp else 15.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
            color = if (strong) MaterialTheme.colorScheme.onSurface else quiet, style = Tnum, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        PathIcon(Icons24.CHEVRON, quiet, 16.dp, 2.2f)
    }
}

/** A row with a switch. The whole row flips it, unless [onOpen] gives the row something else to do. */
@Composable
fun SwitchRow(title: String, detail: String, checked: Boolean, lead: @Composable () -> Unit, onOpen: (() -> Unit)? = null, onChange: (Boolean) -> Unit) {
    val act = if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen)
        else Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(act).heightIn(min = 60.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        lead()
        RowText(title, detail, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = if (onOpen != null) onChange else null)
    }
}

/** The one thing to do on a page. [main] = false is the quiet version. */
@Composable
fun PageButton(text: String, main: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(24.dp)).background(if (main) cs.primary else cardColor())
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = (if (main) cs.onPrimary else cs.primary).copy(alpha = if (enabled) 1f else 0.5f)) }
}

/** A quiet sentence of explanation. */
@Composable
fun QuietNote(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = 14.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Text buttons one under another in a dialog, such as Move up or Remove. */
@Composable
fun DialogAction(text: String, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = (if (danger) cs.error else cs.primary).copy(alpha = if (enabled) 1f else 0.38f)) }
}

/** An amount field with the person's currency in front. */
@Composable
fun AmountField(text: String, onText: (String) -> Unit, modifier: Modifier = Modifier, label: String = "Amount", placeholder: String = "") {
    OutlinedTextField(
        text, onText, modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
        prefix = { Text(CurrencyPref.current.symbol) }, placeholder = { Text(placeholder) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** Asks for one amount. [clearLabel] adds a button that calls [onClear], such as "Remove budget". */
@Composable
fun OneAmountDialog(
    title: String, note: String, initial: Double, onDismiss: () -> Unit,
    clearLabel: String? = null, onClear: () -> Unit = {}, onSave: (Double) -> Unit,
) {
    var text by remember { mutableStateOf(if (initial > 0) amountText(initial) else "") }
    val amount = typedAmount(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                AmountField(text, { text = it })
                if (note.isNotEmpty()) QuietNote(note)
                if (clearLabel != null && initial > 0) DialogAction(clearLabel, danger = true, onClick = onClear)
            }
        },
        confirmButton = { TextButton(enabled = amount != null, onClick = { amount?.let(onSave) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Asks before something that can't be undone. */
@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)

/** One of several choices, with a tick on the current one. */
@Composable
fun ChoiceRow(title: String, chosen: Boolean, detail: String = "", lead: (@Composable () -> Unit)? = null, onPick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).selectable(selected = chosen, role = Role.RadioButton, onClick = onPick)
            .heightIn(min = 52.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        lead?.invoke()
        RowText(title, detail, Modifier.weight(1f))
        if (chosen) PathIcon(Icons24.CHECK, MaterialTheme.colorScheme.primary, 22.dp, 2.6f)
    }
}

/** A grid of colors to pick from. */
@Composable
fun ColorChoices(colors: List<Long>, chosen: Long, onPick: (Long) -> Unit) {
    colors.chunked(5).forEach { line ->
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            line.forEach { c ->
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color(c.toInt())).selectable(selected = c == chosen, role = Role.RadioButton, onClick = { onPick(c) })
                        .then(if (c == chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
                )
            }
        }
    }
}
