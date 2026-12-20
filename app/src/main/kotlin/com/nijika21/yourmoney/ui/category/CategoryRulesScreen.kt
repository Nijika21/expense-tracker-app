package com.nijika21.yourmoney.ui.category

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nijika21.yourmoney.domain.model.Category
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@Composable
fun CategoryRulesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoryRulesViewModel = hiltViewModel(),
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

    var showAddCategory by remember { mutableStateOf(false) }
    var showAddRule by remember { mutableStateOf(false) }
    var pendingDeleteCategory by remember { mutableStateOf<Category?>(null) }
    var pendingDeleteRule by remember { mutableStateOf<MerchantCategoryRuleUi?>(null) }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Kategori & aturan",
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
                CollapsingLargeTitle("Kategori & aturan", collapseSource)
                Spacer(Modifier.height(dimens.gapL))
            }

            item(key = "categories_header") {
                SectionHeader("Kategori")
                Spacer(Modifier.height(dimens.gapS))
            }

            item(key = "categories_card") {
                CardGroup(bordered = false) {
                    val lastRowIndex = state.categories.size
                    state.categories.forEachIndexed { idx, category ->
                        if (idx > 0) RowDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .padding(
                                    start = dimens.cardPadding,
                                    end = if (category.isBuiltIn) dimens.cardPadding else dimens.gapS,
                                    top = dimens.gapM,
                                    bottom = dimens.gapM,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = category.nama,
                                style = type.rowTitle,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(dimens.gapS))
                            if (category.isBuiltIn) {
                                Text(
                                    text = "Bawaan",
                                    style = type.rowMeta,
                                    color = colors.textMuted,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(dimens.touchTarget)
                                        .pressable(shape = shapes.controlCompact) {
                                            pendingDeleteCategory = category
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    YmIcon(YourMoneyIcons.Close, tint = colors.danger, size = 20.dp)
                                }
                            }
                        }
                    }
                    if (state.categories.isNotEmpty()) RowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.rowMinHeight)
                            .rowPressable(shape = cardRowShape(lastRowIndex, lastRowIndex)) {
                                showAddCategory = true
                            }
                            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YmIcon(YourMoneyIcons.Plus, tint = colors.accentLime, size = 20.dp)
                        Spacer(Modifier.width(dimens.gapM))
                        Text(
                            text = "Tambah kategori",
                            style = type.rowTitle,
                            color = colors.accentLime,
                        )
                    }
                }
            }

            item(key = "rules_header") {
                Spacer(Modifier.height(dimens.gapL))
                SectionHeader("Aturan merchant")
                Spacer(Modifier.height(dimens.gapS))
            }

            item(key = "rules_card") {
                CardGroup(bordered = false) {
                    val lastRowIndex = state.rules.size
                    state.rules.forEachIndexed { idx, rule ->
                        if (idx > 0) RowDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .padding(
                                    start = dimens.cardPadding,
                                    end = dimens.gapS,
                                    top = dimens.gapM,
                                    bottom = dimens.gapM,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                            ) {
                                Text(
                                    text = rule.keyword,
                                    style = type.rowTitle,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = rule.categoryName,
                                    style = type.rowMeta,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(dimens.gapS))
                            Box(
                                modifier = Modifier
                                    .size(dimens.touchTarget)
                                    .pressable(shape = shapes.controlCompact) {
                                        pendingDeleteRule = rule
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                YmIcon(YourMoneyIcons.Close, tint = colors.danger, size = 20.dp)
                            }
                        }
                    }
                    if (state.rules.isNotEmpty()) RowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.rowMinHeight)
                            .rowPressable(shape = cardRowShape(lastRowIndex, lastRowIndex)) {
                                showAddRule = true
                            }
                            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YmIcon(YourMoneyIcons.Plus, tint = colors.accentLime, size = 20.dp)
                        Spacer(Modifier.width(dimens.gapM))
                        Text(
                            text = "Tambah aturan",
                            style = type.rowTitle,
                            color = colors.accentLime,
                        )
                    }
                }
                Spacer(Modifier.height(dimens.gapS))
                Text(
                    text = "Aturan bawaan untuk merchant populer Indonesia sudah aktif otomatis.",
                    style = type.caption,
                    color = colors.textMuted,
                )
            }
        }
    }

    if (showAddCategory) {
        AddCategorySheet(
            onSubmit = { name ->
                val error = viewModel.addCategory(name)
                if (error == null) {
                    haptics.confirm()
                    showAddCategory = false
                }
                error
            },
            onDismiss = { showAddCategory = false },
        )
    }

    if (showAddRule) {
        AddRuleSheet(
            categories = state.categories,
            onSubmit = { keyword, categoryId ->
                val error = viewModel.addRule(keyword, categoryId)
                if (error == null) {
                    haptics.confirm()
                    showAddRule = false
                }
                error
            },
            onDismiss = { showAddRule = false },
        )
    }

    pendingDeleteCategory?.let { category ->
        ConfirmDeleteDialog(
            title = "Hapus kategori ini?",
            subject = category.nama,
            detail = "Transaksi yang memakai kategori ini tetap tersimpan tanpa kategori.",
            onConfirm = {
                haptics.reject()
                pendingDeleteCategory = null
                viewModel.deleteCategory(category.id)
            },
            onDismiss = { pendingDeleteCategory = null },
        )
    }

    pendingDeleteRule?.let { rule ->
        ConfirmDeleteDialog(
            title = "Hapus aturan ini?",
            subject = rule.keyword,
            detail = "Kategori: ${rule.categoryName}",
            onConfirm = {
                haptics.reject()
                pendingDeleteRule = null
                viewModel.deleteRule(rule.id)
            },
            onDismiss = { pendingDeleteRule = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCategorySheet(
    onSubmit: (String) -> String?,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    var nama by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun submit() {
        errorText = onSubmit(nama)
    }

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
            Text("Tambah kategori", style = type.screenTitle, color = colors.textPrimary)
            SheetTextField(
                value = nama,
                placeholder = "Nama kategori",
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(onDone = { submit() }),
                onValueChange = {
                    nama = it.take(24)
                    errorText = null
                },
            )
            errorText?.let { Text(it, style = type.caption, color = colors.danger) }
            PrimaryButton(
                text = "Simpan",
                shape = shapes.controlCompact,
                enabled = nama.isNotBlank(),
                onClick = ::submit,
            )
            Spacer(Modifier.height(dimens.gapM))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddRuleSheet(
    categories: List<Category>,
    onSubmit: (String, String) -> String?,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    var keyword by remember { mutableStateOf("") }
    var selectedCategoryId by remember(categories) {
        mutableStateOf(categories.firstOrNull()?.id.orEmpty())
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun submit() {
        errorText = onSubmit(keyword, selectedCategoryId)
    }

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
            Text("Tambah aturan", style = type.screenTitle, color = colors.textPrimary)
            SheetTextField(
                value = keyword,
                placeholder = "Kata kunci merchant",
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(onDone = { submit() }),
                onValueChange = {
                    keyword = it.take(32)
                    errorText = null
                },
            )
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Kategori tujuan")
                LazyColumn(modifier = Modifier.heightIn(max = 288.dp)) {
                    itemsIndexed(categories, key = { _, item -> item.id }) { idx, category ->
                        val selected = category.id == selectedCategoryId
                        if (idx > 0) RowDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.touchTarget)
                                .rowPressable(shape = shapes.controlCompact) {
                                    selectedCategoryId = category.id
                                    errorText = null
                                }
                                .padding(horizontal = dimens.gapM, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = category.nama,
                                style = type.rowTitle,
                                color = if (selected) colors.accentLime else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                YmIcon(YourMoneyIcons.Check, tint = colors.accentLime, size = 20.dp)
                            }
                        }
                    }
                }
            }
            errorText?.let { Text(it, style = type.caption, color = colors.danger) }
            PrimaryButton(
                text = "Simpan",
                shape = shapes.controlCompact,
                enabled = keyword.isNotBlank() && selectedCategoryId.isNotBlank(),
                onClick = ::submit,
            )
            Spacer(Modifier.height(dimens.gapM))
        }
    }
}

@Composable
private fun SheetTextField(
    value: String,
    placeholder: String,
    imeAction: ImeAction,
    keyboardActions: KeyboardActions,
    onValueChange: (String) -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = type.body.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accentLime),
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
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
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ConfirmDeleteDialog(
    title: String,
    subject: String,
    detail: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.dialog,
        title = {
            Text(title, style = type.screenTitle, color = colors.textPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                    Text(
                        text = subject,
                        style = type.rowTitle,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = detail,
                        style = type.caption,
                        color = colors.textSecondary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    TonalButton(
                        text = "Batal",
                        shape = shapes.controlCompact,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    DangerButton(
                        text = "Hapus",
                        shape = shapes.controlCompact,
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {},
    )
}
