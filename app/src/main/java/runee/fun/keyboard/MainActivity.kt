package runee.`fun`.keyboard

import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import runee.`fun`.keyboard.data.AndroidDeviceBackupStorage
import runee.`fun`.keyboard.data.DeviceDictionaryBackupManager
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.ui.ImeActivationStatus
import runee.`fun`.keyboard.ui.MainViewModel
import runee.`fun`.keyboard.ui.screens.DeviceBackupSheetContent
import runee.`fun`.keyboard.ui.screens.DictionaryScreen
import runee.`fun`.keyboard.ui.screens.PasskeyAllowlistScreen
import runee.`fun`.keyboard.ui.screens.SettingsScreen
import runee.`fun`.keyboard.ui.theme.KeyboardTheme
import kotlinx.coroutines.flow.collectLatest

const val ROUTE_SETTINGS = "settings"
const val ROUTE_DICTIONARY = "dictionary"
const val ROUTE_PASSKEY_ALLOWLIST = "passkey_allowlist"
const val EXTRA_START_ROUTE = "extra_start_route"

class MainActivity : ComponentActivity() {
    private var requestedRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedRoute = resolveRouteFromIntent(intent)
        setContent {
            KeyboardTheme {
                KeyboardAppRoot(
                    requestedRoute = requestedRoute,
                    onConsumeRequestedRoute = { requestedRoute = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedRoute = resolveRouteFromIntent(intent)
    }

    private fun resolveRouteFromIntent(intent: Intent?): String? {
        val raw = intent?.getStringExtra(EXTRA_START_ROUTE) ?: return null
        return when (raw) {
            "playground" -> ROUTE_SETTINGS // Compatibility with old shortcuts/intents.
            ROUTE_SETTINGS, ROUTE_DICTIONARY, ROUTE_PASSKEY_ALLOWLIST -> raw
            else -> null
        }
    }
}

@Composable
fun KeyboardAppRoot(
    requestedRoute: String? = null,
    onConsumeRequestedRoute: () -> Unit = {}
) {
    KeyboardMainScaffold(
        requestedRoute = requestedRoute,
        onConsumeRequestedRoute = onConsumeRequestedRoute
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyboardMainScaffold(
    requestedRoute: String? = null,
    onConsumeRequestedRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mainViewModel: MainViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val repo = SettingsRepository(app)
                val backupManager = DeviceDictionaryBackupManager(
                    settingsRepository = repo,
                    storage = AndroidDeviceBackupStorage(app)
                )
                MainViewModel(
                    settingsRepository = repo,
                    deviceBackupManager = backupManager
                )
            }
        }
    )

    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val dictionary by mainViewModel.dictionary.collectAsStateWithLifecycle()
    val folders by mainViewModel.folders.collectAsStateWithLifecycle()
    val syncLocalState by mainViewModel.syncLocalState.collectAsStateWithLifecycle()
    val deviceSyncUiState by mainViewModel.deviceSyncUiState.collectAsStateWithLifecycle()
    val imeStatus by mainViewModel.imeStatus.collectAsStateWithLifecycle()
    val customPasskeyAllowlist by mainViewModel.customPasskeyAllowlist.collectAsStateWithLifecycle()

    var showDeviceBackupSheet by remember { mutableStateOf(false) }
    val backupSnackbar = remember { SnackbarHostState() }
    LaunchedEffect(mainViewModel) {
        mainViewModel.uiMessages.collectLatest { backupSnackbar.showSnackbar(it) }
    }

    DisposableEffect(lifecycleOwner) {
        mainViewModel.refreshImeStatus(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mainViewModel.refreshImeStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_SETTINGS

    LaunchedEffect(requestedRoute) {
        val target = requestedRoute ?: return@LaunchedEffect
        if (target != ROUTE_SETTINGS) {
            navController.navigate(target) {
                launchSingleTop = true
            }
        } else {
            navController.popBackStack(ROUTE_SETTINGS, inclusive = false)
        }
        onConsumeRequestedRoute()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { if (!showDeviceBackupSheet) SnackbarHost(backupSnackbar) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = when (currentRoute) {
                            ROUTE_DICTIONARY -> stringResource(R.string.personal_dictionary)
                            ROUTE_PASSKEY_ALLOWLIST -> stringResource(R.string.passkey_allowlist_title)
                            else -> stringResource(R.string.keyboard_settings)
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    if (currentRoute != ROUTE_SETTINGS) {
                        IconButton(
                            onClick = { navController.popBackStack() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("back_to_settings_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ph_arrow_left),
                                contentDescription = stringResource(R.string.back_to_settings),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            KeyboardNavHost(
                navController = navController,
                mainViewModel = mainViewModel,
                onOpenDeviceBackupSheet = { showDeviceBackupSheet = true },
                settings = settings,
                dictionary = dictionary,
                folders = folders,
                imeStatus = imeStatus,
                customPasskeyAllowlist = customPasskeyAllowlist
            )
        }
    }

    if (showDeviceBackupSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDeviceBackupSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            DeviceBackupSheetContent(
                folderUri = syncLocalState.deviceBackupTreeUri,
                state = deviceSyncUiState,
                snackbarState = backupSnackbar,
                onFolderAuthorized = mainViewModel::onDeviceBackupFolderGranted,
                onUnlock = mainViewModel::unlockDeviceBackup,
                onSync = { mainViewModel.syncDictionaryWithDevice(notify = true) },
                onLock = mainViewModel::lockDeviceBackup,
                onMessage = mainViewModel::showBackupMessage,
                hasSavedPassword = syncLocalState.hasSavedBackupPassword,
                onForgetPassword = mainViewModel::forgetDeviceBackupPassword,
                onMigratePasskeys = { mainViewModel.migratePasskeys(context) }
            )
        }
    }
}

@Composable
private fun KeyboardNavHost(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    onOpenDeviceBackupSheet: () -> Unit,
    settings: runee.`fun`.keyboard.model.KeyboardSettings,
    dictionary: List<runee.`fun`.keyboard.model.PersonalDictionaryEntry>,
    folders: List<String>,
    imeStatus: ImeActivationStatus,
    customPasskeyAllowlist: List<runee.`fun`.keyboard.data.PasskeyAllowlistEntry> = emptyList()
) {
    NavHost(
        navController = navController,
        startDestination = ROUTE_SETTINGS
    ) {
        composable(ROUTE_SETTINGS) {
            SettingsScreen(
                viewModel = mainViewModel,
                settings = settings,
                dictionary = dictionary,
                imeStatus = imeStatus,
                onOpenDictionary = {
                    navController.navigate(ROUTE_DICTIONARY) {
                        launchSingleTop = true
                    }
                },
                onOpenDeviceBackupSheet = onOpenDeviceBackupSheet,
                onOpenPasskeyAllowlist = {
                    navController.navigate(ROUTE_PASSKEY_ALLOWLIST) {
                        launchSingleTop = true
                    }
                },
                customPasskeyAllowlistCount = customPasskeyAllowlist.size
            )
        }

        composable(ROUTE_PASSKEY_ALLOWLIST) {
            PasskeyAllowlistScreen(
                customEntries = customPasskeyAllowlist,
                onAddEntry = { packageName, fingerprint ->
                    mainViewModel.addCustomPasskeyAllowlistEntry(packageName, fingerprint)
                },
                onRemoveEntry = { packageName ->
                    mainViewModel.removeCustomPasskeyAllowlistEntry(packageName)
                }
            )
        }

        composable(ROUTE_DICTIONARY) {
            DictionaryScreen(
                settings = settings,
                dictionary = dictionary,
                folders = folders,
                onUpsertEntry = { word, shortcut, language, existingId, folder, secretCipher, email, website, frasaPhrase, note ->
                    mainViewModel.upsertDictionaryEntry(
                        word = word,
                        shortcut = shortcut,
                        language = language,
                        existingId = existingId,
                        folder = folder,
                        secretCipher = secretCipher,
                        email = email,
                        website = website,
                        frasaPhrase = frasaPhrase,
                        note = note
                    )
                },
                onUpsertA2fEntry = { existingId, folder, language, secretCipher, email, website, updates ->
                    mainViewModel.upsertDictionaryEntry(
                        word = "",
                        shortcut = "",
                        language = language,
                        existingId = existingId,
                        folder = folder,
                        secretCipher = secretCipher,
                        email = email,
                        website = website,
                        username = updates.username,
                        identity = updates.identity,
                        clearWebsite = updates.clearWebsite,
                        clearSecret = updates.clearSecret,
                        restoredSecretCipher = updates.restoredSecretCipher,
                        clearPasskey = updates.clearPasskey,
                        restoredPasskeyId = updates.restoredPasskeyId
                    )
                },
                onRestoreEntries = { entryIds ->
                    mainViewModel.restoreDictionaryEntries(entryIds)
                },
                onRegenerateShortcuts = {
                    mainViewModel.regenerateDictionaryShortcuts()
                },
                onCreateFolder = { path ->
                    mainViewModel.createDictionaryFolder(path)
                },
                onRenameFolder = { oldPath, newName ->
                    mainViewModel.renameDictionaryFolder(oldPath, newName)
                },
                onDeleteItems = { entryIds, folderPaths ->
                    mainViewModel.deleteDictionaryItems(entryIds, folderPaths)
                },
                onCreateSubfolder = { parent, name ->
                    mainViewModel.createDictionarySubfolder(parent, name)
                },
                onMoveEntriesToSubfolder = { entryIds, target ->
                    mainViewModel.moveDictionaryEntriesToSubfolder(entryIds, target)
                },
                onGeneratePasswords = {
                    mainViewModel.generateAllPasswords()
                }
            )
        }
    }
}
