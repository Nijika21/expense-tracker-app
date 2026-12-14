package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.DiscoveredSourceDao
import com.nijika21.yourmoney.data.db.entity.DiscoveredSourceEntity
import com.nijika21.yourmoney.data.db.entity.RawNotificationEntity
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.parser.NotificationParser
import com.nijika21.yourmoney.domain.parser.ParseOutcome
import com.nijika21.yourmoney.domain.parser.ParsedTransaction
import com.nijika21.yourmoney.domain.parser.ParserRegistry
import com.nijika21.yourmoney.domain.time.FixedTimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Verifies user-selectable active wallets, custom manual wallets, and inactive-wallet notification gating. */
class WalletSelectionTest {

    private val time = FixedTimeProvider(Instant.parse("2026-12-15T05:00:00Z"))

    private fun setupLedger(): Pair<LedgerRepository, FakeWalletDao> {
        val walletDao = FakeWalletDao()
        val repo = LedgerRepository(walletDao, FakeTransactionDao(), FakeReconcileDao(), time)
        return repo to walletDao
    }

    @Test
    fun `applyOnboardingSelection activates only chosen wallets plus Tunai and saves opening balances`() = runTest {
        val (repo, _) = setupLedger()

        repo.applyOnboardingSelection(
            selectedBuiltInIds = setOf(WalletIds.GOPAY),
            customWallets = listOf(CustomWalletSpec("custom_dana", "DANA", WalletJenis.EWALLET)),
            saldoAwalById = mapOf(
                WalletIds.GOPAY to 150_000L,
                "custom_dana" to 50_000L,
                WalletIds.TUNAI to 25_000L,
            ),
        )

        val active = repo.observeWallets().first()
        assertEquals(listOf(WalletIds.GOPAY, "custom_dana", WalletIds.TUNAI), active.map { it.wallet.id })
        assertEquals(150_000L, active.first { it.wallet.id == WalletIds.GOPAY }.wallet.saldoAwal)
        assertEquals(50_000L, active.first { it.wallet.id == "custom_dana" }.wallet.saldoAwal)
        assertEquals(25_000L, active.first { it.wallet.id == WalletIds.TUNAI }.wallet.saldoAwal)

        assertFalse(repo.isWalletActive(WalletIds.BCA))
        assertFalse(repo.isWalletActive(WalletIds.OVO))
        assertFalse(repo.isWalletActive(WalletIds.SHOPEEPAY))
        assertTrue(repo.isWalletActive(WalletIds.GOPAY))
        assertTrue(repo.isWalletActive(WalletIds.TUNAI))
    }

    @Test
    fun `Tunai cannot be deactivated and seedWalletsIfEmpty preserves user selections`() = runTest {
        val (repo, _) = setupLedger()
        repo.applyOnboardingSelection(
            selectedBuiltInIds = emptySet(),
            customWallets = listOf(CustomWalletSpec("custom_bri", "BRI", WalletJenis.BANK)),
        )

        repo.setWalletAktif(WalletIds.TUNAI, false)
        repo.seedWalletsIfEmpty()

        val activeIds = repo.observeWallets().first().map { it.wallet.id }
        assertEquals(listOf("custom_bri", WalletIds.TUNAI), activeIds)
        assertTrue(repo.isWalletActive(WalletIds.TUNAI))
        assertFalse(repo.isWalletActive(WalletIds.BCA))
    }

    @Test
    fun `addCustomWallet creates manual wallet, rejects active duplicate, and reactivates archived match`() = runTest {
        val (repo, _) = setupLedger()
        repo.seedWalletsIfEmpty()

        val created = repo.addCustomWallet("  SeaBank ", WalletJenis.BANK)
        assertEquals("SeaBank", created.nama)
        assertFalse(created.terhubung)
        assertTrue(created.aktif)

        val dupFailed = runCatching { repo.addCustomWallet("seabank", WalletJenis.BANK) }.isFailure
        assertTrue(dupFailed)

        repo.setWalletAktif(created.id, false)
        assertFalse(repo.isWalletActive(created.id))

        val reactivated = repo.addCustomWallet("SeaBank", WalletJenis.BANK)
        assertEquals(created.id, reactivated.id)
        assertTrue(repo.isWalletActive(created.id))
    }

    @Test
    fun `CaptureRepository ignores notifications belonging to inactive wallets`() = runTest {
        val walletDao = FakeWalletDao()
        val ledger = LedgerRepository(walletDao, FakeTransactionDao(), FakeReconcileDao(), time)
        ledger.applyOnboardingSelection(selectedBuiltInIds = setOf(WalletIds.GOPAY))

        val rawDao = FakeRawNotificationDao()
        val capture = CaptureRepository(rawDao, StubDiscoveredDao, walletDao, time)

        val ignoredBca = capture.capture(
            packageName = "com.bca",
            sbnKey = "k-bca",
            title = "BCA mobile",
            text = "Pembayaran QRIS Rp 25.000",
            bigText = null,
            postTime = time.nowMillis(),
        )
        val storedGopay = capture.capture(
            packageName = "com.gojek.gopay",
            sbnKey = "k-gopay",
            title = "GoPay",
            text = "Pembayaran berhasil Rp 15.000",
            bigText = null,
            postTime = time.nowMillis(),
        )

        assertEquals(CaptureResult.IGNORED_INACTIVE, ignoredBca)
        assertEquals(CaptureResult.STORED, storedGopay)
        assertEquals(1, rawDao.rows.size)
        assertEquals("com.gojek.gopay", rawDao.rows.values.single().packageName)
    }

    @Test
    fun `ParsingRepository ignores queued raw notifications whose target wallet is inactive`() = runTest {
        val walletDao = FakeWalletDao()
        val txDao = FakeTransactionDao()
        val rawDao = FakeRawNotificationDao()
        val ledger = LedgerRepository(walletDao, txDao, FakeReconcileDao(), time)
        ledger.applyOnboardingSelection(selectedBuiltInIds = setOf(WalletIds.GOPAY))

        rawDao.insert(
            RawNotificationEntity(
                id = "raw-bca-1",
                packageName = "com.bca",
                sbnKey = "k-1",
                title = "BCA",
                text = "debit 50000",
                bigText = null,
                postTime = time.nowMillis(),
                contentHash = "h-1",
                parseState = ParseState.BARU.name,
                parserId = null,
                receivedAt = time.nowMillis(),
            ),
        )

        val stubBcaParser = object : NotificationParser {
            override val id = "stub-bca"
            override val version = 1
            override val packages = setOf("com.bca")
            override fun parse(raw: RawNotification) = ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = 50_000L,
                    walletId = WalletIds.BCA,
                    keterangan = "QRIS",
                    waktu = raw.postTime,
                ),
            )
        }

        val parsing = ParsingRepository(rawDao, ledger, ParserRegistry(listOf(stubBcaParser)), time)
        val run = parsing.parsePending()

        assertEquals(0, run.parsed)
        assertEquals(1, run.ignored)
        assertTrue(txDao.live().isEmpty())
        assertEquals(ParseState.IGNORED.name, rawDao.rows["raw-bca-1"]?.parseState)
    }

    private object StubDiscoveredDao : DiscoveredSourceDao {
        override suspend fun record(packageName: String, seenAt: Long) = Unit
        override fun observeAll(): Flow<List<DiscoveredSourceEntity>> = emptyFlow()
        override suspend fun clear() = Unit
    }
}
