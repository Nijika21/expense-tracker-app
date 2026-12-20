package com.nijika21.yourmoney.ui.recurring

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nijika21.yourmoney.domain.model.Category
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.EmptyState
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@Composable
fun RecurringScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecurringViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val listState = rememberLazyListState()
    val collapseSource = rememberCollapseSource(listState)

    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var editingBillId by rememberSaveable { mutableStateOf<String?>(null) }

    val allBills = remember(state.dueOrOverdue, state.upcoming, state.paid, state.inactive) {
        state.dueOrOverdue + state.upcoming + state.paid + state.inactive
    }
    val editingBill = remember(allBills, editingBillId) {
        editingBillId?.let { targetId -> allBills.firstOrNull { it.id == targetId } }
    }
    val allEmpty = allBills.isEmpty()

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Tagihan rutin",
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
        ) {
            item(key = "title") {
                Spacer(Modifier.height(dimens.gapS))
                CollapsingLargeTitle("Tagihan rutin", collapseSource)
                Spacer(Modifier.height(dimens.gapL))
            }

            item(key = "hero") {
                CardGroup(bordered = false) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(dimens.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Komitmen bulanan",
                                style = type.label,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = state.monthLabel,
                                style = type.caption,
                                color = colors.textMuted,
                            )
                        }
                        Text(
                            text = state.totalMonthly,
                            style = type.titleMoney,
                            color = colors.textPrimary,
                        )
                    }
                    RowDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(dimens.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Sisa belum dibayar",
                                style = type.label,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(dimens.gapM))
                            Text(
                                text = state.unpaidMonthly,
                                style = type.bodyMoney,
                                color = if (state.unpaidCount > 0) colors.warning else colors.masuk,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = "Otomatis mengurangi saldo aman harian di Budget.",
                            style = type.caption,
                            color = colors.textMuted,
                        )
                    }
                }
                Spacer(Modifier.height(dimens.gapM))
                PrimaryButton(
                    text = "Tambah tagihan rutin",
                    shape = shapes.controlCompact,
                    onClick = {
                        editingBillId = null
                        sheetOpen = true
                    },
                )
            }

            if (!state.loading && allEmpty) {
                item(key = "empty") {
                    EmptyState(
                        "Belum ada tagihan rutin. Tambahkan Wi-Fi, kuota, atau langganan bulanan agar saldo aman harian lebih akurat.",
                    )
                }
            }

            if (state.dueOrOverdue.isNotEmpty()) {
                item(key = "due_section") {
                    Spacer(Modifier.height(dimens.gapL))
                    SectionHeader("Perlu dibayar")
                    Spacer(Modifier.height(dimens.gapS))
                    RecurringBillSectionCard(
                        bills = state.dueOrOverdue,
                        showMarkPaid = true,
                        onRowClick = { bill ->
                            editingBillId = bill.id
                            sheetOpen = true
                        },
                        onMarkPaid = { bill ->
                            haptics.confirm()
                            viewModel.markPaid(bill.id)
                        },
                    )
                }
            }

            if (state.upcoming.isNotEmpty()) {
                item(key = "upcoming_section") {
                    Spacer(Modifier.height(dimens.gapL))
                    SectionHeader("Mendatang bulan ini")
                    Spacer(Modifier.height(dimens.gapS))
                    RecurringBillSectionCard(
                        bills = state.upcoming,
                        showMarkPaid = true,
                        onRowClick = { bill ->
                            editingBillId = bill.id
                            sheetOpen = true
                        },
                        onMarkPaid = { bill ->
                            haptics.confirm()
                            viewModel.markPaid(bill.id)
                        },
                    )
                }
            }

            if (state.paid.isNotEmpty()) {
                item(key = "paid_section") {
                    Spacer(Modifier.height(dimens.gapL))
                    SectionHeader("Sudah dibayar")
                    Spacer(Modifier.height(dimens.gapS))
                    RecurringBillSectionCard(
                        bills = state.paid,
                        showMarkPaid = false,
                        onRowClick = { bill ->
                            editingBillId = bill.id
                            sheetOpen = true
                        },
                        onMarkPaid = {},
                    )
                }
            }

            if (state.inactive.isNotEmpty()) {
                item(key = "inactive_section") {
                    Spacer(Modifier.height(dimens.gapL))
                    SectionHeader("Nonaktif")
                    Spacer(Modifier.height(dimens.gapS))
                    RecurringBillSectionCard(
                        bills = state.inactive,
                        showMarkPaid = false,
                        onRowClick = { bill ->
                            editingBillId = bill.id
                            sheetOpen = true
                        },
                        onMarkPaid = {},
                    )
                }
            }
        }
    }

    if (sheetOpen && (editingBillId == null || editingBill != null)) {
        RecurringBillSheet(
            editingBill = editingBill,
            wallets = state.wallets,
            categories = state.categories,
            onSave = { id, nama, nominal, walletId, categoryId, dueDay, aktif, reminderEnabled ->
                haptics.confirm()
                viewModel.saveBill(
                    id = id,
                    nama = nama,
                    nominal = nominal,
                    walletId = walletId,
                    categoryId = categoryId,
                    dueDayOfMonth = dueDay,
                    aktif = aktif,
                    reminderEnabled = reminderEnabled,
                )
                sheetOpen = false
                editingBillId = null
            },
            onUnmarkPaid = { id ->
                haptics.reject()
                viewModel.unmarkPaid(id)
                sheetOpen = false
                editingBillId = null
            },
            onDelete = { id ->
                haptics.reject()
                viewModel.deleteBill(id)
                sheetOpen = false
                editingBillId = null
            },
            onDismiss = {
                sheetOpen = false
                editingBillId = null
            },
        )
    }
}

