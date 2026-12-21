package com.nijika21.yourmoney.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nijika21.yourmoney.data.security.RecoveryPair
import com.nijika21.yourmoney.domain.model.WalletCatalog
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.ui.components.AddCustomWalletSheet
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SearchInputBox
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.format.formatHero
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.security.SetupPinWithRecoveryScreen
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Adaptive 4-to-5 page swipeable "Get Started" onboarding obeying `docs/DESIGN.md`. */
@Composable
fun SetupWizardScreen(
    state: SetupWizardUiState,
    onRefreshReadiness: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onToggleBuiltInWallet: (String) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onAddCustomWallet: (String, WalletJenis, String?) -> String?,
    onRemoveCustomWallet: (String) -> Unit,
    onConfirmWallets: () -> Unit,
    onChooseCashOnly: () -> Unit,
    onPinAndRecoverySaved: (String, List<RecoveryPair>) -> Unit,
    onClearDraftPin: () -> Unit,
    onUpdateSaldo: (String, String) -> Unit,
    onOpenRestoreBackup: () -> Unit,
    onFinish: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val scope = rememberCoroutineScope()
    val pages = state.pages
    val pagerState = rememberPagerState(
        initialPage = state.pageIndex.coerceIn(0, pages.lastIndex),
    ) { pages.size }
    var configuringPin by rememberSaveable { mutableStateOf(false) }
    var lastSyncedPage by remember { mutableIntStateOf(pagerState.currentPage) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshReadiness()
    }

    LaunchedEffect(pagerState.settledPage) {
        val settled = pagerState.settledPage
        lastSyncedPage = settled
        if (state.pageIndex != settled) {
            onPageChanged(settled)
        }
    }

    LaunchedEffect(state.pageIndex, pages.size) {
        val target = state.pageIndex.coerceIn(0, pages.lastIndex)
        if (target != lastSyncedPage && target != pagerState.currentPage && !pagerState.isScrollInProgress) {
            lastSyncedPage = target
            pagerState.animateScrollToPage(
                target,
                animationSpec = YourMoneyMotion.pagerTabSpring,
            )
        }
    }

    fun goToPage(page: Int) {
        val target = page.coerceIn(0, pages.lastIndex)
        lastSyncedPage = target
        onPageChanged(target)
        scope.launch {
            pagerState.animateScrollToPage(
                target,
                animationSpec = YourMoneyMotion.pagerTabSpring,
            )
        }
    }

    if (configuringPin) {
        SetupPinWithRecoveryScreen(
            onComplete = { pin, pairs ->
                onPinAndRecoverySaved(pin, pairs)
                configuringPin = false
            },
            onCancel = { configuringPin = false },
            modifier = modifier,
        )
        return
    }

    BackHandler(enabled = pagerState.currentPage > 0 && !state.finishing) {
        goToPage(pagerState.currentPage - 1)
    }

    val currentPageType = pages.getOrNull(pagerState.currentPage)
    val showSkip = (currentPageType == SetupPage.AUTO_CAPTURE && !state.readiness.notificationListenerGranted) ||
        (currentPageType == SetupPage.PIN && !state.draftPinSet)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Balanced 56dp top chrome keeping the morphing indicator optically centered across every page.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimens.navHeight)
                .padding(horizontal = dimens.screenPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.widthIn(min = 64.dp).heightIn(min = dimens.touchTarget),
                contentAlignment = Alignment.CenterStart,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = pagerState.currentPage > 0,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(dimens.touchTarget)
                            .semantics { contentDescription = "Kembali" }
                            .pressable(shape = shapes.controlCompact) {
                                goToPage(pagerState.currentPage - 1)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        YmIcon(YourMoneyIcons.ArrowBack, tint = colors.textPrimary, size = 24.dp)
                    }
                }
            }

            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                MorphingPageIndicator(
                    pageCount = pages.size,
                    pagerState = pagerState,
                )
            }

            Box(
                modifier = Modifier.widthIn(min = 64.dp).heightIn(min = dimens.touchTarget),
                contentAlignment = Alignment.CenterEnd,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = showSkip,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = dimens.touchTarget)
                            .pressable(shape = shapes.controlCompact) {
                                goToPage(pagerState.currentPage + 1)
                            }
                            .padding(horizontal = dimens.gapS),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Lewati",
                            style = type.label.copy(fontWeight = FontWeight.W600),
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = !state.finishing,
            modifier = Modifier.weight(1f),
        ) { page ->
            when (pages.getOrNull(page)) {
                SetupPage.WELCOME -> PageWelcome(
                    pagerState = pagerState,
                    page = page,
                    restoredFromBackup = state.restoredFromBackup,
                    onStart = { goToPage(page + 1) },
                    onRestoreBackup = onOpenRestoreBackup,
                )
                SetupPage.WALLETS -> PageSelectWallets(
                    state = state,
                    onToggleBuiltIn = onToggleBuiltInWallet,
                    onSearchQueryChanged = onSearchQueryChanged,
                    onAddCustom = onAddCustomWallet,
                    onRemoveCustom = onRemoveCustomWallet,
                    onNext = onConfirmWallets,
                    onCashOnly = onChooseCashOnly,
                )
                SetupPage.AUTO_CAPTURE -> PageAutoCapture(
                    pagerState = pagerState,
                    page = page,
                    previewWalletId = state.firstSelectedAutomatedId,
                    readiness = state.readiness,
                    onOpenListenerSettings = onOpenListenerSettings,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onNext = { goToPage(page + 1) },
                )
                SetupPage.PIN -> PageSecurityPin(
                    pagerState = pagerState,
                    page = page,
                    pinConfigured = state.draftPinSet,
                    onConfigurePin = { configuringPin = true },
                    onClearPin = onClearDraftPin,
                    onNext = { goToPage(page + 1) },
                )
                else -> PageOpeningBalances(
                    state = state,
                    onUpdateSaldo = onUpdateSaldo,
                    onFinish = onFinish,
                )
            }
        }
    }
}

