package com.nijika21.yourmoney.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.room.withTransaction
import com.nijika21.yourmoney.data.db.YourMoneyDatabase
import com.nijika21.yourmoney.data.db.dao.CustomParserRuleDao
import com.nijika21.yourmoney.data.db.dao.ReconcileDao
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import com.nijika21.yourmoney.data.db.dao.WalletBalanceRow
import com.nijika21.yourmoney.data.db.dao.WalletDao
import com.nijika21.yourmoney.data.db.entity.ReconcileEventEntity
import com.nijika21.yourmoney.data.db.entity.TransactionEntity
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.data.db.entity.toEntity
import com.nijika21.yourmoney.domain.matcher.TransferMatcher
import com.nijika21.yourmoney.domain.model.DupState
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.TalanganState
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.TransactionSort
import com.nijika21.yourmoney.domain.model.Wallet
import com.nijika21.yourmoney.domain.model.WalletCatalog
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.model.WalletWithBalance
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import com.nijika21.yourmoney.domain.parser.ParsedTransaction
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.widget.WidgetRefreshTrigger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class CustomWalletSpec(
    val id: String,
    val nama: String,
    val jenis: WalletJenis,
    val linkedPackageName: String? = null,
    val currencyCode: String = "IDR",
    val exchangeRateToIdr: Long = 1L,
)

/** Read/write gateway for wallets, transactions, and reconciliation events. */
@Singleton
class LedgerRepository {
    private val walletDao: WalletDao
    private val transactionDao: TransactionDao
    private val reconcileDao: ReconcileDao
    private val customRuleDao: CustomParserRuleDao?
    private val allowlistCache: AllowlistCache?
    private val time: TimeProvider
    private val db: YourMoneyDatabase?
    private val widgetRefreshTrigger: WidgetRefreshTrigger?

    @Inject
    constructor(
        walletDao: WalletDao,
        transactionDao: TransactionDao,
        reconcileDao: ReconcileDao,
        customRuleDao: CustomParserRuleDao,
        allowlistCache: AllowlistCache,
        time: TimeProvider,
        db: YourMoneyDatabase,
        widgetRefreshTrigger: WidgetRefreshTrigger,
    ) {
        this.walletDao = walletDao
        this.transactionDao = transactionDao
        this.reconcileDao = reconcileDao
        this.customRuleDao = customRuleDao
        this.allowlistCache = allowlistCache
        this.time = time
        this.db = db
        this.widgetRefreshTrigger = widgetRefreshTrigger
    }

    constructor(
        walletDao: WalletDao,
        transactionDao: TransactionDao,
        reconcileDao: ReconcileDao,
        time: TimeProvider,
        customRuleDao: CustomParserRuleDao? = null,
        allowlistCache: AllowlistCache? = null,
        widgetRefreshTrigger: WidgetRefreshTrigger? = null,
    ) {
        this.walletDao = walletDao
        this.transactionDao = transactionDao
        this.reconcileDao = reconcileDao
        this.customRuleDao = customRuleDao
        this.allowlistCache = allowlistCache
        this.time = time
        this.db = null
        this.widgetRefreshTrigger = widgetRefreshTrigger
    }

    private suspend inline fun <T> inTransaction(crossinline block: suspend () -> T): T =
        if (db != null) db.withTransaction { block() } else block()

    fun observeWallets(): Flow<List<WalletWithBalance>> =
        walletDao.observeWithBalances().map { rows -> rows.map(::mapWalletRow) }

    fun observeAllWallets(): Flow<List<WalletWithBalance>> =
        walletDao.observeAllWithBalances().map { rows -> rows.map(::mapWalletRow) }

    private fun mapWalletRow(row: WalletBalanceRow): WalletWithBalance {
        val isForeign = CurrencyFormat.isForeign(row.currencyCode)
        val saldo = if (isForeign) {
            CurrencyFormat.toIdr(row.nativeSaldo, row.currencyCode, row.exchangeRateToIdr)
        } else {
            row.saldo
        }
        val nativeSaldo = if (isForeign) row.nativeSaldo else row.saldo
        return WalletWithBalance(
            wallet = Wallet(
                id = row.id,
                nama = row.nama,
                jenis = WalletJenis.valueOf(row.jenis),
                terhubung = row.terhubung,
                saldoAwal = row.saldoAwal,
                urutan = row.urutan,
                packageHint = row.packageHint,
                aktif = row.aktif,
                reportedBalance = row.reportedBalance,
                reportedBalanceAt = row.reportedBalanceAt,
                currencyCode = row.currencyCode,
                exchangeRateToIdr = row.exchangeRateToIdr,
                parentWalletId = row.parentWalletId,
            ),
            saldo = saldo,
            pernahOtomatis = row.pernahOtomatis,
            nativeSaldo = nativeSaldo,
        )
    }

    /** Returns true when the wallet is active (or DB is completely unseeded in unit tests). */
    suspend fun isWalletActive(walletId: String): Boolean {
        val active = walletDao.isActive(walletId)
        if (active != null) return active
        return walletDao.allIds().isEmpty()
    }

    /** Soft-archives or re-activates a wallet; Tunai always remains active. */
    suspend fun setWalletAktif(walletId: String, aktif: Boolean) {
        if (walletId == WalletIds.TUNAI && !aktif) return
        walletDao.setAktif(walletId, aktif)
        allowlistCache?.refreshNow()
        widgetRefreshTrigger?.requestRefresh()
    }

