package com.nijika21.yourmoney.ui.lainnya

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.db.dao.CustomParserRuleDao
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletCatalog
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.parser.CustomParserRule
import com.nijika21.yourmoney.domain.parser.CustomRuleAction
import com.nijika21.yourmoney.domain.parser.NotificationTemplateEngine
import com.nijika21.yourmoney.domain.parser.ParseOutcome
import com.nijika21.yourmoney.domain.parser.ParserRegistry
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
    val sampleTitle: String = "",
    val sampleInput: String = "",
    val testResult: String? = null,
)

@HiltViewModel
class ParserRulesViewModel @Inject constructor(
    private val customRuleDao: CustomParserRuleDao,
    ledger: LedgerRepository,
    private val time: TimeProvider,
) : ViewModel() {

    private val sampleTitle = MutableStateFlow("")
    private val sampleInput = MutableStateFlow("")
    private val testResult = MutableStateFlow<String?>(null)
    private var latestRules: List<CustomParserRule> = emptyList()
    private var latestWalletNames: Map<String, String> = emptyMap()

    val uiState: StateFlow<ParserRulesUiState> = combine(
        customRuleDao.observeAll(),
        ledger.observeAllWallets(),
        sampleTitle,
        sampleInput,
        testResult,
    ) { entities, wallets, title, sample, result ->
        val walletNames = wallets.associate { it.wallet.id to it.wallet.nama }
        val domainRules = entities.map { it.toDomain() }
        latestWalletNames = walletNames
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
            sampleTitle = title,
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

    fun onSampleTitleChange(value: String) {
        sampleTitle.value = value.take(120)
        testResult.value = null
    }

    fun setSampleInput(text: String) {
        sampleInput.value = text.take(400)
        testResult.value = null
    }

    fun runLocalTest() {
        val title = sampleTitle.value.trim().ifBlank { null }
        val sample = sampleInput.value.trim()
        if (sample.isEmpty()) {
            testResult.value = "Tempel contoh teks notifikasi terlebih dahulu."
            return
        }
        val now = time.nowMillis()

        // Tier 1: Built-in verified parsers (all registered packages per parser)
        var tier1IgnoredLabel: String? = null
        for (parser in ParserRegistry.defaultParsers) {
            for (pkg in parser.packages) {
                val raw = RawNotification(
                    id = "test",
                    packageName = pkg,
                    sbnKey = "test",
                    title = title,
                    text = sample,
                    bigText = sample,
                    postTime = now,
                    contentHash = "test",
                    parseState = ParseState.BARU,
                    receivedAt = now,
                )
                when (val out = parser.parse(raw)) {
                    is ParseOutcome.Parsed -> {
                        val walletLabel = WalletCatalog.byId(out.tx.walletId)?.nama ?: out.tx.walletId
                        val jenisLabel = jenisLabel(out.tx.jenis)
                        testResult.value =
                            "Cocok (bawaan $walletLabel): $jenisLabel · ${Rupiah.format(out.tx.nominal)} · ${out.tx.keterangan}"
                        return
                    }
                    ParseOutcome.Ignored -> if (tier1IgnoredLabel == null) {
                        tier1IgnoredLabel = WalletCatalog.presetForPackage(pkg)?.nama ?: parser.id
                    }
                    ParseOutcome.NotMine -> Unit
                }
            }
        }

        // Tier 2: User-saved rules evaluated per package with full list for runtime parity
        var tier2IgnoredLabel: String? = null
        for ((pkg, rulesForPkg) in latestRules.groupBy { it.packageName }) {
            val raw = RawNotification(
                id = "test",
                packageName = pkg,
                sbnKey = "test",
                title = title,
                text = sample,
                bigText = sample,
                postTime = now,
                contentHash = "test",
                parseState = ParseState.BARU,
                receivedAt = now,
            )
            when (val out = NotificationTemplateEngine.match(raw, rulesForPkg)) {
                is ParseOutcome.Parsed -> {
                    val walletLabel = latestWalletNames[out.tx.walletId]
                        ?: WalletCatalog.byId(out.tx.walletId)?.nama
                        ?: out.tx.walletId
                    val jenisLabel = jenisLabel(out.tx.jenis)
                    testResult.value =
                        "Cocok ($walletLabel): $jenisLabel · ${Rupiah.format(out.tx.nominal)} · ${out.tx.keterangan}"
                    return
                }
                ParseOutcome.Ignored -> if (tier2IgnoredLabel == null) {
                    tier2IgnoredLabel = rulesForPkg.firstNotNullOfOrNull { latestWalletNames[it.walletId] }
                        ?: WalletCatalog.presetForPackage(pkg)?.nama
                        ?: "pola tersimpan"
                }
                ParseOutcome.NotMine -> Unit
            }
        }

        val ignoredLabel = tier2IgnoredLabel ?: tier1IgnoredLabel
        testResult.value = if (ignoredLabel != null) {
            "Cocok: Diabaikan ($ignoredLabel)"
        } else {
            "Belum cocok dengan pola bawaan maupun pola tersimpan."
        }
    }

    private fun jenisLabel(jenis: Jenis): String = when (jenis) {
        Jenis.MASUK -> "Masuk"
        Jenis.KELUAR -> "Keluar"
        Jenis.PINDAH_DOMPET -> "Pindah dompet"
        Jenis.KOREKSI_NAIK, Jenis.KOREKSI_TURUN -> "Koreksi"
    }
}
