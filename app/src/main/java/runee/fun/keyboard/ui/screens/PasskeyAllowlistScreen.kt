package runee.`fun`.keyboard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.PasskeyAllowlist
import runee.`fun`.keyboard.data.PasskeyAllowlistAddResult
import runee.`fun`.keyboard.data.PasskeyAllowlistEntry

/**
 * Pengaturan allowlist passkey: entri bawaan hanya tampil, entri kustom
 * pemilik bisa ditambah/dihapus. Daftar datar borderless (06-ui.md §4);
 * nilai teknis (paket, sidik jari) memakai Geist Mono lewat labelSmall.
 */
@Composable
fun PasskeyAllowlistScreen(
    customEntries: List<PasskeyAllowlistEntry>,
    onAddEntry: (packageName: String, fingerprint: String) -> Unit,
    onRemoveEntry: (packageName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var packageInput by rememberSaveable { mutableStateOf("") }
    var fingerprintInput by rememberSaveable { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(vertical = 8.dp)
                .testTag("passkey_allowlist_list")
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("passkey_allowlist_warning"),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ph_shield),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = stringResource(R.string.passkey_allowlist_warning),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item { AllowlistSectionTitle(stringResource(R.string.passkey_allowlist_built_in)) }
            items(
                PasskeyAllowlist.BUILT_IN,
                key = { "built-in:${it.packageName}:${it.certFingerprintSha256}" }
            ) { entry ->
                AllowlistEntryRow(
                    entry = entry,
                    removable = false,
                    onRemove = {},
                    testTag = "passkey_allowlist_built_in_${entry.packageName.replace('.', '_')}_" +
                        entry.certFingerprintSha256.replace(":", "").take(8).lowercase()
                )
            }

            item { AllowlistGroupDivider() }
            item { AllowlistSectionTitle(stringResource(R.string.passkey_allowlist_custom)) }
            if (customEntries.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.passkey_allowlist_custom_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("passkey_allowlist_custom_empty")
                    )
                }
            } else {
                items(customEntries, key = { "custom:${it.packageName}" }) { entry ->
                    AllowlistEntryRow(
                        entry = entry,
                        removable = true,
                        onRemove = { onRemoveEntry(entry.packageName) },
                        testTag = "passkey_allowlist_custom_${entry.packageName.replace('.', '_')}"
                    )
                }
            }

            item { AllowlistGroupDivider() }
            item { AllowlistSectionTitle(stringResource(R.string.passkey_allowlist_add_title)) }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = packageInput,
                        onValueChange = {
                            packageInput = it
                            errorRes = null
                        },
                        label = { Text(stringResource(R.string.passkey_allowlist_package_label)) },
                        placeholder = { Text(stringResource(R.string.passkey_allowlist_package_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Uri
                        ),
                        colors = allowlistFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("passkey_allowlist_package_input")
                    )
                    OutlinedTextField(
                        value = fingerprintInput,
                        onValueChange = {
                            fingerprintInput = it
                            errorRes = null
                        },
                        label = { Text(stringResource(R.string.passkey_allowlist_fingerprint_label)) },
                        placeholder = { Text(stringResource(R.string.passkey_allowlist_fingerprint_hint)) },
                        singleLine = false,
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Ascii
                        ),
                        colors = allowlistFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("passkey_allowlist_fingerprint_input")
                    )
                    errorRes?.let { res ->
                        Text(
                            text = stringResource(res),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("passkey_allowlist_error")
                        )
                    }
                    Button(
                        onClick = {
                            val (result, entry) = PasskeyAllowlist.validateNewEntry(
                                customEntries, packageInput, fingerprintInput
                            )
                            if (entry != null) {
                                onAddEntry(entry.packageName, entry.certFingerprintSha256)
                                packageInput = ""
                                fingerprintInput = ""
                                errorRes = null
                            } else {
                                errorRes = when (result) {
                                    PasskeyAllowlistAddResult.INVALID_PACKAGE ->
                                        R.string.passkey_allowlist_err_package
                                    PasskeyAllowlistAddResult.INVALID_FINGERPRINT ->
                                        R.string.passkey_allowlist_err_fingerprint
                                    PasskeyAllowlistAddResult.DUPLICATE_BUILT_IN ->
                                        R.string.passkey_allowlist_err_duplicate_built_in
                                    PasskeyAllowlistAddResult.DUPLICATE_CUSTOM ->
                                        R.string.passkey_allowlist_err_duplicate_custom
                                    PasskeyAllowlistAddResult.ADDED -> null
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("passkey_allowlist_add_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ph_plus),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            stringResource(R.string.passkey_allowlist_add),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun allowlistFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline
)

@Composable
private fun AllowlistSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun AllowlistGroupDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outline,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun AllowlistEntryRow(
    entry: PasskeyAllowlistEntry,
    removable: Boolean,
    onRemove: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag(testTag)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ph_lock),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.packageName, // teks-teknis
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            SelectionContainer {
                Text(
                    text = entry.certFingerprintSha256, // teks-teknis
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (removable) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(
                        "passkey_allowlist_delete_${entry.packageName.replace('.', '_')}"
                    )
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ph_trash),
                    contentDescription = stringResource(
                        R.string.passkey_allowlist_delete, entry.packageName
                    ),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
