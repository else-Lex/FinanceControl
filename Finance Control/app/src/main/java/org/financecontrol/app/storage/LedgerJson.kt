package org.financecontrol.app.storage

import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.AccountKind
import org.financecontrol.app.ledger.Budget
import org.financecontrol.app.ledger.Contribution
import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.EntryKind
import org.financecontrol.app.ledger.Goal
import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.ledger.LedgerRules
import org.financecontrol.app.ledger.MAX_ACCOUNTS
import org.financecontrol.app.ledger.MAX_ENTRIES
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

internal object LedgerJson {
    fun encode(ledger: Ledger): ByteArray = JSONObject().apply {
        put("version", 1)
        put("accounts", JSONArray(ledger.accounts.map { a ->
            JSONObject().put("id", a.id).put("name", a.name).put("currency", a.currency)
                .put("kind", a.kind.name).put("opening", a.opening.toString())
                .put("creditLimit", a.creditLimit?.toString()).put("archived", a.archived)
        }))
        put("entries", JSONArray(ledger.entries.map { e ->
            JSONObject().put("id", e.id).put("kind", e.kind.name).put("account", e.accountId)
                .put("amount", e.amount.toString()).put("date", e.date.toString())
                .put("memo", e.memo).put("category", e.category).put("tags", JSONArray(e.tags.sorted()))
                .put("target", e.targetId).put("received", e.received?.toString()).put("refundOf", e.refundOf)
        }))
        put("budgets", JSONArray(ledger.budgets.map { b ->
            JSONObject().put("id", b.id).put("category", b.category).put("currency", b.currency)
                .put("starts", b.starts.toString()).put("ends", b.ends.toString()).put("limit", b.limit.toString())
        }))
        put("goals", JSONArray(ledger.goals.map { g ->
            JSONObject().put("id", g.id).put("name", g.name).put("currency", g.currency)
                .put("target", g.target.toString()).put("due", g.due?.toString())
        }))
        put("contributions", JSONArray(ledger.contributions.map { c ->
            JSONObject().put("id", c.id).put("goal", c.goalId).put("amount", c.amount.toString())
                .put("date", c.date.toString())
        }))
    }.toString().encodeToByteArray()

    fun decode(bytes: ByteArray): Ledger {
        val text = bytes.decodeToString(throwOnInvalidSequence = true)
        requireShallowJson(text)
        val root = JSONObject(text)
        require(root.getInt("version") == 1)
        val ledger = Ledger(
            accounts = root.objects("accounts", MAX_ACCOUNTS) {
                Account(
                    getString("id"), getString("name"), getString("currency"), AccountKind.valueOf(getString("kind")),
                    getString("opening").toLong(), optional("creditLimit")?.toLong(), getBoolean("archived"),
                )
            },
            entries = root.objects("entries", MAX_ENTRIES) {
                val tags = getJSONArray("tags")
                require(tags.length() <= 12)
                Entry(
                    getString("id"), EntryKind.valueOf(getString("kind")), getString("account"),
                    getString("amount").toLong(), LocalDate.parse(getString("date")), getString("memo"),
                    getString("category"), (0 until tags.length()).mapTo(linkedSetOf(), tags::getString),
                    optional("target"), optional("received")?.toLong(), optional("refundOf"),
                )
            },
            budgets = root.objects("budgets", MAX_ENTRIES) {
                Budget(
                    getString("id"), getString("category"), getString("currency"),
                    LocalDate.parse(getString("starts")), LocalDate.parse(getString("ends")),
                    getString("limit").toLong(),
                )
            },
            goals = root.objects("goals", MAX_ENTRIES) {
                Goal(
                    getString("id"), getString("name"), getString("currency"),
                    getString("target").toLong(), optional("due")?.let(LocalDate::parse),
                )
            },
            contributions = root.objects("contributions", MAX_ENTRIES) {
                Contribution(
                    getString("id"), getString("goal"), getString("amount").toLong(),
                    LocalDate.parse(getString("date")),
                )
            },
        )
        LedgerRules.snapshot(ledger)
        return ledger
    }

    private fun JSONObject.optional(key: String) = if (isNull(key)) null else getString(key)

    private fun requireShallowJson(text: String) {
        var depth = 0
        var quoted = false
        var escaped = false
        for (char in text) {
            if (quoted) {
                if (escaped) escaped = false
                else if (char == '\\') escaped = true
                else if (char == '"') quoted = false
            } else {
                when (char) {
                    '"' -> quoted = true
                    '{', '[' -> require(++depth <= 8)
                    '}', ']' -> require(--depth >= 0)
                }
            }
        }
        require(!quoted && depth == 0)
    }

    private fun <T> JSONObject.objects(key: String, max: Int, read: JSONObject.() -> T): List<T> {
        val list = getJSONArray(key)
        require(list.length() <= max)
        return List(list.length()) { index -> list.getJSONObject(index).read() }
    }
}
