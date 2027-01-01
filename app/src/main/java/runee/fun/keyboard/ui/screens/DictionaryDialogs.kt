package runee.`fun`.keyboard.ui.screens

import androidx.compose.ui.res.stringResource
import runee.`fun`.keyboard.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import runee.`fun`.keyboard.model.WebsiteHistoryItem
import runee.`fun`.keyboard.model.EnvHistoryItem
import runee.`fun`.keyboard.model.TotpHistoryItem
import runee.`fun`.keyboard.model.PasskeyHistoryItem
import runee.`fun`.keyboard.data.SecretVault
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import runee.`fun`.keyboard.data.Bip39
import runee.`fun`.keyboard.data.PasskeyNaming
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.TotpGenerator
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import android.widget.Toast
import androidx.compose.ui.text.input.PasswordVisualTransformation
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.ui.theme.GeistFamily
import runee.`fun`.keyboard.ui.theme.GeistMonoFamily
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus

data class A2fFieldUpdates(
    val username: String = "",
    val identity: String = "",
    val clearWebsite: Boolean = false,
    val clearSecret: Boolean = false,
    val restoredSecretCipher: String? = null,
    val clearPasskey: Boolean = false,
    val restoredPasskeyId: String? = null
)

private enum class A2fHistoryKind { WEBSITE, TOTP, PASSKEY }

