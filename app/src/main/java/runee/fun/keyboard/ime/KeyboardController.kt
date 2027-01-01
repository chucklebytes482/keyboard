package runee.`fun`.keyboard.ime

import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import runee.`fun`.keyboard.KeyboardApp
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.AiTextAction
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.FolderChoice
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.SecretVault
import runee.`fun`.keyboard.data.TotpGenerator
import runee.`fun`.keyboard.data.FontStyleConverter
import runee.`fun`.keyboard.data.TextChunker
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Satu kolom bilah saran A2F = satu akun ([entryId]): kode 6 digit (baris atas) dan email (baris bawah).
 * [email] kosong jika akun tidak punya email; [shortEmail] adalah versi terpotong untuk tampilan.
 */
data class A2fChip(
    val entryId: String,
    val code: String,
    val email: String,
    val shortEmail: String
)

enum class KeyboardPage {
    QWERTY,
    SYMBOLS_1
}

enum class UtilityPanel {
    NONE,
    CLIPBOARD
}

enum class ShiftState {
    OFF,
    SHIFTED,
    CAPS_LOCK
}

enum class CtrlState {
    OFF,
    ARMED
}

enum class EnterActionType(@param:StringRes private val labelRes: Int?) {
    ENTER(null),
    SEARCH(R.string.enter_search),
    SEND(R.string.enter_send),
    NEXT(R.string.enter_next),
    DONE(R.string.enter_done),
    GO(R.string.enter_go);

    /** Teks tombol Enter mengikuti bahasa aktif. Panah "↵" adalah simbol, tidak diterjemahkan. */
    val label: String get() = labelRes?.let { KeyboardApp.getString(it) } ?: "↵"
}

interface ImeTarget {
    fun getTextBeforeCursor(n: Int): String
    fun getSelectedText(): String
    fun commitText(text: String)
    fun deleteBeforeCursor(count: Int)
    fun deleteAfterCursor(count: Int) {}
    fun deleteSingleCodePointBeforeCursor() = deleteBeforeCursor(1)
    fun replaceWordBeforeCursor(oldWordLength: Int, newText: String)
    fun moveCursor(delta: Int, extendSelection: Boolean = false)
    fun sendSpecialKey(keyCode: Int): Boolean = false
    fun selectAll()
    fun copy(): String = getSelectedText()
    fun cut(): String = getSelectedText()
    fun paste(fallbackText: String): Boolean {
        if (fallbackText.isNotEmpty()) {
            commitText(fallbackText)
            return true
        }
        return false
    }
    fun save(): Boolean = false
    fun insertNewline() = commitText("\n")
    fun performEnterAction(actionType: EnterActionType)
    fun openAppSettings() {}
}

internal fun shiftIndexByCodePoints(text: CharSequence, startIndex: Int, codePointDelta: Int): Int {
    var pos = startIndex.coerceIn(0, text.length)
    if (codePointDelta < 0) {
        repeat(-codePointDelta) {
            if (pos <= 0) return 0
            val cp = Character.codePointBefore(text, pos)
            pos = (pos - Character.charCount(cp)).coerceAtLeast(0)
        }
    } else if (codePointDelta > 0) {
        repeat(codePointDelta) {
            if (pos >= text.length) return text.length
            val cp = Character.codePointAt(text, pos)
            pos = (pos + Character.charCount(cp)).coerceAtMost(text.length)
        }
    }
    return pos
}

/**
 * Sama seperti [shiftIndexByCodePoints], tapi juga mengembalikan sisa langkah yang tidak bisa ditempuh
 * karena sudah menyentuh batas [text]. Dipakai saat editor hanya mengembalikan sebagian teks (partial).
 * Hasil: posisi terakhir di dalam [text] dan jumlah code point yang belum ditempuh (0 bila semua tuntas).
 */
internal fun walkCodePointsWithin(text: CharSequence, startIndex: Int, codePointDelta: Int): Pair<Int, Int> {
    var pos = startIndex.coerceIn(0, text.length)
    var remaining = kotlin.math.abs(codePointDelta)
    while (remaining > 0) {
        if (codePointDelta < 0) {
            if (pos <= 0) break
            pos -= Character.charCount(Character.codePointBefore(text, pos))
        } else if (codePointDelta > 0) {
            if (pos >= text.length) break
            pos += Character.charCount(Character.codePointAt(text, pos))
        } else {
            break
        }
        remaining--
    }
    return pos.coerceIn(0, text.length) to remaining
}

class TextFieldImeTarget(
    private val getValue: () -> TextFieldValue,
    private val setValue: (TextFieldValue) -> Unit,
    private val onOpenAppSettings: () -> Unit = {}
) : ImeTarget {

    var lastSentCtrlCombo: String? = null
    var lastSentSpecialKeyCode: Int? = null
        private set

    override fun openAppSettings() {
        onOpenAppSettings()
    }

    override fun getTextBeforeCursor(n: Int): String {
        val v = getValue()
        val end = v.selection.start.coerceIn(0, v.text.length)
        val start = (end - n).coerceAtLeast(0)
        return v.text.substring(start, end)
    }

    override fun getSelectedText(): String {
        val v = getValue()
        val min = v.selection.min.coerceIn(0, v.text.length)
        val max = v.selection.max.coerceIn(0, v.text.length)
        return if (max > min) v.text.substring(min, max) else ""
    }

    override fun commitText(text: String) {
        val v = getValue()
        val min = v.selection.min.coerceIn(0, v.text.length)
        val max = v.selection.max.coerceIn(0, v.text.length)
        val newText = v.text.substring(0, min) + text + v.text.substring(max)
        val newCursor = min + text.length
        setValue(TextFieldValue(text = newText, selection = TextRange(newCursor)))
    }

    override fun deleteBeforeCursor(count: Int) {
        val v = getValue()
        val min = v.selection.min.coerceIn(0, v.text.length)
        val max = v.selection.max.coerceIn(0, v.text.length)
        if (max > min) {
            val newText = v.text.substring(0, min) + v.text.substring(max)
            setValue(TextFieldValue(text = newText, selection = TextRange(min)))
        } else if (min > 0) {
            val delStart = (min - count).coerceAtLeast(0)
            val newText = v.text.substring(0, delStart) + v.text.substring(min)
            setValue(TextFieldValue(text = newText, selection = TextRange(delStart)))
        }
    }

    override fun deleteSingleCodePointBeforeCursor() {
        val v = getValue()
        val min = v.selection.min.coerceIn(0, v.text.length)
        val max = v.selection.max.coerceIn(0, v.text.length)
        if (max > min) {
            val newText = v.text.substring(0, min) + v.text.substring(max)
            setValue(TextFieldValue(text = newText, selection = TextRange(min)))
        } else if (min > 0) {
            val delStart = shiftIndexByCodePoints(v.text, min, -1)
            val newText = v.text.substring(0, delStart) + v.text.substring(min)
            setValue(TextFieldValue(text = newText, selection = TextRange(delStart)))
        }
    }

    override fun replaceWordBeforeCursor(oldWordLength: Int, newText: String) {
        val v = getValue()
        val min = v.selection.min.coerceIn(0, v.text.length)
        val max = v.selection.max.coerceIn(0, v.text.length)
        val start = (min - oldWordLength).coerceAtLeast(0)
        val updated = v.text.substring(0, start) + newText + v.text.substring(max)
        val cursor = start + newText.length
        setValue(TextFieldValue(text = updated, selection = TextRange(cursor)))
    }

    override fun deleteAfterCursor(count: Int) {
        if (count <= 0) return
        val v = getValue()
        val min = v.selection.min.coerceIn(0, v.text.length)
        val max = v.selection.max.coerceIn(0, v.text.length)
        if (max > min) {
            val newText = v.text.substring(0, min) + v.text.substring(max)
            setValue(TextFieldValue(text = newText, selection = TextRange(min)))
        } else if (min < v.text.length) {
            val delEnd = (min + count).coerceAtMost(v.text.length)
            val newText = v.text.substring(0, min) + v.text.substring(delEnd)
            setValue(TextFieldValue(text = newText, selection = TextRange(min)))
        }
    }

    override fun moveCursor(delta: Int, extendSelection: Boolean) {
        val v = getValue()
        val next = shiftIndexByCodePoints(v.text, v.selection.end, delta)
        val newSel = if (extendSelection) TextRange(v.selection.start, next) else TextRange(next)
        setValue(v.copy(selection = newSel))
    }

    override fun sendSpecialKey(keyCode: Int): Boolean {
        lastSentSpecialKeyCode = keyCode
        return true
    }

    override fun selectAll() {
        val v = getValue()
        setValue(v.copy(selection = TextRange(0, v.text.length)))
    }

    override fun copy(): String = getSelectedText()

    override fun cut(): String {
        val selected = getSelectedText()
        if (selected.isNotEmpty()) {
            deleteSingleCodePointBeforeCursor()
        }
        return selected
    }

    override fun save(): Boolean {
        lastSentCtrlCombo = "Ctrl+S"
        return true
    }

    override fun performEnterAction(actionType: EnterActionType) {
        commitText("\n")
    }
}