private fun Modifier.onboardingStageParallax(
    pagerState: PagerState,
    page: Int,
): Modifier = graphicsLayer {
    val offset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
        .coerceIn(-1f, 1f)
    val absOffset = abs(offset)
    translationX = -offset * 24.dp.toPx()
    val scale = 1f - absOffset * 0.04f
    scaleX = scale
    scaleY = scale
    alpha = (1f - absOffset * 0.55f).coerceIn(0f, 1f)
}

@Composable
private fun MorphingPageIndicator(
    pageCount: Int,
    pagerState: PagerState,
) {
    val activeColor = YourMoneyTheme.colors.accentLime
    val idleColor = YourMoneyTheme.colors.borderStrong

    Canvas(
        modifier = Modifier
            .width(104.dp)
            .height(12.dp),
    ) {
        val dotHeight = 8.dp.toPx()
        val gap = 8.dp.toPx()
        val maxWidth = 24.dp.toPx()
        val position = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
            .coerceIn(0f, (pageCount - 1).toFloat())

        val widths = List(pageCount) { idx ->
            val distance = abs(position - idx).coerceIn(0f, 1f)
            dotHeight + (maxWidth - dotHeight) * (1f - distance)
        }
        val totalW = widths.sum() + gap * (pageCount - 1)
        var x = (size.width - totalW) / 2f
        val y = (size.height - dotHeight) / 2f

        for (idx in 0 until pageCount) {
            val distance = abs(position - idx).coerceIn(0f, 1f)
            val color = lerp(activeColor, idleColor, distance)
            val w = widths[idx]
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(w, dotHeight),
                cornerRadius = CornerRadius(dotHeight / 2f, dotHeight / 2f),
            )
            x += w + gap
        }
    }
}

