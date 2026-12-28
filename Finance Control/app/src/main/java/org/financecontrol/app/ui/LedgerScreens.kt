package org.financecontrol.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.AccountKind
import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.EntryKind
import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.ledger.effect
import java.math.BigInteger
import java.time.YearMonth
import java.time.format.DateTimeFormatter

val pagePadding = PaddingValues(start = 22.dp, top = 24.dp, end = 22.dp, bottom = 106.dp)

@Composable
fun preferredCurrency(ledger: Ledger): String = ledger.accounts.firstOrNull()?.currency ?: tr("USD", "RUB")

@Composable
fun Overview(ledger: Ledger, openHistory: () -> Unit, details: (Entry) -> Unit) {
    val balances = remember(ledger) { ledger.balances() }
    val amounts = remember(ledger) {
        ledger.accounts.groupBy { it.currency }.toSortedMap().mapValues { (_, accounts) ->
            accounts.fold(BigInteger.ZERO) { total, account -> total + balances.getValue(account.id) }
        }
    }
    val month = YearMonth.now()
    var monthOffset by rememberSaveable { mutableLongStateOf(0L) }
    val selected = month.plusMonths(monthOffset)
    val flows = remember(ledger, selected) { ledger.month(selected) }
    val previous = remember(ledger, selected) { ledger.month(selected.minusMonths(1)) }
    val locale = LocalConfiguration.current.locales[0]
    val date = selected.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(15.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(9.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                Text("Finance Control", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(13.dp))
            Heading(tr("Overview", "Обзор"))
        }
        item {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Forest),
            ) {
                Column(Modifier.padding(horizontal = 23.dp, vertical = 23.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Total balance", "Общий баланс"), color = Color(0xFFD4E5DC), style = MaterialTheme.typography.titleMedium)
                    if (amounts.isEmpty()) {
                        Text("—", color = Lime, style = MaterialTheme.typography.headlineLarge)
                        Text(tr("Add an account to see your balance.", "Добавьте счёт, чтобы увидеть баланс."), color = Color(0xFFD4E5DC))
                    } else {
                        amounts.forEach { (currency, balance) ->
                            Text(money(balance, currency), color = Lime, style = MaterialTheme.typography.headlineLarge)
                        }
                        val active = ledger.accounts.count { !it.archived }
                        Text(tr("Active accounts: $active", "Активных счетов: $active"), color = Color(0xFFD4E5DC))
                    }
                }
            }
        }
        item {
            Panel {
                Text(tr("Cash flow", "Движение денег"), style = MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { monthOffset-- }, enabled = monthOffset > -120) { Text(tr("Earlier", "Назад")) }
                    Text(date, style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { monthOffset++ }, enabled = monthOffset < 0) { Text(tr("Later", "Далее")) }
                }
                if (flows.isEmpty()) {
                    Text(tr("No income or expenses for this period.", "В этом периоде нет доходов и расходов."))
                }
                val maximum = flows.values.maxOfOrNull { maxOf(it.income.abs(), it.expenses.abs()) } ?: BigInteger.ZERO
                flows.toSortedMap().forEach { (currency, flow) ->
                    val prior = previous[currency]
                    ValueLine(tr("Income", "Доходы"), money(flow.income, currency))
                    Meter(flow.income.abs(), maximum, MaterialTheme.colorScheme.primary)
                    ValueLine(tr("Net expenses", "Расходы за вычетом возвратов"), money(flow.expenses, currency))
                    Meter(flow.expenses.abs(), maximum, MaterialTheme.colorScheme.tertiary)
                    if (prior != null) {
                        ValueLine(tr("Expense change vs prior month", "Изменение расходов к прошлому месяцу"), money(flow.expenses - prior.expenses, currency))
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Recent activity", "Последние операции"), style = MaterialTheme.typography.titleLarge)
                if (ledger.entries.isNotEmpty()) TextButton(openHistory) { Text(tr("View all", "Смотреть все")) }
            }
        }
        if (ledger.entries.isEmpty()) {
            item { Panel { Text(tr("Your transactions will appear here.", "Здесь появятся ваши операции.")) } }
        }
        items(ledger.entries.take(5), key = { it.id }) { EntryTile(it, ledger, details) }
    }
}

@Composable
fun Meter(value: BigInteger, maximum: BigInteger, color: Color) {
    val fraction = if (maximum.signum() == 0) 0f else (value.toDouble() / maximum.toDouble()).toFloat().coerceIn(0f, 1f)
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxWidth().height(9.dp)) {
        val rounding = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = rounding)
        if (fraction > 0) drawRoundRect(color, Offset.Zero, Size(size.width * fraction, size.height), rounding)
    }
}

