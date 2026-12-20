package com.nijika21.yourmoney.domain.capture

import com.nijika21.yourmoney.domain.model.WalletCatalog

/**
 * The built-in capture whitelist derived from [WalletCatalog].
 *
 * Only active packages (either from here or explicitly linked by the user on a custom wallet
 * via `AllowlistCache`) ever have their notification content persisted locally.
 */
object SourceRegistry {

    data class Candidate(
        val packageName: String,
        val label: String,
        val walletId: String? = null,
        val verified: Boolean = false,
        val note: String? = null,
    )

    private val packageLabels: Map<String, String> = mapOf(
        "com.bca" to "BCA mobile",
        "com.bca.mybca.omni.android" to "myBCA",
        "com.gojek.gopay" to "GoPay",
        "com.gojek.app" to "Gojek / GoPay",
        "ovo.id" to "OVO",
        "com.shopeepay.id" to "ShopeePay",
        "com.shopee.id" to "Shopee (ShopeePay)",
        "id.dana" to "DANA",
        "com.jago.digitalBanking" to "Bank Jago",
        "id.bmri.livin" to "Livin' Mandiri",
        "id.co.bri.brimo" to "BRImo",
        "id.bni.wondr" to "wondr by BNI",
        "src.com.bni" to "BNI Mobile",
        "id.co.seabank.android" to "SeaBank",
        "id.co.bankbkemobile.digitalbank" to "SeaBank",
        "com.bcadigital.blu" to "blu by BCA",
        "com.btpn.dc" to "Jenius",
        "com.bsm.activity2" to "BSI Mobile",
        "co.id.bankbsi.superapp" to "BYOND by BSI",
        "com.telkom.mwallet" to "LinkAja",
        "com.paypal.android.p2pmobile" to "PayPal",
    )

    private val hardwareEvidence: Map<String, String> = mapOf(
        "com.bca" to "Confirmed on hardware 2026-08-06 (QRIS & transfer notifications).",
        "com.gojek.gopay" to "Confirmed on hardware 2026-08-06 (payment & top-up notifications).",
        "ovo.id" to "Confirmed on hardware (payment & top-up notifications).",
        "com.shopeepay.id" to "Confirmed on hardware 2026-08-06 (top-up & payment notifications).",
    )

    val candidates: List<Candidate> = WalletCatalog.presets.flatMap { preset ->
        preset.packages.map { pkg ->
            val evidence = hardwareEvidence[pkg]
            Candidate(
                packageName = pkg,
                label = packageLabels[pkg] ?: preset.nama,
                walletId = preset.id,
                verified = evidence != null,
                note = evidence,
            )
        }
    }

    private val packages: Set<String> = candidates.mapTo(mutableSetOf()) { it.packageName }

    fun isCaptured(packageName: String): Boolean = packageName in packages

    fun labelFor(packageName: String): String? =
        candidates.firstOrNull { it.packageName == packageName }?.label

    fun packagesFor(walletId: String): Set<String> =
        WalletCatalog.packagesFor(walletId)

    fun walletFor(packageName: String): String? =
        WalletCatalog.presetForPackage(packageName)?.id
}