@Stable
class KeyboardController(
    private val target: ImeTarget,
    private val decryptSecret: (String) -> String? = SecretVault::decryptOrNull,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val onRecordSuggestionUsage: (key: String, usedAtMillis: Long) -> Unit = { _, _ -> }
) {
    var currentPage by mutableStateOf(KeyboardPage.QWERTY)
        private set
    var utilityPanel by mutableStateOf(UtilityPanel.NONE)
        private set
    var shiftState by mutableStateOf(ShiftState.OFF)
        private set
    var ctrlState by mutableStateOf(CtrlState.OFF)
        private set
    var lastCtrlComboLabel by mutableStateOf<String?>(null)
        private set
    var clipboardStatusMessage by mutableStateOf<String?>(null)
        private set
    var suggestions by mutableStateOf<List<String>>(emptyList())
        private set
    var primaryAutoCorrect by mutableStateOf<String?>(null)
        private set
    /** Sel A2F berurutan per akun: kode, lalu email. Hanya terisi saat [isA2fActive]. */
    var a2fChips by mutableStateOf<List<A2fChip>>(emptyList())
        private set
    /** True saat pintasan A2F cocok; bilah menampilkan kode dan email akun, bukan kata saran. */
    var isA2fActive by mutableStateOf(false)
        private set
    /** Saran lengkap untuk `env`, `phrs`, `em`, dan pintasan `pwd`. */
    var folderSuggestions by mutableStateOf<List<String>>(emptyList())
        private set
    var enterActionType by mutableStateOf(EnterActionType.ENTER)
        private set
    var isPasswordField by mutableStateOf(false)
        private set
    var currentTypedText by mutableStateOf("")
        private set
    var selectedPreviewText by mutableStateOf("")
        private set
    val activePreviewText: String
        get() = selectedPreviewText.ifEmpty { currentTypedText }
    var ctrlActionsRemaining by mutableIntStateOf(0)
        private set
    var aiLoading by mutableStateOf(false)
        private set
    var aiActiveAction by mutableStateOf<AiTextAction?>(null)
        private set
    var aiUndoOriginalText by mutableStateOf<String?>(null)
        private set
    private var aiUndoResultLength: Int = 0
    private var editorGeneration: Long = 0L
    private var activeAiRequestGeneration: Long = -1L

    /** Teks tampil di bilah folder -> teks yang disisipkan (frasa: seluruh frasa). Kosong jika tidak ada folder aktif. */
    private var folderChoiceByWord: Map<String, FolderChoice> = emptyMap()

    /** Label saran -> teks sisipan utuh (entri multi-baris). Kosong jika tidak ada entri seperti itu. */
    private var suggestionInsertByLabel: Map<String, String> = emptyMap()

    /** Label saran kontak (email/website dari totp) yang tidak me-seed ulang kata aktif setelah disisipkan. */
    private var noTrailingSpaceLabels: Set<String> = emptySet()

    /** Label chip saran entri snip -> ID entri, untuk mencatat penggunaan terakhir saat diketuk. */
    private var snipEntryIdByLabel: Map<String, String> = emptyMap()

    /** Waktu pemakaian terakhir (ms) per kunci entri (pwd, snip) atau pelengkapan domain totp. */
    private var usageTimestamps: Map<String, Long> = emptyMap()

    fun updateUsageTimestamps(persisted: Map<String, Long>) {
        if (persisted.isEmpty() && usageTimestamps.isEmpty()) return
        val merged = HashMap(usageTimestamps)
        persisted.forEach { (k, v) ->
            val cur = merged[k] ?: 0L
            if (v > cur) merged[k] = v
        }
        usageTimestamps = merged
    }

    private fun recordUsage(key: String) {
        val clean = key.trim()
        if (clean.isEmpty()) return
        val nextTs = maxOf(nowMillis(), (usageTimestamps.values.maxOrNull() ?: 0L) + 1L)
        usageTimestamps = usageTimestamps + (clean to nextTs)
        onRecordSuggestionUsage(clean, nextTs)
    }

    fun showClipboardStatus(message: String?) {
        clipboardStatusMessage = message
    }

    private var lastShiftTapMillis = 0L

    // Local word buffer avoids synchronous getTextBeforeCursor() Binder IPC on every fast keystroke
    private val localWordPlain = StringBuilder(32)
    private val localWordRawLengths = ArrayList<Int>(32)
    private var localWordRawTotalLen = 0
    private var localContextValid = false
    // Live preview buffer for the 3rd suggestion column (tracks all non-whitespace characters currently being typed)
    private val livePreviewBuffer = StringBuilder(64)

    fun canShowAiActions(settings: KeyboardSettings): Boolean =
        !isPasswordField &&
            utilityPanel == UtilityPanel.NONE &&
            settings.hasGeminiApiKey &&
            selectedPreviewText.isNotEmpty()

    fun beginAiRequest(action: AiTextAction): Long {
        clearAiUndo()
        val reqGen = ++editorGeneration
        activeAiRequestGeneration = reqGen
        aiLoading = true
        aiActiveAction = action
        return reqGen
    }

    fun cancelAiRequest() {
        if (aiLoading) {
            editorGeneration++
            activeAiRequestGeneration = -1L
            aiLoading = false
            aiActiveAction = null
        }
    }

    fun applyAiResult(resultText: String, originalText: String, requestGeneration: Long): Boolean {
        if (isPasswordField || requestGeneration != activeAiRequestGeneration || requestGeneration != editorGeneration) {
            return false
        }
        activeAiRequestGeneration = -1L
        aiLoading = false
        aiActiveAction = null
        target.commitText(resultText)
        clearSelectedPreview()
        aiUndoOriginalText = originalText
        aiUndoResultLength = resultText.length
        return true
    }

    fun failAiRequest(requestGeneration: Long) {
        if (requestGeneration == activeAiRequestGeneration) {
            activeAiRequestGeneration = -1L
            aiLoading = false
            aiActiveAction = null
        }
    }

    fun onAiUndoTap() {
        val original = aiUndoOriginalText ?: return
        val deleteCount = aiUndoResultLength
        clearAiUndo()
        if (isPasswordField) return
        if (deleteCount > 0) {
            target.deleteBeforeCursor(deleteCount)
        }
        target.commitText(original)
        invalidateLocalWordCache()
    }

    private fun clearAiUndo() {
        if (aiUndoOriginalText != null) {
            aiUndoOriginalText = null
            aiUndoResultLength = 0
        }
    }

    fun configureForEditor(
        isPassword: Boolean,
        actionType: EnterActionType,
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>,
        preservePage: Boolean = false
    ) {
        editorGeneration++
        activeAiRequestGeneration = -1L
        aiLoading = false
        aiActiveAction = null
        clearAiUndo()
        isPasswordField = isPassword
        enterActionType = actionType
        if (!preservePage) {
            currentPage = KeyboardPage.QWERTY
            utilityPanel = UtilityPanel.NONE
        }
        resetCtrlMode()
        clipboardStatusMessage = null
        invalidateLocalWordCache()
        refreshState(settings, personalEntries)
    }

    fun invalidateLocalWordCache() {
        clearAiUndo()
        localContextValid = false
        clearLocalWordBuffer()
        clearLivePreviewBuffer()
        clearSuggestionOutputs()
    }

    fun onSelectionUpdatedFromIme(hasSelection: Boolean, externalJump: Boolean) {
        val hadSelection = selectedPreviewText.isNotEmpty()
        if (hasSelection) {
            clearAiUndo()
            localContextValid = false
            clearLocalWordBuffer()
            clearSuggestionOutputs()
            syncSelectedPreviewFromTarget(hasSelectionHint = true)
        } else {
            syncSelectedPreviewFromTarget(hasSelectionHint = false)
            if (externalJump && !hadSelection) {
                invalidateLocalWordCache()
            } else if (externalJump) {
                clearAiUndo()
                localContextValid = false
                clearLocalWordBuffer()
                clearSuggestionOutputs()
            }
        }
    }

    fun syncSelectedPreviewFromTarget(hasSelectionHint: Boolean? = null) {
        if (isPasswordField || hasSelectionHint == false) {
            if (selectedPreviewText.isNotEmpty()) {
                selectedPreviewText = ""
            }
            return
        }
        val raw = runCatching { target.getSelectedText() }.getOrDefault("")
        val normalized = normalizeSelectionForPreview(raw)
        if (selectedPreviewText != normalized) {
            selectedPreviewText = normalized
        }
    }

    private fun clearSelectedPreview() {
        if (selectedPreviewText.isNotEmpty()) {
            selectedPreviewText = ""
        }
    }

    private fun normalizeSelectionForPreview(raw: String): String {
        if (raw.isEmpty()) return ""
        val singleLine = buildString(raw.length.coerceAtMost(MAX_LIVE_PREVIEW_CHARS)) {
            var lastWasSpace = false
            for (ch in raw) {
                val mapped = if (ch == '\n' || ch == '\r' || ch == '\t') ' ' else ch
                if (mapped == ' ') {
                    if (!lastWasSpace && isNotEmpty()) {
                        append(' ')
                        lastWasSpace = true
                    }
                } else {
                    append(mapped)
                    lastWasSpace = false
                }
                if (length >= MAX_LIVE_PREVIEW_CHARS) break
            }
        }.trim()
        return singleLine
    }

    private fun clearLocalWordBuffer() {
        localWordPlain.setLength(0)
        localWordRawLengths.clear()
        localWordRawTotalLen = 0
    }

    private fun clearLivePreviewBuffer() {
        if (livePreviewBuffer.isNotEmpty()) {
            livePreviewBuffer.setLength(0)
        }
        if (currentTypedText.isNotEmpty()) {
            currentTypedText = ""
        }
    }

    private fun appendLivePreview(text: String) {
        if (text.isEmpty()) return
        livePreviewBuffer.append(text)
        while (livePreviewBuffer.length > MAX_LIVE_PREVIEW_CHARS) {
            livePreviewBuffer.deleteCharAt(0)
        }
        currentTypedText = livePreviewBuffer.toString()
    }

    private fun popLivePreviewCodePoint() {
        if (livePreviewBuffer.isEmpty()) return
        val lastCp = Character.codePointBefore(livePreviewBuffer, livePreviewBuffer.length)
        val charCount = Character.charCount(lastCp)
        val newLen = (livePreviewBuffer.length - charCount).coerceAtLeast(0)
        livePreviewBuffer.setLength(newLen)
        currentTypedText = livePreviewBuffer.toString()
    }

    fun setPage(page: KeyboardPage) {
        currentPage = page
        utilityPanel = UtilityPanel.NONE
    }

    /**
     * Toggle 2 klik pada tombol `?123` / `ABC`:
     * - Dari QWERTY -> masuk panel simbol (tetap terbuka setelah memilih simbol atau Spasi).
     * - Dari panel simbol -> kembali ke QWERTY.
     */
    fun onSymbolsButtonTap() {
        setPage(
            if (currentPage == KeyboardPage.SYMBOLS_1) KeyboardPage.QWERTY
            else KeyboardPage.SYMBOLS_1
        )
    }

    fun toggleUtilityPanel(panel: UtilityPanel) {
        utilityPanel = if (utilityPanel == panel) UtilityPanel.NONE else panel
    }

    fun closeUtilityPanel() {
        utilityPanel = UtilityPanel.NONE
    }

    fun onShiftTap() {
        // Saat Ctrl aktif tidak ada pintasan Ctrl+Shift, jadi abaikan sentuhan meleset ke tombol Shift.
        if (ctrlState != CtrlState.OFF) return
        val now = System.currentTimeMillis()
        shiftState = when (shiftState) {
            ShiftState.OFF -> ShiftState.SHIFTED
            ShiftState.SHIFTED -> {
                if (now - lastShiftTapMillis < 350L) ShiftState.CAPS_LOCK else ShiftState.OFF
            }
            ShiftState.CAPS_LOCK -> ShiftState.OFF
        }
        lastShiftTapMillis = now
    }

    private var ctrlActionsCount = 0

    private fun resetCtrlMode() {
        ctrlState = CtrlState.OFF
        ctrlActionsCount = 0
        ctrlActionsRemaining = 0
    }

    fun onCtrlTap() {
        if (ctrlState == CtrlState.OFF) {
            ctrlActionsCount = 0
            ctrlActionsRemaining = CTRL_STICKY_CHAR_LIMIT
            ctrlState = CtrlState.ARMED
        } else {
            resetCtrlMode()
        }
    }

    fun onCharacterTap(
        rawChar: String,
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>,
        onCopyResult: (String) -> Unit = {},
        onPasteRequest: (() -> Unit)? = null
    ) {
        if (ctrlState != CtrlState.OFF && rawChar.length == 1 && rawChar[0].isLetter()) {
            val lower = rawChar[0].lowercaseChar()
            if (lower !in CTRL_ALLOWED_LETTERS) {
                // Ctrl+huruf selain A, C, X, V, S tidak didukung: Ctrl mati, huruf diketik biasa.
                resetCtrlMode()
            } else {
                runCatching {
                    when (lower) {
                        'a' -> onCtrlSelectAll()
                        'c' -> {
                            val copied = onCtrlCopy()
                            if (copied.isNotEmpty()) onCopyResult(copied)
                        }
                        'x' -> {
                            val cut = onCtrlCut(settings, personalEntries)
                            if (cut.isNotEmpty()) onCopyResult(cut)
                        }
                        'v' -> {
                            if (onPasteRequest != null) {
                                onPasteRequest()
                            } else {
                                onCtrlPaste("", settings, personalEntries)
                            }
                        }
                        's' -> {
                            if (!onCtrlSave()) {
                                clipboardStatusMessage = KeyboardApp.getString(R.string.ctrl_combo_failed, "S")
                            }
                        }
                    }
                }.onFailure {
                    clipboardStatusMessage = KeyboardApp.getString(R.string.ctrl_combo_failed, lower.uppercaseChar())
                }
                lastCtrlComboLabel = "Ctrl+${lower.uppercaseChar()}"
                ctrlActionsCount++
                if (ctrlActionsCount >= CTRL_STICKY_CHAR_LIMIT) {
                    resetCtrlMode()
                } else {
                    ctrlActionsRemaining = (CTRL_STICKY_CHAR_LIMIT - ctrlActionsCount).coerceAtLeast(0)
                }
                return
            }
        }

        val letterTransformed = if (shiftState != ShiftState.OFF && rawChar.length == 1 && rawChar[0].isLetter()) {
            rawChar.uppercase()
        } else {
            rawChar
        }

        // Seed konteks kata sebelum commitText ketika kursor baru dipindahkan secara eksternal,
        // agar editor sinkron maupun asinkron (Compose/Chrome/kolom kecil berteks panjang) tidak meleset 1 karakter.
        if (!localContextValid) {
            if (isPasswordField) {
                clearLocalWordBuffer()
                localContextValid = true
            } else {
                seedLocalWordFromTarget(personalEntries)
            }
        }

        // Jika buffer lokal memuat spasi/simbol dari pemicu snip sebelumnya namun ketikan baru keluar dari awalan snip,
        // buang awalan hingga karakter non-kata terakhir agar saran kata biasa sesudahnya tetap bekerja.
        if (localWordPlain.isNotEmpty()) {
            val nonStdIdx = lastNonStandardCharIndex(localWordPlain)
            if (nonStdIdx >= 0) {
                val candidate = localWordPlain.toString() + letterTransformed
                val stillSnipPrefix = DictionaryEngine.hasSnipTriggerPrefix(candidate, personalEntries)
                val stillShortcutPrefix = !stillSnipPrefix && personalEntries.any {
                    !it.deleted && !DictionaryEngine.isTrashEntry(it) &&
                        it.shortcut.isNotBlank() && it.shortcut.startsWith(candidate, ignoreCase = true)
                }
                if (!stillSnipPrefix && !stillShortcutPrefix) {
                    dropLocalWordPrefixChars(nonStdIdx + 1)
                }
            }
        }

        // Huruf dan angka sudah karakter kata; pemindaian pintasan & pemicu entri snip ikut mencakup simbol/tanda baca/emoji.
        val isSingleNonWordCodePoint = rawChar.isNotEmpty() &&
            rawChar.codePointCount(0, rawChar.length) == 1 &&
            rawChar.codePointAt(0).let { cp -> !Character.isWhitespace(cp) && !Character.isLetterOrDigit(cp) }
        val isUsedInPersonalShortcut = isSingleNonWordCodePoint && personalEntries.any {
            !it.deleted && !DictionaryEngine.isTrashEntry(it) &&
                it.shortcut.isNotBlank() && it.shortcut.contains(rawChar, ignoreCase = true)
        } && (rawChar != "." || run {
            // Titik hanya bagian kata jika membentuk awalan pintasan (mis. pintasan yang memuat nama domain).
            val candidate = localWordPlain.toString() + "."
            personalEntries.any {
                !it.deleted && !DictionaryEngine.isTrashEntry(it) &&
                    it.shortcut.isNotBlank() && it.shortcut.startsWith(candidate, ignoreCase = true)
            }
        })
        val hasNonWhitespace = rawChar.isNotEmpty() && rawChar.none { it.isWhitespace() }
        val isUsedInSnipPrefix = hasNonWhitespace &&
            DictionaryEngine.hasSnipTriggerPrefix(localWordPlain.toString() + letterTransformed, personalEntries)
        val isWordChar = (rawChar.length == 1 && isStandardWordChar(rawChar[0])) ||
            isUsedInPersonalShortcut ||
            isUsedInSnipPrefix

        val output = letterTransformed
        // Selalu commit langsung agar editor tidak memberi garis bawah composing pada kata yang sedang diketik.
        target.commitText(output)
        clearSelectedPreview()
        clearAiUndo()

        if (shiftState == ShiftState.SHIFTED) {
            shiftState = ShiftState.OFF
        }

        if (output.all { it.isWhitespace() }) {
            clearLivePreviewBuffer()
        } else {
            appendLivePreview(output)
        }

        val maxWordChars = maxOf(MAX_ACTIVE_WORD_CHARS, DictionaryEngine.maxManualShortcutLength(personalEntries))
        if (isWordChar) {
            appendLocalWordToken(letterTransformed, output, maxWordChars)
            applySuggestionResult(personalEntries)
        } else {
            localContextValid = true
            clearLocalWordBuffer()
            applySuggestionResult(personalEntries)
        }
    }

    fun onSpaceTap(
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        if (ctrlState != CtrlState.OFF) resetCtrlMode()
        target.commitText(" ")
        clearSelectedPreview()
        clearAiUndo()
        localContextValid = true
        // Buffer dipertahankan bila spasi ini bagian dari pemicu snip atau pintasan manual berspasi.
        val spaceCandidate = localWordPlain.toString() + " "
        val keepSpacePrefix = !isPasswordField &&
            localWordPlain.isNotEmpty() &&
            (DictionaryEngine.hasSnipTriggerPrefix(spaceCandidate, personalEntries) ||
                DictionaryEngine.hasManualShortcutPrefix(spaceCandidate, personalEntries))
        if (keepSpacePrefix) {
            val maxWordChars = maxOf(MAX_ACTIVE_WORD_CHARS, DictionaryEngine.maxManualShortcutLength(personalEntries))
            appendLocalWordToken(" ", " ", maxWordChars)
        } else {
            clearLocalWordBuffer()
        }
        clearLivePreviewBuffer()
        applySuggestionResult(personalEntries)
    }

    fun onBackspaceTap(
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        if (ctrlState != CtrlState.OFF) resetCtrlMode()
        val hadSelection = selectedPreviewText.isNotEmpty()
        target.deleteSingleCodePointBeforeCursor()
        clearSelectedPreview()
        clearAiUndo()
        if (hadSelection) {
            clearLivePreviewBuffer()
            if (isPasswordField) {
                localContextValid = false
                clearLocalWordBuffer()
            } else {
                seedLocalWordFromTarget(personalEntries)
            }
            applySuggestionResult(personalEntries)
            return
        }
        if (livePreviewBuffer.isNotEmpty()) {
            popLivePreviewCodePoint()
        }
        if (localContextValid && localWordPlain.isNotEmpty()) {
            val lastCp = Character.codePointBefore(localWordPlain, localWordPlain.length)
            val cpChars = Character.charCount(lastCp)
            localWordPlain.setLength((localWordPlain.length - cpChars).coerceAtLeast(0))
            if (localWordRawLengths.isNotEmpty()) {
                val poppedRaw = localWordRawLengths.removeAt(localWordRawLengths.lastIndex)
                localWordRawTotalLen = (localWordRawTotalLen - poppedRaw).coerceAtLeast(0)
            }
            applySuggestionResult(personalEntries)
        } else if (isPasswordField) {
            // Crossed into previous word or whitespace: avoid blocking IPC during rapid backspacing
            localContextValid = false
            clearLocalWordBuffer()
            applySuggestionResult(personalEntries)
        } else {
            // Kata sebelumnya kembali menjadi kata aktif (mis. spasi dihapus), jadi baca ulang dari editor.
            seedLocalWordFromTarget(personalEntries)
            applySuggestionResult(personalEntries)
        }
    }

    fun onNewlineTap(
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        if (ctrlState != CtrlState.OFF) resetCtrlMode()
        target.insertNewline()
        clearSelectedPreview()
        clearAiUndo()
        localContextValid = true
        clearLocalWordBuffer()
        clearLivePreviewBuffer()
        applySuggestionResult(personalEntries)
    }

    fun onEnterTap(
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        if (ctrlState != CtrlState.OFF) resetCtrlMode()
        target.performEnterAction(enterActionType)
        clearSelectedPreview()
        clearAiUndo()
        localContextValid = true
        clearLocalWordBuffer()
        clearLivePreviewBuffer()
        applySuggestionResult(personalEntries)
    }

    /** Tap kata folder (pwd, phrs). Pemakaian dicatat per entri, bukan per kata, agar isi rahasia tidak masuk statistik. */
    fun onFolderWordTap(
        word: String,
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        // Isi kata folder (kata sandi, frasa) tidak dimasukkan ke buffer kata aktif.
        val choice = folderChoiceByWord[word]
        if (choice != null) {
            val tappedEntry = personalEntries.firstOrNull { it.id == choice.entryId }
            if (tappedEntry != null &&
                SettingsRepository.normalizeFolderPath(tappedEntry.folder) == SettingsRepository.FOLDER_KATA_SANDI
            ) {
                recordUsage(DictionaryEngine.usageEntryKey(tappedEntry.id))
            }
        }
        insertTappedText(
            choice?.insertText ?: word,
            settings,
            personalEntries,
            seedActiveWord = false
        )
    }

    fun onSuggestionTap(
        word: String,
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        val text = suggestionInsertByLabel[word] ?: word
        val isContactNoSpace = noTrailingSpaceLabels.contains(word)
        if (DictionaryEngine.isTotpDomainShortcut(text, personalEntries)) {
            recordUsage(DictionaryEngine.usageDomainKey(text))
        }
        // Entri snip yang benar-benar disisipkan dari kolom saran dicatat
        // penggunaan terakhirnya; sekadar tampil atau dicari tidak dicatat.
        val snipEntryId = snipEntryIdByLabel[word]
        if (snipEntryId != null && personalEntries.any {
                it.id == snipEntryId && SettingsRepository.isSnipEntry(it)
            }
        ) {
            recordUsage(DictionaryEngine.usageEntryKey(snipEntryId))
        }
        // Isi multi-baris dan kontak totp tidak dijadikan kata aktif setelah disisipkan.
        // Tanpa spasi di belakang, pintasan seperti "mfagoogle" langsung memicu saran A2F.
        insertTappedText(
            text,
            settings,
            personalEntries,
            seedActiveWord = !text.contains('\n') && !isContactNoSpace
        )
    }

    private fun insertTappedText(
        word: String,
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>,
        seedActiveWord: Boolean
    ) {
        replaceCurrentWordForSuggestion(word)
        clearSelectedPreview()
        clearLivePreviewBuffer()
        if (isPasswordField || !seedActiveWord) {
            localContextValid = true
            clearLocalWordBuffer()
        } else {
            // Tanpa spasi, kata hasil tap tetap menjadi kata aktif: saran pintasan dan A2F ikut muncul.
            seedLocalWordFromTarget(personalEntries)
        }
        applySuggestionResult(personalEntries)
    }

    /**
     * Tap kolom A2F. Hanya kode 6 digit yang ditempel (tanpa email). Kode dihitung ulang dari seed saat ini.
     * Kode tidak dicatat dan tidak ada penghitung tap.
     */
    fun onA2fChipTap(
        chip: A2fChip,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        val entry = personalEntries.firstOrNull {
            it.id == chip.entryId && !it.deleted && !DictionaryEngine.isTrashEntry(it) && DictionaryEngine.isA2fEntry(it)
        } ?: return
        val seed = decryptSecret(entry.secretCipher) ?: return
        val code = TotpGenerator.currentCodeFromBase32(seed, nowMillis()) ?: return
        val domainLabel = SettingsRepository.accountDomainLabelOf(entry.word)
        if (domainLabel.isNotEmpty()) {
            recordUsage(DictionaryEngine.usageDomainKey("${SettingsRepository.FOLDER_A2F}$domainLabel"))
        }
        replaceCurrentWordForSuggestion(code)
        clearSelectedPreview()
        localContextValid = true
        clearLocalWordBuffer()
        clearLivePreviewBuffer()
        applySuggestionResult(personalEntries)
    }

    private fun replaceCurrentWordForSuggestion(commitValue: String) {
        val rawLen: Int
        val plainWord: String
        if (localContextValid) {
            rawLen = localWordRawTotalLen
            plainWord = localWordPlain.toString()
        } else {
            val before = target.getTextBeforeCursor(64)
            val pair = extractActiveTokenRawAndPlain(before, lastPersonalEntries)
            rawLen = pair.first
            plainWord = pair.second
        }
        if (plainWord.isNotEmpty() && rawLen > 0) {
            target.replaceWordBeforeCursor(rawLen, commitValue)
        } else {
            target.commitText(commitValue)
        }
    }

    fun onSpacebarTrackpadStep(steps: Int) {
        if (steps != 0) {
            invalidateLocalWordCache()
            clearSelectedPreview()
            target.moveCursor(steps, extendSelection = false)
        }
    }

    fun onCursorStep(delta: Int) {
        if (delta != 0) {
            invalidateLocalWordCache()
            clearSelectedPreview()
            target.moveCursor(delta, extendSelection = false)
        }
    }

    fun onForwardDeleteTap() {
        invalidateLocalWordCache()
        clearSelectedPreview()
        target.deleteAfterCursor(1)
    }

    fun onSpecialKeyTap(keyCode: Int) {
        invalidateLocalWordCache()
        clearSelectedPreview()
        target.sendSpecialKey(keyCode)
    }

    fun onSymbolAutoInsert(text: String, cursorBack: Int) {
        invalidateLocalWordCache()
        clearSelectedPreview()
        target.commitText(text)
        if (cursorBack > 0) {
            target.moveCursor(-cursorBack, extendSelection = false)
        }
    }

    fun onSelectAll() {
        localContextValid = false
        clearLocalWordBuffer()
        target.selectAll()
        syncSelectedPreviewFromTarget(hasSelectionHint = null)
    }

    fun onCtrlSelectAll() {
        onSelectAll()
    }

    fun onCtrlSave(): Boolean = target.save()

    fun onCtrlCopy(): String = target.copy()

    fun onCtrlCut(
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ): String {
        val cutText = target.cut()
        invalidateLocalWordCache()
        refreshState(settings, personalEntries)
        return cutText
    }

    fun onCtrlPaste(
        fallbackText: String,
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        try {
            if (fallbackText.length >= TextChunker.DIRECT_PASTE_MAX_CHARS) {
                for (chunk in TextChunker.splitForChunkedPaste(fallbackText)) {
                    target.commitText(chunk)
                }
            } else {
                target.paste(fallbackText)
            }
            clearPostPasteSuggestionContext()
        } catch (_: Throwable) {
            clipboardStatusMessage = KeyboardApp.getString(R.string.paste_text_failed)
        }
    }

    fun getSelectedText(): String = runCatching { target.getSelectedText() }.getOrDefault("")

    fun pasteText(
        text: String,
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        if (text.isEmpty()) return
        try {
            if (text.length < TextChunker.DIRECT_PASTE_MAX_CHARS) {
                target.commitText(text)
            } else {
                for (chunk in TextChunker.splitForChunkedPaste(text)) {
                    target.commitText(chunk)
                }
            }
            clearPostPasteSuggestionContext()
        } catch (_: Throwable) {
            clipboardStatusMessage = KeyboardApp.getString(R.string.paste_text_failed)
        }
    }

    suspend fun pasteTextChunked(
        text: String,
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        if (text.isEmpty()) return
        try {
            if (text.length < TextChunker.DIRECT_PASTE_MAX_CHARS) {
                target.commitText(text)
            } else {
                val chunks = TextChunker.splitForChunkedPaste(text)
                for ((idx, chunk) in chunks.withIndex()) {
                    target.commitText(chunk)
                    if (idx < chunks.lastIndex) {
                        delay(8L)
                    }
                }
            }
            clearPostPasteSuggestionContext()
        } catch (_: Throwable) {
            clipboardStatusMessage = KeyboardApp.getString(R.string.paste_text_failed)
        }
    }

    private fun clearPostPasteSuggestionContext() {
        // Paste path strictly separated from typing suggestion path
        clearLocalWordBuffer()
        clearLivePreviewBuffer()
        clearSelectedPreview()
        localContextValid = true
        clearSuggestionOutputs()
    }

    private fun clearSuggestionOutputs() {
        if (suggestions.isNotEmpty()) suggestions = emptyList()
        if (primaryAutoCorrect != null) primaryAutoCorrect = null
        if (folderSuggestions.isNotEmpty()) folderSuggestions = emptyList()
        if (folderChoiceByWord.isNotEmpty()) folderChoiceByWord = emptyMap()
        if (suggestionInsertByLabel.isNotEmpty()) suggestionInsertByLabel = emptyMap()
        if (noTrailingSpaceLabels.isNotEmpty()) noTrailingSpaceLabels = emptySet()
        clearA2f()
    }

    fun onOpenSettings() {
        target.openAppSettings()
    }

    fun refreshState(
        settings: KeyboardSettings,
        personalEntries: List<PersonalDictionaryEntry>
    ) {
        if (!isPasswordField && !localContextValid) {
            seedLocalWordFromTarget(personalEntries)
        }
        syncSelectedPreviewFromTarget()
        applySuggestionResult(personalEntries)
    }

    private fun isStandardWordChar(ch: Char): Boolean =
        ch.isLetterOrDigit() ||
            ch == '\'' ||
            ch == '@' ||
            ch == '_' ||
            ch == '+' ||
            ch == '-' ||
            ch == '#'

    private fun lastNonStandardCharIndex(text: CharSequence): Int {
        for (i in text.length - 1 downTo 0) {
            if (!isStandardWordChar(text[i])) return i
        }
        return -1
    }

    private fun appendLocalWordToken(plain: String, raw: String, maxChars: Int = MAX_ACTIVE_WORD_CHARS) {
        localWordPlain.append(plain)
        var idx = 0
        while (idx < raw.length) {
            val cp = raw.codePointAt(idx)
            val count = Character.charCount(cp)
            localWordRawLengths.add(count)
            idx += count
        }
        localWordRawTotalLen += raw.length
        trimLocalWordBufferToLimit(maxChars)
    }

    private fun dropLocalWordPrefixChars(charCount: Int) {
        if (charCount <= 0) return
        val clamped = charCount.coerceAtMost(localWordPlain.length)
        val codePointsToDrop = localWordPlain.codePointCount(0, clamped)
        localWordPlain.delete(0, clamped)
        repeat(codePointsToDrop) {
            if (localWordRawLengths.isNotEmpty()) {
                val removed = localWordRawLengths.removeAt(0)
                localWordRawTotalLen = (localWordRawTotalLen - removed).coerceAtLeast(0)
            }
        }
    }

    private fun trimLocalWordBufferToLimit(maxChars: Int = MAX_ACTIVE_WORD_CHARS) {
        while (localWordPlain.length > maxChars && localWordRawLengths.isNotEmpty()) {
            val firstCpLen = Character.charCount(localWordPlain.codePointAt(0))
            localWordPlain.delete(0, firstCpLen)
            val removedRaw = localWordRawLengths.removeAt(0)
            localWordRawTotalLen = (localWordRawTotalLen - removedRaw).coerceAtLeast(0)
        }
    }

    private fun extractActiveTokenRawAndPlain(
        before: String,
        personalEntries: List<PersonalDictionaryEntry>
    ): Pair<Int, String> {
        val maxManualLen = DictionaryEngine.maxManualShortcutLength(personalEntries)
        val maxWordChars = maxOf(MAX_ACTIVE_WORD_CHARS, maxManualLen)
        if (maxManualLen > 0 && before.isNotEmpty()) {
            val minStart = (before.length - maxManualLen).coerceAtLeast(0)
            var idx = minStart
            while (idx < before.length) {
                if (idx == 0 || before[idx - 1].isWhitespace()) {
                    val candidate = before.substring(idx)
                    if (candidate.isNotEmpty() && !candidate[0].isWhitespace() &&
                        DictionaryEngine.hasManualShortcutPrefix(candidate, personalEntries)
                    ) {
                        return candidate.length to candidate
                    }
                }
                idx++
            }
        }
        if (before.endsWith(' ')) {
            val prevToken = before.dropLast(1).takeLastWhile { !it.isWhitespace() }
            if (prevToken.isNotEmpty() &&
                prevToken.codePointCount(0, prevToken.length) < DictionaryEngine.MIN_PREFIX_SUGGEST_LEN
            ) {
                val candidate = "$prevToken "
                if (DictionaryEngine.hasSnipTriggerPrefix(candidate, personalEntries)) {
                    return candidate.length to candidate
                }
            }
        }
        val trailing = before.takeLastWhile { !it.isWhitespace() }
        if (trailing.isNotEmpty() && trailing.length < before.length && before[before.length - trailing.length - 1] == ' ') {
            val prevToken = before.substring(0, before.length - trailing.length - 1).takeLastWhile { !it.isWhitespace() }
            if (prevToken.isNotEmpty() &&
                prevToken.codePointCount(0, prevToken.length) < DictionaryEngine.MIN_PREFIX_SUGGEST_LEN
            ) {
                val candidate = "$prevToken $trailing"
                if (candidate.length <= maxWordChars &&
                    DictionaryEngine.hasSnipTriggerPrefix(candidate, personalEntries)
                ) {
                    return candidate.length to candidate
                }
            }
        }
        if (trailing.isNotEmpty() && trailing.length <= maxWordChars &&
            DictionaryEngine.hasSnipTriggerPrefix(trailing, personalEntries)
        ) {
            return trailing.length to trailing
        }
        return FontStyleConverter.extractCurrentWordRawAndPlain(
            before = before,
            maxCodePoints = MAX_ACTIVE_WORD_CHARS
        )
    }

    private fun seedLocalWordFromTarget(
        personalEntries: List<PersonalDictionaryEntry> = lastPersonalEntries
    ) {
        val readLen = maxOf(
            MAX_ACTIVE_WORD_READ_UTF16,
            DictionaryEngine.maxManualShortcutLength(personalEntries) * 2
        )
        val before = target.getTextBeforeCursor(readLen)
        clearLocalWordBuffer()
        val (rawLen, currentWord) = extractActiveTokenRawAndPlain(before, personalEntries)
        if (currentWord.isNotEmpty() && rawLen > 0) {
            localWordPlain.append(currentWord)
            localWordRawTotalLen = rawLen
            // Approximate per-codepoint raw lengths for accurate backspacing
            val rawStart = (before.length - rawLen).coerceAtLeast(0)
            var idx = rawStart
            while (idx < before.length) {
                val cp = before.codePointAt(idx)
                val count = Character.charCount(cp)
                localWordRawLengths.add(count)
                idx += count
            }
        }
        localContextValid = true
    }

    private var lastPersonalEntries: List<PersonalDictionaryEntry> = emptyList()

    /** Kode TOTP per entri untuk periode [a2fCodeWindow]. Hanya kode, tanpa seed. */
    private class A2fCodeCacheEntry(val cipher: String, val code: String?)
    private val a2fCodeCache = HashMap<String, A2fCodeCacheEntry>()
    private var a2fCodeWindow = -1L
    private var activeA2fPage = 0
    private var preloadA2fPage: Int? = null
    private var lastA2fEntryIds: List<String> = emptyList()
    private var lastA2fEntries: List<PersonalDictionaryEntry> = emptyList()
    private fun applySuggestionResult(personalEntries: List<PersonalDictionaryEntry>) {
        lastPersonalEntries = personalEntries
        val currentWord = localWordPlain.toString()
        if (isPasswordField && currentWord.isEmpty()) {
            if (suggestions.isNotEmpty()) suggestions = emptyList()
            if (primaryAutoCorrect != null) primaryAutoCorrect = null
            if (folderSuggestions.isNotEmpty()) folderSuggestions = emptyList()
            clearA2f()
            return
        }
        val a2f = buildA2fChips(currentWord, personalEntries)
        if (a2f.isNotEmpty()) {
            if (snipEntryIdByLabel.isNotEmpty()) snipEntryIdByLabel = emptyMap()
            if (suggestions.isNotEmpty()) suggestions = emptyList()
            if (primaryAutoCorrect != null) primaryAutoCorrect = null
            if (folderSuggestions.isNotEmpty()) folderSuggestions = emptyList()
            if (a2fChips != a2f) a2fChips = a2f
            if (!isA2fActive) isA2fActive = true
            return
        }
        clearA2f()
        val shortcutChoices = DictionaryEngine.findPagedShortcutChoices(
            currentWord = currentWord,
            personalEntries = personalEntries,
            usageTimestamps = usageTimestamps
        )
        val folderChoices = shortcutChoices
        if (folderChoices.isNotEmpty()) {
            // Salinan sama (pwd) digabung; frasa dengan kata pertama sama tetap tampil, labelnya diberi (n).
            val unique = folderChoices.distinctBy { it.insertText }
            val labels = uniqueFolderLabels(unique.map { it.word })
            val folderWords = labels.distinct()
            if (suggestions.isNotEmpty()) suggestions = emptyList()
            if (primaryAutoCorrect != null) primaryAutoCorrect = null
            if (folderSuggestions != folderWords) folderSuggestions = folderWords
            folderChoiceByWord = unique.indices.associate { labels[it] to unique[it] }
            if (snipEntryIdByLabel.isNotEmpty()) snipEntryIdByLabel = emptyMap()
            return
        }
        if (folderSuggestions.isNotEmpty()) folderSuggestions = emptyList()
        if (folderChoiceByWord.isNotEmpty()) folderChoiceByWord = emptyMap()
        val result = DictionaryEngine.getSuggestions(
            currentWord = currentWord,
            previousWord = "",
            personalEntries = personalEntries,
            usageTimestamps = usageTimestamps
        )
        suggestionInsertByLabel = result.insertTexts
        noTrailingSpaceLabels = result.noTrailingSpaceLabels
        snipEntryIdByLabel = result.snipEntryIdsByLabel
        if (suggestions != result.suggestions) {
            suggestions = result.suggestions
        }
        if (primaryAutoCorrect != result.primaryAutoCorrect) {
            primaryAutoCorrect = result.primaryAutoCorrect
        }
    }

    /** Label unik untuk bilah folder: judul yang sama mendapat akhiran " (2)", " (3)", dst. */
    private fun uniqueFolderLabels(titles: List<String>): List<String> {
        val used = HashSet<String>(titles.size)
        return titles.map { title ->
            var label = title
            var n = 2
            while (!used.add(label)) {
                label = "$title ($n)"
                n++
            }
            label
        }
    }

    private fun currentTotpWindow(now: Long): Long =
        now / 1000L / TotpGenerator.PERIOD_SECONDS

    private fun resolveCodeForEntry(entry: PersonalDictionaryEntry, now: Long): String {
        val cached = a2fCodeCache[entry.id]
        if (cached != null && cached.cipher == entry.secretCipher) {
            return cached.code ?: A2F_UNAVAILABLE_CODE
        }
        val seed = decryptSecret(entry.secretCipher)
        val fresh = seed?.let { TotpGenerator.currentCodeFromBase32(it, now) }
        a2fCodeCache[entry.id] = A2fCodeCacheEntry(entry.secretCipher, fresh)
        return fresh ?: A2F_UNAVAILABLE_CODE
    }

    private fun cachedCodeOnly(entry: PersonalDictionaryEntry): String {
        val cached = a2fCodeCache[entry.id]
        return if (cached != null && cached.cipher == entry.secretCipher) {
            cached.code ?: A2F_UNAVAILABLE_CODE
        } else {
            ""
        }
    }

    /**
     * Satu kolom per akun yang berbagi pintasan: kode 6 digit dan email (dipotong di bilah).
     * Hanya halaman aktif dan halaman sebelah saat digeser yang didekripsi; halaman lain
     * didekripsi lazy lewat [onA2fPagesVisible] ketika pengguna menggeser bilah.
     */
    private fun buildA2fChips(
        currentWord: String,
        personalEntries: List<PersonalDictionaryEntry>
    ): List<A2fChip> {
        // Diurutkan sesuai abjad oleh DictionaryEngine.findA2fEntries.
        val ordered = DictionaryEngine.findA2fEntries(currentWord, personalEntries)
        if (ordered.isEmpty()) return emptyList()

        val orderedIds = ordered.map { it.id }
        if (orderedIds != lastA2fEntryIds) {
            activeA2fPage = 0
            preloadA2fPage = null
            lastA2fEntryIds = orderedIds
        }
        lastA2fEntries = ordered

        val now = nowMillis()
        val window = currentTotpWindow(now)
        if (window != a2fCodeWindow) {
            // Periode baru: kode lama tidak berlaku lagi. Buang semua, termasuk entri yang sudah dihapus.
            a2fCodeCache.clear()
            a2fCodeWindow = window
        }

        val maxPage = ((ordered.size - 1) / A2F_PAGE_SIZE).coerceAtLeast(0)
        val safeActive = activeA2fPage.coerceIn(0, maxPage)
        activeA2fPage = safeActive
        val safePreload = preloadA2fPage?.coerceIn(0, maxPage)?.takeIf { kotlin.math.abs(it - safeActive) == 1 }
        preloadA2fPage = safePreload

        val chips = ArrayList<A2fChip>(ordered.size)
        ordered.forEachIndexed { index, entry ->
            // Kode dihitung ulang hanya sekali per entri per periode 30 detik pada halaman yang terlihat.
            // Seed tidak disimpan, yang disimpan hanya kode 6 digit. Ciphertext ikut dibandingkan.
            val pageIndex = index / A2F_PAGE_SIZE
            val shouldDecrypt = pageIndex == safeActive || pageIndex == safePreload
            val code = if (shouldDecrypt) {
                resolveCodeForEntry(entry, now)
            } else {
                cachedCodeOnly(entry)
            }
            val email = entry.word.substringBefore('\n').trim()
            chips += A2fChip(
                entryId = entry.id,
                code = code,
                email = email,
                shortEmail = if (email.isEmpty()) "" else SettingsRepository.shortA2fEmail(email)
            )
        }
        return chips
    }

    /**
     * Memuat kode A2F secara lazy untuk halaman [activePage] (serta [preloadPage] saat menggeser).
     * Halaman lain di luar jangkauan tidak didekripsi sampai digeser ke sana.
     */
    fun onA2fPagesVisible(activePage: Int, preloadPage: Int? = null) {
        if (!isA2fActive || a2fChips.isEmpty()) return
        val entries = lastA2fEntries
        if (entries.size != a2fChips.size) return
        val maxPage = ((entries.size - 1) / A2F_PAGE_SIZE).coerceAtLeast(0)
        val safeActive = activePage.coerceIn(0, maxPage)
        val safePreload = preloadPage?.coerceIn(0, maxPage)?.takeIf { kotlin.math.abs(it - safeActive) == 1 }
        activeA2fPage = safeActive
        preloadA2fPage = safePreload

        val now = nowMillis()
        val window = currentTotpWindow(now)
        val windowChanged = window != a2fCodeWindow
        if (windowChanged) {
            a2fCodeCache.clear()
            a2fCodeWindow = window
        }

        var updated: ArrayList<A2fChip>? = null
        for (i in entries.indices) {
            val pageIndex = i / A2F_PAGE_SIZE
            val shouldDecrypt = pageIndex == safeActive || pageIndex == safePreload
            if (!shouldDecrypt && !windowChanged) continue
            val entry = entries[i]
            val currentChip = a2fChips[i]
            if (currentChip.entryId != entry.id) continue
            val nextCode = if (shouldDecrypt) resolveCodeForEntry(entry, now) else cachedCodeOnly(entry)
            if (currentChip.code != nextCode) {
                val list = updated ?: ArrayList(a2fChips).also { updated = it }
                list[i] = currentChip.copy(code = nextCode)
            }
        }
        if (updated != null) {
            a2fChips = updated!!
        }
    }

    private fun clearA2f() {
        if (a2fChips.isNotEmpty()) a2fChips = emptyList()
        if (isA2fActive) isA2fActive = false
        activeA2fPage = 0
        preloadA2fPage = null
        lastA2fEntryIds = emptyList()
        lastA2fEntries = emptyList()
    }

    /** Dipanggil ticker tiap 30 detik saat [isA2fActive]. Hitung ulang kode dari waktu sekarang. */
    fun refreshA2fCode() {
        if (!isA2fActive) return
        applySuggestionResult(lastPersonalEntries)
    }

    companion object {
        const val MAX_ACTIVE_WORD_CHARS = 30
        const val MAX_LIVE_PREVIEW_CHARS = 120
        const val CTRL_STICKY_CHAR_LIMIT = 1
        const val A2F_PAGE_SIZE = 3
        const val A2F_UNAVAILABLE_CODE = "------"
        /** Satu-satunya kombinasi Ctrl+huruf yang didukung. */
        val CTRL_ALLOWED_LETTERS = setOf('a', 'c', 'x', 'v', 's')
        private const val MAX_ACTIVE_WORD_READ_UTF16 = 60
    }
}
