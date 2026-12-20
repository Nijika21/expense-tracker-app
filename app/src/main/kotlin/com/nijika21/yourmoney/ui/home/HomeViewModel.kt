package com.nijika21.yourmoney.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.BudgetRepository
import com.nijika21.yourmoney.data.repository.CaptureHealthRepository
import com.nijika21.yourmoney.data.repository.CaptureRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ParsingRepository
import com.nijika21.yourmoney.data.repository.RecurringRepository
import com.nijika21.yourmoney.domain.capture.SourceRegistry
import com.nijika21.yourmoney.domain.ledger.BudgetCalculator
import com.nijika21.yourmoney.domain.ledger.BudgetHealth
import com.nijika21.yourmoney.domain.ledger.PeriodTotals
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MonthlyBudget
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.RecurringBill
import com.nijika21.yourmoney.domain.model.RecurringSchedule
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.WalletCatalog
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.parser.GenericFallbackExtractor
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.domain.time.dayWindow
import com.nijika21.yourmoney.domain.time.monthWindow
import com.nijika21.yourmoney.platform.apps.InstalledWalletDetector
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.components.TxRowUi
import com.nijika21.yourmoney.ui.format.dayBadge
import com.nijika21.yourmoney.ui.format.displayKeterangan
import com.nijika21.yourmoney.ui.format.formatClock
import com.nijika21.yourmoney.ui.format.formatDay
import com.nijika21.yourmoney.ui.format.formatHero
import com.nijika21.yourmoney.ui.format.formatRowAmount
import com.nijika21.yourmoney.ui.format.formatSignedBare
import com.nijika21.yourmoney.ui.format.waktuLagi
import com.nijika21.yourmoney.ui.review.ReviewNotificationUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class DuplicateTwinUi(
    val keterangan: String,
    val amount: String,
    val meta: String,
)

data class DuplicateRowUi(
    val id: String,
    val keterangan: String,
    val amount: String,
    val meta: String,
    val twin: DuplicateTwinUi? = null,
)

data class DetectedNewAppUi(
    val presetId: String,
    val nama: String,
)

