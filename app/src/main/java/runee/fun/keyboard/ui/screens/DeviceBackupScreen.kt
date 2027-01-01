package runee.`fun`.keyboard.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.DeviceDictionaryBackupManager
import runee.`fun`.keyboard.data.backup.BackupPasswordRules
import runee.`fun`.keyboard.ui.DeviceSyncUiState

@Composable
fun DeviceBackupSheetContent(
    folderUri: String,
    state: DeviceSyncUiState,
    snackbarState: SnackbarHostState,
    onFolderAuthorized: (String) -> Unit,
    onUnlock: (String) -> Unit,
    onSync: () -> Unit,
    onLock: () -> Unit,
    onMessage: (String) -> Unit,
    hasSavedPassword: Boolean = false,
    onForgetPassword: () -> Unit = {},
    onMigratePasskeys: () -> Unit = {}
) {
    val resolver = LocalContext.current.contentResolver
    val documentsStartUri = android.provider.DocumentsContract.buildDocumentUri(
        "com.android.externalstorage.documents", DeviceDictionaryBackupManager.DOCUMENTS_VOLUME_ID
    )
    val folderInvalidMessage = stringResource(R.string.device_backup_folder_invalid)
    val permissionDeniedMessage = stringResource(R.string.device_backup_permission_denied)
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val chosen = uri.toString()
            if (!DeviceDictionaryBackupManager.isValidFolderTreeUri(chosen)) {
                onMessage(folderInvalidMessage)
            } else {
                try {
                    resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    onFolderAuthorized(chosen)
                } catch (_: SecurityException) {
                    onMessage(permissionDeniedMessage)
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().imePadding()) {
        DeviceBackupSheetBody(
            folder = DeviceDictionaryBackupManager.folderPath(folderUri),
            state = state,
            hasSavedPassword = hasSavedPassword,
            onForgetPassword = onForgetPassword,
            onRequestFolderAccess = {
                folderPicker.launch(documentsStartUri)
            },
            onUnlock = onUnlock,
            onSync = onSync,
            onLock = onLock,
            onMigratePasskeys = onMigratePasskeys,
            modifier = Modifier.weight(1f, fill = false)
        )
        SnackbarHost(snackbarState, modifier = Modifier.fillMaxWidth())
    }
}

private const val SAVED_PASSWORD_MASK = "••••••••"

@Composable
internal fun DeviceBackupSheetBody(
    folder: String?,
    state: DeviceSyncUiState,
    onRequestFolderAccess: () -> Unit,
    onUnlock: (String) -> Unit,
    onSync: () -> Unit,
    onLock: () -> Unit,
    modifier: Modifier = Modifier,
    hasSavedPassword: Boolean = false,
    onForgetPassword: () -> Unit = {},
    onMigratePasskeys: () -> Unit = {}
) {
    val syncing = state == DeviceSyncUiState.Syncing
    val unlocked = state == DeviceSyncUiState.Unlocked
    var password by remember(folder) { mutableStateOf("") }
    val passwordValid = BackupPasswordRules.isValidPassword(password)
    // Permukaan datar tanpa kartu berbatas (06-ui.md §4): seksi langsung di
    // atas permukaan sheet, divider hairline hanya antar kelompok.
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.device_backup), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.device_backup_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(
            modifier = Modifier.fillMaxWidth().testTag("device_backup_path_card"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(stringResource(R.string.device_backup_location), style = MaterialTheme.typography.labelLarge)
            SelectionContainer {
                Text(
                    if (folder == null) stringResource(R.string.device_backup_location_empty) else "$folder/${DeviceDictionaryBackupManager.BACKUP_FOLDER_NAME}/${DeviceDictionaryBackupManager.FILE_NAME}", // teks-teknis
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("device_backup_path_text")
                )
            }
            OutlinedButton(
                onClick = onRequestFolderAccess, enabled = !syncing,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("device_grant_folder_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ph_folder_open),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Text(stringResource(R.string.device_backup_pick_folder), modifier = Modifier.padding(start = 8.dp))
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
        Text(
            when (state) {
                DeviceSyncUiState.Locked -> stringResource(R.string.device_backup_state_locked)
                DeviceSyncUiState.Syncing -> stringResource(R.string.device_backup_state_syncing)
                DeviceSyncUiState.Unlocked -> stringResource(R.string.device_backup_state_unlocked)
            },
            style = MaterialTheme.typography.labelLarge
        )
        // Kata sandi selalu tersembunyi: tanpa tombol lihat, tanpa salin dari kolom.
        if (!unlocked) OutlinedTextField(
            value = if (hasSavedPassword) SAVED_PASSWORD_MASK else password,
            onValueChange = { if (!hasSavedPassword) password = it },
            enabled = folder != null && !syncing && !hasSavedPassword,
            modifier = Modifier.fillMaxWidth().testTag("device_backup_password"),
            label = { Text(stringResource(R.string.device_backup_password_label)) },
            singleLine = true,
            isError = !hasSavedPassword && password.isNotEmpty() && !passwordValid,
            supportingText = {
                Text(
                    when {
                        hasSavedPassword -> stringResource(R.string.device_backup_password_autofilled)
                        password.isNotEmpty() && !passwordValid -> stringResource(R.string.device_backup_password_too_long)
                        else -> stringResource(R.string.device_backup_password_hint)
                    }
                )
            },
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                errorContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                errorBorderColor = MaterialTheme.colorScheme.error
            ),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        if (hasSavedPassword && !unlocked) TextButton(
            onClick = onForgetPassword, enabled = !syncing,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("device_forget_password_button")
        ) { Text(stringResource(R.string.device_backup_forget_password)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    if (unlocked) onSync() else {
                        // Kata sandi kosong: sheet memakai kata sandi tersimpan di perangkat.
                        val submitted = if (hasSavedPassword) "" else password
                        password = ""
                        onUnlock(submitted)
                    }
                },
                enabled = folder != null && !syncing && (unlocked || hasSavedPassword || passwordValid),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("device_sync_button")
            ) {
                if (syncing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(if (unlocked) stringResource(R.string.device_backup_sync_now) else stringResource(R.string.device_backup_unlock_and_sync))
            }
            IconButton(onClick = onLock, enabled = unlocked, modifier = Modifier.size(48.dp).testTag("device_lock_button")) {
                Icon(
                    painter = painterResource(R.drawable.ic_ph_lock),
                    contentDescription = stringResource(R.string.device_backup_lock_description),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
        Text(stringResource(R.string.passkey_title), style = MaterialTheme.typography.labelLarge)
        Text(
            stringResource(R.string.passkey_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            onClick = onMigratePasskeys, enabled = !syncing,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("passkey_migrate_button")
        ) { Text(stringResource(R.string.passkey_migrate)) }
        Text(
            stringResource(R.string.device_backup_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
