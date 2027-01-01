package runee.`fun`.keyboard.ui

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.annotation.RequiresApi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import runee.`fun`.keyboard.KeyboardApp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.DeviceDictionaryBackupManager
import runee.`fun`.keyboard.data.DeviceSyncResult
import runee.`fun`.keyboard.data.CxfPasskeyParser
import runee.`fun`.keyboard.data.GeminiResult
import runee.`fun`.keyboard.data.GeminiTextClient
import runee.`fun`.keyboard.data.WebAuthn
import runee.`fun`.keyboard.data.PasskeyAllowlistAddResult
import runee.`fun`.keyboard.data.PasskeyAllowlistEntry
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.model.SyncLocalState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ImeActivationStatus {
    DISABLED,
    ENABLED_NOT_DEFAULT,
    ACTIVE_DEFAULT
}

enum class DeviceSyncUiState { Locked, Syncing, Unlocked }

sealed class AiConnectionTestState {
    data object Idle : AiConnectionTestState()
    data object Testing : AiConnectionTestState()
    data class Success(val modelId: String, val latencyMs: Long) : AiConnectionTestState()
    data class Error(val message: String) : AiConnectionTestState()
}

class MainViewModel(
    private val settingsRepository: SettingsRepository,
    private val deviceBackupManager: DeviceDictionaryBackupManager? = null
) : ViewModel() {

    val settings: StateFlow<KeyboardSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), KeyboardSettings())

    val dictionary: StateFlow<List<PersonalDictionaryEntry>> = settingsRepository.dictionaryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val folders: StateFlow<List<String>> = settingsRepository.foldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val customPasskeyAllowlist: StateFlow<List<PasskeyAllowlistEntry>> =
        settingsRepository.customPasskeyAllowlistFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val syncLocalState: StateFlow<SyncLocalState> = settingsRepository.syncLocalStateFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SyncLocalState())

    private val _deviceSyncUiState = MutableStateFlow<DeviceSyncUiState>(DeviceSyncUiState.Locked)
    val deviceSyncUiState: StateFlow<DeviceSyncUiState> = _deviceSyncUiState.asStateFlow()

    private val _aiTestState = MutableStateFlow<AiConnectionTestState>(AiConnectionTestState.Idle)
    val aiTestState: StateFlow<AiConnectionTestState> = _aiTestState.asStateFlow()

    private val messages = Channel<String>(Channel.CONFLATED)
    val uiMessages = messages.receiveAsFlow()

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.syncLocalStateFlow.map { it.pendingChanges }.distinctUntilChanged(),
                deviceSyncUiState
            ) { pending, state ->
                pending && state == DeviceSyncUiState.Unlocked
            }.distinctUntilChanged().collectLatest { shouldSync ->
                if (shouldSync) {
                    delay(250L)
                    if (_deviceSyncUiState.value == DeviceSyncUiState.Unlocked &&
                        settingsRepository.getCurrentSyncLocalState().pendingChanges
                    ) {
                        syncDictionaryWithDevice()
                    }
                }
            }
        }
        // Saat aplikasi dibuka: buka cadangan otomatis memakai kata sandi tersimpan.
        viewModelScope.launch {
            val local = settingsRepository.getCurrentSyncLocalState()
            if (local.deviceBackupTreeUri.isNotEmpty() && local.hasSavedBackupPassword) {
                runBackupAction(notify = false) { it.autoUnlock() }
            }
        }
    }

    private val _imeStatus = MutableStateFlow(ImeActivationStatus.DISABLED)
    val imeStatus: StateFlow<ImeActivationStatus> = _imeStatus.asStateFlow()

    fun refreshImeStatus(context: Context) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val pkg = context.packageName
        val enabled = imm?.enabledInputMethodList?.any { it.packageName == pkg } == true
        val defaultIme = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull().orEmpty()
        val isDefault = defaultIme.startsWith("$pkg/")
        _imeStatus.value = when {
            isDefault -> ImeActivationStatus.ACTIVE_DEFAULT
            enabled -> ImeActivationStatus.ENABLED_NOT_DEFAULT
            else -> ImeActivationStatus.DISABLED
        }
    }

    fun upsertDictionaryEntry(
        word: String,
        shortcut: String,
        language: String,
        existingId: String? = null,
        folder: String = "",
        secretCipher: String? = null,
        email: String = "",
        website: String = "",
        frasaPhrase: String? = null,
        note: String = "",
        username: String = "",
        identity: String = "",
        clearWebsite: Boolean = false,
        clearSecret: Boolean = false,
        restoredSecretCipher: String? = null,
        clearPasskey: Boolean = false,
        restoredPasskeyId: String? = null
    ) {
        viewModelScope.launch {
            runCatching {
                settingsRepository.upsertDictionaryEntry(
                    word = word,
                    shortcut = shortcut,
                    language = language,
                    existingId = existingId,
                    folder = folder,
                    secretCipher = secretCipher,
                    email = email,
                    website = website,
                    frasaPhrase = frasaPhrase,
                    note = note,
                    username = username,
                    identity = identity,
                    clearWebsite = clearWebsite,
                    clearSecret = clearSecret,
                    restoredSecretCipher = restoredSecretCipher,
                    clearPasskey = clearPasskey,
                    restoredPasskeyId = restoredPasskeyId
                )
            }.onSuccess { mergedCount ->
                if (mergedCount > 0) {
                    messages.trySend(
                        KeyboardApp.getString(R.string.a2f_entries_merged, mergedCount)
                    )
                }
            }.onFailure {
                messages.trySend(it.message ?: KeyboardApp.getString(R.string.entry_not_saved))
            }
        }
    }

    /** Sekali klik: buat batch kata sandi untuk panjang 12, 24 berurutan ke subfolder permanen pwd. */
    fun generateAllPasswords() {
        viewModelScope.launch {
            runCatching {
                settingsRepository.generateAllLengthPasswordBatches(language = "id-ID")
            }.onSuccess { (saved, skipped) ->
                messages.trySend(KeyboardApp.getString(R.string.generator_saved_result, saved, skipped))
            }.onFailure {
                messages.trySend(it.message ?: KeyboardApp.getString(R.string.entry_not_saved))
            }
        }
    }

    fun regenerateDictionaryShortcuts() {
        viewModelScope.launch {
            runCatching {
                settingsRepository.regenerateAutoShortcuts()
            }.onFailure {
                messages.trySend(it.message ?: KeyboardApp.getString(R.string.shortcut_rebuild_failed))
            }
        }
    }

    fun restoreDictionaryEntries(entryIds: Set<String>) {
        viewModelScope.launch {
            settingsRepository.restoreFromTrash(entryIds)
        }
    }

    fun createDictionaryFolder(folderPath: String) {
        viewModelScope.launch {
            settingsRepository.createFolder(folderPath)
        }
    }

    fun createDictionarySubfolder(parentPath: String, name: String) {
        viewModelScope.launch {
            settingsRepository.createSubfolder(parentPath, name)
        }
    }

    fun moveDictionaryEntriesToSubfolder(entryIds: Set<String>, targetPath: String) {
        viewModelScope.launch {
            settingsRepository.moveEntriesToSubfolder(entryIds, targetPath)
        }
    }

    fun renameDictionaryFolder(oldPath: String, newName: String) {
        viewModelScope.launch {
            settingsRepository.renameFolder(oldPath, newName)
        }
    }

    fun deleteDictionaryItems(entryIds: Set<String>, folderPaths: Set<String>) {
        viewModelScope.launch {
            settingsRepository.deleteEntriesAndFolders(entryIds, folderPaths)
        }
    }

    /** Kata sandi kosong berarti memakai kata sandi tersimpan di perangkat. */
    fun unlockDeviceBackup(password: String) = runBackupAction(notify = true) {
        if (password.isEmpty()) it.autoUnlock() else it.unlockAndSync(password)
    }

    fun forgetDeviceBackupPassword() = runBackupAction(notify = false) {
        it.forgetPassword()
        DeviceSyncResult.Locked
    }

    fun lockDeviceBackup() = runBackupAction(notify = false) {
        it.lock()
        DeviceSyncResult.Locked
    }

    fun syncDictionaryWithDevice(notify: Boolean = false) {
        if (_deviceSyncUiState.value == DeviceSyncUiState.Unlocked) runBackupAction(notify) { it.syncNow() }
    }

    fun onDeviceBackupFolderGranted(treeUri: String) {
        viewModelScope.launch {
            withTimeoutOrNull(10_000L) {
                deviceSyncUiState.first { it != DeviceSyncUiState.Syncing }
            }
            if (_deviceSyncUiState.value == DeviceSyncUiState.Syncing) {
                _deviceSyncUiState.value = DeviceSyncUiState.Locked
            }
            runBackupAction(notify = false) {
                it.selectFolder(treeUri)
                DeviceSyncResult.Locked
            }
        }
    }

    fun showBackupMessage(message: String) { messages.trySend(message) }

    fun addCustomPasskeyAllowlistEntry(packageName: String, fingerprint: String) {
        viewModelScope.launch {
            val result = runCatching {
                settingsRepository.addCustomPasskeyAllowlistEntry(packageName, fingerprint)
            }.getOrNull()
            val messageRes = when (result) {
                PasskeyAllowlistAddResult.ADDED -> R.string.passkey_allowlist_added
                PasskeyAllowlistAddResult.INVALID_PACKAGE ->
                    R.string.passkey_allowlist_err_package
                PasskeyAllowlistAddResult.INVALID_FINGERPRINT ->
                    R.string.passkey_allowlist_err_fingerprint
                PasskeyAllowlistAddResult.DUPLICATE_BUILT_IN ->
                    R.string.passkey_allowlist_err_duplicate_built_in
                PasskeyAllowlistAddResult.DUPLICATE_CUSTOM ->
                    R.string.passkey_allowlist_err_duplicate_custom
                null -> R.string.entry_not_saved
            }
            messages.trySend(KeyboardApp.getString(messageRes))
        }
    }

    fun removeCustomPasskeyAllowlistEntry(packageName: String) {
        viewModelScope.launch {
            runCatching {
                settingsRepository.removeCustomPasskeyAllowlistEntry(packageName)
            }.onSuccess {
                messages.trySend(KeyboardApp.getString(R.string.passkey_allowlist_removed))
            }
        }
    }

    /**
     * Migrasi passkey dari penyedia kredensial lain di perangkat yang sama
     * (Credential Exchange/Credential Transfer). Hasilnya disimpan otomatis ke
     * entri email+domain yang sama; kunci privat langsung dienkripsi perangkat.
     */
    fun migratePasskeys(activityContext: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            messages.trySend(KeyboardApp.getString(R.string.passkey_migrate_unsupported))
            return
        }
        viewModelScope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                importPasskeys(activityContext)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun importPasskeys(activityContext: Context) {
            runCatching {
                val manager = androidx.credentials.providerevents.ProviderEventsManager
                    .create(activityContext)
                val request = androidx.credentials.providerevents.transfer.ImportCredentialsRequest(
                    credentialTypes = setOf(
                        androidx.credentials.providerevents.transfer.CredentialTypes
                            .CREDENTIAL_TYPE_PUBLIC_KEY
                    ),
                    knownExtensions = emptySet()
                )
                val response = manager.importCredentials(activityContext, request)
                val parsed = CxfPasskeyParser.parse(response.response.responseJson)
                withContext(Dispatchers.IO) {
                    var saved = 0
                    var skipped = parsed.skipped
                    for (passkey in parsed.passkeys) {
                        try {
                            settingsRepository.savePasskey(
                                credentialId = passkey.credentialId,
                                rpId = passkey.rpId,
                                userName = passkey.userName,
                                userDisplayName = passkey.userDisplayName,
                                userHandle = passkey.userHandle,
                                privateKeyPkcs8B64Url = WebAuthn.normalizePrivateKey(passkey.privateKey)
                            )
                            saved++
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            skipped++
                        }
                    }
                    saved to skipped
                }
            }.onSuccess { (saved, skipped) ->
                messages.trySend(KeyboardApp.getString(R.string.passkey_migrate_done, saved, skipped))
            }.onFailure { error ->
                if (error is CancellationException) throw error
                val messageRes = when (error) {
                    is androidx.credentials.providerevents.exception
                        .ImportCredentialsCancellationException ->
                        R.string.passkey_migrate_cancelled
                    is androidx.credentials.providerevents.exception
                        .ImportCredentialsNoExportOptionException ->
                        R.string.passkey_migrate_no_exporter
                    is androidx.credentials.providerevents.exception
                        .ImportCredentialsProviderConfigurationException,
                    is androidx.credentials.providerevents.exception
                        .ImportCredentialsSystemErrorException,
                    is androidx.credentials.providerevents.exception
                        .ImportCredentialsUnknownCallerException ->
                        R.string.passkey_migrate_unavailable
                    is androidx.credentials.providerevents.exception
                        .ImportCredentialsInvalidJsonException ->
                        R.string.passkey_migrate_invalid_data
                    else -> R.string.passkey_migrate_failed
                }
                messages.trySend(KeyboardApp.getString(messageRes))
            }
    }

    private fun runBackupAction(notify: Boolean, action: suspend (DeviceDictionaryBackupManager) -> DeviceSyncResult) {
        val manager = deviceBackupManager ?: return
        if (_deviceSyncUiState.value == DeviceSyncUiState.Syncing) return
        _deviceSyncUiState.value = DeviceSyncUiState.Syncing
        viewModelScope.launch {
            val result = try {
                action(manager)
            } catch (e: CancellationException) {
                _deviceSyncUiState.value = DeviceSyncUiState.Locked
                throw e
            } catch (_: Exception) {
                DeviceSyncResult.Error(KeyboardApp.getString(R.string.err_backup_process))
            }
            _deviceSyncUiState.value = if (result is DeviceSyncResult.Synced) DeviceSyncUiState.Unlocked else DeviceSyncUiState.Locked
            when (result) {
                is DeviceSyncResult.Error -> messages.trySend(result.message)
                is DeviceSyncResult.Synced -> if (notify) messages.trySend(result.message) else Unit
                DeviceSyncResult.Locked -> Unit
            }
        }
    }

    fun saveGeminiApiKey(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    settingsRepository.saveGeminiApiKey(clean)
                }
            }.onSuccess {
                _aiTestState.value = AiConnectionTestState.Idle
                messages.trySend(KeyboardApp.getString(R.string.ai_text_key_saved_msg))
            }.onFailure {
                messages.trySend(KeyboardApp.getString(R.string.ai_err_bad_response))
            }
        }
    }

    fun clearGeminiApiKey() {
        viewModelScope.launch {
            settingsRepository.clearGeminiApiKey()
            _aiTestState.value = AiConnectionTestState.Idle
            messages.trySend(KeyboardApp.getString(R.string.ai_text_key_removed_msg))
        }
    }

    fun testGeminiConnection(draftKey: String) {
        if (_aiTestState.value == AiConnectionTestState.Testing) return
        _aiTestState.value = AiConnectionTestState.Testing
        viewModelScope.launch {
            val keyToUse = draftKey.trim().ifEmpty {
                withContext(Dispatchers.IO) { settingsRepository.getGeminiApiKeyOrNull().orEmpty() }
            }
            if (keyToUse.isEmpty()) {
                _aiTestState.value = AiConnectionTestState.Error(
                    KeyboardApp.getString(R.string.ai_err_empty_key)
                )
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                GeminiTextClient.testConnection(keyToUse)
            }
            _aiTestState.value = when (result) {
                is GeminiResult.Success -> AiConnectionTestState.Success(result.modelId, result.latencyMs)
                is GeminiResult.Failure -> AiConnectionTestState.Error(formatGeminiError(result))
            }
        }
    }

    private fun formatGeminiError(failure: GeminiResult.Failure): String = when (failure.kind) {
        GeminiResult.ErrorKind.EMPTY_KEY -> KeyboardApp.getString(R.string.ai_err_empty_key)
        GeminiResult.ErrorKind.INVALID_KEY -> KeyboardApp.getString(R.string.ai_err_invalid_key, failure.httpCode)
        GeminiResult.ErrorKind.RATE_LIMITED -> KeyboardApp.getString(R.string.ai_err_rate_limited)
        GeminiResult.ErrorKind.TOO_LONG -> KeyboardApp.getString(R.string.ai_err_too_long, GeminiTextClient.MAX_INPUT_CHARS)
        GeminiResult.ErrorKind.NETWORK -> KeyboardApp.getString(R.string.ai_err_network)
        GeminiResult.ErrorKind.BAD_RESPONSE -> KeyboardApp.getString(R.string.ai_err_bad_response)
    }
}