    /** Updates currency and IDR conversion rate for a wallet and aligns its sub-wallets. */
    suspend fun setWalletCurrency(walletId: String, currencyCode: String, exchangeRateToIdr: Long) {
        require(walletId != WalletIds.TUNAI) { "Mata uang dompet tunai harus IDR." }
        val code = CurrencyFormat.byCode(currencyCode).code
        val rate = if (CurrencyFormat.isForeign(code)) {
            exchangeRateToIdr.also { require(it >= 1L) { "Kurs harus minimal Rp1." } }
        } else {
            1L
        }
        inTransaction {
            walletDao.updateCurrency(walletId, code, rate)
            for (child in walletDao.childrenOf(walletId)) {
                walletDao.updateCurrency(child.id, code, rate)
            }
        }
        widgetRefreshTrigger?.requestRefresh()
    }

    /** Creates a single-level sub-wallet inheriting type, capture status, and currency from its parent. */
    suspend fun addSubWallet(parentWalletId: String, nama: String): Wallet {
        val wallet = inTransaction {
            require(parentWalletId != WalletIds.TUNAI) { "Dompet tunai tidak dapat memiliki kantong." }
            val parent = requireNotNull(walletDao.byId(parentWalletId)) { "Dompet induk tidak ditemukan." }
            require(parent.aktif) { "Dompet induk harus aktif." }
            require(parent.parentWalletId == null) { "Kantong hanya mendukung satu tingkat." }

            val cleaned = nama.trim().take(MAX_WALLET_NAME_LEN)
            require(cleaned.isNotEmpty()) { "Nama kantong wajib diisi." }

            val existing = walletDao.all()
            require(existing.none { it.nama.equals(cleaned, ignoreCase = true) }) {
                "Dompet atau kantong \"$cleaned\" sudah ada."
            }

            val nextOrder = maxOf(walletDao.maxUrutan() ?: WalletCatalog.presets.size, WalletCatalog.presets.size) + 1
            val created = Wallet(
                id = "pocket_${UUID.randomUUID().toString().take(8)}",
                nama = cleaned,
                jenis = WalletJenis.valueOf(parent.jenis),
                terhubung = parent.terhubung,
                saldoAwal = 0L,
                urutan = nextOrder,
                packageHint = null,
                aktif = true,
                currencyCode = parent.currencyCode,
                exchangeRateToIdr = parent.exchangeRateToIdr,
                parentWalletId = parent.id,
            )
            walletDao.insert(created.toEntity())
            created
        }
        allowlistCache?.refreshNow()
        widgetRefreshTrigger?.requestRefresh()
        return wallet
    }

    /** Returns active sub-wallets belonging to [parentWalletId]. */
    suspend fun activeSubWalletsOf(parentWalletId: String): List<Wallet> =
        walletDao.childrenOf(parentWalletId)
            .filter { it.aktif }
            .map { it.toDomain() }

    /** Activates a catalog preset wallet (inserting it on demand if not yet in the database). */
    suspend fun activatePresetWallet(presetId: String): Wallet {
        val wallet = inTransaction {
            val preset = requireNotNull(WalletCatalog.byId(presetId)) { "Preset dompet tidak dikenal." }
            val existing = walletDao.all().firstOrNull { it.id == preset.id }
            if (existing != null) {
                if (!existing.aktif) walletDao.setAktif(existing.id, true)
                return@inTransaction existing.toDomain().copy(aktif = true)
            }
            val created = Wallet(
                id = preset.id,
                nama = preset.nama,
                jenis = preset.jenis,
                terhubung = true,
                saldoAwal = 0L,
                urutan = preset.urutan,
                packageHint = preset.primaryPackage,
                aktif = true,
                currencyCode = preset.defaultCurrencyCode,
                exchangeRateToIdr = preset.defaultExchangeRateToIdr,
            )
            walletDao.insert(created.toEntity())
            created
        }
        allowlistCache?.refreshNow()
        widgetRefreshTrigger?.requestRefresh()
        return wallet
    }

    /** Adds a custom wallet (manual or linked to an installed app package) or re-activates an archived match. */
    suspend fun addCustomWallet(
        nama: String,
        jenis: WalletJenis,
        linkedPackageName: String? = null,
        currencyCode: String = "IDR",
        exchangeRateToIdr: Long = 1L,
    ): Wallet {
        val (normCurrency, normRate) = normalizeCurrency(currencyCode, exchangeRateToIdr)
        val wallet = inTransaction {
            val cleaned = nama.trim().take(MAX_WALLET_NAME_LEN)
            require(cleaned.isNotEmpty()) { "Nama dompet wajib diisi." }
            require(jenis != WalletJenis.CASH) { "Dompet tunai sudah tersedia." }

            val cleanedPkg = linkedPackageName?.trim()?.takeIf { it.isNotEmpty() }
            val existing = walletDao.all()
            val match = existing.firstOrNull { it.nama.equals(cleaned, ignoreCase = true) }
            if (match != null) {
                require(!match.aktif) { "Dompet \"$cleaned\" sudah ada." }
                if (WalletCatalog.byId(match.id) == null && match.id != WalletIds.TUNAI) {
                    walletDao.updateDetails(
                        id = match.id,
                        nama = cleaned,
                        jenis = jenis.name,
                        terhubung = cleanedPkg != null,
                        packageHint = cleanedPkg,
                        aktif = true,
                    )
                    walletDao.updateCurrency(match.id, normCurrency, normRate)
                    return@inTransaction Wallet(
                        id = match.id,
                        nama = cleaned,
                        jenis = jenis,
                        terhubung = cleanedPkg != null,
                        saldoAwal = match.saldoAwal,
                        urutan = match.urutan,
                        packageHint = cleanedPkg,
                        aktif = true,
                        reportedBalance = match.reportedBalance,
                        reportedBalanceAt = match.reportedBalanceAt,
                        currencyCode = normCurrency,
                        exchangeRateToIdr = normRate,
                        parentWalletId = match.parentWalletId,
                    )
                }
                walletDao.setAktif(match.id, true)
                return@inTransaction match.toDomain().copy(aktif = true)
            }

            val nextOrder = maxOf(walletDao.maxUrutan() ?: WalletCatalog.presets.size, WalletCatalog.presets.size) + 1
            val created = Wallet(
                id = "custom_${UUID.randomUUID().toString().take(8)}",
                nama = cleaned,
                jenis = jenis,
                terhubung = cleanedPkg != null,
                saldoAwal = 0L,
                urutan = nextOrder,
                packageHint = cleanedPkg,
                aktif = true,
                currencyCode = normCurrency,
                exchangeRateToIdr = normRate,
            )
            walletDao.insert(created.toEntity())
            created
        }
        allowlistCache?.refreshNow()
        widgetRefreshTrigger?.requestRefresh()
        return wallet
    }

