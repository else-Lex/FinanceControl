package org.financecontrol.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.AccountKind
import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.EntryKind
import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.ledger.LedgerRules
import org.financecontrol.app.ledger.Money
import org.financecontrol.app.ledger.newId
import java.time.LocalDate
import java.util.Locale

@Composable
fun FormDialog(
    title: String, busy: Boolean, close: () -> Unit, save: () -> Unit,
    error: Boolean, content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(title) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                content()
                if (error) Text(
                    tr("Check the entered values and date.", "Проверьте введённые значения и дату."),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = { Button(save, enabled = !busy) { Text(tr("Save", "Сохранить")) } },
        dismissButton = { TextButton(close, enabled = !busy) { Text(tr("Cancel", "Отмена")) } },
    )
}

@Composable
fun Field(
    label: String, current: String, max: Int, change: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        current, { change(it.take(max)) }, Modifier.fillMaxWidth(),
        singleLine = true, label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    )
}

@Composable
fun Choice(label: String, current: String, options: List<String>, choose: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { open = true }, modifier = Modifier.fillMaxWidth(), enabled = options.isNotEmpty(),
        ) { Text("$label · $current") }
        DropdownMenu(open, { open = false }, Modifier.heightIn(max = 340.dp)) {
            options.forEachIndexed { index, value ->
                DropdownMenuItem(text = { Text(value) }, onClick = { open = false; choose(index) })
            }
        }
    }
}

