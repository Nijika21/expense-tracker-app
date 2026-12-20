package com.nijika21.yourmoney.data.repository

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.nijika21.yourmoney.data.db.dao.BudgetDao
import com.nijika21.yourmoney.data.db.dao.CategoryDao
import com.nijika21.yourmoney.data.db.dao.CustomParserRuleDao
import com.nijika21.yourmoney.data.db.dao.PackageCount
import com.nijika21.yourmoney.data.db.dao.RawNotificationDao
import com.nijika21.yourmoney.data.db.dao.ReconcileDao
import com.nijika21.yourmoney.data.db.dao.RecurringBillDao
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import com.nijika21.yourmoney.data.db.dao.WalletBalanceRow
import com.nijika21.yourmoney.data.db.dao.WalletDao
import com.nijika21.yourmoney.data.db.entity.CategoryEntity
import com.nijika21.yourmoney.data.db.entity.CustomParserRuleEntity
import com.nijika21.yourmoney.data.db.entity.MerchantCategoryRuleEntity
import com.nijika21.yourmoney.data.db.entity.MonthlyBudgetEntity
import com.nijika21.yourmoney.data.db.entity.RawNotificationEntity
import com.nijika21.yourmoney.data.db.entity.ReconcileEventEntity
import com.nijika21.yourmoney.data.db.entity.RecurringBillEntity
import com.nijika21.yourmoney.data.db.entity.TransactionEntity
import com.nijika21.yourmoney.data.db.entity.WalletEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/**
 * In-memory stand-ins for the three DAOs, so the pipeline can be tested without a
 * device.
 *
 * **These fakes are only worth as much as their fidelity to the SQL.** Each
 * method below mirrors one `@Query` — the same `WHERE`, the same `ORDER BY`, the
 * same treatment of `deletedAt`. Where the real query is guarded (`AND deletedAt
 * IS NULL`) the fake is guarded too, because those guards are precisely what the
 * tests exist to prove. A convenient-but-wrong fake would turn this suite into
 * decoration.
 *
 * [FakeTransactionDao.beforeExistsForRaw] is the one thing here with no SQL
 * counterpart: a seam for forcing a coroutine to suspend mid-check, which is how
 * the concurrency tests reproduce a race deterministically instead of hoping for
 * one.
 */
class FakeTransactionDao : TransactionDao {

    val rows = linkedMapOf<String, TransactionEntity>()

    /**
     * Runs at the top of [insert] — i.e. *after* a caller has checked whether a
     * row already exists and *before* it writes one.
     *
     * That is the only window where the check-then-act race actually lives, and
     * placing the seam anywhere else produces a test that passes with or without
     * the lock: suspend before the check instead, and the loser simply re-reads
     * after waking and sees the winner's row.
     */
    var beforeInsert: (suspend () -> Unit)? = null

    override suspend fun insert(tx: TransactionEntity) {
        beforeInsert?.invoke()
        // OnConflictStrategy.ABORT on the primary key.
        require(!rows.containsKey(tx.id)) { "duplicate primary key ${tx.id}" }
        rows[tx.id] = tx
    }

    override suspend fun insertAll(rows: List<TransactionEntity>) {
        rows.forEach { this.rows[it.id] = it }
    }

    override suspend fun all(): List<TransactionEntity> = rows.values.toList()

    override suspend fun deleteAll() = rows.clear()

    override suspend fun updateMergedPindah(
        id: String,
        jenis: String,
        nominal: Long,
        biayaAdmin: Long,
        walletId: String,
        walletTujuanId: String?,
        keterangan: String,
        catatan: String?,
        matchState: String?,
        groupId: String?,
        editedAt: Long?,
    ): Int {
        val row = rows[id] ?: return 0
        if (row.deletedAt != null) return 0
        rows[id] = row.copy(
            jenis = jenis,
            nominal = nominal,
            biayaAdmin = biayaAdmin,
            walletId = walletId,
            walletTujuanId = walletTujuanId,
            keterangan = keterangan,
            catatan = catatan ?: row.catatan,
            matchState = matchState,
            groupId = row.groupId ?: groupId,
            editedAt = editedAt,
        )
        return 1
    }