@Composable
private fun PageWelcome(
    pagerState: PagerState,
    page: Int,
    restoredFromBackup: Boolean,
    onStart: () -> Unit,
    onRestoreBackup: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onboardingStageParallax(pagerState, page),
            contentAlignment = Alignment.Center,
        ) {
            WelcomeLedgerStage()
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            if (restoredFromBackup) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                ) {
                    YmIcon(YourMoneyIcons.Check, tint = colors.masuk, size = 16.dp)
                    Text(
                        text = "Backup dipulihkan",
                        style = type.caption.copy(fontWeight = FontWeight.W600),
                        color = colors.masuk,
                    )
                }
                Spacer(Modifier.height(dimens.gapS))
            }

            Text(
                text = "Semua saldo dalam satu tempat",
                style = type.screenTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(dimens.gapS))
            Text(
                text = "Catat transaksi dari notifikasi bank dan e-wallet. Semua data disimpan di perangkat ini.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))

            PrimaryButton(
                text = if (restoredFromBackup) "Lanjut" else "Mulai",
                onClick = onStart,
            )
            if (!restoredFromBackup) {
                Spacer(Modifier.height(dimens.gapS))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.touchTarget)
                        .pressable(shape = shapes.controlCompact, onClick = onRestoreBackup),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Sudah punya backup? Pulihkan",
                        style = type.label.copy(fontWeight = FontWeight.W600),
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

/** Precision miniature ledger artifact showing how Your Money tracks balances and captures rows. */
@Composable
private fun WelcomeLedgerStage() {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val limeGlow = colors.accentLime.copy(alpha = 0.08f)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(260.dp)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(limeGlow, Color.Transparent),
                    center = center,
                    radius = size.minDimension / 2f,
                ),
            )
        }

        CardGroup(
            bordered = false,
            modifier = Modifier.widthIn(max = 312.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(dimens.cardPadding),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(dimens.dotSize)
                            .background(colors.accentLime, CircleShape),
                    )
                    Spacer(Modifier.width(dimens.gapS))
                    Text(
                        text = "Your Money",
                        style = type.caption.copy(fontWeight = FontWeight.W700),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Contoh",
                        style = type.caption,
                        color = colors.textMuted,
                    )
                }
                Spacer(Modifier.height(dimens.gapM))
                Text(
                    text = "Total saldo",
                    style = type.heroLabel,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(dimens.gapXs))
                Text(
                    text = "Rp 4.850.000",
                    style = type.titleMoney,
                    color = colors.textPrimary,
                )
            }

            RowDivider()
            SampleLedgerRow(
                title = "BCA · QRIS",
                meta = "Otomatis",
                amount = "\u221235.000",
                amountColor = colors.keluar,
            )
            RowDivider()
            SampleLedgerRow(
                title = "GoPay · Top up",
                meta = "Otomatis",
                amount = "+200.000",
                amountColor = colors.masuk,
            )
        }
    }
}

@Composable
private fun SampleLedgerRow(
    title: String,
    meta: String,
    amount: String,
    amountColor: Color,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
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
            Text(
                text = title,
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = type.rowMeta,
                color = colors.masuk,
            )
        }
        Spacer(Modifier.width(dimens.gapM))
        Text(
            text = amount,
            style = type.bodyMoney,
            color = amountColor,
        )
    }
}

