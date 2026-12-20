package com.nijika21.yourmoney.ui.budget

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nijika21.yourmoney.domain.ledger.BudgetHealth
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyColors
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlin.math.abs

private data class BudgetEditTarget(
    val title: String,
    val categoryId: String?,
    val currentLimit: Long?,
)

@Composable
fun BudgetScreen(
    onBack: () -> Unit,
    onOpenRecurring: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: BudgetViewModel = hiltViewModel(),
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
    var editTarget by remember { mutableStateOf<BudgetEditTarget?>(null) }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Budget bulanan",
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
                CollapsingLargeTitle("Budget bulanan", collapseSource)
                Spacer(Modifier.height(dimens.gapL))
            }

            item(key = "hero") {
                val summary = state.summary
                val globalLimit = summary.globalLimit
                CardGroup(bordered = false) {
                    if (globalLimit != null) {
                        val healthColor = budgetHealthColor(summary.health, colors)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(dimens.cardPadding),
                            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Budget bulan ini",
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
                                text = Rupiah.format(globalLimit),
                                style = type.titleMoney,
                                color = colors.textPrimary,
                            )
                            BudgetProgressBar(
                                percent = summary.usedPercent,
                                barColor = healthColor,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                                ) {
                                    Text("Terpakai", style = type.caption, color = colors.textSecondary)
                                    Text(
                                        text = Rupiah.format(summary.spentMonth),
                                        style = type.bodyMoney,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                                ) {
                                    val isOver = summary.remainingBudget < 0L
                                    Text(
                                        text = if (isOver) "Melebihi" else "Sisa",
                                        style = type.caption,
                                        color = colors.textSecondary,
                                    )
                                    Text(
                                        text = Rupiah.format(abs(summary.remainingBudget)),
                                        style = type.bodyMoney,
                                        color = if (isOver) colors.keluar else colors.masuk,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        RowDivider()
                        if (summary.recurringCommitments > 0L) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Komitmen rutin tersisa",
                                    style = type.label,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(dimens.gapM))
                                Text(
                                    text = Rupiah.format(summary.recurringCommitments),
                                    style = type.bodyMoney,
                                    color = colors.warning,
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                )
                            }
                            RowDivider()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                            ) {
                                Text("Aman hari ini", style = type.label, color = colors.textSecondary)
                                Text(
                                    text = "sisa ${summary.remainingDays} hari",
                                    style = type.caption,
                                    color = colors.textMuted,
                                )
                            }
                            Spacer(Modifier.width(dimens.gapM))
                            val safe = summary.safeToSpendPerDay ?: 0L
                            Text(
                                text = if (safe < 0L) "Melebihi budget" else Rupiah.format(safe),
                                style = type.bodyMoney,
                                color = if (safe < 0L) colors.keluar else healthColor,
                                textAlign = TextAlign.End,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = dimens.cardPadding,
                                    end = dimens.cardPadding,
                                    bottom = dimens.cardPadding,
                                ),
                        ) {
                            TonalButton(
                                text = "Ubah budget",
                                shape = shapes.controlCompact,
                                onClick = {
                                    editTarget = BudgetEditTarget(
                                        title = "Budget bulanan",
                                        categoryId = null,
                                        currentLimit = globalLimit,
                                    )
                                },
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(dimens.cardPadding),
                            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                                Text(
                                    text = "Belum ada budget bulanan",
                                    style = type.rowTitle,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = "Atur batas pengeluaran untuk memantau sisa aman per hari.",
                                    style = type.body,
                                    color = colors.textSecondary,
                                )
                            }
                            if (summary.spentMonth > 0L) {
                                Text(
                                    text = "Terpakai ${state.monthLabel}: ${Rupiah.format(summary.spentMonth)}",
                                    style = type.caption,
                                    color = colors.textMuted,
                                )
                            }
                            PrimaryButton(
                                text = "Atur budget bulanan",
                                shape = shapes.controlCompact,
                                onClick = {
                                    editTarget = BudgetEditTarget(
                                        title = "Budget bulanan",
                                        categoryId = null,
                                        currentLimit = null,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            item(key = "recurring_link") {
                Spacer(Modifier.height(dimens.gapM))
                CardGroup(bordered = false) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.rowMinHeight)
                            .rowPressable(shape = shapes.card, onClick = onOpenRecurring)
                            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YmIcon(YourMoneyIcons.Repeat, tint = colors.textSecondary, size = 20.dp)
                        Spacer(Modifier.width(dimens.gapM))
                        Text(
                            text = "Tagihan rutin",
                            style = type.rowTitle,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(dimens.gapS))
                        Text(
                            text = if (state.unpaidRecurringCount > 0) {
                                "${state.unpaidRecurringCount} belum dibayar"
                            } else {
                                "Lihat daftar"
                            },
                            style = type.label.copy(fontWeight = FontWeight.W600),
                            color = if (state.unpaidRecurringCount > 0) colors.warning else colors.textSecondary,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(dimens.gapS))
                        YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
                    }
                }
            }

            item(key = "categories_header") {
                Spacer(Modifier.height(dimens.gapL))
                SectionHeader("Batas per kategori")
                Spacer(Modifier.height(dimens.gapS))
            }

            item(key = "categories_list") {
                val lastIndex = state.categories.lastIndex
                CardGroup(bordered = false) {
                    state.categories.forEachIndexed { idx, item ->
                        if (idx > 0) RowDivider()
                        CategoryBudgetRow(
                            item = item,
                            shape = cardRowShape(idx, lastIndex),
                            onClick = {
                                editTarget = BudgetEditTarget(
                                    title = "Batas ${item.categoryName}",
                                    categoryId = item.categoryId,
                                    currentLimit = item.limitAmount,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    editTarget?.let { target ->
        BudgetAmountSheet(
            title = target.title,
            initialLimit = target.currentLimit,
            onSave = { amount ->
                haptics.confirm()
                if (target.categoryId == null) {
                    viewModel.setGlobalBudget(amount)
                } else {
                    viewModel.setCategoryBudget(target.categoryId, amount)
                }
                editTarget = null
            },
            onDelete = if (target.currentLimit != null) {
                {
                    haptics.reject()
                    if (target.categoryId == null) {
                        viewModel.setGlobalBudget(0L)
                    } else {
                        viewModel.setCategoryBudget(target.categoryId, 0L)
                    }
                    editTarget = null
                }
            } else {
                null
            },
            onDismiss = { editTarget = null },
        )
    }
}

@Composable
private fun CategoryBudgetRow(
    item: CategoryBudgetItemUi,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val limit = item.limitAmount

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(shape = shape, onClick = onClick)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.categoryName,
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(dimens.gapS))
            if (limit != null) {
                Text(
                    text = "${Rupiah.format(item.spentAmount)} / ${Rupiah.format(limit)}",
                    style = type.caption.copy(fontWeight = FontWeight.W600),
                    color = budgetHealthColor(item.health, colors),
                    maxLines = 1,
                )
            } else {
                Text(
                    text = if (item.spentAmount > 0L) {
                        "${Rupiah.format(item.spentAmount)} · Belum diatur"
                    } else {
                        "Belum diatur"
                    },
                    style = type.caption,
                    color = colors.textMuted,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(dimens.gapXs))
            YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
        }
        if (limit != null) {
            BudgetProgressBar(
                percent = item.usedPercent,
                barColor = budgetHealthColor(item.health, colors),
            )
        }
    }
}

@Composable
private fun BudgetProgressBar(
    percent: Int,
    barColor: Color,
) {
    val fraction = (percent / 100f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .background(YourMoneyTheme.colors.surface, CircleShape),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(barColor, CircleShape),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetAmountSheet(
    title: String,
    initialLimit: Long?,
    onSave: (Long) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    var digits by remember(initialLimit) {
        mutableStateOf(initialLimit?.takeIf { it > 0L }?.toString().orEmpty())
    }
    val parsedAmount = digits.toLongOrNull() ?: 0L

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            Text(title, style = type.screenTitle, color = colors.textPrimary)
            BudgetAmountInput(
                value = digits,
                placeholder = "Nominal batas bulanan",
                onValueChange = { raw ->
                    val filtered = raw.filter(Char::isDigit).take(12)
                    digits = if (filtered.length > 1) filtered.trimStart('0').ifEmpty { "0" } else filtered
                },
                onDone = {
                    if (parsedAmount > 0L) onSave(parsedAmount)
                },
            )
            PrimaryButton(
                text = "Simpan",
                shape = shapes.controlCompact,
                enabled = parsedAmount > 0L,
                onClick = { onSave(parsedAmount) },
            )
            if (onDelete != null) {
                DangerButton(
                    text = "Hapus batas",
                    shape = shapes.controlCompact,
                    onClick = onDelete,
                )
            }
            Spacer(Modifier.height(dimens.gapM))
        }
    }
}

@Composable
private fun BudgetAmountInput(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = type.bodyMoney.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accentLime),
        singleLine = true,
        visualTransformation = RupiahGroupingTransformation,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card, shapes.controlCompact)
                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                    .padding(dimens.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Rp", style = type.bodyMoney, color = colors.textMuted)
                Spacer(Modifier.width(dimens.gapS))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = type.body, color = colors.textMuted)
                    }
                    inner()
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.touchTarget),
    )
}

private fun budgetHealthColor(health: BudgetHealth, colors: YourMoneyColors): Color = when (health) {
    BudgetHealth.HEALTHY -> colors.masuk
    BudgetHealth.CAUTION -> colors.warning
    BudgetHealth.OVER -> colors.keluar
}
