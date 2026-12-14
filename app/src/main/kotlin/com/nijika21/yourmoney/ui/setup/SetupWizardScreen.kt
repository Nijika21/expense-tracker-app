package com.nijika21.yourmoney.ui.setup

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nijika21.yourmoney.data.security.RecoveryPair
import com.nijika21.yourmoney.domain.security.PinCrypto
import com.nijika21.yourmoney.domain.security.RecoveryMatcher
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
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
import com.nijika21.yourmoney.ui.security.PinDotsRow
import com.nijika21.yourmoney.ui.security.PinKeypad
import com.nijika21.yourmoney.ui.security.RecoveryQuestionsEditor
import com.nijika21.yourmoney.ui.security.YourMoneyMonogram
import com.nijika21.yourmoney.ui.security.buildRecoveryPairsIfValid
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/** 7-step first-run onboarding wizard obeying `docs/DESIGN.md`. */
@Composable
fun SetupWizardScreen(
    state: SetupWizardUiState,
    onRefreshReadiness: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onPinCreated: (String) -> Unit,
    onRecoverySaved: (List<RecoveryPair>) -> Unit,
    onUpdateSaldo: (String, String) -> Unit,
    onFinish: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshReadiness()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
    ) {
        StepProgressBar(currentStep = state.step, totalSteps = SetupWizardViewModel.TOTAL_STEPS)
        Spacer(Modifier.height(dimens.gapM))
        Text(
            text = "Langkah ${state.step} dari ${SetupWizardViewModel.TOTAL_STEPS}",
            style = type.caption.copy(fontWeight = FontWeight.W600),
            color = colors.accentLime,
        )
        Spacer(Modifier.height(dimens.gapS))

        when (state.step) {
            1 -> StepWelcome(onNext = onNext)
            2 -> StepCreatePin(onPinConfirmed = onPinCreated, onBack = onPrev)
            3 -> StepRecoveryQuestions(onSaved = onRecoverySaved, onBack = onPrev)
            4 -> StepNotificationAccess(
                granted = state.readiness.notificationListenerGranted,
                onOpenSettings = onOpenListenerSettings,
                onNext = onNext,
                onBack = onPrev,
            )
            5 -> StepPermissionsAndBattery(
                readiness = state.readiness,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                onOpenBatterySettings = onOpenBatterySettings,
                onNext = onNext,
                onBack = onPrev,
            )
            6 -> StepOpeningBalances(
                state = state,
                onUpdateSaldo = onUpdateSaldo,
                onNext = onNext,
                onBack = onPrev,
            )
            else -> StepSelfTest(
                readiness = state.readiness,
                finishing = state.finishing,
                errorText = state.errorText,
                onFinish = onFinish,
                onBack = onPrev,
            )
        }
    }
}

@Composable
private fun StepProgressBar(currentStep: Int, totalSteps: Int) {
    val colors = YourMoneyTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (i in 1..totalSteps) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .background(
                        if (i <= currentStep) colors.accentLime else colors.borderStrong,
                        CircleShape,
                    ),
            )
        }
    }
}

@Composable
private fun StepWelcome(onNext: () -> Unit) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(dimens.gapM))
        YourMoneyMonogram()
        Spacer(Modifier.height(dimens.gapL))
        Text("Catat uangmu tanpa ribet", style = type.screenTitle, color = colors.textPrimary)
        Spacer(Modifier.height(dimens.gapS))
        Text(
            "Semua data disimpan terenkripsi langsung di HP ini. Tanpa akun, tanpa cloud, tanpa iklan.",
            style = type.body,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(dimens.gapL))
        CardGroup(bordered = false) {
            InfoRow("Otomatis & Tunai", "Notifikasi bank/e-wallet dicatat otomatis, tunai lewat pengingat malam.")
            RowDivider()
            InfoRow("100% Lokal", "Data terkunci dan terenkripsi lokal di HP ini.")
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton(text = "Mulai pengaturan", onClick = onNext)
    }
}

