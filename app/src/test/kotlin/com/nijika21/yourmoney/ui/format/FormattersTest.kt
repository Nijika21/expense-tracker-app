package com.nijika21.yourmoney.ui.format

import com.nijika21.yourmoney.domain.model.Jenis
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The design-01 row/hero grammar (§2 of `docs/redesign-plan.md`): rows are
 * bare signed grouped figures with no `Rp`, the hero is `Rp` + space + grouped,
 * and a pindah row carries neither sign nor `Rp` — it names both wallets, so
 * either sign would be half true.
 */
class FormattersTest {

    @Test
    fun `row amounts are signed bare grouped figures`() {
        assertEquals("+4.000.000", formatRowAmount(Jenis.MASUK, 4_000_000))
        assertEquals("−45.000", formatRowAmount(Jenis.KELUAR, 45_000))
    }

    @Test
    fun `pindah rows carry no sign and no Rp`() {
        assertEquals("100.000", formatRowAmount(Jenis.PINDAH_DOMPET, 100_000))
    }

    @Test
    fun `signed bare shows a sign except for zero`() {
        assertEquals("+2.500", formatSignedBare(2_500))
        assertEquals("−2.500", formatSignedBare(-2_500))
        assertEquals("0", formatSignedBare(0))
    }

    @Test
    fun `hero is Rp space grouped with the typographic minus`() {
        assertEquals("Rp 3.515.000", formatHero(3_515_000))
        assertEquals("Rp 0", formatHero(0))
        assertEquals("−Rp 1.000", formatHero(-1_000))
    }
}
