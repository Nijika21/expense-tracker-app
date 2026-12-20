package com.nijika21.yourmoney.ui.talangan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.format.displayKeterangan
import com.nijika21.yourmoney.ui.format.formatDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class TalanganItemUi(
    val id: String,
    val keterangan: String,
    val walletName: String,
    val dateLabel: String,
    val nominal: Long,
    val amountLabel: String,
    val isSettled: Boolean,
)

data class RepaymentCandidateUi(
    val id: String,
    val keterangan: String,
    val walletName: String,
    val dateLabel: String,
    val nominal: Long,
    val amountLabel: String,
    val amountMatches: Boolean,
)

data class TalanganUiState(
    val openItems: List<TalanganItemUi> = emptyList(),
    val settledItems: List<TalanganItemUi> = emptyList(),
    val openTotal: Long = 0L,
    val walletChoices: List<WalletChoice> = emptyList(),
    val candidatesLoading: Boolean = false,
    val candidates: List<RepaymentCandidateUi> = emptyList(),
)

@HiltViewModel
class TalanganViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val time: TimeProvider,
) : ViewModel() {

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    private val candidatesLoading = MutableStateFlow(false)
    private val candidates = MutableStateFlow<List<RepaymentCandidateUi>>(emptyList())
    private var latestWalletNames: Map<String, String> = emptyMap()
    private var candidateLoadToken = 0L

    private val baseState = combine(
        ledger.observeOpenTalangan(),
        ledger.observeSettledTalangan(),
        ledger.observeAllWallets(),
        ledger.observeWallets(),
    ) { openTxs, settledTxs, allWallets, activeWallets ->
        val walletNames = allWallets.associate { it.wallet.id to it.wallet.nama }
        latestWalletNames = walletNames
        val openItems = openTxs
            .filter { it.jenis == Jenis.KELUAR }
            .map { tx -> tx.toTalanganUi(walletNames, isSettled = false) }
        val settledItems = settledTxs
            .filter { it.jenis == Jenis.KELUAR }
            .map { tx -> tx.toTalanganUi(walletNames, isSettled = true) }
        TalanganUiState(
            openItems = openItems,
            settledItems = settledItems,
            openTotal = openItems.sumOf { it.nominal },
            walletChoices = activeWallets.map { WalletChoice(it.wallet.id, it.wallet.nama) },
        )
    }

    val uiState: StateFlow<TalanganUiState> = combine(
        baseState,
        candidatesLoading,
        candidates,
    ) { base, loading, candidateList ->
        base.copy(
            candidatesLoading = loading,
            candidates = candidateList,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TalanganUiState(),
    )

    fun loadRepaymentCandidates(talangan: TalanganItemUi) {
        val token = ++candidateLoadToken
        candidatesLoading.value = true
        candidates.value = emptyList()
        viewModelScope.launch {
            val result = runCatching { ledger.recentUnlinkedMasuk(daysBack = 30L) }
            if (token != candidateLoadToken) return@launch
            result.onSuccess { rows ->
                val walletNames = latestWalletNames
                val zone = time.zone()
                val sorted = rows.sortedWith(
                    compareByDescending<Transaction> { it.nominal == talangan.nominal }
                        .thenByDescending { it.waktu },
                )
                candidates.value = sorted.map { tx ->
                    val date = Instant.ofEpochMilli(tx.waktu).atZone(zone).toLocalDate()
                    RepaymentCandidateUi(
                        id = tx.id,
                        keterangan = displayKeterangan(tx.keterangan, tx.jenis),
                        walletName = walletNames[tx.walletId] ?: tx.walletId,
                        dateLabel = formatDate(date),
                        nominal = tx.nominal,
                        amountLabel = Rupiah.format(tx.nominal),
                        amountMatches = tx.nominal == talangan.nominal,
                    )
                }
            }.onFailure {
                _events.trySend(it.message ?: "Gagal memuat transaksi masuk.")
            }
            candidatesLoading.value = false
        }
    }

    fun clearCandidates() {
        candidateLoadToken++
        candidatesLoading.value = false
        candidates.value = emptyList()
    }

    fun offsetWithExisting(talanganId: String, repaymentId: String) {
        viewModelScope.launch {
            runCatching { ledger.offsetTalangan(talanganId, repaymentId) }
                .onSuccess { ok ->
                    _events.trySend(
                        if (ok) "Talangan dicocokkan." else "Gagal mencocokkan talangan.",
                    )
                }
                .onFailure { _events.trySend(it.message ?: "Gagal mencocokkan talangan.") }
        }
    }

    fun settleWithNewIncome(talanganId: String, walletId: String) {
        viewModelScope.launch {
            runCatching { ledger.settleTalanganWithNewIncome(talanganId, walletId) }
                .onSuccess { ok ->
                    _events.trySend(
                        if (ok) "Pelunasan dicatat." else "Gagal mencatat pelunasan.",
                    )
                }
                .onFailure { _events.trySend(it.message ?: "Gagal mencatat pelunasan.") }
        }
    }

    fun markSettledOnly(talanganId: String) {
        viewModelScope.launch {
            runCatching { ledger.markTalanganSettledOnly(talanganId) }
                .onSuccess { ok ->
                    _events.trySend(
                        if (ok) "Talangan ditandai lunas." else "Gagal menandai lunas.",
                    )
                }
                .onFailure { _events.trySend(it.message ?: "Gagal menandai lunas.") }
        }
    }

    fun removeTalanganFlag(txId: String) {
        viewModelScope.launch {
            runCatching { ledger.setTalanganFlag(txId, false) }
                .onSuccess { _events.trySend("Status talangan dibatalkan.") }
                .onFailure { _events.trySend(it.message ?: "Gagal membatalkan status talangan.") }
        }
    }

    private fun Transaction.toTalanganUi(
        walletNames: Map<String, String>,
        isSettled: Boolean,
    ): TalanganItemUi {
        val date = Instant.ofEpochMilli(waktu).atZone(time.zone()).toLocalDate()
        return TalanganItemUi(
            id = id,
            keterangan = displayKeterangan(keterangan, jenis),
            walletName = walletNames[walletId] ?: walletId,
            dateLabel = formatDate(date),
            nominal = nominal,
            amountLabel = Rupiah.format(nominal),
            isSettled = isSettled,
        )
    }
}
