package com.nijika21.yourmoney.ui.diagnostics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.db.entity.CaptureGapEntity
import com.nijika21.yourmoney.data.repository.AllowlistCache
import com.nijika21.yourmoney.data.repository.CaptureHealthRepository
import com.nijika21.yourmoney.data.repository.CaptureRepository
import com.nijika21.yourmoney.data.repository.ParseRun
import com.nijika21.yourmoney.data.repository.ParsingRepository
import com.nijika21.yourmoney.domain.capture.CaptureSignal
import com.nijika21.yourmoney.domain.capture.DiscoveredSource
import com.nijika21.yourmoney.domain.capture.SourceRegistry
import com.nijika21.yourmoney.domain.capture.TransactionSignal
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.platform.notification.TxNotificationListenerService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CapturedRow(
    val raw: RawNotification,
    val signal: CaptureSignal,
)

/** Pre-classified diagnostics snapshot so composition never re-runs `TransactionSignal.classify`. */
data class DiagnosticsUiState(
    val listenerEnabled: Boolean = false,
    val listenerConnected: Boolean = false,
    val discoveryScanEnabled: Boolean = false,
    val capturedCount: Long = 0,
    val lastRun: ParseRun = ParseRun(),
    val reprocessing: Boolean = false,
    val reprocessMessage: String? = null,
    val recentGaps: List<CaptureGapEntity> = emptyList(),
    val transaksi: List<CapturedRow> = emptyList(),
    val mungkin: List<CapturedRow> = emptyList(),
    val bukan: List<CapturedRow> = emptyList(),
    val unrecognizedRows: List<CapturedRow> = emptyList(),
    val confirmedCandidates: List<String> = emptyList(),
    val discoveryLeaderboard: List<DiscoveredSource> = emptyList(),
)

private data class CoreDiagnostics(
    val listenerEnabled: Boolean,
    val capturedCount: Long,
    val recent: List<RawNotification>,
    val discovered: List<DiscoveredSource>,
)

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    application: Application,
    private val captureRepository: CaptureRepository,
    private val parsingRepository: ParsingRepository,
    private val allowlistCache: AllowlistCache,
    private val captureHealth: CaptureHealthRepository,
) : AndroidViewModel(application) {

    private val listenerEnabled = MutableStateFlow(
        TxNotificationListenerService.isEnabled(application),
    )
    private val reprocessing = MutableStateFlow(false)
    private val reprocessMessage = MutableStateFlow<String?>(null)

    private val core: Flow<CoreDiagnostics> = combine(
        listenerEnabled.asStateFlow(),
        captureRepository.observeCapturedCount(),
        captureRepository.observeRecent(),
        captureRepository.observeDiscoveredSources(),
    ) { enabled, count, recent, discovered ->
        CoreDiagnostics(enabled, count, recent, discovered)
    }

    private val healthFlow = combine(
        captureHealth.isListenerConnected,
        allowlistCache.discoveryScanEnabled,
        captureHealth.recentGaps,
    ) { connected, scanEnabled, gaps ->
        Triple(connected, scanEnabled, gaps)
    }

    private val reprocessState = combine(reprocessing, reprocessMessage) { busy, msg ->
        busy to msg
    }

    val uiState: StateFlow<DiagnosticsUiState> = combine(
        core,
        captureRepository.observeUnrecognized(),
        parsingRepository.lastRun,
        healthFlow,
        reprocessState,
    ) { c, unrecognized, lastRun, (connected, scanEnabled, gaps), (busy, message) ->
        val captured = c.recent.map { raw ->
            CapturedRow(raw, TransactionSignal.classify(raw.title, raw.text, raw.bigText))
        }
        val recentPkgs = c.recent.mapTo(HashSet()) { it.packageName }
        DiagnosticsUiState(
            listenerEnabled = c.listenerEnabled,
            listenerConnected = connected,
            discoveryScanEnabled = scanEnabled,
            capturedCount = c.capturedCount,
            lastRun = lastRun,
            reprocessing = busy,
            reprocessMessage = message,
            recentGaps = gaps,
            transaksi = captured.filter { it.signal == CaptureSignal.TRANSAKSI },
            mungkin = captured.filter { it.signal == CaptureSignal.MUNGKIN },
            bukan = captured.filter { it.signal == CaptureSignal.BUKAN },
            unrecognizedRows = unrecognized.map { raw ->
                CapturedRow(raw, TransactionSignal.classify(raw.title, raw.text, raw.bigText))
            },
            confirmedCandidates = SourceRegistry.candidates
                .map { it.packageName }
                .filter { it in recentPkgs },
            discoveryLeaderboard = c.discovered.filterNot { it.isKnownCandidate }.take(30),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DiagnosticsUiState(),
    )

    fun refreshListenerState() {
        listenerEnabled.value = TxNotificationListenerService.isEnabled(getApplication())
    }

    fun toggleDiscoveryScan(enabled: Boolean) {
        allowlistCache.setDiscoveryScanEnabled(enabled)
    }

    fun clearDiscovered() {
        viewModelScope.launch { captureRepository.clearDiscoveredSources() }
    }

    fun reprocessUnrecognized() {
        if (reprocessing.value) return
        reprocessing.value = true
        reprocessMessage.value = null
        viewModelScope.launch {
            try {
                val run = parsingRepository.sweepIncludingUnrecognized()
                reprocessMessage.value =
                    "Selesai diproses ulang: ${run.parsed} tercatat, ${run.unrecognized} perlu dicek."
            } catch (c: CancellationException) {
                throw c
            } catch (err: Exception) {
                reprocessMessage.value = err.message ?: "Gagal memproses ulang notifikasi."
            } finally {
                reprocessing.value = false
            }
        }
    }
}
