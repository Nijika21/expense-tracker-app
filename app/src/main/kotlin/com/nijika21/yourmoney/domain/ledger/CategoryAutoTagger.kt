package com.nijika21.yourmoney.domain.ledger

import com.nijika21.yourmoney.domain.model.CategoryIds
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MerchantCategoryRule
import java.util.Locale

/** Pure keyword matcher that assigns an initial category to outgoing transactions. */
object CategoryAutoTagger {

    val builtInKeywordRules: List<Pair<String, String>> = listOf(
        // MAKAN
        "gofood" to CategoryIds.MAKAN,
        "grabfood" to CategoryIds.MAKAN,
        "shopeefood" to CategoryIds.MAKAN,
        "kopi" to CategoryIds.MAKAN,
        "coffee" to CategoryIds.MAKAN,
        "starbucks" to CategoryIds.MAKAN,
        "fore" to CategoryIds.MAKAN,
        "kenangan" to CategoryIds.MAKAN,
        "janji jiwa" to CategoryIds.MAKAN,
        "mixue" to CategoryIds.MAKAN,
        "warteg" to CategoryIds.MAKAN,
        "warung" to CategoryIds.MAKAN,
        "resto" to CategoryIds.MAKAN,
        "solaria" to CategoryIds.MAKAN,
        "bakmi" to CategoryIds.MAKAN,
        "mcd" to CategoryIds.MAKAN,
        "kfc" to CategoryIds.MAKAN,
        "hokben" to CategoryIds.MAKAN,
        "chatime" to CategoryIds.MAKAN,
        "nasi" to CategoryIds.MAKAN,
        "cafe" to CategoryIds.MAKAN,
        // TRANSPORT
        "goride" to CategoryIds.TRANSPORT,
        "gocar" to CategoryIds.TRANSPORT,
        "bluebird" to CategoryIds.TRANSPORT,
        "mrt" to CategoryIds.TRANSPORT,
        "lrt" to CategoryIds.TRANSPORT,
        "krl" to CategoryIds.TRANSPORT,
        "transjakarta" to CategoryIds.TRANSPORT,
        "kai" to CategoryIds.TRANSPORT,
        "pertamina" to CategoryIds.TRANSPORT,
        "shell" to CategoryIds.TRANSPORT,
        "spbu" to CategoryIds.TRANSPORT,
        "bensin" to CategoryIds.TRANSPORT,
        "parkir" to CategoryIds.TRANSPORT,
        "tol" to CategoryIds.TRANSPORT,
        "e-toll" to CategoryIds.TRANSPORT,
        // TAGIHAN
        "pln" to CategoryIds.TAGIHAN,
        "listrik" to CategoryIds.TAGIHAN,
        "pdam" to CategoryIds.TAGIHAN,
        "indihome" to CategoryIds.TAGIHAN,
        "biznet" to CategoryIds.TAGIHAN,
        "myrepublic" to CategoryIds.TAGIHAN,
        "firstmedia" to CategoryIds.TAGIHAN,
        "telkom" to CategoryIds.TAGIHAN,
        "telkomsel" to CategoryIds.TAGIHAN,
        "indosat" to CategoryIds.TAGIHAN,
        "xl" to CategoryIds.TAGIHAN,
        "axis" to CategoryIds.TAGIHAN,
        "smartfren" to CategoryIds.TAGIHAN,
        "pulsa" to CategoryIds.TAGIHAN,
        "paket data" to CategoryIds.TAGIHAN,
        "bpjs" to CategoryIds.TAGIHAN,
        "pajak" to CategoryIds.TAGIHAN,
        // BELANJA
        "indomaret" to CategoryIds.BELANJA,
        "alfamart" to CategoryIds.BELANJA,
        "alfamidi" to CategoryIds.BELANJA,
        "familymart" to CategoryIds.BELANJA,
        "lawson" to CategoryIds.BELANJA,
        "tokopedia" to CategoryIds.BELANJA,
        "shopee" to CategoryIds.BELANJA,
        "lazada" to CategoryIds.BELANJA,
        "blibli" to CategoryIds.BELANJA,
        "superindo" to CategoryIds.BELANJA,
        "hypermart" to CategoryIds.BELANJA,
        "transmart" to CategoryIds.BELANJA,
        "uniqlo" to CategoryIds.BELANJA,
        "ikea" to CategoryIds.BELANJA,
        "miniso" to CategoryIds.BELANJA,
        // LANGGANAN
        "spotify" to CategoryIds.LANGGANAN,
        "netflix" to CategoryIds.LANGGANAN,
        "youtube" to CategoryIds.LANGGANAN,
        "icloud" to CategoryIds.LANGGANAN,
        "google one" to CategoryIds.LANGGANAN,
        "apple" to CategoryIds.LANGGANAN,
        "vidio" to CategoryIds.LANGGANAN,
        "disney" to CategoryIds.LANGGANAN,
        "canva" to CategoryIds.LANGGANAN,
        "github" to CategoryIds.LANGGANAN,
        // HIBURAN
        "cgv" to CategoryIds.HIBURAN,
        "xxi" to CategoryIds.HIBURAN,
        "cinepolis" to CategoryIds.HIBURAN,
        "tix" to CategoryIds.HIBURAN,
        "steam" to CategoryIds.HIBURAN,
        "playstation" to CategoryIds.HIBURAN,
        "nintendo" to CategoryIds.HIBURAN,
        "bioskop" to CategoryIds.HIBURAN,
        "karaoke" to CategoryIds.HIBURAN,
        // KESEHATAN
        "apotek" to CategoryIds.KESEHATAN,
        "kimia farma" to CategoryIds.KESEHATAN,
        "century" to CategoryIds.KESEHATAN,
        "guardian" to CategoryIds.KESEHATAN,
        "watsons" to CategoryIds.KESEHATAN,
        "halodoc" to CategoryIds.KESEHATAN,
        "alodokter" to CategoryIds.KESEHATAN,
        "rumah sakit" to CategoryIds.KESEHATAN,
        "klinik" to CategoryIds.KESEHATAN,
        "dokter" to CategoryIds.KESEHATAN,
    )

