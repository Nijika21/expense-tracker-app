package com.nijika21.yourmoney.ui.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.data.db.entity.CaptureGapEntity
import com.nijika21.yourmoney.data.repository.ParseRun
import com.nijika21.yourmoney.domain.capture.CaptureSignal
import com.nijika21.yourmoney.domain.capture.DiscoveredSource
import com.nijika21.yourmoney.domain.capture.PayloadRedactor
import com.nijika21.yourmoney.domain.capture.SourceRegistry
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM HH:mm:ss")

@Composable
fun DiagnosticsScreen(
    state: DiagnosticsUiState,
    onOpenListenerSettings: () -> Unit,
    onToggleDiscoveryScan: (Boolean) -> Unit,
    onClearDiscovered: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onReprocess: () -> Unit = {},
    onRefreshListener: () -> Unit = {},
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val collapseSource = rememberCollapseSource(listState)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshListener()
    }

    var showOtherApps by remember { mutableStateOf(false) }
    var showIgnored by remember { mutableStateOf(false) }

    fun copyRedactedSample(raw: RawNotification) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val sample = PayloadRedactor.formatRedactedSample(raw)
        cm.setPrimaryClip(ClipData.newPlainText("Sampel notifikasi aman", sample))
        Toast.makeText(context, "Sampel aman disalin.", Toast.LENGTH_SHORT).show()
    }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Diagnostik",
        onBack = onBack,
        modifier = modifier,
    ) { topInset ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = dimens.screenPadding,
                end = dimens.screenPadding,
                top = topInset,
                bottom = dimens.gapXl,
            ),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            item(key = "title") {
                CollapsingLargeTitle("Diagnostik", collapseSource)
            }

            item(key = "listener_status") {
                ListenerStatusCard(
                    enabled = state.listenerEnabled,
                    connected = state.listenerConnected,
                    capturedCount = state.capturedCount,
                    onOpenListenerSettings = onOpenListenerSettings,
                )
            }

            item(key = "discovery_toggle") {
                CardGroup(bordered = false) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.rowMinHeight)
                            .rowPressable(shape = shapes.card) {
                                onToggleDiscoveryScan(!state.discoveryScanEnabled)
                            }
                            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                        ) {
                            Text("Pindai aplikasi lain", style = type.rowTitle, color = colors.textPrimary)
                            Text(
                                "Aktifkan sementara untuk melihat paket aplikasi di luar daftar dompet.",
                                style = type.caption,
                                color = colors.textSecondary,
                            )
                        }
                        Spacer(Modifier.width(dimens.gapM))
                        Switch(
                            checked = state.discoveryScanEnabled,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.accentLimeInk,
                                checkedTrackColor = colors.accentLime,
                                uncheckedThumbColor = colors.textSecondary,
                                uncheckedTrackColor = colors.surface,
                                uncheckedBorderColor = colors.borderStrong,
                            ),
                        )
                    }
                }
            }

            if (state.recentGaps.isNotEmpty()) {
                item(key = "gaps_card") {
                    CaptureGapsCard(state.recentGaps)
                }
            }

            item(key = "last_run") {
                LastRunCard(state.lastRun)
            }

            item(key = "reprocess_action") {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                    TonalButton(
                        text = if (state.reprocessing) "Memproses..." else "Proses ulang",
                        enabled = !state.reprocessing,
                        shape = shapes.controlCompact,
                        onClick = onReprocess,
                    )
                    state.reprocessMessage?.let { message ->
                        Text(
                            text = message,
                            style = type.caption,
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            item(key = "sources_header") {
                Spacer(Modifier.height(dimens.gapS))
                SectionHeader("Sumber dipantau")
            }

            item(key = "sources_card") {
                CardGroup(bordered = false) {
                    SourceRegistry.candidates.forEachIndexed { idx, candidate ->
                        if (idx > 0) RowDivider()
                        val confirmed = candidate.packageName in state.confirmedCandidates
                        CandidateRow(
                            packageName = candidate.packageName,
                            label = candidate.label,
                            confirmed = confirmed,
                        )
                    }
                }
            }

            if (state.discoveryLeaderboard.isNotEmpty()) {
                item(key = "other_apps_toggle") {
                    Spacer(Modifier.height(dimens.gapS))
                    CollapsibleHeader(
                        title = "Aplikasi lain (${state.discoveryLeaderboard.size})",
                        expanded = showOtherApps,
                        onToggle = { showOtherApps = !showOtherApps },
                    )
                }
                if (showOtherApps) {
                    items(state.discoveryLeaderboard, key = { "disc_${it.packageName}" }) { source ->
                        DiscoveredRow(source)
                    }
                    item(key = "clear_discovered") {
                        Box(
                            modifier = Modifier
                                .heightIn(min = dimens.touchTarget)
                                .pressable(shape = shapes.pillInner, onClick = onClearDiscovered)
                                .padding(horizontal = dimens.gapS),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                "Kosongkan daftar",
                                style = type.label.copy(fontWeight = FontWeight.W600),
                                color = colors.accentLime,
                            )
                        }
                    }
                }
            }

            item(key = "transaksi_header") {
                Spacer(Modifier.height(dimens.gapS))
                SectionHeader("Transaksi (${state.transaksi.size})")
            }

            if (state.transaksi.isEmpty()) {
                item(key = "transaksi_empty") {
                    Text(
                        "Belum ada transaksi yang tertangkap.",
                        style = type.body,
                        color = colors.textMuted,
                    )
                }
            } else {
                items(state.transaksi, key = { "tx_${it.raw.id}" }) { row -> RawRow(row.raw, row.signal) }
            }

            if (state.mungkin.isNotEmpty()) {
                item(key = "mungkin_header") {
                    Spacer(Modifier.height(dimens.gapS))
                    SectionHeader("Mungkin transaksi (${state.mungkin.size})")
                }
                items(state.mungkin, key = { "maybe_${it.raw.id}" }) { row ->
                    RawRow(
                        raw = row.raw,
                        signal = row.signal,
                        onCopyRedacted = { copyRedactedSample(row.raw) },
                    )
                }
            }

            if (state.unrecognizedRows.isNotEmpty()) {
                item(key = "unrec_header") {
                    Spacer(Modifier.height(dimens.gapS))
                    SectionHeader("Belum dikenali (${state.unrecognizedRows.size})")
                }
                items(state.unrecognizedRows, key = { "unrec_${it.raw.id}" }) { row ->
                    RawRow(
                        raw = row.raw,
                        signal = row.signal,
                        onCopyRedacted = { copyRedactedSample(row.raw) },
                    )
                }
            }

            if (state.bukan.isNotEmpty()) {
                item(key = "ignored_toggle") {
                    Spacer(Modifier.height(dimens.gapS))
                    CollapsibleHeader(
                        title = "Diabaikan (${state.bukan.size})",
                        expanded = showIgnored,
                        onToggle = { showIgnored = !showIgnored },
                    )
                }
                if (showIgnored) {
                    items(state.bukan, key = { "ign_${it.raw.id}" }) { row ->
                        RawRow(
                            raw = row.raw,
                            signal = row.signal,
                            onCopyRedacted = { copyRedactedSample(row.raw) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = YourMoneyMotion.snappySpringFloat,
        label = "chevronRot",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.touchTarget)
            .rowPressable(shape = shapes.controlCompact, onClick = onToggle)
            .padding(horizontal = dimens.gapXs, vertical = dimens.gapS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title.uppercase(),
            style = YourMoneyTheme.typography.sectionTitle,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        YmIcon(
            icon = YourMoneyIcons.ChevronRight,
            tint = colors.textMuted,
            size = 16.dp,
            modifier = Modifier.graphicsLayer { rotationZ = rotation },
        )
    }
}

@Composable
private fun LastRunCard(run: ParseRun) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    val metrics = listOf(
        "Diproses" to run.parsed,
        "Digabung transfer" to run.merged,
        "Duplikat otomatis" to run.autoDeduped,
        "Perlu ditinjau" to run.flaggedForReview,
        "Belum dikenali" to run.unrecognized,
        "Diabaikan" to run.ignored,
        "Kedaluwarsa" to run.expired,
        "Gagal" to run.failed,
    ).filter { it.second > 0 }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card, YourMoneyTheme.shapes.card)
            .padding(dimens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        Text("Proses terakhir", style = type.rowTitle, color = colors.textPrimary)
        if (metrics.isEmpty() && run.lastError == null) {
            Text("Belum ada aktivitas.", style = type.rowMeta, color = colors.textMuted)
        } else {
            metrics.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label, style = type.rowMeta, color = colors.textSecondary)
                    Text("$value", style = type.rowMeta, color = colors.textPrimary)
                }
            }
        }
        run.lastError?.let {
            Text(it, style = type.caption, color = colors.danger)
        }
    }
}