@Composable
private fun PageSelectWallets(
    state: SetupWizardUiState,
    onToggleBuiltIn: (String) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onAddCustom: (String, WalletJenis, String?) -> String?,
    onRemoveCustom: (String) -> Unit,
    onNext: () -> Unit,
    onCashOnly: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    var showAddSheet by rememberSaveable { mutableStateOf(false) }

    val query = state.searchQuery.trim().lowercase()
    val filteredOptions = remember(state.builtInOptions, query) {
        if (query.isEmpty()) {
            state.builtInOptions
        } else {
            state.builtInOptions.filter { it.nama.lowercase().contains(query) }
        }
    }
    val filteredCustoms = remember(state.customWallets, query) {
        if (query.isEmpty()) {
            state.customWallets
        } else {
            state.customWallets.filter { it.nama.lowercase().contains(query) }
        }
    }
    val totalRows = filteredOptions.size + filteredCustoms.size + 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
    ) {
        Spacer(Modifier.height(dimens.gapS))
        Text("Pilih dompet", style = type.screenTitle, color = colors.textPrimary)
        Spacer(Modifier.height(dimens.gapS))
        Text(
            text = "Tunai selalu aktif. Pilih bank atau e-wallet yang digunakan.",
            style = type.body,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(dimens.gapM))
        SearchInputBox(
            value = state.searchQuery,
            onValueChange = onSearchQueryChanged,
            placeholder = "Cari bank atau e-wallet",
        )
        Spacer(Modifier.height(dimens.gapM))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            CardGroup(bordered = false) {
                var rowIdx = 0
                filteredOptions.forEach { opt ->
                    if (rowIdx > 0) RowDivider()
                    val selected = opt.id in state.selectedBuiltInIds
                    val meta = if (opt.detected) "Terpasang · Otomatis" else "Otomatis"
                    WalletSelectRow(
                        nama = opt.nama,
                        meta = meta,
                        metaAccent = opt.detected,
                        selected = selected,
                        shape = cardRowShape(rowIdx, totalRows - 1),
                        onClick = { onToggleBuiltIn(opt.id) },
                    )
                    rowIdx++
                }

                filteredCustoms.forEach { custom ->
                    if (rowIdx > 0) RowDivider()
                    val jenisLabel = if (custom.jenis == WalletJenis.BANK) "Bank" else "E-wallet"
                    val modeLabel = if (custom.linkedPackageName != null) "Notifikasi" else "Manual"
                    CustomWalletRow(
                        nama = custom.nama,
                        meta = "$modeLabel · $jenisLabel",
                        onRemove = { onRemoveCustom(custom.id) },
                    )
                    rowIdx++
                }

                if (rowIdx > 0) RowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.rowMinHeight)
                        .rowPressable(shape = cardRowShape(rowIdx, totalRows - 1)) {
                            showAddSheet = true
                        }
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
                ) {
                    YmIcon(YourMoneyIcons.Plus, tint = colors.accentLime, size = 20.dp)
                    Text(
                        text = "Tambah dompet lain",
                        style = type.rowTitle,
                        color = colors.accentLime,
                        modifier = Modifier.weight(1f),
                    )
                    YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
                }
            }
            if (filteredOptions.isEmpty() && filteredCustoms.isEmpty()) {
                Spacer(Modifier.height(dimens.gapS))
                Text(
                    text = "Tidak ditemukan di katalog. Tambah lewat tombol di atas.",
                    style = type.caption,
                    color = colors.textMuted,
                )
            }
        }

        Spacer(Modifier.height(dimens.gapM))
        PrimaryButton(
            text = "Lanjut",
            onClick = onNext,
        )
        Spacer(Modifier.height(dimens.gapS))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = dimens.touchTarget)
                .pressable(shape = shapes.controlCompact, onClick = onCashOnly),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Gunakan tunai saja",
                style = type.label.copy(fontWeight = FontWeight.W600),
                color = colors.textMuted,
            )
        }
    }

    if (showAddSheet) {
        AddCustomWalletSheet(
            onSubmit = onAddCustom,
            onDismiss = { showAddSheet = false },
            launchableApps = state.launchableApps,
        )
    }
}

@Composable
private fun WalletSelectRow(
    nama: String,
    meta: String,
    metaAccent: Boolean,
    selected: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val indicatorFill by animateColorAsState(
        targetValue = if (selected) colors.accentLime else Color.Transparent,
        animationSpec = tween(YourMoneyMotion.COLOR_MS),
        label = "walletSelectFill",
    )
    val indicatorBorder by animateColorAsState(
        targetValue = if (selected) colors.accentLime else colors.borderStrong,
        animationSpec = tween(YourMoneyMotion.COLOR_MS),
        label = "walletSelectBorder",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(shape = shape, onClick = onClick)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
        ) {
            Text(
                text = nama,
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = type.rowMeta,
                color = if (metaAccent) colors.masuk else colors.textMuted,
            )
        }
        Spacer(Modifier.width(dimens.gapM))
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(indicatorFill, CircleShape)
                .border(dimens.hairline, indicatorBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                YmIcon(YourMoneyIcons.Check, tint = colors.accentLimeInk, size = 16.dp)
            }
        }
    }
}