@Composable
internal fun DictionaryEntryDialog(
    initialEntry: PersonalDictionaryEntry?,
    defaultFolderPath: String,
    isA2f: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (word: String, shortcut: String, language: String, folder: String, secretPlain: String?, email: String, website: String, frasaPhrase: String?, note: String) -> Unit,
    onSaveA2f: ((word: String, shortcut: String, language: String, folder: String, secretPlain: String?, email: String, website: String, frasaPhrase: String?, updates: A2fFieldUpdates) -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
    /** Frasa tersimpan: tampilkan frasa lewat [FrasaPhraseDialog] (hanya dipanggil di luar tmp). */
    onViewPhrase: (() -> Unit)? = null
) {
    val inTrash = initialEntry != null &&
        SettingsRepository.normalizeFolderPath(initialEntry.folder) == SettingsRepository.FOLDER_SAMPAH
    val folder = SettingsRepository.normalizeFolderPath(initialEntry?.folder ?: defaultFolderPath)
    val isNew = initialEntry == null
    // Frasa BIP39: judul = kata pertama (tetap), field yang bisa diubah hanya label. Frasa penuh tidak pernah ditampilkan di sini.
    val origin = SettingsRepository.normalizeFolderPath(initialEntry?.trashedFrom)
    val isA2fEntry = isA2f || folder == SettingsRepository.FOLDER_A2F ||
        (inTrash && origin == SettingsRepository.FOLDER_A2F)
    val isFrasa = folder == SettingsRepository.FOLDER_PHRS ||
        (inTrash && origin == SettingsRepository.FOLDER_PHRS)
    val isEnvEntry = folder == SettingsRepository.FOLDER_ENV ||
        (inTrash && origin == SettingsRepository.FOLDER_ENV)
    val frasaLabel = if (isFrasa) initialEntry?.word?.substringAfter('\n', "").orEmpty() else ""
    // Tempel diizinkan di kolom frasa baru (tanpa salin), supaya frasa dari pengelola kata sandi bisa ditempel.
    val originalToolbar = LocalTextToolbar.current
    val language = initialEntry?.language ?: "id-ID"
    // Entri A2F menyimpan "email\nwebsite" di kolom kata.
    val a2fParts = initialEntry?.word?.split('\n').orEmpty()
    val existingEmail = if (isA2fEntry) a2fParts.getOrElse(0) { "" }.trim() else ""
    val existingSite = if (isA2fEntry) SettingsRepository.normalizeWebsiteDomain(a2fParts.getOrElse(1) { "" }) else ""
    val existingSeedCipher = if (isA2fEntry) initialEntry?.secretCipher.orEmpty() else ""
    val existingPasskeyId = if (isA2fEntry) initialEntry?.passkeyId.orEmpty() else ""
    val migratedIdentity = if (isA2fEntry) initialEntry?.identity.orEmpty() else ""

    var email by remember(initialEntry) {
        mutableStateOf(if (isA2fEntry) existingEmail else "")
    }
    var website by remember(initialEntry) {
        mutableStateOf(if (isA2fEntry) existingSite else "")
    }
    var websiteUnlocked by remember(initialEntry) {
        mutableStateOf(isNew || existingSite.isBlank())
    }
    var websiteCleared by remember(initialEntry) { mutableStateOf(false) }

    var seed by remember(initialEntry) { mutableStateOf("") }
    var totpCleared by remember(initialEntry) { mutableStateOf(false) }
    var restoredSecretCipher by remember(initialEntry) { mutableStateOf<String?>(null) }

    var activePasskeyId by remember(initialEntry) { mutableStateOf(existingPasskeyId) }
    var passkeyCleared by remember(initialEntry) { mutableStateOf(false) }
    var restoredPasskeyId by remember(initialEntry) { mutableStateOf<String?>(null) }

    var username by remember(initialEntry) {
        mutableStateOf(if (isA2fEntry) initialEntry?.username.orEmpty() else "")
    }
    var identity by remember(initialEntry) {
        mutableStateOf(migratedIdentity)
    }
    var activeHistoryPopup by remember(initialEntry) { mutableStateOf<A2fHistoryKind?>(null) }
    var showEnvHistory by remember(initialEntry) { mutableStateOf(false) }
    val envClipboard = LocalClipboardManager.current
    val envContext = LocalContext.current
    val envPasteFailed = stringResource(R.string.paste_text_failed)

    // Nilai awal entri: didekripsi sekali di sini, dipakai isi kolom dan cek
    // tak berubah, bukan didekripsi ulang tiap recomposition.
    val initialWordValue = remember(initialEntry) {
        when {
            isA2fEntry || isFrasa -> null
            initialEntry != null && SettingsRepository.isEncryptedValueEntry(initialEntry) ->
                SettingsRepository.secretValueOf(initialEntry)
            else -> initialEntry?.word
        }
    }
    var word by remember(initialEntry) {
        mutableStateOf(
            when {
                isA2fEntry -> ""
                isFrasa -> frasaLabel
                // Folder terenkripsi (env, folder buatan): tampilkan nilai penuh di popup.
                else -> initialWordValue.orEmpty()
            }
        )
    }
    var shortcut by remember(initialEntry) { mutableStateOf(initialEntry?.shortcut.orEmpty()) }
    var phrase by remember(initialEntry) { mutableStateOf("") }
    var envWordUnlocked by remember(initialEntry) { mutableStateOf(isNew) }

    // Entri env: entri baru langsung terbuka untuk diketik manual; entri tersimpan awalnya terkunci (terbuka untuk tulis manual setelah ikon kali), diganti lewat ikon kali/tempel/riwayat; pintasan bisa diubah kapan pun; nilai lama masuk riwayat.
    // Di totp, semua kolom bisa dilengkapi atau diubah,
    // kecuali website (terkunci saat terisi, bisa dikosongkan via X) dan passkey (hanya-baca, bisa dilepas via X).
    val hasActiveSeed = isA2fEntry && !totpCleared && (
        restoredSecretCipher != null || existingSeedCipher.isNotBlank()
        )
    val seedEditable = !inTrash && !hasActiveSeed
    // Folder umum (snip): semua field bisa diubah, termasuk kata.
    val openFolder = folder in SettingsRepository.OPEN_FIELD_FOLDERS
    val fieldsLocked = !isNew && !openFolder
    // Folder pwd/phrs/totp: pintasan otomatis (tanpa kolom pintasan manual).
    val shortcutLockedFolder = SettingsRepository.isShortcutLockedFolder(folder)
    // Entri tersimpan di folder terkunci (pwd, phrs) tidak bisa diedit langsung.
    val savedLockedFolder = !isNew && shortcutLockedFolder && !isA2fEntry && !isFrasa
    val websiteEditable = !inTrash && websiteUnlocked
    val emailRegex = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    val normalizedSite = if (isA2fEntry) SettingsRepository.normalizeWebsiteDomain(website) else ""
    val a2fSiteInvalid = isA2fEntry && websiteEditable && website.isNotBlank() && normalizedSite.isBlank()

    // Daftar riwayat tersedia di popup pemilih (maks 5 terbaru, menyertakan nilai awal bila sedang diganti/dikosongkan sebelum Simpan).
    val availableWebsiteHistory = remember(initialEntry, normalizedSite) {
        if (!isA2fEntry) emptyList() else {
            val base = initialEntry?.websiteHistory.orEmpty()
            val extra = existingSite.takeIf { it.isNotBlank() && it != normalizedSite }?.let {
                WebsiteHistoryItem(website = it, savedAtMillis = initialEntry?.updatedAtMillis ?: 0L)
            }
            SettingsRepository.updateWebsiteHistory(
                existing = base,
                archivedWebsite = extra?.website,
                activeWebsite = normalizedSite,
                savedAtMillis = extra?.savedAtMillis ?: 0L
            )
        }
    }
    val activeTotpCipher = when {
        restoredSecretCipher != null -> restoredSecretCipher!!
        !totpCleared && existingSeedCipher.isNotBlank() -> existingSeedCipher
        else -> ""
    }
    val availableTotpHistory = remember(initialEntry, activeTotpCipher) {
        if (!isA2fEntry) emptyList() else {
            val base = initialEntry?.totpHistory.orEmpty()
            val extraCipher = existingSeedCipher.takeIf { it.isNotBlank() && it != activeTotpCipher }
            SettingsRepository.updateTotpHistory(
                existing = base,
                archivedCipher = extraCipher,
                activeCipher = activeTotpCipher,
                savedAtMillis = initialEntry?.updatedAtMillis ?: 0L
            )
        }
    }
    val availablePasskeyHistory = remember(initialEntry, activePasskeyId) {
        if (!isA2fEntry) emptyList() else {
            val base = initialEntry?.passkeyHistory.orEmpty()
            val extra = existingPasskeyId.takeIf { it.isNotBlank() && it != activePasskeyId }?.let {
                PasskeyHistoryItem(
                    credentialId = it,
                    rpId = existingSite,
                    userName = existingEmail,
                    savedAtMillis = initialEntry?.updatedAtMillis ?: 0L
                )
            }
            SettingsRepository.updatePasskeyHistory(
                existing = base,
                archivedItem = extra,
                activeCredentialId = activePasskeyId
            )
        }
    }

    val availableEnvHistory = remember(initialEntry, word) {
        if (!isEnvEntry) emptyList()
        else SettingsRepository.availableEnvHistory(initialEntry, word)
    }
    val a2fEmpty = isA2fEntry &&
        normalizedSite.isBlank() &&
        email.isBlank() &&
        !hasActiveSeed &&
        seed.isBlank() &&
        activePasskeyId.isBlank() &&
        username.isBlank() &&
        identity.isBlank()
    val wordMissing = !isA2fEntry && !isFrasa && !fieldsLocked && word.isBlank()
    val frasaMissing = isFrasa && isNew && !Bip39.isValidPhrase(phrase)
    val emailError = when {
        !isA2fEntry || email.isBlank() -> null
        !isNew && email.trim() == existingEmail -> null
        !email.trim().matches(emailRegex) -> stringResource(R.string.email_invalid)
        else -> null
    }
    val seedError = when {
        !isA2fEntry || !seedEditable -> null
        seed.isBlank() -> null
        !TotpGenerator.isValidBase32Secret(seed) -> stringResource(R.string.seed_invalid)
        else -> null
    }
    val wordError = when {
        isA2fEntry || isFrasa || wordMissing || fieldsLocked -> null
        else -> {
            val trimmed = word.trim()
            val unchanged = !isNew && trimmed == initialWordValue?.trim()
            when {
                unchanged -> null
                folder == SettingsRepository.FOLDER_BALASAN_CEPAT &&
                    trimmed.codePointCount(0, trimmed.length) < SettingsRepository.MIN_BALASAN_CEPAT_CHARS ->
                    stringResource(R.string.err_snip_min, SettingsRepository.MIN_BALASAN_CEPAT_CHARS)
                folder == SettingsRepository.FOLDER_ENV &&
                    trimmed.codePointCount(0, trimmed.length) < SettingsRepository.MIN_ENV_CHARS ->
                    stringResource(R.string.err_env_min, SettingsRepository.MIN_ENV_CHARS)
                folder == SettingsRepository.FOLDER_KATA_SANDI && isNew &&
                    trimmed.codePointCount(0, trimmed.length) < SettingsRepository.MIN_KATA_SANDI_CHARS ->
                    stringResource(R.string.err_password_min, SettingsRepository.MIN_KATA_SANDI_CHARS)
                else -> null
            }
        }
    }
    val phraseError = when {
        !isFrasa || !isNew || phrase.isBlank() -> null
        !Bip39.isValidPhrase(phrase) -> stringResource(R.string.phrase_min_words, Bip39.MIN_PHRASE_WORDS)
        else -> null
    }
    val canSave = !inTrash && emailError == null &&
        seedError == null && wordError == null && phraseError == null &&
        !a2fEmpty && !a2fSiteInvalid && !wordMissing && !frasaMissing &&
        !savedLockedFolder

    NoCopyProvider {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dictionary_entry_dialog")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                Text(
                    text = when {
                        inTrash -> stringResource(R.string.trash_entry)
                        isA2fEntry && isNew -> stringResource(R.string.add_a2f_account)
                        isA2fEntry -> stringResource(R.string.a2f_account)
                        isFrasa && isNew -> stringResource(R.string.add_phrase)
                        isFrasa -> stringResource(R.string.bip39_phrase)
                        isNew -> stringResource(R.string.add_to_dictionary)
                        savedLockedFolder -> stringResource(R.string.locked_entry)
                        else -> stringResource(R.string.edit_shortcut)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dictionary_entry_title")
                )
                // Env: ikon kali dan tempel sejajar judul di kanan atas, tanpa baris
                // terpisah di atas kolom, agar ruang dialog tetap ringkas.
                if (isEnvEntry && !inTrash) {
                    EnvActionButton(
                        iconRes = R.drawable.ic_ph_x,
                        contentDescription = stringResource(R.string.a2f_clear_field),
                        testTag = "env_clear_button",
                        enabled = word.isNotEmpty(),
                        onClick = {
                            word = ""
                            envWordUnlocked = true
                        }
                    )
                    EnvActionButton(
                        iconRes = R.drawable.ic_ph_clipboard_text,
                        contentDescription = stringResource(R.string.paste_label),
                        testTag = "env_paste_button",
                        onClick = {
                            val pasted = envClipboard.getText()?.text?.trim().orEmpty()
                            if (pasted.isEmpty()) {
                                Toast.makeText(envContext, envPasteFailed, Toast.LENGTH_SHORT).show()
                            } else {
                                word = pasted
                                envWordUnlocked = false
                            }
                        }
                    )
                }
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                // Folder totp: 5 kolom tetap dengan lebar sama dan urutan baku:
                // email -> website -> totp -> passkey -> ID.
                if (isA2fEntry) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            shape = RoundedCornerShape(10.dp),
                            value = email,
                            onValueChange = { email = it },
                            enabled = !inTrash,
                            colors = dictFieldColors(),
                            label = { Text(stringResource(R.string.email_label)) },
                            singleLine = true,
                            isError = emailError != null,
                            supportingText = emailError?.let { err -> { Text(err) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("a2f_email_input")
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            shape = RoundedCornerShape(10.dp),
                            value = website,
                            onValueChange = {
                                website = it
                                websiteCleared = it.isBlank()
                            },
                            enabled = websiteEditable,
                            readOnly = !websiteEditable,
                            colors = dictFieldColors(),
                            label = { Text(stringResource(R.string.website_label)) },
                            singleLine = true,
                            isError = a2fSiteInvalid,
                            trailingIcon = if (!inTrash && (availableWebsiteHistory.isNotEmpty() || website.isNotBlank())) {
                                {
                                    A2fFieldTrailingActions(
                                        showHistory = availableWebsiteHistory.isNotEmpty(),
                                        historyTestTag = "a2f_website_history_button",
                                        onHistoryClick = { activeHistoryPopup = A2fHistoryKind.WEBSITE },
                                        showClear = website.isNotBlank(),
                                        clearTestTag = "a2f_website_clear_button",
                                        onClearClick = {
                                            website = ""
                                            websiteUnlocked = true
                                            websiteCleared = true
                                        }
                                    )
                                }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("a2f_website_input")
                        )
                    }
                    // Kolom TOTP: saat terisi tampil bertopeng dengan ikon Riwayat + X;
                    // saat kosong/setelah X ditekan, terbuka untuk menempel seed Base32 baru.
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (seedEditable) {
                            OutlinedTextField(
                                shape = RoundedCornerShape(10.dp),
                                value = seed,
                                onValueChange = { seed = it },
                                enabled = !inTrash,
                                colors = dictFieldColors(),
                                label = { Text(stringResource(R.string.seed_label)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                isError = seedError != null,
                                supportingText = seedError?.let { err -> { Text(err) } },
                                trailingIcon = if (!inTrash && (availableTotpHistory.isNotEmpty() || seed.isNotEmpty())) {
                                    {
                                        A2fFieldTrailingActions(
                                            showHistory = availableTotpHistory.isNotEmpty(),
                                            historyTestTag = "a2f_totp_history_button",
                                            onHistoryClick = { activeHistoryPopup = A2fHistoryKind.TOTP },
                                            showClear = seed.isNotEmpty(),
                                            clearTestTag = "a2f_totp_clear_button",
                                            onClearClick = { seed = "" }
                                        )
                                    }
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("a2f_secret_input")
                            )
                        } else {
                            OutlinedTextField(
                                shape = RoundedCornerShape(10.dp),
                                value = "••••••••",
                                onValueChange = {},
                                enabled = false,
                                readOnly = true,
                                colors = dictFieldColors(),
                                label = { Text(stringResource(R.string.seed_label)) },
                                singleLine = true,
                                trailingIcon = if (!inTrash) {
                                    {
                                        A2fFieldTrailingActions(
                                            showHistory = availableTotpHistory.isNotEmpty(),
                                            historyTestTag = "a2f_totp_history_button",
                                            onHistoryClick = { activeHistoryPopup = A2fHistoryKind.TOTP },
                                            showClear = true,
                                            clearTestTag = "a2f_totp_clear_button",
                                            onClearClick = {
                                                totpCleared = true
                                                restoredSecretCipher = null
                                                seed = ""
                                            }
                                        )
                                    }
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("a2f_secret_input")
                            )
                        }
                    }
                    // Kolom Passkey dan ID dikelompokkan sebagai pasangan terhubung dengan pembatas.
                    val passkeyIdDisplay = PasskeyNaming.shortId(activePasskeyId)
                    val passkeyClipboard = LocalClipboardManager.current
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        OutlinedTextField(
                            shape = RoundedCornerShape(
                                topStart = 10.dp,
                                topEnd = 10.dp,
                                bottomStart = 0.dp,
                                bottomEnd = 0.dp
                            ),
                            value = passkeyIdDisplay,
                            onValueChange = {},
                            enabled = true,
                            readOnly = true,
                            colors = dictFieldColors(),
                            label = { Text(stringResource(R.string.passkey_id_label)) },
                            singleLine = true,
                            leadingIcon = if (passkeyIdDisplay.isNotBlank()) {
                                {
                                    IconButton(
                                        onClick = {
                                            passkeyClipboard.setText(AnnotatedString(passkeyIdDisplay))
                                        },
                                        modifier = Modifier
                                            .size(28.dp)
                                            .testTag("a2f_passkey_copy_button")
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_ph_copy),
                                            contentDescription = stringResource(R.string.copy_all),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else null,
                            trailingIcon = if (!inTrash && (availablePasskeyHistory.isNotEmpty() || activePasskeyId.isNotBlank())) {
                                {
                                    A2fFieldTrailingActions(
                                        showHistory = availablePasskeyHistory.isNotEmpty(),
                                        historyTestTag = "a2f_passkey_history_button",
                                        onHistoryClick = { activeHistoryPopup = A2fHistoryKind.PASSKEY },
                                        showClear = activePasskeyId.isNotBlank(),
                                        clearTestTag = "a2f_passkey_clear_button",
                                        onClearClick = {
                                            activePasskeyId = ""
                                            passkeyCleared = true
                                            restoredPasskeyId = null
                                        }
                                    )
                                }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("a2f_passkey_id_input")
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline
                        )
                        OutlinedTextField(
                            shape = RoundedCornerShape(
                                topStart = 0.dp,
                                topEnd = 0.dp,
                                bottomStart = 10.dp,
                                bottomEnd = 10.dp
                            ),
                            value = username,
                            onValueChange = { username = it },
                            enabled = !inTrash,
                            colors = dictFieldColors(),
                            label = { Text(stringResource(R.string.username_label)) },
                            singleLine = false,
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("a2f_username_input")
                        )
                    }
                } else if (isFrasa) {
                    if (isNew) {
                        // Frasa baru: boleh ditempel, tidak boleh disalin dari kolom ini.
                        CompositionLocalProvider(LocalTextToolbar provides remember(originalToolbar) { PasteOnlyTextToolbar(originalToolbar) }) {
                            OutlinedTextField(
                                shape = RoundedCornerShape(10.dp),
                                value = phrase,
                                onValueChange = { phrase = it },
                                colors = dictFieldColors(),
                                label = { Text(stringResource(R.string.phrase_label, Bip39.MIN_PHRASE_WORDS)) },
                                minLines = 3,
                                isError = phraseError != null,
                                supportingText = { phraseError?.let { Text(it) } },
                                modifier = Modifier.fillMaxWidth().testTag("frasa_phrase_input")
                            )
                        }
                        Text(
                            text = stringResource(R.string.phrase_preview, Bip39.firstWord(phrase).ifEmpty { "-" }, SettingsRepository.FOLDER_PHRS + (Bip39.firstWord(phrase).firstOrNull()?.toString() ?: "")),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        if (onViewPhrase != null && !inTrash) {
                            OutlinedButton(
                                shape = RoundedCornerShape(10.dp),
                                onClick = onViewPhrase,
                                modifier = Modifier.fillMaxWidth().testTag("frasa_view_button")
                            ) { Text(stringResource(R.string.view_phrase)) }
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        shape = RoundedCornerShape(10.dp),
                        value = word,
                        onValueChange = { word = it },
                        enabled = !inTrash,
                        colors = dictFieldColors(),
                        label = { Text(stringResource(R.string.label_optional)) },
                        singleLine = false,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("frasa_label_input")
                    )
                    }
                } else if (isEnvEntry && !inTrash) {
                    // Env: kolom entri tampil maksimal 2 baris; entri baru langsung terbuka untuk diketik manual,
                    // sedangkan entri tersimpan awalnya terkunci. Ikon kali mengosongkan isi sekaligus membuka
                    // edit manual; tempel/riwayat mengisi dan mengunci kembali; nilai lama otomatis masuk riwayat saat disimpan.
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            shape = RoundedCornerShape(10.dp),
                            value = word,
                            onValueChange = { if (envWordUnlocked) word = it },
                            enabled = envWordUnlocked,
                            readOnly = !envWordUnlocked,
                            colors = dictFieldColors(),
                            label = { Text(stringResource(R.string.word)) },
                            singleLine = false,
                            minLines = 2,
                            maxLines = 2,
                            isError = wordError != null,
                            trailingIcon = if (availableEnvHistory.isNotEmpty()) {
                                {
                                    A2fFieldTrailingActions(
                                        showHistory = true,
                                        historyTestTag = "env_history_button",
                                        onHistoryClick = { showEnvHistory = true }
                                    )
                                }
                            } else null,
                            modifier = Modifier.fillMaxWidth().testTag("dictionary_word_input")
                        )
                        wordError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 16.dp)
                            )
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        shape = RoundedCornerShape(10.dp),
                        value = word,
                        onValueChange = { word = it },
                        enabled = !fieldsLocked,
                        colors = dictFieldColors(),
                        label = { Text(stringResource(R.string.word)) },
                        singleLine = false,
                        isError = wordError != null,
                        supportingText = wordError?.let { err -> { Text(err) } },
                        modifier = Modifier.fillMaxWidth().testTag("dictionary_word_input")
                    )
                    }
                }
                // Pintasan otomatis (pwd, phrs, totp) tidak menampilkan kolom pintasan. Folder lain (termasuk snip dan env) punya kolom pintasan.
                if (!shortcutLockedFolder) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        shape = RoundedCornerShape(10.dp),
                        value = shortcut,
                        onValueChange = { shortcut = it },
                        enabled = !inTrash,
                        colors = dictFieldColors(),
                        label = { Text(stringResource(R.string.shortcut_label)) },
                        singleLine = false,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("dictionary_shortcut_input")
                    )
                    }
                }
                if (inTrash) {
                    Text(
                        text = stringResource(R.string.trash_restore_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                    Text(stringResource(R.string.close))
                }
                if (inTrash) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        shape = RoundedCornerShape(10.dp),
                        onClick = { onRestore?.invoke() },
                        enabled = onRestore != null,
                        modifier = Modifier.testTag("restore_dictionary_button")
                    ) {
                        Text(stringResource(R.string.restore))
                    }
                } else if (!savedLockedFolder) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        shape = RoundedCornerShape(10.dp),
                        onClick = {
                            val secretPlainOut = if (isA2fEntry && seedEditable && seed.isNotBlank()) {
                                TotpGenerator.normalizeBase32(seed)
                            } else null
                            val websiteOut = if (isA2fEntry && !websiteEditable && !websiteCleared) {
                                website.trim()
                            } else website
                            val frasaOut = if (isFrasa && isNew) Bip39.normalizePhrase(phrase) else null
                            val a2fUpdates = A2fFieldUpdates(
                                username = if (isA2fEntry) username.trim() else "",
                                identity = if (isA2fEntry) identity.trim() else "",
                                clearWebsite = isA2fEntry && websiteCleared && websiteOut.isBlank(),
                                clearSecret = isA2fEntry && totpCleared && secretPlainOut == null && restoredSecretCipher == null,
                                restoredSecretCipher = if (isA2fEntry && !totpCleared) restoredSecretCipher else null,
                                clearPasskey = isA2fEntry && passkeyCleared && activePasskeyId.isBlank(),
                                restoredPasskeyId = if (isA2fEntry && !passkeyCleared) restoredPasskeyId else null
                            )
                            if (isA2fEntry && onSaveA2f != null) {
                                onSaveA2f(
                                    word,
                                    shortcut,
                                    language,
                                    folder,
                                    secretPlainOut,
                                    email,
                                    websiteOut,
                                    frasaOut,
                                    a2fUpdates
                                )
                            } else {
                                onSave(
                                    word,
                                    shortcut,
                                    language,
                                    folder,
                                    secretPlainOut,
                                    email,
                                    websiteOut,
                                    frasaOut,
                                    if (isA2fEntry) identity.trim() else initialEntry?.note.orEmpty().trim()
                                )
                            }
                        },
                        enabled = canSave,
                        modifier = Modifier.testTag("save_dictionary_button")
                    ) {
                        Text(stringResource(R.string.save))
                    }
                }
            }
            }
        }
    }
    if (isA2fEntry && activeHistoryPopup != null) {
        A2fHistoryPickerDialog(
            kind = activeHistoryPopup!!,
            websiteHistory = availableWebsiteHistory,
            totpHistory = availableTotpHistory,
            passkeyHistory = availablePasskeyHistory,
            onDismiss = { activeHistoryPopup = null },
            onPickWebsite = { picked ->
                website = picked.website
                websiteUnlocked = false
                websiteCleared = false
                activeHistoryPopup = null
            },
            onPickTotp = { picked ->
                restoredSecretCipher = picked.secretCipher
                totpCleared = false
                seed = ""
                activeHistoryPopup = null
            },
            onPickPasskey = { picked ->
                activePasskeyId = picked.credentialId
                restoredPasskeyId = picked.credentialId
                passkeyCleared = false
                activeHistoryPopup = null
            }
        )
    }
    if (isEnvEntry && showEnvHistory) {
        EnvHistoryPickerDialog(
            envHistory = availableEnvHistory,
            onDismiss = { showEnvHistory = false },
            onPick = { plain ->
                plain?.let {
                    word = it
                    envWordUnlocked = false
                }
                showEnvHistory = false
            }
        )
    }
    }
}

