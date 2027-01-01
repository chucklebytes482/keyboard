package runee.`fun`.keyboard.ui.screens

import androidx.compose.ui.res.stringResource
import runee.`fun`.keyboard.R

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import runee.`fun`.keyboard.data.PasskeyNaming
import runee.`fun`.keyboard.data.PasswordGenerator
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.DictionarySearch
import runee.`fun`.keyboard.data.SecretVault
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.ui.theme.GeistMonoFamily

@Composable
fun DictionaryScreen(
    settings: KeyboardSettings,
    dictionary: List<PersonalDictionaryEntry>,
    folders: List<String> = emptyList(),
    onUpsertEntry: (word: String, shortcut: String, language: String, existingId: String?, folder: String, secretCipher: String?, email: String, website: String, frasaPhrase: String?, note: String) -> Unit,
    onUpsertA2fEntry: ((existingId: String?, folder: String, language: String, secretCipher: String?, email: String, website: String, updates: A2fFieldUpdates) -> Unit)? = null,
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
    // Pintasan sintaks pencarian: folder:mfa, domain:google, has:totp, dst.
    // Beberapa pintasan sekaligus berarti AND; teks bebas seperti pencarian lama.
    val parsedSearch = remember(dictSearchQuery) { DictionarySearch.parse(dictSearchQuery) }

    // Pencarian mengikuti posisi: di root menampilkan semua folder/entri yang cocok,
    // di dalam folder tertentu hanya menyaring folder/entri pada posisi folder itu.
    val visibleFolders = remember(allOrderedFolders, currentFolderPath, q, isSearching, inSnipFolder, parsedSearch) {
        when {
            isSearching && parsedSearch.hasShortcut -> emptyList()
            isSearching && currentFolderPath.isEmpty() ->
                allOrderedFolders.filter { it.lowercase().contains(q) }
            isSearching ->
                allOrderedFolders.filter {
                    SettingsRepository.parentFolderOf(it).equals(currentFolderPath, ignoreCase = true) &&
                        it.substringAfterLast('/').lowercase().contains(q)
                }
            currentFolderPath.isEmpty() -> allOrderedFolders.filter { !it.contains('/') }
            else -> {
                val children = allOrderedFolders.filter { SettingsRepository.parentFolderOf(it) == currentFolderPath }
                if (inSnipFolder) children.sortedBy { it.lowercase() } else children
            }
        }
    }

    // Entri di subfolder pwd/snip bisa dipindah ke subfolder lain atau kembali ke folder utama yang sama.
    // Subfolder permanen generator (pwd/12, pwd/24) beserta
    // isinya tidak boleh dipindah masuk atau keluar manual.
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
    val moveAction: (() -> Unit)? = if (canMoveHere && (currentMainFolder in SettingsRepository.USER_SUBFOLDER_PARENTS || moveTargets.isNotEmpty())) ({ showMoveDialog = true }) else null

    val completedGeneratorLengths = remember(activeEntriesAll) {
        SettingsRepository.completedGeneratorLengths(activeEntriesAll)
    }
    val allGeneratorCompleted = completedGeneratorLengths.containsAll(PasswordGenerator.LENGTH_OPTIONS)

    val indexedEntries = remember(activeEntriesAll) {
        activeEntriesAll
            .sortedWith(
                compareByDescending<PersonalDictionaryEntry> {
                    it.shortcut.isNotBlank() && !SettingsRepository.hidesShortcutField(it.folder)
                }
                    .thenBy { if (SettingsRepository.mainDomainSortKey(it).isEmpty()) 1 else 0 }
                    .thenBy { SettingsRepository.mainDomainSortKey(it) }
                    .thenBy { it.word.lowercase() }
            )
            .map { entry ->
                DictionarySearch.indexEntry(
                    entry = entry,
                    folderPath = SettingsRepository.entryFolderPath(entry),
                    shortcutVisible = !SettingsRepository.hidesShortcutField(entry.folder)
                )
            }
    }

    // Entries visible in current folder (or global search at root; scoped to currentFolderPath inside a folder),
    // shortcut-bearing entries first.
    val visibleEntries = remember(indexedEntries, currentFolderPath, trashFolderOrigin, inTrashFolder, q, isSearching, inSnipFolder, inEnvFolder, parsedSearch) {
        if (isSearching) {
            // Pencarian mengikuti posisi dan memakai indeks terurut siap-pakai (tanpa sort ulang tiap ketikan).
            indexedEntries
                .asSequence()
                .filter { indexed ->
                    val entry = indexed.entry
                    val norm = indexed.folderPath
                    val inScope = when {
                        currentFolderPath.isEmpty() ->
                            parsedSearch.targetsTrash || norm != SettingsRepository.FOLDER_SAMPAH
                        inTrashFolder && trashFolderOrigin.isNotEmpty() ->
                            trashedFromOrigin(entry, trashFolderOrigin)
                        inTrashFolder ->
                            norm == SettingsRepository.FOLDER_SAMPAH && !trashedFromSubfolder(entry)
                        else ->
                            entryInFolder(entry, currentFolderPath)
                    }
                    inScope && DictionarySearch.matchesIndexed(indexed, parsedSearch)
                }
                .map { it.entry }
                .toList()
        } else if (inTrashFolder && trashFolderOrigin.isNotEmpty()) {
            // Isi kartu subfolder tmp: hanya entri yang berasal dari jalur itu.
            indexedEntries
                .asSequence()
                .map { it.entry }
                .filter { trashedFromOrigin(it, trashFolderOrigin) }
                .toList()
        } else {
            val folderEntries = indexedEntries
                .asSequence()
                .map { it.entry }
                .filter { entry ->
                    SettingsRepository.entryFolderPath(entry).equals(currentFolderPath, ignoreCase = true) &&
                        !(inTrashFolder && trashedFromSubfolder(entry))
                }
            if (inSnipFolder || inEnvFolder) {
                folderEntries.sortedWith(
                    compareByDescending<PersonalDictionaryEntry> { it.updatedAtMillis }
                        .thenBy { it.word.lowercase() }
                        .thenBy { it.id }
                ).toList()
            } else {
                folderEntries.toList()
            }
        }
    }

    // Folder phrs tampil dalam 2 kolom grid.
    val gridFolder = SettingsRepository.normalizeFolderPath(currentFolderPath)
    val twoColumnGridMode = !isSearching && gridFolder == SettingsRepository.FOLDER_PHRS

    val folderEntryCountMap = remember(allOrderedFolders, activeEntriesAll) {
        allOrderedFolders.associateWith { folderName ->
            activeEntriesAll.count { entryInFolder(it, folderName) }
        }
    }

    // Kartu subfolder tmp ikut bisa dipilih; folder utama dan subfolder permanen
    // generator (pwd/12, 24) tidak.
    val selectableFolders = remember(visibleFolders, trashCards) {
        visibleFolders.filterNot {
            SettingsRepository.isPrimaryFolder(it) ||
                SettingsRepository.isPermanentGeneratorSubfolder(it)
        } + trashCards
    }
    val selectableEntries = remember(visibleEntries) {
        visibleEntries.filterNot { SettingsRepository.isPermanentGeneratorEntry(it) }
    }
    val totalCount = activeEntriesAll.size
    val totalSelectedCount = selectedEntryIds.size + selectedFolderPaths.size

    // Grid folder: ubin besar mengisi sekitar 70% tinggi layar untuk jumlah
    // folder root saat ini (~7), menyisakan sekitar 30% bagian bawah kosong.
    // Folder lebih banyak tetap bisa digulir; tinggi ubin dibatasi agar
    // ikon/teks tetap terbaca di layar pendek maupun lebar.
    val configuration = LocalConfiguration.current
    val folderGridColumns = if (minOf(configuration.screenWidthDp, 640) >= 560) 3 else 2
    val folderGridCount = trashCards.size + visibleFolders.size
    val folderGridRows = if (folderGridCount == 0) 0 else
        (folderGridCount + folderGridColumns - 1) / folderGridColumns
    val folderTileHeight = if (folderGridRows == 0) {
        112.dp
    } else if (currentFolderPath.isNotEmpty()) {
        // Subfolder: ubin ringkas tetap, tidak raksasa seperti root.
        // Cukup untuk ikon 40dp + nama 2 baris + jumlah kata.
        132.dp
    } else {
        val availableHeightDp = (configuration.screenHeightDp - 120).coerceAtLeast(320)
        val targetGridHeightDp = availableHeightDp * 0.70f - 84f
        val rawTileHeightDp =
            (targetGridHeightDp - (folderGridRows - 1) * 10f) / folderGridRows
        rawTileHeightDp.coerceIn(112f, 168f).dp
    }
    val folderGridItems = buildList {
        trashCards.forEach { origin ->
            add(
                FolderGridItem(
                    isTrashCard = true,
                    folderName = origin,
                    label = origin,
                    entryCount = activeEntriesAll.count { trashedFromOrigin(it, origin) },
                    isProtected = false,
                    selected = origin in selectedFolderPaths,
                    renamable = false
                )
            )
        }
        visibleFolders.forEach { folderName ->
            val isProtectedFolder = SettingsRepository.isPrimaryFolder(folderName) ||
                SettingsRepository.isPermanentGeneratorSubfolder(folderName)
            add(
                FolderGridItem(
                    isTrashCard = false,
                    folderName = folderName,
                    label = if (isSearching) folderName else
                        (SettingsRepository.splitSubfolderPath(folderName)?.second ?: folderName),
                    entryCount = folderEntryCountMap[folderName] ?: 0,
                    isProtected = isProtectedFolder,
                    selected = !isProtectedFolder && folderName in selectedFolderPaths,
                    renamable = !isProtectedFolder
                )
            )
        }
    }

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
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item {
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = dictSearchQuery,
                    onValueChange = { dictSearchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.dict_search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(painterResource(R.drawable.ic_ph_magnifying_glass), contentDescription = stringResource(R.string.search_dictionary))
                    },
                    trailingIcon = {
                        if (dictSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { dictSearchQuery = "" },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("clear_dictionary_search_button")
                            ) {
                                Icon(painterResource(R.drawable.ic_ph_x), contentDescription = stringResource(R.string.clear_dictionary_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("dictionary_search_input")
                )
            }

            if (isSearching) {
                item {
                    Text(
                        text = stringResource(R.string.dict_search_results, visibleEntries.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .testTag("dictionary_search_results")
                    )
                }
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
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
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("add_folder_button")
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_ph_folder_plus),
                                    contentDescription = stringResource(R.string.folder),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (currentFolderPath == SettingsRepository.FOLDER_KATA_SANDI && !allGeneratorCompleted) {
                            OutlinedButton(
                                onClick = { onGeneratePasswords() },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("add_generator_button")
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_ph_shuffle),
                                    contentDescription = stringResource(R.string.password_generator),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (currentFolderPath in SettingsRepository.USER_SUBFOLDER_PARENTS) {
                            OutlinedButton(
                                onClick = { showNewSubfolderDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("add_subfolder_button")
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_ph_folder_open),
                                    contentDescription = stringResource(R.string.subfolder),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (!inTrashFolder) Button(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("add_dictionary_button")
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_ph_plus),
                                contentDescription = stringResource(R.string.word),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (visibleFolders.isEmpty() && visibleEntries.isEmpty() && trashCards.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(if (currentFolderPath.isNotEmpty()) R.drawable.ic_ph_folder else R.drawable.ic_ph_book_open),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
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
                        if (isSearching) {
                            TextButton(
                                onClick = { dictSearchQuery = "" },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("dictionary_search_clear_button")
                            ) {
                                Text(text = stringResource(R.string.dict_search_clear))
                            }
                        }
                    }
                }
            } else {
                // 0+1. Grid ubin folder (termasuk kartu subfolder tmp):
                // surfaceVariant radius 10dp, ikon besar, nama + jumlah kata.
                items(
                    folderGridItems.chunked(folderGridColumns),
                    key = { row ->
                        "foldergrid:" + row.joinToString("|") {
                            (if (it.isTrashCard) "trashcard:" else "folder:") + it.folderName
                        }
                    }
                ) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { item ->
                            FolderTile(
                                folderName = item.folderName,
                                label = item.label,
                                entryCount = item.entryCount,
                                selectionMode = selectionMode,
                                selected = item.selected,
                                renamable = item.renamable,
                                onTap = {
                                    if (selectionMode) {
                                        if (!item.isProtected) {
                                            selectedFolderPaths = if (item.selected) {
                                                selectedFolderPaths - item.folderName
                                            } else {
                                                selectedFolderPaths + item.folderName
                                            }
                                        }
                                    } else if (item.isTrashCard) {
                                        trashFolderOrigin = item.folderName
                                    } else {
                                        dictSearchQuery = ""
                                        currentFolderPath = item.folderName
                                    }
                                },
                                onLongPress = {
                                    if (!item.isProtected) {
                                        selectionMode = true
                                        selectedFolderPaths =
                                            selectedFolderPaths + item.folderName
                                    }
                                },
                                onRename = {
                                    if (!item.isProtected && item.renamable) {
                                        renamingFolderPath = item.folderName
                                    }
                                },
                                iconSizeDp = if (currentFolderPath.isNotEmpty()) {
                                    40f
                                } else {
                                    (folderTileHeight.value * 0.36f)
                                        .coerceIn(40f, 56f)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(folderTileHeight)
                            )
                        }
                        repeat(folderGridColumns - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                // 2. Entry rows (unfoldered entries below folders at Utama, or entries inside currentFolderPath)
                // Folder frasa (tanpa pencarian): dua kartu per baris. Folder lain tetap satu kolom.
                val entryRow: @Composable (PersonalDictionaryEntry, Modifier, Boolean) -> Unit = { entry, rowModifier, flatTile ->
                    val isPermanentEntry = SettingsRepository.isPermanentGeneratorEntry(entry)
                    val isSelected = !isPermanentEntry && entry.id in selectedEntryIds
                    DictionaryItemRow(
                        entry = entry,
                        showFolderBadge = isSearching,
                        folderBadgeText = SettingsRepository.entryFolderPath(entry),
                        selectionMode = selectionMode,
                        selected = isSelected,
                        selectable = !isPermanentEntry,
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
                        flatTile = flatTile,
                        modifier = rowModifier
                    )
                }
                if (twoColumnGridMode) {
                    items(visibleEntries.chunked(2), key = { row -> "entryrow:${row.first().id}" }) { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max)
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { entry -> entryRow(entry, Modifier.weight(1f).fillMaxHeight(), true) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    items(visibleEntries, key = { "entry:${it.id}" }) { entry ->
                        entryRow(entry, Modifier, false)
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
            onSaveA2f = { _, _, lang, folder, secretPlain, email, website, _, updates ->
                runCatching {
                    val cipher = secretPlain?.let { SecretVault.encrypt(it) }
                    val targetFolder = if (current == null && currentFolderPath != currentMainFolder) currentFolderPath else folder
                    if (onUpsertA2fEntry != null) {
                        onUpsertA2fEntry(current?.id, targetFolder, lang, cipher, email, website, updates)
                    } else {
                        onUpsertEntry("", "", lang, current?.id, targetFolder, cipher, email, website, null, updates.identity)
                    }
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
                // Nama subfolder permanen (pwd/12, 24) tidak
                // bisa dipakai hasil ganti nama; jangan navigasi ke sana.
                val parent = SettingsRepository.parentFolderOf(targetOldPath)
                val newPath = if (parent.isNotEmpty()) {
                    SettingsRepository.subfolderPath(parent, SettingsRepository.subfolderNameFromInput(parent, newName))
                } else {
                    SettingsRepository.normalizeFolderPath(newName).takeUnless { SettingsRepository.isPrimaryFolder(it) }.orEmpty()
                }
                val blocked = SettingsRepository.isPermanentGeneratorSubfolder(newPath)
                if (!blocked) {
                    onRenameFolder(targetOldPath, newName)
                    if (currentFolderPath == targetOldPath && newPath.isNotEmpty()) {
                        // Subfolder yang sedang dibuka: ikuti nama barunya di bawah induk yang sama.
                        currentFolderPath = newPath
                    }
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
        SettingsRepository.normalizeFolderListItem(entry.trashedFrom).equals(origin, ignoreCase = true)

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
            .padding(bottom = 10.dp)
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
                    painter = painterResource(R.drawable.ic_ph_house),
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
            painter = painterResource(R.drawable.ic_ph_caret_right),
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
                painter = painterResource(R.drawable.ic_ph_caret_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.clip(RoundedCornerShape(10.dp))
        ) {
            Text(
                text = openSubfolder.ifEmpty { currentFolderPath },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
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
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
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
                Icon(painterResource(R.drawable.ic_ph_x), contentDescription = stringResource(R.string.exit_select_mode))
            }
            Text(
                text = stringResource(R.string.selected_count, selectedCount),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onSelectAll,
                modifier = Modifier.testTag("select_all_items_button")
            ) {
                Icon(painterResource(R.drawable.ic_ph_selection_all), contentDescription = null, modifier = Modifier.size(18.dp))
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
                        painter = painterResource(R.drawable.ic_ph_arrow_counter_clockwise),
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
                    painter = painterResource(R.drawable.ic_ph_arrows_left_right),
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
                    painter = painterResource(R.drawable.ic_ph_trash),
                    contentDescription = stringResource(R.string.delete_selected),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/** Satu ubin grid folder kamus (folder biasa atau kartu subfolder tmp). */
private data class FolderGridItem(
    val isTrashCard: Boolean,
    val folderName: String,
    val label: String,
    val entryCount: Int,
    val isProtected: Boolean,
    val selected: Boolean,
    val renamable: Boolean
)

/**
 * Ubin grid folder: borderless surfaceVariant radius 10dp (06-ui.md §4),
 * susunan vertikal — ikon Phosphor di atas, nama folder selebar ubin di
 * bawahnya, lalu jumlah kata. Nama tidak berebut lebar dengan ikon/pensil
 * sehingga nama tampil utuh dan nama panjang terpotong rapi dengan
 * ellipsis di akhir (maks 2 baris), bukan terpotong tengah kata.
 * Terpilih memakai tinta primary agar status jelas tanpa batas kartu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderTile(
    folderName: String,
    entryCount: Int,
    selectionMode: Boolean,
    selected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onRename: () -> Unit,
    label: String = folderName,
    renamable: Boolean = true,
    iconSizeDp: Float = 48f,
    modifier: Modifier = Modifier
) {
    val isPrimary = SettingsRepository.isPrimaryFolder(folderName) ||
        SettingsRepository.isPermanentGeneratorSubfolder(folderName)
    val folderIcon = when (folderName) {
        SettingsRepository.FOLDER_KATA_SANDI -> R.drawable.ic_ph_lock
        SettingsRepository.FOLDER_A2F -> R.drawable.ic_ph_shield
        SettingsRepository.FOLDER_ENV -> R.drawable.ic_ph_code
        SettingsRepository.FOLDER_BALASAN_CEPAT -> R.drawable.ic_ph_lightning
        SettingsRepository.FOLDER_PHRS -> R.drawable.ic_ph_bookmark
        else -> R.drawable.ic_ph_folder
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .combinedClickable(
                onClick = onTap,
                onLongClick = { if (!isPrimary) onLongPress() }
            )
            .testTag("folder_item_${folderName.replace('/', '_')}")
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center
        ) {
            if (selectionMode && !isPrimary) {
                Icon(
                    painter = painterResource(
                        if (selected) R.drawable.ic_ph_check_square_fill
                        else R.drawable.ic_ph_square
                    ),
                    contentDescription = if (selected) {
                        stringResource(R.string.selected)
                    } else {
                        stringResource(R.string.not_selected)
                    },
                    tint = contentColor,
                    modifier = Modifier.size(iconSizeDp.dp)
                )
            } else {
                Icon(
                    painter = painterResource(folderIcon),
                    contentDescription = stringResource(R.string.folder_named, folderName),
                    tint = contentColor,
                    modifier = Modifier.size(iconSizeDp.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = label, // teks-teknis
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    lineHeight = 23.sp
                ),
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = stringResource(R.string.word_count, entryCount),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 19.sp
                ),
                color = secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Pensil kecil di sudut atas, sejajar ikon — tidak memakan lebar nama.
        if (!selectionMode && !isPrimary && renamable) {
            IconButton(
                onClick = onRename,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(36.dp)
                    .testTag("folder_rename_${folderName.replace('/', '_')}")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ph_pencil_simple),
                    contentDescription = stringResource(R.string.rename),
                    tint = secondaryColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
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
    entry: PersonalDictionaryEntry,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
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
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable {
                val doCopy: (String) -> Unit = { password ->
                    if (password.isNotEmpty()) {
                        copyPasswordToClipboard(context, password)
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        copyToken++
                    }
                }
                if (entry.secretCipher.isBlank()) {
                    doCopy(entry.word.trim())
                } else {
                    scope.launch {
                        val password = withContext(Dispatchers.IO) {
                            SettingsRepository.secretValueOf(entry).orEmpty()
                        }
                        doCopy(password)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ph_copy),
            contentDescription = stringResource(R.string.copy_password),
            tint = if (copiedPulse) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
    }
}

/** Kode 6 digit A2F di pojok kanan kartu. Seed tidak pernah ditampilkan. Diperbarui tiap periode TOTP. */
@Composable
private fun A2fCodeText(
    entry: PersonalDictionaryEntry,
    copyEnabled: Boolean = true
) {
    var code by remember(entry.id, entry.secretCipher) { mutableStateOf<String?>(null) }
    LaunchedEffect(entry.id, entry.secretCipher) {
        if (entry.secretCipher.isBlank()) {
            code = null
            return@LaunchedEffect
        }
        while (true) {
            code = withContext(Dispatchers.Default) {
                SecretVault.decryptOrNull(entry.secretCipher)?.let { TotpGenerator.currentCodeFromBase32(it) }
            }
            delay(TotpGenerator.millisUntilNextPeriod() + 50L)
        }
    }
    A2fCodeDisplay(
        code = code,
        copyEnabled = copyEnabled,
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
        fontFamily = GeistMonoFamily,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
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
private fun DictionaryItemRow(
    entry: PersonalDictionaryEntry,
    showFolderBadge: Boolean,
    folderBadgeText: String = "",
    selectionMode: Boolean,
    selected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    selectable: Boolean = true,
    /** Grid dua kolom (phrs): ubin fungsional datar surfaceVariant 10dp, bukan kartu daftar. */
    flatTile: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (flatTile) Modifier.fillMaxHeight() else Modifier)
                .then(if (flatTile) Modifier.clip(RoundedCornerShape(10.dp)) else Modifier)
                .background(
                    when {
                        flatTile -> MaterialTheme.colorScheme.surfaceVariant
                        selected -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.background
                    }
                )
                .combinedClickable(
                    onClick = onTap,
                    onLongClick = if (selectable) onLongPress else null
                )
                .testTag("dictionary_item_${entry.id}")
        ) {
        Row(
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(
                    horizontal = if (flatTile) 14.dp else 0.dp,
                    vertical = if (flatTile) 12.dp else 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectionMode && selectable) {
                Icon(
                    painter = painterResource(if (selected) R.drawable.ic_ph_check_square_fill else R.drawable.ic_ph_square),
                    contentDescription = if (selected) stringResource(R.string.selected) else stringResource(R.string.not_selected),
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val needsDecryptedPreview = SettingsRepository.isEncryptedValueEntry(entry) &&
                    entry.secretCipher.isNotBlank()
                var resolvedWord by remember(entry.id, entry.word, entry.secretCipher) {
                    mutableStateOf(entry.word)
                }
                if (needsDecryptedPreview) {
                    LaunchedEffect(entry.id, entry.secretCipher) {
                        val decrypted = withContext(Dispatchers.Default) {
                            SettingsRepository.secretValueOf(entry)
                        }
                        if (!decrypted.isNullOrBlank()) {
                            resolvedWord = decrypted
                        }
                    }
                }
                // Totp: "email\nwebsite". Website selalu jadi baris utama.
                val folderNorm = SettingsRepository.normalizeFolderPath(entry.folder)
                val parts = resolvedWord.split('\n')
                val isA2fRow = folderNorm == SettingsRepository.FOLDER_A2F
                val isA2fOrigin = isA2fRow ||
                    (folderNorm == SettingsRepository.FOLDER_SAMPAH &&
                        SettingsRepository.normalizeFolderPath(entry.trashedFrom) == SettingsRepository.FOLDER_A2F)
                // Frasa (juga yang ada di Sampah dari frasa): judul = kata pertama, label opsional di bawahnya.
                val isFrasaRow = folderNorm == SettingsRepository.FOLDER_PHRS ||
                    (folderNorm == SettingsRepository.FOLDER_SAMPAH &&
                        SettingsRepository.normalizeFolderPath(entry.trashedFrom) == SettingsRepository.FOLDER_PHRS)
                val primaryText: String
                val secondaryText: String?
                when {
                    isA2fOrigin -> {
                        val email = parts.getOrElse(0) { "" }.trim()
                        val site = parts.getOrElse(1) { "" }.trim()
                        val identityLine = entry.identity.trim().substringBefore('\n').trim()
                        primaryText = site
                            .ifBlank { email }
                            .ifBlank { entry.username.trim() }
                            .ifBlank { identityLine }
                            .ifBlank { PasskeyNaming.shortId(entry.passkeyId) }
                            .ifBlank { SettingsRepository.FOLDER_A2F }
                        secondaryText = email.takeIf { site.isNotBlank() && it.isNotBlank() }
                    }
                    isFrasaRow -> {
                        primaryText = DictionaryEngine.displayWord(entry)
                        secondaryText = parts.getOrElse(1) { "" }.trim().takeIf { it.isNotBlank() }
                    }
                    else -> {
                        primaryText = resolvedWord
                        secondaryText = null
                    }
                }
                Text(
                    text = primaryText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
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
                    if (entry.shortcut.isNotBlank() && !SettingsRepository.hidesShortcutField(entry.folder)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = entry.shortcut,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    val passkeyBadge = if (isA2fOrigin) PasskeyNaming.shortId(entry.passkeyId) else ""
                    if (passkeyBadge.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = passkeyBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("totp_passkey_badge_${entry.id}")
                            )
                        }
                    }
                    if (showFolderBadge && folderBadgeText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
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
            // Ikon kotak transparan di pojok kanan kartu pwd untuk menyalin kata sandi.
            if (!selectionMode && SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_KATA_SANDI) {
                PwdCopyBoxButton(
                    entry = entry,
                    modifier = Modifier.testTag("pwd_copy_button_${entry.id}")
                )
            }
            // Pojok kanan kartu totp: kode A2F.
            if (SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_A2F ||
                SettingsRepository.normalizeFolderPath(entry.trashedFrom) == SettingsRepository.FOLDER_A2F
            ) {
                A2fCodeText(entry = entry, copyEnabled = !selectionMode)
            }
        }
        }
        if (!flatTile) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
        }
    }
}