@Composable
private fun CustomWalletRow(
    nama: String,
    meta: String,
    onRemove: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .padding(start = dimens.cardPadding, end = dimens.gapS, top = dimens.gapXs, bottom = dimens.gapXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
        ) {
            Text(
                text = nama,
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = type.rowMeta,
                color = colors.textSecondary,
            )
        }
        Box(
            modifier = Modifier
                .size(dimens.touchTarget)
                .semantics { contentDescription = "Hapus $nama" }
                .pressable(shape = shapes.controlCompact, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            YmIcon(YourMoneyIcons.Close, tint = colors.textMuted, size = 20.dp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageAutoCapture(
    pagerState: PagerState,
    page: Int,
    previewWalletId: String?,
    readiness: ReadinessStatus,
    onOpenListenerSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onNext: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val listenerGranted = readiness.notificationListenerGranted
    val extrasGranted = readiness.postNotificationsGranted &&
        readiness.exactAlarmGranted &&
        readiness.batteryUnrestricted
    var showExtraSheet by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onboardingStageParallax(pagerState, page),
            contentAlignment = Alignment.Center,
        ) {
            AutoCaptureStage(granted = listenerGranted, previewWalletId = previewWalletId)
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (listenerGranted) "Akses notifikasi aktif" else "Pencatatan otomatis",
                style = type.screenTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(dimens.gapS))
            Text(
                text = if (listenerGranted) {
                    "Transaksi dari bank dan e-wallet siap dicatat otomatis."
                } else {
                    "Izinkan akses notifikasi agar transaksi dari bank dan e-wallet tercatat otomatis."
                },
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapM))

            // Progressive disclosure trigger for secondary reminder & battery permissions.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = dimens.rowMinHeight)
                    .background(colors.card, shapes.control)
                    .rowPressable(shape = shapes.control) { showExtraSheet = true }
                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Izin alarm & baterai",
                    style = type.rowTitle,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (extrasGranted) {
                    YmIcon(YourMoneyIcons.Check, tint = colors.masuk, size = 16.dp)
                    Spacer(Modifier.width(dimens.gapXs))
                    Text(
                        text = "Aktif",
                        style = type.caption.copy(fontWeight = FontWeight.W600),
                        color = colors.masuk,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(dimens.dotSize)
                            .background(colors.danger, CircleShape),
                    )
                    Spacer(Modifier.width(dimens.gapS))
                    Text(
                        text = "Opsional",
                        style = type.caption,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.width(dimens.gapXs))
                    YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
                }
            }

            Spacer(Modifier.height(dimens.gapL))
            PrimaryButton(
                text = if (listenerGranted) "Lanjut" else "Aktifkan notifikasi",
                onClick = if (listenerGranted) onNext else onOpenListenerSettings,
            )
        }
    }

    if (showExtraSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showExtraSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = shapes.sheet,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = dimens.screenPadding)
                    .padding(bottom = dimens.gapL),
            ) {
                Text("Izin tambahan", style = type.screenTitle, color = colors.textPrimary)
                Spacer(Modifier.height(dimens.gapM))

                CardGroup(bordered = false) {
                    PermissionRow(
                        label = "Izin notifikasi",
                        granted = readiness.postNotificationsGranted,
                        shape = shapes.cardTop,
                        onClick = onOpenNotificationSettings,
                    )
                    RowDivider()
                    PermissionRow(
                        label = "Alarm tepat waktu",
                        granted = readiness.exactAlarmGranted,
                        shape = androidx.compose.ui.graphics.RectangleShape,
                        onClick = onOpenExactAlarmSettings,
                    )
                    RowDivider()
                    PermissionRow(
                        label = "Baterai tidak dibatasi",
                        granted = readiness.batteryUnrestricted,
                        shape = shapes.cardBottom,
                        onClick = onOpenBatterySettings,
                    )
                }

                Spacer(Modifier.height(dimens.gapM))
                Text(readiness.oemTip, style = type.caption, color = colors.textSecondary)
                Spacer(Modifier.height(dimens.gapL))
                PrimaryButton(
                    text = "Selesai",
                    shape = shapes.controlCompact,
                    onClick = { showExtraSheet = false },
                )
            }
        }
    }
}