@Composable
private fun StepCreatePin(
    onPinConfirmed: (String) -> Unit,
    onBack: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    var confirming by remember { mutableStateOf(false) }
    var firstPin by remember { mutableStateOf("") }
    var digits by remember { mutableStateOf("") }
    var weakWarning by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var shakeTick by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (confirming) "Ulangi PIN 6 angka" else "Buat PIN 6 angka",
            style = type.screenTitle,
            color = colors.textPrimary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(dimens.gapXs))
        Text(
            text = if (confirming && weakWarning) {
                "PIN mudah ditebak, tapi tetap bisa dipakai"
            } else {
                "Dipakai tiap kali membuka Your Money"
            },
            style = type.rowMeta,
            color = if (confirming && weakWarning) colors.warning else colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(dimens.gapL))
        PinDotsRow(filledCount = digits.length, shakeTick = shakeTick)
        Spacer(Modifier.height(dimens.gapM))
        Box(Modifier.heightIn(min = dimens.gapL), contentAlignment = Alignment.Center) {
            errorText?.let { Text(it, style = type.caption, color = colors.danger, textAlign = TextAlign.Center) }
        }
        Spacer(Modifier.weight(1f))
        PinKeypad(
            enabled = true,
            showBiometric = false,
            onDigit = { ch ->
                if (digits.length >= PinCrypto.PIN_LENGTH) return@PinKeypad
                val next = digits + ch
                digits = next
                errorText = null
                if (next.length == PinCrypto.PIN_LENGTH) {
                    if (!confirming) {
                        firstPin = next
                        weakWarning = PinCrypto.isWeakPin(next)
                        digits = ""
                        confirming = true
                    } else if (next == firstPin) {
                        onPinConfirmed(next)
                    } else {
                        digits = ""
                        errorText = "PIN tidak cocok, coba lagi."
                        shakeTick++
                    }
                }
            },
            onBackspace = { if (digits.isNotEmpty()) digits = digits.dropLast(1) },
            onBiometric = {},
        )
        Spacer(Modifier.height(dimens.gapM))
        TonalButton(
            text = if (confirming) "Ubah PIN pertama" else "Kembali",
            onClick = {
                if (confirming) {
                    confirming = false
                    digits = ""
                    errorText = null
                } else {
                    onBack()
                }
            },
        )
    }
}

