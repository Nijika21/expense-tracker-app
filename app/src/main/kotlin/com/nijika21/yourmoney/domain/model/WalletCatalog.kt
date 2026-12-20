package com.nijika21.yourmoney.domain.model

/**
 * Single source of truth for all 15 built-in bank & e-wallet presets.
 *
 * `verifiedOnHardware` honestly distinguishes the 6 apps verified against physical-device
 * notification captures from the 9 apps powered by community-sourced built-in patterns.
 * All 15 are backed by Tier-2 user templates and Tier-3 fallback review.
 */
data class WalletPreset(
    val id: String,
    val nama: String,
    val jenis: WalletJenis,
    val packages: List<String>,
    val urutan: Int,
    val verifiedOnHardware: Boolean,
    val defaultCurrencyCode: String = "IDR",
    val defaultExchangeRateToIdr: Long = 1L,
) {
    val primaryPackage: String get() = packages.first()
}

object WalletCatalog {

    val presets: List<WalletPreset> = listOf(
        WalletPreset(
            id = WalletIds.BCA,
            nama = "BCA",
            jenis = WalletJenis.BANK,
            packages = listOf("com.bca", "com.bca.mybca.omni.android"),
            urutan = 0,
            verifiedOnHardware = true,
        ),
        WalletPreset(
            id = WalletIds.GOPAY,
            nama = "GoPay",
            jenis = WalletJenis.EWALLET,
            packages = listOf("com.gojek.gopay", "com.gojek.app"),
            urutan = 1,
            verifiedOnHardware = true,
        ),
        WalletPreset(
            id = WalletIds.OVO,
            nama = "OVO",
            jenis = WalletJenis.EWALLET,
            packages = listOf("ovo.id"),
            urutan = 2,
            verifiedOnHardware = true,
        ),
        WalletPreset(
            id = WalletIds.SHOPEEPAY,
            nama = "ShopeePay",
            jenis = WalletJenis.EWALLET,
            packages = listOf("com.shopeepay.id", "com.shopee.id"),
            urutan = 3,
            verifiedOnHardware = true,
        ),
        WalletPreset(
            id = WalletIds.DANA,
            nama = "DANA",
            jenis = WalletJenis.EWALLET,
            packages = listOf("id.dana"),
            urutan = 4,
            verifiedOnHardware = true,
        ),
        WalletPreset(
            id = WalletIds.JAGO,
            nama = "Bank Jago",
            jenis = WalletJenis.BANK,
            packages = listOf("com.jago.digitalBanking"),
            urutan = 5,
            verifiedOnHardware = true,
        ),
        WalletPreset(
            id = WalletIds.LIVIN,
            nama = "Livin' Mandiri",
            jenis = WalletJenis.BANK,
            packages = listOf("id.bmri.livin"),
            urutan = 6,
            verifiedOnHardware = false,
        ),
        WalletPreset(
            id = WalletIds.BRIMO,
            nama = "BRImo",
            jenis = WalletJenis.BANK,
            packages = listOf("id.co.bri.brimo"),
            urutan = 7,
            verifiedOnHardware = false,
        ),
        WalletPreset(
            id = WalletIds.WONDR,
            nama = "wondr BNI",
            jenis = WalletJenis.BANK,
            packages = listOf("id.bni.wondr", "src.com.bni"),
            urutan = 8,
            verifiedOnHardware = false,
        ),
        WalletPreset(
            id = WalletIds.SEABANK,
            nama = "SeaBank",
            jenis = WalletJenis.BANK,
            packages = listOf("id.co.seabank.android", "id.co.bankbkemobile.digitalbank"),
            urutan = 9,
            verifiedOnHardware = false,
        ),
        WalletPreset(
            id = WalletIds.BLU,
            nama = "blu by BCA",
            jenis = WalletJenis.BANK,
            packages = listOf("com.bcadigital.blu"),
            urutan = 10,
            verifiedOnHardware = false,
        ),
        WalletPreset(
            id = WalletIds.JENIUS,
            nama = "Jenius",
            jenis = WalletJenis.BANK,
            packages = listOf("com.btpn.dc"),
            urutan = 11,
            verifiedOnHardware = false,
        ),
        WalletPreset(
            id = WalletIds.BSI,
            nama = "BSI Mobile",
            jenis = WalletJenis.BANK,
            packages = listOf("com.bsm.activity2", "co.id.bankbsi.superapp"),
            urutan = 12,
            verifiedOnHardware = false,
        ),
        WalletPreset(
            id = WalletIds.LINKAJA,
            nama = "LinkAja",
            jenis = WalletJenis.EWALLET,
            packages = listOf("com.telkom.mwallet"),
            urutan = 13,
            verifiedOnHardware = false,
        ),
        WalletPreset(
            id = WalletIds.PAYPAL,
            nama = "PayPal",
            jenis = WalletJenis.EWALLET,
            packages = listOf("com.paypal.android.p2pmobile"),
            urutan = 14,
            verifiedOnHardware = false,
            defaultCurrencyCode = "USD",
            defaultExchangeRateToIdr = 16_000L,
        ),
    )

    private val byIdMap: Map<String, WalletPreset> = presets.associateBy { it.id }

    fun byId(id: String): WalletPreset? = byIdMap[id]

    fun packagesFor(walletId: String): Set<String> =
        byIdMap[walletId]?.packages?.toSet().orEmpty()

    fun presetForPackage(packageName: String): WalletPreset? =
        presets.firstOrNull { packageName in it.packages }
}
