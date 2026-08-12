package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.DiscoveredSourceDao
import com.nijika21.yourmoney.data.db.entity.DiscoveredSourceEntity
import com.nijika21.yourmoney.data.db.entity.RawNotificationEntity
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.time.FixedTimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * The signal behind Dompet's amber dot: notifications arriving from a wallet's
 * apps that no parser could read.
 *
 * This is the failure that is otherwise completely silent — the ledger simply
 * stops gaining rows — so the attribution and the window both need holding
 * down by tests rather than by a look at the screen.
 */
class BelumTerbacaTest {

    private val now = Instant.parse("2026-08-12T10:00:00Z")
    private val time = FixedTimeProvider(now)
    private val rawDao = FakeRawNotificationDao()
    private val repo = CaptureRepository(rawDao, NoDiscoveredSources, time)

    private var seq = 0

    private fun raw(
        packageName: String,
        state: ParseState = ParseState.UNRECOGNIZED,
        daysAgo: Long = 1,
    ) {
        val at = now.toEpochMilli() - TimeUnit.DAYS.toMillis(daysAgo)
        val id = "raw-${seq++}"
        rawDao.rows[id] = RawNotificationEntity(
            id = id,
            packageName = packageName,
            sbnKey = id,
            title = null,
            text = "wording nothing has a parser for",
            bigText = null,
            postTime = at,
            contentHash = id,
            parseState = state.name,
            receivedAt = at,
        )
    }

    @Test
    fun `unread notifications are attributed to their wallet`() = runTest {
        raw("com.bca")
        raw("com.bca")
        raw("ovo.id")

        assertEquals(
            mapOf(WalletIds.BCA to 2, WalletIds.OVO to 1),
            repo.observeBelumTerbacaPerWallet().first(),
        )
    }

    @Test
    fun `a wallet's sibling packages count towards the same wallet`() = runTest {
        // The reason the mapping is not just `wallet.packageHint`: a receipt can
        // arrive from either app, and a platform moving its notifications to the
        // sibling must not read as "this wallet went quiet".
        raw("com.bca")
        raw("com.bca.mybca.omni.android")
        raw("com.shopeepay.id")
        raw("com.shopee.id")

        val hasil = repo.observeBelumTerbacaPerWallet().first()
        assertEquals(2, hasil[WalletIds.BCA])
        assertEquals(2, hasil[WalletIds.SHOPEEPAY])
    }

    @Test
    fun `only UNRECOGNIZED counts - parsed and ignored notifications are working as intended`() = runTest {
        raw("com.bca", state = ParseState.PARSED)
        raw("com.bca", state = ParseState.IGNORED)
        raw("com.bca", state = ParseState.DUPLICATE)
        raw("com.bca", state = ParseState.BARU)

        assertEquals(emptyMap<String, Int>(), repo.observeBelumTerbacaPerWallet().first())
    }

    @Test
    fun `an old stray notification ages out of the window`() = runTest {
        // One unparsed advert from months back must not brand a wallet broken
        // forever; drift that still matters keeps producing fresh ones.
        raw("com.bca", daysAgo = 31)
        assertEquals(emptyMap<String, Int>(), repo.observeBelumTerbacaPerWallet().first())

        raw("com.bca", daysAgo = 29)
        assertEquals(mapOf(WalletIds.BCA to 1), repo.observeBelumTerbacaPerWallet().first())
    }

    @Test
    fun `an unmapped package is dropped rather than bucketed under a blank wallet`() = runTest {
        raw("com.whatsapp")
        val hasil = repo.observeBelumTerbacaPerWallet().first()
        assertEquals(emptyMap<String, Int>(), hasil)
        assertNull(hasil[""])
    }

    private object NoDiscoveredSources : DiscoveredSourceDao {
        override suspend fun record(packageName: String, seenAt: Long) = Unit
        override fun observeAll(): Flow<List<DiscoveredSourceEntity>> = emptyFlow()
        override suspend fun clear() = Unit
    }
}
