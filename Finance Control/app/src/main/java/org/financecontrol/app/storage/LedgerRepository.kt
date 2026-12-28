package org.financecontrol.app.storage

import androidx.room.withTransaction
import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.Budget
import org.financecontrol.app.ledger.Contribution
import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.EntryKind
import org.financecontrol.app.ledger.Goal
import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.ledger.LedgerRules
import org.financecontrol.app.ledger.MAX_ACCOUNTS
import org.financecontrol.app.ledger.MAX_ENTRIES
import java.math.BigInteger

class LedgerRepository(private val db: LedgerDatabase) {
    private val dao = db.ledger()

    suspend fun snapshot(): Ledger = db.withTransaction {
        Ledger(
            dao.accounts().map(AccountRow::read), dao.entries().map(EntryRow::read),
            dao.budgets().map(BudgetRow::read), dao.goals().map(GoalRow::read),
            dao.contributions().map(ContributionRow::read),
        )
    }

    suspend fun save(account: Account) = db.withTransaction {
        LedgerRules.account(account)
        val accounts = dao.accounts()
        val previous = accounts.find { it.id == account.id }
        if (previous == null) require(accounts.size < MAX_ACCOUNTS)
        if (previous != null && previous.currency != account.currency) require(!dao.accountUsed(account.id))
        dao.upsertAccount(AccountRow.from(account))
    }

    suspend fun save(entry: Entry, isEdit: Boolean) = db.withTransaction {
        val accounts = dao.accounts().associate { it.id to it.read() }
        val existing = dao.entry(entry.id)?.read()
        if (entry == existing) return@withTransaction
        require(isEdit == (existing != null))
        if (existing == null) require(dao.entryCount() < MAX_ENTRIES)
        saveEntry(entry, existing, accounts)
    }

    private suspend fun saveEntry(entry: Entry, existing: Entry?, accounts: Map<String, Account>) {
        val parent = entry.refundOf?.let { dao.entry(it)?.read() }
        LedgerRules.entry(entry, accounts, parent)
        require(!requireNotNull(accounts[entry.accountId]).archived || existing?.accountId == entry.accountId)
        if (entry.targetId != null) {
            require(!requireNotNull(accounts[entry.targetId]).archived || existing?.targetId == entry.targetId)
        }

        val refunds = dao.refunds(entry.id).map(EntryRow::read)
        if (refunds.isNotEmpty()) {
            refunds.forEach { LedgerRules.entry(it, accounts, entry) }
            require(refunds.total() <= entry.amount.toBigInteger())
        }
        if (parent != null) {
            val siblings = dao.refunds(parent.id).map(EntryRow::read).filter { it.id != entry.id }
            require(siblings.total() + entry.amount.toBigInteger() <= parent.amount.toBigInteger())
        }
        dao.upsertEntry(EntryRow.from(entry))
    }

    suspend fun import(entries: List<Entry>): Int = db.withTransaction {
        val accounts = dao.accounts().associate { it.id to it.read() }
        val known = dao.entries().mapTo(hashSetOf()) { it.read().fingerprint() }
        var added = 0
        for (entry in entries) {
            require(entry.kind == EntryKind.INCOME || entry.kind == EntryKind.EXPENSE)
            if (!known.add(entry.fingerprint())) continue
            require(dao.entryCount() < MAX_ENTRIES && dao.entry(entry.id) == null)
            saveEntry(entry, null, accounts)
            added++
        }
        added
    }

    suspend fun deleteEntry(id: String) = db.withTransaction {
        require(dao.refunds(id).isEmpty())
        dao.deleteEntry(id)
    }

    suspend fun save(budget: Budget) = db.withTransaction {
        LedgerRules.budget(budget)
        val budgets = dao.budgets()
        require(budgets.size < MAX_ENTRIES || budgets.any { it.id == budget.id })
        dao.upsertBudget(BudgetRow.from(budget))
    }

    suspend fun save(goal: Goal) = db.withTransaction {
        LedgerRules.goal(goal)
        val goals = dao.goals()
        val previous = goals.find { it.id == goal.id }
        require(goals.size < MAX_ENTRIES || previous != null)
        if (previous != null) require(previous.currency == goal.currency)
        dao.upsertGoal(GoalRow.from(goal))
    }

    suspend fun contribute(contribution: Contribution) = db.withTransaction {
        LedgerRules.contribution(contribution)
        val prior = dao.contribution(contribution.id)?.read()
        if (prior == contribution) return@withTransaction
        require(prior == null && dao.contributionCount() < MAX_ENTRIES)
        dao.insertContribution(ContributionRow.from(contribution))
    }

    suspend fun deleteBudget(id: String) = dao.deleteBudget(id)
    suspend fun deleteContribution(id: String) = dao.deleteContribution(id)

    suspend fun deleteGoal(id: String) = db.withTransaction {
        dao.deleteContributionsForGoal(id)
        dao.deleteGoal(id)
    }

    suspend fun restore(ledger: Ledger) {
        LedgerRules.snapshot(ledger)
        db.withTransaction {
            dao.clearRefunds()
            dao.clearEntries()
            dao.clearAccounts()
            dao.clearBudgets()
            dao.clearContributions()
            dao.clearGoals()
            dao.insertAccounts(ledger.accounts.map(AccountRow::from))
            val (refunds, regular) = ledger.entries.partition { it.kind == EntryKind.REFUND }
            dao.insertEntries(regular.asReversed().map(EntryRow::from))
            dao.insertEntries(refunds.asReversed().map(EntryRow::from))
            dao.insertBudgets(ledger.budgets.asReversed().map(BudgetRow::from))
            dao.insertGoals(ledger.goals.map(GoalRow::from))
            dao.insertContributions(ledger.contributions.asReversed().map(ContributionRow::from))
        }
    }

    private fun List<Entry>.total() = fold(BigInteger.ZERO) { sum, entry -> sum + entry.amount.toBigInteger() }
}
