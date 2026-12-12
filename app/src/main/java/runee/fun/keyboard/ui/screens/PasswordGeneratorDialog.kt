package runee.`fun`.keyboard.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.PasswordGenerator

/**
 * Generator kata sandi massal: pilih panjang, lihat 26 kata, lalu pilih folder tujuan.
 * folderOptions hanya berisi subfolder pwd. Simpan tidak aktif sebelum folder dipilih.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PasswordGeneratorDialog(
    folderOptions: List<String>,
    onDismiss: () -> Unit,
    onSave: (folder: String, words: List<String>) -> Unit
) {
    var length by remember { mutableStateOf(12) }
    var batch by remember { mutableStateOf(0) }
    var folder by remember { mutableStateOf<String?>(null) }
    // Batch baru dibuat saat panjang berubah atau tombol acak ulang ditekan.
    val words = remember(length, batch) { PasswordGenerator.generateBulk(length) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.password_generator)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.generator_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(stringResource(R.string.generator_length), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    for (n in PasswordGenerator.MIN_LENGTH..PasswordGenerator.MAX_LENGTH) {
                        FilterChip(
                            selected = length == n,
                            onClick = { length = n },
                            label = { Text(n.toString(), maxLines = 1) },
                            modifier = Modifier.testTag("generator_length_$n")
                        )
                    }
                }

                Text(stringResource(R.string.generator_target_folder), style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    folderOptions.forEach { option ->
                        FilterChip(
                            selected = folder == option,
                            onClick = { folder = option },
                            label = { Text(option.replace("/", " / "), maxLines = 1) },
                            modifier = Modifier.testTag("generator_folder_${option.replace('/', '_')}")
                        )
                    }
                }
                if (folderOptions.isEmpty()) {
                    Text(
                        stringResource(R.string.generator_no_subfolder),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("generator_no_subfolder")
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.generator_preview),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { batch++ },
                        modifier = Modifier.testTag("generator_regenerate_button")
                    ) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = stringResource(R.string.generator_regenerate)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().height(200.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        words.forEach { word ->
                            Text(
                                text = word,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { folder?.let { onSave(it, words) } },
                enabled = folder != null,
                modifier = Modifier.testTag("generator_save_button")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
