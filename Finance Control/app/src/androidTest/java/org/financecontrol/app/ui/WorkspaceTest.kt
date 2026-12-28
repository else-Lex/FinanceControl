package org.financecontrol.app.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.financecontrol.app.FinanceModel
import org.financecontrol.app.FinanceState
import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.AccountKind
import org.financecontrol.app.ledger.Budget
import org.financecontrol.app.ledger.Contribution
import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.EntryKind
import org.financecontrol.app.ledger.Goal
import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.ledger.newId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class WorkspaceTest {
    @get:Rule val compose = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test fun overviewOpensHistoryAndTransactionDetails() {
        val registry = InstrumentationRegistry.getInstrumentation()
        val app = registry.targetContext.applicationContext as Application
        val ledger = syntheticLedger()
        val dark = mutableStateOf(false)
        val model = FinanceModel(app)
        val state = FinanceState(ledger = ledger)
        compose.setContent {
            FinanceTheme(dark.value) { Surface(Modifier.fillMaxSize()) { Workspace(ledger, state, model) } }
        }
        compose.onNodeWithText("Total balance").assertIsDisplayed()
        if (InstrumentationRegistry.getArguments().getString("captureFinancePreview") == "true") {
            capture(app, "overview-light.png")
            compose.runOnIdle { dark.value = true }
            capture(app, "overview-dark.png")
        }
        compose.onNodeWithText("Activity").performClick()
        compose.onNodeWithText("Market groceries").assertIsDisplayed().performClick()
        compose.onNodeWithText("Record refund").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Plan").performClick()
        compose.onNodeWithText("Groceries").assertIsDisplayed()
    }

    private fun capture(app: Application, name: String) {
        val png = compose.onRoot().captureToImage().asAndroidBitmap()
        app.openFileOutput(name, Application.MODE_PRIVATE).use { output ->
            check(png.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
    }

    private fun syntheticLedger(): Ledger {
        val month = YearMonth.now()
        val today = LocalDate.now()
        val account = Account(newId(), "Everyday account", "USD", AccountKind.BANK, 820_00)
        val savings = Account(newId(), "Savings", "USD", AccountKind.SAVINGS, 1_475_00)
        val entries = listOf(
            Entry(newId(), EntryKind.EXPENSE, account.id, 78_40, today, "Market groceries", "Groceries"),
            Entry(newId(), EntryKind.EXPENSE, account.id, 32_00, today, "Train pass", "Transport"),
            Entry(newId(), EntryKind.INCOME, account.id, 2_450_00, month.atDay(1), "Monthly pay", "Salary"),
        )
        val budget = Budget(newId(), "Groceries", "USD", month.atDay(1), month.atEndOfMonth(), 350_00)
        val goal = Goal(newId(), "Travel fund", "USD", 1_500_00, today.plusMonths(8))
        return Ledger(listOf(account, savings), entries, listOf(budget), listOf(goal),
            listOf(Contribution(newId(), goal.id, 295_00, today)))
    }
}
