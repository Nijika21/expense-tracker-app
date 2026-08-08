package com.nijika21.yourmoney.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The two sources on this phone use the same characters to mean opposite things
 * (§3 corpus README), so these cases are the whole reason the normaliser exists
 * rather than a `replace(".", "")`.
 */
class AmountNormalizerTest {

    @Test
    fun `both real corpus shapes normalise to the same rupiah`() {
        // The live transfer pair: BCA and GoPay describing one Rp8.127 movement.
        assertEquals(8127L, AmountNormalizer.parse("IDR 8,127.00"))
        assertEquals(8127L, AmountNormalizer.parse("Rp8.127"))
    }

    @Test
    fun `dot and comma are interchangeable as thousands separators`() {
        // The separator character decides nothing; only the trailing group does.
        assertEquals(100000L, AmountNormalizer.parse("100,000"))
        assertEquals(100000L, AmountNormalizer.parse("100.000"))
        assertEquals(26374L, AmountNormalizer.parse("Rp26.374"))
        assertEquals(150000L, AmountNormalizer.parse("IDR 150,000"))
    }

    @Test
    fun `a two-digit tail is a decimal fraction and is dropped`() {
        // IDR has no circulating subunit (§2.3), so this can only be BCA's ".00".
        assertEquals(8127L, AmountNormalizer.parse("8,127.00"))
        assertEquals(45000L, AmountNormalizer.parse("Rp45.000,00"))
        // Truncated, never rounded: rounding up invents a rupiah the bank never moved.
        assertEquals(1L, AmountNormalizer.parse("1,50"))
    }

    @Test
    fun `a three-digit tail is a thousands group and is kept`() {
        assertEquals(1234567L, AmountNormalizer.parse("1.234.567"))
        assertEquals(1234567L, AmountNormalizer.parse("1,234,567"))
    }

    @Test
    fun `the currency marker is optional and case-insensitive`() {
        // BCA's ATM wording carries no marker at all.
        assertEquals(150000L, AmountNormalizer.parse("150,000"))
        assertEquals(45000L, AmountNormalizer.parse("rp45.000"))
        assertEquals(45000L, AmountNormalizer.parse("Rp. 45.000"))
        assertEquals(45000L, AmountNormalizer.parse("idr 45000"))
        assertEquals(45000L, AmountNormalizer.parse("  IDR 45000  "))
    }

    @Test
    fun `anything that is not purely an amount is declined`() {
        // Declining costs a row in the UNRECOGNIZED queue, which a human sees.
        // Guessing costs silently wrong money, which nobody sees.
        assertNull(AmountNormalizer.parse(null))
        assertNull(AmountNormalizer.parse(""))
        assertNull(AmountNormalizer.parse("   "))
        assertNull(AmountNormalizer.parse("Rp"))
        assertNull(AmountNormalizer.parse("26 GoPay Coins"))
        assertNull(AmountNormalizer.parse("8.127 ke PT KEPO"))
        assertNull(AmountNormalizer.parse("abc"))
        assertNull(AmountNormalizer.parse("."))
    }

    @Test
    fun `malformed grouping is declined rather than salvaged`() {
        // "12.34.567" is not a number any source writes; taking the digits anyway
        // would turn a wording change into a plausible-looking wrong amount.
        assertNull(AmountNormalizer.parse("12.34.567"))
        assertNull(AmountNormalizer.parse("1.2345"))
    }

    @Test
    fun `zero is a real amount and not a failure`() {
        assertEquals(0L, AmountNormalizer.parse("Rp0"))
        assertEquals(0L, AmountNormalizer.parse("IDR 0.00"))
    }

    @Test
    fun `two separators in grouping position are declined, not multiplied by a thousand`() {
        // The worst bug this file can have, and it was reachable. A trailing group
        // of three digits is treated as thousands, so "10,000.000" kept its whole
        // tail and matched the grouped pattern as 10 + ",000" + ".000" —
        // returning TEN MILLION for ten thousand. BCA already writes two
        // decimals; a copy change to three would have landed exactly here.
        assertNull(AmountNormalizer.parse("10,000.000"))
        assertNull(AmountNormalizer.parse("1,000.000"))
        assertNull(AmountNormalizer.parse("IDR 10,000.000"))

        // The legitimate mixes still work: the decimal tail is dropped first, so
        // only one separator is left doing the grouping.
        assertEquals(8127L, AmountNormalizer.parse("IDR 8,127.00"))
        assertEquals(1000L, AmountNormalizer.parse("Rp1.000,50"))
        assertEquals(1234567L, AmountNormalizer.parse("1.234.567,89"))
    }

    @Test
    fun `a trailing sentence period does not reach the parser`() {
        // Guards the parser-side fix rather than this file: the amount captures
        // are `[\d.,]*\d`, so a full stop after the figure is left behind. Were
        // one to arrive anyway, declining is the right answer.
        assertNull(AmountNormalizer.parse("Rp 10,000.00."))
    }
}
