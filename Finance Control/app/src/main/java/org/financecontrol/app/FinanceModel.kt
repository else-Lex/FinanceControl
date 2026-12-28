package org.financecontrol.app

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.financecontrol.app.ledger.Account
import org.financecontrol.app.ledger.Ledger
import org.financecontrol.app.security.Backup
import org.financecontrol.app.security.DatabaseSession
import org.financecontrol.app.security.DeviceVault
import org.financecontrol.app.storage.CsvLedger
import org.financecontrol.app.storage.CsvPreview
import org.financecontrol.app.storage.LedgerRepository

enum class Notice { DEVICE_LOCK, VAULT_ERROR, INVALID_RECORD, FILE_ERROR, BACKUP_WRITTEN, RESTORED, CSV_WRITTEN, IMPORTED }

data class FinanceState(
    val ledger: Ledger? = null,
    val busy: Boolean = false,
    val notice: Notice? = null,
    val preview: CsvPreview? = null,
)

class FinanceModel(private val app: Application) : AndroidViewModel(app) {
    private val mutable = MutableStateFlow(FinanceState())
    val state = mutable.asStateFlow()
    private val access = Mutex()
    private var session: DatabaseSession? = null
    private var sessionGeneration = -1
    private var backgroundedAt: Long? = null
    private var lockTimer: Job? = null
    private var generation = 0

    fun authStarted(): Boolean {
        if (mutable.value.busy || mutable.value.ledger != null) return false
        mutable.value = FinanceState(busy = true)
        return true
    }

    fun authFinished() {
        if (mutable.value.ledger == null) mutable.value = FinanceState()
    }

    fun authenticationUnavailable() {
        if (mutable.value.ledger == null) mutable.value = FinanceState(notice = Notice.DEVICE_LOCK)
    }

    fun unlock() {
        val token = generation
        viewModelScope.launch {
            try {
                val ledger = withContext(Dispatchers.IO) {
                    access.withLock {
                        session?.close()
                        session = null
                        val opened = DeviceVault(app).open()
                        session = opened
                        sessionGeneration = token
                        LedgerRepository(opened.database).snapshot()
                    }
                }
                if (generation == token) mutable.value = FinanceState(ledger = ledger)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                closeSession()
                if (generation == token) mutable.value = FinanceState(notice = Notice.VAULT_ERROR)
            }
        }
    }

    fun foreground() {
        lockTimer?.cancel()
        val time = backgroundedAt
        backgroundedAt = null
        if (time != null && SystemClock.elapsedRealtime() - time >= AUTO_LOCK_MS && mutable.value.ledger != null) {
            lock()
        }
    }

    fun background() {
        backgroundedAt = SystemClock.elapsedRealtime()
        lockTimer?.cancel()
        lockTimer = viewModelScope.launch {
            delay(AUTO_LOCK_MS)
            if (backgroundedAt != null) lock()
        }
    }

    fun lock() {
        generation++
        mutable.value = FinanceState()
        viewModelScope.launch { closeSession() }
    }

    private suspend fun closeSession() {
        withContext(Dispatchers.IO) {
            access.withLock {
                val previous = session
                session = null
                previous?.close()
            }
        }
    }

    override fun onCleared() {
        CoroutineScope(Dispatchers.IO).launch { closeSession() }
    }

    fun dismissNotice() = mutable.update { it.copy(notice = null) }
    fun dismissPreview() = mutable.update { it.copy(preview = null) }

    fun change(action: suspend LedgerRepository.() -> Unit, saved: () -> Unit = {}) {
        perform(Notice.INVALID_RECORD) { _, token ->
            val ledger = withRepository(token) {
                action()
                snapshot()
            }
            UiResult(ledger = ledger, completed = saved)
        }
    }

    fun previewCsv(uri: Uri, account: Account) {
        perform(Notice.FILE_ERROR) { snapshot, _ ->
            val preview = app.contentResolver.openInputStream(uri)?.use { CsvLedger.preview(it, account, snapshot.entries) }
            UiResult(preview = requireNotNull(preview))
        }
    }

    fun commitCsv() {
        val preview = mutable.value.preview ?: return
        perform(Notice.FILE_ERROR) { _, token ->
            val ledger = withRepository(token) {
                import(preview.entries)
                snapshot()
            }
            UiResult(ledger = ledger, notice = Notice.IMPORTED)
        }
    }

    fun exportCsv(uri: Uri) {
        perform(Notice.FILE_ERROR) { snapshot, _ ->
            requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use {
                CsvLedger.export(snapshot, it)
            }
            UiResult(notice = Notice.CSV_WRITTEN)
        }
    }

    fun writeBackup(uri: Uri, password: CharArray) {
        perform(Notice.FILE_ERROR, finished = { password.fill('\u0000') }) { snapshot, _ ->
            requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).buffered().use {
                Backup.write(snapshot, password, it)
            }
            UiResult(notice = Notice.BACKUP_WRITTEN)
        }
    }

    fun restoreBackup(uri: Uri, password: CharArray) {
        perform(Notice.FILE_ERROR, finished = { password.fill('\u0000') }) { _, token ->
            val backup = requireNotNull(app.contentResolver.openInputStream(uri)).buffered().use {
                Backup.read(it, password)
            }
            val ledger = withRepository(token) {
                restore(backup)
                snapshot()
            }
            UiResult(ledger = ledger, notice = Notice.RESTORED)
        }
    }

    private suspend fun <T> withRepository(token: Int, action: suspend LedgerRepository.() -> T): T = access.withLock {
        require(token == sessionGeneration)
        val database = requireNotNull(session).database
        LedgerRepository(database).action()
    }

    private fun perform(
        error: Notice,
        finished: () -> Unit = {},
        action: suspend (Ledger, Int) -> UiResult,
    ) {
        val snapshot = mutable.value.ledger
        if (snapshot == null || mutable.value.busy) {
            finished()
            return
        }
        val token = generation
        mutable.update { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { action(snapshot, token) }
                if (token == generation) {
                    mutable.value = FinanceState(result.ledger ?: snapshot, notice = result.notice, preview = result.preview)
                    result.completed()
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                if (token == generation) mutable.update { it.copy(busy = false, notice = error) }
            } finally {
                finished()
            }
        }
    }

    private data class UiResult(
        val ledger: Ledger? = null,
        val notice: Notice? = null,
        val preview: CsvPreview? = null,
        val completed: () -> Unit = {},
    )

    private companion object {
        const val AUTO_LOCK_MS = 60_000L
    }
}