    /** Updates editable metadata for a custom wallet and refreshes the listener allowlist. */
    suspend fun updateCustomWallet(
        walletId: String,
        nama: String,
        jenis: WalletJenis,
        linkedPackageName: String? = null,
        currencyCode: String = "IDR",
        exchangeRateToIdr: Long = 1L,
    ): Wallet {
        val (normCurrency, normRate) = normalizeCurrency(currencyCode, exchangeRateToIdr)
        val updated = inTransaction {
            require(WalletCatalog.byId(walletId) == null && walletId != WalletIds.TUNAI) {
                "Hanya dompet kustom yang dapat diubah."
            }
            val cleaned = nama.trim().take(MAX_WALLET_NAME_LEN)
            require(cleaned.isNotEmpty()) { "Nama dompet wajib diisi." }
            require(jenis != WalletJenis.CASH) { "Dompet tunai sudah tersedia." }

            val existing = walletDao.all()
            val current = existing.firstOrNull { it.id == walletId }
                ?: error("Dompet tidak ditemukan.")
            require(existing.none { it.id != walletId && it.nama.equals(cleaned, ignoreCase = true) }) {
                "Dompet \"$cleaned\" sudah ada."
            }
            val cleanedPkg = linkedPackageName?.trim()?.takeIf { it.isNotEmpty() }
            walletDao.updateDetails(
                id = walletId,
                nama = cleaned,
                jenis = jenis.name,
                terhubung = cleanedPkg != null,
                packageHint = cleanedPkg,
                aktif = current.aktif,
            )
            walletDao.updateCurrency(walletId, normCurrency, normRate)
            Wallet(
                id = current.id,
                nama = cleaned,
                jenis = jenis,
                terhubung = cleanedPkg != null,
                saldoAwal = current.saldoAwal,
                urutan = current.urutan,
                packageHint = cleanedPkg,
                aktif = current.aktif,
                reportedBalance = current.reportedBalance,
                reportedBalanceAt = current.reportedBalanceAt,
                currencyCode = normCurrency,
                exchangeRateToIdr = normRate,
                parentWalletId = current.parentWalletId,
            )
        }
        allowlistCache?.refreshNow()
        widgetRefreshTrigger?.requestRefresh()
        return updated
    }

    /** True only for custom wallets with zero referencing transactions. */
    suspend fun canHardDeleteWallet(walletId: String): Boolean =
        WalletCatalog.byId(walletId) == null &&
            walletId != WalletIds.TUNAI &&
            transactionDao.countForWallet(walletId) == 0

    /** Hard-deletes a custom wallet and its rules/reconcile logs when no transactions reference it. */
    suspend fun deleteCustomWalletPermanently(walletId: String): Boolean {
        val deleted = inTransaction {
            if (WalletCatalog.byId(walletId) != null || walletId == WalletIds.TUNAI) {
                return@inTransaction false
            }
            if (transactionDao.countForWallet(walletId) != 0) {
                return@inTransaction false
            }
            customRuleDao?.deleteByWalletId(walletId)
            reconcileDao.deleteByWalletId(walletId)
            walletDao.deleteById(walletId)
            true
        }
        if (deleted) {
            allowlistCache?.refreshNow()
            widgetRefreshTrigger?.requestRefresh()
        }
        return deleted
    }