    private val sortedBuiltInRules: List<Pair<String, String>> =
        builtInKeywordRules.sortedByDescending { it.first.length }

    private val shortKeywordRegexes: Map<String, Regex> by lazy {
        builtInKeywordRules
            .map { it.first }
            .filter { it.length <= 3 }
            .distinct()
            .associateWith { Regex("""\b${Regex.escape(it)}\b""") }
    }

    private data class NormalizedRule(
        val keyword: String,
        val categoryId: String,
        val createdAt: Long,
    )

    fun resolveCategory(
        jenis: Jenis,
        keterangan: String,
        catatan: String?,
        userRules: List<MerchantCategoryRule>,
        validCategoryIds: Set<String>? = null,
    ): String? {
        if (jenis != Jenis.KELUAR) return null

        val desc = keterangan.lowercase(Locale.ROOT).trim()
        val note = catatan?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (desc.isEmpty() && note.isEmpty()) return null

        val eligibleUserRules = userRules
            .asSequence()
            .filter { rule ->
                rule.keyword.isNotBlank() &&
                    (validCategoryIds == null || rule.categoryId in validCategoryIds)
            }
            .map { rule ->
                NormalizedRule(
                    keyword = rule.keyword.lowercase(Locale.ROOT).trim(),
                    categoryId = rule.categoryId,
                    createdAt = rule.createdAt,
                )
            }
            .sortedWith(
                compareByDescending<NormalizedRule> { it.keyword.length }
                    .thenByDescending { it.createdAt },
            )
            .toList()

        if (desc.isNotEmpty()) {
            eligibleUserRules.firstOrNull { matchesKeyword(desc, it.keyword) }?.let { return it.categoryId }
        }
        if (note.isNotEmpty()) {
            eligibleUserRules.firstOrNull { matchesKeyword(note, it.keyword) }?.let { return it.categoryId }
        }

        val eligibleBuiltIn = sortedBuiltInRules.filter { (_, categoryId) ->
            validCategoryIds == null || categoryId in validCategoryIds
        }

        if (desc.isNotEmpty()) {
            eligibleBuiltIn.firstOrNull { matchesKeyword(desc, it.first) }?.let { return it.second }
        }
        if (note.isNotEmpty()) {
            eligibleBuiltIn.firstOrNull { matchesKeyword(note, it.first) }?.let { return it.second }
        }

        return null
    }

    private fun matchesKeyword(haystack: String, keyword: String): Boolean =
        if (keyword.length <= 3) {
            (shortKeywordRegexes[keyword] ?: Regex("""\b${Regex.escape(keyword)}\b"""))
                .containsMatchIn(haystack)
        } else {
            haystack.contains(keyword)
        }
}
