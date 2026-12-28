package org.financecontrol.app.storage

import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.EntryKind
import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.ledger.LedgerRules
import org.financecontrol.app.ledger.Money
import org.financecontrol.app.ledger.newId
import java.io.InputStream
import java.io.Writer
import java.time.LocalDate
import java.util.Locale

data class CsvPreview(val entries: List<Entry>, val duplicates: Int)

object CsvLedger {
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_ROWS = 5_000
    private val expected = listOf("date", "type", "amount", "description", "category")

    fun preview(input: InputStream, account: Account, previous: List<Entry>): CsvPreview {
        require(!account.archived)
        val bytes = input.readUpTo(MAX_BYTES + 1)
        require(bytes.size <= MAX_BYTES)
        val rows = parse(bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF"))
        require(rows.isNotEmpty() && rows.first().map { it.trim().lowercase(Locale.ROOT) } == expected)
        val seen = previous.mapTo(hashSetOf()) { it.fingerprint() }
        var duplicates = 0
        val entries = buildList {
            for (row in rows.drop(1)) {
                if (row.size == 1 && row.first().isBlank()) continue
                require(row.size == expected.size)
                val kind = EntryKind.valueOf(row[1].trim().uppercase(Locale.ROOT))
                require(kind == EntryKind.INCOME || kind == EntryKind.EXPENSE)
                val entry = Entry(
                    newId(), kind, account.id, Money.parse(row[2], account.currency),
                    LocalDate.parse(row[0].trim()), row[3].trim(), row[4].trim(),
                )
                LedgerRules.entry(entry, mapOf(account.id to account))
                if (seen.add(entry.fingerprint())) add(entry) else duplicates++
            }
        }
        return CsvPreview(entries, duplicates)
    }

    fun export(ledger: Ledger, output: Writer) {
        val accounts = ledger.accounts.associateBy { it.id }
        output.appendLine("date,type,amount,currency,account,description,category,tags,target_account,received,target_currency,refund_of")
        for (entry in ledger.entries) {
            val account = accounts.getValue(entry.accountId)
            val target = entry.targetId?.let(accounts::get)
            val values = listOf(
                entry.date.toString(), entry.kind.name, Money.input(entry.amount, account.currency),
                account.currency, spreadsheetText(account.name), spreadsheetText(entry.memo), spreadsheetText(entry.category),
                spreadsheetText(entry.tags.sorted().joinToString(", ")), spreadsheetText(target?.name.orEmpty()),
                if (target != null) Money.input(requireNotNull(entry.received), target.currency) else "",
                target?.currency.orEmpty(), entry.refundOf.orEmpty(),
            )
            output.appendLine(values.joinToString(",") { value -> "\"" + value.replace("\"", "\"\"") + "\"" })
        }
        output.flush()
    }

    private fun spreadsheetText(value: String): String {
        val start = value.trimStart().firstOrNull()
        return if (value.startsWith('\r') || value.startsWith('\n') || value.startsWith('\t') ||
            start in listOf('=', '+', '-', '@', '＝', '＋', '－', '＠')
        ) "'$value" else value
    }

    private fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var closed = false
        var index = 0

        fun endField() {
            require(row.size < expected.size)
            row += field.toString()
            field.clear()
            closed = false
        }

        fun endRecord() {
            endField()
            require(rows.size <= MAX_ROWS)
            rows += row
            row = mutableListOf()
        }

        while (index < text.length) {
            val char = text[index++]
            if (quoted) {
                if (char != '"') {
                    field.append(char)
                } else if (index < text.length && text[index] == '"') {
                    index++
                    field.append('"')
                } else {
                    quoted = false
                    closed = true
                }
            } else {
                when (char) {
                    ',' -> endField()
                    '\n' -> endRecord()
                    '\r' -> {
                        if (index < text.length && text[index] == '\n') index++
                        endRecord()
                    }
                    '"' -> {
                        require(field.isEmpty() && !closed)
                        quoted = true
                    }
                    else -> {
                        require(!closed)
                        field.append(char)
                    }
                }
            }
            require(field.length <= 1_024)
        }
        require(!quoted)
        if (field.isNotEmpty() || row.isNotEmpty() || closed) endRecord()
        return rows
    }
}