    /** Atomically applies onboarding preset selections, custom wallets, and optional opening balances. */
    suspend fun applyOnboardingSelection(
        selectedBuiltInIds: Set<String>,
        customWallets: List<CustomWalletSpec> = emptyList(),
        saldoAwalById: Map<String, Long> = emptyMap(),
    ): Map<String, String> {
        val resolved = inTransaction {
            ensureTunaiExists()
            val existing = walletDao.all().toMutableList()
            val existingById = existing.associateBy { it.id }

            // Activate selected catalog presets (inserting on demand); deactivate unselected existing presets.
            val catalogIds = WalletCatalog.presets.mapTo(HashSet()) { it.id }
            for (preset in WalletCatalog.presets) {
                val wanted = preset.id in selectedBuiltInIds
                val row = existingById[preset.id]
                if (wanted) {
                    if (row == null) {
                        val created = Wallet(
                            id = preset.id,
                            nama = preset.nama,
                            jenis = preset.jenis,
                            terhubung = true,
                            saldoAwal = 0L,
                            urutan = preset.urutan,
                            packageHint = preset.primaryPackage,
                            aktif = true,
                            currencyCode = preset.defaultCurrencyCode,
                            exchangeRateToIdr = preset.defaultExchangeRateToIdr,
                        ).toEntity()
                        walletDao.insert(created)
                        existing += created
                    } else if (!row.aktif) {
                        walletDao.setAktif(row.id, true)
                    }
                } else if (row != null && row.aktif) {
                    walletDao.setAktif(row.id, false)
                }
            }
            walletDao.setAktif(WalletIds.TUNAI, true)

            val keptCustomIds = HashSet<String>()
            val resolvedIds = HashMap<String, String>()
            var nextOrder = maxOf(walletDao.maxUrutan() ?: WalletCatalog.presets.size, WalletCatalog.presets.size) + 1

            for (spec in customWallets) {
                val cleaned = spec.nama.trim().take(MAX_WALLET_NAME_LEN)
                if (cleaned.isEmpty() || spec.jenis == WalletJenis.CASH) continue
                val cleanedPkg = spec.linkedPackageName?.trim()?.takeIf { it.isNotEmpty() }
                val existingMatch = existing.firstOrNull {
                    it.id == spec.id || it.nama.equals(cleaned, ignoreCase = true)
                }
                if (existingMatch != null) {
                    walletDao.setAktif(existingMatch.id, true)
                    keptCustomIds += existingMatch.id
                    resolvedIds[spec.id] = existingMatch.id
                } else {
                    val (normCurrency, normRate) = normalizeCurrency(spec.currencyCode, spec.exchangeRateToIdr)
                    val created = Wallet(
                        id = spec.id.ifBlank { "custom_${UUID.randomUUID().toString().take(8)}" },
                        nama = cleaned,
                        jenis = spec.jenis,
                        terhubung = cleanedPkg != null,
                        saldoAwal = 0L,
                        urutan = nextOrder++,
                        packageHint = cleanedPkg,
                        aktif = true,
                        currencyCode = normCurrency,
                        exchangeRateToIdr = normRate,
                    )
                    val entity = created.toEntity()
                    walletDao.insert(entity)
                    existing += entity
                    keptCustomIds += created.id
                    resolvedIds[spec.id] = created.id
                }
            }

            for (row in existing) {
                if (row.id != WalletIds.TUNAI && row.id !in catalogIds && row.id !in keptCustomIds) {
                    if (transactionDao.countForWallet(row.id) == 0) {
                        customRuleDao?.deleteByWalletId(row.id)
                        reconcileDao.deleteByWalletId(row.id)
                        walletDao.deleteById(row.id)
                    } else if (row.aktif) {
                        walletDao.setAktif(row.id, false)
                    }
                }
            }

            for ((rawId, amount) in saldoAwalById) {
                if (amount >= 0L) {
                    val targetId = resolvedIds[rawId] ?: rawId
                    walletDao.updateSaldoAwal(targetId, amount)
                }
            }
            resolvedIds
        }
        allowlistCache?.refreshNow()
        widgetRefreshTrigger?.requestRefresh()
        return resolved
    }

    fun observeBetween(from: Long, until: Long): Flow<List<Transaction>> =
        transactionDao.observeBetween(from, until).map { rows -> rows.map { it.toDomain() } }

    suspend fun betweenOnce(from: Long, until: Long): List<Transaction> =
        transactionDao.betweenOnce(from, until).map { it.toDomain() }

    /** Returns a Paging 3 stream of filtered transactions for Riwayat. */
    fun observePagedFiltered(
        from: Long,
        until: Long,
        walletId: String?,
        jenisFilter: String?,
        query: String?,
        sort: TransactionSort = TransactionSort.TERBARU,
    ): Flow<PagingData<Transaction>> = Pager(
        config = PagingConfig(pageSize = 30, enablePlaceholders = false),
        pagingSourceFactory = {
            val escapedQuery = query?.trim()?.takeIf { it.isNotEmpty() }
                ?.replace("\\", "\\\\")
                ?.replace("%", "\\%")
                ?.replace("_", "\\_")
            transactionDao.pagingFiltered(
                from = from,
                until = until,
                walletId = walletId,
                jenis = jenisFilter,
                query = escapedQuery,
                sortBy = sort.name,
            )
        },
    ).flow.map { page -> page.map { it.toDomain() } }

    fun observeHome(from: Long, until: Long): Flow<List<Transaction>> =
        transactionDao.observeHome(from, until).map { rows -> rows.map { it.toDomain() } }

    fun observeRecent(limit: Int = 50): Flow<List<Transaction>> =
        transactionDao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    fun observeTransaction(id: String): Flow<Transaction?> =
        transactionDao.observeById(id).map { it?.toDomain() }

    /** Records a manual transaction; forces `biayaAdmin = 0` for cash wallets. */
    suspend fun catat(
        jenis: Jenis,
        nominal: Long,
        walletId: String,
        keterangan: String,
        catatan: String? = null,
        waktu: Long = time.nowMillis(),
        walletTujuanId: String? = null,
        tanggalTransaksi: Long? = null,
        biayaAdmin: Long = 0L,
        categoryId: String? = null,
        talanganState: TalanganState? = null,
        originalAmount: Long? = null,
        rateSnapshot: Long? = null,
    ): Transaction {
        val now = time.nowMillis()
        val transaction = Transaction(
            id = UUID.randomUUID().toString(),
            jenis = jenis,
            nominal = nominal,
            biayaAdmin = effectiveBiayaAdmin(jenis, walletId, biayaAdmin),
            waktu = waktu,
            walletId = walletId,
            walletTujuanId = walletTujuanId,
            keterangan = keterangan,
            catatan = catatan?.trim()?.takeIf { it.isNotEmpty() },
            sumber = Sumber.MANUAL,
            categoryId = if (jenis == Jenis.KELUAR) categoryId else null,
            talanganState = if (jenis == Jenis.KELUAR) talanganState else null,
            tanggalTransaksi = tanggalTransaksi,
            originalAmount = originalAmount,
            rateSnapshot = if (originalAmount != null) rateSnapshot else null,
            createdAt = now,
        )
        require(transaction.movesMoneyCoherently) {
            "$jenis with walletTujuanId=$walletTujuanId would not balance"
        }
        if (jenis == Jenis.PINDAH_DOMPET) {
            require(walletId != walletTujuanId) { "Dompet asal dan tujuan tidak boleh sama" }
        }
        transactionDao.insert(transaction.toEntity())
        walletDao.clearReportedBalance(walletId)
        walletTujuanId?.let { walletDao.clearReportedBalance(it) }
        widgetRefreshTrigger?.requestRefresh()
        return transaction
    }

