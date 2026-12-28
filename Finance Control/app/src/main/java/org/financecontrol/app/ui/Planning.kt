package org.financecontrol.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.financecontrol.app.ledger.Budget
import org.financecontrol.app.ledger.Contribution
import org.financecontrol.app.ledger.Goal
import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.ledger.LedgerRules
import org.financecontrol.app.ledger.Money
import org.financecontrol.app.ledger.newId
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

@Composable
fun PlanScreen(ledger: Ledger, budget: (Budget?) -> Unit, goal: (Goal?) -> Unit, contribute: (Goal) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Heading(tr("Plan", "План")) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Budgets", "Бюджеты"), style = MaterialTheme.typography.titleLarge)
                TextButton({ budget(null) }) { Text(tr("Add budget", "Добавить бюджет")) }
            }
        }
        if (ledger.budgets.isEmpty()) item {
            Panel { Text(tr("Set a spending limit for a category or for all expenses in a currency.", "Установите лимит по категории или на все расходы в одной валюте.")) }
        }
        items(ledger.budgets, key = { "budget:${it.id}" }) { item ->
            val spent = remember(ledger, item) { ledger.budgetSpent(item) }
            val limit = item.limit.toBigInteger()
            Panel(Modifier.clickable { budget(item) }) {
                Text(item.category.ifBlank { tr("All expenses", "Все расходы") }, style = MaterialTheme.typography.titleMedium)
                Text(displayDate(item.starts) + " – " + displayDate(item.ends), color = MaterialTheme.colorScheme.onSurfaceVariant)
                ValueLine(tr("Spent", "Потрачено"), money(spent, item.currency))
                ValueLine(tr("Limit", "Лимит"), money(limit, item.currency))
                Meter(spent.max(BigInteger.ZERO), limit, if (spent > limit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                if (spent > limit) Text(tr("Limit exceeded", "Лимит превышен"), color = MaterialTheme.colorScheme.error)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Savings goals", "Цели накопления"), style = MaterialTheme.typography.titleLarge)
                TextButton({ goal(null) }) { Text(tr("Add goal", "Добавить цель")) }
            }
        }
        if (ledger.goals.isEmpty()) item {
            Panel { Text(tr("Set a target and track contributions over time.", "Укажите целевую сумму и отслеживайте пополнения.")) }
        }
        items(ledger.goals, key = { "goal:${it.id}" }) { item ->
            val saved = remember(ledger, item) { ledger.saved(item.id) }
            Panel {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                item.due?.let { Text(tr("Due", "К сроку") + " · " + displayDate(it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                ValueLine(tr("Saved", "Накоплено"), money(saved, item.currency))
                ValueLine(tr("Target", "Цель"), money(item.target.toBigInteger(), item.currency))
                Meter(saved, item.target.toBigInteger(), MaterialTheme.colorScheme.primary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ goal(item) }) { Text(tr("Edit", "Изменить")) }
                    Button({ contribute(item) }) { Text(tr("Contributions", "Пополнения")) }
                }
            }
        }
    }
}

@Composable
fun BudgetEditor(
    original: Budget?, defaultCode: String, busy: Boolean, close: () -> Unit, save: (Budget) -> Unit, delete: (Budget) -> Unit,
) {
    val id = remember { original?.id ?: newId() }
    val month = YearMonth.now()
    var category by remember { mutableStateOf(original?.category.orEmpty()) }
    var currency by remember { mutableStateOf(original?.currency ?: defaultCode) }
    var limit by remember { mutableStateOf(original?.let { Money.input(it.limit, it.currency) }.orEmpty()) }
    var start by remember { mutableStateOf((original?.starts ?: month.atDay(1)).toString()) }
    var end by remember { mutableStateOf((original?.ends ?: month.atEndOfMonth()).toString()) }
    var error by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    if (confirm && original != null) {
        Confirm(tr("Delete budget?", "Удалить бюджет?"), { confirm = false }, { delete(original) }, busy)
        return
    }

    FormDialog(tr("Spending limit", "Лимит расходов"), busy, close, {
        val result = runCatching {
            val code = currency.trim().uppercase(Locale.ROOT)
            Budget(id, category.trim(), code, LocalDate.parse(start), LocalDate.parse(end), Money.parse(limit, code))
                .also(LedgerRules::budget)
        }
        error = result.isFailure
        result.getOrNull()?.let(save)
    }, error) {
        Field(tr("Category (optional)", "Категория (необязательно)"), category, 64, { category = it })
        Field(tr("Currency code (ISO)", "Код валюты (ISO)"), currency, 3, { currency = it })
        Field(tr("Limit", "Лимит"), limit, 25, { limit = it }, KeyboardType.Decimal)
        Field(tr("Start (YYYY-MM-DD)", "Начало (ГГГГ-ММ-ДД)"), start, 10, { start = it })
        Field(tr("End (YYYY-MM-DD)", "Конец (ГГГГ-ММ-ДД)"), end, 10, { end = it })
        if (original != null) DeleteLink(busy) { confirm = true }
    }
}

@Composable
fun GoalEditor(
    original: Goal?, defaultCode: String, busy: Boolean, close: () -> Unit, save: (Goal) -> Unit, delete: (Goal) -> Unit,
) {
    val id = remember { original?.id ?: newId() }
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var currency by remember { mutableStateOf(original?.currency ?: defaultCode) }
    var target by remember { mutableStateOf(original?.let { Money.input(it.target, it.currency) }.orEmpty()) }
    var due by remember { mutableStateOf(original?.due?.toString().orEmpty()) }
    var error by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    if (confirm && original != null) {
        Confirm(tr("Delete goal and its contributions?", "Удалить цель и её пополнения?"), { confirm = false }, { delete(original) }, busy)
        return
    }

    FormDialog(tr("Savings goal", "Цель накопления"), busy, close, {
        val result = runCatching {
            val code = currency.trim().uppercase(Locale.ROOT)
            Goal(id, name.trim(), code, Money.parse(target, code), due.takeIf(String::isNotBlank)?.let(LocalDate::parse))
                .also(LedgerRules::goal)
        }
        error = result.isFailure
        result.getOrNull()?.let(save)
    }, error) {
        Field(tr("Name", "Название"), name, 64, { name = it })
        if (original == null) Field(tr("Currency code (ISO)", "Код валюты (ISO)"), currency, 3, { currency = it })
        Field(tr("Target amount", "Целевая сумма"), target, 25, { target = it }, KeyboardType.Decimal)
        Field(tr("Due date (YYYY-MM-DD)", "Срок (ГГГГ-ММ-ДД)"), due, 10, { due = it })
        if (original != null) DeleteLink(busy) { confirm = true }
    }
}

@Composable
fun ContributionEditor(
    goal: Goal, previous: List<Contribution>, busy: Boolean, close: () -> Unit,
    save: (Contribution) -> Unit, delete: (Contribution) -> Unit,
) {
    val id = remember { newId() }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var amount by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Contribution?>(null) }
    selected?.let { item ->
        Confirm(tr("Delete contribution?", "Удалить пополнение?"), { selected = null }, { delete(item) }, busy)
        return
    }
    FormDialog(goal.name, busy, close, {
        val result = runCatching {
            Contribution(id, goal.id, Money.parse(amount, goal.currency), LocalDate.parse(date))
                .also(LedgerRules::contribution)
        }
        error = result.isFailure
        result.getOrNull()?.let(save)
    }, error) {
        Field(tr("Contribution", "Пополнение") + " (${goal.currency})", amount, 25, { amount = it }, KeyboardType.Decimal)
        Field(tr("Date (YYYY-MM-DD)", "Дата (ГГГГ-ММ-ДД)"), date, 10, { date = it })
        if (previous.isNotEmpty()) Text(tr("Contribution history", "История пополнений"), style = MaterialTheme.typography.titleMedium)
        for (entry in previous) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(displayDate(entry.date) + " · " + money(entry.amount.toBigInteger(), goal.currency), Modifier.weight(1f))
                DeleteLink(busy) { selected = entry }
            }
        }
    }
}

@Composable
private fun DeleteLink(busy: Boolean, delete: () -> Unit) {
    TextButton(delete, enabled = !busy) { Text(tr("Delete", "Удалить"), color = MaterialTheme.colorScheme.error) }
}