private data class CapturePreviewSpec(
    val source: String,
    val notifTitle: String,
    val merchant: String,
    val amount: String,
)

private fun previewSpecFor(walletId: String?): CapturePreviewSpec = when (walletId) {
    WalletIds.GOPAY -> CapturePreviewSpec("GoPay · Notifikasi", "Pembayaran berhasil", "GoFood", "\u221232.000")
    WalletIds.OVO -> CapturePreviewSpec("OVO · Notifikasi", "Pembayaran berhasil", "Alfamart", "\u221218.500")
    WalletIds.SHOPEEPAY -> CapturePreviewSpec("ShopeePay · Notifikasi", "Pembayaran QRIS", "Bakmi GM", "\u221245.000")
    WalletIds.DANA -> CapturePreviewSpec("DANA · Notifikasi", "Pembayaran berhasil", "Indomaret", "\u221224.000")
    WalletIds.JAGO -> CapturePreviewSpec("Bank Jago · Notifikasi", "Pembayaran QRIS", "Fore Coffee", "\u221235.000")
    else -> {
        val nama = walletId?.let { WalletCatalog.byId(it)?.nama } ?: "BCA"
        CapturePreviewSpec("$nama · Notifikasi", "Pembayaran QRIS", "Kopi Kenangan", "\u221228.000")
    }
}

/** Minimal two-node capture diagram illustrating local notification-to-ledger parsing. */
@Composable
private fun AutoCaptureStage(granted: Boolean, previewWalletId: String?) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val preview = remember(previewWalletId) { previewSpecFor(previewWalletId) }
    val transition = rememberInfiniteTransition(label = "capturePulse")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "captureDot",
    )
    val accent = if (granted) colors.masuk else colors.accentLime
    val stemColor = colors.borderStrong

    Column(
        modifier = Modifier.widthIn(max = 312.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.card, shapes.control)
                .padding(dimens.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(colors.surface, shapes.controlCompact),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(
                    icon = if (granted) YourMoneyIcons.Check else YourMoneyIcons.Bell,
                    tint = accent,
                    size = 20.dp,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
            ) {
                Text(preview.source, style = type.caption, color = colors.textSecondary)
                Text(preview.notifTitle, style = type.rowTitle, color = colors.textPrimary)
            }
        }

        Canvas(
            modifier = Modifier
                .width(24.dp)
                .height(36.dp),
        ) {
            val cx = size.width / 2f
            drawLine(
                color = stemColor,
                start = Offset(cx, 0f),
                end = Offset(cx, size.height),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
            val dotY = size.height * progress
            drawCircle(
                color = accent,
                radius = 4.dp.toPx(),
                center = Offset(cx, dotY),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.card, shapes.control)
                .padding(dimens.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
            ) {
                Text(preview.merchant, style = type.rowTitle, color = colors.textPrimary)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapXs),
                ) {
                    Box(
                        modifier = Modifier
                            .size(dimens.dotSize)
                            .background(colors.masuk, CircleShape),
                    )
                    Text("Otomatis", style = type.rowMeta, color = colors.masuk)
                }
            }
            Text(preview.amount, style = type.bodyMoney, color = colors.keluar)
        }
    }
}

@Composable
private fun PageSecurityPin(
    pagerState: PagerState,
    page: Int,
    pinConfigured: Boolean,
    onConfigurePin: () -> Unit,
    onClearPin: () -> Unit,
    onNext: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onboardingStageParallax(pagerState, page),
            contentAlignment = Alignment.Center,
        ) {
            PinVaultStage(configured = pinConfigured)
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (pinConfigured) "PIN aktif" else "Kunci aplikasi dengan PIN",
                style = type.screenTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(dimens.gapS))
            Text(
                text = if (pinConfigured) {
                    "PIN 6 digit dan 3 pertanyaan pemulihan sudah tersimpan."
                } else {
                    "Lindungi aplikasi dengan PIN 6 digit dan 3 pertanyaan pemulihan. Bisa diatur nanti."
                },
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))

            if (pinConfigured) {
                PrimaryButton(text = "Lanjut", onClick = onNext)
                Spacer(Modifier.height(dimens.gapS))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.touchTarget)
                        .pressable(shape = shapes.controlCompact, onClick = onClearPin),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Batalkan PIN",
                        style = type.label.copy(fontWeight = FontWeight.W600),
                        color = colors.textSecondary,
                    )
                }
            } else {
                PrimaryButton(text = "Pasang PIN", onClick = onConfigurePin)
            }
        }
    }
}

