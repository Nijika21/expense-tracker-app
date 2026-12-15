package com.nijika21.yourmoney.domain.capture

/**
 * Pure-Kotlin privacy and safety guard rejecting OTP, PIN, password, CVV, login alerts,
 * and failed/declined transaction notices before persistence or monetary parsing.
 */
object SensitiveContentGuard {

    private val securityPatterns = listOf(
        Regex("""\botp\b""", RegexOption.IGNORE_CASE),
        Regex("""one[\s-]*time\s*(?:password|passcode|pin|code)""", RegexOption.IGNORE_CASE),
        Regex("""kode\s*(?:verifikasi|otp|rahasia|keamanan|akses)""", RegexOption.IGNORE_CASE),
        Regex("""verification\s*code""", RegexOption.IGNORE_CASE),
        Regex("""(?:jangan\s*(?:berikan|bagikan|sebar)|rahasia|do\s*not\s*share)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:kata\s*sandi|password|passcode|mpin|cvv|cvc)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:reset|ubah|ganti|salah|wrong|enter|masukkan|blokir|terblokir)\s+pin\b""", RegexOption.IGNORE_CASE),
        Regex("""\bpin\s+(?:anda|kamu|salah|diblokir|blocked|expired|reset)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:new\s+(?:device\s+)?login|login\s+(?:baru|terdeteksi|perangkat)|security\s+alert|peringatan\s+keamanan)\b""", RegexOption.IGNORE_CASE),
    )

    private val failedAttemptPatterns = listOf(
        Regex("""\b(?:gagal|failed|ditolak|declined|unsuccessful|dibatalkan|cancelled|canceled)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:saldo\s+tidak\s+cukup|insufficient\s+(?:balance|funds?))\b""", RegexOption.IGNORE_CASE),
    )

    private fun combine(title: String?, text: String?, bigText: String?): String =
        listOfNotNull(title, text, bigText)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    /** True when the notification contains OTP, PIN, credential, or security-login content. */
    fun isSensitive(title: String?, text: String?, bigText: String?): Boolean {
        val combined = combine(title, text, bigText)
        if (combined.isEmpty()) return false
        return securityPatterns.any { it.containsMatchIn(combined) }
    }

    /** True when the notification describes a failed, declined, or cancelled transaction attempt. */
    fun isFailedAttempt(title: String?, text: String?, bigText: String?): Boolean {
        val combined = combine(title, text, bigText)
        if (combined.isEmpty()) return false
        return failedAttemptPatterns.any { it.containsMatchIn(combined) }
    }
}
