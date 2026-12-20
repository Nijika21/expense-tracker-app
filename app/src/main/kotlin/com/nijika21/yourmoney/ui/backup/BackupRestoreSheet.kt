package com.nijika21.yourmoney.ui.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.backup.BackupCrypto
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreSheetHost(
    state: BackupUiState,
    defaultFileName: String,
    onSuppressNextLock: () -> Unit,
    onPassphraseChange: (String) -> Unit,
    onConfirmPassphraseChange: (String) -> Unit,
    onExportUriPicked: (Uri) -> Unit,
    onRestoreUriPicked: (Uri) -> Unit,
    onDecryptPreview: () -> Unit,
    onConfirmRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Hoist SAF launchers above the mode guard so ActivityResult registration stays stable.
    val createDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) onExportUriPicked(uri) }

    val openDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onRestoreUriPicked(uri) }

    if (state.mode == BackupSheetMode.CLOSED) return

    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val focusManager = LocalFocusManager.current
    val latestBusy by rememberUpdatedState(state.busy)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> !(target == SheetValue.Hidden && latestBusy) },
    )

    ModalBottomSheet(
        onDismissRequest = { if (!state.busy) onDismiss() },
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.cardPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            val title = if (state.mode == BackupSheetMode.EXPORT) "Backup terenkripsi" else "Pulihkan dari backup"
            Text(title, style = type.screenTitle, color = colors.textPrimary)

            if (state.successText != null) {
                Text(
                    text = state.successText,
                    style = type.body.copy(fontWeight = FontWeight.W600),
                    color = colors.masuk,
                )
                PrimaryButton(
                    text = "Selesai",
                    shape = shapes.controlCompact,
                    onClick = onDismiss,
                )
            } else if (state.mode == BackupSheetMode.EXPORT) {
                Text(
                    "File .ymbackup akan dienkripsi dengan kata sandi ini. Simpan kata sandi untuk memulihkan data di perangkat lain.",
                    style = type.body,
                    color = colors.textSecondary,
                )
                PassphraseField(
                    value = state.passphrase,
                    placeholder = "Kata sandi (min. ${BackupCrypto.MIN_PASSPHRASE_LENGTH} karakter)",
                    imeAction = ImeAction.Next,
                    onValueChange = onPassphraseChange,
                )
                if (state.passphrase.isNotEmpty() && state.passphrase.length < BackupCrypto.MIN_PASSPHRASE_LENGTH) {
                    Text(
                        "Kata sandi minimal ${BackupCrypto.MIN_PASSPHRASE_LENGTH} karakter.",
                        style = type.caption,
                        color = colors.warning,
                    )
                }
                PassphraseField(
                    value = state.confirmPassphrase,
                    placeholder = "Ulangi kata sandi",
                    imeAction = ImeAction.Done,
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (state.canPickExportDestination) {
                                onSuppressNextLock()
                                createDocLauncher.launch(defaultFileName)
                            } else {
                                focusManager.clearFocus()
                            }
                        },
                    ),
                    onValueChange = onConfirmPassphraseChange,
                )
                if (state.confirmPassphrase.isNotEmpty() && state.passphrase != state.confirmPassphrase) {
                    Text("Kata sandi tidak cocok.", style = type.caption, color = colors.danger)
                }
                state.errorText?.let { Text(it, style = type.caption, color = colors.danger) }
                PrimaryButton(
                    text = if (state.busy) "Mengenkripsi…" else "Simpan backup",
                    enabled = state.canPickExportDestination,
                    shape = shapes.controlCompact,
                    onClick = {
                        onSuppressNextLock()
                        createDocLauncher.launch(defaultFileName)
                    },
                )
            } else {
                Text(
                    "Pilih file .ymbackup dan masukkan kata sandi untuk memeriksa isi backup.",
                    style = type.body,
                    color = colors.textSecondary,
                )
                if (state.selectedRestoreUri == null) {
                    PrimaryButton(
                        text = "Pilih file .ymbackup",
                        shape = shapes.controlCompact,
                        onClick = {
                            onSuppressNextLock()
                            openDocLauncher.launch(arrayOf("*/*"))
                        },
                    )
                } else {
                    TonalButton(
                        text = "Ganti file backup",
                        shape = shapes.controlCompact,
                        onClick = {
                            onSuppressNextLock()
                            openDocLauncher.launch(arrayOf("*/*"))
                        },
                    )
                }
                if (state.selectedRestoreUri != null) {
                    state.selectedFileName?.let { fileName ->
                        Text(
                            text = "File: $fileName",
                            style = type.caption,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    PassphraseField(
                        value = state.passphrase,
                        placeholder = "Masukkan kata sandi",
                        imeAction = ImeAction.Done,
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (state.canDecryptRestore) {
                                    onDecryptPreview()
                                } else {
                                    focusManager.clearFocus()
                                }
                            },
                        ),
                        onValueChange = onPassphraseChange,
                    )
                    if (state.previewSummary == null) {
                        PrimaryButton(
                            text = if (state.busy) "Memeriksa…" else "Periksa isi backup",
                            enabled = state.canDecryptRestore,
                            shape = shapes.controlCompact,
                            onClick = onDecryptPreview,
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.card, shapes.controlCompact)
                                .padding(dimens.cardPadding),
                            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                        ) {
                            Text("Siap dipulihkan", style = type.caption, color = colors.masuk)
                            Text(state.previewSummary, style = type.rowTitle, color = colors.textPrimary)
                            Text(
                                "Data dompet dan transaksi saat ini akan diganti dengan isi backup.",
                                style = type.caption,
                                color = colors.textSecondary,
                            )
                        }
                        DangerButton(
                            text = if (state.busy) "Memulihkan…" else "Pulihkan",
                            enabled = !state.busy,
                            shape = shapes.controlCompact,
                            onClick = onConfirmRestore,
                        )
                    }
                }
                state.errorText?.let { Text(it, style = type.caption, color = colors.danger) }
            }

            Spacer(Modifier.height(dimens.gapM))
        }
    }
}

@Composable
private fun PassphraseField(
    value: String,
    placeholder: String,
    imeAction: ImeAction,
    onValueChange: (String) -> Unit,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    var passwordVisible by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.touchTarget)
            .background(colors.card, shapes.controlCompact)
            .padding(start = dimens.cardPadding, end = dimens.gapXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = imeAction,
            ),
            keyboardActions = keyboardActions,
            textStyle = type.body.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accentLime),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = dimens.gapM),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = type.body, color = colors.textMuted)
                    }
                    inner()
                }
            },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(dimens.gapXs))
        Box(
            modifier = Modifier
                .size(dimens.touchTarget)
                .semantics {
                    contentDescription = if (passwordVisible) "Sembunyikan kata sandi" else "Tampilkan kata sandi"
                }
                .pressable(shape = shapes.chip) { passwordVisible = !passwordVisible },
            contentAlignment = Alignment.Center,
        ) {
            YmIcon(
                icon = if (passwordVisible) YourMoneyIcons.EyeOff else YourMoneyIcons.Eye,
                tint = colors.textSecondary,
                size = 20.dp,
            )
        }
    }
}
