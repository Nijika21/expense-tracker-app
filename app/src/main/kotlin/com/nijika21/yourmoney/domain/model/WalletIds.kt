package com.nijika21.yourmoney.domain.model

/**
 * The seeded wallet ids, as constants.
 *
 * Parsers have to name a wallet — a notification from `com.bca` moves BCA's
 * money — but the domain layer has no database to look one up in. These ids are
 * stable by construction: they are written by `LedgerRepository.seedWalletsIfEmpty`
 * and never regenerated, so a parser naming one is naming a row that exists.
 *
 * They live here rather than in the repository so that the parsers do not have to
 * reach into `data/` to spell a wallet, which would invert the layering (§3.1).
 */
object WalletIds {
    const val BCA = "bca"
    const val GOPAY = "gopay"
    const val OVO = "ovo"
    const val SHOPEEPAY = "shopeepay"
    const val TUNAI = "tunai"
}
