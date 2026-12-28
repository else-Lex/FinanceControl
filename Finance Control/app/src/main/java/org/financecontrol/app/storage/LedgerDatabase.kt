package org.financecontrol.app.storage

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.AccountKind
import org.financecontrol.app.ledger.Budget
import org.financecontrol.app.ledger.Contribution
import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.EntryKind
import org.financecontrol.app.ledger.Goal
import org.json.JSONArray
import java.time.LocalDate

@Entity(tableName = "accounts")
data class AccountRow(
    @PrimaryKey val id: String,
    val name: String,
    val currency: String,
    val kind: String,
    val opening: Long,
    val creditLimit: Long?,
    val archived: Boolean,
) {
    fun read() = Account(id, name, currency, AccountKind.valueOf(kind), opening, creditLimit, archived)
    companion object {
        fun from(a: Account) = AccountRow(a.id, a.name, a.currency, a.kind.name, a.opening, a.creditLimit, a.archived)
    }
}

@Entity(
    tableName = "entries",
    foreignKeys = [
        ForeignKey(entity = AccountRow::class, parentColumns = ["id"], childColumns = ["accountId"]),
        ForeignKey(entity = AccountRow::class, parentColumns = ["id"], childColumns = ["targetId"]),
        ForeignKey(entity = EntryRow::class, parentColumns = ["id"], childColumns = ["refundOf"]),
    ],
    indices = [Index("accountId"), Index("targetId"), Index("refundOf"), Index("epochDay")],
)
data class EntryRow(
    @PrimaryKey val id: String,
    val kind: String,
    val accountId: String,
    val amount: Long,
    val epochDay: Long,
    val memo: String,
    val category: String,
    val tagsJson: String,
    val targetId: String?,
    val received: Long?,
    val refundOf: String?,
) {
    fun read(): Entry {
        val array = JSONArray(tagsJson)
        val tags = (0 until array.length()).mapTo(linkedSetOf(), array::getString)
        return Entry(
            id, EntryKind.valueOf(kind), accountId, amount, LocalDate.ofEpochDay(epochDay),
            memo, category, tags, targetId, received, refundOf,
        )
    }

    companion object {
        fun from(e: Entry) = EntryRow(
            e.id, e.kind.name, e.accountId, e.amount, e.date.toEpochDay(), e.memo, e.category,
            JSONArray(e.tags.sorted()).toString(), e.targetId, e.received, e.refundOf,
        )
    }
}

@Entity(tableName = "budgets")
data class BudgetRow(
    @PrimaryKey val id: String,
    val category: String,
    val currency: String,
    val starts: Long,
    val ends: Long,
    val limit: Long,
) {
    fun read() = Budget(id, category, currency, LocalDate.ofEpochDay(starts), LocalDate.ofEpochDay(ends), limit)
    companion object {
        fun from(b: Budget) = BudgetRow(b.id, b.category, b.currency, b.starts.toEpochDay(), b.ends.toEpochDay(), b.limit)
    }
}

@Entity(tableName = "goals")
data class GoalRow(
    @PrimaryKey val id: String,
    val name: String,
    val currency: String,
    val target: Long,
    val due: Long?,
) {
    fun read() = Goal(id, name, currency, target, due?.let(LocalDate::ofEpochDay))
    companion object {
        fun from(g: Goal) = GoalRow(g.id, g.name, g.currency, g.target, g.due?.toEpochDay())
    }
}

@Entity(
    tableName = "contributions",
    foreignKeys = [ForeignKey(entity = GoalRow::class, parentColumns = ["id"], childColumns = ["goalId"])],
    indices = [Index("goalId")],
)
data class ContributionRow(
    @PrimaryKey val id: String,
    val goalId: String,
    val amount: Long,
    val epochDay: Long,
) {
    fun read() = Contribution(id, goalId, amount, LocalDate.ofEpochDay(epochDay))
    companion object {
        fun from(c: Contribution) = ContributionRow(c.id, c.goalId, c.amount, c.date.toEpochDay())
    }
}

@Dao
interface LedgerDao {
    @Query("SELECT * FROM accounts ORDER BY name COLLATE NOCASE, id")
    suspend fun accounts(): List<AccountRow>

    @Query("SELECT * FROM entries ORDER BY epochDay DESC, rowid DESC")
    suspend fun entries(): List<EntryRow>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun entry(id: String): EntryRow?

    @Query("SELECT * FROM entries WHERE refundOf = :id")
    suspend fun refunds(id: String): List<EntryRow>

    @Query("SELECT EXISTS(SELECT 1 FROM entries WHERE accountId = :id OR targetId = :id)")
    suspend fun accountUsed(id: String): Boolean

    @Query("SELECT COUNT(*) FROM entries")
    suspend fun entryCount(): Int

    @Upsert suspend fun upsertAccount(account: AccountRow)
    @Upsert suspend fun upsertEntry(entry: EntryRow)
    @Upsert suspend fun upsertBudget(budget: BudgetRow)
    @Upsert suspend fun upsertGoal(goal: GoalRow)
    @Insert suspend fun insertContribution(contribution: ContributionRow)

    @Query("SELECT * FROM budgets ORDER BY starts DESC, rowid DESC") suspend fun budgets(): List<BudgetRow>
    @Query("SELECT * FROM goals ORDER BY name COLLATE NOCASE, id") suspend fun goals(): List<GoalRow>
    @Query("SELECT * FROM contributions ORDER BY epochDay DESC, rowid DESC")
    suspend fun contributions(): List<ContributionRow>

    @Query("SELECT * FROM contributions WHERE id = :id") suspend fun contribution(id: String): ContributionRow?
    @Query("SELECT COUNT(*) FROM contributions") suspend fun contributionCount(): Int

    @Query("DELETE FROM entries WHERE id = :id") suspend fun deleteEntry(id: String)
    @Query("DELETE FROM budgets WHERE id = :id") suspend fun deleteBudget(id: String)
    @Query("DELETE FROM contributions WHERE id = :id") suspend fun deleteContribution(id: String)
    @Query("DELETE FROM contributions WHERE goalId = :id") suspend fun deleteContributionsForGoal(id: String)
    @Query("DELETE FROM goals WHERE id = :id") suspend fun deleteGoal(id: String)
    @Query("DELETE FROM entries WHERE refundOf IS NOT NULL") suspend fun clearRefunds()
    @Query("DELETE FROM entries") suspend fun clearEntries()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM contributions") suspend fun clearContributions()
    @Query("DELETE FROM goals") suspend fun clearGoals()

    @Insert suspend fun insertAccounts(accounts: List<AccountRow>)
    @Insert suspend fun insertEntries(entries: List<EntryRow>)
    @Insert suspend fun insertBudgets(budgets: List<BudgetRow>)
    @Insert suspend fun insertGoals(goals: List<GoalRow>)
    @Insert suspend fun insertContributions(contributions: List<ContributionRow>)
}

@Database(
    entities = [AccountRow::class, EntryRow::class, BudgetRow::class, GoalRow::class, ContributionRow::class],
    version = 1,
    exportSchema = true,
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledger(): LedgerDao
}
