package com.nijika21.yourmoney.domain.money

/** Normalizes bank/e-wallet rupiah strings into whole `Long` rupiah, returning `null` on ambiguity. */
object AmountNormalizer {

    private val currencyMarker = Regex("""^\s*(?:rp|idr)\.?\s*""", RegexOption.IGNORE_CASE)
    private val grouped = Regex("""\d{1,3}(?:[.,]\d{3})*""")
    private val plain = Regex("""\d+""")

    fun parse(token: String?): Long? {
        val stripped = token?.trim()?.replaceFirst(currencyMarker, "")?.trim() ?: return null
        if (stripped.isEmpty()) return null
        if (!stripped.all { it.isDigit() || it == '.' || it == ',' }) return null

        val lastSeparator = stripped.lastIndexOfAny(charArrayOf('.', ','))
        val digitsPart = if (lastSeparator < 0) {
            stripped
        } else {
            val tail = stripped.substring(lastSeparator + 1)
            if (tail.length in 1..2) {
                val head = stripped.substring(0, lastSeparator)
                // Reject same separator used for both thousands and decimal tail (e.g. "10.000.50").
                if (head.contains(stripped[lastSeparator])) return null
                head
            } else {
                stripped
            }
        }

        if (digitsPart.isEmpty()) return null
        if (digitsPart.contains('.') && digitsPart.contains(',')) return null
        if (!digitsPart.matches(grouped) && !digitsPart.matches(plain)) return null

        return digitsPart.filter { it.isDigit() }.toLongOrNull()
    }
}