@Composable
fun ActivityScreen(ledger: Ledger, details: (Entry) -> Unit) {
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<EntryKind?>(null) }
    var newest by remember { mutableStateOf(true) }
    val accounts = remember(ledger.accounts) { ledger.accounts.associateBy { it.id } }
    val filtered = remember(query, kind, newest, ledger) {
        val term = query.trim()
        val rows = ledger.entries.filter { entry ->
            (kind == null || kind == entry.kind) &&
                (term.isEmpty() || sequenceOf(entry.memo, entry.category, entry.date.toString(), accounts[entry.accountId]?.name.orEmpty())
                    .plus(entry.tags.asSequence()).any { it.contains(term, ignoreCase = true) })
        }
        if (newest) rows else rows.asReversed()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item { Heading(tr("Activity", "Операции")) }
        item {
            OutlinedTextField(
                query, { query = it.take(100) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(tr("Search activity", "Поиск операций")) },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    val all = tr("All types", "Все типы")
                    val descriptions = listOf(all) + EntryKind.entries.map { it.label() }
                    Choice(tr("Type", "Тип"), descriptions[(kind?.ordinal ?: -1) + 1], descriptions) { index ->
                        kind = EntryKind.entries.getOrNull(index - 1)
                    }
                }
                FilterChip(newest, { newest = !newest }, label = { Text(if (newest) tr("Newest", "Новые") else tr("Oldest", "Старые")) })
            }
        }
        if (filtered.isEmpty()) item { Panel { Text(tr("No matching transactions.", "Подходящих операций нет.")) } }
        items(filtered, key = { it.id }) { EntryTile(it, ledger, details) }
    }
}

@Composable
fun EntryTile(entry: Entry, ledger: Ledger, details: (Entry) -> Unit) {
    val account = ledger.accounts.find { it.id == entry.accountId } ?: return
    val glyph = when (entry.kind) {
        EntryKind.INCOME -> "+"
        EntryKind.EXPENSE -> "−"
        EntryKind.TRANSFER -> "↔"
        EntryKind.REFUND -> "↶"
        EntryKind.ADJUSTMENT -> "±"
    }
    val effect = entry.effect()
    Panel(Modifier.clickable { details(entry) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Box(
                Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) { Text(glyph, color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleLarge) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(entry.memo.ifBlank { entry.category.ifBlank { entry.kind.label() } }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(displayDate(entry.date) + " · " + account.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(money(effect.toBigInteger(), account.currency), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun AccountsScreen(ledger: Ledger, edit: (Account) -> Unit) {
    val balances = remember(ledger) { ledger.balances() }
    var archived by remember { mutableStateOf(false) }
    val visible = ledger.accounts.filter { it.archived == archived }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Heading(tr("Accounts", "Счета"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!archived, { archived = false }, label = { Text(tr("Active", "Активные")) })
                FilterChip(archived, { archived = true }, label = { Text(tr("Archived", "Архив")) })
            }
        }
        if (visible.isEmpty()) item { Panel { Text(tr("No accounts here yet.", "Здесь пока нет счетов.")) } }
        items(visible, key = { it.id }) { account ->
            val balance = balances.getValue(account.id)
            Panel(Modifier.clickable { edit(account) }) {
                Text(account.kind.label() + " · " + account.currency, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(account.name, style = MaterialTheme.typography.titleLarge)
                Text(money(balance, account.currency), style = MaterialTheme.typography.headlineMedium)
                if (account.kind == AccountKind.CREDIT) {
                    HorizontalDivider()
                    ValueLine(tr("Own funds", "Собственные средства"), money(balance.max(BigInteger.ZERO), account.currency))
                    ValueLine(tr("Borrowed", "Заёмные средства"), money(balance.min(BigInteger.ZERO).abs(), account.currency))
                    account.creditLimit?.let {
                        ValueLine(tr("Credit limit", "Кредитный лимит"), money(it.toBigInteger(), account.currency))
                    }
                }
            }
        }
    }
}

@Composable
fun EntryDetails(ledger: Ledger, entry: Entry, busy: Boolean, close: () -> Unit, edit: () -> Unit, refund: () -> Unit, delete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    val account = ledger.accounts.find { it.id == entry.accountId } ?: return
    val refunds = ledger.entries.filter { it.refundOf == entry.id }
    val refunded = refunds.fold(BigInteger.ZERO) { total, item -> total + item.amount.toBigInteger() }
    if (confirmDelete) {
        Confirm(tr("Delete transaction?", "Удалить операцию?"), close = { confirmDelete = false }, action = delete, busy = busy)
    } else {
        AlertDialog(
            onDismissRequest = close,
            title = { Text(entry.kind.label()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ValueLine(account.name, money(entry.effect().toBigInteger(), account.currency))
                    entry.targetId?.let { targetId ->
                        ledger.accounts.find { it.id == targetId }?.let {
                            ValueLine(it.name, money(requireNotNull(entry.received).toBigInteger(), it.currency))
                        }
                    }
                    Text(displayDate(entry.date))
                    if (entry.category.isNotEmpty()) Text(entry.category)
                    if (entry.memo.isNotEmpty()) Text(entry.memo)
                    if (entry.tags.isNotEmpty()) Text(entry.tags.sorted().joinToString(", "))
                    if (refunds.isNotEmpty()) ValueLine(tr("Refunded", "Возвращено"), money(refunded, account.currency))
                    if (entry.kind == EntryKind.EXPENSE && refunded < entry.amount.toBigInteger() && !account.archived) {
                        AssistChip(refund, label = { Text(tr("Record refund", "Оформить возврат")) }, enabled = !busy)
                    }
                    if (refunds.isEmpty()) TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                        Text(tr("Delete", "Удалить"), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = { TextButton(close) { Text(tr("Close", "Закрыть")) } },
            confirmButton = { TextButton(edit, enabled = !busy) { Text(tr("Edit", "Изменить")) } },
        )
    }
}
