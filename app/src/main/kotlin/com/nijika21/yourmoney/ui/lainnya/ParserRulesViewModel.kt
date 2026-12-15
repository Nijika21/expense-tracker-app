package com.nijika21.yourmoney.ui.lainnya

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.db.dao.CustomParserRuleDao
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.parser.CustomParserRule
import com.nijika21.yourmoney.domain.parser.CustomRuleAction
import com.nijika21.yourmoney.domain.parser.NotificationTemplateEngine
import com.nijika21.yourmoney.domain.parser.ParseOutcome
import com.nijika21.yourmoney.domain.time.TimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ParserRuleItemUi(
    val id: String,
    val walletName: String,
    val packageName: String,
    val actionLabel: String,
    val templatePattern: String,
)

data class ParserRulesUiState(
    val rules: List<ParserRuleItemUi> = emptyList(),
    val sampleInput: String = "",
    val testResult: String? = null,
)

@HiltViewModel
class ParserRulesViewModel @Inject constructor(
    private val customRuleDao: CustomParserRuleDao,
    ledger: LedgerRepository,
    private val time: TimeProvider,
) : ViewModel() {

    private val sampleInput = MutableStateFlow("")
    private val testResult = MutableStateFlow<String?>(null)
    private var latestRules: List<CustomParserRule> = emptyList()

    val uiState: StateFlow<ParserRulesUiState> = combine(
        customRuleDao.observeAll(),
        ledger.observeAllWallets(),
        sampleInput,
        testResult,
    ) { entities, wallets, sample, result ->
        val walletNames = wallets.associate { it.wallet.id to it.wallet.nama }
        val domainRules = entities.map { it.toDomain() }
        latestRules = domainRules
        ParserRulesUiState(
            rules = domainRules.map { rule ->
                ParserRuleItemUi(
                    id = rule.id,
                    walletName = walletNames[rule.walletId] ?: if (rule.action == CustomRuleAction.IGNORE) "Abaikan" else rule.walletId,
                    packageName = rule.packageName,
                    actionLabel = when (rule.action) {
                        CustomRuleAction.KELUAR -> "Keluar"
                        CustomRuleAction.MASUK -> "Masuk"
                        CustomRuleAction.IGNORE -> "Abaikan"
                    },
                    templatePattern = rule.templatePattern,
                )
            },
            sampleInput = sample,
            testResult = result,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ParserRulesUiState(),
    )

    fun deleteRule(id: String) {
        viewModelScope.launch {
            runCatching { customRuleDao.deleteById(id) }
        }
    }

    fun setSampleInput(text: String) {
        sampleInput.value = text.take(400)
        testResult.value = null
    }

    fun runLocalTest() {
        val text = sampleInput.value.trim()
        if (text.isEmpty()) {
            testResult.value = "Tempel teks notifikasi terlebih dahulu."
            return
        }
        val rules = latestRules
        if (rules.isEmpty()) {
            testResult.value = "Belum ada pola tersimpan."
            return
        }
        for (rule in rules) {
            val raw = RawNotification(
                id = "test",
                packageName = rule.packageName,
                sbnKey = "test",
                title = null,
                text = text,
                bigText = null,
                postTime = time.nowMillis(),
                receivedAt = time.nowMillis(),
                contentHash = "test",
                parseState = ParseState.BARU,
            )
            when (val out = NotificationTemplateEngine.match(raw, listOf(rule))) {
                is ParseOutcome.Parsed -> {
                    val dir = if (out.tx.jenis.name == "MASUK") "Masuk" else "Keluar"
                    testResult.value = "Cocok ($dir): Rp ${Rupiah.grouped(out.tx.nominal)} · ${out.tx.keterangan}"
                    return
                }
                is ParseOutcome.Ignored -> {
                    testResult.value = "Cocok: Diabaikan (${rule.packageName})"
                    return
                }
                ParseOutcome.NotMine -> continue
            }
        }
        testResult.value = "Tidak cocok dengan pola tersimpan."
    }
}
