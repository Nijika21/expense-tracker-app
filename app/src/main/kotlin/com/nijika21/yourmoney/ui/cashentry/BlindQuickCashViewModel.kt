package com.nijika21.yourmoney.ui.cashentry

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.CategoryRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ReminderRepository
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
import com.nijika21.yourmoney.platform.notification.ReminderForegroundService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BlindQuickCashUiState(
    val nominalText: String = "",
    val keterangan: String = "",
    val catatan: String = "",
    val menyimpan: Boolean = false,
    val errorText: String? = null,
) {
    val bisaSimpan: Boolean
        get() = !menyimpan && (nominalText.toLongOrNull() ?: 0L) > 0L && keterangan.isNotBlank()
}

/**
 * Write-only cash expense entry for locked mode.
 *
 * Intentionally never reads or exposes wallets, balances, transaction history, or categories.
 */
@HiltViewModel
class BlindQuickCashViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val ledger: LedgerRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderSettingsRepository: ReminderSettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val time: TimeProvider,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val nominal = savedState.getStateFlow(KEY_NOMINAL, "")
    private val keterangan = savedState.getStateFlow(KEY_KETERANGAN, "")
    private val catatan = savedState.getStateFlow(KEY_CATATAN, "")
    private val menyimpan = savedState.getStateFlow(KEY_MENYIMPAN, false)
    private val _error = MutableStateFlow<String?>(null)

    private val tersimpan = Channel<Unit>(Channel.BUFFERED)
    val saved: Flow<Unit> = tersimpan.receiveAsFlow()

    val uiState: StateFlow<BlindQuickCashUiState> = combine(
        nominal,
        keterangan,
        catatan,
        menyimpan,
        _error,
    ) { nominalText, ket, cat, saving, error ->
        BlindQuickCashUiState(
            nominalText = nominalText,
            keterangan = ket,
            catatan = cat,
            menyimpan = saving,
            errorText = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BlindQuickCashUiState(),
    )

    fun setNominal(raw: String) {
        _error.value = null
        savedState[KEY_NOMINAL] = raw.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
    }

    fun setKeterangan(value: String) {
        _error.value = null
        savedState[KEY_KETERANGAN] = value.take(MAX_KETERANGAN_LEN)
    }

    fun setCatatan(value: String) {
        _error.value = null
        savedState[KEY_CATATAN] = value.take(MAX_CATATAN_LEN)
    }

    fun simpan() {
        if (menyimpan.value) return
        val amount = nominal.value.toLongOrNull() ?: 0L
        val trimmedKeterangan = keterangan.value.trim()
        val trimmedCatatan = catatan.value.trim().ifBlank { null }
        if (amount <= 0L) {
            _error.value = "Nominal harus lebih dari 0."
            return
        }
        if (trimmedKeterangan.isEmpty()) {
            _error.value = "Keterangan wajib diisi."
            return
        }

        val today = time.today()
        _error.value = null
        savedState[KEY_MENYIMPAN] = true
        viewModelScope.launch {
            runCatching {
                val autoCategoryId = runCatching {
                    categoryRepository.resolveCategory(Jenis.KELUAR, trimmedKeterangan, trimmedCatatan)
                }.getOrNull()
                ledger.catat(
                    jenis = Jenis.KELUAR,
                    nominal = amount,
                    walletId = WalletIds.TUNAI,
                    keterangan = trimmedKeterangan,
                    catatan = trimmedCatatan,
                    waktu = time.nowMillis(),
                    categoryId = autoCategoryId,
                )
            }.onSuccess {
                runCatching {
                    reminderRepository.markTercatat(today)
                    if (reminderRepository.pendingDays().isEmpty()) {
                        reminderScheduler.cancelSnoozeAndRepeat()
                        reminderSettingsRepository.setSnoozedUntil(0L)
                        ReminderForegroundService.stop(context)
                    }
                }
                savedState[KEY_MENYIMPAN] = false
                resetDraft()
                tersimpan.send(Unit)
            }.onFailure { err ->
                savedState[KEY_MENYIMPAN] = false
                _error.value = err.message ?: "Gagal menyimpan pengeluaran tunai."
            }
        }
    }

    private fun resetDraft() {
        savedState[KEY_NOMINAL] = ""
        savedState[KEY_KETERANGAN] = ""
        savedState[KEY_CATATAN] = ""
    }

    private companion object {
        const val MAX_DIGITS = 12
        const val MAX_KETERANGAN_LEN = 64
        const val MAX_CATATAN_LEN = 240
        const val KEY_NOMINAL = "nominal"
        const val KEY_KETERANGAN = "keterangan"
        const val KEY_CATATAN = "catatan"
        const val KEY_MENYIMPAN = "menyimpan"
    }
}
