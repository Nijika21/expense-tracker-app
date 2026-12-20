package com.nijika21.yourmoney.ui.security

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.data.security.RecoveryPair
import com.nijika21.yourmoney.data.security.VerifyPinResult
import com.nijika21.yourmoney.domain.security.PinCrypto
import com.nijika21.yourmoney.domain.security.RecoveryMatcher
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val StringListSaver = listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { it.toMutableStateList() },
)

/** Change PIN (verifies current PIN first) or Reset PIN (after recovery verification). */
@Composable
fun ChangeOrResetPinScreen(
    requireCurrentPin: Boolean,
    onVerifyCurrentPin: suspend (String) -> VerifyPinResult,
    onCommitNewPin: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    lockoutRemainingSeconds: Long = 0L,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(if (requireCurrentPin) 0 else 1) }
    var digits by remember { mutableStateOf("") }
    var firstNewPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var weakWarning by remember { mutableStateOf(false) }
    var shakeTick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val lockedOut = step == 0 && lockoutRemainingSeconds > 0L

    LaunchedEffect(lockedOut) {
        if (lockedOut) {
            digits = ""
            errorText = null
        }
    }

    val heading = when (step) {
        0 -> "PIN saat ini"
        1 -> "Buat PIN baru"
        else -> "Ulangi PIN baru"
    }

    fun handleDigit(ch: Char) {
        if (busy || lockedOut || digits.length >= PinCrypto.PIN_LENGTH) return
        val next = digits + ch
        digits = next
        errorText = null
        if (next.length < PinCrypto.PIN_LENGTH) return

        when (step) {
            0 -> {
                busy = true
                scope.launch {
                    val res = onVerifyCurrentPin(next)
                    busy = false
                    digits = ""
                    when (res) {
                        VerifyPinResult.Success -> step = 1
                        is VerifyPinResult.Wrong -> {
                            errorText = "PIN saat ini salah. Tersisa ${res.attemptsRemainingBeforeLockout} percobaan."
                            shakeTick++
                        }
                        is VerifyPinResult.LockedOut -> {
                            errorText = "Terlalu banyak percobaan. Coba lagi dalam ${formatCountdown(res.remainingSeconds)}."
                            shakeTick++
                        }
                    }
                }
            }

            1 -> {
                busy = true
                scope.launch {
                    delay(120L)
                    firstNewPin = next
                    weakWarning = PinCrypto.isWeakPin(next)
                    digits = ""
                    step = 2
                    busy = false
                }
            }

            else -> {
                if (next == firstNewPin) {
                    busy = true
                    onCommitNewPin(next)
                } else {
                    digits = ""
                    errorText = "PIN tidak cocok. Coba lagi."
                    shakeTick++
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(dimens.touchTarget)
                    .semantics { contentDescription = "Kembali" }
                    .pressable(shape = YourMoneyTheme.shapes.controlCompact, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(YourMoneyIcons.ArrowBack, tint = colors.textPrimary, size = 24.dp)
            }
        }
        Spacer(Modifier.height(dimens.gapL))
        Text(heading, style = type.screenTitle, color = colors.textPrimary)
        Spacer(Modifier.height(dimens.gapS))
        Text(
            text = when (step) {
                0 -> "Masukkan PIN saat ini untuk melanjutkan"
                1 -> "Buat PIN 6 digit untuk membuka aplikasi"
                else -> if (weakWarning) "PIN ini mudah ditebak, tapi tetap bisa dipakai." else "Masukkan kembali PIN 6 digit yang sama"
            },
            style = type.rowMeta,
            color = if (weakWarning && step == 2) colors.warning else colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(dimens.gapL))
        PinDotsRow(filledCount = digits.length, shakeTick = shakeTick)
        Spacer(Modifier.height(dimens.gapM))
        Box(Modifier.heightIn(min = dimens.gapL), contentAlignment = Alignment.Center) {
            val statusMessage = if (lockedOut) {
                "Terkunci. Coba lagi dalam ${formatCountdown(lockoutRemainingSeconds)}."
            } else {
                errorText
            }
            statusMessage?.let {
                Text(it, style = type.caption, color = colors.danger, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.weight(1f))
        PinKeypad(
            enabled = !busy && !lockedOut,
            showBiometric = false,
            onDigit = ::handleDigit,
            onBackspace = { if (!busy && !lockedOut && digits.isNotEmpty()) digits = digits.dropLast(1) },
            onBiometric = {},
        )
        Spacer(Modifier.height(dimens.gapM))
    }
}

/**
 * Atomic 2-step PIN + 3 Recovery Questions setup flow used by Get Started Page 3,
 * Lainnya -> Pasang PIN, and QuickPinMigration. Canceling before completion discards draft PIN.
 */
@Composable
fun SetupPinWithRecoveryScreen(
    onComplete: (String, List<RecoveryPair>) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "Buat PIN 6 digit untuk mengunci aplikasi.",
    skipLabel: String? = null,
    onSkip: (() -> Unit)? = null,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val scope = rememberCoroutineScope()

    var step by rememberSaveable { mutableIntStateOf(0) }
    var digits by remember { mutableStateOf("") }
    var firstPin by rememberSaveable { mutableStateOf("") }
    var confirmedPin by rememberSaveable { mutableStateOf("") }
    var weakWarning by rememberSaveable { mutableStateOf(false) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }
    var shakeTick by remember { mutableIntStateOf(0) }
    var transitioning by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val questions = rememberSaveable(saver = StringListSaver) {
        mutableStateListOf(
            RecoveryMatcher.DEFAULT_QUESTIONS[0],
            RecoveryMatcher.DEFAULT_QUESTIONS[1],
            RecoveryMatcher.DEFAULT_QUESTIONS[2],
        )
    }
    val answers = rememberSaveable(saver = StringListSaver) { mutableStateListOf("", "", "") }

    BackHandler(enabled = !saving) {
        when (step) {
            2 -> step = 0
            1 -> {
                digits = ""
                step = 0
            }
            else -> onCancel()
        }
    }

    if (step < 2) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(dimens.touchTarget)
                        .semantics { contentDescription = "Kembali" }
                        .pressable(shape = YourMoneyTheme.shapes.controlCompact) {
                            if (step == 1) {
                                digits = ""
                                step = 0
                            } else {
                                onCancel()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    YmIcon(YourMoneyIcons.ArrowBack, tint = colors.textPrimary, size = 24.dp)
                }
            }
            Spacer(Modifier.height(dimens.gapM))
            YourMoneyMonogram()
            Spacer(Modifier.height(dimens.gapM))
            Text("Langkah 1 dari 2", style = type.caption.copy(fontWeight = FontWeight.W600), color = colors.accentLime)
            Spacer(Modifier.height(dimens.gapXs))
            Text(
                if (step == 0) "Buat PIN 6 digit" else "Ulangi PIN",
                style = type.screenTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(dimens.gapS))
            Text(
                text = if (step == 1 && weakWarning) {
                    "PIN ini mudah ditebak, tapi tetap bisa dipakai."
                } else {
                    subtitle
                },
                style = type.rowMeta,
                color = if (step == 1 && weakWarning) colors.warning else colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(dimens.gapL))
            PinDotsRow(filledCount = digits.length, shakeTick = shakeTick)
            Spacer(Modifier.height(dimens.gapM))
            Box(Modifier.heightIn(min = dimens.gapL), contentAlignment = Alignment.Center) {
                errorText?.let { Text(it, style = type.caption, color = colors.danger) }
            }
            Spacer(Modifier.weight(1f))
            PinKeypad(
                enabled = !transitioning,
                showBiometric = false,
                onDigit = { ch ->
                    if (transitioning || digits.length >= PinCrypto.PIN_LENGTH) return@PinKeypad
                    val next = digits + ch
                    digits = next
                    errorText = null
                    if (next.length == PinCrypto.PIN_LENGTH) {
                        if (step == 0) {
                            transitioning = true
                            scope.launch {
                                delay(120L)
                                firstPin = next
                                weakWarning = PinCrypto.isWeakPin(next)
                                digits = ""
                                step = 1
                                transitioning = false
                            }
                        } else if (next == firstPin) {
                            transitioning = true
                            scope.launch {
                                delay(120L)
                                confirmedPin = next
                                digits = ""
                                step = 2
                                transitioning = false
                            }
                        } else {
                            digits = ""
                            errorText = "PIN tidak cocok. Coba lagi."
                            shakeTick++
                        }
                    }
                },
                onBackspace = { if (!transitioning && digits.isNotEmpty()) digits = digits.dropLast(1) },
                onBiometric = {},
            )
            if (skipLabel != null && onSkip != null && step == 0) {
                Spacer(Modifier.height(dimens.gapM))
                TonalButton(text = skipLabel, onClick = onSkip)
            }
        }
    } else {
        val scrollState = rememberScrollState()
        val validPairs = buildRecoveryPairsIfValid(questions, answers)
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(dimens.touchTarget)
                        .semantics { contentDescription = "Kembali" }
                        .pressable(shape = YourMoneyTheme.shapes.controlCompact) { step = 0 },
                    contentAlignment = Alignment.Center,
                ) {
                    YmIcon(YourMoneyIcons.ArrowBack, tint = colors.textPrimary, size = 24.dp)
                }
            }
            Spacer(Modifier.height(dimens.gapS))
            Text("Langkah 2 dari 2", style = type.caption.copy(fontWeight = FontWeight.W600), color = colors.accentLime)
            Spacer(Modifier.height(dimens.gapXs))
            Text("Pertanyaan pemulihan", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapS))
            Text(
                "Digunakan untuk memulihkan akses jika lupa PIN.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))
            RecoveryQuestionsEditor(
                questions = questions,
                answers = answers,
                onQuestionChange = { i, q -> questions[i] = q },
                onAnswerChange = { i, a -> answers[i] = a },
            )
            Spacer(Modifier.height(dimens.gapL))
            PrimaryButton(
                text = if (saving) "Menyimpan…" else "Simpan PIN & pemulihan",
                enabled = validPairs != null && !saving,
                onClick = {
                    val pairs = validPairs ?: return@PrimaryButton
                    saving = true
                    onComplete(confirmedPin, pairs)
                },
            )
            Spacer(Modifier.height(dimens.gapXl))
        }
    }
}