    /** Records a parser-generated transaction with provenance and updates optional bank-reported balance hints. */
    suspend fun catatOtomatis(
        parsed: ParsedTransaction,
        parserId: String,
        parserVersion: Int,
        rawNotificationId: String,
        categoryId: String? = null,
    ): Transaction {
        val parsedOriginal = parsed.originalAmount
        val parsedCurrency = parsed.currencyCode
        val effectiveNominal: Long
        val effectiveOriginal: Long?
        val effectiveRate: Long?
        if (parsedOriginal != null && parsedCurrency != null && CurrencyFormat.isForeign(parsedCurrency)) {
            val wallet = walletDao.byId(parsed.walletId)
            val rate = if (wallet != null &&
                wallet.currencyCode.equals(parsedCurrency, ignoreCase = true) &&
                wallet.exchangeRateToIdr >= 1L
            ) {
                wallet.exchangeRateToIdr
            } else {
                CurrencyFormat.defaultRateFor(parsedCurrency)
            }
            effectiveNominal = CurrencyFormat.toIdr(parsedOriginal, parsedCurrency, rate)
            effectiveOriginal = parsedOriginal
            effectiveRate = rate
        } else {
            effectiveNominal = parsed.nominal
            effectiveOriginal = parsedOriginal
            effectiveRate = null
        }
        val transaction = Transaction(
            id = UUID.randomUUID().toString(),
            jenis = parsed.jenis,
            nominal = effectiveNominal,
            biayaAdmin = parsed.biayaAdmin.coerceAtLeast(0L),
            waktu = parsed.waktu,
            walletId = parsed.walletId,
            walletTujuanId = parsed.walletTujuanId,
            keterangan = parsed.keterangan,
            sumber = Sumber.OTOMATIS,
            parserId = parserId,
            parserVersion = parserVersion,
            rawNotificationId = rawNotificationId,
            matchState = if (parsed.transferCandidate) MatchState.PENDING else null,
            categoryId = if (parsed.jenis == Jenis.KELUAR) categoryId else null,
            originalAmount = effectiveOriginal,
            rateSnapshot = effectiveRate,
            createdAt = time.nowMillis(),
        )
        require(transaction.movesMoneyCoherently) {
            "${parsed.jenis} from parser $parserId would not balance"
        }
        transactionDao.insert(transaction.toEntity())
        if (parsed.reportedBalance != null) {
            walletDao.updateReportedBalance(parsed.walletId, parsed.reportedBalance, parsed.waktu)
        } else {
            walletDao.clearReportedBalance(parsed.walletId)
        }
        parsed.walletTujuanId?.let { walletDao.clearReportedBalance(it) }
        widgetRefreshTrigger?.requestRefresh()
        return transaction
    }

    suspend fun liveBetween(from: Long, until: Long): List<Transaction> =
        transactionDao.liveBetween(from, until).map { it.toDomain() }

    suspend fun openCandidates(): List<Transaction> =
        transactionDao.openCandidates().map { it.toDomain() }

    suspend fun unresolved(): List<Transaction> =
        transactionDao.unresolved().map { it.toDomain() }

    fun observeDuplicateQuestions(): Flow<List<Transaction>> =
        transactionDao.observeDuplicateQuestions().map { rows -> rows.map { it.toDomain() } }

    fun observeUnmatched(): Flow<List<Transaction>> =
        transactionDao.observeUnmatched().map { rows -> rows.map { it.toDomain() } }

    suspend fun transaksi(id: String): Transaction? = transactionDao.byId(id)?.toDomain()

    suspend fun findDuplicateTwin(tx: Transaction): Transaction? {
        val groupId = tx.groupId ?: return null
        return transactionDao.byGroupId(groupId)
            .firstOrNull { it.id != tx.id }
            ?.toDomain()
    }

    suspend fun latestMutationBetween(from: Long, until: Long): Long? =
        transactionDao.latestMutationBetween(from, until)

    suspend fun sudahAdaUntukRaw(rawNotificationId: String): Boolean =
        transactionDao.existsForRaw(rawNotificationId)

    /** Persists only the resolution columns owned by Deduplicator/TransferMatcher. */
    suspend fun terapkanKeputusan(decided: Transaction, now: Long) {
        when {
            decided.deletedAt != null -> transactionDao.markDuplicateDeleted(
                id = decided.id,
                dupState = (decided.dupState ?: DupState.DUPLIKAT).name,
                groupId = decided.groupId,
                now = now,
            )

            decided.dupState != null -> transactionDao.setDupStateAndGroup(
                id = decided.id,
                dupState = decided.dupState.name,
                groupId = decided.groupId,
                now = now,
            )

            else -> transactionDao.setMatchState(decided.id, decided.matchState?.name, now)
        }
        widgetRefreshTrigger?.requestRefresh()
    }

    suspend fun tautkanKeGrup(id: String, groupId: String) =
        transactionDao.linkToGroupIfUnlinked(id, groupId)

    suspend fun terapkanPencocokan(merge: TransferMatcher.Merge) {
        transactionDao.applyMerge(
            pindah = merge.pindah.toEntity(),
            absorbed = merge.absorbed.toEntity(),
        )
        widgetRefreshTrigger?.requestRefresh()
    }

