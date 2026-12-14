package com.nijika21.yourmoney.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nijika21.yourmoney.data.security.RecoveryPair
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.security.SetupPinWithRecoveryScreen
import com.nijika21.yourmoney.ui.security.YourMoneyMonogram
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlinx.coroutines.launch

/** Clean 4-page swipeable "Get Started" onboarding obeying `docs/DESIGN.md`. */
@Composable
fun SetupWizardScreen(
    state: SetupWizardUiState,
    onRefreshReadiness: () -> Unit,
    onPageChanged: (Int) -> Unit,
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
    val dimens = YourMoneyTheme.dimens
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = state.pageIndex) { SetupWizardViewModel.PAGE_COUNT }
    var configuringPin by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshReadiness()
    }

    LaunchedEffect(pagerState.currentPage) {
        if (state.pageIndex != pagerState.currentPage) {
            onPageChanged(pagerState.currentPage)
        }
    }

    LaunchedEffect(state.pageIndex) {
        if (state.pageIndex != pagerState.currentPage) {
            pagerState.animateScrollToPage(
                state.pageIndex,
                animationSpec = YourMoneyMotion.pagerTabSpring,
            )
        }
    }

    fun goToPage(page: Int) {
        scope.launch {
            pagerState.animateScrollToPage(
                page.coerceIn(0, SetupWizardViewModel.PAGE_COUNT - 1),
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Fixed 56dp top chrome with morphing 4-dot pill indicator.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimens.navHeight)
                .padding(horizontal = dimens.screenPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(dimens.touchTarget), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = pagerState.currentPage > 0,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(dimens.touchTarget)
                            .semantics { contentDescription = "Kembali" }
                            .pressable(shape = YourMoneyTheme.shapes.controlCompact) {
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
                    pageCount = SetupWizardViewModel.PAGE_COUNT,
                    pagerState = pagerState,
                )
            }
            Spacer(Modifier.size(dimens.touchTarget))
        }

        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !state.finishing,
            modifier = Modifier.weight(1f),
        ) { page ->
            when (page) {
                0 -> PageWelcome(
                    restoredFromBackup = state.restoredFromBackup,
                    onStart = { goToPage(1) },
                    onRestoreBackup = onOpenRestoreBackup,
                )
                1 -> PageAutoCapture(
                    readiness = state.readiness,
                    onOpenListenerSettings = onOpenListenerSettings,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onNext = { goToPage(2) },
                )
                2 -> PageSecurityPin(
                    pinConfigured = state.draftPinSet,
                    onConfigurePin = { configuringPin = true },
                    onClearPin = onClearDraftPin,
                    onNext = { goToPage(3) },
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

@Composable
private fun MorphingPageIndicator(
    pageCount: Int,
    pagerState: PagerState,
) {
    val activeColor = YourMoneyTheme.colors.accentLime
    val idleColor = YourMoneyTheme.colors.borderStrong

    Canvas(
        modifier = Modifier
            .width(80.dp)
            .height(12.dp),
    ) {
        val dotHeight = 8.dp.toPx()
        val gap = 8.dp.toPx()
        val maxWidth = 24.dp.toPx()
        val position = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
            .coerceIn(0f, (pageCount - 1).toFloat())

        val widths = List(pageCount) { idx ->
            val distance = kotlin.math.abs(position - idx).coerceIn(0f, 1f)
            dotHeight + (maxWidth - dotHeight) * (1f - distance)
        }
        val totalW = widths.sum() + gap * (pageCount - 1)
        var x = (size.width - totalW) / 2f
        val y = (size.height - dotHeight) / 2f

        for (idx in 0 until pageCount) {
            val distance = kotlin.math.abs(position - idx).coerceIn(0f, 1f)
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
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(dimens.gapM))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                YourMoneyMonogram()
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                    Row(
                        modifier = Modifier
                            .background(colors.pillOtomatisBg, shapes.chip)
                            .padding(horizontal = dimens.gapM, vertical = dimens.gapXs),
                        horizontalArrangement = Arrangement.spacedBy(dimens.gapXs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YmIcon(YourMoneyIcons.Bell, tint = colors.pillOtomatisTeks, size = 16.dp)
                        Text("Otomatis", style = type.pillLabel, color = colors.pillOtomatisTeks)
                    }
                    Row(
                        modifier = Modifier
                            .background(colors.accentTonalFace, shapes.chip)
                            .padding(horizontal = dimens.gapM, vertical = dimens.gapXs),
                        horizontalArrangement = Arrangement.spacedBy(dimens.gapXs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YmIcon(YourMoneyIcons.Shield, tint = colors.accentLime, size = 16.dp)
                        Text("Terenkripsi", style = type.pillLabel, color = colors.accentLime)
                    }
                }
            }

            Spacer(Modifier.height(dimens.gapL))
            Text("Catatan keuangan pribadi", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapS))
            Text(
                "Transaksi bank dan e-wallet dicatat otomatis, pengeluaran tunai cepat dicatat, semua tersimpan terenkripsi di perangkat ini.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))

            if (restoredFromBackup) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.pillOtomatisBg, shapes.control)
                        .padding(dimens.cardPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
                ) {
                    YmIcon(YourMoneyIcons.Check, tint = colors.masuk, size = 20.dp)
                    Text(
                        "Data backup berhasil dipulihkan.",
                        style = type.rowTitle,
                        color = colors.masuk,
                    )
                }
                Spacer(Modifier.height(dimens.gapL))
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                FeaturePoint(YourMoneyIcons.Bell, "BCA, GoPay, OVO, dan ShopeePay otomatis")
                FeaturePoint(YourMoneyIcons.Shield, "100% lokal di perangkat tanpa akun atau cloud")
                FeaturePoint(YourMoneyIcons.ScaleBalance, "Catat tunai dan samakan saldo dengan cepat")
            }
        }

        Spacer(Modifier.height(dimens.gapM))
        PrimaryButton(text = if (restoredFromBackup) "Lanjut" else "Mulai", onClick = onStart)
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
                    text = "Pulihkan dari backup",
                    style = type.label.copy(fontWeight = FontWeight.W600),
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun FeaturePoint(
    icon: ImageVector,
    text: String,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(colors.card, YourMoneyTheme.shapes.controlCompact),
            contentAlignment = Alignment.Center,
        ) {
            YmIcon(icon, tint = colors.accentLime, size = 20.dp)
        }
        Text(
            text = text,
            style = YourMoneyTheme.typography.body,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PageAutoCapture(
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
    val notifAndAlarmGranted = readiness.postNotificationsGranted && readiness.exactAlarmGranted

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
            // Concise notification preview showing how local capture works.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card, shapes.card)
                    .padding(dimens.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                    Text("Contoh notifikasi masuk", style = type.caption, color = colors.textMuted)
                    Text("BCA · Pembayaran QRIS", style = type.rowTitle, color = colors.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .background(colors.pillOtomatisBg, shapes.chip)
                        .padding(horizontal = dimens.gapM, vertical = dimens.gapXs),
                ) {
                    Text("Otomatis", style = type.pillLabel, color = colors.pillOtomatisTeks)
                }
            }

            Spacer(Modifier.height(dimens.gapM))
            Text("Catat transaksi otomatis", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapXs))
            Text(
                "Membaca nominal, tujuan, dan waktu dari notifikasi bank/e-wallet. Data hanya disimpan di perangkat ini.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapM))

            CardGroup(bordered = false) {
                PermissionRow(
                    label = "Akses notifikasi",
                    granted = listenerGranted,
                    shape = shapes.cardTop,
                    onClick = onOpenListenerSettings,
                )
                RowDivider()
                PermissionRow(
                    label = if (readiness.postNotificationsGranted) "Alarm tepat waktu" else "Izin notifikasi & pengingat",
                    granted = notifAndAlarmGranted,
                    shape = androidx.compose.ui.graphics.RectangleShape,
                    onClick = if (!readiness.postNotificationsGranted) onOpenNotificationSettings else onOpenExactAlarmSettings,
                )
                RowDivider()
                PermissionRow(
                    label = "Baterai tidak dibatasi",
                    granted = readiness.batteryUnrestricted,
                    shape = shapes.cardBottom,
                    onClick = onOpenBatterySettings,
                )
            }

            Spacer(Modifier.height(dimens.gapS))
            Text(readiness.oemTip, style = type.caption, color = colors.textSecondary)
        }

        Spacer(Modifier.height(dimens.gapM))
        if (listenerGranted) {
            PrimaryButton(text = "Lanjut", onClick = onNext)
        } else {
            PrimaryButton(text = "Aktifkan akses notifikasi", onClick = onOpenListenerSettings)
            Spacer(Modifier.height(dimens.gapM))
            TonalButton(text = "Nanti saja", onClick = onNext)
        }
    }
}

@Composable
private fun PageSecurityPin(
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
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(dimens.gapM))
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(
                        if (pinConfigured) colors.accentTonalFace else colors.card,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(
                    if (pinConfigured) YourMoneyIcons.Check else YourMoneyIcons.Lock,
                    tint = if (pinConfigured) colors.accentLime else colors.textPrimary,
                    size = 28.dp,
                )
            }

            Spacer(Modifier.height(dimens.gapL))
            Text("Kunci dengan PIN", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapS))
            Text(
                "Database sudah terenkripsi otomatis. Tambahkan PIN 6 digit sebagai kunci tambahan saat membuka aplikasi.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))

            if (pinConfigured) {
                CardGroup(bordered = false) {
                    StatusLine("PIN 6 digit", true)
                    RowDivider()
                    StatusLine("3 pertanyaan pemulihan", true)
                }
            } else {
                CardGroup(bordered = false) {
                    InfoRow("PIN 6 digit", "Mendukung kunci otomatis dan sidik jari perangkat keras.")
                    RowDivider()
                    InfoRow("Pemulihan wajib", "Memasang PIN disertai 3 pertanyaan pemulihan agar tidak terkunci.")
                }
            }
        }

        Spacer(Modifier.height(dimens.gapM))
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
            Spacer(Modifier.height(dimens.gapM))
            TonalButton(text = "Nanti saja", onClick = onNext)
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
            Text("Atur saldo awal", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapS))
            Text(
                if (state.restoredFromBackup) {
                    "Data dari file backup sudah siap digunakan."
                } else {
                    "Opsional. Isi saldo saat ini agar perhitungan langsung sesuai, atau atur nanti di menu Dompet."
                },
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))

            if (state.restoredFromBackup) {
                CardGroup(bordered = false) {
                    StatusLine("Dompet dipulihkan (${state.wallets.size})", state.wallets.isNotEmpty())
                    RowDivider()
                    StatusLine("Kunci PIN", state.readiness.pinConfigured)
                }
            } else {
                CardGroup(bordered = false) {
                    state.wallets.forEachIndexed { idx, item ->
                        if (idx > 0) RowDivider()
                        val digits = state.saldoInputs[item.wallet.id].orEmpty()
                        val focusRequester = remember(item.wallet.id) { FocusRequester() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .rowPressable(shape = cardRowShape(idx, state.wallets.lastIndex)) {
                                    focusRequester.requestFocus()
                                }
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapXs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item.wallet.nama, style = type.rowTitle, color = colors.textPrimary)
                            Spacer(Modifier.width(dimens.gapM))
                            BasicTextField(
                                value = digits,
                                onValueChange = { onUpdateSaldo(item.wallet.id, it) },
                                singleLine = true,
                                textStyle = type.bodyMoney.copy(
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.End,
                                ),
                                cursorBrush = SolidColor(colors.accentLime),
                                visualTransformation = RupiahGroupingTransformation,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = if (idx < state.wallets.lastIndex) ImeAction.Next else ImeAction.Done,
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
                                    .focusRequester(focusRequester),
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
            state.finishing -> "Menyimpan…"
            state.hasAnyOpeningBalance && !state.restoredFromBackup -> "Simpan & mulai"
            else -> "Masuk ke Your Money"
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
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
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
private fun InfoRow(title: String, body: String) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    Column(
        modifier = Modifier.fillMaxWidth().padding(dimens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
    ) {
        Text(title, style = type.rowTitle, color = colors.textPrimary)
        Text(body, style = type.rowMeta, color = colors.textSecondary)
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