    override suspend fun markMergedAbsorbed(
        id: String,
        matchState: String?,
        groupId: String?,
        deletedAt: Long,
        editedAt: Long?,
    ): Int {
        val row = rows[id] ?: return 0
        if (row.deletedAt != null) return 0
        rows[id] = row.copy(
            matchState = matchState,
            groupId = row.groupId ?: groupId,
            deletedAt = deletedAt,
            editedAt = editedAt,
        )
        return 1
    }

    override suspend fun byId(id: String): TransactionEntity? = rows[id]

    // Deliberately ignores deletedAt, exactly like the real EXISTS: a re-parse
    // must not resurrect a row the user deleted.
    override suspend fun existsForRaw(rawId: String): Boolean =
        rows.values.any { it.rawNotificationId == rawId }

    override suspend fun liveBetween(from: Long, until: Long): List<TransactionEntity> =
        rows.values
            .filter { it.deletedAt == null && it.waktu >= from && it.waktu <= until }
            .sortedWith(compareBy({ it.waktu }, { it.id }))

    override suspend fun unresolved(): List<TransactionEntity> =
        rows.values
            .filter { it.deletedAt == null && it.dupState == null }
            .sortedWith(compareBy({ it.waktu }, { it.id }))

    override suspend fun openCandidates(): List<TransactionEntity> =
        rows.values
            .filter { it.deletedAt == null && it.matchState == "PENDING" }
            .sortedWith(compareBy({ it.waktu }, { it.id }))

    override suspend fun setMatchState(id: String, state: String?, now: Long) =
        mutateLive(id) { it.copy(matchState = state, editedAt = now) }

    override suspend fun setDupStateAndGroup(
        id: String,
        dupState: String?,
        groupId: String?,
        now: Long,
    ) = mutateLive(id) {
        // matchState untouched, exactly like the SQL.
        it.copy(dupState = dupState, groupId = it.groupId ?: groupId, editedAt = now)
    }

    override suspend fun markDuplicateDeleted(
        id: String,
        dupState: String,
        groupId: String?,
        now: Long,
    ) = mutateLive(id) {
        it.copy(
            dupState = dupState,
            groupId = it.groupId ?: groupId,
            deletedAt = now,
            editedAt = now,
        )
    }

    override suspend fun linkToGroupIfUnlinked(id: String, groupId: String) {
        val row = rows[id] ?: return
        if (row.groupId == null) rows[id] = row.copy(groupId = groupId)
    }

    override suspend fun softDelete(id: String, now: Long) {
        rows[id]?.let { rows[id] = it.copy(deletedAt = now) }
    }

    override suspend fun updateUserEdits(
        id: String,
        nominal: Long,
        biayaAdmin: Long,
        walletId: String,
        walletTujuanId: String?,
        waktu: Long,
        tanggalTransaksi: Long?,
        keterangan: String,
        catatan: String?,
        now: Long,
    ) {
        val row = rows[id] ?: return
        if (row.deletedAt != null) return
        rows[id] = row.copy(
            nominal = nominal,
            biayaAdmin = biayaAdmin,
            walletId = walletId,
            walletTujuanId = walletTujuanId,
            waktu = waktu,
            tanggalTransaksi = tanggalTransaksi,
            keterangan = keterangan,
            catatan = catatan,
            editedAt = now,
        )
    }

    override suspend fun updateCategory(id: String, categoryId: String?, now: Long) {
        val row = rows[id] ?: return
        rows[id] = row.copy(categoryId = categoryId, editedAt = now)
    }

    override suspend fun clearCategory(categoryId: String) {
        rows.entries.forEach { (id, row) ->
            if (row.categoryId == categoryId) {
                rows[id] = row.copy(categoryId = null)
            }
        }
    }

    override suspend fun updateTalangan(
        id: String,
        talanganState: String?,
        talanganRefId: String?,
        groupId: String?,
        now: Long,
    ) {
        val row = rows[id] ?: return
        rows[id] = row.copy(
            talanganState = talanganState,
            talanganRefId = talanganRefId,
            groupId = groupId ?: row.groupId,
            editedAt = now,
        )
    }

    override fun observeByTalanganState(state: String): Flow<List<TransactionEntity>> =
        flowOf(
            rows.values
                .filter { it.deletedAt == null && it.talanganState == state }
                .sortedByDescending { it.waktu },
        )