    /** Links a KELUAR/MASUK pair across different wallets into one PINDAH_DOMPET. */
    suspend fun gabungkanPindahDompet(
        firstId: String,
        secondId: String,
        biayaAdmin: Long,
        keterangan: String,
    ): Boolean {
        if (firstId == secondId) return false
        val first = transactionDao.byId(firstId)?.toDomain() ?: return false
        val second = transactionDao.byId(secondId)?.toDomain() ?: return false
        if (first.isDeleted || second.isDeleted) return false
        if (first.walletId == second.walletId) return false

        val (outTx, inTx) = when {
            first.jenis == Jenis.KELUAR && second.jenis == Jenis.MASUK -> first to second
            first.jenis == Jenis.MASUK && second.jenis == Jenis.KELUAR -> second to first
            else -> return false
        }

        val now = time.nowMillis()
        val groupId = outTx.groupId ?: inTx.groupId ?: UUID.randomUUID().toString()
        val transferNominal = minOf(outTx.nominal, inTx.nominal)
        val combinedNote = listOfNotNull(outTx.catatan, inTx.catatan)
            .distinct()
            .joinToString(" · ")
            .takeIf { it.isNotBlank() }

        // Keep the OTOMATIS row as survivor so rawNotificationId stays anchored.
        val survivor = if (inTx.sumber == Sumber.OTOMATIS && outTx.sumber == Sumber.MANUAL) inTx else outTx
        val victim = if (survivor.id == outTx.id) inTx else outTx

        val pindah = survivor.copy(
            jenis = Jenis.PINDAH_DOMPET,
            nominal = transferNominal,
            biayaAdmin = effectiveBiayaAdmin(Jenis.PINDAH_DOMPET, outTx.walletId, biayaAdmin),
            walletId = outTx.walletId,
            walletTujuanId = inTx.walletId,
            keterangan = keterangan,
            catatan = combinedNote,
            matchState = MatchState.MATCHED,
            groupId = groupId,
            editedAt = now,
        )
        val absorbed = victim.copy(
            matchState = MatchState.MATCHED,
            groupId = groupId,
            deletedAt = now,
            editedAt = now,
        )
        require(pindah.movesMoneyCoherently) { "merged transfer must have a destination wallet" }
        val merged = runCatching {
            transactionDao.applyMerge(pindah.toEntity(), absorbed.toEntity())
        }.isSuccess
        if (merged) widgetRefreshTrigger?.requestRefresh()
        return merged
    }

    /** Commits user-editable fields as one atomic update, skipping if unchanged. */
    suspend fun updateUserEdits(
        id: String,
        walletId: String,
        waktu: Long,
        tanggalTransaksi: Long?,
        catatan: String?,
        nominal: Long? = null,
        biayaAdmin: Long? = null,
        keterangan: String? = null,
        walletTujuanId: String? = null,
        categoryId: String? = null,
        updateCategory: Boolean = false,
        talanganState: TalanganState? = null,
        updateTalangan: Boolean = false,
    ) {
        val changed = inTransaction {
            val current = transactionDao.byId(id) ?: return@inTransaction false
            if (current.deletedAt != null) return@inTransaction false
            val now = time.nowMillis()
            val cleaned = catatan?.trim()?.takeIf { it.isNotEmpty() }
            val currentJenis = Jenis.valueOf(current.jenis)
            val isManual = current.sumber == Sumber.MANUAL.name
            val editable = isManual && !currentJenis.isKoreksi
            val effectiveNominal = if (editable && nominal != null && nominal > 0L) nominal else current.nominal
            val effectiveWallet = if (editable) walletId else current.walletId
            val effectiveTujuan = if (editable && currentJenis == Jenis.PINDAH_DOMPET) {
                walletTujuanId ?: current.walletTujuanId
            } else {
                current.walletTujuanId
            }
            if (currentJenis == Jenis.PINDAH_DOMPET && (effectiveTujuan.isNullOrBlank() || effectiveWallet == effectiveTujuan)) {
                throw IllegalArgumentException("Dompet asal dan tujuan tidak boleh sama.")
            }
            val effectiveWaktu = if (editable) waktu else current.waktu
            val effectiveTanggal = if (editable) tanggalTransaksi else current.tanggalTransaksi
            val effectiveKeterangan = if (editable && !keterangan.isNullOrBlank()) {
                keterangan.trim()
            } else {
                current.keterangan
            }
            val effectiveBiaya = if (currentJenis.isKoreksi) {
                0L
            } else {
                effectiveBiayaAdmin(currentJenis, effectiveWallet, biayaAdmin ?: current.biayaAdmin)
            }
            val canEditKeluarMeta = currentJenis == Jenis.KELUAR
            val categoryChanged = updateCategory && canEditKeluarMeta && categoryId != current.categoryId
            val wantTalangan = talanganState != null
            val talanganChanged = updateTalangan && canEditKeluarMeta && wantTalangan != (current.talanganState != null)
            val fieldsChanged = !(
                cleaned == current.catatan &&
                    effectiveNominal == current.nominal &&
                    effectiveBiaya == current.biayaAdmin &&
                    effectiveWallet == current.walletId &&
                    effectiveTujuan == current.walletTujuanId &&
                    effectiveWaktu == current.waktu &&
                    effectiveTanggal == current.tanggalTransaksi &&
                    effectiveKeterangan == current.keterangan
                )
            if (!fieldsChanged && !categoryChanged && !talanganChanged) return@inTransaction false
            if (fieldsChanged) {
                transactionDao.updateUserEdits(
                    id = id,
                    nominal = effectiveNominal,
                    biayaAdmin = effectiveBiaya,
                    walletId = effectiveWallet,
                    walletTujuanId = effectiveTujuan,
                    waktu = effectiveWaktu,
                    tanggalTransaksi = effectiveTanggal,
                    keterangan = effectiveKeterangan,
                    catatan = cleaned,
                    now = now,
                )
            }
            if (categoryChanged) {
                transactionDao.updateCategory(id, categoryId, now)
            }
            if (talanganChanged) {
                setTalanganFlagLocked(current, wantTalangan, now)
            }
            true
        }
        if (changed) widgetRefreshTrigger?.requestRefresh()
    }

