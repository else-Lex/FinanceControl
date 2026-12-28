package org.financecontrol.app.storage

import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.AccountKind
import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.ledger.newId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

class CsvLedgerTest {
    private val account = Account(newId(), "+Demo", "USD", AccountKind.CASH)
    private val header = "date,type,amount,description,category\r\n"

    @Test fun previewReportsDuplicateQuotedAndUnicodeRows() {
        val line = "2026-12-28,EXPENSE,12.40,\"Кофе, обед\",Food\r\n"
        val preview = CsvLedger.preview(("\uFEFF" + header + line + line).byteInputStream(), account, emptyList())
        assertEquals(1, preview.duplicates)
        assertEquals("Кофе, обед", preview.entries.single().memo)
        assertEquals(1240L, preview.entries.single().amount)
        val reimport = CsvLedger.preview((header + line).byteInputStream(), account, preview.entries)
        assertEquals(1, reimport.duplicates)
        assertTrue(reimport.entries.isEmpty())
    }

    @Test fun malformedCsvCannotPartiallyImport() {
        assertThrows(IllegalArgumentException::class.java) {
            CsvLedger.preview((header + "2026-12-28,INCOME,1,\"unclosed,category").byteInputStream(), account, emptyList())
        }
    }

    @Test fun exportedTextCellsCannotStartWithAFormula() {
        val entries = CsvLedger.preview((header + "2026-12-28,INCOME,1,=1+1,Work").byteInputStream(), account, emptyList()).entries
        val output = StringWriter()
        CsvLedger.export(Ledger(listOf(account), entries), output)
        assertTrue(output.toString().contains("\"'+Demo\",\"'=1+1\""))
    }
}
