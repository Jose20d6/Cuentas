package com.miscuentas.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.miscuentas.app.data.Bill
import com.miscuentas.app.data.RecurringAccount
import com.miscuentas.app.domain.Money
import com.miscuentas.app.domain.monthName
import com.miscuentas.app.domain.title
import java.time.YearMonth

@Composable
private fun NameField(value: String, onChange: (String) -> Unit, enabled: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("Nombre") },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AmountField(value: String, onChange: (String) -> Unit, label: String = "Monto", supporting: String? = null) {
    val invalid = value.isNotBlank() && Money.parse(value) == null
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        prefix = { Text("$ ") },
        singleLine = true,
        isError = invalid,
        supportingText = when {
            invalid -> { { Text("Monto inválido") } }
            supporting != null -> { { Text(supporting) } }
            else -> null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DayField(value: String, onChange: (String) -> Unit, max: Int = 31) {
    val n = value.toIntOrNull()
    val invalid = value.isNotBlank() && (n == null || n !in 1..max)
    OutlinedTextField(
        value = value,
        onValueChange = { s -> onChange(s.filter(Char::isDigit).take(2)) },
        label = { Text("Día de vencimiento") },
        singleLine = true,
        isError = invalid,
        supportingText = { Text(if (invalid) "Entre 1 y $max" else "Si el mes es más corto, vence el último día") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LabeledSwitch(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LabeledCheckbox(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(text)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBillDialog(
    month: YearMonth,
    onDismiss: () -> Unit,
    onAddOneOff: (String, Long, Int) -> Unit,
    onAddRecurring: (String, Int, Long, Boolean) -> Unit,
) {
    var recurring by rememberSaveable { mutableStateOf(true) }
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf("") }
    var includeCurrent by rememberSaveable { mutableStateOf(true) }
    val maxDay = if (recurring) 31 else month.lengthOfMonth()
    val parsedAmount = Money.parse(amount)
    val parsedDay = day.toIntOrNull()?.takeIf { it in 1..maxDay }
    val valid = name.isNotBlank() && parsedAmount != null && parsedDay != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva cuenta") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = recurring, onClick = { recurring = true },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("Fija") }
                    SegmentedButton(
                        selected = !recurring, onClick = { recurring = false },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("Solo ${month.monthName()}") }
                }
                Text(
                    if (recurring) "Se renueva sola todos los meses." else "Sólo para ${month.title()}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NameField(name, { name = it })
                AmountField(amount, { amount = it }, label = if (recurring) "Monto estimado" else "Monto")
                DayField(day, { day = it }, maxDay)
                if (recurring) {
                    LabeledCheckbox("Incluir ${YearMonth.now().monthName()}", includeCurrent) { includeCurrent = it }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                if (recurring) onAddRecurring(name.trim(), parsedDay!!, parsedAmount!!, includeCurrent)
                else onAddOneOff(name.trim(), parsedAmount!!, parsedDay!!)
                onDismiss()
            }) { Text("Agregar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun BillEditDialog(bill: Bill, onDismiss: () -> Unit, onSave: (Bill) -> Unit, onDelete: () -> Unit) {
    val ym = YearMonth.from(bill.dueDate)
    var name by remember(bill.id) { mutableStateOf(bill.name) }
    var amount by remember(bill.id) { mutableStateOf(Money.plain(bill.amount)) }
    var day by remember(bill.id) { mutableStateOf(bill.dueDate.dayOfMonth.toString()) }
    var paid by remember(bill.id) { mutableStateOf(bill.paid) }
    var confirmDelete by remember { mutableStateOf(false) }
    val parsedAmount = Money.parse(amount)
    val parsedDay = day.toIntOrNull()?.takeIf { it in 1..ym.lengthOfMonth() }
    val valid = name.isNotBlank() && parsedAmount != null && parsedDay != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(bill.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bill.isRecurring) {
                    Text(
                        "Cuenta fija. Los cambios valen sólo para ${ym.title()}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    NameField(name, { name = it })
                }
                AmountField(
                    amount, { amount = it },
                    label = "Monto real",
                    supporting = "Estimado: ${Money.format(bill.estimatedAmount)}",
                )
                DayField(day, { day = it }, ym.lengthOfMonth())
                LabeledSwitch("Pagada", paid) { paid = it }
                TextButton(onClick = { confirmDelete = true }) {
                    Text(
                        if (bill.isRecurring) "Quitar de este mes" else "Eliminar cuenta",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(
                    bill.copy(
                        name = name.trim(),
                        amount = parsedAmount!!,
                        dueDate = ym.atDay(parsedDay!!),
                        paid = paid,
                        paidDate = if (paid) bill.paidDate else null,
                    )
                )
                onDismiss()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (bill.isRecurring) "¿Quitar de este mes?" else "¿Eliminar cuenta?") },
            text = {
                Text(
                    if (bill.isRecurring) "\"${bill.name}\" no va a aparecer en ${ym.title()}. Los demás meses no cambian."
                    else "Se va a borrar \"${bill.name}\"."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(); onDismiss() }) {
                    Text(if (bill.isRecurring) "Quitar" else "Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

/** Alta (account == null) o edición de una cuenta fija. */
@Composable
fun AccountDialog(
    account: RecurringAccount?,
    onDismiss: () -> Unit,
    onSave: (name: String, day: Int, amount: Long, active: Boolean, includeCurrent: Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(account?.name ?: "") }
    var amount by rememberSaveable { mutableStateOf(account?.let { Money.plain(it.estimatedAmount) } ?: "") }
    var day by rememberSaveable { mutableStateOf(account?.dueDay?.toString() ?: "") }
    var active by rememberSaveable { mutableStateOf(account?.active ?: true) }
    var includeCurrent by rememberSaveable { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }
    val parsedAmount = Money.parse(amount)
    val parsedDay = day.toIntOrNull()?.takeIf { it in 1..31 }
    val valid = name.isNotBlank() && parsedAmount != null && parsedDay != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (account == null) "Nueva cuenta fija" else "Editar cuenta fija") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NameField(name, { name = it })
                AmountField(amount, { amount = it }, label = "Monto estimado")
                DayField(day, { day = it })
                if (account == null) {
                    LabeledCheckbox("Incluir ${YearMonth.now().monthName()}", includeCurrent) { includeCurrent = it }
                } else {
                    LabeledSwitch("Activa (se genera cada mes)", active) { active = it }
                    Text(
                        "Los cambios se aplican a las cuentas impagas desde este mes. Las pagadas no se tocan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Eliminar cuenta fija", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(name.trim(), parsedDay!!, parsedAmount!!, active, includeCurrent)
                onDismiss()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )

    if (confirmDelete && account != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Eliminar \"${account.name}\"?") },
            text = { Text("Deja de generarse y se borran sus cuentas impagas desde este mes. El historial de pagos se conserva.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(); onDismiss() }) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun Stepper(value: Int, range: IntRange, format: (Int) -> String, onChange: (Int) -> Unit, enabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(enabled = enabled && value > range.first, onClick = { onChange(value - 1) }) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        Text(format(value), style = MaterialTheme.typography.titleMedium)
        TextButton(enabled = enabled && value < range.last, onClick = { onChange(value + 1) }) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
fun SpacerW(w: Int) = Spacer(Modifier.width(w.dp))
