package runee.`fun`.keyboard.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.PasskeyAllowlist
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.ui.AiConnectionTestState
import runee.`fun`.keyboard.ui.Config
import runee.`fun`.keyboard.ui.ImeActivationStatus
import runee.`fun`.keyboard.ui.MainViewModel
import runee.`fun`.keyboard.ui.theme.DarkSuccess
import runee.`fun`.keyboard.ui.theme.DarkWarning
import runee.`fun`.keyboard.ui.theme.KeyboardTheme
import runee.`fun`.keyboard.ui.theme.LightSuccess
import runee.`fun`.keyboard.ui.theme.LightWarning

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    settings: KeyboardSettings,
    dictionary: List<PersonalDictionaryEntry>,
    imeStatus: ImeActivationStatus,
    onOpenDictionary: () -> Unit,
    onOpenDeviceBackupSheet: () -> Unit = {},
    onOpenPasskeyAllowlist: () -> Unit = {},
    customPasskeyAllowlistCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var testInput by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val aiTestState by viewModel.aiTestState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshImeStatus(context)
    }

    val activeWordCount = remember(dictionary) { dictionary.count { !it.deleted } }
    val activeShortcutCount = remember(dictionary) { dictionary.count { !it.deleted && it.shortcut.isNotBlank() } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Daftar datar tanpa batas kartu (06-ui.md §4): baris selebar layar di
        // atas kanvas, divider hairline hanya antar kelompok.
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(vertical = 8.dp)
                .testTag("settings_list")
        ) {
            // 1. Cadangan Perangkat (06-ui.md §10 urutan pertama)
            item {
                SettingsFlatRow(
                    iconRes = R.drawable.ic_ph_database,
                    title = stringResource(R.string.device_backup),
                    subtitle = stringResource(R.string.encrypted_pgp_file),
                    trailingIconRes = R.drawable.ic_ph_caret_right,
                    onClick = onOpenDeviceBackupSheet,
                    testTag = "open_device_backup_sheet_button"
                )
            }

            // 2. Web panduan (06-ui.md §10 urutan kedua, URL dari Config)
            item {
                SettingsFlatRow(
                    iconRes = R.drawable.ic_ph_question,
                    title = stringResource(R.string.guide_website),
                    subtitle = stringResource(R.string.guide_icon_meanings),
                    trailingIconRes = R.drawable.ic_ph_arrow_square_out,
                    trailingContentDescription = stringResource(R.string.open_guide_website),
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(Config.guideUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                    testTag = "home_guide_card"
                )
            }

            item { SettingsGroupDivider() }

            // 3. Status aktivasi keyboard sebagai seksi datar
            item {
                ImeStatusSection(
                    imeStatus = imeStatus,
                    onEnableInSettings = {
                        val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    },
                    onSelectIme = {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.showInputMethodPicker()
                        viewModel.refreshImeStatus(context)
                    }
                )
            }

            // 4. Kolom uji ketik: bidang surfaceVariant, garis hairline, tanpa bayangan
            item {
                CompositionLocalProvider(
                    LocalTextSelectionColors provides TextSelectionColors(
                        handleColor = MaterialTheme.colorScheme.primary,
                        backgroundColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    )
                ) {
                    OutlinedTextField(
                        value = testInput,
                        onValueChange = { testInput = it },
                        label = { Text(stringResource(R.string.try_typing)) },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("settings_typing_field")
                    )
                }
            }

            item { SettingsGroupDivider() }

            // 5. Kamus Pribadi
            item {
                SettingsFlatRow(
                    iconRes = R.drawable.ic_ph_book_open,
                    title = stringResource(R.string.personal_dictionary),
                    subtitle = stringResource(R.string.dictionary_counts, activeWordCount, activeShortcutCount),
                    trailingIconRes = R.drawable.ic_ph_caret_right,
                    trailingContentDescription = stringResource(R.string.open_personal_dictionary),
                    onClick = onOpenDictionary,
                    testTag = "open_dictionary_menu_button"
                )
            }

            // 6. Allowlist passkey (bawaan + kustom pemilik)
            item {
                SettingsFlatRow(
                    iconRes = R.drawable.ic_ph_shield,
                    title = stringResource(R.string.passkey_allowlist_title),
                    subtitle = stringResource(
                        R.string.passkey_allowlist_subtitle,
                        PasskeyAllowlist.BUILT_IN.distinctBy { it.packageName }.size,
                        customPasskeyAllowlistCount
                    ),
                    trailingIconRes = R.drawable.ic_ph_caret_right,
                    trailingContentDescription = stringResource(R.string.open_passkey_allowlist),
                    onClick = onOpenPasskeyAllowlist,
                    testTag = "open_passkey_allowlist_button"
                )
            }

            item { SettingsGroupDivider() }

            // 7. AI Teks (Gemini) — lokal per perangkat, otomatis aktif saat API key tersimpan
            item {
                AiTextSettingsSection(
                    hasSavedKey = settings.hasGeminiApiKey,
                    testState = aiTestState,
                    onSaveKey = viewModel::saveGeminiApiKey,
                    onClearKey = viewModel::clearGeminiApiKey,
                    onTestConnection = viewModel::testGeminiConnection
                )
            }

            item { SettingsGroupDivider() }

            // 8. Atribusi lisensi open-source (06-ui.md §6)
            item {
                SettingsFlatRow(
                    iconRes = R.drawable.ic_ph_code,
                    title = stringResource(R.string.settings_licenses_title),
                    subtitle = stringResource(R.string.settings_licenses_subtitle),
                    testTag = "settings_licenses_row"
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun AiTextSettingsSection(
    hasSavedKey: Boolean,
    testState: AiConnectionTestState,
    onSaveKey: (String) -> Unit,
    onClearKey: () -> Unit,
    onTestConnection: (String) -> Unit,
) {
    var apiKeyDraft by rememberSaveable { mutableStateOf("") }
    var revealDraft by remember { mutableStateOf(false) }
    val isDark = isSystemInDarkTheme()
    val okColor = if (isDark) DarkSuccess else LightSuccess
    val warnColor = if (isDark) DarkWarning else LightWarning

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("settings_ai_text_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        OutlinedTextField(
            value = apiKeyDraft,
            onValueChange = { apiKeyDraft = it },
            singleLine = true,
            label = { Text(stringResource(R.string.ai_text_key_label)) },
            visualTransformation = if (revealDraft) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                if (apiKeyDraft.isNotEmpty()) {
                    Icon(
                        painter = painterResource(if (revealDraft) R.drawable.ic_ph_lock else R.drawable.ic_ph_magnifying_glass),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { revealDraft = !revealDraft }
                    )
                }
            },
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_text_api_key_field")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    val trimmed = apiKeyDraft.trim()
                    if (trimmed.isNotEmpty()) {
                        onSaveKey(trimmed)
                        apiKeyDraft = ""
                        revealDraft = false
                    }
                },
                enabled = apiKeyDraft.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("ai_text_save_key_button")
            ) {
                Text(stringResource(R.string.ai_text_save_key), maxLines = 1)
            }
            OutlinedButton(
                onClick = { onTestConnection(apiKeyDraft) },
                enabled = testState != AiConnectionTestState.Testing && (apiKeyDraft.isNotBlank() || hasSavedKey),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("ai_text_test_button")
            ) {
                Text(stringResource(R.string.ai_text_test_connection), maxLines = 1)
            }
            if (hasSavedKey) {
                OutlinedButton(
                    onClick = {
                        apiKeyDraft = ""
                        revealDraft = false
                        onClearKey()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("ai_text_clear_key_button")
                ) {
                    Text(stringResource(R.string.ai_text_clear_key), maxLines = 1)
                }
            }
        }

        when (testState) {
            AiConnectionTestState.Idle -> Unit
            AiConnectionTestState.Testing -> Text(
                text = stringResource(R.string.ai_text_testing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("ai_text_test_status")
            )
            is AiConnectionTestState.Success -> Text(
                text = stringResource(R.string.ai_text_test_ok, testState.modelId, testState.latencyMs),
                style = MaterialTheme.typography.bodySmall,
                color = okColor,
                modifier = Modifier.testTag("ai_text_test_status")
            )
            is AiConnectionTestState.Error -> Text(
                text = testState.message,
                style = MaterialTheme.typography.bodySmall,
                color = warnColor,
                modifier = Modifier.testTag("ai_text_test_status")
            )
        }
    }
}

@Composable
private fun SettingsGroupDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outline,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

// Baris datar borderless: ikon monokrom 24dp polos tanpa badge, judul +
// subjudul, chevron/aksi kanan; area sentuh baris minimal 56dp (06-ui.md §4).
@Composable
private fun SettingsFlatRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    @DrawableRes trailingIconRes: Int? = null,
    trailingContentDescription: String? = null,
    onClick: (() -> Unit)? = null,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag(testTag)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingIconRes != null) {
            Icon(
                painter = painterResource(trailingIconRes),
                contentDescription = trailingContentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ImeStatusSection(
    imeStatus: ImeActivationStatus,
    onEnableInSettings: () -> Unit,
    onSelectIme: () -> Unit
) {
    // Token status semantik belum ada di colorScheme; pilih varian terang/gelap
    // dari Color.kt mengikuti tema sistem (06-ui.md §2).
    val darkTheme = isSystemInDarkTheme()
    val successColor = if (darkTheme) DarkSuccess else LightSuccess
    val warningColor = if (darkTheme) DarkWarning else LightWarning
    val dotColor = when (imeStatus) {
        ImeActivationStatus.ACTIVE_DEFAULT -> successColor
        ImeActivationStatus.ENABLED_NOT_DEFAULT -> warningColor
        ImeActivationStatus.DISABLED -> MaterialTheme.colorScheme.error
    }
    val statusText = when (imeStatus) {
        ImeActivationStatus.ACTIVE_DEFAULT -> stringResource(R.string.ime_primary_keyboard)
        ImeActivationStatus.ENABLED_NOT_DEFAULT -> stringResource(R.string.ime_choose_default)
        ImeActivationStatus.DISABLED -> stringResource(R.string.ime_enable_in_system)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (imeStatus == ImeActivationStatus.ACTIVE_DEFAULT) {
                Icon(
                    painter = painterResource(R.drawable.ic_ph_check_circle_fill),
                    contentDescription = stringResource(R.string.active),
                    tint = successColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onEnableInSettings,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("enable_ime_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ph_gear),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.ime_enable_step), fontWeight = FontWeight.SemiBold)
            }

            Button(
                onClick = onSelectIme,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("select_ime_button")
            ) {
                Icon(
                    painter = painterResource(
                        if (imeStatus == ImeActivationStatus.ACTIVE_DEFAULT) {
                            R.drawable.ic_ph_keyboard
                        } else {
                            R.drawable.ic_ph_arrows_left_right
                        }
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.ime_select_step), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Preview(name = "ImeStatusSection aktif", showBackground = true)
@Composable
private fun ImeStatusSectionActivePreview() {
    KeyboardTheme(darkTheme = false) {
        ImeStatusSection(ImeActivationStatus.ACTIVE_DEFAULT, {}, {})
    }
}

@Preview(name = "ImeStatusSection nonaktif gelap", showBackground = true)
@Composable
private fun ImeStatusSectionDisabledDarkPreview() {
    KeyboardTheme(darkTheme = true) {
        ImeStatusSection(ImeActivationStatus.DISABLED, {}, {})
    }
}
