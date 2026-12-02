package com.nijika21.yourmoney.domain.capture

import com.nijika21.yourmoney.domain.model.WalletIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The privacy boundary from TDD §3.3 is a correctness requirement, not
 * manners — it is what the setup screen promises the user. These tests exist
 * so that widening the whitelist is always a deliberate, visible act.
 */
class SourceRegistryTest {

    @Test
    fun `every declared candidate is captured`() {
        for (candidate in SourceRegistry.candidates) {
            assertTrue(
                "${candidate.packageName} is declared but not captured",
                SourceRegistry.isCaptured(candidate.packageName),
            )
        }
    }

    @Test
    fun `nothing outside the whitelist is captured`() {
        val outsiders = listOf(
            "com.whatsapp",
            "com.google.android.gm",
            "com.instagram.android",
            "com.android.systemui",
            "com.nijika21.yourmoney",
            "",
        )
        for (pkg in outsiders) {
            assertFalse("$pkg must not be captured", SourceRegistry.isCaptured(pkg))
        }
    }

    @Test
    fun `matching is exact, not prefix or substring`() {
        // "com.bca" is whitelisted; a lookalike package must not ride along.
        assertFalse(SourceRegistry.isCaptured("com.bca.fake"))
        assertFalse(SourceRegistry.isCaptured("com.bc"))
        assertFalse(SourceRegistry.isCaptured("notcom.bca"))
        assertTrue(SourceRegistry.isCaptured("com.bca"))
    }

    @Test
    fun `package names are unique`() {
        val names = SourceRegistry.candidates.map { it.packageName }
        assertTrue("duplicate package in registry", names.size == names.toSet().size)
    }

    @Test
    fun `labels resolve only for known packages`() {
        assertNull(SourceRegistry.labelFor("com.whatsapp"))
        for (candidate in SourceRegistry.candidates) {
            assertTrue(SourceRegistry.labelFor(candidate.packageName) == candidate.label)
        }
    }

    /**
     * Guard rail for M3, in its post-M1 form. `verified` used to be required to
     * be false everywhere; `com.bca` and `com.gojek.gopay` were confirmed on the
     * device on 2026-08-06, so the rule is now about evidence rather than
     * abstinence: flipping the flag costs you a note saying what you saw.
     *
     * Writing a parser against an unverified package name is the wasted work the
     * M1-before-M3 ordering exists to prevent.
     */
    @Test
    fun `a verified candidate has to carry its evidence`() {
        for (candidate in SourceRegistry.candidates) {
            if (!candidate.verified) continue
            assertTrue(
                "${candidate.packageName} is marked verified with no note — record the " +
                    "date and the wording you actually saw on the device",
                !candidate.note.isNullOrBlank(),
            )
        }
    }

    @Test
    fun `the sources confirmed on hardware stay verified`() {
        // A regression guard with a purpose: if a refactor resets these, M3 has
        // no idea which package names were guesses and which were proven.
        val verified = SourceRegistry.candidates.filter { it.verified }.map { it.packageName }
        assertTrue("com.bca lost its verified flag", "com.bca" in verified)
        assertTrue("com.gojek.gopay lost its verified flag", "com.gojek.gopay" in verified)
        // Confirmed 2026-08-06 by a real topup; each of these now has a parser
        // written against its captured wording.
        assertTrue("com.shopeepay.id lost its verified flag", "com.shopeepay.id" in verified)
    }

    @Test
    fun `a wallet claims every one of its packages, not just the verified one`() {
        // The whole point of the mapping: `wallet.packageHint` names one package
        // per wallet, and a receipt can arrive from either app. Anything keyed
        // off the hint alone goes blind exactly when a platform moves its
        // notifications to the sibling.
        assertEquals(
            setOf("com.bca", "com.bca.mybca.omni.android"),
            SourceRegistry.packagesFor(WalletIds.BCA),
        )
        assertEquals(
            setOf("com.gojek.gopay", "com.gojek.app"),
            SourceRegistry.packagesFor(WalletIds.GOPAY),
        )
        assertEquals(
            setOf("com.shopeepay.id", "com.shopee.id"),
            SourceRegistry.packagesFor(WalletIds.SHOPEEPAY),
        )
        assertEquals(setOf("ovo.id"), SourceRegistry.packagesFor(WalletIds.OVO))
    }

    @Test
    fun `Tunai owns no package - no app announces cash`() {
        assertTrue(SourceRegistry.packagesFor(WalletIds.TUNAI).isEmpty())
    }

    @Test
    fun `every package resolves back to the wallet that claims it`() {
        for (candidate in SourceRegistry.candidates) {
            val wallet = SourceRegistry.walletFor(candidate.packageName)
            assertNotNull("${candidate.packageName} maps to no wallet", wallet)
            assertTrue(
                "${candidate.packageName} is not in its own wallet's package set",
                candidate.packageName in SourceRegistry.packagesFor(wallet!!),
            )
        }
    }

    @Test
    fun `an unmapped package has no wallet`() {
        assertNull(SourceRegistry.walletFor("com.whatsapp"))
    }

    @Test
    fun `packages never seen on the device are not claimed as verified`() {
        val unproven = listOf(
            "com.bca.mybca.omni.android",
            "com.gojek.app",
            // The wallet's own app has delivered; the Shopee app it is embedded
            // in has not, so it stays a candidate rather than evidence.
            "com.shopee.id",
        )
        for (pkg in unproven) {
            val candidate = SourceRegistry.candidates.first { it.packageName == pkg }
            assertFalse(
                "$pkg has never delivered a notification on the device",
                candidate.verified,
            )
        }
    }
}
