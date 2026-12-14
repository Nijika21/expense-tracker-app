package com.nijika21.yourmoney.domain.security

import java.util.Locale
import kotlin.math.min

/** Normalized fuzzy matcher for offline PIN recovery answers (Levenshtein <= 1 for length >= 4). */
object RecoveryMatcher {

    val DEFAULT_QUESTIONS: List<String> = listOf(
        "Nama hewan peliharaan pertama?",
        "Kota kelahiran ibu?",
        "Nama sekolah dasar (SD)?",
        "Makanan favorit masa kecil?",
        "Nama panggilan masa kecil?",
        "Judul film favorit pertama?",
    )

    fun normalize(input: String): String = input
        .lowercase(Locale.ROOT)
        .replace(NON_ALNUM, " ")
        .trim()
        .replace(MULTI_SPACE, " ")

    fun matchesSingle(input: String, expected: String): Boolean {
        val a = normalize(input)
        val b = normalize(expected)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        if (b.length < 4 || a.length < 4) return false
        return levenshtein(a, b) <= 1
    }

    fun matchesAll(inputs: List<String>, expected: List<String>): Boolean {
        if (expected.size != 3 || inputs.size != 3) return false
        return inputs.indices.all { idx -> matchesSingle(inputs[idx], expected[idx]) }
    }

    private fun levenshtein(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 1) return 2
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }

    private val NON_ALNUM = Regex("""[^\p{L}\p{N}\s]""")
    private val MULTI_SPACE = Regex("""\s+""")
}