@Composable
private fun RecurringBillSectionCard(
    bills: List<RecurringBillUi>,
    showMarkPaid: Boolean,
    onRowClick: (RecurringBillUi) -> Unit,
    onMarkPaid: (RecurringBillUi) -> Unit,
) {
    val lastIndex = bills.lastIndex
    CardGroup(bordered = false) {
        bills.forEachIndexed { idx, bill ->
            if (idx > 0) RowDivider()
            RecurringBillRow(
                bill = bill,
                showMarkPaid = showMarkPaid,
                index = idx,
                lastIndex = lastIndex,
                onClick = { onRowClick(bill) },
                onMarkPaid = { onMarkPaid(bill) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurringBillRow(
    bill: RecurringBillUi,
    showMarkPaid: Boolean,
    index: Int,
    lastIndex: Int,
    onClick: () -> Unit,
    onMarkPaid: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    val infoShape: Shape = if (showMarkPaid) {
        if (index == 0) shapes.cardTop else RectangleShape
    } else {
        cardRowShape(index, lastIndex)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = dimens.rowMinHeight)
                .rowPressable(shape = infoShape, onClick = onClick)
                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
            verticalArrangement = Arrangement.spacedBy(dimens.gapS),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = bill.nama,
                    style = type.rowTitle,
                    color = if (bill.aktif) colors.textPrimary else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(dimens.gapM))
                Text(
                    text = bill.nominalLabel,
                    style = type.bodyMoney,
                    color = if (bill.aktif) colors.textPrimary else colors.textMuted,
                    maxLines = 1,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${bill.dueLabel} · ${bill.walletName}",
                    style = type.rowMeta,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                bill.categoryName?.let { categoryName ->
                    Text(
                        text = categoryName,
                        style = type.pillLabel,
                        color = colors.textSecondary,
                        maxLines = 1,
                        modifier = Modifier
                            .background(colors.surface, shapes.chip)
                            .padding(horizontal = dimens.gapS, vertical = dimens.gapXs),
                    )
                }
                RecurringStatusPill(
                    text = bill.statusLabel,
                    kind = bill.statusKind,
                )
            }
        }
        if (showMarkPaid) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = dimens.cardPadding,
                        end = dimens.cardPadding,
                        bottom = dimens.gapM,
                    ),
            ) {
                TonalButton(
                    text = "Sudah dibayar",
                    shape = shapes.controlCompact,
                    onClick = onMarkPaid,
                )
            }
        }
    }
}