@Composable
private fun EnvHistoryPickerDialog(
    envHistory: List<EnvHistoryItem>,
    onDismiss: () -> Unit,
    // Plain hasil dekripsi untuk topeng; null bila riwayat tidak terbaca.
    onPick: (String?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("env_history_dialog"),
        title = {
            Text(
                text = stringResource(R.string.env_history_title),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (envHistory.isEmpty()) {
                    Text(
                        text = stringResource(R.string.a2f_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val unreadableLabel = stringResource(R.string.a2f_history_unreadable)
                    envHistory.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                        val plain = remember(item.secretCipher) {
                            SecretVault.decryptSecretOrNull(item.secretCipher)
                        }
                        A2fHistoryRow(
                            primary = plain?.let { SettingsRepository.envMaskedWord(it) }
                                ?: unreadableLabel,
                            secondary = formatHistoryTimestamp(item.savedAtMillis),
                            monospacePrimary = true,
                            restoreTag = "env_history_restore_$index",
                            onRestore = { onPick(plain) }
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun EnvActionButton(
    iconRes: Int,
    contentDescription: String,
    testTag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(40.dp)
            .testTag(testTag)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
                .copy(alpha = if (enabled) 1f else 0.38f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun A2fFieldTrailingActions(
    showHistory: Boolean,
    historyTestTag: String,
    onHistoryClick: () -> Unit,
    showClear: Boolean = false,
    clearTestTag: String = "",
    onClearClick: () -> Unit = {}
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (showHistory) {
            IconButton(
                onClick = onHistoryClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(historyTestTag)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ph_arrow_counter_clockwise),
                    contentDescription = stringResource(R.string.a2f_history_button),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (showClear) {
            IconButton(
                onClick = onClearClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(clearTestTag)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ph_x),
                    contentDescription = stringResource(R.string.a2f_clear_field),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun formatHistoryTimestamp(millis: Long): String {
    if (millis <= 0L) return ""
    return runCatching {
        SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(millis))
    }.getOrDefault("")
}

@Composable
private fun A2fHistoryPickerDialog(
    kind: A2fHistoryKind,
    websiteHistory: List<WebsiteHistoryItem>,
    totpHistory: List<TotpHistoryItem>,
    passkeyHistory: List<PasskeyHistoryItem>,
    onDismiss: () -> Unit,
    onPickWebsite: (WebsiteHistoryItem) -> Unit,
    onPickTotp: (TotpHistoryItem) -> Unit,
    onPickPasskey: (PasskeyHistoryItem) -> Unit
) {
    val titleRes = when (kind) {
        A2fHistoryKind.WEBSITE -> R.string.a2f_website_history_title
        A2fHistoryKind.TOTP -> R.string.a2f_totp_history_title
        A2fHistoryKind.PASSKEY -> R.string.a2f_passkey_history_title
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("a2f_history_dialog"),
        title = {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (kind) {
                    A2fHistoryKind.WEBSITE -> {
                        if (websiteHistory.isEmpty()) {
                            Text(
                                text = stringResource(R.string.a2f_history_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            websiteHistory.forEachIndexed { index, item ->
                                if (index > 0) HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                                A2fHistoryRow(
                                    primary = item.website,
                                    secondary = formatHistoryTimestamp(item.savedAtMillis),
                                    monospacePrimary = false,
                                    restoreTag = "a2f_history_restore_$index",
                                    onRestore = { onPickWebsite(item) }
                                )
                            }
                        }
                    }
                    A2fHistoryKind.TOTP -> {
                        if (totpHistory.isEmpty()) {
                            Text(
                                text = stringResource(R.string.a2f_history_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val unreadableLabel = stringResource(R.string.a2f_history_unreadable)
                            totpHistory.forEachIndexed { index, item ->
                                if (index > 0) HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                                val liveCode = remember(item.secretCipher) {
                                    SecretVault.decryptOrNull(item.secretCipher)
                                        ?.let { TotpGenerator.currentCodeFromBase32(it) }
                                        ?.let { code -> if (code.length == 6) "${code.substring(0, 3)} ${code.substring(3)}" else code }
                                        ?: unreadableLabel
                                }
                                A2fHistoryRow(
                                    primary = liveCode,
                                    secondary = formatHistoryTimestamp(item.savedAtMillis),
                                    monospacePrimary = true,
                                    restoreTag = "a2f_history_restore_$index",
                                    onRestore = { onPickTotp(item) }
                                )
                            }
                        }
                    }
                    A2fHistoryKind.PASSKEY -> {
                        if (passkeyHistory.isEmpty()) {
                            Text(
                                text = stringResource(R.string.a2f_history_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            passkeyHistory.forEachIndexed { index, item ->
                                if (index > 0) HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                                val meta = listOf(
                                    item.rpId.trim(),
                                    item.userName.trim(),
                                    formatHistoryTimestamp(item.savedAtMillis)
                                ).filter { it.isNotEmpty() }.joinToString(" · ")
                                A2fHistoryRow(
                                    primary = PasskeyNaming.shortId(item.credentialId),
                                    secondary = meta,
                                    monospacePrimary = true,
                                    restoreTag = "a2f_history_restore_$index",
                                    onRestore = { onPickPasskey(item) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun A2fHistoryRow(
    primary: String,
    secondary: String,
    monospacePrimary: Boolean,
    restoreTag: String,
    onRestore: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = primary,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                fontFamily = if (monospacePrimary) GeistMonoFamily else GeistFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (secondary.isNotEmpty()) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        OutlinedButton(
            shape = RoundedCornerShape(10.dp),
            onClick = onRestore,
            modifier = Modifier.testTag(restoreTag)
        ) {
            Text(stringResource(R.string.restore))
        }
    }
}

@Composable
internal fun FolderNameDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    hint: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialValue) { mutableStateOf(initialValue) }
    NoCopyProvider {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                shape = RoundedCornerShape(10.dp),
                value = name,
                onValueChange = { name = it },
                label = { Text(hint) },
                colors = dictFieldColors(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("folder_name_input")
            )
        },
        confirmButton = {
            Button(
                shape = RoundedCornerShape(10.dp),
                onClick = { onConfirm(name.trim()) },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("confirm_folder_name_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
    }
}

@Composable
internal fun ConfirmDeleteItemsDialog(
    entryCount: Int,
    folderCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val summary = buildList {
        if (folderCount > 0) add(stringResource(R.string.summary_folders, folderCount))
        if (entryCount > 0) add(stringResource(R.string.summary_words, entryCount))
    }.joinToString(stringResource(R.string.list_separator))

    NoCopyProvider {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.move_to_trash_title)) },
        text = { Text(stringResource(R.string.move_to_trash_message, summary)) },
        confirmButton = {
            OutlinedButton(
                shape = RoundedCornerShape(10.dp),
                onClick = onConfirm,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.testTag("confirm_delete_items_button")
            ) {
                Text(stringResource(R.string.move))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
    }
}


@Composable
internal fun MoveToSubfolderDialog(
    subfolders: List<String>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    NoCopyProvider {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.move_to_subfolder)) },
        text = {
            if (subfolders.isEmpty()) {
                Text(stringResource(R.string.no_subfolder_yet))
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    subfolders.forEach { path ->
                        OutlinedButton(
                            shape = RoundedCornerShape(10.dp),
                            onClick = { onPick(path) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("move_target_${path.replace('/', '_')}")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ph_folder),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(SettingsRepository.splitSubfolderPath(path)?.second ?: path)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
    }
}

/** Hanya tempel: salin, potong, dan pilih semua dimatikan. Dipakai di kolom frasa baru. */
private class PasteOnlyTextToolbar(private val delegate: TextToolbar) : TextToolbar {
    override val status: TextToolbarStatus get() = delegate.status
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) = delegate.showMenu(rect, null, onPasteRequested, null, null)
    override fun hide() = delegate.hide()
}

/**
 * Frasa BIP39 dalam bentuk kisi bernomor. Hanya tombol Salin Semua yang bisa menyalin; teks tidak bisa dipilih.
 */
@Composable
internal fun FrasaPhraseDialog(
    title: String,
    phrase: String,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val words = Bip39.wordsOf(phrase)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()).testTag("frasa_grid")
            ) {
                // 2 kolom agar kata panjang muat utuh (tanpa maxLines, jadi bisa turun baris bila perlu).
                words.chunked(2).forEachIndexed { rowIndex, row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max)
                    ) {
                        row.forEachIndexed { col, word ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                Text(
                                    text = "${rowIndex * 2 + col + 1}. $word",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = GeistMonoFamily,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                )
                            }
                        }
                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                shape = RoundedCornerShape(10.dp),
                onClick = {
                    clipboard.setText(AnnotatedString(words.joinToString(" ")))
                    Toast.makeText(context, context.getString(R.string.phrase_copied), Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.testTag("frasa_copy_all_button")
            ) {
                Text(stringResource(R.string.copy_all))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

/** Menu salin/potong/tempel dimatikan: isi field di dialog Kamus Pribadi tidak bisa disalin. */
private object NoCopyTextToolbar : TextToolbar {
    override val status: TextToolbarStatus get() = TextToolbarStatus.Hidden
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {}
    override fun hide() {}
}

@Composable
private fun NoCopyProvider(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTextToolbar provides NoCopyTextToolbar, content = content)
}

/**
 * Field mode baca (disabled): tidak bisa diketuk, tidak bisa ditekan lama, dan tidak bisa disalin.
 * Warna disamakan dengan mode aktif supaya tampilannya tidak berubah jadi abu-abu.
 */
@Composable
private fun dictFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    errorBorderColor = MaterialTheme.colorScheme.error,
    errorContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    disabledTextColor = MaterialTheme.colorScheme.onSurface,
    disabledBorderColor = MaterialTheme.colorScheme.outline,
    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
)