/** Concentric vault emblem and 6-dot PIN matrix anchored in open obsidian space. */
@Composable
private fun PinVaultStage(configured: Boolean) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    val outerRing = colors.border
    val innerRing = if (configured) colors.accentLime.copy(alpha = 0.4f) else colors.borderStrong
    val limeGlow = colors.accentLime.copy(alpha = if (configured) 0.14f else 0.05f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimens.gapL),
    ) {
        Box(
            modifier = Modifier.size(176.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(limeGlow, Color.Transparent),
                        center = center,
                        radius = size.minDimension / 2f,
                    ),
                )
                drawCircle(
                    color = outerRing,
                    radius = 84.dp.toPx(),
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawCircle(
                    color = innerRing,
                    radius = 56.dp.toPx(),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(
                        color = if (configured) colors.accentTonalFace else colors.card,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(
                    icon = if (configured) YourMoneyIcons.Check else YourMoneyIcons.Lock,
                    tint = if (configured) colors.accentLime else colors.textPrimary,
                    size = 28.dp,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (idx in 0 until 6) {
                val dotColor = when {
                    configured -> colors.accentLime
                    idx < 4 -> colors.accentLime.copy(alpha = 0.45f)
                    else -> colors.borderStrong
                }
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(dotColor, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun PageOpeningBalances(
    state: SetupWizardUiState,
    onUpdateSaldo: (String, String) -> Unit,
    onFinish: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val balanceWallets = state.activeBalanceWallets
    val focusRequesters = remember(balanceWallets.map { it.id }) { List(balanceWallets.size) { FocusRequester() } }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val liveTotal = remember(balanceWallets, state.saldoInputs) {
        balanceWallets.sumOf { state.saldoInputs[it.id]?.toLongOrNull() ?: 0L }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(dimens.gapS))
            Text(
                text = if (state.restoredFromBackup) "Pemulihan selesai" else "Saldo awal",
                style = type.screenTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(dimens.gapS))
            Text(
                text = if (state.restoredFromBackup) {
                    "Data backup siap digunakan."
                } else {
                    "Masukkan saldo saat ini untuk memulai. Bisa diubah kapan saja di Dompet."
                },
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))

            if (state.restoredFromBackup) {
                CardGroup(bordered = false) {
                    StatusLine("Dompet dipulihkan (${state.restoredWallets.size})", state.restoredWallets.isNotEmpty())
                    RowDivider()
                    StatusLine("Kunci PIN", state.readiness.pinConfigured)
                }
            } else {
                SectionHeader("Total saldo awal")
                Spacer(Modifier.height(dimens.gapXs))
                Text(
                    text = formatHero(liveTotal),
                    style = type.titleMoney,
                    color = if (liveTotal > 0L) colors.textPrimary else colors.textMuted,
                )
                Spacer(Modifier.height(dimens.gapM))

                CardGroup(bordered = false) {
                    balanceWallets.forEachIndexed { idx, item ->
                        if (idx > 0) RowDivider()
                        val digits = state.saldoInputs[item.id].orEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .rowPressable(shape = cardRowShape(idx, balanceWallets.lastIndex)) {
                                    focusRequesters[idx].requestFocus()
                                }
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapXs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item.nama, style = type.rowTitle, color = colors.textPrimary)
                            Spacer(Modifier.width(dimens.gapM))
                            BasicTextField(
                                value = digits,
                                onValueChange = { onUpdateSaldo(item.id, it) },
                                singleLine = true,
                                textStyle = type.bodyMoney.copy(
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.End,
                                ),
                                cursorBrush = SolidColor(colors.accentLime),
                                visualTransformation = RupiahGroupingTransformation,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = if (idx < balanceWallets.lastIndex) ImeAction.Next else ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusRequesters.getOrNull(idx + 1)?.requestFocus() },
                                    onDone = {
                                        focusManager.clearFocus()
                                        keyboard?.hide()
                                    },
                                ),
                                decorationBox = { inner ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = dimens.touchTarget),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        if (digits.isEmpty()) {
                                            Text(
                                                "Rp 0",
                                                style = type.bodyMoney.copy(color = colors.textMuted, textAlign = TextAlign.End),
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        inner()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focusRequesters[idx]),
                            )
                        }
                    }
                }
            }

            state.errorText?.let {
                Spacer(Modifier.height(dimens.gapM))
                Text(it, style = type.caption, color = colors.danger)
            }
        }

        Spacer(Modifier.height(dimens.gapM))
        val ctaLabel = when {
            state.finishing -> "Menyimpan\u2026"
            state.hasAnyOpeningBalance && !state.restoredFromBackup -> "Simpan & mulai"
            else -> "Mulai gunakan"
        }
        PrimaryButton(
            text = ctaLabel,
            enabled = !state.finishing,
            onClick = onFinish,
        )
    }
}

/** Standalone permission & OEM battery readiness screen reachable from Lainnya -> Sistem. */
@Composable
fun PermissionReadinessScreen(
    readiness: ReadinessStatus,
    onRefresh: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefresh()
    }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Izin & baterai",
        onBack = onBack,
        modifier = modifier,
    ) { topInset ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding),
        ) {
            Spacer(Modifier.height(topInset))
            CollapsingLargeTitle("Izin & baterai", collapseSource)
            Spacer(Modifier.height(dimens.gapL))

            SectionHeader("Notifikasi & latar belakang")
            Spacer(Modifier.height(dimens.gapS))
            val rows = listOf(
                Triple("Akses notifikasi", readiness.notificationListenerGranted, onOpenListenerSettings),
                Triple("Izin notifikasi", readiness.postNotificationsGranted, onOpenNotificationSettings),
                Triple("Alarm tepat waktu", readiness.exactAlarmGranted, onOpenExactAlarmSettings),
                Triple("Akses penggunaan", readiness.usageAccessGranted, onOpenUsageAccessSettings),
                Triple("Baterai tidak dibatasi", readiness.batteryUnrestricted, onOpenBatterySettings),
            )
            CardGroup(bordered = false) {
                rows.forEachIndexed { idx, (label, ok, action) ->
                    if (idx > 0) RowDivider()
                    PermissionRow(label, ok, cardRowShape(idx, rows.lastIndex), action)
                }
            }
            Spacer(Modifier.height(dimens.gapM))
            Text(readiness.oemTip, style = type.caption, color = colors.textSecondary)
            Spacer(Modifier.height(dimens.gapXl))
        }
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(shape = shape, onClick = onClick)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.rowTitle, color = colors.textPrimary, modifier = Modifier.weight(1f))
        if (granted) {
            YmIcon(YourMoneyIcons.Check, tint = colors.masuk, size = 16.dp)
        } else {
            Box(
                modifier = Modifier
                    .size(dimens.dotSize)
                    .background(colors.danger, CircleShape),
            )
            Spacer(Modifier.width(dimens.gapS))
            Text(
                "Aktifkan",
                style = type.label.copy(fontWeight = FontWeight.W600),
                color = colors.accentLime,
            )
            Spacer(Modifier.width(dimens.gapXs))
            YmIcon(YourMoneyIcons.ChevronRight, tint = colors.accentLime, size = 16.dp)
        }
    }
}

@Composable
private fun StatusLine(label: String, ok: Boolean) {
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
        Text(label, style = type.rowTitle, color = colors.textPrimary, modifier = Modifier.weight(1f))
        Text(
            text = if (ok) "Aktif" else "Belum aktif",
            style = type.label.copy(fontWeight = FontWeight.W600),
            color = if (ok) colors.masuk else colors.warning,
        )
    }
}
