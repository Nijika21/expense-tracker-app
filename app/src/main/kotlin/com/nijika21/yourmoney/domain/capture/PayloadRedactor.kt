package com.nijika21.yourmoney.domain.capture

import com.nijika21.yourmoney.domain.model.RawNotification

/** Redacts personal identifiers from raw notifications before sharing diagnostics samples. */
object PayloadRedactor {
    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val phoneRegex = Regex("""(?<!\d)(?:\+62|62|0)8\d{1,3}[\s-]?\d{3,4}[\s-]?\d{3,5}(?!\d)""")
    private val cardNumberRegex = Regex("""\b\d{4}[\s-]\d{4}[\s-]\d{4}[\s-]\d{4}\b""")
    private val otpCodeRegex = Regex("""(?<=\b(?:OTP|PIN|KODE|CODE)\b[:\s-]{0,5})\d{4,8}\b""", RegexOption.IGNORE_CASE)
    private val longDigitRunRegex = Regex("""(?<!\d)\d{8,19}(?!\d)""")

    fun redactText(raw: String): String {
        var out = raw
        out = emailRegex.replace(out, "<EMAIL>")
        out = phoneRegex.replace(out, "<PHONE>")
        out = cardNumberRegex.replace(out) { m ->
            val digits = m.value.filter(Char::isDigit)
            "****${digits.takeLast(4)}"
        }
        out = otpCodeRegex.replace(out, "<OTP>")
        out = longDigitRunRegex.replace(out) { m -> "****${m.value.takeLast(4)}" }
        return out
    }

    private fun escapeJson(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    fun formatRedactedSample(raw: RawNotification): String {
        val safeTitle = raw.title?.let(::redactText)?.let(::escapeJson) ?: ""
        val safeText = raw.text?.let(::redactText)?.let(::escapeJson) ?: ""
        val safeBigText = raw.bigText?.let(::redactText)?.let(::escapeJson) ?: ""
        return buildString {
            appendLine("{")
            appendLine("""  "packageName": "${escapeJson(raw.packageName)}",""")
            appendLine("""  "title": "$safeTitle",""")
            appendLine("""  "text": "$safeText",""")
            appendLine("""  "bigText": "$safeBigText",""")
            appendLine("""  "parseState": "${raw.parseState.name}"""")
            append("}")
        }
    }
}
