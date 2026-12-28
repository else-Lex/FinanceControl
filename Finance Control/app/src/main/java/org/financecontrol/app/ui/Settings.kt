package org.financecontrol.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.financecontrol.app.FinanceModel
import org.financecontrol.app.FinanceState
import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.Ledger

private data class BackupRequest(val uri: Uri, val restoring: Boolean)

@Composable
fun SettingsScreen(ledger: Ledger, state: FinanceState, model: FinanceModel) {
    val context = LocalContext.current
    val accounts = ledger.accounts.filterNot(Account::archived)
    var selected by remember { mutableStateOf<Account?>(null) }
    val current = accounts.find { it.id == selected?.id } ?: accounts.firstOrNull()
    var request by remember { mutableStateOf<BackupRequest?>(null) }
    var confirmCsv by remember { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    val enabled = !state.busy
    val pickCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && current != null) model.previewCsv(uri, current)
    }
    val writeCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) model.exportCsv(uri)
    }
    val writeBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) request = BackupRequest(uri, false)
    }
    val readBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) request = BackupRequest(uri, true)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Heading(tr("Settings", "Настройки")) }
        item {
            Panel {
                Text(tr("Backup and restore", "Копирование и восстановление"), style = MaterialTheme.typography.titleLarge)
                Text(tr("Keep the password and backup file in separate safe places. Both are required after reinstalling.", "Храните пароль и файл копии в разных безопасных местах. После переустановки потребуются оба."))
                OutlinedButton({ writeBackup.launch("finance-control.fcbackup") }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Create encrypted backup", "Создать зашифрованную копию"))
                }
                OutlinedButton({ readBackup.launch(arrayOf("application/octet-stream", "*/*")) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Restore encrypted backup", "Восстановить зашифрованную копию"))
                }
            }
        }
        item {
            Panel {
                Text(tr("CSV files", "Файлы CSV"), style = MaterialTheme.typography.titleLarge)
                Text(tr(
                    "Import UTF-8 CSV with the header date,type,amount,description,category. Use YYYY-MM-DD and INCOME or EXPENSE.",
                    "Импортируйте CSV в UTF-8 с заголовком date,type,amount,description,category. Укажите дату ГГГГ-ММ-ДД и тип INCOME или EXPENSE.",
                ))
                if (current != null) {
                    Choice(tr("Import account", "Счёт импорта"), current.name, accounts.map { it.name }) { selected = accounts[it] }
                }
                OutlinedButton(
                    { pickCsv.launch(arrayOf("text/csv", "text/plain", "application/csv", "application/octet-stream")) },
                    enabled = enabled && current != null, modifier = Modifier.fillMaxWidth(),
                ) { Text(tr("Preview CSV import", "Просмотреть импорт CSV")) }
                OutlinedButton({ confirmCsv = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Export transaction report", "Экспортировать отчёт по операциям"))
                }
            }
        }
        item {
            Panel {
                Text(tr("Privacy", "Конфиденциальность"), style = MaterialTheme.typography.titleLarge)
                Text(tr("The vault locks after one minute in the background. Android blocks screenshots on app screens.", "Хранилище блокируется через минуту в фоне. Android защищает экраны приложения от снимков."))
                Button(model::lock, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(tr("Lock now", "Заблокировать")) }
                TextButton({ reset = true }, enabled = enabled) { Text(tr("Delete local data", "Удалить локальные данные"), color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (reset) ResetDialog(context) { reset = false }
    if (confirmCsv) {
        AlertDialog(
            onDismissRequest = { confirmCsv = false },
            title = { Text(tr("Export readable CSV?", "Экспортировать открытый CSV?")) },
            text = { Text(tr("The file contains financial records in plain text. Anyone with access to the file can read it.", "Файл содержит финансовые записи в открытом виде. Их сможет прочитать любой, у кого есть доступ к файлу.")) },
            dismissButton = { TextButton({ confirmCsv = false }) { Text(tr("Cancel", "Отмена")) } },
            confirmButton = { Button({ confirmCsv = false; writeCsv.launch("finance-control-transactions.csv") }) { Text(tr("Choose destination", "Выбрать расположение")) } },
        )
    }

    request?.let { item ->
        PasswordDialog(item.restoring, close = { request = null }) { password ->
            request = null
            if (item.restoring) model.restoreBackup(item.uri, password) else model.writeBackup(item.uri, password)
        }
    }

    state.preview?.let { preview ->
        AlertDialog(
            onDismissRequest = { if (!state.busy) model.dismissPreview() },
            title = { Text(tr("Import preview", "Предварительный просмотр")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ValueLine(tr("New entries", "Новые операции"), preview.entries.size.toString())
                    ValueLine(tr("Duplicates skipped", "Будут пропущены дубликаты"), preview.duplicates.toString())
                    preview.entries.take(5).forEach { entry ->
                        Text(displayDate(entry.date) + " · " + entry.kind.label() + " · " + entry.memo)
                    }
                }
            },
            dismissButton = { TextButton(model::dismissPreview, enabled = enabled) { Text(tr("Cancel", "Отмена")) } },
            confirmButton = { Button(model::commitCsv, enabled = enabled && preview.entries.isNotEmpty()) { Text(tr("Import", "Импортировать")) } },
        )
    }
}

@Composable
private fun PasswordDialog(restoring: Boolean, close: () -> Unit, submit: (CharArray) -> Unit) {
    var first by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (restoring) tr("Replace local data?", "Заменить локальные данные?") else tr("Protect backup", "Защитить резервную копию")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (restoring) Text(tr("Restoring replaces all existing accounts, entries, budgets and goals.", "Восстановление заменит все текущие счета, операции, бюджеты и цели."))
                Text(tr("Enter a backup password with at least 12 characters.", "Введите пароль резервной копии длиной от 12 символов."))
                SecretField(tr("Backup password", "Пароль копии"), first, { first = it })
                if (!restoring) SecretField(tr("Repeat password", "Повторите пароль"), repeat, { repeat = it })
            }
        },
        dismissButton = { TextButton(close) { Text(tr("Cancel", "Отмена")) } },
        confirmButton = {
            Button(
                { submit(first.toCharArray()); first = ""; repeat = "" },
                enabled = first.length in 12..256 && (restoring || first == repeat),
            ) { Text(if (restoring) tr("Replace and restore", "Заменить и восстановить") else tr("Encrypt and save", "Зашифровать и сохранить")) }
        },
    )
}

@Composable
private fun SecretField(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(
        value, { change(it.take(256)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation(),
    )
}
