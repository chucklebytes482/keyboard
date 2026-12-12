package runee.`fun`.keyboard.ui.vxenc

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.BackupCodec
import runee.`fun`.keyboard.ui.theme.GoogleGreen700

private enum class VxencMode { ENCRYPT, DECRYPT, CHANGE }

/** Layar Berkas VXENC: enkripsi, dekripsi, dan ganti sandi berkas dengan VXENC v1. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VxencScreen(modifier: Modifier = Modifier) {
    val vm: VxencViewModel = viewModel()
    val ui by vm.ui.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(VxencMode.ENCRYPT) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickFile(uri)
    }
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        vm.finishFileSave(uri)
    }
    LaunchedEffect(ui.saveName) {
        ui.saveName?.let { saveLauncher.launch(it) }
    }
    // Sandi dan hasil di memori dibuang saat layar ditinggalkan atau dibuat ulang.
    DisposableEffect(Unit) {
        onDispose { vm.lock() }
    }

    val busy = ui.busy
    val idle = !busy && ui.fileName != null

    fun resetFields() {
        password = ""
        confirm = ""
        newPassword = ""
    }

    fun selectMode(next: VxencMode) {
        mode = next
        resetFields()
        vm.clearError()
        vm.clearNotice()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("vxenc_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.vxenc_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (busy) {
            Text(
                text = stringResource(R.string.vxenc_busy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("vxenc_busy_text")
            )
        }
        ui.error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("vxenc_error_text")
            )
        }
        ui.notice?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = GoogleGreen700,
                modifier = Modifier.testTag("vxenc_notice_text")
            )
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                .testTag("vxenc_files_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModeChip(
                        label = stringResource(R.string.vxenc_mode_encrypt),
                        selected = mode == VxencMode.ENCRYPT,
                        enabled = !busy,
                        testTag = "vxenc_mode_encrypt",
                        onClick = { selectMode(VxencMode.ENCRYPT) }
                    )
                    ModeChip(
                        label = stringResource(R.string.vxenc_mode_decrypt),
                        selected = mode == VxencMode.DECRYPT,
                        enabled = !busy,
                        testTag = "vxenc_mode_decrypt",
                        onClick = { selectMode(VxencMode.DECRYPT) }
                    )
                    ModeChip(
                        label = stringResource(R.string.vxenc_mode_change),
                        selected = mode == VxencMode.CHANGE,
                        enabled = !busy,
                        testTag = "vxenc_mode_change",
                        onClick = { selectMode(VxencMode.CHANGE) }
                    )
                }

                Text(
                    text = stringResource(hintFor(mode)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = {
                        vm.clearNotice()
                        pickLauncher.launch(arrayOf("*/*"))
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("vxenc_pick_file")
                ) {
                    Text(stringResource(R.string.vxenc_pick_file))
                }

                Text(
                    text = ui.fileName ?: stringResource(R.string.vxenc_no_file),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("vxenc_file_name")
                )

                when (mode) {
                    VxencMode.ENCRYPT -> {
                        Text(
                            text = stringResource(R.string.vxenc_password_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SecretField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(R.string.vxenc_label_password),
                            testTag = "vxenc_password_field",
                            imeAction = ImeAction.Next,
                            enabled = !busy
                        )
                        SecretField(
                            value = confirm,
                            onValueChange = { confirm = it },
                            label = stringResource(R.string.vxenc_label_confirm),
                            testTag = "vxenc_confirm_field",
                            imeAction = ImeAction.Done,
                            enabled = !busy
                        )
                        Button(
                            onClick = {
                                vm.clearNotice()
                                vm.runEncrypt(password, confirm)
                                resetFields()
                            },
                            enabled = idle && BackupCodec.isValidNewPassword(password) &&
                                BackupCodec.trimPassword(confirm) == BackupCodec.trimPassword(password),
                            modifier = Modifier.fillMaxWidth().testTag("vxenc_run_encrypt")
                        ) {
                            Text(stringResource(R.string.vxenc_run_encrypt))
                        }
                    }
                    VxencMode.DECRYPT -> {
                        SecretField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(R.string.vxenc_label_password),
                            testTag = "vxenc_password_field",
                            imeAction = ImeAction.Done,
                            enabled = !busy
                        )
                        Button(
                            onClick = {
                                vm.clearNotice()
                                vm.runDecrypt(password)
                                resetFields()
                            },
                            enabled = idle && BackupCodec.isValidPassword(password),
                            modifier = Modifier.fillMaxWidth().testTag("vxenc_run_decrypt")
                        ) {
                            Text(stringResource(R.string.vxenc_run_decrypt))
                        }
                    }
                    VxencMode.CHANGE -> {
                        Text(
                            text = stringResource(R.string.vxenc_password_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SecretField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(R.string.vxenc_label_old_password),
                            testTag = "vxenc_old_password_field",
                            imeAction = ImeAction.Next,
                            enabled = !busy
                        )
                        SecretField(
                            value = newPassword,
                            onValueChange = { newPassword = it },
                            label = stringResource(R.string.vxenc_label_new_password),
                            testTag = "vxenc_new_password_field",
                            imeAction = ImeAction.Next,
                            enabled = !busy
                        )
                        SecretField(
                            value = confirm,
                            onValueChange = { confirm = it },
                            label = stringResource(R.string.vxenc_label_confirm),
                            testTag = "vxenc_confirm_field",
                            imeAction = ImeAction.Done,
                            enabled = !busy
                        )
                        Button(
                            onClick = {
                                vm.clearNotice()
                                vm.runChangePassword(password, newPassword, confirm)
                                resetFields()
                            },
                            enabled = idle && BackupCodec.isValidPassword(password) &&
                                BackupCodec.isValidNewPassword(newPassword) &&
                                BackupCodec.trimPassword(confirm) == BackupCodec.trimPassword(newPassword),
                            modifier = Modifier.fillMaxWidth().testTag("vxenc_run_change")
                        ) {
                            Text(stringResource(R.string.vxenc_run_change))
                        }
                    }
                }
            }
        }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        modifier = Modifier.testTag(testTag)
    )
}

@Composable
private fun SecretField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    testTag: String,
    imeAction: ImeAction,
    enabled: Boolean
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    )
}

private fun hintFor(mode: VxencMode): Int = when (mode) {
    VxencMode.ENCRYPT -> R.string.vxenc_hint_encrypt
    VxencMode.DECRYPT -> R.string.vxenc_hint_decrypt
    VxencMode.CHANGE -> R.string.vxenc_hint_change
}
