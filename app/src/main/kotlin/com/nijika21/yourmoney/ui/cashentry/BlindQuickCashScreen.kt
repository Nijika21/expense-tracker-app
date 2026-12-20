package com.nijika21.yourmoney.ui.cashentry

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/** Write-only quick cash expense entry shown while the app remains PIN-locked. */
@Composable
fun BlindQuickCashScreen(
    onSavedAndExit: () -> Unit,
    onCancelExit: () -> Unit,
    onUnlockWithPin: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BlindQuickCashViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val keyboard = LocalSoftwareKeyboardController.current

    val nominalFocus = remember { FocusRequester() }
    val keteranganFocus = remember { FocusRequester() }
    val catatanFocus = remember { FocusRequester() }
    var autoFocused by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.saved.collect {
            Toast.makeText(context, "Pengeluaran tunai tersimpan.", Toast.LENGTH_SHORT).show()
            onSavedAndExit()
        }
    }

    LaunchedEffect(Unit) {
        if (!autoFocused) {
            autoFocused = true
            nominalFocus.requestFocus()
        }
    }

    DisposableEffect(Unit) {
        onDispose { keyboard?.hide() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = dimens.screenPadding, end = dimens.gapM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Catat tunai cepat",
                style = type.screenTitle,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(dimens.touchTarget)
                    .semantics { contentDescription = "Tutup" }
                    .pressable(shape = shapes.controlCompact) {
                        keyboard?.hide()
                        onCancelExit()
                    },
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(YourMoneyIcons.Close, tint = colors.textSecondary)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            Spacer(Modifier.height(dimens.gapXs))

            CardGroup(bordered = false) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YmIcon(YourMoneyIcons.Lock, tint = colors.textMuted, size = 16.dp)
                    Text(
                        text = "Mode terkunci · Saldo dan riwayat tetap aman",
                        style = type.caption,
                        color = colors.textSecondary,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Tunai · Keluar",
                    style = type.pillLabel,
                    color = colors.pillManualTeks,
                    modifier = Modifier
                        .background(colors.pillManualBg, shapes.chip)
                        .padding(horizontal = dimens.gapM, vertical = dimens.gapXs),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Nominal")
                BasicTextField(
                    value = state.nominalText,
                    onValueChange = viewModel::setNominal,
                    singleLine = true,
                    textStyle = type.titleMoney.copy(
                        color = if (state.nominalText.isEmpty()) colors.textMuted else colors.textPrimary,
                    ),
                    cursorBrush = SolidColor(colors.accentLime),
                    visualTransformation = RupiahGroupingTransformation,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { keteranganFocus.requestFocus() },
                    ),
                    decorationBox = { inner ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .background(colors.card, shapes.controlCompact)
                                .border(dimens.hairline, colors.border, shapes.controlCompact)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Rp", style = type.bodyMoney, color = colors.textMuted)
                            Spacer(Modifier.width(dimens.gapS))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (state.nominalText.isEmpty()) {
                                    Text("0", style = type.titleMoney, color = colors.textMuted)
                                }
                                inner()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nominalFocus),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Keterangan")
                BasicTextField(
                    value = state.keterangan,
                    onValueChange = viewModel::setKeterangan,
                    singleLine = true,
                    textStyle = type.rowTitle.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentLime),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { catatanFocus.requestFocus() },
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
                            if (state.keterangan.isEmpty()) {
                                Text("Contoh: Kopi, parkir, makan", style = type.body, color = colors.textMuted)
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(keteranganFocus),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Catatan (opsional)")
                BasicTextField(
                    value = state.catatan,
                    onValueChange = viewModel::setCatatan,
                    textStyle = type.body.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentLime),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboard?.hide()
                            if (state.bisaSimpan) {
                                haptics.confirm()
                                viewModel.simpan()
                            }
                        },
                    ),
                    maxLines = 4,
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 80.dp)
                                .background(colors.card, shapes.controlCompact)
                                .border(dimens.hairline, colors.border, shapes.controlCompact)
                                .padding(dimens.cardPadding),
                            contentAlignment = Alignment.TopStart,
                        ) {
                            if (state.catatan.isEmpty()) {
                                Text("Tambahkan catatan", style = type.body, color = colors.textMuted)
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(catatanFocus),
                )
            }

            state.errorText?.let { err ->
                Text(
                    text = err,
                    style = type.caption,
                    color = colors.danger,
                )
            }

            Spacer(Modifier.height(dimens.gapS))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimens.screenPadding,
                    vertical = dimens.gapM,
                ),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            PrimaryButton(
                text = if (state.menyimpan) "Menyimpan…" else "Simpan pengeluaran tunai",
                shape = shapes.controlCompact,
                enabled = state.bisaSimpan,
                onClick = {
                    haptics.confirm()
                    keyboard?.hide()
                    viewModel.simpan()
                },
            )
            TonalButton(
                text = "Buka aplikasi dengan PIN",
                shape = shapes.controlCompact,
                onClick = {
                    keyboard?.hide()
                    onUnlockWithPin()
                },
            )
        }
    }
}