@Composable
private fun StepRecoveryQuestions(
    onSaved: (List<RecoveryPair>) -> Unit,
    onBack: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val scrollState = rememberScrollState()
    val questions = remember {
        mutableStateListOf(
            RecoveryMatcher.DEFAULT_QUESTIONS[0],
            RecoveryMatcher.DEFAULT_QUESTIONS[1],
            RecoveryMatcher.DEFAULT_QUESTIONS[2],
        )
    }
    val answers = remember { mutableStateListOf("", "", "") }
    val validPairs = buildRecoveryPairsIfValid(questions, answers)

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(scrollState)) {
            Text("Pertanyaan pemulihan", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapXs))
            Text(
                "Satu-satunya jalur cadangan offline kalau kamu lupa PIN.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapM))
            RecoveryQuestionsEditor(
                questions = questions,
                answers = answers,
                onQuestionChange = { i, q -> questions[i] = q },
                onAnswerChange = { i, a -> answers[i] = a },
            )
            Spacer(Modifier.height(dimens.gapM))
        }
        Spacer(Modifier.height(dimens.gapM))
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
            TonalButton("Kembali", onClick = onBack, modifier = Modifier.weight(1f))
            PrimaryButton(
                text = "Lanjut",
                enabled = validPairs != null,
                onClick = { validPairs?.let(onSaved) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StepNotificationAccess(
    granted: Boolean,
    onOpenSettings: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(Modifier.fillMaxSize()) {
        Text("Catat transaksi otomatis", style = type.screenTitle, color = colors.textPrimary)
        Spacer(Modifier.height(dimens.gapS))
        Text(
            "Your Money membaca notifikasi dari BCA, GoPay, OVO, dan ShopeePay agar transaksi langsung masuk.",
            style = type.body,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(dimens.gapL))
        CardGroup(bordered = false) {
            InfoRow("Yang dibaca", "Nominal, nama tujuan, dan waktu dari notifikasi bank/e-wallet.")
            RowDivider()
            InfoRow("Ke mana datanya", "Tidak ke mana-mana. Semuanya disimpan di HP ini saja.")
        }
        Spacer(Modifier.height(dimens.gapM))
        if (granted) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.pillOtomatisBg, YourMoneyTheme.shapes.control)
                    .padding(dimens.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YmIcon(YourMoneyIcons.Check, tint = colors.masuk, size = 20.dp)
                Spacer(Modifier.width(dimens.gapM))
                Text("Akses notifikasi sudah aktif", style = type.rowTitle, color = colors.masuk)
            }
        }
        Spacer(Modifier.weight(1f))
        if (granted) {
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                TonalButton("Kembali", onClick = onBack, modifier = Modifier.weight(1f))
                PrimaryButton("Lanjut", onClick = onNext, modifier = Modifier.weight(1f))
            }
        } else {
            PrimaryButton(text = "Aktifkan akses notifikasi", onClick = onOpenSettings)
            Spacer(Modifier.height(dimens.gapM))
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                TonalButton("Kembali", onClick = onBack, modifier = Modifier.weight(1f))
                TonalButton("Lewati dulu", onClick = onNext, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StepPermissionsAndBattery(
    readiness: ReadinessStatus,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val scrollState = rememberScrollState()

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(scrollState)) {
            Text("Pengingat & baterai", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapS))
            Text(
                "Pastikan pengingat malam dan pencatat otomatis tidak dimatikan oleh sistem HP.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))
            PermissionChecklistCard(
                readiness = readiness,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                onOpenBatterySettings = onOpenBatterySettings,
            )
            Spacer(Modifier.height(dimens.gapM))
            Text(readiness.oemTip, style = type.caption, color = colors.textSecondary)
        }
        Spacer(Modifier.height(dimens.gapM))
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
            TonalButton("Kembali", onClick = onBack, modifier = Modifier.weight(1f))
            PrimaryButton("Lanjut", onClick = onNext, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun StepOpeningBalances(
    state: SetupWizardUiState,
    onUpdateSaldo: (String, String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val scrollState = rememberScrollState()

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(scrollState)) {
            Text("Saldo awal dompet", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapS))
            Text(
                "Opsional. Bisa diisi sekarang atau kapan saja lewat tab Dompet.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))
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
        Spacer(Modifier.height(dimens.gapM))
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
            TonalButton("Kembali", onClick = onBack, modifier = Modifier.weight(1f))
            PrimaryButton("Lanjut", onClick = onNext, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun StepSelfTest(
    readiness: ReadinessStatus,
    finishing: Boolean,
    errorText: String?,
    onFinish: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(Modifier.fillMaxSize()) {
        Text("Ringkasan kesiapan", style = type.screenTitle, color = colors.textPrimary)
        Spacer(Modifier.height(dimens.gapS))
        Text(
            "Status fitur utama di perangkatmu saat ini.",
            style = type.body,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(dimens.gapL))
        CardGroup(bordered = false) {
            StatusLine("Penyimpanan terenkripsi", true)
            RowDivider()
            StatusLine("Kunci PIN 6 angka", readiness.pinConfigured)
            RowDivider()
            StatusLine("Akses notifikasi", readiness.notificationListenerGranted)
            RowDivider()
            StatusLine("Alarm tepat waktu", readiness.exactAlarmGranted)
            RowDivider()
            StatusLine("Bebas optimasi baterai", readiness.batteryUnrestricted)
        }
        errorText?.let {
            Spacer(Modifier.height(dimens.gapM))
            Text(it, style = type.caption, color = colors.danger)
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton(
            text = if (finishing) "Menyimpan…" else "Mulai pakai Your Money",
            enabled = !finishing,
            onClick = onFinish,
        )
        Spacer(Modifier.height(dimens.gapM))
        TonalButton("Kembali", onClick = onBack)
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
        title = "Kesiapan izin",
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
            CollapsingLargeTitle("Kesiapan izin", collapseSource)
            Spacer(Modifier.height(dimens.gapL))

            SectionHeader("Notifikasi & latar belakang")
            Spacer(Modifier.height(dimens.gapS))
            PermissionChecklistCard(
                readiness = readiness,
                onOpenListenerSettings = onOpenListenerSettings,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                onOpenBatterySettings = onOpenBatterySettings,
            )
            Spacer(Modifier.height(dimens.gapM))
            Text(readiness.oemTip, style = type.caption, color = colors.textSecondary)
            Spacer(Modifier.height(dimens.gapXl))
        }
    }
}

@Composable
private fun PermissionChecklistCard(
    readiness: ReadinessStatus,
    onOpenListenerSettings: (() -> Unit)? = null,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    val rows = buildList {
        if (onOpenListenerSettings != null) {
            add(Triple("Akses notifikasi bank", readiness.notificationListenerGranted, onOpenListenerSettings))
        }
        add(Triple("Izin notifikasi", readiness.postNotificationsGranted, onOpenNotificationSettings))
        add(Triple("Alarm tepat waktu", readiness.exactAlarmGranted, onOpenExactAlarmSettings))
        add(Triple("Akses penggunaan aplikasi", readiness.usageAccessGranted, onOpenUsageAccessSettings))
        add(Triple("Bebas optimasi baterai", readiness.batteryUnrestricted, onOpenBatterySettings))
    }
    CardGroup(bordered = false) {
        rows.forEachIndexed { idx, (label, ok, action) ->
            if (idx > 0) RowDivider()
            PermissionRow(label, ok, cardRowShape(idx, rows.lastIndex), action)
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
