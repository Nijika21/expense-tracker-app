package com.nijika21.yourmoney.ui.riwayat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.EmptyState
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * Full transaction history tab — placeholder until M5 populates the multi-day ledger.
 */
@Composable
fun RiwayatScreen(
    modifier: Modifier = Modifier,
    bottomBarClearance: Dp = 88.dp,
) {
    val dimens = YourMoneyTheme.dimens
    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Riwayat",
        modifier = modifier,
    ) { topInset ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding),
        ) {
            Spacer(Modifier.height(topInset))
            CollapsingLargeTitle("Riwayat", collapseSource)
            Spacer(Modifier.height(dimens.gapM))
            EmptyState("Segera hadir.")
            Spacer(Modifier.height(bottomBarClearance))
        }
    }
}