/** Disable PIN flow: verifies current PIN first, then confirms removing PIN and recovery questions. */
@Composable
fun DisablePinScreen(
    onVerifyCurrentPin: suspend (String) -> VerifyPinResult,
    onConfirmDisable: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    lockoutRemainingSeconds: Long = 0L,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val scope = rememberCoroutineScope()

    var digits by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var shakeTick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    val lockedOut = lockoutRemainingSeconds > 0L

    LaunchedEffect(lockedOut) {
        if (lockedOut) {
            digits = ""
            errorText = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(dimens.touchTarget)
                    .semantics { contentDescription = "Kembali" }
                    .pressable(shape = shapes.controlCompact, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(YourMoneyIcons.ArrowBack, tint = colors.textPrimary, size = 24.dp)
            }
        }
        Spacer(Modifier.height(dimens.gapL))
        Text("Matikan kunci PIN", style = type.screenTitle, color = colors.textPrimary)
        Spacer(Modifier.height(dimens.gapS))
        Text(
            "Masukkan PIN saat ini untuk mematikan kunci aplikasi",
            style = type.rowMeta,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(dimens.gapL))
        PinDotsRow(filledCount = digits.length, shakeTick = shakeTick)
        Spacer(Modifier.height(dimens.gapM))
        Box(Modifier.heightIn(min = dimens.gapL), contentAlignment = Alignment.Center) {
            val statusMessage = if (lockedOut) {
                "Terkunci. Coba lagi dalam ${formatCountdown(lockoutRemainingSeconds)}."
            } else {
                errorText
            }
            statusMessage?.let {
                Text(it, style = type.caption, color = colors.danger, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.weight(1f))
        PinKeypad(
            enabled = !busy && !lockedOut,
            showBiometric = false,
            onDigit = { ch ->
                if (busy || lockedOut || digits.length >= PinCrypto.PIN_LENGTH) return@PinKeypad
                val next = digits + ch
                digits = next
                errorText = null
                if (next.length == PinCrypto.PIN_LENGTH) {
                    busy = true
                    scope.launch {
                        val res = onVerifyCurrentPin(next)
                        busy = false
                        digits = ""
                        when (res) {
                            VerifyPinResult.Success -> showConfirm = true
                            is VerifyPinResult.Wrong -> {
                                errorText = "PIN salah. Tersisa ${res.attemptsRemainingBeforeLockout} percobaan."
                                shakeTick++
                            }
                            is VerifyPinResult.LockedOut -> {
                                errorText = "Terlalu banyak percobaan. Coba lagi dalam ${formatCountdown(res.remainingSeconds)}."
                                shakeTick++
                            }
                        }
                    }
                }
            },
            onBackspace = { if (!busy && !lockedOut && digits.isNotEmpty()) digits = digits.dropLast(1) },
            onBiometric = {},
        )
        Spacer(Modifier.height(dimens.gapM))
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            containerColor = colors.surface,
            shape = shapes.dialog,
            title = { Text("Matikan kunci PIN?", style = type.screenTitle, color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    Text(
                        "Aplikasi akan langsung terbuka tanpa PIN dan pertanyaan pemulihan akan dihapus.",
                        style = type.body,
                        color = colors.textSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                        TonalButton(
                            text = "Batal",
                            shape = shapes.controlCompact,
                            onClick = { showConfirm = false },
                            modifier = Modifier.weight(1f),
                        )
                        DangerButton(
                            text = "Matikan",
                            shape = shapes.controlCompact,
                            onClick = {
                                showConfirm = false
                                onConfirmDisable()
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

/** Recovery verification screen (`Lupa PIN`) with 3 fuzzy-matched answers and emergency data wipe. */
@Composable
fun RecoveryVerifyScreen(
    state: RecoveryVerifyUiState,
    onAnswerChange: (Int, String) -> Unit,
    onSubmit: () -> Unit,
    onEmergencyWipe: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)
    var showWipeStep1 by remember { mutableStateOf(false) }
    var wipeConfirmText by remember { mutableStateOf("") }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Pulihkan PIN",
        onBack = onBack,
        modifier = modifier,
    ) { topInset ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding),
        ) {
            Spacer(Modifier.height(topInset))
            CollapsingLargeTitle("Pulihkan PIN", collapseSource)
            Spacer(Modifier.height(dimens.gapS))
            Text(
                "Jawab 3 pertanyaan pemulihan yang tersimpan.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))

            if (state.questions.size == 3) {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    state.questions.forEachIndexed { idx, q ->
                        CardGroup(bordered = false) {
                            Column(Modifier.padding(dimens.cardPadding)) {
                                Text("Pertanyaan ${idx + 1}", style = type.caption, color = colors.textSecondary)
                                Spacer(Modifier.height(dimens.gapXs))
                                Text(q, style = type.rowTitle, color = colors.textPrimary)
                            }
                            RowDivider()
                            BasicTextField(
                                value = state.answers[idx],
                                onValueChange = { onAnswerChange(idx, it) },
                                singleLine = true,
                                textStyle = type.body.copy(color = colors.textPrimary),
                                cursorBrush = SolidColor(colors.accentLime),
                                keyboardOptions = KeyboardOptions(
                                    imeAction = if (idx < 2) ImeAction.Next else ImeAction.Done,
                                ),
                                decorationBox = { inner ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = dimens.touchTarget)
                                            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (state.answers[idx].isEmpty()) {
                                            Text("Masukkan jawaban", style = type.body, color = colors.textMuted)
                                        }
                                        inner()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(dimens.gapM))

            if (state.lockoutRemainingSeconds > 0L) {
                Text(
                    "Terlalu banyak percobaan. Coba lagi dalam ${formatCountdown(state.lockoutRemainingSeconds)}.",
                    style = type.caption.copy(fontWeight = FontWeight.W600),
                    color = colors.warning,
                )
                Spacer(Modifier.height(dimens.gapM))
            } else if (state.errorText != null) {
                Text(
                    state.errorText,
                    style = type.caption.copy(fontWeight = FontWeight.W600),
                    color = colors.danger,
                )
                Spacer(Modifier.height(dimens.gapM))
            }

            PrimaryButton(
                text = if (state.verifying) "Memeriksa…" else "Verifikasi",
                enabled = !state.verifying && state.lockoutRemainingSeconds == 0L && state.questions.size == 3,
                onClick = onSubmit,
            )

            Spacer(Modifier.height(dimens.gapL))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = dimens.touchTarget)
                    .pressable(shape = shapes.controlCompact) {
                        wipeConfirmText = ""
                        showWipeStep1 = true
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Lupa jawaban? Hapus semua data",
                    style = type.label.copy(fontWeight = FontWeight.W600),
                    color = colors.danger,
                )
            }
            Spacer(Modifier.height(dimens.gapXl))
        }
    }

    if (showWipeStep1) {
        val canReset = wipeConfirmText.trim() == "HAPUS" && !state.wiping
        AlertDialog(
            onDismissRequest = { if (!state.wiping) showWipeStep1 = false },
            containerColor = colors.surface,
            shape = shapes.dialog,
            title = {
                Text("Hapus semua data?", style = type.screenTitle, color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    Text(
                        "Semua dompet, transaksi, dan PIN di perangkat ini akan dihapus permanen. Ketik HAPUS untuk melanjutkan.",
                        style = type.body,
                        color = colors.textSecondary,
                    )
                    BasicTextField(
                        value = wipeConfirmText,
                        onValueChange = { wipeConfirmText = it.uppercase() },
                        singleLine = true,
                        textStyle = type.rowTitle.copy(color = colors.danger),
                        cursorBrush = SolidColor(colors.danger),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Done,
                        ),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = dimens.touchTarget)
                                    .background(colors.card, shapes.controlCompact)
                                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (wipeConfirmText.isEmpty()) {
                                    Text("Ketik HAPUS", style = type.body, color = colors.textMuted)
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                        TonalButton(
                            text = "Batal",
                            enabled = !state.wiping,
                            shape = shapes.controlCompact,
                            onClick = { showWipeStep1 = false },
                            modifier = Modifier.weight(1f),
                        )
                        DangerButton(
                            text = if (state.wiping) "Menghapus…" else "Hapus semua",
                            enabled = canReset,
                            shape = shapes.controlCompact,
                            onClick = {
                                if (canReset) {
                                    showWipeStep1 = false
                                    onEmergencyWipe()
                                }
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

/** Edit 3 recovery questions from Pengaturan, gated behind current PIN verification. */
@Composable
fun EditRecoveryQuestionsScreen(
    initialQuestions: List<String>,
    onVerifyCurrentPin: suspend (String) -> VerifyPinResult,
    onSave: (List<RecoveryPair>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    lockoutRemainingSeconds: Long = 0L,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val scope = rememberCoroutineScope()

    var pinVerified by rememberSaveable { mutableStateOf(false) }
    var pinDigits by remember { mutableStateOf("") }
    var pinError by rememberSaveable { mutableStateOf<String?>(null) }
    var pinShake by remember { mutableIntStateOf(0) }
    var pinBusy by remember { mutableStateOf(false) }
    val lockedOut = lockoutRemainingSeconds > 0L

    LaunchedEffect(lockedOut) {
        if (lockedOut) {
            pinDigits = ""
            pinError = null
        }
    }

    if (!pinVerified) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(dimens.touchTarget)
                        .semantics { contentDescription = "Kembali" }
                        .pressable(shape = YourMoneyTheme.shapes.controlCompact, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    YmIcon(YourMoneyIcons.ArrowBack, tint = colors.textPrimary, size = 24.dp)
                }
            }
            Spacer(Modifier.height(dimens.gapL))
            Text("Konfirmasi PIN", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapS))
            Text(
                "Masukkan PIN saat ini untuk mengubah pertanyaan pemulihan",
                style = type.rowMeta,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(dimens.gapL))
            PinDotsRow(filledCount = pinDigits.length, shakeTick = pinShake)
            Spacer(Modifier.height(dimens.gapM))
            Box(Modifier.heightIn(min = dimens.gapL), contentAlignment = Alignment.Center) {
                val statusMessage = if (lockedOut) {
                    "Terkunci. Coba lagi dalam ${formatCountdown(lockoutRemainingSeconds)}."
                } else {
                    pinError
                }
                statusMessage?.let {
                    Text(it, style = type.caption, color = colors.danger, textAlign = TextAlign.Center)
                }
            }
            Spacer(Modifier.weight(1f))
            PinKeypad(
                enabled = !pinBusy && !lockedOut,
                showBiometric = false,
                onDigit = { ch ->
                    if (pinBusy || lockedOut || pinDigits.length >= PinCrypto.PIN_LENGTH) return@PinKeypad
                    val next = pinDigits + ch
                    pinDigits = next
                    pinError = null
                    if (next.length == PinCrypto.PIN_LENGTH) {
                        pinBusy = true
                        scope.launch {
                            val res = onVerifyCurrentPin(next)
                            pinBusy = false
                            pinDigits = ""
                            when (res) {
                                VerifyPinResult.Success -> pinVerified = true
                                is VerifyPinResult.Wrong -> {
                                    pinError = "PIN salah. Tersisa ${res.attemptsRemainingBeforeLockout} percobaan."
                                    pinShake++
                                }
                                is VerifyPinResult.LockedOut -> {
                                    pinError = "Terlalu banyak percobaan. Coba lagi dalam ${formatCountdown(res.remainingSeconds)}."
                                    pinShake++
                                }
                            }
                        }
                    }
                },
                onBackspace = { if (!pinBusy && !lockedOut && pinDigits.isNotEmpty()) pinDigits = pinDigits.dropLast(1) },
                onBiometric = {},
            )
            Spacer(Modifier.height(dimens.gapM))
        }
        return
    }

    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)
    var saving by remember { mutableStateOf(false) }

    val questions = rememberSaveable(initialQuestions, saver = StringListSaver) {
        mutableStateListOf(
            initialQuestions.getOrElse(0) { RecoveryMatcher.DEFAULT_QUESTIONS[0] },
            initialQuestions.getOrElse(1) { RecoveryMatcher.DEFAULT_QUESTIONS[1] },
            initialQuestions.getOrElse(2) { RecoveryMatcher.DEFAULT_QUESTIONS[2] },
        )
    }
    val answers = rememberSaveable(saver = StringListSaver) { mutableStateListOf("", "", "") }
    val validPairs = buildRecoveryPairsIfValid(questions, answers)

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Pertanyaan pemulihan",
        onBack = onBack,
        modifier = modifier,
    ) { topInset ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding),
        ) {
            Spacer(Modifier.height(topInset))
            CollapsingLargeTitle("Pertanyaan pemulihan", collapseSource)
            Spacer(Modifier.height(dimens.gapS))
            Text(
                "Digunakan untuk memulihkan akses jika lupa PIN. Disimpan terenkripsi di perangkat ini.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapL))

            RecoveryQuestionsEditor(
                questions = questions,
                answers = answers,
                onQuestionChange = { i, q -> questions[i] = q },
                onAnswerChange = { i, a -> answers[i] = a },
            )

            Spacer(Modifier.height(dimens.gapL))
            PrimaryButton(
                text = if (saving) "Menyimpan…" else "Simpan pertanyaan",
                enabled = validPairs != null && !saving,
                onClick = {
                    val pairs = validPairs ?: return@PrimaryButton
                    saving = true
                    onSave(pairs)
                },
            )
            Spacer(Modifier.height(dimens.gapXl))
        }
    }
}

/** 2-step quick security setup for existing Alpha users upgrading without losing data. */
@Composable
fun QuickPinMigrationScreen(
    onComplete: (String, List<RecoveryPair>) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SetupPinWithRecoveryScreen(
        onComplete = onComplete,
        onCancel = onSkip,
        subtitle = "Buat PIN 6 digit untuk mengunci aplikasi. Data transaksi sebelumnya tetap tersimpan.",
        skipLabel = "Nanti saja",
        onSkip = onSkip,
        modifier = modifier,
    )
}