@Composable
fun Confirm(title: String, close: () -> Unit, action: () -> Unit, busy: Boolean) {
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(title) },
        confirmButton = { TextButton(action, enabled = !busy) { Text(tr("Delete", "Удалить"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(close, enabled = !busy) { Text(tr("Cancel", "Отмена")) } },
    )
}

@Composable
fun AccountEditor(original: Account?, busy: Boolean, close: () -> Unit, save: (Account) -> Unit) {
    val defaultCode = tr("USD", "RUB")
    val id = remember { original?.id ?: newId() }
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var currency by remember { mutableStateOf(original?.currency ?: defaultCode) }
    var kind by remember { mutableStateOf(original?.kind ?: AccountKind.CASH) }
    var opening by remember { mutableStateOf(original?.let { Money.input(it.opening, it.currency) } ?: "0") }
    var limit by remember { mutableStateOf(original?.creditLimit?.let { Money.input(it, original.currency) }.orEmpty()) }
    var archived by remember { mutableStateOf(original?.archived ?: false) }
    var invalid by remember { mutableStateOf(false) }

    FormDialog(
        if (original == null) tr("New account", "Новый счёт") else tr("Edit account", "Изменить счёт"),
        busy, close, {
            val result = runCatching {
                val code = currency.trim().uppercase(Locale.ROOT)
                Account(
                    id, name.trim(), code, kind, Money.parse(opening, code),
                    if (kind == AccountKind.CREDIT && limit.isNotBlank()) Money.parse(limit, code) else null,
                    archived,
                ).also(LedgerRules::account)
            }
            invalid = result.isFailure
            result.getOrNull()?.let(save)
        }, invalid,
    ) {
        Field(tr("Name", "Название"), name, 64, { name = it })
        Choice(tr("Account type", "Тип счёта"), kind.label(), AccountKind.entries.map { it.label() }) { kind = AccountKind.entries[it] }
        Field(tr("Currency code (ISO)", "Код валюты (ISO)"), currency, 3, { currency = it })
        Field(tr("Opening balance", "Начальный остаток"), opening, 25, { opening = it })
        if (kind == AccountKind.CREDIT) Field(tr("Credit limit", "Кредитный лимит"), limit, 25, { limit = it }, KeyboardType.Decimal)
        if (original != null) {
            Row(
                Modifier.fillMaxWidth().toggleable(archived, role = Role.Checkbox, onValueChange = { archived = it }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val label = tr("Archive account", "Архивировать счёт")
                Checkbox(archived, onCheckedChange = null)
                Text(label)
            }
        }
    }
}

@Composable
fun EntryEditor(
    ledger: Ledger, original: Entry?, refund: Entry?, busy: Boolean, close: () -> Unit, save: (Entry) -> Unit,
) {
    val id = remember { original?.id ?: newId() }
    val parent = (refund?.id ?: original?.refundOf)?.let { pid -> ledger.entries.find { it.id == pid } }
    val accounts = ledger.accounts.filter { !it.archived || it.id == original?.accountId || it.id == original?.targetId }
    val lookup = ledger.accounts.associateBy { it.id }
    var kind by remember { mutableStateOf(original?.kind ?: if (parent == null) EntryKind.EXPENSE else EntryKind.REFUND) }
    var account by remember { mutableStateOf(lookup[original?.accountId ?: parent?.accountId] ?: accounts.firstOrNull()) }
    var target by remember { mutableStateOf(lookup[original?.targetId]) }
    var amount by remember {
        mutableStateOf(original?.let { lookup[it.accountId]?.let { a -> Money.input(original.amount, a.currency) } }.orEmpty())
    }
    var received by remember {
        mutableStateOf(original?.received?.let { value -> lookup[original.targetId]?.let { a -> Money.input(value, a.currency) } }.orEmpty())
    }
    var date by remember { mutableStateOf((original?.date ?: LocalDate.now()).toString()) }
    var memo by remember { mutableStateOf(original?.memo.orEmpty()) }
    var category by remember { mutableStateOf(parent?.category ?: original?.category.orEmpty()) }
    var tags by remember { mutableStateOf(original?.tags?.sorted()?.joinToString(", ").orEmpty()) }
    var invalid by remember { mutableStateOf(false) }
    val crossCurrency = kind == EntryKind.TRANSFER && target != null && target?.currency != account?.currency
    val kinds = EntryKind.entries.filter { it != EntryKind.REFUND }

    FormDialog(
        when {
            original != null -> tr("Edit transaction", "Изменить операцию")
            parent != null -> tr("Record refund", "Оформить возврат")
            else -> tr("New transaction", "Новая операция")
        },
        busy, close, {
            val result = runCatching {
                val source = requireNotNull(account)
                val minor = Money.parse(amount, source.currency)
                val destination = if (kind == EntryKind.TRANSFER) requireNotNull(target) else null
                val receivedMinor = destination?.let { if (crossCurrency) Money.parse(received, it.currency) else minor }
                Entry(
                    id, kind, source.id, minor, LocalDate.parse(date.trim()), memo.trim(), category.trim(),
                    tags.split(',').map(String::trim).filter(String::isNotEmpty).toSet(),
                    destination?.id, receivedMinor, parent?.id,
                ).also { LedgerRules.entry(it, lookup, parent) }
            }
            invalid = result.isFailure
            result.getOrNull()?.let(save)
        }, invalid,
    ) {
        if (parent == null) {
            Choice(tr("Type", "Тип"), kind.label(), kinds.map { it.label() }) { kind = kinds[it] }
            Choice(tr("Account", "Счёт"), account?.name.orEmpty(), accounts.map { it.name }) { index ->
                account = accounts[index]
                if (target?.id == account?.id) target = null
            }
        } else {
            Text(account?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
        }

        Field(
            tr("Amount", "Сумма") + (account?.let { " (${it.currency})" } ?: ""), amount, 25,
            { amount = it }, if (kind == EntryKind.ADJUSTMENT) KeyboardType.Text else KeyboardType.Decimal,
        )
        if (kind == EntryKind.TRANSFER) {
            val targets = accounts.filter { it.id != account?.id }
            Choice(tr("To account", "На счёт"), target?.name ?: tr("Select", "Выбрать"), targets.map { it.name }) { target = targets[it] }
            if (crossCurrency) Field(
                tr("Received amount", "Полученная сумма") + " (${target?.currency})", received, 25,
                { received = it }, KeyboardType.Decimal,
            )
        }
        Field(tr("Date (YYYY-MM-DD)", "Дата (ГГГГ-ММ-ДД)"), date, 10, { date = it })
        if (parent == null) Field(tr("Category", "Категория"), category, 64, { category = it })
        Field(tr("Description", "Описание"), memo, 280, { memo = it })
        Field(tr("Tags, separated by commas", "Теги через запятую"), tags, 400, { tags = it })
    }
}
