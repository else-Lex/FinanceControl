package org.financecontrol.app.ui

import android.app.ActivityManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.financecontrol.app.FinanceModel
import org.financecontrol.app.FinanceState
import org.financecontrol.app.Notice
import org.financecontrol.app.R
import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.Budget
import org.financecontrol.app.ledger.Entry
import org.financecontrol.app.ledger.Goal
import org.financecontrol.app.ledger.Ledger

enum class Section { OVERVIEW, ACTIVITY, ACCOUNTS, PLAN, SETTINGS }

private sealed interface Editor {
    data class Accounts(val value: Account? = null) : Editor
    data class Entries(val value: Entry? = null, val refund: Entry? = null) : Editor
    data class Budgets(val value: Budget? = null) : Editor
    data class Goals(val value: Goal? = null) : Editor
    data class Contributions(val goal: Goal) : Editor
}

@Composable
fun FinanceControl(model: FinanceModel, authenticate: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    FinanceTheme {
        val ledger = state.ledger
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (ledger == null) {
                LockScreen(state, authenticate)
            } else {
                Workspace(ledger, state, model)
            }
        }
    }
}

@Composable
internal fun Workspace(ledger: Ledger, state: FinanceState, model: FinanceModel) {
    var section by rememberSaveable { mutableStateOf(Section.OVERVIEW) }
    var editor by remember { mutableStateOf<Editor?>(null) }
    var detail by remember { mutableStateOf<Entry?>(null) }
    val close = { editor = null }
    val active = ledger.accounts.filterNot(Account::archived)
    BackHandler(section != Section.OVERVIEW && editor == null && detail == null) { section = Section.OVERVIEW }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Section.entries.forEach { item ->
                    NavigationBarItem(
                        selected = section == item,
                        onClick = { section = item },
                        icon = { SectionIcon(item) },
                        label = { Text(item.label()) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (section == Section.OVERVIEW || section == Section.ACTIVITY || section == Section.ACCOUNTS) {
                val createAccount = active.isEmpty() || section == Section.ACCOUNTS
                ExtendedFloatingActionButton(
                    onClick = { if (!state.busy) editor = if (createAccount) Editor.Accounts() else Editor.Entries() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Text("+", style = MaterialTheme.typography.titleLarge) },
                    text = { Text(if (createAccount) tr("Add account", "Добавить счёт") else tr("Add entry", "Добавить операцию")) },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            AnimatedContent(section, modifier = Modifier.widthIn(max = 760.dp).weight(1f), label = "navigation") { tab ->
                when (tab) {
                    Section.OVERVIEW -> Overview(ledger, { section = Section.ACTIVITY }, { detail = it })
                    Section.ACTIVITY -> ActivityScreen(ledger) { detail = it }
                    Section.ACCOUNTS -> AccountsScreen(ledger) { editor = Editor.Accounts(it) }
                    Section.PLAN -> PlanScreen(
                        ledger, { editor = Editor.Budgets(it) }, { editor = Editor.Goals(it) },
                        { editor = Editor.Contributions(it) },
                    )
                    Section.SETTINGS -> SettingsScreen(ledger, state, model)
                }
            }
        }
    }

    when (val current = editor) {
        is Editor.Accounts -> AccountEditor(current.value, state.busy, close, { value ->
            model.change({ save(value) }, close)
        })
        is Editor.Entries -> EntryEditor(ledger, current.value, current.refund, state.busy, close) { value ->
            model.change({ save(value, current.value != null) }, close)
        }
        is Editor.Budgets -> BudgetEditor(
            current.value, preferredCurrency(ledger), state.busy, close,
            { value -> model.change({ save(value) }, close) },
            { value -> model.change({ deleteBudget(value.id) }, close) },
        )
        is Editor.Goals -> GoalEditor(
            current.value, preferredCurrency(ledger), state.busy, close,
            { value -> model.change({ save(value) }, close) },
            { value -> model.change({ deleteGoal(value.id) }, close) },
        )
        is Editor.Contributions -> ContributionEditor(
            current.goal, ledger.contributions.filter { it.goalId == current.goal.id }, state.busy, close,
            { value -> model.change({ contribute(value) }, close) },
            { value -> model.change({ deleteContribution(value.id) }, close) },
        )
        null -> Unit
    }

    detail?.let { entry ->
        EntryDetails(
            ledger, entry, state.busy, { detail = null },
            { detail = null; editor = Editor.Entries(value = entry) },
            { detail = null; editor = Editor.Entries(refund = entry) },
            { model.change({ deleteEntry(entry.id) }) { detail = null } },
        )
    }

    state.notice?.let { notice ->
        val message = notice.text()
        AlertDialog(
            onDismissRequest = model::dismissNotice,
            text = { Text(message) },
            confirmButton = { TextButton(onClick = model::dismissNotice) { Text(tr("OK", "ОК")) } },
        )
    }

}

@Composable
private fun LockScreen(state: FinanceState, authenticate: () -> Unit) {
    val context = LocalContext.current
    var reset by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Image(painterResource(R.drawable.app_mark), null, Modifier.size(80.dp))
            Text("Finance Control", style = MaterialTheme.typography.headlineLarge)
            Text(tr("Unlock your financial records", "Откройте финансовое хранилище"))
            state.notice?.let { Text(it.text(), color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(4.dp))
            Button(authenticate, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                if (state.busy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(tr("Unlock", "Разблокировать"))
                }
            }
            if (state.notice == Notice.VAULT_ERROR) {
                TextButton(onClick = { reset = true }) { Text(tr("Delete local data", "Удалить локальные данные")) }
            }
        }
    }
    if (reset) ResetDialog(context) { reset = false }
}

@Composable
fun ResetDialog(context: Context, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr("Delete all local data?", "Удалить все локальные данные?")) },
        text = {
            Text(tr(
                "Accounts, transactions, goals, settings and the device key will be erased. Save an encrypted backup first if you need to restore them.",
                "Счета, операции, цели, настройки и ключ устройства будут удалены. Для восстановления заранее сохраните зашифрованную копию.",
            ))
        },
        dismissButton = { TextButton(onClick = close) { Text(tr("Cancel", "Отмена")) } },
        confirmButton = {
            TextButton(
                onClick = { context.getSystemService(ActivityManager::class.java).clearApplicationUserData() },
            ) { Text(tr("Delete all data", "Удалить все данные"), color = MaterialTheme.colorScheme.error) }
        },
    )
}

