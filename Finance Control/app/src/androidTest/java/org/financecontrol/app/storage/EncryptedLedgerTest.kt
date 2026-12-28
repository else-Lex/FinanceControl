package org.financecontrol.app.storage

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.AccountKind
import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.EntryKind
import org.financecontrol.app.ledger.newId
import org.financecontrol.app.security.Backup
import org.financecontrol.app.security.DatabaseSession
import org.financecontrol.app.security.openEncryptedDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class EncryptedLedgerTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val date = LocalDate.of(2026, 12, 28)

    @Test fun databaseIsEncryptedAndReopensWithoutDuplicatingTransfers() = runBlocking {
        val source = Account(newId(), "Synthetic Wallet", "USD", AccountKind.CASH, opening = 9900)
        val target = Account(newId(), "Synthetic Savings", "USD", AccountKind.SAVINGS)
        val name = "test-${newId()}.db"
        val secret = "test-only-${newId()}".encodeToByteArray()
        try {
            val transfer = Entry(newId(), EntryKind.TRANSFER, source.id, 3150, date, targetId = target.id, received = 3150)
            testDatabase(name, secret.copyOf()).use {
                val repository = LedgerRepository(it.database)
                repository.save(source)
                repository.save(target)
                repository.save(transfer, false)
                repository.save(transfer, false)
                val ledger = repository.snapshot()
                assertEquals(1, ledger.entries.size)
                assertEquals(6750L.toBigInteger(), ledger.balances().getValue(source.id))
                assertEquals(3150L.toBigInteger(), ledger.balances().getValue(target.id))
            }
            val file = context.getDatabasePath(name)
            assertFalse(file.inputStream().use { it.readUpTo(16) }.decodeToString().startsWith("SQLite format"))
            testDatabase(name, secret.copyOf()).use {
                assertEquals(transfer, LedgerRepository(it.database).snapshot().entries.single())
            }
        } finally {
            secret.fill(0)
            context.deleteDatabase(name)
        }
    }

    @Test fun backupRejectsTamperingAndRestoreKeepsRelations() = runBlocking {
        val account = Account(newId(), "Synthetic Wallet", "JPY", AccountKind.CASH)
        val name = "test-${newId()}.db"
        val password = "synthetic test backup password".toCharArray()
        try {
            testDatabase(name, ByteArray(32) { (it + 1).toByte() }).use {
                val repository = LedgerRepository(it.database)
                repository.save(account)
                val expense = Entry(newId(), EntryKind.EXPENSE, account.id, 100, date)
                val refund = Entry(newId(), EntryKind.REFUND, account.id, 30, date, refundOf = expense.id)
                repository.save(expense, false)
                repository.save(refund, false)
                val snapshot = repository.snapshot()
                val output = ByteArrayOutputStream()
                Backup.write(snapshot, password, output)
                val encrypted = output.toByteArray()
                val restored = Backup.read(encrypted.inputStream(), password)
                assertEquals(snapshot, restored)
                encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()
                assertThrows(Exception::class.java) { Backup.read(encrypted.inputStream(), password) }
                repository.restore(restored)
                assertEquals(70L.toBigInteger().negate(), repository.snapshot().balances().getValue(account.id))
                val badRefund = refund.copy(id = newId(), amount = 71)
                val outcome = runCatching { repository.save(badRefund, false) }
                assertTrue(outcome.isFailure)
                assertEquals(2, repository.snapshot().entries.size)
            }
        } finally {
            password.fill('\u0000')
            context.deleteDatabase(name)
        }
    }

    private fun testDatabase(name: String, key: ByteArray) = DatabaseSession(openEncryptedDatabase(context, name, key), key)
}
