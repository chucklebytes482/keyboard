package runee.`fun`.keyboard.ui.screens

import androidx.compose.ui.res.stringResource
import runee.`fun`.keyboard.R

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import runee.`fun`.keyboard.data.PasswordGenerator
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.SnipUrl
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.SecretVault
import androidx.compose.ui.platform.LocalContext
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import runee.`fun`.keyboard.data.TotpGenerator
import kotlinx.coroutines.delay
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry

@Composable
fun DictionaryScreen(
    settings: KeyboardSettings,
    dictionary: List<PersonalDictionaryEntry>,
    folders: List<String> = emptyList(),
    onUpsertEntry: (word: String, shortcut: String, language: String, existingId: String?, folder: String, secretCipher: String?, email: String, website: String, frasaPhrase: String?, note: String) -> Unit,
    onRestoreEntries: (entryIds: Set<String>) -> Unit = {},
    onRegenerateShortcuts: () -> Unit = {},
    onCreateFolder: (folderPath: String) -> Unit = {},
    onRenameFolder: (oldPath: String, newName: String) -> Unit = { _, _ -> },
    onDeleteItems: (entryIds: Set<String>, folderPaths: Set<String>) -> Unit = { _, _ -> },
    onCreateSubfolder: (parentPath: String, name: String) -> Unit = { _, _ -> },
    onMoveEntriesToSubfolder: (entryIds: Set<String>, targetPath: String) -> Unit = { _, _ -> },
    onGeneratePasswords: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var dictSearchQuery by rememberSaveable { mutableStateOf("") }
    var currentFolderPath by rememberSaveable { mutableStateOf("") }
    // Subfolder yang dibuka dari tmp ("pwd/Nama"); kosong berarti tmp root. Hanya dipakai saat di tmp.
    var trashFolderOrigin by rememberSaveable { mutableStateOf("") }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedEntryIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedFolderPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<PersonalDictionaryEntry?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewSubfolderDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var renamingFolderPath by remember { mutableStateOf<String?>(null) }
    var deleteRequest by remember { mutableStateOf<Pair<Set<String>, Set<String>>?>(null) }
    // Frasa yang sedang dilihat: judul (kata pertama) + frasa penuh. Null jika dialog tertutup.
    var viewingPhrase by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun clearSelection() {
        selectionMode = false
        selectedEntryIds = emptySet()
        selectedFolderPaths = emptySet()
    }

    BackHandler(enabled = selectionMode || currentFolderPath.isNotEmpty()) {
        when {
            selectionMode -> clearSelection()
            trashFolderOrigin.isNotEmpty() -> {
                trashFolderOrigin = ""
            }
            currentFolderPath.isNotEmpty() -> {
                currentFolderPath = SettingsRepository.parentFolderOf(currentFolderPath)
            }
        }
    }

    val allOrderedFolders = remember(folders, dictionary) {
        SettingsRepository.normalizeOrderedFolders(folders, dictionary)
    }
    // Folder snip (termasuk subfolder-nya) dan env memakai urutan entri terbaru lebih dulu.
    val inSnipFolder = mainFolderOf(currentFolderPath) == SettingsRepository.FOLDER_BALASAN_CEPAT
    val inEnvFolder = mainFolderOf(currentFolderPath) == SettingsRepository.FOLDER_ENV
    val activeEntriesAll = remember(dictionary) {
        dictionary.filter { !it.deleted }
    }
    val inTrashFolder = currentFolderPath == SettingsRepository.FOLDER_SAMPAH

    // Subfolder yang dihapus tampil sebagai kartu di tmp: jalur asalnya "pwd/Nama" di trashedFrom.
    val trashedSubfolders = remember(activeEntriesAll) {
        activeEntriesAll
            .filter { SettingsRepository.normalizeFolderPath(it.folder) == SettingsRepository.FOLDER_SAMPAH }
            .map { SettingsRepository.normalizeFolderListItem(it.trashedFrom) }
            .filter { SettingsRepository.splitSubfolderPath(it) != null }
            .distinct()
            .sorted()
    }
    val inTrashRoot = inTrashFolder && trashFolderOrigin.isEmpty()
    val trashCards = if (inTrashRoot && dictSearchQuery.isBlank()) trashedSubfolders else emptyList()
    val openTrashCount = if (trashFolderOrigin.isNotEmpty()) activeEntriesAll.count { trashedFromOrigin(it, trashFolderOrigin) } else 0

    // Subfolder tmp yang dibuka lalu kosong (semua isinya dipulihkan): kembali ke tmp.
    LaunchedEffect(trashFolderOrigin, openTrashCount) {
        if (trashFolderOrigin.isNotEmpty() && openTrashCount == 0) trashFolderOrigin = ""
    }
    // Keluar dari tmp menutup subfolder Sampah yang sedang dibuka.
    LaunchedEffect(currentFolderPath) {
        if (currentFolderPath != SettingsRepository.FOLDER_SAMPAH) trashFolderOrigin = ""
    }
    // Folder utama dari jalur yang sedang dibuka: "pwd/Nama" -> "pwd", selain itu sama dengan dirinya sendiri.
    val currentMainFolder = mainFolderOf(currentFolderPath)

    val q = dictSearchQuery.trim().lowercase()
    val isSearching = q.isNotEmpty()

    // Flat folders only: shown at Utama (root) or during global search; never nested inside another folder
    val visibleFolders = remember(allOrderedFolders, currentFolderPath, q, isSearching, inSnipFolder) {
        when {
            isSearching -> allOrderedFolders.filter { it.lowercase().contains(q) }
            currentFolderPath.isEmpty() -> allOrderedFolders.filter { !it.contains('/') }
            else -> {
                val children = allOrderedFolders.filter { SettingsRepository.parentFolderOf(it) == currentFolderPath }
                if (inSnipFolder) children.sortedBy { it.lowercase() } else children
            }
        }
    }

    // Entri di subfolder pwd/snip bisa dipindah ke subfolder lain atau kembali ke folder utama yang sama.
    // Subfolder permanen generator (pwd/8, pwd/12, pwd/24) dan isinya tidak boleh dipindah masuk atau keluar.
    val inPermanentGeneratorSubfolder = SettingsRepository.isPermanentGeneratorSubfolder(currentFolderPath)
    val canMoveHere = currentMainFolder in SettingsRepository.SUBFOLDER_PARENTS &&
        !isSearching &&
        !inPermanentGeneratorSubfolder
    val moveTargets = remember(allOrderedFolders, currentFolderPath, currentMainFolder, canMoveHere) {
        if (canMoveHere) {
            (listOf(currentMainFolder) + allOrderedFolders.filter {
                SettingsRepository.parentFolderOf(it) == currentMainFolder &&
                    !SettingsRepository.isPermanentGeneratorSubfolder(it)
            }).filter { it != currentFolderPath }
        } else {
            emptyList()
        }
    }
    val moveAction: (() -> Unit)? = if (canMoveHere) ({ showMoveDialog = true }) else null

    val completedGeneratorLengths = remember(activeEntriesAll) {
        SettingsRepository.completedGeneratorLengths(activeEntriesAll)
    }
    val allGeneratorCompleted = completedGeneratorLengths.containsAll(PasswordGenerator.LENGTH_OPTIONS)

    // Entries visible in current folder (or global search across all folders), shortcut-bearing entries first.
    // Entri A2F dengan website diurutkan menurut domain utama (google.com -> "google"), lalu kata.
    val visibleEntries = remember(activeEntriesAll, currentFolderPath, q, isSearching, inSnipFolder, inEnvFolder) {
        val comparator = compareByDescending<PersonalDictionaryEntry> { it.shortcut.isNotBlank() }
            .thenBy { if (SettingsRepository.mainDomainSortKey(it).isEmpty()) 1 else 0 }
            .thenBy { SettingsRepository.mainDomainSortKey(it) }
            .thenBy { it.word.lowercase() }
        if (isSearching) {
            // Mengetik nama folder persis (mis. "num") menampilkan semua entri folder itu.
            val exactFolder = allOrderedFolders.firstOrNull { it.lowercase() == q }
            activeEntriesAll
                .filter { entry ->
                    val norm = SettingsRepository.entryFolderPath(entry)
                    norm != SettingsRepository.FOLDER_SAMPAH && (
                        (exactFolder != null && entryInFolder(entry, exactFolder)) ||
                            entry.word.lowercase().contains(q) ||
                            entry.shortcut.lowercase().contains(q) ||
                            entry.folder.lowercase().contains(q)
                        )
                }
                .sortedWith(comparator)
        } else if (inTrashFolder && trashFolderOrigin.isNotEmpty()) {
            // Isi kartu subfolder tmp: hanya entri yang berasal dari jalur itu.
            activeEntriesAll
                .filter { trashedFromOrigin(it, trashFolderOrigin) }
                .sortedWith(comparator)
        } else {
            val folderEntries = activeEntriesAll.filter { entry ->
                SettingsRepository.entryFolderPath(entry) == currentFolderPath &&
                    !(inTrashFolder && trashedFromSubfolder(entry))
            }
            if (inSnipFolder || inEnvFolder) {
                folderEntries.sortedWith(
                    compareByDescending<PersonalDictionaryEntry> { it.updatedAtMillis }
                        .thenBy { it.word.lowercase() }
                        .thenBy { it.id }
                )
            } else {
                folderEntries.sortedWith(comparator)
            }
        }
    }

    // Folder phrs dan num tampil dalam 2 kolom grid.
    val gridFolder = SettingsRepository.normalizeFolderPath(currentFolderPath)
    val twoColumnGridMode = !isSearching &&
        (gridFolder == SettingsRepository.FOLDER_PHRS || gridFolder == SettingsRepository.FOLDER_NOMOR)

    val folderEntryCountMap = remember(allOrderedFolders, activeEntriesAll) {
        allOrderedFolders.associateWith { folderName ->
            activeEntriesAll.count { entryInFolder(it, folderName) }
        }
    }

    // Kartu subfolder tmp ikut bisa dipilih; folder utama dan subfolder permanen generator (pwd/8, 12, 24) tidak.
    val selectableFolders = remember(visibleFolders, trashCards) {
        visibleFolders.filterNot {
            SettingsRepository.isPrimaryFolder(it) || SettingsRepository.isPermanentGeneratorSubfolder(it)
        } + trashCards
    }
    val selectableEntries = remember(visibleEntries) {
        visibleEntries.filterNot { SettingsRepository.isPermanentGeneratorEntry(it) }
    }
    val totalCount = activeEntriesAll.size
    val totalSelectedCount = selectedEntryIds.size + selectedFolderPaths.size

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
                .padding(horizontal = 16.dp)
                .testTag("dictionary_list"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = dictSearchQuery,
                    onValueChange = { dictSearchQuery = it },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_dictionary))
                    },
                    trailingIcon = {
                        if (dictSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { dictSearchQuery = "" },
                                modifier = Modifier.testTag("clear_dictionary_search_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_dictionary_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dictionary_search_input")
                )
            }

            if (currentFolderPath.isNotEmpty() && !isSearching) {
                item {
                    FolderBreadcrumbBar(
                        currentFolderPath = currentFolderPath,
                        onNavigateToFolder = { target ->
                            clearSelection()
                            currentFolderPath = target
                        },
                        openSubfolder = trashFolderOrigin,
                        onOpenParent = {
                            clearSelection()
                            trashFolderOrigin = ""
                        }
                    )
                }
            }

            if (selectionMode) {
                item {
                    SelectionActionBar(
                        selectedCount = totalSelectedCount,
                        inTrash = inTrashFolder,
                        onRestoreSelected = {
                            // Kartu subfolder yang dipilih ikut dipulihkan beserta seluruh isinya.
                            val restoreIds = selectedEntryIds + activeEntriesAll
                                .filter { entry -> selectedFolderPaths.any { trashedFromOrigin(entry, it) } }
                                .map { it.id }
                            if (restoreIds.isNotEmpty()) {
                                onRestoreEntries(restoreIds)
                                clearSelection()
                            }
                        },
                        onSelectAll = {
                            selectedFolderPaths = selectableFolders.toSet()
                            selectedEntryIds = selectableEntries.map { it.id }.toSet()
                        },
                        onDeleteSelected = {
                            if (totalSelectedCount > 0) {
                                deleteRequest = selectedEntryIds to selectedFolderPaths
                            }
                        },
                        onMoveSelected = moveAction,
                        moveEnabled = selectedEntryIds.isNotEmpty() && moveTargets.isNotEmpty(),
                        onClose = { clearSelection() }
                    )
                }
            } else if (currentFolderPath.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentFolderPath.isEmpty()) {
                                    stringResource(R.string.dict_summary, totalCount, allOrderedFolders.size)
                                } else {
                                    stringResource(R.string.word_count, visibleEntries.size)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.hold_item_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (currentFolderPath.isEmpty()) {
                            OutlinedButton(
                                onClick = { showNewFolderDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("add_folder_button")
                            ) {
                                Icon(
                                    Icons.Default.CreateNewFolder,
                                    contentDescription = stringResource(R.string.folder),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (currentFolderPath == SettingsRepository.FOLDER_KATA_SANDI && !allGeneratorCompleted) {
                            OutlinedButton(
                                onClick = { onGeneratePasswords() },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("add_generator_button")
                            ) {
                                Icon(
                                    Icons.Default.Shuffle,
                                    contentDescription = stringResource(R.string.password_generator),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (currentFolderPath in SettingsRepository.SUBFOLDER_PARENTS) {
                            OutlinedButton(
                                onClick = { showNewSubfolderDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("add_subfolder_button")
                            ) {
                                Icon(
                                    Icons.Default.FolderOpen,
                                    contentDescription = stringResource(R.string.subfolder),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (!inTrashFolder) Button(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("add_dictionary_button")
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = stringResource(R.string.word),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (visibleFolders.isEmpty() && visibleEntries.isEmpty() && trashCards.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (currentFolderPath.isNotEmpty()) Icons.Default.Folder else Icons.Default.Book,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = when {
                                    isSearching -> stringResource(R.string.dict_no_match, dictSearchQuery)
                                    currentFolderPath.isNotEmpty() -> stringResource(R.string.dict_folder_empty, currentFolderPath)
                                    else -> stringResource(R.string.dict_empty)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // 0. Kartu subfolder yang dihapus (tmp root): ketuk untuk membuka isinya, tanpa ganti nama.
                items(trashCards, key = { "trashcard:$it" }) { origin ->
                    val isSelected = origin in selectedFolderPaths
                    FolderRowCard(
                        folderName = origin,
                        entryCount = activeEntriesAll.count { trashedFromOrigin(it, origin) },
                        selectionMode = selectionMode,
                        selected = isSelected,
                        renamable = false,
                        onTap = {
                            if (selectionMode) {
                                selectedFolderPaths = if (isSelected) {
                                    selectedFolderPaths - origin
                                } else {
                                    selectedFolderPaths + origin
                                }
                            } else {
                                trashFolderOrigin = origin
                            }
                        },
                        onLongPress = {
                            selectionMode = true
                            selectedFolderPaths = selectedFolderPaths + origin
                        },
                        onRename = {}
                    )
                }

                // 1. Folder rows (Utama: 8 permanent primary folders -> Custom folders newest-first, single-level only)
                items(visibleFolders, key = { "folder:$it" }) { folderName ->
                    val entryCount = folderEntryCountMap[folderName] ?: 0
                    val isProtectedFolder = SettingsRepository.isPrimaryFolder(folderName) ||
                        SettingsRepository.isPermanentGeneratorSubfolder(folderName)
                    val isSelected = !isProtectedFolder && folderName in selectedFolderPaths
                    FolderRowCard(
                        folderName = folderName,
                        label = if (isSearching) folderName else (SettingsRepository.splitSubfolderPath(folderName)?.second ?: folderName),
                        entryCount = entryCount,
                        selectionMode = selectionMode,
                        selected = isSelected,
                        renamable = !isProtectedFolder,
                        onTap = {
                            if (selectionMode) {
                                if (!isProtectedFolder) {
                                    selectedFolderPaths = if (isSelected) {
                                        selectedFolderPaths - folderName
                                    } else {
                                        selectedFolderPaths + folderName
                                    }
                                }
                            } else {
                                dictSearchQuery = ""
                                currentFolderPath = folderName
                            }
                        },
                        onLongPress = {
                            if (!isProtectedFolder) {
                                selectionMode = true
                                selectedFolderPaths = selectedFolderPaths + folderName
                            }
                        },
                        onRename = {
                            if (!isProtectedFolder) {
                                renamingFolderPath = folderName
                            }
                        }
                    )
                }

                // 2. Entry rows (unfoldered entries below folders at Utama, or entries inside currentFolderPath)
                // Folder frasa (tanpa pencarian): dua kartu per baris. Folder lain tetap satu kolom.
                val entryCard: @Composable (PersonalDictionaryEntry, Modifier) -> Unit = { entry, cardModifier ->
                    val isPermanentEntry = SettingsRepository.isPermanentGeneratorEntry(entry)
                    val isSelected = !isPermanentEntry && entry.id in selectedEntryIds
                    DictionaryItemCard(
                        entry = entry,
                        showFolderBadge = isSearching,
                        folderBadgeText = SettingsRepository.entryFolderPath(entry),
                        selectionMode = selectionMode,
                        selected = isSelected,
                        selectable = !isPermanentEntry,
                        url = SnipUrl.urlFor(SettingsRepository.entryFolderPath(entry), entry.word),
                        onTap = {
                            if (selectionMode) {
                                if (!isPermanentEntry) {
                                    selectedEntryIds = if (isSelected) {
                                        selectedEntryIds - entry.id
                                    } else {
                                        selectedEntryIds + entry.id
                                    }
                                }
                            } else if (SettingsRepository.normalizeFolderPath(entry.folder) != SettingsRepository.FOLDER_KATA_SANDI) {
                                editingEntry = entry
                            }
                        },
                        onLongPress = {
                            if (!isPermanentEntry) {
                                selectionMode = true
                                selectedEntryIds = selectedEntryIds + entry.id
                            }
                        },
                        modifier = cardModifier
                    )
                }
                if (twoColumnGridMode) {
                    items(visibleEntries.chunked(2), key = { row -> "entryrow:${row.first().id}" }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { entry -> entryCard(entry, Modifier.weight(1f)) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    items(visibleEntries, key = { "entry:${it.id}" }) { entry ->
                        entryCard(entry, Modifier)
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    val dialogFolder = SettingsRepository.normalizeFolderPath(editingEntry?.folder ?: currentFolderPath)
    val dialogOrigin = SettingsRepository.normalizeFolderPath(editingEntry?.trashedFrom)
    if (showAddDialog || editingEntry != null) {
        val current = editingEntry
        DictionaryEntryDialog(
            initialEntry = current,
            defaultFolderPath = currentMainFolder,
            isA2f = dialogFolder == SettingsRepository.FOLDER_A2F ||
                (dialogFolder == SettingsRepository.FOLDER_SAMPAH && dialogOrigin == SettingsRepository.FOLDER_A2F),
            onDismiss = {
                showAddDialog = false
                editingEntry = null
            },
            onSave = { word, shortcut, lang, folder, secretPlain, email, website, frasaPhrase, note ->
                runCatching {
                    val cipher = secretPlain?.let { SecretVault.encrypt(it) }
                    // Entri baru dibuat di subfolder yang sedang dibuka: jalur "pwd/Nama" dibawa ke penyimpanan.
                    val targetFolder = if (current == null && currentFolderPath != currentMainFolder) currentFolderPath else folder
                    onUpsertEntry(word, shortcut, lang, current?.id, targetFolder, cipher, email, website, frasaPhrase, note)
                }.onSuccess {
                    showAddDialog = false
                    editingEntry = null
                }.onFailure {
                    Toast.makeText(context, it.message ?: context.getString(R.string.save_failed), Toast.LENGTH_LONG).show()
                }
            },
            onViewPhrase = if (current != null && dialogFolder == SettingsRepository.FOLDER_PHRS) {
                {
                    val phrase = SettingsRepository.frasaPhraseOf(current)
                    if (phrase == null) {
                        Toast.makeText(context, context.getString(R.string.phrase_unreadable), Toast.LENGTH_LONG).show()
                    } else {
                        viewingPhrase = current.word.substringBefore('\n') to phrase
                    }
                }
            } else null,
            onRestore = if (current != null) {
                {
                    onRestoreEntries(setOf(current.id))
                    showAddDialog = false
                    editingEntry = null
                }
            } else null
        )
    }

    if (showNewFolderDialog) {
        FolderNameDialog(
            title = stringResource(R.string.create_new_folder),
            initialValue = "",
            confirmLabel = stringResource(R.string.create),
            hint = stringResource(R.string.folder_name_hint),
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { rawName ->
                val norm = SettingsRepository.normalizeFolderPath(rawName)
                if (norm.isNotEmpty()) {
                    onCreateFolder(norm)
                }
                showNewFolderDialog = false
            }
        )
    }

    if (showNewSubfolderDialog) {
        FolderNameDialog(
            title = stringResource(R.string.create_subfolder),
            initialValue = "",
            confirmLabel = stringResource(R.string.create),
            hint = stringResource(R.string.subfolder_name_hint),
            onDismiss = { showNewSubfolderDialog = false },
            onConfirm = { rawName ->
                if (SettingsRepository.normalizeSubfolderName(rawName).isNotEmpty()) {
                    onCreateSubfolder(currentFolderPath, rawName)
                }
                showNewSubfolderDialog = false
            }
        )
    }

    if (showMoveDialog) {
        MoveToSubfolderDialog(
            subfolders = moveTargets,
            onDismiss = { showMoveDialog = false },
            onPick = { targetPath ->
                onMoveEntriesToSubfolder(selectedEntryIds, targetPath)
                showMoveDialog = false
                clearSelection()
            }
        )
    }


    viewingPhrase?.let { (title, phrase) ->
        FrasaPhraseDialog(
            title = title,
            phrase = phrase,
            onDismiss = { viewingPhrase = null }
        )
    }

    renamingFolderPath?.let { targetOldPath ->
        FolderNameDialog(
            title = stringResource(R.string.rename_folder),
            initialValue = SettingsRepository.splitSubfolderPath(targetOldPath)?.second ?: targetOldPath,
            confirmLabel = stringResource(R.string.save),
            hint = stringResource(R.string.folder_new_name_hint),
            onDismiss = { renamingFolderPath = null },
            onConfirm = { newName ->
                onRenameFolder(targetOldPath, newName)
                if (currentFolderPath == targetOldPath) {
                    // Subfolder yang sedang dibuka: ikuti nama barunya di bawah induk yang sama.
                    val parent = SettingsRepository.parentFolderOf(targetOldPath)
                    val newPath = if (parent.isNotEmpty()) {
                        SettingsRepository.subfolderPath(parent, SettingsRepository.subfolderNameFromInput(parent, newName))
                    } else {
                        SettingsRepository.normalizeFolderPath(newName).takeUnless { SettingsRepository.isPrimaryFolder(it) }.orEmpty()
                    }
                    if (newPath.isNotEmpty()) currentFolderPath = newPath
                }
                renamingFolderPath = null
            }
        )
    }

    deleteRequest?.let { (entryIds, folderPaths) ->
        ConfirmDeleteItemsDialog(
            entryCount = entryIds.size,
            folderCount = folderPaths.size,
            onDismiss = { deleteRequest = null },
            onConfirm = {
                onDeleteItems(entryIds, folderPaths)
                if (folderPaths.any { SettingsRepository.isSameOrDescendantFolder(currentFolderPath, it) }) {
                    // Subfolder yang sedang dibuka dihapus: kembali ke folder utamanya.
                    currentFolderPath = SettingsRepository.parentFolderOf(currentFolderPath)
                }
                deleteRequest = null
                clearSelection()
            }
        )
    }
}

/** Folder utama dari jalur yang dibuka: "pwd/Nama" -> "pwd"; folder utama/kustom tetap dirinya sendiri. */
private fun mainFolderOf(path: String): String =
    SettingsRepository.parentFolderOf(path).ifEmpty { SettingsRepository.normalizeFolderPath(path) }

/** Entri di tmp yang berasal dari jalur [origin] ("pwd/Nama" untuk subfolder, atau folder utama). */
private fun trashedFromOrigin(entry: PersonalDictionaryEntry, origin: String): Boolean =
    SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_SAMPAH &&
        SettingsRepository.normalizeFolderListItem(entry.trashedFrom) == origin

/** Entri di tmp yang berasal dari subfolder: hanya tampil lewat kartu subfolder-nya. */
private fun trashedFromSubfolder(entry: PersonalDictionaryEntry): Boolean =
    SettingsRepository.splitSubfolderPath(SettingsRepository.normalizeFolderListItem(entry.trashedFrom)) != null

/** Entri masuk folder [folderPath]. Folder utama mencakup entri di subfolder-nya; subfolder hanya isinya sendiri. */
private fun entryInFolder(entry: PersonalDictionaryEntry, folderPath: String): Boolean =
    if (SettingsRepository.splitSubfolderPath(folderPath) != null) {
        SettingsRepository.entryFolderPath(entry).equals(folderPath, ignoreCase = true)
    } else {
        SettingsRepository.normalizeFolderPath(entry.folder) == folderPath
    }

@Composable
private fun FolderBreadcrumbBar(
    currentFolderPath: String,
    onNavigateToFolder: (String) -> Unit,
    openSubfolder: String = "",
    onOpenParent: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("folder_breadcrumb_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onNavigateToFolder("") }
                .testTag("breadcrumb_root")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = stringResource(R.string.main_folder),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.main_folder),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        if (openSubfolder.isNotEmpty()) {
            // Di dalam kartu subfolder tmp: "tmp" bisa diketuk untuk kembali ke daftar tmp.
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenParent() }
                    .testTag("breadcrumb_trash_parent")
            ) {
                Text(
                    text = currentFolderPath,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.clip(RoundedCornerShape(10.dp))
        ) {
            Text(
                text = openSubfolder.ifEmpty { currentFolderPath },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    inTrash: Boolean,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRestoreSelected: () -> Unit,
    onMoveSelected: (() -> Unit)? = null,
    moveEnabled: Boolean = false,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .testTag("selection_action_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("exit_selection_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.exit_select_mode))
            }
            Text(
                text = stringResource(R.string.selected_count, selectedCount),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onSelectAll,
                modifier = Modifier.testTag("select_all_items_button")
            ) {
                Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.select_all))
            }
            if (inTrash) {
                IconButton(
                    onClick = onRestoreSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("restore_selected_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = stringResource(R.string.restore_selected),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (onMoveSelected != null) IconButton(
                onClick = onMoveSelected,
                enabled = moveEnabled,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("move_selected_button")
            ) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = stringResource(R.string.move_selected),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            if (!inTrash) IconButton(
                onClick = onDeleteSelected,
                enabled = selectedCount > 0,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_selected_button")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = stringResource(R.string.delete_selected),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRowCard(
    folderName: String,
    entryCount: Int,
    selectionMode: Boolean,
    selected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onRename: () -> Unit,
    label: String = folderName,
    renamable: Boolean = true
) {
    val isPrimary = SettingsRepository.isPrimaryFolder(folderName) || SettingsRepository.isPermanentGeneratorSubfolder(folderName)
    val folderIcon = when (folderName) {
        SettingsRepository.FOLDER_NOMOR -> Icons.Default.Phone
        SettingsRepository.FOLDER_KATA_SANDI -> Icons.Default.Lock
        SettingsRepository.FOLDER_A2F -> Icons.Default.Shield
        SettingsRepository.FOLDER_ENV -> Icons.Default.Code
        SettingsRepository.FOLDER_BALASAN_CEPAT -> Icons.Default.Bolt
        SettingsRepository.FOLDER_PHRS -> Icons.Default.Bookmark
        else -> Icons.Default.Folder
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(18.dp)
            )
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onTap,
                onLongClick = { if (!isPrimary) onLongPress() }
            )
            .testTag("folder_item_${folderName.replace('/', '_')}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectionMode && !isPrimary) {
                Icon(
                    imageVector = if (selected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = if (selected) stringResource(R.string.selected) else stringResource(R.string.not_selected),
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = folderIcon,
                        contentDescription = stringResource(R.string.folder_named, folderName),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.4.sp, lineHeight = 22.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.word_count, entryCount),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.2.sp, lineHeight = 17.6.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!selectionMode && !isPrimary && renamable) {
                IconButton(
                    onClick = onRename,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("folder_rename_${folderName.replace('/', '_')}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.rename),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** Buka alamat di browser. Jika tidak ada aplikasi yang bisa membukanya, tampilkan pesan. */
private fun openInBrowser(context: Context, url: String, noAppMessage: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, noAppMessage, Toast.LENGTH_SHORT).show()
    }
}

/** Salin teks sensitif (kode TOTP / kata sandi) ke papan klip dan tandai sensitif pada Android 13+. */
internal fun copySensitiveTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(label, text)
    clip.description.extras = PersistableBundle().apply {
        putBoolean(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ClipDescription.EXTRA_IS_SENSITIVE
            } else {
                "android.content.extra.IS_SENSITIVE"
            },
            true
        )
    }
    cm.setPrimaryClip(clip)
}

/** Salin kode TOTP 6 digit (tanpa spasi) ke papan klip dan tandai sensitif pada Android 13+. */
internal fun copyTotpCodeToClipboard(context: Context, code: String) {
    copySensitiveTextToClipboard(context, "TOTP", code)
}

/** Salin kata sandi ke papan klip dan tandai sensitif pada Android 13+. */
internal fun copyPasswordToClipboard(context: Context, password: String) {
    copySensitiveTextToClipboard(context, "Password", password)
}

/** Ikon kotak transparan di pojok kanan kartu pwd untuk menyalin kata sandi ke papan klip. */
@Composable
private fun PwdCopyBoxButton(
    password: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    var copiedPulse by remember { mutableStateOf(false) }
    var copyToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(copyToken) {
        if (copyToken > 0) {
            copiedPulse = true
            delay(320L)
            copiedPulse = false
        }
    }

    val bgColor by animateColorAsState(
        targetValue = if (copiedPulse) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent,
        animationSpec = tween(durationMillis = 160)
    )
    val scale by animateFloatAsState(
        targetValue = if (copiedPulse) 0.94f else 1f,
        animationSpec = tween(durationMillis = 120)
    )

    Box(
        modifier = modifier
            .size(34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(9.dp))
            .background(bgColor)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = RoundedCornerShape(9.dp)
            )
            .clickable {
                copyPasswordToClipboard(context, password)
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                copyToken++
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.ContentCopy,
            contentDescription = stringResource(R.string.copy_password),
            tint = if (copiedPulse) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

/** Kode 6 digit A2F di pojok kanan kartu. Seed tidak pernah ditampilkan. Diperbarui tiap periode TOTP. */
@Composable
private fun RowScope.A2fCodeText(
    entry: PersonalDictionaryEntry,
    copyEnabled: Boolean = true
) {
    var code by remember(entry.id, entry.secretCipher) { mutableStateOf<String?>(null) }
    LaunchedEffect(entry.id, entry.secretCipher) {
        while (true) {
            code = SecretVault.decryptOrNull(entry.secretCipher)?.let { TotpGenerator.currentCodeFromBase32(it) }
            delay(TotpGenerator.millisUntilNextPeriod() + 50L)
        }
    }
    A2fCodeDisplay(
        code = code,
        copyEnabled = copyEnabled,
        modifier = Modifier.align(Alignment.Top)
    )
}

/** Teks kode 6 digit A2F yang otomatis menyalin saat diketuk dengan efek singkat tanpa ikon tambahan. */
@Composable
internal fun A2fCodeDisplay(
    code: String?,
    copyEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    var copiedPulse by remember { mutableStateOf(false) }
    var copyToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(copyToken) {
        if (copyToken > 0) {
            copiedPulse = true
            delay(320L)
            copiedPulse = false
        }
    }

    val bgColor by animateColorAsState(
        targetValue = if (copiedPulse) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent,
        animationSpec = tween(durationMillis = 160)
    )
    val scale by animateFloatAsState(
        targetValue = if (copiedPulse) 0.94f else 1f,
        animationSpec = tween(durationMillis = 120)
    )

    Text(
        text = code?.chunked(3)?.joinToString(" ") ?: "--- ---",
        style = MaterialTheme.typography.labelLarge,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .then(
                if (copyEnabled && !code.isNullOrBlank()) {
                    Modifier.clickable {
                        copyTotpCodeToClipboard(context, code)
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        copyToken++
                    }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("a2f_code_text")
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DictionaryItemCard(
    entry: PersonalDictionaryEntry,
    showFolderBadge: Boolean,
    folderBadgeText: String = "",
    selectionMode: Boolean,
    selected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    selectable: Boolean = true,
    /** Alamat untuk ikon buka browser di pojok kanan bawah. Null jika kartu tidak punya ikon itu. */
    url: String? = null
) {
    val context = LocalContext.current
    val noAppMessage = stringResource(R.string.no_browser_app)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(16.dp)
            )
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onTap,
                onLongClick = if (selectable) onLongPress else null
            )
            .testTag("dictionary_item_${entry.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectionMode && selectable) {
                Icon(
                    imageVector = if (selected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = if (selected) stringResource(R.string.selected) else stringResource(R.string.not_selected),
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Totp: "email\nwebsite". Website selalu jadi baris utama.
                val folderNorm = SettingsRepository.normalizeFolderPath(entry.folder)
                val parts = entry.word.split('\n')
                val isA2fCard = folderNorm == SettingsRepository.FOLDER_A2F
                // Frasa (juga yang ada di Sampah dari frasa): judul = kata pertama, label opsional di bawahnya.
                val isFrasaCard = folderNorm == SettingsRepository.FOLDER_PHRS ||
                    (folderNorm == SettingsRepository.FOLDER_SAMPAH &&
                        SettingsRepository.normalizeFolderPath(entry.trashedFrom) == SettingsRepository.FOLDER_PHRS)
                val primaryText: String
                val secondaryText: String?
                when {
                    isA2fCard -> {
                        val email = parts.getOrElse(0) { "" }.trim()
                        val site = parts.getOrElse(1) { "" }.trim()
                        primaryText = site.ifBlank { email }
                        secondaryText = email.takeIf { site.isNotBlank() && it.isNotBlank() }
                    }
                    isFrasaCard -> {
                        primaryText = DictionaryEngine.displayWord(entry)
                        secondaryText = parts.getOrElse(1) { "" }.trim().takeIf { it.isNotBlank() }
                    }
                    else -> {
                        // Alamat snip ("https://...") tampil tanpa awalan; awalan tetap ada di kolom kata.
                        primaryText = url?.let { SnipUrl.withoutScheme(it) } ?: entry.word
                        secondaryText = null
                    }
                }
                Text(
                    text = primaryText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (secondaryText != null) {
                    Text(
                        text = secondaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Pintasan otomatis (pwd, phrs, totp) tidak ditampilkan di kartu.
                    if (entry.shortcut.isNotBlank() && !SettingsRepository.isShortcutLockedFolder(entry.folder)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = entry.shortcut,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (showFolderBadge && folderBadgeText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = folderBadgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            if (!selectionMode && url != null) {
                IconButton(
                    onClick = { openInBrowser(context, url, noAppMessage) },
                    modifier = Modifier
                        .align(Alignment.Bottom)
                        .size(40.dp)
                        .testTag("dictionary_url_open_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.open_in_browser),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            // Ikon kotak transparan di pojok kanan kartu pwd untuk menyalin kata sandi.
            if (!selectionMode && SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_KATA_SANDI) {
                PwdCopyBoxButton(
                    password = entry.word,
                    modifier = Modifier.testTag("pwd_copy_button_${entry.id}")
                )
            }
            // Kode A2F di pojok kanan kartu: semua akun totp (atau yang ada di Sampah), dengan atau tanpa website.
            if (SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_A2F ||
                SettingsRepository.normalizeFolderPath(entry.trashedFrom) == SettingsRepository.FOLDER_A2F
            ) {
                A2fCodeText(entry = entry, copyEnabled = !selectionMode)
            }
        }
    }
}
