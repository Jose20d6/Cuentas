package com.miscuentas.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.miscuentas.app.app
import com.miscuentas.app.data.Bill
import com.miscuentas.app.data.NotificationSettings
import com.miscuentas.app.data.RecurringAccount
import com.miscuentas.app.notify.DueCheckWorker
import com.miscuentas.app.ui.theme.Appearance
import com.miscuentas.app.domain.MonthTotal
import com.miscuentas.app.widget.BillsWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** Mensaje para el snackbar, con acción opcional "Deshacer". */
data class UiMessage(val text: String, val undo: (() -> Unit)? = null)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = application.app.repository
    private val settingsRepo = application.app.settings

    private val _month = MutableStateFlow(YearMonth.now())
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    val bills: StateFlow<List<Bill>?> = _month
        .flatMapLatest { ym -> flow { repo.ensureMonth(ym); emitAll(repo.observeMonth(ym)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val accounts: StateFlow<List<RecurringAccount>?> = repo.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<NotificationSettings> = settingsRepo.state

    // ---- Historial ----
    private val _historyFilter = MutableStateFlow<String?>(null)
    val historyFilter: StateFlow<String?> = _historyFilter.asStateFlow()
    fun setHistoryFilter(name: String?) { _historyFilter.value = name }

    val monthlyTotals: StateFlow<List<MonthTotal>> = _historyFilter
        .flatMapLatest { repo.observeMonthlyTotals(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val historyNames: StateFlow<List<String>> = repo.observeNames()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun goToMonth(ym: YearMonth) { _month.value = ym }

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<UiMessage> = _messages

    private fun message(text: String, undo: (() -> Unit)? = null) = _messages.tryEmit(UiMessage(text, undo))

    private val _importErrors = MutableStateFlow<List<String>>(emptyList())
    val importErrors: StateFlow<List<String>> = _importErrors.asStateFlow()

    fun previousMonth() { _month.value = _month.value.minusMonths(1) }
    fun nextMonth() { _month.value = _month.value.plusMonths(1) }
    fun goToCurrentMonth() { _month.value = YearMonth.now() }

    fun refreshToday() {
        val now = LocalDate.now()
        if (now != _today.value) {
            // Cambió el día (o el mes) con la app abierta.
            if (YearMonth.from(now) != YearMonth.from(_today.value) && _month.value == YearMonth.from(_today.value)) {
                _month.value = YearMonth.from(now)
            }
            _today.value = now
        }
        viewModelScope.launch { repo.ensureMonth(YearMonth.now()) }
    }

    private fun launchSafe(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: Exception) {
            message("Error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun togglePaid(bill: Bill) = launchSafe {
        repo.setPaid(bill, !bill.paid)
        if (!bill.paid) message("${bill.name}: pagada") { launchSafe { repo.setPaid(bill.copy(paid = true), false) } }
    }

    fun saveBill(bill: Bill) = launchSafe { repo.saveBill(bill) }

    fun deleteBill(bill: Bill) = launchSafe {
        repo.deleteBill(bill)
        message(if (bill.isRecurring) "${bill.name} quitada de este mes" else "${bill.name} eliminada")
    }

    fun addOneOff(name: String, amount: Long, day: Int) = launchSafe {
        val ym = _month.value
        repo.addOneOff(name, amount, ym.atDay(day.coerceIn(1, ym.lengthOfMonth())))
    }

    fun addRecurring(name: String, day: Int, amount: Long, includeCurrent: Boolean) = launchSafe {
        repo.addRecurring(name, day, amount, includeCurrent)
        message("Cuenta fija \"$name\" creada")
    }

    fun updateRecurring(acc: RecurringAccount) = launchSafe { repo.updateRecurring(acc) }

    fun deleteRecurring(acc: RecurringAccount) = launchSafe {
        repo.deleteRecurring(acc)
        message("\"${acc.name}\" eliminada")
    }

    val appearance: StateFlow<Appearance> = settingsRepo.appearance

    fun updateAppearance(a: Appearance) {
        settingsRepo.updateAppearance(a)
        viewModelScope.launch { runCatching { BillsWidget().updateAll(getApplication()) } }
    }

    fun updateSettings(s: NotificationSettings) {
        settingsRepo.update(s)
        DueCheckWorker.schedule(getApplication())
    }

    fun exportCsv(uri: Uri) = launchSafe {
        val n = repo.exportCsv(uri)
        message("Exportado: $n filas")
    }

    fun importCsv(uri: Uri) = launchSafe {
        val r = repo.importCsv(uri)
        message("Importadas ${r.accounts} fijas y ${r.bills} cuentas del mes")
        _importErrors.value = r.errors.map { "No importada: $it" } + r.notes
    }

    fun clearImportErrors() { _importErrors.value = emptyList() }
}