    override suspend fun openTalanganSince(sinceMillis: Long): List<TransactionEntity> =
        rows.values
            .filter {
                it.deletedAt == null &&
                    it.talanganState == "OPEN" &&
                    it.jenis == "KELUAR" &&
                    it.waktu >= sinceMillis
            }
            .sortedByDescending { it.waktu }

    override suspend fun recentUnlinkedMasuk(sinceMillis: Long, limit: Int): List<TransactionEntity> =
        rows.values
            .filter {
                it.deletedAt == null &&
                    it.jenis == "MASUK" &&
                    it.talanganState == null &&
                    it.waktu >= sinceMillis
            }
            .sortedByDescending { it.waktu }
            .take(limit)

    override suspend fun count(): Long = rows.size.toLong()

    override suspend fun countForWallet(walletId: String): Int =
        rows.values.count { it.walletId == walletId || it.walletTujuanId == walletId }

    override suspend fun byGroupId(groupId: String): List<TransactionEntity> =
        rows.values
            .filter { it.deletedAt == null && it.groupId == groupId }
            .sortedBy { it.waktu }

    override suspend fun latestMutationBetween(from: Long, until: Long): Long? =
        rows.values
            .filter { it.waktu >= from && it.waktu < until }
            .maxOfOrNull { maxOf(it.createdAt, it.editedAt ?: 0L, it.deletedAt ?: 0L) }

    override suspend fun cashKeluarOnDate(epochDay: Long, from: Long, until: Long): Long =
        rows.values
            .filter {
                it.deletedAt == null &&
                    it.walletId == "tunai" &&
                    it.jenis == "KELUAR" &&
                    (it.tanggalTransaksi == epochDay || (it.tanggalTransaksi == null && it.waktu >= from && it.waktu < until))
            }
            .sumOf { it.nominal }

    override fun observeRecent(limit: Int): Flow<List<TransactionEntity>> = emptyFlow()
    override fun observeBetween(from: Long, until: Long): Flow<List<TransactionEntity>> = emptyFlow()

    override suspend fun betweenOnce(from: Long, until: Long): List<TransactionEntity> =
        rows.values
            .filter { it.deletedAt == null && it.waktu >= from && it.waktu < until }
            .sortedWith(compareByDescending<TransactionEntity> { it.waktu }.thenBy { it.id })

    override fun pagingFiltered(
        from: Long,
        until: Long,
        walletId: String?,
        jenis: String?,
        query: String?,
        sortBy: String,
    ): PagingSource<Int, TransactionEntity> = object : PagingSource<Int, TransactionEntity>() {
        override fun getRefreshKey(state: PagingState<Int, TransactionEntity>): Int? = null
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, TransactionEntity> {
            val unescapedQuery = query?.let { Regex("""\\([%_\\])""").replace(it, "$1") }
            val filtered = rows.values
                .filter { it.deletedAt == null && it.waktu >= from && it.waktu < until }
                .filter { walletId == null || it.walletId == walletId || it.walletTujuanId == walletId }
                .filter {
                    when (jenis) {
                        null -> true
                        "KOREKSI" -> it.jenis == "KOREKSI_NAIK" || it.jenis == "KOREKSI_TURUN"
                        else -> it.jenis == jenis
                    }
                }
                .filter {
                    unescapedQuery == null ||
                        it.keterangan.contains(unescapedQuery, ignoreCase = true) ||
                        (it.catatan?.contains(unescapedQuery, ignoreCase = true) == true)
                }
            val sorted = when (sortBy) {
                "TERLAMA" -> filtered.sortedWith(compareBy<TransactionEntity> { it.waktu }.thenBy { it.id })
                "TERBESAR" -> filtered.sortedWith(compareByDescending<TransactionEntity> { it.nominal }.thenByDescending { it.waktu }.thenBy { it.id })
                "TERKECIL" -> filtered.sortedWith(compareBy<TransactionEntity> { it.nominal }.thenByDescending { it.waktu }.thenBy { it.id })
                else -> filtered.sortedWith(compareByDescending<TransactionEntity> { it.waktu }.thenBy { it.id })
            }
            return LoadResult.Page(sorted, prevKey = null, nextKey = null)
        }
    }
    override fun observeHome(from: Long, until: Long): Flow<List<TransactionEntity>> =
        flowOf(
            rows.values
                .filter { it.deletedAt == null }
                .filter {
                    (it.waktu >= from && it.waktu < until) ||
                        (it.sumber == "MANUAL" && it.waktu >= until)
                }
                .sortedWith(compareByDescending<TransactionEntity> { it.waktu }.thenBy { it.id }),
        )
    override fun observeById(id: String): Flow<TransactionEntity?> = emptyFlow()
    override fun observeDuplicateQuestions(): Flow<List<TransactionEntity>> = emptyFlow()
    override fun observeUnmatched(): Flow<List<TransactionEntity>> = emptyFlow()

