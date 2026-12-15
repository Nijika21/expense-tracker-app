package com.nijika21.yourmoney.ui.lainnya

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.EmptyState
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@Composable
fun ParserRulesScreen(
    state: ParserRulesUiState,
    onDeleteRule: (String) -> Unit,
    onSampleChange: (String) -> Unit,
    onRunTest: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val listState = rememberLazyListState()
    val collapseSource = rememberCollapseSource(listState)

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Pola notifikasi",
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
                CollapsingLargeTitle("Pola notifikasi", collapseSource)
                Spacer(Modifier.height(dimens.gapL))
            }

            item(key = "rules_header") {
                SectionHeader("Pola tersimpan (${state.rules.size})")
                Spacer(Modifier.height(dimens.gapS))
            }

            if (state.rules.isEmpty()) {
                item(key = "rules_empty") {
                    EmptyState("Belum ada pola khusus. Pola baru tersimpan saat mengonfirmasi notifikasi di Perlu dicek.")
                }
            } else {
                item(key = "rules_list") {
                    CardGroup(bordered = false) {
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
                                        text = "${rule.walletName} · ${rule.actionLabel}",
                                        style = type.rowTitle,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = rule.templatePattern,
                                        style = type.caption,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(dimens.gapS))
                                Box(
                                    modifier = Modifier
                                        .size(dimens.touchTarget)
                                        .semantics { contentDescription = "Hapus pola ${rule.walletName}" }
                                        .pressable(shape = shapes.controlCompact) {
                                            haptics.reject()
                                            onDeleteRule(rule.id)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    YmIcon(YourMoneyIcons.Close, tint = colors.danger, size = 20.dp)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "tester_header") {
                Spacer(Modifier.height(dimens.gapL))
                SectionHeader("Uji pola")
                Spacer(Modifier.height(dimens.gapS))
            }

            item(key = "tester_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.card, shapes.card)
                        .padding(dimens.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(dimens.gapM),
                ) {
                    BasicTextField(
                        value = state.sampleInput,
                        onValueChange = onSampleChange,
                        textStyle = type.body.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accentLime),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 80.dp)
                                    .background(colors.surface, shapes.controlCompact)
                                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                                    .padding(dimens.gapM),
                                contentAlignment = Alignment.TopStart,
                            ) {
                                if (state.sampleInput.isEmpty()) {
                                    Text(
                                        "Tempel isi notifikasi di sini",
                                        style = type.body,
                                        color = colors.textMuted,
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    state.testResult?.let { result ->
                        Text(
                            text = result,
                            style = type.caption,
                            color = if (result.startsWith("Cocok")) colors.masuk else colors.textSecondary,
                        )
                    }

                    PrimaryButton(
                        text = "Uji",
                        shape = shapes.controlCompact,
                        enabled = state.sampleInput.isNotBlank(),
                        onClick = onRunTest,
                    )
                }
            }
        }
    }
}
