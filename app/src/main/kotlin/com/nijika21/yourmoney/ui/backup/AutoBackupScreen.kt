package com.nijika21.yourmoney.ui.backup

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nijika21.yourmoney.data.security.AutoBackupFrequency
import com.nijika21.yourmoney.domain.backup.BackupCrypto
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.SlidingTrack
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@Composable
fun AutoBackupScreen(
    onSuppressNextLock: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AutoBackupViewModel = hiltViewModel(),
) {
    val config by viewModel.config.collectAsStateWithLifecycle()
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

    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            viewModel.setFolder(uri.toString(), readableFolderLabel(uri))
        }
    }

    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)
    var showPassphraseSheet by rememberSaveable { mutableStateOf(false) }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Backup otomatis",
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
            CollapsingLargeTitle("Backup otomatis", collapseSource)
            Spacer(Modifier.height(dimens.gapL))

            CardGroup(bordered = false) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.rowMinHeight)
                        .rowPressable(shape = shapes.card) {
                            haptics.tabTick()
                            viewModel.setEnabled(!config.enabled)
                        }
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                    ) {
                        Text(
                            text = "Backup otomatis",
                            style = type.rowTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Cadangkan data terenkripsi secara berkala",
                            style = type.caption,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.width(dimens.gapM))
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.accentLimeInk,
                            checkedTrackColor = colors.accentLime,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.surface,
                            uncheckedBorderColor = colors.borderStrong,
                        ),
                    )
                }
            }

            AnimatedVisibility(visible = config.enabled) {
                Column {
                    Spacer(Modifier.height(dimens.gapL))
                    SectionHeader("Tujuan & sandi")
                    Spacer(Modifier.height(dimens.gapS))
                    CardGroup(bordered = false) {
                        AutoBackupSettingRow(
                            label = "Folder tujuan",
                            value = config.folderLabel ?: "Pilih folder",
                            valueColor = if (config.folderLabel != null) colors.textPrimary else colors.warning,
                            shape = shapes.cardTop,
                            onClick = {
                                onSuppressNextLock()
                                folderLauncher.launch(null)
                            },
                        )
                        RowDivider()
                        AutoBackupSettingRow(
                            label = "Kata sandi backup",
                            value = if (config.hasPassphrase) "Tersimpan terenkripsi" else "Belum diatur",
                            valueColor = if (config.hasPassphrase) colors.masuk else colors.warning,
                            shape = shapes.cardBottom,
                            onClick = { showPassphraseSheet = true },
                        )
                    }

                    Spacer(Modifier.height(dimens.gapL))
                    SectionHeader("Jadwal")
                    Spacer(Modifier.height(dimens.gapS))
                    SlidingTrack(
                        options = listOf(AutoBackupFrequency.DAILY.label, AutoBackupFrequency.WEEKLY.label),
                        selectedIndex = if (config.frequency == AutoBackupFrequency.DAILY) 0 else 1,
                        onSelect = { idx ->
                            viewModel.setFrequency(
                                if (idx == 0) AutoBackupFrequency.DAILY else AutoBackupFrequency.WEEKLY,
                            )
                        },
                    )

                    val hasLastRun = config.lastRunAtMillis > 0L
                    val lastError = config.lastError?.takeIf { it.isNotBlank() }
                    if (hasLastRun || lastError != null) {
                        Spacer(Modifier.height(dimens.gapL))
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                            if (hasLastRun) {
                                Text(
                                    text = "Terakhir: ${viewModel.formatLastRun(config.lastRunAtMillis)}",
                                    style = type.caption,
                                    color = colors.textSecondary,
                                )
                            }
                            if (lastError != null) {
                                Text(
                                    text = lastError,
                                    style = type.caption,
                                    color = colors.danger,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(dimens.gapL))
                    TonalButton(
                        text = "Backup sekarang",
                        enabled = !config.treeUri.isNullOrBlank() && config.hasPassphrase,
                        onClick = {
                            haptics.confirm()
                            viewModel.runBackupNow()
                        },
                    )

                    Spacer(Modifier.height(dimens.gapM))
                    Text(
                        text = "5 berkas cadangan terakhir disimpan otomatis. Simpan kata sandi di tempat aman untuk pemulihan di perangkat lain.",
                        style = type.caption,
                        color = colors.textMuted,
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapXl))
        }
    }

    if (showPassphraseSheet) {
        AutoBackupPassphraseSheet(
            onSave = { passphrase ->
                val error = viewModel.setPassphrase(passphrase)
                if (error == null) {
                    haptics.confirm()
                    showPassphraseSheet = false
                }
                error
            },
            onDismiss = { showPassphraseSheet = false },
        )
    }
}

