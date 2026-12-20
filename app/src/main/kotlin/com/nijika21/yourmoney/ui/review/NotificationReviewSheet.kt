package com.nijika21.yourmoney.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.parser.FallbackReviewHint
import com.nijika21.yourmoney.domain.parser.NotificationTemplateEngine
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SlidingTrack
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.WalletPickerSheet
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

data class ReviewNotificationUi(
    val id: String,
    val raw: RawNotification,
    val walletId: String,
    val walletName: String,
    val timeLabel: String,
    val snippet: String,
    val draft: FallbackReviewHint,
)

/** Sheet for confirming or ignoring an unrecognized notification and optionally teaching a safe template rule. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationReviewSheet(
    item: ReviewNotificationUi,
    activeWallets: List<WalletChoice> = emptyList(),
    onConfirm: (
        raw: RawNotification,
        walletId: String,
        jenis: Jenis,
        walletTujuanId: String?,
        nominal: Long,
        biayaAdmin: Long,
        keterangan: String,
        rememberPattern: Boolean,
    ) -> Unit,
    onIgnore: (raw: RawNotification, rememberIgnore: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val targetOptions = remember(activeWallets, item.walletId) {
        activeWallets.filter { it.id != item.walletId }
    }
    val canTransfer = targetOptions.isNotEmpty()
    val showBiayaAdmin = item.walletId != WalletIds.TUNAI

    var jenisName by rememberSaveable(item.id) { mutableStateOf(item.draft.suggestedJenis.name) }
    var nominalDigits by rememberSaveable(item.id) {
        mutableStateOf(item.draft.suggestedNominal?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var biayaDigits by rememberSaveable(item.id) { mutableStateOf("") }
    var keterangan by rememberSaveable(item.id) { mutableStateOf(item.draft.suggestedKeterangan) }
    var walletTujuanId by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var rememberPattern by rememberSaveable(item.id) { mutableStateOf(item.draft.suggestedTemplate != null) }
    var pickingTargetWallet by rememberSaveable(item.id) { mutableStateOf(false) }

    val parsedJenis = runCatching { Jenis.valueOf(jenisName) }.getOrDefault(Jenis.KELUAR)
    val jenis = when {
        parsedJenis == Jenis.PINDAH_DOMPET && !canTransfer -> Jenis.KELUAR
        parsedJenis == Jenis.MASUK || parsedJenis == Jenis.PINDAH_DOMPET -> parsedJenis
        else -> Jenis.KELUAR
    }
    val effectiveTargetId = walletTujuanId
        ?.takeIf { id -> targetOptions.any { it.id == id } }
        ?: targetOptions.firstOrNull()?.id
    val selectedTargetName = targetOptions.firstOrNull { it.id == effectiveTargetId }?.nama ?: "Pilih dompet"

    val rawBody = remember(item.id) {
        item.raw.bigText?.takeIf { it.isNotBlank() } ?: item.raw.text.orEmpty()
    }
    val nominal = nominalDigits.toLongOrNull() ?: 0L
    val biayaAdmin = if (showBiayaAdmin) (biayaDigits.toLongOrNull() ?: 0L) else 0L
    val liveTemplate = remember(item.id, keterangan, jenis) {
        if (jenis == Jenis.PINDAH_DOMPET) null
        else NotificationTemplateEngine.synthesizeFromSample(rawBody, keterangan)
    }
    val canConfirm = nominal > 0L &&
        keterangan.isNotBlank() &&
        (jenis != Jenis.PINDAH_DOMPET || (!effectiveTargetId.isNullOrBlank() && effectiveTargetId != item.walletId))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                Text("Perlu dicek", style = type.screenTitle, color = colors.textPrimary)
                Text(
                    text = "${item.walletName} · ${item.timeLabel}",
                    style = type.caption,
                    color = colors.textSecondary,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card, shapes.controlCompact)
                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                    .padding(dimens.cardPadding),
                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
            ) {
                item.raw.title?.takeIf { it.isNotBlank() }?.let { title ->
                    Text(
                        text = title,
                        style = type.rowTitle,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = rawBody.ifBlank { item.snippet },
                    style = type.caption,
                    color = colors.textSecondary,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            SlidingTrack(
                options = if (canTransfer) listOf("Keluar", "Masuk", "Pindah") else listOf("Keluar", "Masuk"),
                selectedIndex = when (jenis) {
                    Jenis.MASUK -> 1
                    Jenis.PINDAH_DOMPET -> 2
                    else -> 0
                },
                onSelect = { idx ->
                    val next = when {
                        idx == 1 -> Jenis.MASUK
                        idx == 2 && canTransfer -> Jenis.PINDAH_DOMPET
                        else -> Jenis.KELUAR
                    }
                    jenisName = next.name
                },
                trackColor = colors.minitrack,
                trackShape = shapes.minitrack,
                pillShape = shapes.pillInner,
            )

            if (jenis == Jenis.PINDAH_DOMPET) {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                    Text("KE DOMPET", style = type.sectionTitle, color = colors.textSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.touchTarget)
                            .pressable(
                                shape = shapes.controlCompact,
                                fill = colors.card,
                                border = colors.border,
                                scaleDown = 1f,
                                washAlpha = 0.06f,
                                onClick = { pickingTargetWallet = true },
                            )
                            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = selectedTargetName,
                            style = type.rowTitle,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                Text("NOMINAL", style = type.sectionTitle, color = colors.textSecondary)
                BasicTextField(
                    value = nominalDigits,
                    onValueChange = { raw ->
                        nominalDigits = raw.filter(Char::isDigit).trimStart('0').take(12)
                    },
                    textStyle = type.bodyMoney.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentLime),
                    singleLine = true,
                    visualTransformation = RupiahGroupingTransformation,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                    decorationBox = { inner ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.touchTarget)
                                .background(colors.card, shapes.controlCompact)
                                .border(dimens.hairline, colors.border, shapes.controlCompact)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Rp ", style = type.bodyMoney, color = colors.textMuted)
                            Box(Modifier.weight(1f)) {
                                if (nominalDigits.isEmpty()) {
                                    Text("0", style = type.bodyMoney, color = colors.textMuted)
                                }
                                inner()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (showBiayaAdmin) {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                    Text("BIAYA ADMIN", style = type.sectionTitle, color = colors.textSecondary)
                    BasicTextField(
                        value = biayaDigits,
                        onValueChange = { raw ->
                            biayaDigits = raw.filter(Char::isDigit).trimStart('0').take(12)
                        },
                        textStyle = type.bodyMoney.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accentLime),
                        singleLine = true,
                        visualTransformation = RupiahGroupingTransformation,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next,
                        ),
                        decorationBox = { inner ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = dimens.touchTarget)
                                    .background(colors.card, shapes.controlCompact)
                                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Rp ", style = type.bodyMoney, color = colors.textMuted)
                                Box(Modifier.weight(1f)) {
                                    if (biayaDigits.isEmpty()) {
                                        Text("0 (opsional)", style = type.bodyMoney, color = colors.textMuted)
                                    }
                                    inner()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                Text("KETERANGAN", style = type.sectionTitle, color = colors.textSecondary)
                BasicTextField(
                    value = keterangan,
                    onValueChange = { keterangan = it.take(64) },
                    textStyle = type.rowTitle.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentLime),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                        },
                    ),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.touchTarget)
                                .background(colors.card, shapes.controlCompact)
                                .border(dimens.hairline, colors.border, shapes.controlCompact)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (keterangan.isEmpty()) {
                                Text("Nama merchant atau catatan", style = type.body, color = colors.textMuted)
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (jenis != Jenis.PINDAH_DOMPET) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(
                            shape = shapes.controlCompact,
                            fill = colors.card,
                            border = colors.border,
                            scaleDown = 1f,
                            washAlpha = 0.06f,
                            onClick = { rememberPattern = !rememberPattern },
                        )
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.rowMinHeight),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                        ) {
                            Text(
                                text = "Ingat pola notifikasi ini",
                                style = type.rowTitle,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Notifikasi serupa dicatat atau diabaikan otomatis",
                                style = type.caption,
                                color = colors.textSecondary,
                            )
                        }
                        Switch(
                            checked = rememberPattern,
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
                    if (rememberPattern && liveTemplate != null) {
                        Text(
                            text = liveTemplate,
                            style = type.caption,
                            color = colors.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                TonalButton(
                    text = "Abaikan",
                    shape = shapes.controlCompact,
                    onClick = {
                        haptics.reject()
                        onIgnore(item.raw, if (jenis == Jenis.PINDAH_DOMPET) false else rememberPattern)
                    },
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = "Catat",
                    shape = shapes.controlCompact,
                    enabled = canConfirm,
                    onClick = {
                        haptics.confirm()
                        onConfirm(
                            item.raw,
                            item.walletId,
                            jenis,
                            if (jenis == Jenis.PINDAH_DOMPET) effectiveTargetId else null,
                            nominal,
                            biayaAdmin,
                            keterangan.trim(),
                            if (jenis == Jenis.PINDAH_DOMPET) false else rememberPattern,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(dimens.gapM))
        }
    }

    if (pickingTargetWallet && targetOptions.isNotEmpty()) {
        WalletPickerSheet(
            wallets = targetOptions,
            selectedId = effectiveTargetId,
            onPick = { pickedId ->
                walletTujuanId = pickedId
                pickingTargetWallet = false
            },
            onDismiss = { pickingTargetWallet = false },
        )
    }
}
