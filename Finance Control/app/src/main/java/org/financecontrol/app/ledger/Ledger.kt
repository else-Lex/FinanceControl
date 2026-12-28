package org.financecontrol.app.ledger

import java.math.BigDecimal
import java.math.BigInteger
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Currency
import java.util.Locale
import java.util.UUID

const val MAX_MINOR = 1_000_000_000_000_000L
const val MAX_ENTRIES = 100_000
const val MAX_ACCOUNTS = 512

enum class AccountKind { CASH, DEBIT, CREDIT, BANK, SAVINGS, VIRTUAL, OTHER }
enum class EntryKind { INCOME, EXPENSE, TRANSFER, REFUND, ADJUSTMENT }

data class Account(
    val id: String,
    val name: String,
    val currency: String,
    val kind: AccountKind,
    val opening: Long = 0,
    val creditLimit: Long? = null,
    val archived: Boolean = false,
)

data class Entry(
    val id: String,
    val kind: EntryKind,
    val accountId: String,
    val amount: Long,
    val date: LocalDate,
    val memo: String = "",
    val category: String = "",
    val tags: Set<String> = emptySet(),
    val targetId: String? = null,
    val received: Long? = null,
    val refundOf: String? = null,
)

data class Budget(
    val id: String,
    val category: String,
    val currency: String,
    val starts: LocalDate,
    val ends: LocalDate,
    val limit: Long,
)

data class Goal(
    val id: String,
    val name: String,
    val currency: String,
    val target: Long,
    val due: LocalDate?,
)

data class Contribution(val id: String, val goalId: String, val amount: Long, val date: LocalDate)

data class Ledger(
    val accounts: List<Account> = emptyList(),
    val entries: List<Entry> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val contributions: List<Contribution> = emptyList(),
) {
    fun balances(): Map<String, BigInteger> {
        val amounts = accounts.associate { it.id to it.opening.toBigInteger() }.toMutableMap()
        for (entry in entries) {
            amounts.computeIfPresent(entry.accountId) { _, value -> value + entry.effect().toBigInteger() }
            val target = entry.targetId
            if (entry.kind == EntryKind.TRANSFER && target != null) {
                amounts.computeIfPresent(target) { _, value -> value + requireNotNull(entry.received).toBigInteger() }
            }
        }
        return amounts
    }

    fun budgetSpent(budget: Budget): BigInteger {
        val accountIds = accounts.filter { it.currency == budget.currency }.mapTo(hashSetOf()) { it.id }
        return entries.asSequence().filter {
            it.accountId in accountIds && it.date in budget.starts..budget.ends &&
                (budget.category.isEmpty() || it.category.equals(budget.category, ignoreCase = true))
        }.fold(BigInteger.ZERO) { amount, entry ->
            when (entry.kind) {
                EntryKind.EXPENSE -> amount + entry.amount.toBigInteger()
                EntryKind.REFUND -> amount - entry.amount.toBigInteger()
                else -> amount
            }
        }
    }

    fun month(month: YearMonth): Map<String, CashFlow> {
        val currencyById = accounts.associate { it.id to it.currency }
        val amounts = mutableMapOf<String, CashFlow>()
        for (entry in entries) {
            if (YearMonth.from(entry.date) != month) continue
            val code = currencyById[entry.accountId] ?: continue
            val flow = amounts[code] ?: CashFlow()
            val amount = entry.amount.toBigInteger()
            amounts[code] = when (entry.kind) {
                EntryKind.INCOME -> flow.copy(income = flow.income + amount)
                EntryKind.EXPENSE -> flow.copy(expenses = flow.expenses + amount)
                EntryKind.REFUND -> flow.copy(expenses = flow.expenses - amount)
                else -> continue
            }
        }
        return amounts
    }

    fun saved(goalId: String): BigInteger =
        contributions.asSequence().filter { it.goalId == goalId }
            .fold(BigInteger.ZERO) { total, contribution -> total + contribution.amount.toBigInteger() }
}

data class CashFlow(val income: BigInteger = BigInteger.ZERO, val expenses: BigInteger = BigInteger.ZERO)

fun Entry.effect(): Long = when (kind) {
    EntryKind.EXPENSE, EntryKind.TRANSFER -> -amount
    else -> amount
}

object Money {
    private val codes = Currency.getAvailableCurrencies().filter { it.defaultFractionDigits in 0..4 }
        .map(Currency::getCurrencyCode).sorted()

    fun currencies(): List<String> = codes

    fun currency(code: String): Currency {
        require(code in codes)
        return Currency.getInstance(code)
    }

    fun parse(text: String, currencyCode: String): Long {
        val value = text.trim()
        require(value.length in 1..25 && value.matches(Regex("[+-]?[0-9]+([.,][0-9]+)?")))
        val scale = currency(currencyCode).defaultFractionDigits
        return try {
            BigDecimal(value.replace(',', '.')).movePointRight(scale).longValueExact()
                .also { require(it in -MAX_MINOR..MAX_MINOR) }
        } catch (_: ArithmeticException) {
            throw IllegalArgumentException()
        }
    }