    /** `WHERE id = :id AND deletedAt IS NULL`, which is the point of these queries. */
    private inline fun mutateLive(id: String, change: (TransactionEntity) -> TransactionEntity) {
        val row = rows[id] ?: return
        if (row.deletedAt != null) return
        rows[id] = change(row)
    }

    /** Every row still moving money, for asserting on totals. */
    fun live(): List<TransactionEntity> = rows.values.filter { it.deletedAt == null }
}

class FakeRawNotificationDao : RawNotificationDao {

    val rows = linkedMapOf<String, RawNotificationEntity>()

    override suspend fun insert(raw: RawNotificationEntity): Long {
        if (rows.containsKey(raw.id) || rows.values.any { it.sbnKey == raw.sbnKey && it.contentHash == raw.contentHash }) return -1L
        rows[raw.id] = raw
        return rows.size.toLong()
    }

    override suspend fun byState(state: String, limit: Int): List<RawNotificationEntity> =
        rows.values.filter { it.parseState == state }.sortedBy { it.postTime }.take(limit)

    override suspend fun markState(id: String, state: String, parserId: String?) {
        rows[id]?.let { rows[id] = it.copy(parseState = state, parserId = parserId) }
    }

    override suspend fun deleteAll() {
        rows.clear()
    }

    override fun observeCountByPackage(state: String, since: Long): Flow<List<PackageCount>> =
        flowOf(
            rows.values
                .filter { it.parseState == state && it.postTime >= since }
                .groupingBy { it.packageName }
                .eachCount()
                .map { (pkg, jumlah) -> PackageCount(pkg, jumlah) },
        )

    override suspend fun purgeOlderThan(cutoff: Long): Int {
        val doomed = rows.values.filter { it.receivedAt < cutoff }.map { it.id }
        doomed.forEach { rows.remove(it) }
        return doomed.size
    }

    override fun observeRecent(limit: Int): Flow<List<RawNotificationEntity>> = emptyFlow()
    override fun observeByState(state: String, limit: Int): Flow<List<RawNotificationEntity>> =
        emptyFlow()

    override fun observeCount(): Flow<Long> = emptyFlow()

    fun statesById(): Map<String, String> = rows.mapValues { it.value.parseState }
}

/** Faithful in-memory WalletDao stand-in mirroring active-wallet filtering and soft-archiving. */
class FakeWalletDao : WalletDao {
    val wallets = mutableListOf<WalletEntity>()

    override suspend fun insertAll(wallets: List<WalletEntity>) {
        for (w in wallets) {
            if (this.wallets.none { it.id == w.id }) this.wallets += w
        }
    }

    override suspend fun insert(wallet: WalletEntity) {
        if (wallets.none { it.id == wallet.id }) wallets += wallet
    }

    private fun sortedWallets(): List<WalletEntity> =
        wallets.sortedWith(compareBy<WalletEntity> { if (it.jenis == "CASH") 1 else 0 }.thenBy { it.urutan })

    override suspend fun all(): List<WalletEntity> = sortedWallets()

    override suspend fun byId(id: String): WalletEntity? = wallets.firstOrNull { it.id == id }

    override suspend fun allIds(): List<String> = wallets.map { it.id }

    override suspend fun maxUrutan(): Int? = wallets.maxOfOrNull { it.urutan }

    override suspend fun isActive(id: String): Boolean? = wallets.firstOrNull { it.id == id }?.aktif

    override suspend fun setAktif(id: String, aktif: Boolean) {
        val idx = wallets.indexOfFirst { it.id == id }
        if (idx >= 0) wallets[idx] = wallets[idx].copy(aktif = aktif)
    }

    override suspend fun updateDetails(
        id: String,
        nama: String,
        jenis: String,
        terhubung: Boolean,
        packageHint: String?,
        aktif: Boolean,
    ) {
        val idx = wallets.indexOfFirst { it.id == id }
        if (idx >= 0) {
            wallets[idx] = wallets[idx].copy(
                nama = nama,
                jenis = jenis,
                terhubung = terhubung,
                packageHint = packageHint,
                aktif = aktif,
            )
        }
    }