@Composable
private fun CaptureGapsCard(gaps: List<CaptureGapEntity>) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val zone = ZoneId.systemDefault()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card, YourMoneyTheme.shapes.card)
            .padding(dimens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        Text("Riwayat putus layanan", style = type.rowTitle, color = colors.textPrimary)
        gaps.take(5).forEach { gap ->
            val reasonLabel = when (gap.reason) {
                "ACCESS_REVOKED" -> "Akses dicabut"
                "HEARTBEAT_STALE" -> "Layanan berhenti"
                else -> "Terputus"
            }
            val start = Instant.ofEpochMilli(gap.startedAt).atZone(zone).format(timeFormat)
            val end = gap.endedAt?.let { Instant.ofEpochMilli(it).atZone(zone).format(timeFormat) } ?: "masih putus"
            Text(
                text = "$reasonLabel · $start – $end",
                style = type.caption,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun ListenerStatusCard(
    enabled: Boolean,
    connected: Boolean,
    capturedCount: Long,
    onOpenListenerSettings: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    val (badgeLabel, badgeBg, badgeFg) = when {
        !enabled -> Triple("Nonaktif", colors.danger.copy(alpha = 0.16f), colors.danger)
        connected -> Triple("Terhubung", colors.pillOtomatisBg, colors.pillOtomatisTeks)
        else -> Triple("Terputus", colors.warning.copy(alpha = 0.16f), colors.warning)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card, shapes.card)
            .padding(dimens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Akses notifikasi",
                style = type.rowTitle,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .background(badgeBg, shapes.chip)
                    .padding(horizontal = dimens.gapM, vertical = dimens.gapXs),
            ) {
                Text(
                    badgeLabel,
                    style = type.caption.copy(fontWeight = FontWeight.W700),
                    color = badgeFg,
                )
            }
        }
        Text(
            if (enabled) "$capturedCount notifikasi tersimpan" else "Izin belum aktif",
            style = type.rowMeta,
            color = colors.textSecondary,
        )
        Row(
            modifier = Modifier
                .heightIn(min = dimens.touchTarget)
                .pressable(shape = shapes.pillInner, onClick = onOpenListenerSettings)
                .padding(horizontal = dimens.gapXs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (enabled) "Pengaturan" else "Aktifkan",
                style = type.label.copy(fontWeight = FontWeight.W700),
                color = colors.accentLime,
            )
            Spacer(Modifier.width(dimens.gapXs))
            YmIcon(
                icon = YourMoneyIcons.ChevronRight,
                tint = colors.accentLime,
                size = 16.dp,
            )
        }
    }
}

@Composable
private fun CandidateRow(packageName: String, label: String, confirmed: Boolean) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(if (confirmed) colors.success else colors.textMuted)
        Spacer(Modifier.width(dimens.gapM))
        Column(Modifier.weight(1f)) {
            Text(label, style = type.rowTitle, color = colors.textPrimary)
            Text(
                packageName,
                style = type.rowMeta,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(dimens.gapS))
        Text(
            if (confirmed) "Aktif" else "Belum aktif",
            style = type.caption.copy(fontWeight = FontWeight.W600),
            color = if (confirmed) colors.success else colors.textMuted,
        )
    }
}

