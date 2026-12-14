package com.nijika21.yourmoney.ui.security

import android.os.CancellationSignal
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.nijika21.yourmoney.platform.biometric.HardwareBiometricAuth
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/** Single-entry PIN gate screen (`09 · Kunci PIN`). */
@Composable
fun PinGateScreen(
    state: PinGateUiState,
    deepLinkSubtitle: String?,
    biometricAuth: HardwareBiometricAuth,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onBiometricSuccess: () -> Unit,
    onForgotPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val context = LocalContext.current

    var activeSignal by remember { mutableStateOf<CancellationSignal?>(null) }

    fun cancelBiometric() {
        activeSignal?.cancel()
        activeSignal = null
    }

    fun launchBiometric() {
        if (!state.ready || !state.biometricEnabled || !state.biometricAvailable || state.lockoutRemainingSeconds > 0L) return
        cancelBiometric()
        activeSignal = biometricAuth.authenticate(
            activityContext = context,
            onSuccess = {
                activeSignal = null
                onBiometricSuccess()
            },
            onCancelOrError = { activeSignal = null },
        )
    }

    DisposableEffect(Unit) {
        onDispose { cancelBiometric() }
    }

    val lockedOut = state.lockoutRemainingSeconds > 0L
    LaunchedEffect(state.ready, state.biometricEnabled, state.biometricAvailable, lockedOut) {
        if (state.ready && state.biometricEnabled && state.biometricAvailable && !lockedOut) {
            launchBiometric()
        } else if (lockedOut) {
            cancelBiometric()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val minContentHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = minContentHeight)
                .padding(horizontal = dimens.screenPadding, vertical = dimens.gapL),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        Spacer(Modifier.height(dimens.gapXl))
        YourMoneyMonogram()
        Spacer(Modifier.height(dimens.gapL))

        Text(
            text = "Masukkan PIN",
            style = type.screenTitle,
            color = colors.textPrimary,
        )

        if (!deepLinkSubtitle.isNullOrBlank()) {
            Spacer(Modifier.height(dimens.gapS))
            Text(
                text = deepLinkSubtitle,
                style = type.rowMeta,
                color = colors.accentLime,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(dimens.gapL))

        PinDotsRow(
            filledCount = state.enteredDigits.length,
            shakeTick = state.shakeTick,
        )

        Spacer(Modifier.height(dimens.gapM))

        val statusMessage = when {
            lockedOut ->
                "Terlalu banyak percobaan. Coba lagi dalam ${formatCountdown(state.lockoutRemainingSeconds)}."
            state.errorText != null -> state.errorText
            else -> ""
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = dimens.gapL),
            contentAlignment = Alignment.Center,
        ) {
            if (statusMessage.isNotEmpty()) {
                Text(
                    text = statusMessage,
                    style = type.caption.copy(fontWeight = FontWeight.W600),
                    color = if (lockedOut) colors.warning else colors.danger,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Spacer(Modifier.weight(1f))

        PinKeypad(
            enabled = !lockedOut,
            showBiometric = state.biometricEnabled && state.biometricAvailable,
            onDigit = onDigit,
            onBackspace = onBackspace,
            onBiometric = ::launchBiometric,
        )

        Spacer(Modifier.height(dimens.gapM))

        Box(
            modifier = Modifier
                .heightIn(min = dimens.touchTarget)
                .pressable(shape = YourMoneyTheme.shapes.controlCompact) {
                    cancelBiometric()
                    onForgotPin()
                }
                .padding(horizontal = dimens.cardPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Lupa PIN",
                style = type.label.copy(fontWeight = FontWeight.W600),
                color = colors.textSecondary,
            )
        }
        }
    }
}
