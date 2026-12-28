package org.financecontrol.app.storage

import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.EntryKind
import java.time.LocalDate

data class ImportFingerprint(
    val accountId: String, val kind: EntryKind, val date: LocalDate, val amount: Long, val memo: String,
)

fun Entry.fingerprint() = ImportFingerprint(accountId, kind, date, amount, memo.trim())
