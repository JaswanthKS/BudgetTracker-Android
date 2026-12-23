package app.budgettracker.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.CATEGORY_COLORS
import app.budgettracker.android.data.PaidWith
import app.budgettracker.android.data.PayKind
import app.budgettracker.android.data.PayMethod
import java.util.UUID

/** The color of the method with this label; the theme's color if the method was removed. */
@Composable
fun payColor(label: String): Color = PaidWith.byLabel(label)?.let { Color(it.color.toInt()) } ?: MaterialTheme.colorScheme.primary

@Composable
private fun PayDot(color: Color, size: Dp = 12.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

/**
 * "Paid with" dropdown: Not set, the person's own methods and the built-in ones, then "Add new".
 * [current] is "" when nothing is picked. [onAdd] saves a new method and returns a message if it can't.
 */
@Composable
fun PaidWithPicker(
    current: String, onPick: (String) -> Unit, onAdd: (PayMethod) -> String?, modifier: Modifier = Modifier,
    /** what to tap, when it should look different from the usual box */
    anchor: (@Composable (open: () -> Unit) -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    // a method that was hidden or removed later stays selectable on the entry that uses it
    val options = (listOf("") + PaidWith.visible.map { it.label }).let { if (current in it) it else it + current }
    Box(modifier) {
        if (anchor != null) anchor { open = true }
        else Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(cardColor())
                .clickable { open = true }.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Paid with", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.weight(1f).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                if (current.isNotBlank()) Box(Modifier.padding(end = 8.dp)) { PayDot(payColor(current)) }
                Text(
                    current.ifBlank { PaidWith.NOT_SET }, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (current.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(" ▾", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(o.ifBlank { PaidWith.NOT_SET }, fontWeight = if (o == current) FontWeight.SemiBold else FontWeight.Normal) },
                    leadingIcon = { if (o.isNotBlank()) PayDot(payColor(o)) },
                    trailingIcon = if (o == current) { { Text("✓", color = MaterialTheme.colorScheme.primary) } } else null,
                    onClick = { open = false; onPick(o) },
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropdownMenuItem(
                text = { Text("+ Add new", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
                onClick = { open = false; adding = true },
            )
        }
    }
    if (adding) PayMethodDialog(
        initial = null,
        onDismiss = { adding = false },
        onSave = { m -> onAdd(m).also { problem -> if (problem == null) { adding = false; onPick(m.label) } } },
    )
}

/** Add or edit a payment method. [onSave] returns a message to show when it can't be saved. */
@Composable
fun PayMethodDialog(
    initial: PayMethod?,
    onDismiss: () -> Unit,
    onSave: (PayMethod) -> String?,
    onRemove: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var kind by remember { mutableStateOf(initial?.kind ?: PayKind.CREDIT) }
    // a new method starts with a color none of the others has yet
    var color by remember {
        mutableStateOf(initial?.color ?: CATEGORY_COLORS.firstOrNull { c -> PaidWith.methods.none { !it.builtIn && it.color == c } } ?: CATEGORY_COLORS.first())
    }
    var last4 by remember { mutableStateOf(initial?.last4.orEmpty()) }
    var dueDay by remember { mutableStateOf(initial?.dueDay ?: 0) }
    var problem by remember { mutableStateOf<String?>(null) }
    val isCard = kind == PayKind.CREDIT || kind == PayKind.DEBIT || kind == PayKind.GIFT
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add payment method" else "Edit payment method") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    name, { name = it.take(PayMethod.MAX_NAME); problem = null }, Modifier.fillMaxWidth(),
                    label = { Text("Name") }, placeholder = { Text("e.g. your bank or card") }, singleLine = true, isError = problem != null,
                )
                problem?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
                DropdownField(kind.label, PayKind.entries.map { it.label }, { kind = PayKind.entries[it] }, Modifier.fillMaxWidth())
                if (isCard) OutlinedTextField(
                    last4, { v -> last4 = v.filter { it in '0'..'9' }.take(4); problem = null }, Modifier.fillMaxWidth(),
                    label = { Text("Last 4 digits (optional)") }, singleLine = true,
                    isError = last4.length in 1..3,
                    supportingText = { Text("Only to tell similar cards apart. Never enter the full number.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                if (kind == PayKind.CREDIT) {
                    DropdownField(
                        if (dueDay == 0) "No bill due date" else "Bill due on the ${ordinal(dueDay)}",
                        listOf("No bill due date") + (1..31).map { "The ${ordinal(it)}" }, { dueDay = it }, Modifier.fillMaxWidth(),
                    )
                    if (dueDay > 0) Text("You’re reminded 3 days before, the day before and on the day, if Bill alerts is on.",
                        fontSize = 12.sp, color = quiet)
                }
                Text("Color", fontSize = 13.sp, color = quiet)
                ColorChoices(CATEGORY_COLORS, color) { color = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = PayMethod.cleanName(name).isNotEmpty() && (!isCard || last4.length !in 1..3),
                onClick = {
                    problem = onSave(
                        PayMethod(
                            id = initial?.id ?: UUID.randomUUID().toString().take(8),
                            name = PayMethod.cleanName(name), kind = kind, color = color,
                            last4 = if (isCard) last4 else "", dueDay = if (kind == PayKind.CREDIT) dueDay else 0,
                            hidden = initial?.hidden ?: false,
                        ),
                    )
                },
            ) { Text(if (initial == null) "Add" else "Save") }
        },
        dismissButton = {
            Row {
                if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private fun payIcon(kind: PayKind): String = when (kind) {
    PayKind.CASH -> Icons24.CASH
    PayKind.GIFT -> Icons24.GIFT
    PayKind.REWARDS -> Icons24.STAR
    PayKind.OTHER -> Icons24.WALLET
    else -> Icons24.CARD
}

/** You → Payment methods: tap one to change it, move it, hide it or make it the default. */
@Composable
fun PaymentMethodsPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val methods = PaidWith.all(settings.payMethods)
    var adding by remember { mutableStateOf(false) }
    var openedId by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<PayMethod?>(null) }

    SubPage("Payment methods", "The default is picked for you", onBack) {
        val (hidden, visible) = methods.partition { it.hidden }
        @Composable fun row(m: PayMethod) = SettingRow(
            m.label,
            if (m.dueDay > 0) "Bill due on the ${ordinal(m.dueDay)}" else "",
            if (!m.hidden && m.id == settings.defaultPay) "Default" else "",
            lead = { TintTile(payIcon(m.kind), Color(m.color.toInt()).copy(alpha = 1f)) },
        ) { openedId = m.id }
        visible.forEach { row(it) }
        Gap(18)
        PageButton("Add a card or account") { adding = true }
        QuietNote("Tap one to make it the default, move it or hide it. You can type them too: “uber 20 amex yesterday”.")
        if (hidden.isNotEmpty()) {
            SettingsHeader("Hidden")
            hidden.forEach { row(it) }
        }
    }

    methods.firstOrNull { it.id == openedId }?.let { m ->
        // hidden ones are listed apart, so a move steps over them
        fun steps(up: Boolean): Int {
            val i = methods.indexOf(m)
            val j = if (up) (i - 1 downTo 0).firstOrNull { methods[it].hidden == m.hidden } else (i + 1..methods.lastIndex).firstOrNull { methods[it].hidden == m.hidden }
            return if (j == null) 0 else kotlin.math.abs(j - i)
        }
        val isDefault = m.id == settings.defaultPay
        AlertDialog(
            onDismissRequest = { openedId = null },
            title = { Text(m.label) },
            text = {
                Column {
                    if (!m.hidden) DialogAction(if (isDefault) "Stop using as the default" else "Make it the default") {
                        vm.setDefaultPay(if (isDefault) "" else m.id); openedId = null
                        notify(if (isDefault) "No default payment method" else "${m.label} is picked for new spending", null)
                    }
                    // the built-in ones have nothing to edit
                    if (!m.builtIn) DialogAction("Edit details") { editing = m; openedId = null }
                    DialogAction("Move up", enabled = steps(up = true) > 0) { repeat(steps(up = true)) { vm.movePayMethod(m.id, up = true) } }
                    DialogAction("Move down", enabled = steps(up = false) > 0) { repeat(steps(up = false)) { vm.movePayMethod(m.id, up = false) } }
                    DialogAction(if (m.hidden) "Show again" else "Hide") {
                        vm.setPayHidden(m.id, !m.hidden); openedId = null
                        notify(if (m.hidden) "${m.label} is back" else "${m.label} hidden. Its entries keep the name", null)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { openedId = null }) { Text("Done") } },
        )
    }
    if (adding) PayMethodDialog(
        initial = null,
        onDismiss = { adding = false },
        onSave = { m -> vm.addPayMethod(m).also { if (it == null) { adding = false; notify("Added ${m.label}", null) } } },
    )
    editing?.let { m ->
        PayMethodDialog(
            initial = m,
            onDismiss = { editing = null },
            onSave = { new -> vm.updatePayMethod(new).also { if (it == null) { editing = null; notify("Saved ${new.label}", null) } } },
            onRemove = {
                val before = settings.payMethods
                editing = null
                vm.removePayMethod(m.id)
                notify("Removed ${m.label}") { vm.setPayMethods(before) }
            },
        )
    }
}