    fun observeOpenTalangan(): Flow<List<Transaction>> =
        transactionDao.observeByTalanganState(TalanganState.OPEN.name)
            .map { rows -> rows.map { it.toDomain() } }

    fun observeSettledTalangan(): Flow<List<Transaction>> =
        transactionDao.observeByTalanganState(TalanganState.SETTLED.name)
            .map { rows -> rows.map { it.toDomain() } }

    suspend fun recentUnlinkedMasuk(daysBack: Long = TALANGAN_LOOKBACK_DAYS): List<Transaction> =
        transactionDao.recentUnlinkedMasuk(time.nowMillis() - daysBack * DAY_MILLIS)
            .map { it.toDomain() }

    /** Marks or clears a shared-expense flag atomically, unlinking any paired repayment on clear. */
    suspend fun setTalanganFlag(txId: String, isTalangan: Boolean) = inTransaction {
        val current = transactionDao.byId(txId) ?: return@inTransaction
        setTalanganFlagLocked(current, isTalangan, time.nowMillis())
    }

    /** Links an open outgoing talangan with an unlinked incoming repayment as settled. */
    suspend fun offsetTalangan(talanganTxId: String, repaymentTxId: String): Boolean = inTransaction {
        offsetTalanganLocked(talanganTxId, repaymentTxId, time.nowMillis())
    }

    /** Records a new manual income transaction and settles the open talangan against it. */
    suspend fun settleTalanganWithNewIncome(talanganTxId: String, targetWalletId: String): Boolean =
        inTransaction {
            val talangan = transactionDao.byId(talanganTxId) ?: return@inTransaction false
            if (talangan.deletedAt != null ||
                talangan.jenis != Jenis.KELUAR.name ||
                talangan.talanganState != TalanganState.OPEN.name
            ) {
                return@inTransaction false
            }
            val now = time.nowMillis()
            val income = catat(
                jenis = Jenis.MASUK,
                nominal = talangan.nominal,
                walletId = targetWalletId,
                keterangan = "Pelunasan ${talangan.keterangan}".take(MAX_KETERANGAN_LEN),
                waktu = now,
            )
            offsetTalanganLocked(talangan.id, income.id, now)
        }

    /** Marks an open outgoing talangan as settled without creating or linking a repayment. */
    suspend fun markTalanganSettledOnly(talanganTxId: String): Boolean = inTransaction {
        val talangan = transactionDao.byId(talanganTxId) ?: return@inTransaction false
        if (talangan.deletedAt != null ||
            talangan.jenis != Jenis.KELUAR.name ||
            talangan.talanganState != TalanganState.OPEN.name
        ) {
            return@inTransaction false
        }
        transactionDao.updateTalangan(
            id = talanganTxId,
            talanganState = TalanganState.SETTLED.name,
            talanganRefId = null,
            groupId = null,
            now = time.nowMillis(),
        )
        true
    }

    /** Auto-settles a single unambiguous open talangan matching an incoming transaction amount within 30 days. */
    suspend fun tryAutoOffsetTalangan(incomingTx: Transaction): Boolean {
        if (incomingTx.jenis != Jenis.MASUK ||
            incomingTx.talanganState != null ||
            incomingTx.isDeleted
        ) {
            return false
        }
        return inTransaction {
            val matches = transactionDao.openTalanganSince(
                incomingTx.waktu - TALANGAN_LOOKBACK_DAYS * DAY_MILLIS,
            ).filter { it.nominal == incomingTx.nominal }
            if (matches.size != 1) return@inTransaction false
            offsetTalanganLocked(matches.single().id, incomingTx.id, time.nowMillis())
        }
    }

    private suspend fun setTalanganFlagLocked(
        current: TransactionEntity,
        isTalangan: Boolean,
        now: Long,
    ) {
        if (current.deletedAt != null) return
        if (isTalangan) {
            if (current.jenis != Jenis.KELUAR.name) return
            if (current.talanganState == null) {
                transactionDao.updateTalangan(
                    id = current.id,
                    talanganState = TalanganState.OPEN.name,
                    talanganRefId = null,
                    groupId = null,
                    now = now,
                )
            }
        } else {
            val partnerId = current.talanganRefId
            transactionDao.updateTalangan(
                id = current.id,
                talanganState = null,
                talanganRefId = null,
                groupId = null,
                now = now,
            )
            if (partnerId != null) {
                transactionDao.updateTalangan(
                    id = partnerId,
                    talanganState = null,
                    talanganRefId = null,
                    groupId = null,
                    now = now,
                )
            }
        }
    }

    private suspend fun offsetTalanganLocked(
        talanganTxId: String,
        repaymentTxId: String,
        now: Long,
    ): Boolean {
        if (talanganTxId == repaymentTxId) return false
        val talangan = transactionDao.byId(talanganTxId) ?: return false
        val repayment = transactionDao.byId(repaymentTxId) ?: return false
        if (talangan.deletedAt != null ||
            talangan.jenis != Jenis.KELUAR.name ||
            talangan.talanganState != TalanganState.OPEN.name
        ) {
            return false
        }
        if (repayment.deletedAt != null ||
            repayment.jenis != Jenis.MASUK.name ||
            repayment.talanganState != null
        ) {
            return false
        }
        val groupId = talangan.groupId ?: repayment.groupId ?: UUID.randomUUID().toString()
        transactionDao.updateTalangan(
            id = talangan.id,
            talanganState = TalanganState.SETTLED.name,
            talanganRefId = repayment.id,
            groupId = groupId,
            now = now,
        )
        transactionDao.updateTalangan(
            id = repayment.id,
            talanganState = TalanganState.SETTLED.name,
            talanganRefId = talangan.id,
            groupId = groupId,
            now = now,
        )
        return true
    }

