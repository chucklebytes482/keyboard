package runee.`fun`.keyboard.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import runee.`fun`.keyboard.KeyboardApp
import runee.`fun`.keyboard.MainActivity
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.AiTextAction
import runee.`fun`.keyboard.data.GeminiResult
import runee.`fun`.keyboard.data.GeminiTextClient
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.TextChunker
import runee.`fun`.keyboard.model.ClipboardItem
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class KeyboardImeService : InputMethodService() {

    private val lifecycleOwner = ImeLifecycleOwner()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var controller: KeyboardController

    private val settingsState = MutableStateFlow(KeyboardSettings())
    private val dictionaryState = MutableStateFlow<List<PersonalDictionaryEntry>>(emptyList())
    private val clipboardState = MutableStateFlow<List<ClipboardItem>>(emptyList())
    private var latestSettings = KeyboardSettings()
    private var latestDictionary = emptyList<PersonalDictionaryEntry>()
    private var clipboardManager: ClipboardManager? = null
    private var floatingBoundsRect = Rect()
    private var inputComposeView: ComposeView? = null
    private var imeSystemBarInsets by mutableStateOf(ImeSystemBarInsets())
    private var aiJob: Job? = null

    private fun readSystemClipboardTextSafe(): String? {
        return try {
            val cm = clipboardManager ?: return null
            val clip = cm.primaryClip ?: return null
            if (clip.itemCount <= 0) return null
            clip.getItemAt(0).coerceToText(this)?.toString()
        } catch (_: Throwable) {
            null
        }
    }

    private fun showBriefClipboardError(msg: String) {
        controller.showClipboardStatus(msg)
        serviceScope.launch {
            delay(2500L)
            if (controller.clipboardStatusMessage == msg) {
                controller.showClipboardStatus(null)
            }
        }
    }

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!latestSettings.clipboardHistoryEnabled) return@OnPrimaryClipChangedListener
        serviceScope.launch {
            try {
                val text = withContext(Dispatchers.IO) { readSystemClipboardTextSafe() }
                if (!text.isNullOrBlank()) {
                    settingsRepository.addClipboardText(text)
                        .onFailure { showBriefClipboardError(KeyboardApp.getString(R.string.clip_save_failed)) }
                }
            } catch (_: Throwable) {
                showBriefClipboardError(KeyboardApp.getString(R.string.clip_read_failed))
            }
        }
    }

    private val target = InputConnectionImeTarget(
        icProvider = { currentInputConnection },
        onOpenSettings = {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(intent)
        }
    )

    override fun onCreate() {
        super.onCreate()
        lifecycleOwner.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)

        controller = KeyboardController(
            target = target,
            onRecordSuggestionUsage = { key, usedAt ->
                serviceScope.launch(Dispatchers.IO) {
                    settingsRepository.recordSuggestionUsage(key, usedAt)
                }
            }
        )
        serviceScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                val floatingChanged = latestSettings.floatingModeEnabled != settings.floatingModeEnabled
                latestSettings = settings
                settingsState.value = settings
                if (floatingChanged) {
                    window?.window?.decorView?.requestLayout()
                }
            }
        }
        serviceScope.launch {
            settingsRepository.dictionaryFlow.collectLatest { entries ->
                withContext(Dispatchers.Default) {
                    runee.`fun`.keyboard.data.DictionaryEngine.prewarmIndex(entries)
                }
                latestDictionary = entries
                dictionaryState.value = entries
                controller.refreshState(latestSettings, latestDictionary)
            }
        }
        serviceScope.launch {
            settingsRepository.clipboardFlow.collectLatest { items ->
                clipboardState.value = items
            }
        }
        serviceScope.launch {
            settingsRepository.suggestionLastUsedFlow.collectLatest { usageMap ->
                controller.updateUsageTimestamps(usageMap)
                if (latestDictionary.isNotEmpty()) {
                    controller.refreshState(latestSettings, latestDictionary)
                }
            }
        }
    }

    override fun onCreateInputView(): View {
        applyImeWindowSystemBars()

        val decorView = window?.window?.decorView
        if (decorView != null) {
            decorView.setViewTreeLifecycleOwner(lifecycleOwner)
            decorView.setViewTreeViewModelStoreOwner(lifecycleOwner)
            decorView.setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            ViewCompat.setOnApplyWindowInsetsListener(decorView) { view, insets ->
                val mask = WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
                val ins = insets.getInsetsIgnoringVisibility(mask)
                imeSystemBarInsets = mergeSystemBarInsets(
                    ImeSystemBarInsets(ins.left, ins.top, ins.right, ins.bottom),
                    readFallbackSystemBarInsets(this@KeyboardImeService, view)
                )
                insets
            }
        }

        return ComposeView(this).apply {
            inputComposeView = this
            // Mencegah ComposeView IME dan anak internalnya (AndroidComposeView) mengambil fokus dari
            // kolom teks host, agar editor web (Chrome/AI Studio) tidak mereset kursor ke ujung teks.
            disableFocusRecursively(this)
            setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) {
                    if (child != null) disableFocusRecursively(child)
                }

                override fun onChildViewRemoved(parent: View?, child: View?) = Unit
            })
            isHapticFeedbackEnabled = true

            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)

            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    applyImeWindowSystemBars()
                    ViewCompat.requestApplyInsets(v)
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            })

            setContent {
                val settings by settingsState.collectAsState()
                val dictionary by dictionaryState.collectAsState()
                val clipboard by clipboardState.collectAsState()

                KeyboardView(
                    controller = controller,
                    settings = settings,
                    personalEntries = dictionary,
                    clipboardItems = clipboard,
                    applySystemBarInsets = true,
                    isImeFloatingOverlay = true,
                    minimumSystemBarInsets = imeSystemBarInsets,
                    onPasteClipboard = { text ->
                        serviceScope.launch {
                            controller.pasteTextChunked(text, settings, dictionary)
                        }
                    },
                    onPasteClipboardItem = { item: ClipboardItem ->
                        serviceScope.launch {
                            try {
                                val fullResult = settingsRepository.getClipboardFullText(item.id)
                                val fullText = fullResult.getOrElse {
                                    showBriefClipboardError(KeyboardApp.getString(R.string.clip_load_failed))
                                    return@launch
                                }
                                val textToPaste = fullText ?: item.preview
                                controller.pasteTextChunked(textToPaste, settings, dictionary)
                            } catch (_: Throwable) {
                                showBriefClipboardError(KeyboardApp.getString(R.string.clip_paste_failed))
                            }
                        }
                    },
                    onMoveClipboardItemToSnip = { item: ClipboardItem ->
                        serviceScope.launch {
                            settingsRepository.moveClipboardItemToSnip(
                                clipboardId = item.id,
                                fallbackText = item.preview
                            ).onSuccess {
                                showBriefClipboardError(KeyboardApp.getString(R.string.clip_moved_to_snip))
                            }.onFailure { err ->
                                showBriefClipboardError(
                                    err.message?.takeIf { it.isNotBlank() }
                                        ?: KeyboardApp.getString(R.string.clip_move_to_snip_failed)
                                )
                            }
                        }
                    },
                    onRequestCtrlPaste = {
                        serviceScope.launch {
                            try {
                                val sysText = withContext(Dispatchers.IO) {
                                    readSystemClipboardTextSafe().orEmpty()
                                }
                                val fullText = sysText.ifEmpty {
                                    settingsRepository.getLatestClipboardFullText().getOrNull().orEmpty()
                                }
                                if (fullText.length >= TextChunker.DIRECT_PASTE_MAX_CHARS) {
                                    controller.pasteTextChunked(fullText, settings, dictionary)
                                } else {
                                    controller.onCtrlPaste(fullText, settings, dictionary)
                                }
                            } catch (_: Throwable) {
                                showBriefClipboardError(KeyboardApp.getString(R.string.clip_paste_clipboard_failed))
                            }
                        }
                    },
                    onCopySelectionToClipboard = { selected ->
                        serviceScope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        clipboardManager?.setPrimaryClip(ClipData.newPlainText("Keyboard", selected))
                                    }
                                }
                                settingsRepository.addClipboardText(selected)
                                    .onFailure { showBriefClipboardError(KeyboardApp.getString(R.string.copy_save_failed)) }
                            } catch (_: Throwable) {
                                showBriefClipboardError(KeyboardApp.getString(R.string.copy_text_failed))
                            }
                        }
                    },
                    onToggleFloatingMode = {
                        serviceScope.launch {
                            settingsRepository.updateSettings { it.copy(floatingModeEnabled = !it.floatingModeEnabled) }
                        }
                    },
                    onSaveFloatingPosition = { posX, posY ->
                        serviceScope.launch {
                            settingsRepository.updateSettings(markPendingSync = false) {
                                it.copy(
                                    floatingPosX = posX.coerceIn(0f, 1f),
                                    floatingPosY = posY.coerceIn(0f, 1f)
                                )
                            }
                        }
                        window?.window?.decorView?.requestLayout()
                    },
                    onFloatingBoundsChanged = { newRect ->
                        val prev = floatingBoundsRect
                        val significantChange = kotlin.math.abs(prev.left - newRect.left) > 2 ||
                            kotlin.math.abs(prev.top - newRect.top) > 2 ||
                            kotlin.math.abs(prev.right - newRect.right) > 2 ||
                            kotlin.math.abs(prev.bottom - newRect.bottom) > 2
                        floatingBoundsRect = Rect(newRect)
                        if (significantChange && latestSettings.floatingModeEnabled) {
                            window?.window?.decorView?.requestLayout()
                        }
                    },
                    onShowInputMethodPicker = {
                        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.showInputMethodPicker()
                    },
                    onAiActionTap = { action ->
                        handleAiAction(action, settings)
                    },
                    onAiCancelTap = {
                        aiJob?.cancel()
                        aiJob = null
                        controller.cancelAiRequest()
                    }
                )
            }
        }
    }

    private fun handleAiAction(action: AiTextAction, settings: KeyboardSettings) {
        aiJob?.cancel()
        aiJob = null
        if (controller.isPasswordField || !settings.hasGeminiApiKey) return
        val selected = controller.getSelectedText()
        if (selected.isBlank()) return
        if (selected.length > GeminiTextClient.MAX_INPUT_CHARS) {
            showBriefClipboardError(KeyboardApp.getString(R.string.ai_err_too_long, GeminiTextClient.MAX_INPUT_CHARS))
            return
        }
        val reqGen = controller.beginAiRequest(action)
        aiJob = serviceScope.launch {
            val apiKey = withContext(Dispatchers.IO) {
                settingsRepository.getGeminiApiKeyOrNull().orEmpty()
            }
            if (apiKey.isEmpty()) {
                controller.failAiRequest(reqGen)
                showBriefClipboardError(KeyboardApp.getString(R.string.ai_err_empty_key))
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                GeminiTextClient.process(apiKey = apiKey, inputText = selected, action = action)
            }
            when (result) {
                is GeminiResult.Success -> {
                    controller.applyAiResult(
                        resultText = result.text,
                        originalText = selected,
                        requestGeneration = reqGen
                    )
                }
                is GeminiResult.Failure -> {
                    controller.failAiRequest(reqGen)
                    val msg = when (result.kind) {
                        GeminiResult.ErrorKind.EMPTY_KEY -> KeyboardApp.getString(R.string.ai_err_empty_key)
                        GeminiResult.ErrorKind.INVALID_KEY -> KeyboardApp.getString(R.string.ai_err_invalid_key, result.httpCode)
                        GeminiResult.ErrorKind.RATE_LIMITED -> KeyboardApp.getString(R.string.ai_err_rate_limited)
                        GeminiResult.ErrorKind.TOO_LONG -> KeyboardApp.getString(R.string.ai_err_too_long, GeminiTextClient.MAX_INPUT_CHARS)
                        GeminiResult.ErrorKind.NETWORK -> KeyboardApp.getString(R.string.ai_err_network)
                        GeminiResult.ErrorKind.BAD_RESPONSE -> KeyboardApp.getString(R.string.ai_err_bad_response)
                    }
                    showBriefClipboardError(msg)
                }
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        aiJob?.cancel()
        aiJob = null
        applyImeWindowSystemBars()
        lifecycleOwner.onWindowShown()
        val inputType = info?.inputType ?: 0
        val typeClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val isPassword = (typeClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            )) || (typeClass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)

        val imeOptions = info?.imeOptions ?: 0
        val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val action = if (noEnterAction) {
            EnterActionType.ENTER
        } else {
            when (imeOptions and EditorInfo.IME_MASK_ACTION) {
                EditorInfo.IME_ACTION_SEARCH -> EnterActionType.SEARCH
                EditorInfo.IME_ACTION_SEND -> EnterActionType.SEND
                EditorInfo.IME_ACTION_NEXT -> EnterActionType.NEXT
                EditorInfo.IME_ACTION_DONE -> EnterActionType.DONE
                EditorInfo.IME_ACTION_GO -> EnterActionType.GO
                else -> EnterActionType.ENTER
            }
        }

        val hasNoSuggestionsFlag = (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0
        val isMultiLineFlag = (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        // Seperti HeliBoard (InputAttributes.isTypeNull / InputLogic): kolom web biasa
        // (TYPE_TEXT_VARIATION_WEB_EDIT_TEXT) tetap memakai deleteSurroundingText;
        // hanya editor mentah (TYPE_NULL atau multi-baris tanpa saran) yang dipaksa mode tombol keras.
        val isRawOrWebCodeEditor = inputType == InputType.TYPE_NULL ||
            (typeClass == InputType.TYPE_CLASS_TEXT && hasNoSuggestionsFlag && isMultiLineFlag)

        target.onEditorStarted(
            isRawOrWebCodeEditor = isRawOrWebCodeEditor,
            isPasswordField = isPassword
        )
        target.onSelectionUpdated(
            newSelStart = info?.initialSelStart ?: -1,
            newSelEnd = info?.initialSelEnd ?: -1
        )
        controller.configureForEditor(
            isPassword = isPassword,
            actionType = action,
            settings = latestSettings,
            personalEntries = latestDictionary,
            preservePage = restarting && isPassword == controller.isPasswordField
        )
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        val externalJump = target.onSelectionUpdated(newSelStart, newSelEnd)
        val hasSelection = newSelStart >= 0 && newSelEnd >= 0 && newSelStart != newSelEnd
        controller.onSelectionUpdatedFromIme(
            hasSelection = hasSelection,
            externalJump = externalJump
        )
        if (hasSelection && !controller.isPasswordField && latestSettings.hasGeminiApiKey) {
            serviceScope.launch(Dispatchers.IO) {
                val apiKey = settingsRepository.getGeminiApiKeyOrNull() ?: return@launch
                GeminiTextClient.prewarm(apiKey)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyImeWindowSystemBars()
    }

    override fun onEvaluateFullscreenMode(): Boolean {
        if (latestSettings.floatingModeEnabled) return false
        return super.onEvaluateFullscreenMode()
    }

    override fun onComputeInsets(outInsets: Insets?) {
        super.onComputeInsets(outInsets)
        if (outInsets == null || !latestSettings.floatingModeEnabled) return
        val decorView = window?.window?.decorView ?: return
        val decorHeight = decorView.height
        val decorWidth = decorView.width
        if (decorHeight <= 0 || decorWidth <= 0) return

        outInsets.contentTopInsets = decorHeight
        outInsets.visibleTopInsets = decorHeight
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        if (!floatingBoundsRect.isEmpty) {
            outInsets.touchableRegion.set(floatingBoundsRect)
        } else {
            val metrics = resources.displayMetrics
            val floatingW = KeyboardLayoutMetrics.floatingWidthPx(metrics.widthPixels, metrics.heightPixels).toInt()
            val left = ((decorWidth - floatingW) / 2).coerceAtLeast(0)
            val fallbackTop = (decorHeight / 2).coerceAtLeast(0)
            outInsets.touchableRegion.set(left, fallbackTop, (left + floatingW).coerceAtMost(decorWidth), decorHeight)
        }
    }

    private fun applyImeWindowSystemBars() {
        val win = window?.window ?: return
        win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        WindowCompat.setDecorFitsSystemWindows(win, false)
        @Suppress("DEPRECATION")
        win.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            win.isNavigationBarContrastEnforced = false
        }
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(win, win.decorView).isAppearanceLightNavigationBars = !isDark
        // Aplikasi tertentu menyembunyikan inset WindowInsets.navigationBars pada SoftInputWindow;
        // refresh inset langsung dari WindowMetrics / rootWindowInsets tiap jendela tampil.
        imeSystemBarInsets = readFallbackSystemBarInsets(this, win.decorView)
        ViewCompat.requestApplyInsets(win.decorView)
        inputComposeView?.let { ViewCompat.requestApplyInsets(it) }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        applyImeWindowSystemBars()
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        lifecycleOwner.onWindowHidden()
    }

    override fun onDestroy() {
        aiJob?.cancel()
        aiJob = null
        inputComposeView = null
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        lifecycleOwner.onDestroy()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        internal fun disableFocusRecursively(view: View) {
            view.isFocusable = false
            view.isFocusableInTouchMode = false
            if (view is ViewGroup) {
                view.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                for (i in 0 until view.childCount) {
                    disableFocusRecursively(view.getChildAt(i))
                }
            }
        }
    }

    internal class InputConnectionImeTarget(
        private val icProvider: () -> InputConnection?,
        private val onOpenSettings: () -> Unit
    ) : ImeTarget {

        private var hasKnownSelection: Boolean = false
        private var expectedSelStart: Int = -1
        private var expectedSelEnd: Int = -1
        private val pendingExpectedSelections = ArrayDeque<Pair<Int, Int>>(16)
        private var pendingUnknownSelfEdits: Int = 0
        private var isRawOrWebCodeEditor: Boolean = false
        private var isPasswordField: Boolean = false

        fun onEditorStarted(isRawOrWebCodeEditor: Boolean, isPasswordField: Boolean = false) {
            this.isRawOrWebCodeEditor = isRawOrWebCodeEditor
            this.isPasswordField = isPasswordField
            // Status editor sebelumnya tidak berlaku untuk editor baru. Tanpa reset, posisi kursor lama
            // ikut dipakai dan commit berikutnya bisa salah hitung.
            hasKnownSelection = false
            expectedSelStart = -1
            expectedSelEnd = -1
            pendingExpectedSelections.clear()
            pendingUnknownSelfEdits = 0
        }

        private fun markSelfEdit(
            newExpectedStart: Int = -1,
            newExpectedEnd: Int = -1,
            clearSelection: Boolean = true
        ) {
            if (clearSelection) {
                hasKnownSelection = false
            }
            if (newExpectedStart >= 0 && newExpectedEnd >= 0) {
                expectedSelStart = newExpectedStart
                expectedSelEnd = newExpectedEnd
                hasKnownSelection = newExpectedStart != newExpectedEnd
                if (pendingExpectedSelections.size >= 32) {
                    pendingExpectedSelections.removeFirst()
                }
                pendingExpectedSelections.addLast(newExpectedStart to newExpectedEnd)
            } else {
                expectedSelStart = -1
                expectedSelEnd = -1
                pendingExpectedSelections.clear()
                pendingUnknownSelfEdits = (pendingUnknownSelfEdits + 1).coerceAtMost(32)
            }
        }

        /**
         * Pelacakan seleksi standar HeliBoard: membedakan edit sendiri (termasuk ketikan cepat
         * beruntun yang digabung editor) dari perpindahan kursor eksternal pengguna tanpa jendela
         * buta berbasis waktu, sehingga sentuhan kursor di kolom teks kecil langsung terdeteksi.
         */
        fun onSelectionUpdated(newSelStart: Int, newSelEnd: Int): Boolean {
            hasKnownSelection = newSelStart >= 0 && newSelEnd >= 0 && newSelStart != newSelEnd
            if (newSelStart < 0 || newSelEnd < 0) {
                expectedSelStart = -1
                expectedSelEnd = -1
                pendingExpectedSelections.clear()
                pendingUnknownSelfEdits = 0
                return false
            }
            val matchIndex = pendingExpectedSelections.indexOfFirst { (s, e) ->
                s == newSelStart && e == newSelEnd
            }
            if (matchIndex >= 0) {
                repeat(matchIndex + 1) { pendingExpectedSelections.removeFirst() }
                if (pendingExpectedSelections.isEmpty()) {
                    expectedSelStart = newSelStart
                    expectedSelEnd = newSelEnd
                }
                return false
            }
            if (expectedSelStart == newSelStart && expectedSelEnd == newSelEnd) {
                return false
            }
            if (pendingUnknownSelfEdits > 0) {
                pendingUnknownSelfEdits--
                expectedSelStart = newSelStart
                expectedSelEnd = newSelEnd
                return false
            }
            pendingExpectedSelections.clear()
            pendingUnknownSelfEdits = 0
            expectedSelStart = newSelStart
            expectedSelEnd = newSelEnd
            return true
        }

        override fun getTextBeforeCursor(n: Int): String =
            icProvider()?.getTextBeforeCursor(n, 0)?.toString().orEmpty()

        override fun getSelectedText(): String =
            icProvider()?.getSelectedText(0)?.toString().orEmpty()

        override fun commitText(text: String) {
            val ic = icProvider() ?: return
            val nextEnd = if (expectedSelStart >= 0 && expectedSelEnd >= 0) {
                minOf(expectedSelStart, expectedSelEnd) + text.length
            } else {
                -1
            }
            markSelfEdit(newExpectedStart = nextEnd, newExpectedEnd = nextEnd)
            ic.commitText(text, 1)
        }

        private fun dispatchHardwareDel(ic: InputConnection) {
            val now = SystemClock.uptimeMillis()
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0, 0))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0, 0))
        }

        private fun deleteActiveSelection(ic: InputConnection, liveSelection: String) {
            val nextEnd = if (expectedSelStart >= 0 && expectedSelEnd >= 0) {
                minOf(expectedSelStart, expectedSelEnd)
            } else {
                -1
            }
            markSelfEdit(newExpectedStart = nextEnd, newExpectedEnd = nextEnd)
            val committed = runCatching { ic.commitText("", 1) }.getOrDefault(false)
            val remainingSelection = runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()
            if (!committed || remainingSelection == liveSelection) {
                markSelfEdit()
                dispatchHardwareDel(ic)
            }
        }

        private fun isUnchangedSnapshot(before: String, after: String?, windowSize: Int): Boolean {
            if (after == null || after != before) return false
            // If the window was full of identical chars (e.g. 32 'a's), deleting 1 char keeps the same suffix window.
            val saturatedUniform = before.length >= windowSize && before.all { it == before[0] }
            return !saturatedUniform
        }

        override fun deleteBeforeCursor(count: Int) {
            if (count <= 0) return
            val ic = icProvider() ?: return
            val liveSelection = runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()
            if (!liveSelection.isNullOrEmpty()) {
                deleteActiveSelection(ic, liveSelection)
                return
            }
            if (hasKnownSelection) {
                hasKnownSelection = false
            }

            val nextEnd = if (expectedSelStart >= 0 && expectedSelEnd >= count && expectedSelStart == expectedSelEnd) {
                expectedSelEnd - count
            } else {
                -1
            }
            markSelfEdit(newExpectedStart = nextEnd, newExpectedEnd = nextEnd)
            val windowSize = (count + 16).coerceIn(32, 64)
            val textBefore = runCatching { ic.getTextBeforeCursor(windowSize, 0)?.toString() }.getOrNull()
            if (isRawOrWebCodeEditor || textBefore.isNullOrEmpty()) {
                repeat(count) { dispatchHardwareDel(ic) }
                return
            }
            val deleted = runCatching { ic.deleteSurroundingText(count, 0) }.getOrDefault(false)
            val textAfter = runCatching { ic.getTextBeforeCursor(windowSize, 0)?.toString() }.getOrNull()
            if (!deleted || isUnchangedSnapshot(textBefore, textAfter, windowSize)) {
                repeat(count) { dispatchHardwareDel(ic) }
            }
        }

        override fun deleteSingleCodePointBeforeCursor() {
            val ic = icProvider() ?: return
            val liveSelection = runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()
            if (!liveSelection.isNullOrEmpty()) {
                deleteActiveSelection(ic, liveSelection)
                return
            }
            if (hasKnownSelection) {
                hasKnownSelection = false
            }

            val windowSize = 32
            val textBefore = runCatching { ic.getTextBeforeCursor(windowSize, 0)?.toString() }.getOrNull()
            val deletedUtf16Len = if (!textBefore.isNullOrEmpty()) {
                Character.charCount(Character.codePointBefore(textBefore, textBefore.length))
            } else {
                -1
            }
            val nextEnd = if (deletedUtf16Len > 0 && expectedSelStart >= 0 &&
                expectedSelStart == expectedSelEnd && expectedSelEnd >= deletedUtf16Len
            ) {
                expectedSelEnd - deletedUtf16Len
            } else {
                -1
            }
            markSelfEdit(newExpectedStart = nextEnd, newExpectedEnd = nextEnd)
            if (isRawOrWebCodeEditor || textBefore.isNullOrEmpty()) {
                dispatchHardwareDel(ic)
                return
            }
            val deleted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching { ic.deleteSurroundingTextInCodePoints(1, 0) }.getOrDefault(false)
            } else {
                false
            } || runCatching { ic.deleteSurroundingText(1, 0) }.getOrDefault(false)
            val textAfter = runCatching { ic.getTextBeforeCursor(windowSize, 0)?.toString() }.getOrNull()
            if (!deleted || isUnchangedSnapshot(textBefore, textAfter, windowSize)) {
                dispatchHardwareDel(ic)
            }
        }

        override fun replaceWordBeforeCursor(oldWordLength: Int, newText: String) {
            val ic = icProvider() ?: return
            if (oldWordLength <= 0) {
                val nextEnd = if (expectedSelStart >= 0 && expectedSelEnd >= 0) {
                    minOf(expectedSelStart, expectedSelEnd) + newText.length
                } else {
                    -1
                }
                markSelfEdit(newExpectedStart = nextEnd, newExpectedEnd = nextEnd)
                ic.commitText(newText, 1)
                return
            }
            // Kolom password dan editor mentah menyembunyikan teks: getTextBeforeCursor kosong,
            // sehingga deleteSurroundingText tidak bisa diandalkan. Pakai DEL keras.
            val windowSize = (oldWordLength + 16).coerceIn(32, 64)
            val textBefore = runCatching { ic.getTextBeforeCursor(windowSize, 0)?.toString() }.getOrNull()
            val safeDeleteLen = if (!textBefore.isNullOrEmpty()) {
                minOf(oldWordLength, textBefore.length)
            } else {
                oldWordLength
            }
            val nextEnd = if (!hasKnownSelection && expectedSelStart >= 0 && expectedSelEnd >= safeDeleteLen) {
                expectedSelEnd - safeDeleteLen + newText.length
            } else {
                -1
            }
            markSelfEdit(newExpectedStart = nextEnd, newExpectedEnd = nextEnd)
            if (textBefore.isNullOrEmpty()) {
                // Teks benar-benar tersembunyi (kolom password / TYPE_NULL): DEL keras satu-satunya
                // jalan, dibungkus batch agar urutannya terhadap commitText tetap terjaga.
                ic.beginBatchEdit()
                try {
                    repeat(oldWordLength) { dispatchHardwareDel(ic) }
                    ic.commitText(newText, 1)
                } finally {
                    ic.endBatchEdit()
                }
                return
            }
            // Teks sebelum kursor terlihat, termasuk editor mentah multi-baris tanpa saran seperti
            // editor .txt di file manager: jangan pakai DEL keras. KEYCODE_DEL di editor seperti itu
            // diproses asinkron lewat antrean tombol, sehingga bisa tiba sesudah commitText dan
            // memotong akhir entri yang baru disisipkan sementara awalan prefix-nya tertinggal.
            // Seperti HeliBoard (RichInputConnection.replaceTextAtCursor): hapus dan tulis dibungkus
            // satu batch tanpa membaca getTextBeforeCursor di tengah batch. Editor yang menunda batch
            // (Compose RecordingInputConnection, Chrome ThreadedInputConnection) mengembalikan teks
            // lama selama batch terbuka; membaca snapshot di dalam batch memicu KEYCODE_DEL palsu yang
            // dieksekusi asinkron sesudah commitText dan memotong akhir teks saran.
            ic.beginBatchEdit()
            try {
                val deleted = runCatching { ic.deleteSurroundingText(safeDeleteLen, 0) }.getOrDefault(false)
                if (!deleted) {
                    repeat(safeDeleteLen) { dispatchHardwareDel(ic) }
                }
                ic.commitText(newText, 1)
            } finally {
                ic.endBatchEdit()
            }
        }

        /**
         * Menghitung posisi kursor tujuan dari teks sekitar (getTextBeforeCursor/getTextAfterCursor)
         * mengikuti standar HeliBoard, tanpa memanggil getExtractedText yang rentan melompat di kolom
         * kecil berisi teks panjang. Mengembalikan null jika editor menyembunyikan teks sekitar.
         */
        private fun computeMovedCaretFromSurroundingText(
            ic: InputConnection,
            curCaret: Int,
            delta: Int
        ): Int? {
            val steps = kotlin.math.abs(delta)
            val fetchChars = (steps * 4 + 8).coerceAtMost(128)
            if (delta < 0) {
                if (curCaret == 0) return 0
                val before = runCatching { ic.getTextBeforeCursor(fetchChars, 0)?.toString() }.getOrNull()
                if (before.isNullOrEmpty()) return null
                val (edgeLocal, remaining) = walkCodePointsWithin(before, before.length, delta)
                val utf16Moved = before.length - edgeLocal
                if (remaining == 0) return (curCaret - utf16Moved).coerceAtLeast(0)
                return if (curCaret <= before.length) 0 else null
            } else {
                val after = runCatching { ic.getTextAfterCursor(fetchChars, 0)?.toString() }.getOrNull()
                    ?: return null
                if (after.isEmpty()) {
                    if (curCaret > 0) {
                        val probeBefore = runCatching { ic.getTextBeforeCursor(1, 0)?.toString() }.getOrNull()
                        if (probeBefore.isNullOrEmpty()) return null
                    }
                    return curCaret
                }
                val (edgeLocal, remaining) = walkCodePointsWithin(after, 0, delta)
                if (remaining == 0) return curCaret + edgeLocal
                return if (after.length < fetchChars) curCaret + after.length else null
            }
        }

        override fun moveCursor(delta: Int, extendSelection: Boolean) {
            if (delta == 0) return
            val ic = icProvider() ?: return
            // Jalur utama standar HeliBoard: pakai posisi kursor terlacak + teks sekitar tanpa getExtractedText.
            if (!isRawOrWebCodeEditor && expectedSelStart >= 0 && expectedSelEnd >= 0) {
                val curAnchor = expectedSelStart
                val curCaret = expectedSelEnd
                val targetCaret = computeMovedCaretFromSurroundingText(ic, curCaret, delta)
                if (targetCaret != null) {
                    val newAnchor = if (extendSelection) curAnchor else targetCaret
                    if (newAnchor != curAnchor || targetCaret != curCaret) {
                        markSelfEdit(
                            newExpectedStart = newAnchor,
                            newExpectedEnd = targetCaret,
                            clearSelection = !extendSelection
                        )
                        ic.setSelection(newAnchor, targetCaret)
                    }
                    return
                }
                markSelfEdit(clearSelection = !extendSelection)
                sendArrowKeys(ic, delta, kotlin.math.abs(delta), extendSelection)
                return
            }
            // Fallback bila editor belum mengirim onUpdateSelection: pakai ExtractedText hanya jika
            // selectionStart/End valid (tidak negatif dan berada dalam panjang window).
            val extracted = runCatching { ic.getExtractedText(ExtractedTextRequest(), 0) }.getOrNull()
            val window = extracted?.text
            if (extracted != null && window != null &&
                extracted.selectionStart >= 0 && extracted.selectionEnd >= 0 &&
                extracted.selectionStart <= window.length && extracted.selectionEnd <= window.length
            ) {
                // ExtractedText bisa berupa potongan teks. selectionStart/End relatif terhadap window,
                // posisi absolut di dokumen = startOffset + selection. Tanpa startOffset kursor melompat.
                val text = window.toString()
                val base = extracted.startOffset.coerceAtLeast(0)
                val anchorLocal = extracted.selectionStart
                val caretLocal = extracted.selectionEnd
                val (edgeLocal, remaining) = walkCodePointsWithin(text, caretLocal, delta)
                val edge = base + edgeLocal
                val anchor = if (extendSelection) base + anchorLocal else edge
                if (remaining == 0) {
                    markSelfEdit(
                        newExpectedStart = anchor,
                        newExpectedEnd = edge,
                        clearSelection = !extendSelection
                    )
                    ic.setSelection(anchor, edge)
                } else {
                    markSelfEdit(clearSelection = !extendSelection)
                    ic.setSelection(anchor, edge)
                    // Target di luar window: berhenti di tepi window, sisanya ditempuh editor lewat DPAD.
                    sendArrowKeys(ic, delta, remaining, extendSelection)
                }
            } else {
                markSelfEdit(clearSelection = !extendSelection)
                sendArrowKeys(ic, delta, kotlin.math.abs(delta), extendSelection)
            }
        }

        private fun sendArrowKeys(ic: InputConnection, delta: Int, count: Int, extendSelection: Boolean) {
            val keyCode = if (delta < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            val meta = if (extendSelection) KeyEvent.META_SHIFT_ON else 0
            repeat(count) {
                val now = SystemClock.uptimeMillis()
                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
            }
        }

        private fun sendCtrlKey(ic: InputConnection, keyCode: Int): Boolean {
            val now = SystemClock.uptimeMillis()
            val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
            val downOk = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
            val upOk = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
            return downOk || upOk
        }

        override fun deleteAfterCursor(count: Int) {
            if (count <= 0) return
            val ic = icProvider() ?: return
            markSelfEdit(clearSelection = true)
            if (!isPasswordField && !isRawOrWebCodeEditor) {
                val deleted = runCatching { ic.deleteSurroundingText(0, count) }.getOrDefault(false)
                if (deleted) return
            }
            repeat(count) {
                val now = SystemClock.uptimeMillis()
                runCatching {
                    ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_FORWARD_DEL, 0, 0))
                    ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_FORWARD_DEL, 0, 0))
                }
            }
        }

        override fun sendSpecialKey(keyCode: Int): Boolean {
            val ic = icProvider() ?: return false
            markSelfEdit(clearSelection = true)
            val now = SystemClock.uptimeMillis()
            return runCatching {
                val downOk = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0))
                val upOk = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, 0))
                downOk || upOk
            }.getOrDefault(false)
        }

        override fun selectAll() {
            val ic = icProvider() ?: return
            markSelfEdit(clearSelection = false)
            runCatching {
                if (!ic.performContextMenuAction(android.R.id.selectAll)) {
                    sendCtrlKey(ic, KeyEvent.KEYCODE_A)
                }
            }
        }

        override fun copy(): String {
            val ic = icProvider() ?: return ""
            return runCatching {
                val selected = ic.getSelectedText(0)?.toString().orEmpty()
                if (!ic.performContextMenuAction(android.R.id.copy)) {
                    sendCtrlKey(ic, KeyEvent.KEYCODE_C)
                }
                selected
            }.getOrDefault("")
        }

        override fun cut(): String {
            val ic = icProvider() ?: return ""
            markSelfEdit()
            return runCatching {
                val selected = ic.getSelectedText(0)?.toString().orEmpty()
                if (!ic.performContextMenuAction(android.R.id.cut)) {
                    sendCtrlKey(ic, KeyEvent.KEYCODE_X)
                }
                selected
            }.getOrDefault("")
        }

        override fun paste(fallbackText: String): Boolean {
            val ic = icProvider() ?: return false
            markSelfEdit()
            return runCatching {
                if (ic.performContextMenuAction(android.R.id.paste)) {
                    return true
                }
                if (fallbackText.isNotEmpty()) {
                    ic.commitText(fallbackText, 1)
                    return true
                }
                sendCtrlKey(ic, KeyEvent.KEYCODE_V)
                true
            }.getOrDefault(false)
        }

        override fun save(): Boolean {
            val ic = icProvider() ?: return false
            return runCatching {
                sendCtrlKey(ic, KeyEvent.KEYCODE_S)
            }.getOrDefault(false)
        }

        private fun dispatchHardwareEnter(ic: InputConnection): Boolean {
            val now = SystemClock.uptimeMillis()
            val downOk = runCatching {
                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0, 0))
            }.getOrDefault(false)
            val upOk = runCatching {
                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0, 0))
            }.getOrDefault(false)
            return downOk || upOk
        }

        override fun insertNewline() {
            val ic = icProvider() ?: return
            val nextEnd = if (expectedSelStart >= 0 && expectedSelEnd >= 0) {
                minOf(expectedSelStart, expectedSelEnd) + 1
            } else {
                -1
            }
            markSelfEdit(newExpectedStart = nextEnd, newExpectedEnd = nextEnd)
            if (isRawOrWebCodeEditor) {
                if (!dispatchHardwareEnter(ic)) {
                    runCatching { ic.commitText("\n", 1) }
                }
            } else {
                val committed = runCatching { ic.commitText("\n", 1) }.getOrDefault(false)
                if (!committed) {
                    dispatchHardwareEnter(ic)
                }
            }
        }

        override fun performEnterAction(actionType: EnterActionType) {
            val ic = icProvider() ?: return
            markSelfEdit()
            val editorAction = when (actionType) {
                EnterActionType.SEARCH -> EditorInfo.IME_ACTION_SEARCH
                EnterActionType.SEND -> EditorInfo.IME_ACTION_SEND
                EnterActionType.NEXT -> EditorInfo.IME_ACTION_NEXT
                EnterActionType.DONE -> EditorInfo.IME_ACTION_DONE
                EnterActionType.GO -> EditorInfo.IME_ACTION_GO
                EnterActionType.ENTER -> EditorInfo.IME_ACTION_UNSPECIFIED
            }
            if (editorAction != EditorInfo.IME_ACTION_UNSPECIFIED) {
                val handled = runCatching { ic.performEditorAction(editorAction) }.getOrDefault(false)
                if (!handled && !dispatchHardwareEnter(ic)) {
                    runCatching { ic.commitText("\n", 1) }
                }
            } else {
                if (!dispatchHardwareEnter(ic)) {
                    runCatching { ic.commitText("\n", 1) }
                }
            }
        }

        override fun openAppSettings() {
            onOpenSettings()
        }
    }
}
