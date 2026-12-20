package com.nijika21.yourmoney.domain.model

import com.nijika21.yourmoney.domain.money.CurrencyFormat

enum class WalletJenis { BANK, EWALLET, CASH }

data class Wallet(
    val id: String,
    val nama: String,
    val jenis: WalletJenis,
    /** Whether this wallet is fed by notification capture, or hand-logged. */
    val terhubung: Boolean,
    val saldoAwal: Long,
    val urutan: Int,
    /** Package name this wallet's notifications arrive from, if any. */
    val packageHint: String? = null,
    val aktif: Boolean = true,
    /** Latest balance reported verbatim inside a bank/e-wallet notification, if any. */
    val reportedBalance: Long? = null,
    val reportedBalanceAt: Long? = null,
    val currencyCode: String = "IDR",
    val exchangeRateToIdr: Long = 1L,
    val parentWalletId: String? = null,
) {
    val isForeignCurrency: Boolean get() = CurrencyFormat.isForeign(currencyCode)
}

/** A wallet plus its computed balance. Balance is never stored (TDD §6.3). */
data class WalletWithBalance(
    val wallet: Wallet,
    val saldo: Long,
    /** Whether a real automatic notification has ever landed for this
     * wallet — false for the pure in-memory [BalanceCalculator][
     * com.nijika21.yourmoney.domain.ledger.BalanceCalculator] path, which has
     * no wallet-status concept of its own. */
    val pernahOtomatis: Boolean = false,
    val nativeSaldo: Long = saldo,
)