    override suspend fun deleteById(id: String) {
        wallets.removeAll { it.id == id }
    }

    override suspend fun deleteAll() = wallets.clear()

    override suspend fun updateSaldoAwal(id: String, saldoAwal: Long) {
        val idx = wallets.indexOfFirst { it.id == id }
        if (idx >= 0) wallets[idx] = wallets[idx].copy(saldoAwal = saldoAwal)
    }

    override suspend fun updateReportedBalance(id: String, balance: Long, at: Long) {
        val idx = wallets.indexOfFirst { it.id == id }
        if (idx >= 0) {
            wallets[idx] = wallets[idx].copy(reportedBalance = balance, reportedBalanceAt = at)
        }
    }

    override suspend fun clearReportedBalance(id: String) {
        val idx = wallets.indexOfFirst { it.id == id }
        if (idx >= 0) {
            wallets[idx] = wallets[idx].copy(reportedBalance = null, reportedBalanceAt = null)
        }
    }

    override suspend fun updateCurrency(id: String, currencyCode: String, exchangeRateToIdr: Long) {
        val idx = wallets.indexOfFirst { it.id == id }
        if (idx >= 0) {
            wallets[idx] = wallets[idx].copy(
                currencyCode = currencyCode,
                exchangeRateToIdr = exchangeRateToIdr,
            )
        }
    }

    override suspend fun childrenOf(parentWalletId: String): List<WalletEntity> =
        wallets.filter { it.parentWalletId == parentWalletId }.sortedBy { it.urutan }

    private fun toBalanceRow(w: WalletEntity) = WalletBalanceRow(
        id = w.id,
        nama = w.nama,
        jenis = w.jenis,
        terhubung = w.terhubung,
        saldoAwal = w.saldoAwal,
        urutan = w.urutan,
        packageHint = w.packageHint,
        aktif = w.aktif,
        reportedBalance = w.reportedBalance,
        reportedBalanceAt = w.reportedBalanceAt,
        currencyCode = w.currencyCode,
        exchangeRateToIdr = w.exchangeRateToIdr,
        parentWalletId = w.parentWalletId,
        saldo = w.saldoAwal,
        nativeSaldo = w.saldoAwal,
        pernahOtomatis = false,
    )

    override fun observeWithBalances(): Flow<List<WalletBalanceRow>> =
        flowOf(sortedWallets().filter { it.aktif }.map(::toBalanceRow))

    override fun observeAllWithBalances(): Flow<List<WalletBalanceRow>> =
        flowOf(sortedWallets().map(::toBalanceRow))
}

class FakeReconcileDao : ReconcileDao {
    val events = mutableListOf<ReconcileEventEntity>()
    override suspend fun insert(event: ReconcileEventEntity) {
        events += event
    }

    override suspend fun insertAll(events: List<ReconcileEventEntity>) {
        this.events += events
    }

    override suspend fun all(): List<ReconcileEventEntity> = events.toList()

    override suspend fun deleteByWalletId(walletId: String) {
        events.removeAll { it.walletId == walletId }
    }

    override suspend fun deleteAll() = events.clear()
}

class FakeCustomParserRuleDao : CustomParserRuleDao {
    val rules = linkedMapOf<String, CustomParserRuleEntity>()

    override suspend fun upsert(rule: CustomParserRuleEntity) {
        rules[rule.id] = rule
    }

    override suspend fun insertAll(rules: List<CustomParserRuleEntity>) {
        rules.forEach { this.rules[it.id] = it }
    }

    override suspend fun forPackage(packageName: String): List<CustomParserRuleEntity> =
        rules.values.filter { it.packageName == packageName }.sortedByDescending { it.createdAt }

    override suspend fun all(): List<CustomParserRuleEntity> =
        rules.values.sortedByDescending { it.createdAt }

    override fun observeAll(): Flow<List<CustomParserRuleEntity>> = flowOf(rules.values.toList())

    override suspend fun deleteById(id: String) {
        rules.remove(id)
    }

    override suspend fun deleteByWalletId(walletId: String) {
        rules.entries.removeAll { it.value.walletId == walletId }
    }