    suspend fun hapus(id: String) {
        transactionDao.softDelete(id, time.nowMillis())
        widgetRefreshTrigger?.requestRefresh()
    }

    suspend fun setSaldoAwal(walletId: String, saldoAwal: Long) {
        walletDao.updateSaldoAwal(walletId, saldoAwal)
        widgetRefreshTrigger?.requestRefresh()
    }

    /** Atomically records a reconcile event and optional correction transaction. */
    suspend fun reconcile(walletId: String, saldoPrediksi: Long, saldoAsli: Long): Transaction? {
        val koreksi = inTransaction {
            val now = time.nowMillis()
            val foreignWallet = walletDao.byId(walletId)?.takeIf { CurrencyFormat.isForeign(it.currencyCode) }
            val selisih = saldoAsli - saldoPrediksi
            val created = if (selisih != 0L) {
                val absDiff = kotlin.math.abs(selisih)
                val jenis = if (selisih > 0) Jenis.KOREKSI_NAIK else Jenis.KOREKSI_TURUN
                if (foreignWallet != null) {
                    val rate = foreignWallet.exchangeRateToIdr.coerceAtLeast(1L)
                    catat(
                        jenis = jenis,
                        nominal = CurrencyFormat.toIdr(absDiff, foreignWallet.currencyCode, rate),
                        walletId = walletId,
                        keterangan = "Penyesuaian saldo",
                        waktu = now,
                        originalAmount = absDiff,
                        rateSnapshot = rate,
                    )
                } else {
                    catat(
                        jenis = jenis,
                        nominal = absDiff,
                        walletId = walletId,
                        keterangan = "Penyesuaian saldo",
                        waktu = now,
                    )
                }
            } else {
                null
            }
            reconcileDao.insert(
                ReconcileEventEntity(
                    id = UUID.randomUUID().toString(),
                    walletId = walletId,
                    waktu = now,
                    saldoPrediksi = saldoPrediksi,
                    saldoAsli = saldoAsli,
                    selisih = selisih,
                    transactionId = created?.id,
                ),
            )
            walletDao.clearReportedBalance(walletId)
            created
        }
        widgetRefreshTrigger?.requestRefresh()
        return koreksi
    }

    /** Seeds initial wallets only on a brand-new empty DB; never overwrites or pollutes existing upgrades. */
    suspend fun seedWalletsIfEmpty() = inTransaction {
        val existing = walletDao.allIds().toSet()
        if (existing.isEmpty()) {
            walletDao.insertAll(defaultWallets.map { it.toEntity() })
        } else if (WalletIds.TUNAI !in existing) {
            walletDao.insert(tunaiWallet.toEntity())
        }
    }

    private suspend fun ensureTunaiExists() {
        if (WalletIds.TUNAI !in walletDao.allIds()) {
            walletDao.insert(tunaiWallet.toEntity())
        }
    }

    private fun normalizeCurrency(currencyCode: String, exchangeRateToIdr: Long): Pair<String, Long> {
        val code = CurrencyFormat.byCode(currencyCode).code
        val rate = if (CurrencyFormat.isForeign(code)) exchangeRateToIdr.coerceAtLeast(1L) else 1L
        return code to rate
    }

    private fun effectiveBiayaAdmin(jenis: Jenis, walletId: String, biayaAdmin: Long): Long =
        if (walletId == WalletIds.TUNAI || jenis.isKoreksi) 0L else biayaAdmin.coerceAtLeast(0L)

    private companion object {
        const val MAX_WALLET_NAME_LEN = 24
        const val MAX_KETERANGAN_LEN = 64
        const val TALANGAN_LOOKBACK_DAYS = 30L
        const val DAY_MILLIS = 86_400_000L
        val tunaiWallet = Wallet(
            id = WalletIds.TUNAI,
            nama = "Tunai",
            jenis = WalletJenis.CASH,
            terhubung = false,
            saldoAwal = 0,
            urutan = 100,
            packageHint = null,
        )
        val defaultWallets = listOf(
            Wallet(
                id = WalletIds.BCA,
                nama = "BCA",
                jenis = WalletJenis.BANK,
                terhubung = true,
                saldoAwal = 0,
                urutan = 0,
                packageHint = "com.bca",
            ),
            Wallet(
                id = WalletIds.GOPAY,
                nama = "GoPay",
                jenis = WalletJenis.EWALLET,
                terhubung = true,
                saldoAwal = 0,
                urutan = 1,
                packageHint = "com.gojek.gopay",
            ),
            Wallet(
                id = WalletIds.OVO,
                nama = "OVO",
                jenis = WalletJenis.EWALLET,
                terhubung = true,
                saldoAwal = 0,
                urutan = 2,
                packageHint = "ovo.id",
            ),
            Wallet(
                id = WalletIds.SHOPEEPAY,
                nama = "ShopeePay",
                jenis = WalletJenis.EWALLET,
                terhubung = true,
                saldoAwal = 0,
                urutan = 3,
                packageHint = "com.shopeepay.id",
            ),
            Wallet(
                id = WalletIds.TUNAI,
                nama = "Tunai",
                jenis = WalletJenis.CASH,
                terhubung = false,
                saldoAwal = 0,
                urutan = 4,
                packageHint = null,
            ),
        )
    }
}
