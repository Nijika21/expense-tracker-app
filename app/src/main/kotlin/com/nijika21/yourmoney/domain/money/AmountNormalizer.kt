package com.nijika21.yourmoney.domain.money

/**
 * Turns the amount as a bank wrote it into whole rupiah.
 *
 * The two sources on this phone disagree about what a separator means, and they
 * disagree in the *worst possible way* — the same character does opposite jobs:
 *
 * | Source | Written | Means |
 * |---|---|---|
 * | BCA | `IDR 8,127.00` | comma = thousands, dot = decimals |
 * | GoPay | `Rp8.127` | dot = thousands, no decimals |
 * | BCA (ATM) | `100,000` | comma = thousands, no marker at all |
 *
 * So the separator character cannot decide anything. What decides is **how many
 * digits follow the last one**: IDR has no circulating subunit (§2.3), so a
 * trailing group of one or two digits can only be a decimal fraction — BCA's
 * `.00` — while a trailing group of three is a thousands group. That single rule
 * covers every shape in the corpus without needing to know which bank wrote it.
 *
 * **Returns `null` rather than guessing.** A wrong amount is silently wrong money
 * in the ledger; an unparsed one lands in the UNRECOGNIZED queue where a human
 * sees it (§3.3). The asymmetry is the whole reason this is nullable.
 *
 * The currency marker is optional here, because BCA's ATM wording has none. That
 * is safe only because the *parser* supplies the context — `Berhasil - Tarik
 * Tunai 100,000` is anchored on the phrase, not on the digits. Nothing should
 * ever hand this a bare number pulled out of arbitrary prose: that is how
 * *"kamu dapet 26 GoPay Coins"* becomes 26 rupiah of income that never existed.
 */
object AmountNormalizer {

    /** `Rp`, `IDR`, `Rp.`, with or without the space that follows. */
    private val currencyMarker = Regex("""^\s*(?:rp|idr)\.?\s*""", RegexOption.IGNORE_CASE)

    /** Digits, optionally grouped — `8127`, `8.127`, `8,127`, `1.234.567`. */
    private val grouped = Regex("""\d{1,3}(?:[.,]\d{3})*""")

    /** Ungrouped digits, for sources that write `IDR 45000` flat. */
    private val plain = Regex("""\d+""")

    /**
     * `"IDR 8,127.00"` → `8127`, `"Rp8.127"` → `8127`, `"100,000"` → `100000`.
     * `null` when the token is not an amount this understands.
     */
    fun parse(token: String?): Long? {
        val stripped = token?.trim()?.replaceFirst(currencyMarker, "")?.trim() ?: return null
        if (stripped.isEmpty()) return null

        // Nothing but digits and separators may appear. A stray letter or symbol
        // means the caller handed over more than an amount, and the safe answer
        // is to decline rather than to salvage digits out of it.
        if (!stripped.all { it.isDigit() || it == '.' || it == ',' }) return null

        val lastSeparator = stripped.lastIndexOfAny(charArrayOf('.', ','))
        val digitsPart = if (lastSeparator < 0) {
            stripped
        } else {
            // One or two trailing digits can only be a decimal fraction, which
            // IDR does not have — drop it. Three is a thousands group, keep it.
            val tail = stripped.substring(lastSeparator + 1)
            if (tail.length in 1..2) stripped.substring(0, lastSeparator) else stripped
        }

        if (digitsPart.isEmpty()) return null

        // Once the decimal tail is gone, exactly one character may still be doing
        // the grouping. Both means the string is not a shape any of these sources
        // writes, and [grouped] alone would wave it through: `10,000.000` matches
        // as 10 + `,000` + `.000` and returns **ten million for ten thousand**.
        // That is the 1000x error this whole file's null-rather-than-guess rule
        // exists to prevent, and it is one wording rewrite away — BCA already
        // writes two decimals, and a third would land here.
        if (digitsPart.contains('.') && digitsPart.contains(',')) return null

        if (!digitsPart.matches(grouped) && !digitsPart.matches(plain)) return null

        // Truncating the fraction rather than rounding it is deliberate: the only
        // fraction that occurs is `.00`, and rounding a hypothetical `.50` up
        // would invent a rupiah the bank never moved.
        return digitsPart.filter { it.isDigit() }.toLongOrNull()
    }
}
