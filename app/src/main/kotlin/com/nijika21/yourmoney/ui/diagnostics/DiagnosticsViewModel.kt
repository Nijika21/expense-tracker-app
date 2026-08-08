package com.nijika21.yourmoney.ui.diagnostics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.CaptureRepository
import com.nijika21.yourmoney.data.repository.ParsingRepository
import com.nijika21.yourmoney.domain.capture.CaptureSignal
import com.nijika21.yourmoney.domain.capture.DiscoveredSource
import com.nijika21.yourmoney.domain.capture.SourceRegistry
import com.nijika21.yourmoney.domain.capture.TransactionSignal
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.platform.notification.TxNotificationListenerService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One captured notification plus how likely it is to be real money moving. */
data class CapturedRow(
    val raw: RawNotification,
    val signal: CaptureSignal,
)

data class DiagnosticsUiState(
    val listenerEnabled: Boolean = false,
    val capturedCount: Long = 0,
    val recent: List<RawNotification> = emptyList(),
    val discovered: List<DiscoveredSource> = emptyList(),
    /**
     * Rows the deduplicator would not settle alone (§3.6 as amended). They are
     * counted in full while they sit here, so this list being ignored costs
     * nothing — it is a place to answer, not a blocker.
     */
    val duplicateQuestions: List<Transaction> = emptyList(),
) {
    /**
     * Classified once, here, rather than per row during composition — and split
     * three ways because both sources send far more marketing than receipts.
     * Reading the raw list in arrival order means scrolling past GoPay Coins ads
     * to find the two transactions that matter.
     */
    private val captured: List<CapturedRow>
        get() = recent.map { raw ->
            CapturedRow(raw, TransactionSignal.classify(raw.title, raw.text, raw.bigText))
        }

    val transaksi: List<CapturedRow> get() = captured.filter { it.signal == CaptureSignal.TRANSAKSI }

    val mungkin: List<CapturedRow> get() = captured.filter { it.signal == CaptureSignal.MUNGKIN }

    /** Kept and shown, never hidden: the classifier is a heuristic and can be wrong. */
    val bukan: List<CapturedRow> get() = captured.filter { it.signal == CaptureSignal.BUKAN }
    /** Candidate packages that have actually delivered something. */
    val confirmedCandidates: List<String>
        get() = SourceRegistry.candidates
            .map { it.packageName }
            .filter { pkg -> recent.any { it.packageName == pkg } }

    /** Candidates still silent — either wrong package name, or no spending yet. */
    val unconfirmedCandidates: List<String>
        get() = SourceRegistry.candidates
            .map { it.packageName }
            .filterNot { it in confirmedCandidates }

    /** Noisy non-whitelisted packages, most active first. Content never stored. */
    val discoveryLeaderboard: List<DiscoveredSource>
        get() = discovered.filterNot { it.isKnownCandidate }.take(30)
}

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    application: Application,
    private val captureRepository: CaptureRepository,
    private val parsingRepository: ParsingRepository,
) : AndroidViewModel(application) {

    private val listenerEnabled = MutableStateFlow(
        TxNotificationListenerService.isEnabled(application),
    )

    val uiState: StateFlow<DiagnosticsUiState> = combine(
        listenerEnabled.asStateFlow(),
        captureRepository.observeCapturedCount(),
        captureRepository.observeRecent(),
        captureRepository.observeDiscoveredSources(),
        parsingRepository.observeDuplicateQuestions(),
    ) { enabled, count, recent, discovered, duplicates ->
        DiagnosticsUiState(
            listenerEnabled = enabled,
            capturedCount = count,
            recent = recent,
            discovered = discovered,
            duplicateQuestions = duplicates,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DiagnosticsUiState(),
    )

    /**
     * Notification access is a Settings toggle, not a runtime permission, so
     * there is no result callback — the only way to learn it changed is to
     * re-read it when we come back to the foreground.
     */
    fun refreshListenerState() {
        listenerEnabled.value = TxNotificationListenerService.isEnabled(getApplication())
    }

    fun clearDiscovered() {
        viewModelScope.launch { captureRepository.clearDiscoveredSources() }
    }

    /**
     * Answers a "same transaction twice?" question. Plain and unstyled on
     * purpose — this is a dev surface so the rule is exercisable end to end; the
     * real one belongs wherever the user actually reviews transactions.
     */
    fun answerDuplicate(id: String, sameTransaction: Boolean) {
        viewModelScope.launch {
            parsingRepository.answerDuplicateQuestion(id, sameTransaction)
        }
    }
}
