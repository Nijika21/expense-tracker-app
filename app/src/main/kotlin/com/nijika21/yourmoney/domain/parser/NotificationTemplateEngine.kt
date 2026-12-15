package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.money.AmountNormalizer

enum class CustomRuleAction {
    KELUAR,
    MASUK,
    IGNORE,
}

data class CustomParserRule(
    val id: String,
    val walletId: String,
    val packageName: String,
    val titleContains: String? = null,
    val templatePattern: String,
    val action: CustomRuleAction,
    val createdAt: Long = 0L,
)

class CompiledTemplate internal constructor(
    val regex: Regex,
    val amountGroup: Int?,
    val keteranganGroup: Int?,
    val literalCharCount: Int,
)

/**
 * Safe pure-Kotlin template compiler, synthesizer, and matcher for user-taught notification rules.
 * Never evaluates raw user regex — every literal segment is escaped via [Regex.escape] to prevent ReDoS.
 */
object NotificationTemplateEngine {
    const val PLACEHOLDER_NOMINAL = "{NOMINAL}"
    const val PLACEHOLDER_KETERANGAN = "{KETERANGAN}"
    const val PLACEHOLDER_ABAIKAN = "{ABAIKAN}"

    private val placeholderRegex = Regex("""\{(NOMINAL|KETERANGAN|ABAIKAN)\}""")
    private val whitespaceRegex = Regex("""\s+""")
    private val currencyAmountRegex = Regex("""(?:Rp\.?|IDR)\s*[\d.,]*\d""", RegexOption.IGNORE_CASE)
    private val dateTimeVolatileRegex = Regex(
        """\b(?:\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{4}[/-]\d{1,2}[/-]\d{1,2}|\d{1,2}:\d{2}(?::\d{2})?(?:\s*(?:WIB|WITA|WIT))?)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val refVolatileRegex = Regex(
        """\b(?:ref(?:erensi)?|no\.?\s*ref|trx\s*id|id\s*transaksi)\s*[:#-]?\s*[A-Za-z0-9._:/-]{4,}""",
        RegexOption.IGNORE_CASE,
    )
    private val longNumberVolatileRegex = Regex("""(?:#\d{4,}|\b\d{6,}\b)""")
    private val repeatedIgnoreRegex = Regex("""(?:\{ABAIKAN\}\s*){2,}""")

    private const val AMOUNT_PATTERN = """((?:(?:Rp\.?|IDR)\s*)?(?:\d[\d.,]*\d|\d))"""
    private const val KETERANGAN_PATTERN = """(.+?)"""
    private const val ABAIKAN_PATTERN = """(?:.+?)"""
    private const val MIN_LITERAL_CHARS = 3
    private const val MAX_TEMPLATE_LEN = 300
    private const val MAX_IGNORE_PLACEHOLDERS = 6

    fun validate(template: String, isIgnoreRule: Boolean = false): String? {
        val normalized = normalize(template)
        if (normalized.isEmpty()) return "Pola tidak boleh kosong."
        if (normalized.length > MAX_TEMPLATE_LEN) {
            return "Pola terlalu panjang (maksimal $MAX_TEMPLATE_LEN karakter)."
        }
        if (SensitiveContentGuard.isSensitive(null, normalized, null)) {
            return "Pola tidak boleh berisi konten OTP atau keamanan."
        }
        if (repeatedIgnoreRegex.containsMatchIn(normalized)) {
            return "Placeholder $PLACEHOLDER_ABAIKAN tidak boleh berurutan."
        }
        val tokens = placeholderRegex.findAll(normalized).map { it.value }.toList()
        val nominalCount = tokens.count { it == PLACEHOLDER_NOMINAL }
        if (!isIgnoreRule && nominalCount != 1) {
            return "Pola transaksi harus memiliki tepat satu $PLACEHOLDER_NOMINAL."
        }
        if (tokens.count { it == PLACEHOLDER_KETERANGAN } > 1) {
            return "Pola hanya boleh memiliki maksimal satu $PLACEHOLDER_KETERANGAN."
        }
        if (tokens.count { it == PLACEHOLDER_ABAIKAN } > MAX_IGNORE_PLACEHOLDERS) {
            return "Terlalu banyak $PLACEHOLDER_ABAIKAN (maksimal $MAX_IGNORE_PLACEHOLDERS)."
        }
        val literalChars = placeholderRegex.replace(normalized, "").count { !it.isWhitespace() }
        if (literalChars < MIN_LITERAL_CHARS) {
            return "Pola terlalu umum. Pertahankan minimal $MIN_LITERAL_CHARS huruf teks asli."
        }
        return null
    }

    fun compile(template: String, isIgnoreRule: Boolean = false): CompiledTemplate? {
        if (validate(template, isIgnoreRule) != null) return null
        val normalized = normalize(template)
        val sb = StringBuilder(if (isIgnoreRule) "" else "^")
        var cursor = 0
        var groupIndex = 0
        var amountGroup: Int? = null
        var ketGroup: Int? = null
        var literalCount = 0

        placeholderRegex.findAll(normalized).forEach { match ->
            if (match.range.first > cursor) {
                val lit = normalized.substring(cursor, match.range.first)
                literalCount += lit.count { !it.isWhitespace() }
                appendEscapedLiteral(sb, lit)
            }
            when (match.value) {
                PLACEHOLDER_NOMINAL -> {
                    groupIndex++
                    amountGroup = groupIndex
                    sb.append(AMOUNT_PATTERN)
                }
                PLACEHOLDER_KETERANGAN -> {
                    groupIndex++
                    ketGroup = groupIndex
                    sb.append(KETERANGAN_PATTERN)
                }
                PLACEHOLDER_ABAIKAN -> sb.append(ABAIKAN_PATTERN)
            }
            cursor = match.range.last + 1
        }
        if (cursor < normalized.length) {
            val tail = normalized.substring(cursor)
            literalCount += tail.count { !it.isWhitespace() }
            appendEscapedLiteral(sb, tail)
        }
        if (!isIgnoreRule) sb.append("""[\s.,!?\p{So}\uFE0E\uFE0F]*$""")

        return CompiledTemplate(
            regex = Regex(sb.toString(), setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
            amountGroup = amountGroup,
            keteranganGroup = ketGroup,
            literalCharCount = literalCount,
        )
    }

    /** Synthesizes a reusable template from a real notification body by parameterizing amount, dates, refs, and merchant. */
    fun synthesizeFromSample(sampleBody: String, keteranganHint: String? = null): String? {
        val clean = trimTrailingNoise(normalize(stripReportedBalanceClause(sampleBody)))
        if (clean.isEmpty()) return null

        val amounts = currencyAmountRegex.findAll(clean).toList()
        if (amounts.isEmpty()) return null

        val builder = StringBuilder(clean)
        for (sec in amounts.drop(1).asReversed()) {
            builder.replace(sec.range.first, sec.range.last + 1, PLACEHOLDER_ABAIKAN)
        }
        val primary = amounts.first()
        builder.replace(primary.range.first, primary.range.last + 1, PLACEHOLDER_NOMINAL)

        var working = builder.toString()
        working = dateTimeVolatileRegex.replace(working, PLACEHOLDER_ABAIKAN)
        working = refVolatileRegex.replace(working, PLACEHOLDER_ABAIKAN)
        working = longNumberVolatileRegex.replace(working, PLACEHOLDER_ABAIKAN)
        working = repeatedIgnoreRegex.replace(working, "$PLACEHOLDER_ABAIKAN ")

        val hint = keteranganHint?.let(::trimTrailingNoise)?.takeIf {
            it.length >= 2 && !it.contains('{') && !it.contains('}') && !it.equals(clean, ignoreCase = true)
        }
        if (hint != null) {
            val hintRegex = Regex("""(?<![A-Za-z0-9])${Regex.escape(hint)}(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
            val m = hintRegex.find(working)
            if (m != null && !insidePlaceholder(working, m.range.first)) {
                working = working.substring(0, m.range.first) + PLACEHOLDER_KETERANGAN + working.substring(m.range.last + 1)
            }
        }

        val candidate = normalize(repeatedIgnoreRegex.replace(working, "$PLACEHOLDER_ABAIKAN "))
        if (validate(candidate) == null && matchesSample(candidate, clean)) return candidate

        // Fallback minimal template replacing only amounts.
        val minimalBuilder = StringBuilder(clean)
        for (sec in amounts.drop(1).asReversed()) {
            minimalBuilder.replace(sec.range.first, sec.range.last + 1, PLACEHOLDER_ABAIKAN)
        }
        minimalBuilder.replace(primary.range.first, primary.range.last + 1, PLACEHOLDER_NOMINAL)
        val minimal = normalize(minimalBuilder.toString())
        return minimal.takeIf { validate(it) == null && matchesSample(it, clean) }
    }

    /** Synthesizes an ignore pattern from a spam/promo notification body. */
    fun synthesizeIgnorePattern(sampleBody: String): String? {
        val clean = trimTrailingNoise(normalize(sampleBody))
        if (clean.isEmpty()) return null
        var working = currencyAmountRegex.replace(clean, PLACEHOLDER_ABAIKAN)
        working = dateTimeVolatileRegex.replace(working, PLACEHOLDER_ABAIKAN)
        working = longNumberVolatileRegex.replace(working, PLACEHOLDER_ABAIKAN)
        working = normalize(repeatedIgnoreRegex.replace(working, "$PLACEHOLDER_ABAIKAN "))
        return working.takeIf { validate(it, isIgnoreRule = true) == null }
    }

    /** Evaluates user-saved rules for [raw], most specific rule first. */
    fun match(raw: RawNotification, rules: List<CustomParserRule>): ParseOutcome {
        if (rules.isEmpty()) return ParseOutcome.NotMine
        if (SensitiveContentGuard.isSensitive(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored
        if (SensitiveContentGuard.isFailedAttempt(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored

        val rawBody = raw.body() ?: return ParseOutcome.NotMine
        val balance = extractReportedBalance(rawBody)
        val cleanBody = normalize(stripReportedBalanceClause(rawBody))
        if (cleanBody.isEmpty()) return ParseOutcome.NotMine

        val txRules = rules.filter { it.action != CustomRuleAction.IGNORE }
            .mapNotNull { r -> compile(r.templatePattern, isIgnoreRule = false)?.let { r to it } }
            .sortedWith(
                compareByDescending<Pair<CustomParserRule, CompiledTemplate>> { !it.first.titleContains.isNullOrBlank() }
                    .thenByDescending { it.second.literalCharCount }
                    .thenByDescending { it.first.createdAt },
            )

        for ((rule, compiled) in txRules) {
            val titleFilter = rule.titleContains?.trim()?.takeIf { it.isNotEmpty() }
            if (titleFilter != null && !raw.title.orEmpty().contains(titleFilter, ignoreCase = true)) continue

            val match = compiled.regex.matchEntire(cleanBody) ?: continue
            val rawAmt = compiled.amountGroup?.let { match.groupValues.getOrNull(it) }
            val nominal = AmountNormalizer.parse(rawAmt) ?: continue
            if (nominal <= 0L) continue

            val ket = compiled.keteranganGroup
                ?.let { match.groupValues.getOrNull(it) }
                ?.let(::trimTrailingNoise)
                ?.take(40)
                ?.takeIf { it.isNotEmpty() }
                ?: raw.title?.trim()?.take(40)?.takeIf { it.isNotEmpty() }
                ?: "Transaksi otomatis"

            val jenis = if (rule.action == CustomRuleAction.MASUK) Jenis.MASUK else Jenis.KELUAR
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = jenis,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = rule.walletId,
                    keterangan = ket,
                    transferCandidate = false,
                    reportedBalance = balance,
                ),
            )
        }

        val ignoreRules = rules.filter { it.action == CustomRuleAction.IGNORE }
        for (rule in ignoreRules) {
            val titleFilter = rule.titleContains?.trim()?.takeIf { it.isNotEmpty() }
            if (titleFilter != null && !raw.title.orEmpty().contains(titleFilter, ignoreCase = true)) continue
            val compiled = compile(rule.templatePattern, isIgnoreRule = true) ?: continue
            if (compiled.regex.containsMatchIn(cleanBody)) return ParseOutcome.Ignored
        }

        return ParseOutcome.NotMine
    }

    private fun matchesSample(template: String, cleanSample: String): Boolean {
        val compiled = compile(template) ?: return false
        val m = compiled.regex.matchEntire(cleanSample) ?: return false
        val rawAmt = compiled.amountGroup?.let { m.groupValues.getOrNull(it) }
        return (AmountNormalizer.parse(rawAmt) ?: 0L) > 0L
    }

    private fun insidePlaceholder(text: String, index: Int): Boolean {
        val open = text.lastIndexOf('{', index)
        if (open < 0) return false
        val close = text.lastIndexOf('}', index)
        return open > close
    }

    private fun normalize(text: String): String = text.replace(whitespaceRegex, " ").trim()

    private fun appendEscapedLiteral(sb: StringBuilder, literal: String) {
        var cursor = 0
        whitespaceRegex.findAll(literal).forEach { ws ->
            if (ws.range.first > cursor) {
                sb.append(Regex.escape(literal.substring(cursor, ws.range.first)))
            }
            sb.append("""\s+""")
            cursor = ws.range.last + 1
        }
        if (cursor < literal.length) {
            sb.append(Regex.escape(literal.substring(cursor)))
        }
    }
}
