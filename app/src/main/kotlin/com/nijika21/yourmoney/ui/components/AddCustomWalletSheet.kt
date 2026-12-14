package com.nijika21.yourmoney.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/** Reusable bottom sheet for adding a custom manual wallet (Bank or E-wallet). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCustomWalletSheet(
    onSubmit: (nama: String, jenis: WalletJenis) -> String?,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var nama by remember { mutableStateOf("") }
    var jenis by remember { mutableStateOf(WalletJenis.EWALLET) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun submit() {
        val err = onSubmit(nama.trim(), jenis)
        if (err != null) {
            errorText = err
        } else {
            haptics.confirm()
            onDismiss()
        }
    }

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
            Text("Tambah dompet", style = type.screenTitle, color = colors.textPrimary)

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                Text("NAMA DOMPET", style = type.sectionTitle, color = colors.textSecondary)
                BasicTextField(
                    value = nama,
                    onValueChange = {
                        nama = it.take(24)
                        errorText = null
                    },
                    textStyle = type.rowTitle.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentLime),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (nama.isNotBlank()) submit() },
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
                            if (nama.isEmpty()) {
                                Text(
                                    "Contoh: DANA, Mandiri, SeaBank",
                                    style = type.body,
                                    color = colors.textMuted,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                Text("JENIS", style = type.sectionTitle, color = colors.textSecondary)
                SlidingTrack(
                    options = listOf("E-wallet", "Bank"),
                    selectedIndex = if (jenis == WalletJenis.BANK) 1 else 0,
                    onSelect = { idx ->
                        jenis = if (idx == 1) WalletJenis.BANK else WalletJenis.EWALLET
                        errorText = null
                    },
                    trackColor = colors.minitrack,
                    trackShape = shapes.minitrack,
                    pillShape = shapes.pillInner,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card, shapes.controlCompact)
                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                    .padding(dimens.gapM),
            ) {
                Text(
                    text = "Pencatatan otomatis baru mendukung BCA, GoPay, OVO, dan ShopeePay. Transaksi di dompet ini dicatat manual.",
                    style = type.caption,
                    color = colors.textSecondary,
                )
            }

            errorText?.let { err ->
                Text(err, style = type.caption, color = colors.danger)
            }

            PrimaryButton(
                text = "Tambah",
                shape = shapes.controlCompact,
                enabled = nama.isNotBlank(),
                onClick = ::submit,
            )

            Spacer(Modifier.height(dimens.gapM))
        }
    }
}