@Composable
private fun Section.label(): String = when (this) {
    Section.OVERVIEW -> tr("Overview", "Обзор")
    Section.ACTIVITY -> tr("Activity", "Операции")
    Section.ACCOUNTS -> tr("Accounts", "Счета")
    Section.PLAN -> tr("Plan", "План")
    Section.SETTINGS -> tr("Settings", "Ещё")
}

@Composable
private fun SectionIcon(section: Section) {
    val color = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(23.dp)) {
        val scale = size.width / 24f
        val width = scale * 1.65f
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x1 * scale, y1 * scale), Offset(x2 * scale, y2 * scale), width, StrokeCap.Round)
        fun box(x: Float, y: Float, w: Float, h: Float, radius: Float = 2f) =
            drawRoundRect(color, Offset(x * scale, y * scale), Size(w * scale, h * scale), CornerRadius(radius * scale), style = Stroke(width))
        when (section) {
            Section.OVERVIEW -> {
                box(3f, 3f, 18f, 18f, 4f)
                line(7f, 15f, 10f, 12f); line(10f, 12f, 13f, 14f); line(13f, 14f, 17f, 8f)
            }
            Section.ACTIVITY -> {
                line(4f, 8f, 20f, 8f); line(16f, 4f, 20f, 8f); line(16f, 12f, 20f, 8f)
                line(20f, 16f, 4f, 16f); line(8f, 12f, 4f, 16f); line(8f, 20f, 4f, 16f)
            }
            Section.ACCOUNTS -> {
                box(3f, 5f, 18f, 14f, 3f)
                line(3f, 10f, 21f, 10f); line(7f, 15f, 11f, 15f)
            }
            Section.PLAN -> {
                drawCircle(color, 8.5f * scale, style = Stroke(width))
                drawCircle(color, 4.4f * scale, style = Stroke(width))
                drawCircle(color, 1.3f * scale)
            }
            Section.SETTINGS -> for (x in listOf(5f, 12f, 19f)) {
                drawCircle(color, 1.45f * scale, Offset(x * scale, 12f * scale))
            }
        }
    }
}

@Composable
private fun Notice.text(): String = when (this) {
    Notice.DEVICE_LOCK -> tr("Set up a PIN, pattern or password in Android settings.", "Установите PIN-код, графический ключ или пароль в настройках Android.")
    Notice.VAULT_ERROR -> tr("The encrypted vault could not open. Try again. If the device key was lost, restore from an encrypted backup after resetting the app.", "Не удалось открыть хранилище. Повторите попытку. Если ключ устройства утрачен, сбросьте приложение и восстановите зашифрованную копию.")
    Notice.INVALID_RECORD -> tr("The change could not be saved. Check linked records, amounts and account status.", "Изменение не сохранено. Проверьте связанные записи, суммы и состояние счёта.")
    Notice.FILE_ERROR -> tr("The file operation failed. Check the format, access and password.", "Не удалось обработать файл. Проверьте формат, доступ и пароль.")
    Notice.BACKUP_WRITTEN -> tr("Encrypted backup saved.", "Зашифрованная копия сохранена.")
    Notice.RESTORED -> tr("Encrypted backup restored.", "Данные восстановлены из зашифрованной копии.")
    Notice.CSV_WRITTEN -> tr("CSV exported.", "CSV экспортирован.")
    Notice.IMPORTED -> tr("CSV import completed.", "Импорт CSV завершён.")
}