    override suspend fun deleteAll() = rules.clear()
}

class FakeCategoryDao : CategoryDao {
    val categories = linkedMapOf<String, CategoryEntity>()
    val rules = linkedMapOf<String, MerchantCategoryRuleEntity>()

    private fun sortedCategories(): List<CategoryEntity> =
        categories.values.sortedWith(compareBy<CategoryEntity> { it.urutan }.thenBy { it.nama })

    override fun observeCategories(): Flow<List<CategoryEntity>> = flowOf(sortedCategories())

    override suspend fun allCategories(): List<CategoryEntity> = sortedCategories()

    override suspend fun insertCategoryIgnore(entity: CategoryEntity) {
        categories.putIfAbsent(entity.id, entity)
    }

    override suspend fun insertCategoriesIgnore(entities: List<CategoryEntity>) {
        entities.forEach { categories.putIfAbsent(it.id, it) }
    }

    override suspend fun upsertCategory(entity: CategoryEntity) {
        categories[entity.id] = entity
    }

    override suspend fun deleteCategoryById(id: String) {
        categories.remove(id)
    }

    override suspend fun deleteAllCategories() = categories.clear()

    private fun sortedRules(): List<MerchantCategoryRuleEntity> =
        rules.values.sortedByDescending { it.createdAt }

    override fun observeRules(): Flow<List<MerchantCategoryRuleEntity>> = flowOf(sortedRules())

    override suspend fun allRules(): List<MerchantCategoryRuleEntity> = sortedRules()

    override suspend fun upsertRule(rule: MerchantCategoryRuleEntity) {
        rules[rule.id] = rule
    }

    override suspend fun insertRules(rules: List<MerchantCategoryRuleEntity>) {
        rules.forEach { this.rules[it.id] = it }
    }

    override suspend fun deleteRuleById(id: String) {
        rules.remove(id)
    }

    override suspend fun deleteRulesByCategory(categoryId: String) {
        rules.entries.removeAll { it.value.categoryId == categoryId }
    }

    override suspend fun deleteAllRules() = rules.clear()
}

class FakeBudgetDao : BudgetDao {
    val budgets = linkedMapOf<String, MonthlyBudgetEntity>()

    private fun sortedBudgets(): List<MonthlyBudgetEntity> =
        budgets.values.sortedBy { it.id }

    override fun observeAll(): Flow<List<MonthlyBudgetEntity>> = flowOf(sortedBudgets())

    override suspend fun all(): List<MonthlyBudgetEntity> = sortedBudgets()

    override suspend fun byId(id: String): MonthlyBudgetEntity? = budgets[id]

    override suspend fun upsert(entity: MonthlyBudgetEntity) {
        budgets[entity.id] = entity
    }

    override suspend fun insertAll(entities: List<MonthlyBudgetEntity>) {
        entities.forEach { budgets[it.id] = it }
    }

    override suspend fun deleteById(id: String) {
        budgets.remove(id)
    }

    override suspend fun deleteAll() = budgets.clear()
}

class FakeRecurringBillDao : RecurringBillDao {
    val bills = linkedMapOf<String, RecurringBillEntity>()

    private fun sortedBills(): List<RecurringBillEntity> =
        bills.values.sortedWith(
            compareByDescending<RecurringBillEntity> { it.aktif }
                .thenBy { it.dueDayOfMonth }
                .thenBy { it.nama },
        )

    override fun observeAll(): Flow<List<RecurringBillEntity>> = flowOf(sortedBills())

    override suspend fun all(): List<RecurringBillEntity> = sortedBills()

    override suspend fun byId(id: String): RecurringBillEntity? = bills[id]

    override suspend fun upsert(entity: RecurringBillEntity) {
        bills[entity.id] = entity
    }

    override suspend fun insertAll(entities: List<RecurringBillEntity>) {
        entities.forEach { bills[it.id] = it }
    }

    override suspend fun setAktif(id: String, aktif: Boolean) {
        bills[id]?.let { bills[id] = it.copy(aktif = aktif) }
    }

    override suspend fun markPaid(id: String, yearMonth: String?) {
        bills[id]?.let { bills[id] = it.copy(lastPaidYearMonth = yearMonth) }
    }

    override suspend fun deleteById(id: String) {
        bills.remove(id)
    }

    override suspend fun deleteAll() = bills.clear()
}