    fun input(minor: Long, code: String): String =
        BigDecimal.valueOf(minor, currency(code).defaultFractionDigits).toPlainString()

    fun format(minor: BigInteger, code: String, locale: Locale): String {
        val unit = currency(code)
        val formatter = NumberFormat.getCurrencyInstance(locale)
        formatter.currency = unit
        formatter.minimumFractionDigits = unit.defaultFractionDigits
        formatter.maximumFractionDigits = unit.defaultFractionDigits
        return formatter.format(BigDecimal(minor, unit.defaultFractionDigits))
    }
}

fun newId(): String = UUID.randomUUID().toString()

object LedgerRules {
    private val firstDate = LocalDate.of(1900, 1, 1)
    private val lastDate = LocalDate.of(2200, 12, 31)

    fun account(account: Account) {
        id(account.id)
        name(account.name)
        Money.currency(account.currency)
        require(account.opening in -MAX_MINOR..MAX_MINOR)
        val limit = account.creditLimit
        require(limit == null || account.kind == AccountKind.CREDIT && limit in 1..MAX_MINOR)
    }

    fun entry(entry: Entry, accounts: Map<String, Account>, original: Entry? = null) {
        id(entry.id)
        date(entry.date)
        require(entry.amount in -MAX_MINOR..MAX_MINOR && entry.amount != 0L)
        require(entry.kind == EntryKind.ADJUSTMENT || entry.amount > 0L)
        require(entry.memo.length <= 280 && entry.category.length <= 64)
        require(entry.tags.size <= 12 && entry.tags.all { it.isNotBlank() && it.length <= 32 })
        val source = requireNotNull(accounts[entry.accountId])
        if (entry.kind == EntryKind.TRANSFER) {
            val target = requireNotNull(accounts[entry.targetId])
            val received = requireNotNull(entry.received)
            require(target.id != source.id && received in 1..MAX_MINOR)
            require(source.currency != target.currency || received == entry.amount)
        } else {
            require(entry.targetId == null && entry.received == null)
        }
        if (entry.kind == EntryKind.REFUND) {
            val parent = requireNotNull(original)
            require(entry.refundOf == parent.id && parent.kind == EntryKind.EXPENSE)
            require(entry.accountId == parent.accountId && entry.date >= parent.date)
            require(entry.category == parent.category && entry.amount <= parent.amount)
        } else {
            require(entry.refundOf == null)
        }
    }

    fun budget(budget: Budget) {
        id(budget.id)
        Money.currency(budget.currency)
        date(budget.starts)
        date(budget.ends)
        require(budget.ends >= budget.starts && budget.category.length <= 64 && budget.limit in 1..MAX_MINOR)
    }

    fun goal(goal: Goal) {
        id(goal.id)
        name(goal.name)
        Money.currency(goal.currency)
        goal.due?.let(::date)
        require(goal.target in 1..MAX_MINOR)
    }

    fun contribution(contribution: Contribution) {
        id(contribution.id)
        id(contribution.goalId)
        date(contribution.date)
        require(contribution.amount in 1..MAX_MINOR)
    }

    fun snapshot(ledger: Ledger) {
        require(ledger.accounts.size <= MAX_ACCOUNTS)
        require(ledger.entries.size <= MAX_ENTRIES && ledger.contributions.size <= MAX_ENTRIES)
        require(ledger.budgets.size <= MAX_ENTRIES && ledger.goals.size <= MAX_ENTRIES)
        val accounts = ledger.accounts.associateBy { it.id }
        val entries = ledger.entries.associateBy { it.id }
        val goals = ledger.goals.associateBy { it.id }
        require(accounts.size == ledger.accounts.size && entries.size == ledger.entries.size)
        require(goals.size == ledger.goals.size)
        require(ledger.budgets.distinctBy { it.id }.size == ledger.budgets.size)
        require(ledger.contributions.distinctBy { it.id }.size == ledger.contributions.size)
        ledger.accounts.forEach(::account)
        ledger.budgets.forEach(::budget)
        ledger.goals.forEach(::goal)
        val refunded = mutableMapOf<String, BigInteger>()
        for (entry in ledger.entries) {
            val parent = entry.refundOf?.let(entries::get)
            entry(entry, accounts, parent)
            if (parent != null) {
                val total = refunded.getOrDefault(parent.id, BigInteger.ZERO) + entry.amount.toBigInteger()
                require(total <= parent.amount.toBigInteger())
                refunded[parent.id] = total
            }
        }
        ledger.contributions.forEach {
            contribution(it)
            require(it.goalId in goals)
        }
    }

    private fun id(value: String) {
        require(value.length == 36 && UUID.fromString(value).toString() == value)
    }

    private fun name(value: String) = require(value.isNotBlank() && value.length <= 64)

    private fun date(value: LocalDate) = require(value in firstDate..lastDate)
}
