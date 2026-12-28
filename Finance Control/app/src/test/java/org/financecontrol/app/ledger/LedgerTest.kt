package org.financecontrol.app.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerTest {
    private val date = LocalDate.of(2026, 12, 28)
    private val cash = Account(newId(), "Wallet", "USD", AccountKind.CASH, 25_000)
    private val bank = Account(newId(), "Bank", "USD", AccountKind.BANK, 0)

    @Test fun exactMoneyUsesCurrencyScale() {
        assertEquals(102L, Money.parse("1,02", "USD"))
        assertEquals(103L, Money.parse("103", "JPY"))
        assertEquals(103L, Money.parse("0.103", "KWD"))
        assertEquals(-10L, Money.parse("-0.10", "USD"))
        assertThrows(IllegalArgumentException::class.java) { Money.parse("1.234", "USD") }
        assertThrows(IllegalArgumentException::class.java) { Money.parse("1,000.50", "USD") }
        assertThrows(IllegalArgumentException::class.java) { Money.parse("1e3", "USD") }
        assertThrows(IllegalArgumentException::class.java) { Money.parse("99999999999999999999", "USD") }
    }

    @Test fun transferUsesOneRecordAndPreservesSameCurrencyTotal() {
        val transfer = Entry(newId(), EntryKind.TRANSFER, cash.id, 1000, date, targetId = bank.id, received = 1000)
        val ledger = Ledger(listOf(cash, bank), listOf(transfer))
        LedgerRules.snapshot(ledger)
        assertEquals(24_000L.toBigInteger(), ledger.balances().getValue(cash.id))
        assertEquals(1_000L.toBigInteger(), ledger.balances().getValue(bank.id))
        assertEquals(emptyMap<String, CashFlow>(), ledger.month(YearMonth.from(date)))
        assertThrows(IllegalArgumentException::class.java) {
            LedgerRules.snapshot(ledger.copy(entries = listOf(transfer.copy(received = 900))))
        }
    }

    @Test fun currencyConversionUsesExplicitPostedAmount() {
        val yen = bank.copy(currency = "JPY")
        val transfer = Entry(newId(), EntryKind.TRANSFER, cash.id, 1000, date, targetId = yen.id, received = 1500)
        val ledger = Ledger(listOf(cash, yen), listOf(transfer))
        LedgerRules.snapshot(ledger)
        assertEquals(24_000L.toBigInteger(), ledger.balances().getValue(cash.id))
        assertEquals(1_500L.toBigInteger(), ledger.balances().getValue(yen.id))
    }

    @Test fun refundUpdatesBudgetAndCannotExceedOriginal() {
        val expense = Entry(newId(), EntryKind.EXPENSE, cash.id, 3000, date, category = "Food")
        val refund = Entry(newId(), EntryKind.REFUND, cash.id, 700, date, category = "Food", refundOf = expense.id)
        val budget = Budget(newId(), "Food", "USD", date.minusDays(3), date.plusDays(3), 5000)
        val ledger = Ledger(listOf(cash), listOf(expense, refund), listOf(budget))
        LedgerRules.snapshot(ledger)
        assertEquals(2300L.toBigInteger(), ledger.budgetSpent(budget))
        assertEquals(22_700L.toBigInteger(), ledger.balances().getValue(cash.id))
        val second = refund.copy(id = newId(), amount = 2301)
        assertThrows(IllegalArgumentException::class.java) { LedgerRules.snapshot(ledger.copy(entries = ledger.entries + second)) }
    }

    @Test fun sameIdentifierCannotRepresentTwoEntries() {
        val expense = Entry(newId(), EntryKind.EXPENSE, cash.id, 1000, date)
        assertThrows(IllegalArgumentException::class.java) {
            LedgerRules.snapshot(Ledger(listOf(cash), listOf(expense, expense.copy(amount = 3))))
        }
    }
}
