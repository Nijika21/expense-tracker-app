package com.nijika21.yourmoney.platform.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.nijika21.yourmoney.data.db.dao.WalletDao
import com.nijika21.yourmoney.di.ApplicationScope
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import com.nijika21.yourmoney.domain.time.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Refreshes the cached IDR balance snapshot and asks Glance to redraw all placed widgets. */
@Singleton
class GlanceWidgetRefresher @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val walletDao: WalletDao,
    private val snapshotStore: WidgetSnapshotStore,
    private val time: TimeProvider,
) : WidgetRefreshTrigger {

    override fun requestRefresh() {
        scope.launch(Dispatchers.IO) {
            try {
                val rows = walletDao.observeWithBalances().first()
                val totalIdr = rows
                    .filter { it.aktif }
                    .sumOf { row ->
                        if (CurrencyFormat.isForeign(row.currencyCode)) {
                            CurrencyFormat.toIdr(
                                minorUnits = row.nativeSaldo,
                                currencyCode = row.currencyCode,
                                exchangeRateToIdr = row.exchangeRateToIdr,
                            )
                        } else {
                            row.saldo
                        }
                    }
                snapshotStore.saveBalance(totalIdr = totalIdr, updatedAt = time.nowMillis())
                runCatching { YourMoneyWidget().updateAll(context) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep previous snapshot when the database is temporarily unavailable.
            }
        }
    }

    override fun clearAndRedraw() {
        snapshotStore.clearAll()
        scope.launch(Dispatchers.IO) {
            runCatching { YourMoneyWidget().updateAll(context) }
        }
    }
}
