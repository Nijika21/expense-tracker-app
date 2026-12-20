package com.nijika21.yourmoney.domain.money

import java.math.BigInteger
import java.util.Locale

data class SupportedCurrency(
    val code: String,
    val symbol: String,
    val name: String,
    val minorScale: Long,
    val decimals: Int,
    val defaultRateToIdr: Long,
)

/**
 * Pure-Kotlin multi-currency math and deterministic formatting.
 * Conversions use integer [BigInteger] half-up rounding so there is zero
 * floating-point drift or overflow.
 */
object CurrencyFormat {

    private val MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE)
    private val MIN_LONG = BigInteger.valueOf(Long.MIN_VALUE)
    private val DOT_GROUPED = Regex("""\d{1,3}(?:\.\d{3})*""")
    private val COMMA_GROUPED = Regex("""\d{1,3}(?:,\d{3})*""")
    private val DOT_MULTI_GROUPED = Regex("""\d{1,3}(?:\.\d{3})+""")
    private val COMMA_MULTI_GROUPED = Regex("""\d{1,3}(?:,\d{3})+""")
    private val SHORT_GROUP_HEAD = Regex("""\d{1,3}""")

    val supported: List<SupportedCurrency> = listOf(
        SupportedCurrency(code = "IDR", symbol = "Rp", name = "Rupiah", minorScale = 1L, decimals = 0, defaultRateToIdr = 1L),
        SupportedCurrency(code = "USD", symbol = "$", name = "US Dollar", minorScale = 100L, decimals = 2, defaultRateToIdr = 16_000L),
        SupportedCurrency(code = "EUR", symbol = "€", name = "Euro", minorScale = 100L, decimals = 2, defaultRateToIdr = 17_500L),
        SupportedCurrency(code = "SGD", symbol = "S$", name = "Singapore Dollar", minorScale = 100L, decimals = 2, defaultRateToIdr = 12_000L),
        SupportedCurrency(code = "MYR", symbol = "RM", name = "Malaysian Ringgit", minorScale = 100L, decimals = 2, defaultRateToIdr = 3_600L),
        SupportedCurrency(code = "GBP", symbol = "£", name = "British Pound", minorScale = 100L, decimals = 2, defaultRateToIdr = 20_500L),
        SupportedCurrency(code = "AUD", symbol = "A$", name = "Australian Dollar", minorScale = 100L, decimals = 2, defaultRateToIdr = 10_500L),
        SupportedCurrency(code = "JPY", symbol = "¥", name = "Japanese Yen", minorScale = 1L, decimals = 0, defaultRateToIdr = 110L),
    )

    private val idr: SupportedCurrency = supported.first()
    private val byCodeMap: Map<String, SupportedCurrency> = supported.associateBy { it.code }

    fun byCode(code: String): SupportedCurrency =
        byCodeMap[code.trim().uppercase(Locale.ROOT)] ?: idr

    fun isForeign(code: String): Boolean = !code.equals("IDR", ignoreCase = true)

    fun scaleFor(code: String): Long = byCode(code).minorScale

    fun defaultRateFor(code: String): Long = byCode(code).defaultRateToIdr

    /** Converts minor units of [currencyCode] into whole IDR using symmetric half-up rounding. */
    fun toIdr(minorUnits: Long, currencyCode: String, exchangeRateToIdr: Long): Long {
        if (!isForeign(currencyCode)) return minorUnits
        val currency = byCode(currencyCode)
        if (currency.code == idr.code) return minorUnits
        val rate = exchangeRateToIdr.coerceAtLeast(1L)
        return mulDivHalfUp(minorUnits, rate, currency.minorScale)
    }

    /** Converts whole IDR into minor units of [currencyCode] using symmetric half-up rounding. */
    fun fromIdrToMinor(idr: Long, currencyCode: String, exchangeRateToIdr: Long): Long {
        if (!isForeign(currencyCode)) return idr
        val currency = byCode(currencyCode)
        if (currency.code == this.idr.code) return idr
        val rate = if (exchangeRateToIdr <= 0L) currency.defaultRateToIdr else exchangeRateToIdr
        return mulDivHalfUp(idr, currency.minorScale, rate)
    }

    /**
     * Parses a user or notification decimal string into non-negative minor units.
     * Supports both `.` and `,` as decimal separators when [SupportedCurrency.decimals] > 0,
     * along with matching thousands separators (e.g. `"1,234.50"`, `"1.234,50"`, `"12.5"`).
     */
    fun parseDecimalInputToMinor(input: String, currencyCode: String): Long? {
        val currency = byCode(currencyCode)
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.contains('-') || trimmed.contains(Rupiah.MINUS)) return null

        val cleaned = stripCurrencyPrefix(trimmed, currency)
        if (cleaned.isEmpty()) return null

        if (currency.decimals == 0) {
            return AmountNormalizer.parse(cleaned)
        }

        if (!cleaned.all { it.isDigit() || it == '.' || it == ',' }) return null

        val lastDot = cleaned.lastIndexOf('.')
        val lastComma = cleaned.lastIndexOf(',')

        val intPart: String
        val fracPart: String
        when {
            lastDot >= 0 && lastComma >= 0 -> {
                val decimalIdx = maxOf(lastDot, lastComma)
                val decimalSep = cleaned[decimalIdx]
                val head = cleaned.substring(0, decimalIdx)
                val tail = cleaned.substring(decimalIdx + 1)
                if (tail.isEmpty() || tail.length > currency.decimals || !tail.all(Char::isDigit)) {
                    return null
                }
                val expectedGrouped = if (decimalSep == '.') COMMA_GROUPED else DOT_GROUPED
                if (!head.matches(expectedGrouped)) return null
                intPart = head.filter(Char::isDigit)
                fracPart = tail
            }

            lastDot >= 0 || lastComma >= 0 -> {
                val sep = if (lastDot >= 0) '.' else ','
                val count = cleaned.count { it == sep }
                if (count > 1) {
                    val expectedMultiGrouped = if (sep == '.') DOT_MULTI_GROUPED else COMMA_MULTI_GROUPED
                    if (!cleaned.matches(expectedMultiGrouped)) return null
                    intPart = cleaned.filter(Char::isDigit)
                    fracPart = ""
                } else {
                    val sepIdx = if (lastDot >= 0) lastDot else lastComma
                    val head = cleaned.substring(0, sepIdx)
                    val tail = cleaned.substring(sepIdx + 1)
                    if (tail.isEmpty()) return null
                    when {
                        tail.length in 1..currency.decimals -> {
                            intPart = head
                            fracPart = tail
                        }

                        tail.length == 3 && head.matches(SHORT_GROUP_HEAD) -> {
                            intPart = head + tail
                            fracPart = ""
                        }

                        else -> return null
                    }
                }
            }

            else -> {
                intPart = cleaned
                fracPart = ""
            }
        }

        if (intPart.isEmpty() && fracPart.isEmpty()) return null
        val whole = if (intPart.isEmpty()) 0L else intPart.toLongOrNull() ?: return null
        val paddedFrac = fracPart.padEnd(currency.decimals, '0')
        val frac = if (paddedFrac.isEmpty()) 0L else paddedFrac.toLongOrNull() ?: return null
        return try {
            Math.addExact(Math.multiplyExact(whole, currency.minorScale), frac)
        } catch (_: ArithmeticException) {
            null
        }
    }

    /** Formats minor units with currency symbol; IDR delegates directly to [Rupiah.format]. */
    fun formatMinor(minorUnits: Long, currencyCode: String): String {
        val currency = byCode(currencyCode)
        if (currency.code == idr.code) return Rupiah.format(minorUnits)
        val sign = if (minorUnits < 0L) Rupiah.MINUS.toString() else ""
        val magnitude = formatMinorBare(minorUnits, currency.code, grouped = true).removePrefix("-")
        return "$sign${currency.symbol}$magnitude"
    }

    /** Formats minor units without a currency symbol; defaults to ungrouped text-input form. */
    fun formatMinorBare(minorUnits: Long, currencyCode: String, grouped: Boolean = false): String {
        val currency = byCode(currencyCode)
        val negative = minorUnits < 0L
        val prefix = if (negative) "-" else ""
        val absBig = BigInteger.valueOf(minorUnits).abs()

        if (currency.decimals == 0) {
            val digits = absBig.toString()
            val sep = if (currency.code == idr.code) '.' else ','
            val body = if (grouped) groupWith(digits, sep) else digits
            return "$prefix$body"
        }

        val (whole, frac) = absBig.divideAndRemainder(BigInteger.valueOf(currency.minorScale))
        val wholeDigits = whole.toString()
        val wholeStr = if (grouped) groupWith(wholeDigits, ',') else wholeDigits
        val fracStr = frac.toString().padStart(currency.decimals, '0')
        return "$prefix$wholeStr.$fracStr"
    }

    /** Formats an exchange rate using the app's [Rupiah.format] house style (e.g. `"1 USD = Rp18.000"`). */
    fun formatRate(currencyCode: String, rateToIdr: Long): String {
        val currency = byCode(currencyCode)
        return "1 ${currency.code} = ${Rupiah.format(rateToIdr)}"
    }

    private fun mulDivHalfUp(value: Long, multiplier: Long, divisor: Long): Long {
        if (value == 0L) return 0L
        val negative = value < 0L
        val absValue = BigInteger.valueOf(value).abs()
        val product = absValue.multiply(BigInteger.valueOf(multiplier))
        val div = BigInteger.valueOf(divisor)
        val rounded = product.add(div.shiftRight(1)).divide(div)
        val signed = if (negative) rounded.negate() else rounded
        return when {
            signed > MAX_LONG -> Long.MAX_VALUE
            signed < MIN_LONG -> Long.MIN_VALUE
            else -> signed.toLong()
        }
    }

    private fun stripCurrencyPrefix(value: String, currency: SupportedCurrency): String {
        val prefixes = listOf(currency.code, currency.symbol).sortedByDescending { it.length }
        for (prefix in prefixes) {
            if (value.startsWith(prefix, ignoreCase = true)) {
                return value.substring(prefix.length).trim()
            }
        }
        return value
    }

    private fun groupWith(digits: String, separator: Char): String {
        val out = StringBuilder(digits.length + digits.length / 3)
        for ((i, c) in digits.withIndex()) {
            if (i > 0 && (digits.length - i) % 3 == 0) out.append(separator)
            out.append(c)
        }
        return out.toString()
    }
}