data class HomeUiState(
    val hariLabel: String = "",
    val totalSaldo: String = formatHero(0),
    val totalSaldoRaw: Long = 0L,
    val keluarHariIni: String = Rupiah.grouped(0),
    val keluarHariIniRaw: Long = 0L,
    val masukHariIni: String = Rupiah.grouped(0),
    val masukHariIniRaw: Long = 0L,
    val koreksiHariIni: String? = null,
    val nonTunaiOtomatis: List<TxRowUi> = emptyList(),
    val nonTunaiManual: List<TxRowUi> = emptyList(),
    val tunaiManual: List<TxRowUi> = emptyList(),
    val tunaiOtomatis: List<TxRowUi> = emptyList(),
    val duplicateQuestions: List<DuplicateRowUi> = emptyList(),
    val unmatched: List<TxRowUi> = emptyList(),
    val pendingReviews: List<ReviewNotificationUi> = emptyList(),
    val activeWalletChoices: List<WalletChoice> = emptyList(),
    val detectedNewApp: DetectedNewAppUi? = null,
    val safeToSpendLabel: String? = null,
    val safeToSpendHealth: BudgetHealth = BudgetHealth.HEALTHY,
    val safeToSpendDetail: String? = null,
    val openTalanganCount: Int = 0,
    val openTalanganTotal: String? = null,
    val budgetSummaryLabel: String = "Atur",
    val recurringDueCount: Int = 0,
    val loading: Boolean = true,
) {
    val hariKosong: Boolean
        get() = nonTunaiOtomatis.isEmpty() &&
            nonTunaiManual.isEmpty() &&
            tunaiManual.isEmpty() &&
            tunaiOtomatis.isEmpty()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val ledger: LedgerRepository,
    private val budgetRepository: BudgetRepository,
    private val recurringRepository: RecurringRepository,
    private val parsing: ParsingRepository,
    private val capture: CaptureRepository,
    private val captureHealth: CaptureHealthRepository,
    private val detector: InstalledWalletDetector,
    private val time: TimeProvider,
) : ViewModel() {

    private val installedPresetIds = MutableStateFlow<Set<String>>(emptySet())
    private val dayRefresh = MutableStateFlow(0)

    private val todayFlow: Flow<LocalDate> = flow {
        while (true) {
            val today = time.today()
            emit(today)
            val nextMidnight = today.plusDays(1).atStartOfDay(time.zone()).toInstant().toEpochMilli()
            val waitMs = (nextMidnight - time.nowMillis() + 50L).coerceAtLeast(1_000L)
            delay(waitMs)
        }
    }

    private val activeToday: Flow<LocalDate> = combine(todayFlow, dayRefresh) { _, _ ->
        time.today()
    }.distinctUntilChanged()

    init {
        refreshDetectedNewApps()
    }

    fun refreshOnResume() {
        dayRefresh.update { it + 1 }
        refreshDetectedNewApps()
    }

    fun refreshDetectedNewApps() {
        viewModelScope.launch {
            val found = runCatching { detector.detectInstalledWalletIds() }.getOrDefault(emptySet())
            installedPresetIds.value = found
        }
    }

    /** Switches to the new local day automatically at midnight and on resume. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val homeTransactions: Flow<List<Transaction>> = activeToday.flatMapLatest { date ->
        val window = time.dayWindow(date)
        ledger.observeHome(window.from, window.until)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val monthTransactions: Flow<List<Transaction>> = activeToday.flatMapLatest { date ->
        val window = time.monthWindow(date)
        ledger.observeBetween(window.from, window.until)
    }

    private data class HomeExtras(
        val today: LocalDate,
        val unrecognized: List<RawNotification>,
        val installed: Set<String>,
        val dismissed: Set<String>,
    )

    private data class PlanningExtras(
        val monthTransactions: List<Transaction>,
        val budgets: List<MonthlyBudget>,
        val openTalangan: List<Transaction>,
        val recurringBills: List<RecurringBill>,
    )

    private val extrasFlow = combine(
        activeToday,
        capture.observeUnrecognized(20),
        installedPresetIds,
        captureHealth.dismissedDetectedWalletIds,
    ) { today, raws, installed, dismissed ->
        HomeExtras(today, raws, installed, dismissed)
    }

    private val planningFlow: Flow<PlanningExtras> = combine(
        monthTransactions,
        budgetRepository.observeBudgets(),
        ledger.observeOpenTalangan(),
        recurringRepository.observeAll(),
    ) { monthTxs, budgets, openTalangan, recurringBills ->
        PlanningExtras(monthTxs, budgets, openTalangan, recurringBills)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        ledger.observeAllWallets(),
        homeTransactions,
        ledger.observeDuplicateQuestions(),
        ledger.observeUnmatched(),
        combine(extrasFlow, planningFlow) { extras, planning -> extras to planning },
    ) { allWallets, transaksi, duplicates, unmatched, (extras, planning) ->
        val (today, unrecognized, installed, dismissed) = extras
        val wallets = allWallets.filter { it.wallet.aktif }
        val zone = time.zone()
        val now = time.nowMillis()
        val dayMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
        fun dayOf(tx: Transaction): LocalDate =
            tx.tanggalTransaksi?.let { LocalDate.ofEpochDay(it) }
                ?: LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone)

        val totals = PeriodTotals.of(transaksi.filter { !dayOf(it).isAfter(today) })
        val homeIds = transaksi.mapTo(HashSet()) { it.id }
        val walletNames = allWallets.associate { it.wallet.id to it.wallet.nama }
        fun walletName(walletId: String) = walletNames[walletId] ?: walletId

        fun txRow(
            tx: Transaction,
            displayJenis: Jenis = tx.jenis,
            walletLabel: String = if (tx.jenis == Jenis.PINDAH_DOMPET && tx.walletTujuanId != null) {
                "${walletName(tx.walletId)} \u2192 ${walletName(tx.walletTujuanId)}"
            } else {
                walletName(tx.walletId)
            },
            includeBiaya: Boolean = true,
        ) = TxRowUi(
            id = tx.id,
            keterangan = displayKeterangan(tx.keterangan, tx.jenis),
            walletAndTime = "$walletLabel · ${formatClock(tx.waktu, zone)}",
            catatan = tx.catatan,
            amount = formatRowAmount(displayJenis, tx.nominal),
            jenis = displayJenis,
            manual = false,
            diedit = tx.editedAt != null,
            dateBadge = dayBadge(tx.tanggalTransaksi, tx.waktu, today, zone)
                ?: waktuLagi(tx.tanggalTransaksi, tx.waktu, now, today, zone),
            biayaBadge = if (includeBiaya) {
                tx.biayaAdmin.takeIf { it > 0L }?.let { "Biaya ${Rupiah.grouped(it)}" }
            } else {
                null
            },
        )

        val nonTunaiOtomatis = mutableListOf<TxRowUi>()
        val nonTunaiManual = mutableListOf<TxRowUi>()
        val tunaiManual = mutableListOf<TxRowUi>()
        val tunaiOtomatis = mutableListOf<TxRowUi>()

        for (tx in transaksi) {
            val isCashTransfer = tx.jenis == Jenis.PINDAH_DOMPET &&
                (tx.walletId == WalletIds.TUNAI || tx.walletTujuanId == WalletIds.TUNAI)

            if (isCashTransfer) {
                val nonCashWalletId = if (tx.walletId == WalletIds.TUNAI) {
                    tx.walletTujuanId ?: tx.walletId
                } else {
                    tx.walletId
                }
                val nonCashJenis = if (tx.walletTujuanId == nonCashWalletId) Jenis.MASUK else Jenis.KELUAR
                val cashJenis = if (tx.walletTujuanId == WalletIds.TUNAI) Jenis.MASUK else Jenis.KELUAR

                val nonCashRow = txRow(
                    tx = tx,
                    displayJenis = nonCashJenis,
                    walletLabel = walletName(nonCashWalletId),
                    includeBiaya = true,
                )
                val cashRow = txRow(
                    tx = tx,
                    displayJenis = cashJenis,
                    walletLabel = walletName(WalletIds.TUNAI),
                    includeBiaya = false,
                )
                if (tx.sumber == Sumber.OTOMATIS) {
                    nonTunaiOtomatis += nonCashRow
                    tunaiOtomatis += cashRow
                } else {
                    nonTunaiManual += nonCashRow
                    tunaiManual += cashRow
                }
            } else if (tx.walletId == WalletIds.TUNAI) {
                val row = txRow(tx)
                if (tx.sumber == Sumber.OTOMATIS) tunaiOtomatis += row else tunaiManual += row
            } else {
                val row = txRow(tx)
                if (tx.sumber == Sumber.OTOMATIS) nonTunaiOtomatis += row else nonTunaiManual += row
            }
        }

        val totalRaw = wallets.sumOf { it.saldo }
        val activeIds = wallets.mapTo(HashSet()) { it.wallet.id }
        val customPkgToWallet = wallets.mapNotNull { w ->
            w.wallet.packageHint?.trim()?.takeIf { it.isNotEmpty() }?.let { it to w.wallet.id }
        }.toMap()

        val pendingReviews = unrecognized.mapNotNull { raw ->
            val walletId = SourceRegistry.walletFor(raw.packageName)
                ?: customPkgToWallet[raw.packageName]
                ?: return@mapNotNull null
            if (walletId !in activeIds) return@mapNotNull null
            val name = walletName(walletId)
            val draft = GenericFallbackExtractor.extract(raw, name)
            val rawBody = raw.bigText?.takeIf { it.isNotBlank() } ?: raw.text.orEmpty()
            val snippet = rawBody.ifBlank { raw.title.orEmpty() }.take(80)
            ReviewNotificationUi(
                id = raw.id,
                raw = raw,
                walletId = walletId,
                walletName = name,
                timeLabel = formatClock(raw.postTime, zone),
                snippet = snippet,
                draft = draft,
            )
        }

        val detectedNewApp = WalletCatalog.presets.firstOrNull { preset ->
            preset.id in installed && preset.id !in activeIds && preset.id !in dismissed
        }?.let { DetectedNewAppUi(presetId = it.id, nama = it.nama) }

        val duplicateQuestions = duplicates
            .filter { it.id in homeIds }
            .map { row ->
                val twinUi = runCatching { ledger.findDuplicateTwin(row) }.getOrNull()?.let { twin ->
                    val twinWalletLabel = if (twin.jenis == Jenis.PINDAH_DOMPET && twin.walletTujuanId != null) {
                        "${walletName(twin.walletId)} \u2192 ${walletName(twin.walletTujuanId)}"
                    } else {
                        walletName(twin.walletId)
                    }
                    DuplicateTwinUi(
                        keterangan = displayKeterangan(twin.keterangan, twin.jenis),
                        amount = formatRowAmount(twin.jenis, twin.nominal),
                        meta = "$twinWalletLabel · ${formatClock(twin.waktu, zone)}",
                    )
                }
                DuplicateRowUi(
                    id = row.id,
                    keterangan = displayKeterangan(row.keterangan, row.jenis),
                    amount = formatRowAmount(row.jenis, row.nominal),
                    meta = "${walletName(row.walletId)} · ${formatClock(row.waktu, zone)}",
                    twin = twinUi,
                )
            }

        val ym = YearMonth.from(today)
        val unpaidCommitments = RecurringSchedule.unpaidCommitmentsForMonth(planning.recurringBills, ym)
        val recurringDueCount = RecurringSchedule.dueSoonBills(planning.recurringBills, today).size +
            RecurringSchedule.overdueBills(planning.recurringBills, today).size
        val budgetSummary = BudgetCalculator.calculate(
            yearMonth = ym,
            today = today,
            monthTransactions = planning.monthTransactions,
            budgets = planning.budgets,
            recurringCommitments = unpaidCommitments,
        )
        val safePerDay = budgetSummary.safeToSpendPerDay
        val safeToSpendLabel = safePerDay?.let {
            if (it < 0L) "Melebihi budget" else "${Rupiah.format(it)}/hari"
        }
        val safeToSpendDetail = safePerDay?.let { "Sisa ${budgetSummary.remainingDays} hari" }
        val budgetSummaryLabel = if (budgetSummary.globalLimit != null) {
            "${budgetSummary.usedPercent}%"
        } else {
            "Atur"
        }
        val openTalanganCount = planning.openTalangan.size
        val openTalanganTotal = if (openTalanganCount > 0) {
            Rupiah.format(planning.openTalangan.sumOf { it.nominal })
        } else {
            null
        }

        HomeUiState(
            hariLabel = formatDay(dayMillis, zone).replaceFirstChar { it.uppercase() },
            totalSaldo = formatHero(totalRaw),
            totalSaldoRaw = totalRaw,
            keluarHariIni = Rupiah.grouped(totals.keluar),
            keluarHariIniRaw = totals.keluar,
            masukHariIni = Rupiah.grouped(totals.masuk),
            masukHariIniRaw = totals.masuk,
            koreksiHariIni = totals.koreksi.takeIf { it != 0L }?.let { formatSignedBare(it) },
            nonTunaiOtomatis = nonTunaiOtomatis,
            nonTunaiManual = nonTunaiManual,
            tunaiManual = tunaiManual,
            tunaiOtomatis = tunaiOtomatis,
            duplicateQuestions = duplicateQuestions,
            unmatched = unmatched.filter { it.id in homeIds }.map { row ->
                val label = when (row.jenis) {
                    Jenis.KELUAR -> "${walletName(row.walletId)} \u2192 ?"
                    Jenis.MASUK -> "? \u2192 ${walletName(row.walletId)}"
                    else -> displayKeterangan(row.keterangan, row.jenis)
                }
                TxRowUi(
                    id = row.id,
                    keterangan = label,
                    walletAndTime = formatClock(row.waktu, zone),
                    catatan = null,
                    amount = formatRowAmount(row.jenis, row.nominal),
                    jenis = row.jenis,
                )
            },
            pendingReviews = pendingReviews,
            activeWalletChoices = wallets.map { WalletChoice(it.wallet.id, it.wallet.nama) },
            detectedNewApp = detectedNewApp,
            safeToSpendLabel = safeToSpendLabel,
            safeToSpendHealth = budgetSummary.health,
            safeToSpendDetail = safeToSpendDetail,
            openTalanganCount = openTalanganCount,
            openTalanganTotal = openTalanganTotal,
            budgetSummaryLabel = budgetSummaryLabel,
            recurringDueCount = recurringDueCount,
            loading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun answerDuplicate(id: String, sameTransaction: Boolean) {
        viewModelScope.launch { parsing.answerDuplicateQuestion(id, sameTransaction) }
    }

    fun activateDetectedWallet(presetId: String, onActivated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val activated = runCatching { ledger.activatePresetWallet(presetId) }.isSuccess
            refreshDetectedNewApps()
            if (activated) onActivated(presetId)
        }
    }

    fun dismissDetectedWallet(presetId: String) {
        viewModelScope.launch {
            runCatching { captureHealth.dismissDetectedWallet(presetId) }
        }
    }

    fun confirmReview(
        raw: RawNotification,
        walletId: String,
        jenis: Jenis,
        walletTujuanId: String?,
        nominal: Long,
        biayaAdmin: Long,
        keterangan: String,
        rememberPattern: Boolean,
    ) {
        viewModelScope.launch {
            runCatching {
                parsing.confirmReviewNotification(
                    raw = raw,
                    walletId = walletId,
                    jenis = jenis,
                    nominal = nominal,
                    keterangan = keterangan,
                    rememberPattern = rememberPattern,
                    walletTujuanId = walletTujuanId,
                    biayaAdmin = biayaAdmin,
                )
            }
        }
    }

    fun ignoreReview(raw: RawNotification, rememberIgnore: Boolean) {
        viewModelScope.launch {
            runCatching { parsing.ignoreReviewNotification(raw, rememberIgnore) }
        }
    }
}
