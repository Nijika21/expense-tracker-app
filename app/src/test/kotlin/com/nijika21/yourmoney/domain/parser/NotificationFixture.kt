package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.RawNotification
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * One captured notification plus what it is expected to become.
 *
 * The corpus under `src/test/resources/notifications/` is the parser suite
 * (TDD §11): every parser is written against it, and every bug report becomes
 * another file here permanently. Loading the JSON rather than pasting the
 * strings into the test — which is what `TransactionSignalTest` still does —
 * means a new wording is a new file and never a code change.
 */
@Serializable
data class NotificationFixture(
    val packageName: String,
    val channelId: String? = null,
    val template: String? = null,
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val postTime: Long,
    val capturedAt: String? = null,
    /** The `CaptureSignal` verdict, asserted by `TransactionSignalTest`. */
    val expectedSignal: String? = null,
    /** What the registry should make of it. Added in M3, once there was a shape. */
    val expectedParse: ExpectedParse? = null,
    val notes: List<String> = emptyList(),
) {
    /** The fixture as the parsers see it. */
    fun toRaw(id: String = "fixture-$postTime"): RawNotification = RawNotification(
        id = id,
        packageName = packageName,
        sbnKey = "0|$packageName|0|null|0",
        title = title,
        text = text,
        bigText = bigText,
        postTime = postTime,
        contentHash = "fixture",
        parseState = com.nijika21.yourmoney.domain.model.ParseState.BARU,
        receivedAt = postTime,
    )
}

/**
 * [outcome] is the **registry's** verdict, not the pipeline's. A promo is
 * `NOT_MINE` here even though the pipeline goes on to file it as IGNORED —
 * that second step is `TransactionSignal`'s call and is asserted through
 * [NotificationFixture.expectedSignal] instead.
 */
@Serializable
data class ExpectedParse(
    val outcome: Outcome,
    val jenis: String? = null,
    val nominal: Long? = null,
    val walletId: String? = null,
    val walletTujuanId: String? = null,
    val keterangan: String? = null,
    val transferCandidate: Boolean? = null,
    val parserId: String? = null,
) {
    @Serializable
    enum class Outcome {
        @SerialName("PARSED")
        PARSED,

        @SerialName("IGNORED")
        IGNORED,

        @SerialName("NOT_MINE")
        NOT_MINE,
    }
}

object NotificationCorpus {

    private val json = Json { ignoreUnknownKeys = true }

    /** Every fixture in the corpus, keyed by its path relative to the corpus root. */
    fun all(): List<Pair<String, NotificationFixture>> {
        val root = File(javaClass.classLoader!!.getResource("notifications")!!.toURI())
        return root.walkTopDown()
            .filter { it.isFile && it.extension == "json" }
            .sortedBy { it.path }
            .map { file ->
                val name = file.relativeTo(root).path.replace(File.separatorChar, '/')
                name to json.decodeFromString<NotificationFixture>(file.readText())
            }
            .toList()
    }

    fun named(path: String): NotificationFixture =
        all().first { it.first == path }.second
}