@Composable
private fun DiscoveredRow(source: DiscoveredSource) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.gapXs, vertical = dimens.gapXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            source.packageName,
            style = type.rowMeta,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(dimens.gapS))
        Text("${source.count}", style = type.bodyMoney, color = colors.textMuted)
    }
}

@Composable
private fun RawRow(
    raw: RawNotification,
    signal: CaptureSignal,
    onCopyRedacted: (() -> Unit)? = null,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    val headerColor = when (signal) {
        CaptureSignal.TRANSAKSI -> colors.accentLime
        CaptureSignal.MUNGKIN -> colors.warning
        CaptureSignal.BUKAN -> colors.textMuted
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card, YourMoneyTheme.shapes.card)
            .padding(dimens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
    ) {
        Row {
            Text(
                SourceRegistry.labelFor(raw.packageName) ?: raw.packageName,
                style = type.label,
                color = headerColor,
                modifier = Modifier.weight(1f),
            )
            Text(
                Instant.ofEpochMilli(raw.postTime)
                    .atZone(ZoneId.systemDefault())
                    .format(timeFormat),
                style = type.caption,
                color = colors.textMuted,
            )
        }
        raw.title?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = type.rowTitle, color = colors.textPrimary)
        }
        raw.text?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = type.body, color = colors.textSecondary)
        }
        raw.bigText?.takeIf { it.isNotBlank() && it != raw.text }?.let {
            Text(it, style = type.rowMeta, color = colors.textMuted)
        }
        val parseStateLabel = when (raw.parseState.name) {
            "BARU" -> "Baru"
            "PARSED" -> "Diproses"
            "IGNORED" -> "Diabaikan"
            "UNRECOGNIZED" -> "Belum dikenali"
            else -> raw.parseState.name
        }
        Text(parseStateLabel, style = type.caption, color = colors.textMuted)
        if (onCopyRedacted != null) {
            Spacer(Modifier.height(dimens.gapXs))
            TonalButton(
                text = "Salin sampel aman",
                shape = YourMoneyTheme.shapes.controlCompact,
                onClick = onCopyRedacted,
            )
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Spacer(
        Modifier
            .size(8.dp)
            .background(color, CircleShape),
    )
}