@Composable
private fun AutoBackupSettingRow(
    label: String,
    value: String,
    valueColor: Color,
    shape: Shape,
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
        Text(
            text = label,
            style = type.rowTitle,
            color = colors.textPrimary,
        )
        Spacer(Modifier.width(dimens.gapM))
        Text(
            text = value,
            style = type.label.copy(fontWeight = FontWeight.W600),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(dimens.gapXs))
        YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutoBackupPassphraseSheet(
    onSave: (String) -> String?,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val focusManager = LocalFocusManager.current

    var passphrase by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val canSave = passphrase.length >= BackupCrypto.MIN_PASSPHRASE_LENGTH && passphrase == confirm

    fun submit() {
        if (!canSave) {
            focusManager.clearFocus()
            return
        }
        val error = onSave(passphrase)
        if (error == null) {
            passphrase = ""
            confirm = ""
        } else {
            errorText = error
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            passphrase = ""
            confirm = ""
            onDismiss()
        },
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
            Text("Kata sandi backup", style = type.screenTitle, color = colors.textPrimary)
            Text(
                text = "Kata sandi ini disimpan terenkripsi di perangkat untuk backup otomatis.",
                style = type.body,
                color = colors.textSecondary,
            )
            AutoBackupPassphraseField(
                value = passphrase,
                placeholder = "Kata sandi (min. ${BackupCrypto.MIN_PASSPHRASE_LENGTH} karakter)",
                imeAction = ImeAction.Next,
                onValueChange = {
                    passphrase = it
                    errorText = null
                },
            )
            if (passphrase.isNotEmpty() && passphrase.length < BackupCrypto.MIN_PASSPHRASE_LENGTH) {
                Text(
                    text = "Kata sandi minimal ${BackupCrypto.MIN_PASSPHRASE_LENGTH} karakter.",
                    style = type.caption,
                    color = colors.warning,
                )
            }
            AutoBackupPassphraseField(
                value = confirm,
                placeholder = "Ulangi kata sandi",
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(onDone = { submit() }),
                onValueChange = {
                    confirm = it
                    errorText = null
                },
            )
            if (confirm.isNotEmpty() && passphrase != confirm) {
                Text(
                    text = "Kata sandi tidak cocok.",
                    style = type.caption,
                    color = colors.danger,
                )
            }
            errorText?.let { Text(it, style = type.caption, color = colors.danger) }
            PrimaryButton(
                text = "Simpan",
                enabled = canSave,
                shape = shapes.controlCompact,
                onClick = ::submit,
            )
            Spacer(Modifier.height(dimens.gapM))
        }
    }
}

@Composable
private fun AutoBackupPassphraseField(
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
            .border(dimens.hairline, colors.border, shapes.controlCompact)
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

private fun readableFolderLabel(uri: Uri): String {
    val rawDocId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        ?: uri.lastPathSegment
        ?: return "Folder terpilih"
    val decoded = Uri.decode(rawDocId).trim()
    val afterVolume = decoded.substringAfter(':', decoded)
    return afterVolume.trim('/').substringAfterLast('/').ifBlank {
        afterVolume.trim('/').ifBlank { "Folder terpilih" }
    }
}