@Composable
private fun RecurringStatusPill(
    text: String,
    kind: RecurringStatusKind,
) {
    val colors = YourMoneyTheme.colors
    val (bg, ink) = when (kind) {
        RecurringStatusKind.OVERDUE -> colors.keluar.copy(alpha = 0.16f) to colors.keluar
        RecurringStatusKind.DUE_TODAY,
        RecurringStatusKind.DUE_TOMORROW,
        -> colors.pillManualBg to colors.warning

        RecurringStatusKind.UPCOMING -> colors.surface to colors.textSecondary
        RecurringStatusKind.PAID -> colors.pillOtomatisBg to colors.masuk
        RecurringStatusKind.INACTIVE -> colors.surface to colors.textMuted
    }
    Text(
        text = text,
        style = YourMoneyTheme.typography.pillLabel,
        color = ink,
        maxLines = 1,
        modifier = Modifier
            .background(bg, YourMoneyTheme.shapes.chip)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RecurringBillSheet(
    editingBill: RecurringBillUi?,
    wallets: List<WalletChoice>,
    categories: List<Category>,
    onSave: (
        id: String?,
        nama: String,
        nominal: Long,
        walletId: String,
        categoryId: String?,
        dueDayOfMonth: Int,
        aktif: Boolean,
        reminderEnabled: Boolean,
    ) -> Unit,
    onUnmarkPaid: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val walletOptions = remember(wallets, editingBill) {
        if (editingBill != null && wallets.none { it.id == editingBill.walletId }) {
            listOf(WalletChoice(editingBill.walletId, editingBill.walletName)) + wallets
        } else {
            wallets
        }
    }

    var nama by rememberSaveable(editingBill?.id) { mutableStateOf(editingBill?.nama.orEmpty()) }
    var nominalDigits by rememberSaveable(editingBill?.id) {
        mutableStateOf(editingBill?.nominal?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var dueDayText by rememberSaveable(editingBill?.id) {
        mutableStateOf(editingBill?.dueDayOfMonth?.toString().orEmpty())
    }
    var selectedWalletId by rememberSaveable(editingBill?.id) {
        mutableStateOf(editingBill?.walletId ?: walletOptions.firstOrNull()?.id.orEmpty())
    }
    var selectedCategoryId by rememberSaveable(editingBill?.id) {
        mutableStateOf(editingBill?.categoryId)
    }
    var reminderEnabled by rememberSaveable(editingBill?.id) {
        mutableStateOf(editingBill?.reminderEnabled ?: true)
    }
    var aktif by rememberSaveable(editingBill?.id) {
        mutableStateOf(editingBill?.aktif ?: true)
    }
    var confirmDelete by rememberSaveable(editingBill?.id) { mutableStateOf(false) }

    LaunchedEffect(walletOptions) {
        if (selectedWalletId.isEmpty() && walletOptions.isNotEmpty()) {
            selectedWalletId = walletOptions.first().id
        }
    }

    val nominalFocus = remember { FocusRequester() }
    val dueDayFocus = remember { FocusRequester() }

    val parsedNominal = nominalDigits.toLongOrNull() ?: 0L
    val parsedDueDay = dueDayText.toIntOrNull()
    val canSave = nama.isNotBlank() &&
        parsedNominal > 0L &&
        selectedWalletId.isNotBlank() &&
        parsedDueDay != null &&
        parsedDueDay in 1..31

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
            Text(
                text = if (editingBill == null) "Tambah tagihan rutin" else "Ubah tagihan rutin",
                style = type.screenTitle,
                color = colors.textPrimary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Nama tagihan")
                SheetTextInput(
                    value = nama,
                    placeholder = "Contoh: Wi-Fi, kuota, iCloud",
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onNext = { nominalFocus.requestFocus() }),
                    onValueChange = { nama = it.take(40) },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Nominal")
                BasicTextField(
                    value = nominalDigits,
                    onValueChange = { raw ->
                        val filtered = raw.filter(Char::isDigit).take(12)
                        nominalDigits = if (filtered.length > 1) filtered.trimStart('0').ifEmpty { "0" } else filtered
                    },
                    textStyle = type.bodyMoney.copy(
                        color = if (nominalDigits.isEmpty()) colors.textMuted else colors.textPrimary,
                    ),
                    cursorBrush = SolidColor(colors.accentLime),
                    singleLine = true,
                    visualTransformation = RupiahGroupingTransformation,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onNext = { dueDayFocus.requestFocus() }),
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
                            Text("Rp", style = type.bodyMoney, color = colors.textMuted)
                            Spacer(Modifier.width(dimens.gapS))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (nominalDigits.isEmpty()) {
                                    Text("0", style = type.bodyMoney, color = colors.textMuted)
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
                SectionHeader("Tanggal jatuh tempo")
                SheetTextInput(
                    value = dueDayText,
                    placeholder = "1–31",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    onValueChange = { raw ->
                        val digits = raw.filter(Char::isDigit).take(2)
                        val parsed = digits.toIntOrNull()
                        dueDayText = when {
                            digits.isEmpty() -> ""
                            parsed != null && parsed > 31 -> "31"
                            digits == "00" -> "1"
                            else -> digits.trimStart('0')
                        }
                    },
                    modifier = Modifier.focusRequester(dueDayFocus),
                )
                Text(
                    text = "1–31 (akhir bulan disesuaikan otomatis)",
                    style = type.caption,
                    color = colors.textMuted,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Dompet")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                    verticalArrangement = Arrangement.spacedBy(dimens.gapS),
                ) {
                    walletOptions.forEach { wallet ->
                        SelectableChip(
                            label = wallet.nama,
                            selected = wallet.id == selectedWalletId,
                            onClick = { selectedWalletId = wallet.id },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Kategori (opsional)")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                    verticalArrangement = Arrangement.spacedBy(dimens.gapS),
                ) {
                    SelectableChip(
                        label = "Tanpa kategori",
                        selected = selectedCategoryId == null,
                        onClick = { selectedCategoryId = null },
                    )
                    categories.forEach { category ->
                        SelectableChip(
                            label = category.nama,
                            selected = category.id == selectedCategoryId,
                            onClick = { selectedCategoryId = category.id },
                        )
                    }
                }
            }

            CardGroup(bordered = false) {
                SwitchRow(
                    title = "Pengingat H-1 & hari jatuh tempo",
                    checked = reminderEnabled,
                    shape = if (editingBill != null) shapes.cardTop else shapes.card,
                    onToggle = { reminderEnabled = !reminderEnabled },
                )
                if (editingBill != null) {
                    RowDivider()
                    SwitchRow(
                        title = "Tagihan aktif",
                        subtitle = "Dihitung otomatis ke saldo aman harian di Budget.",
                        checked = aktif,
                        shape = shapes.cardBottom,
                        onToggle = { aktif = !aktif },
                    )
                }
            }

            if (editingBill != null && editingBill.paidThisMonth) {
                TonalButton(
                    text = "Batalkan lunas bulan ini",
                    shape = shapes.controlCompact,
                    onClick = { onUnmarkPaid(editingBill.id) },
                )
            }

            PrimaryButton(
                text = "Simpan",
                shape = shapes.controlCompact,
                enabled = canSave,
                onClick = {
                    val day = parsedDueDay?.coerceIn(1, 31) ?: return@PrimaryButton
                    keyboard?.hide()
                    onSave(
                        editingBill?.id,
                        nama.trim(),
                        parsedNominal,
                        selectedWalletId,
                        selectedCategoryId,
                        day,
                        aktif,
                        reminderEnabled,
                    )
                },
            )

            if (editingBill != null) {
                DangerButton(
                    text = "Hapus tagihan",
                    shape = shapes.controlCompact,
                    onClick = { confirmDelete = true },
                )
            }

            Spacer(Modifier.height(dimens.gapM))
        }
    }

    if (confirmDelete && editingBill != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.surface,
            shape = shapes.dialog,
            title = {
                Text("Hapus tagihan?", style = type.screenTitle, color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    Text(
                        text = "Tagihan rutin \"${editingBill.nama}\" akan dihapus. Riwayat transaksi yang sudah tercatat tetap tersimpan.",
                        style = type.body,
                        color = colors.textSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                        TonalButton(
                            text = "Batal",
                            shape = shapes.controlCompact,
                            onClick = { confirmDelete = false },
                            modifier = Modifier.weight(1f),
                        )
                        DangerButton(
                            text = "Hapus",
                            shape = shapes.controlCompact,
                            onClick = {
                                confirmDelete = false
                                onDelete(editingBill.id)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            },
            confirmButton = {},
        )
    }
}

@Composable
private fun SheetTextInput(
    value: String,
    placeholder: String,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = type.rowTitle.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accentLime),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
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
                if (value.isEmpty()) {
                    Text(placeholder, style = type.body, color = colors.textMuted)
                }
                inner()
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    Box(
        modifier = Modifier
            .heightIn(min = dimens.touchTarget)
            .pressable(
                shape = shapes.controlCompact,
                fill = if (selected) colors.accentTonalFace else colors.card,
                border = if (selected) colors.accentLime else colors.border,
                onClick = onClick,
            )
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapS),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = type.label.copy(fontWeight = if (selected) FontWeight.W600 else FontWeight.W500),
            color = if (selected) colors.accentLime else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    shape: Shape,
    onToggle: () -> Unit,
    subtitle: String? = null,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(shape = shape, onClick = onToggle)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
        ) {
            Text(
                text = title,
                style = type.rowTitle,
                color = colors.textPrimary,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = type.caption,
                    color = colors.textMuted,
                )
            }
        }
        Spacer(Modifier.width(dimens.gapM))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.accentLimeInk,
                checkedTrackColor = colors.accentLime,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surface,
                uncheckedBorderColor = colors.borderStrong,
            ),
        )
    }
}
