package runee.`fun`.keyboard

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.FontStyleConverter
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.ime.CtrlState
import runee.`fun`.keyboard.ime.EnterActionType
import runee.`fun`.keyboard.ime.ImeTarget
import runee.`fun`.keyboard.ime.KeyboardController
import runee.`fun`.keyboard.ime.KeyboardImeService
import runee.`fun`.keyboard.ime.ShiftState
import runee.`fun`.keyboard.ime.suggestionChipBaseFontSp
import runee.`fun`.keyboard.ime.suggestionChipLines
import runee.`fun`.keyboard.ime.suggestionMaxCharsPerLine
import runee.`fun`.keyboard.ime.suggestionSingleLineMaxChars
import runee.`fun`.keyboard.ime.trimLeftPreservingTail
import runee.`fun`.keyboard.ime.TextFieldImeTarget
import runee.`fun`.keyboard.model.KeyboardSettings
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeyboardEngineUnitTest {

    @After
    fun drainMainLooper() {
        // Kuras notifikasi GlobalSnapshotManager pada AndroidUiDispatcher.Main sebelum looper direset (robolectric#7055).
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun dictionaryEngine_suggestsPersonalShortcut() {
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "1",
                word = "Hormat kami, Budi",
                shortcut = "ttd",
                updatedAtMillis = 100L
            )
        )
        val shortcutResult = DictionaryEngine.getSuggestions(
            currentWord = "ttd",
            previousWord = "",
            personalEntries = entries
        )
        assertEquals("Hormat kami, Budi", shortcutResult.primaryAutoCorrect)

        // Built-in suggestion dictionary is removed: unknown words return empty suggestions
        val unknownResult = DictionaryEngine.getSuggestions(
            currentWord = "tidk",
            previousWord = "saya",
            personalEntries = entries
        )
        assertNull(unknownResult.primaryAutoCorrect)
        assertTrue(unknownResult.suggestions.isEmpty())

        val multiEntries = entries + listOf(
            PersonalDictionaryEntry(id = "2", word = "Halo semuanya", shortcut = "hs", updatedAtMillis = 101L),
            PersonalDictionaryEntry(id = "3", word = "Hari ini cerah", shortcut = "hc", updatedAtMillis = 102L)
        )
        val defaultEmptyResult = DictionaryEngine.getSuggestions(
            currentWord = "",
            previousWord = "",
            personalEntries = multiEntries
        )
        assertTrue(defaultEmptyResult.suggestions.isEmpty())

        // Saran kata dari kamus pribadi baru muncul dari 3 huruf.
        val twoLetterResult = DictionaryEngine.getSuggestions(
            currentWord = "Ha",
            previousWord = "",
            personalEntries = multiEntries
        )
        assertFalse(twoLetterResult.suggestions.contains("Halo semuanya"))
        assertFalse(twoLetterResult.suggestions.contains("Hari ini cerah"))

        val prefixResult = DictionaryEngine.getSuggestions(
            currentWord = "Halo s",
            previousWord = "",
            personalEntries = multiEntries
        )
        assertTrue(prefixResult.suggestions.contains("Halo semuanya"))
        assertFalse(prefixResult.suggestions.contains("Hari ini cerah"))
    }

    @Test
    fun keyboardController_startsLowercaseWithoutAutoCapOrAutoCorrect() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        assertEquals(ShiftState.OFF, controller.shiftState)
        controller.onCharacterTap("t", settings, emptyList())
        controller.onCharacterTap("i", settings, emptyList())
        controller.onCharacterTap("d", settings, emptyList())
        controller.onCharacterTap("k", settings, emptyList())
        assertEquals("tidk", tf.text)
        assertEquals(ShiftState.OFF, controller.shiftState)

        // Spasi tidak auto-correct typo; spasi kedua tetap menjadi spasi biasa
        controller.onSpaceTap(settings, emptyList())
        controller.onSpaceTap(settings, emptyList())
        assertEquals("tidk  ", tf.text)

        // Huruf setelah spasi ganda tidak di-kapitalisasi otomatis
        assertEquals(ShiftState.OFF, controller.shiftState)
        controller.onCharacterTap("a", settings, emptyList())
        assertEquals("tidk  a", tf.text)

        controller.onSpacebarTrackpadStep(-2)
        assertEquals(TextRange(tf.text.length - 2), tf.selection)
    }

    @Test
    fun twoWayDictionaryMerge_prefersNewerTimestamp() {
        val local = listOf(
            PersonalDictionaryEntry(id = "a", word = "lama", shortcut = "lm", updatedAtMillis = 100L),
            PersonalDictionaryEntry(id = "b", word = "lokal", shortcut = "lk", updatedAtMillis = 300L)
        )
        val remote = listOf(
            PersonalDictionaryEntry(id = "a", word = "baru", shortcut = "lm", updatedAtMillis = 200L),
            PersonalDictionaryEntry(id = "b", word = "kalah", shortcut = "lk", updatedAtMillis = 150L),
            PersonalDictionaryEntry(id = "c", word = "cloud", shortcut = "cl", updatedAtMillis = 250L)
        )
        val merged = SettingsRepository.mergeDictionaryLists(local, remote).associateBy { it.id }
        assertEquals("baru", merged["a"]?.word)
        assertEquals("lokal", merged["b"]?.word)
        assertEquals("cloud", merged["c"]?.word)
        assertFalse(merged["c"]?.deleted ?: true)
    }

    @Test
    fun keyboardController_commitsPlainTextEvenWithLegacyFlagAndPersonalShortcutsRequireTap() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val entries = listOf(
            PersonalDictionaryEntry(
                id = "1",
                word = "Hormat kami",
                shortcut = "ttd",
                updatedAtMillis = 100L
            )
        )
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        controller.onCharacterTap("t", settings, entries)
        controller.onCharacterTap("t", settings, entries)
        controller.onCharacterTap("d", settings, entries)
        assertEquals("ttd", tf.text)
        assertTrue(controller.suggestions.contains("Hormat kami"))

        // Pressing space must NOT auto-fill personal dictionary shortcut
        controller.onSpaceTap(settings, entries)
        assertEquals("ttd ", tf.text)

        // Tapping the suggestion chip explicitly fills the entry
        controller.onCharacterTap("t", settings, entries)
        controller.onCharacterTap("t", settings, entries)
        controller.onCharacterTap("d", settings, entries)
        assertTrue(controller.suggestions.contains("Hormat kami"))
        controller.onSuggestionTap("Hormat kami", settings, entries)
        assertEquals("ttd Hormat kami", tf.text)

        controller.onBackspaceTap(settings, entries)
        assertEquals("ttd Hormat kam", tf.text)
    }

    @Test
    fun keyboardController_ctrlZDoesNotUndoAndCutCopyPasteSelectAllStillWork() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        "halo".forEach { ch -> controller.onCharacterTap(ch.toString(), settings, emptyList()) }
        controller.onSpaceTap(settings, emptyList())
        "dunia".forEach { ch -> controller.onCharacterTap(ch.toString(), settings, emptyList()) }
        assertEquals("halo dunia", tf.text)

        // Ctrl+Z tidak didukung: Ctrl mati dan huruf z diketik biasa, tanpa undo
        assertFalse('z' in KeyboardController.CTRL_ALLOWED_LETTERS)
        controller.onCtrlTap()
        controller.onCharacterTap("z", settings, emptyList())
        assertEquals("halo duniaz", tf.text)
        assertEquals(CtrlState.OFF, controller.ctrlState)
        controller.onBackspaceTap(settings, emptyList())
        assertEquals("halo dunia", tf.text)

        // Ctrl+A selects all text, Ctrl+C copies without mutating
        controller.onCtrlSelectAll()
        assertEquals(TextRange(0, tf.text.length), tf.selection)
        val copied = controller.onCtrlCopy()
        assertEquals("halo dunia", copied)
        assertEquals("halo dunia", tf.text)

        // Ctrl+X cuts selection, Ctrl+V pastes it back
        val cut = controller.onCtrlCut(settings, emptyList())
        assertEquals("halo dunia", cut)
        assertEquals("", tf.text)

        controller.onCtrlPaste(cut, settings, emptyList())
        assertEquals("halo dunia", tf.text)
    }

    @Test
    fun keyboardController_fastTypingUsesLocalBufferWithoutPerKeystrokeTargetReads() {
        val delegateTf = object {
            var value = TextFieldValue("")
        }
        var getTextBeforeCursorCalls = 0
        var singleCodePointDeletes = 0
        val delegate = TextFieldImeTarget(
            getValue = { delegateTf.value },
            setValue = { delegateTf.value = it }
        )
        val countingTarget = object : runee.`fun`.keyboard.ime.ImeTarget by delegate {
            override fun getTextBeforeCursor(n: Int): String {
                getTextBeforeCursorCalls++
                return delegate.getTextBeforeCursor(n)
            }

            override fun deleteSingleCodePointBeforeCursor() {
                singleCodePointDeletes++
                delegate.deleteSingleCodePointBeforeCursor()
            }
        }

        val entries = listOf(
            PersonalDictionaryEntry(id = "1", word = "Terima kasih", shortcut = "tk", updatedAtMillis = 1L)
        )
        val settings = KeyboardSettings()
        val controller = KeyboardController(countingTarget)
        controller.configureForEditor(
            isPassword = false,
            actionType = runee.`fun`.keyboard.ime.EnterActionType.ENTER,
            settings = settings,
            personalEntries = entries
        )
        // Reset counter after initial configureForEditor sync
        getTextBeforeCursorCalls = 0

        for (ch in "halo semua apa kabar tk") {
            if (ch == ' ') {
                controller.onSpaceTap(settings, entries)
            } else {
                controller.onCharacterTap(ch.toString(), settings, entries)
            }
        }
        controller.onSpaceTap(settings, entries)

        assertEquals("halo semua apa kabar tk ", delegateTf.value.text)
        assertEquals(0, getTextBeforeCursorCalls)

        // Rapid backspaces delete space + word letters using single-codepoint path without extra reads
        repeat(3) {
            controller.onBackspaceTap(settings, entries)
        }
        assertEquals(3, singleCodePointDeletes)
        assertEquals("halo semua apa kabar ", delegateTf.value.text)
    }

    @Test
    fun keyboardController_suggestsSavedNumberAndDictionaryWordOnPrefix() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val entries = listOf(
            PersonalDictionaryEntry(id = "auto_1", word = "081234567890", shortcut = "", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "auto_2", word = "nozailkhan22@gmail.com", shortcut = "", updatedAtMillis = 11L)
        )
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        "08123".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.suggestions.contains("081234567890"))

        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()
        "nozailkhan22@".forEach { controller.onCharacterTap(it.toString(), settings, entries) }
        assertTrue(controller.suggestions.contains("nozailkhan22@gmail.com"))
    }

    @Test
    fun keyboardController_ctrlPersistsForOneLetterAndAutoResetsOnNonLetterOrToggle() {
        var tf = TextFieldValue("abc", TextRange(3))
        var targetRef: TextFieldImeTarget? = null
        targetRef = TextFieldImeTarget(
            getValue = { tf },
            setValue = { tf = it }
        )
        val controller = KeyboardController(targetRef)
        val settings = KeyboardSettings()

        assertEquals(runee.`fun`.keyboard.ime.CtrlState.OFF, controller.ctrlState)
        assertEquals(0, controller.ctrlActionsRemaining)

        // Single tap arms Ctrl for exactly 1 letter combo (e.g. Ctrl+A)
        controller.onCtrlTap()
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.ARMED, controller.ctrlState)
        assertEquals(1, controller.ctrlActionsRemaining)

        // 1st letter: Ctrl+A selects all and automatically turns Ctrl OFF
        controller.onCharacterTap("a", settings, emptyList())
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.OFF, controller.ctrlState)
        assertEquals(0, controller.ctrlActionsRemaining)
        assertEquals(TextRange(0, 3), tf.selection)

        // Tapping Ctrl again arms for 1 more combo: Ctrl+C copies and turns OFF immediately
        var copied = ""
        controller.onCtrlTap()
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.ARMED, controller.ctrlState)
        assertEquals(1, controller.ctrlActionsRemaining)
        controller.onCharacterTap("c", settings, emptyList(), onCopyResult = { copied = it })
        assertEquals("abc", copied)
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.OFF, controller.ctrlState)
        assertEquals(0, controller.ctrlActionsRemaining)

        // Next letter after Ctrl turns OFF types normally instead of triggering another shortcut
        controller.onCharacterTap("x", settings, emptyList())
        assertEquals("x", tf.text)

        // Tapping Ctrl a second time toggles it OFF immediately (no lock mode)
        controller.onCtrlTap()
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.ARMED, controller.ctrlState)
        controller.onCtrlTap()
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.OFF, controller.ctrlState)

        // While armed, tapping Backspace / Space / Enter immediately resets Ctrl to OFF
        controller.onCtrlTap()
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.ARMED, controller.ctrlState)
        controller.onBackspaceTap(settings, emptyList())
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.OFF, controller.ctrlState)
        assertEquals(0, controller.ctrlActionsRemaining)

        controller.onCtrlTap()
        controller.onSpaceTap(settings, emptyList())
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.OFF, controller.ctrlState)

        controller.onCtrlTap()
        controller.onEnterTap(settings, emptyList())
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.OFF, controller.ctrlState)

        // Ctrl+B tidak didukung: Ctrl mati dan huruf diketik biasa; switching editor resets armed Ctrl cleanly
        controller.onCtrlTap()
        controller.onCharacterTap("b", settings, emptyList())
        assertNull(targetRef.lastSentCtrlCombo)
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.OFF, controller.ctrlState)
        assertEquals(0, controller.ctrlActionsRemaining)

        controller.onCtrlTap()
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.ARMED, controller.ctrlState)
        controller.configureForEditor(
            isPassword = false,
            actionType = runee.`fun`.keyboard.ime.EnterActionType.ENTER,
            settings = settings,
            personalEntries = emptyList()
        )
        assertEquals(runee.`fun`.keyboard.ime.CtrlState.OFF, controller.ctrlState)
        assertEquals(0, controller.ctrlActionsRemaining)
    }

    @Test
    fun keyboardController_ctrlSTriggersSaveWithoutInsertingTextAndReportsFailureWhenTargetRejects() {
        assertTrue('s' in KeyboardController.CTRL_ALLOWED_LETTERS)

        var tf = TextFieldValue("APP_ENV=prod", TextRange(12))
        val targetRef = TextFieldImeTarget(
            getValue = { tf },
            setValue = { tf = it }
        )
        val controller = KeyboardController(targetRef)
        val settings = KeyboardSettings()

        // Ctrl+s (dan Ctrl+S saat huruf besar) mengirim simpan tanpa mengetik 's' lalu mereset Ctrl
        controller.onCtrlTap()
        controller.onCharacterTap("s", settings, emptyList())
        assertEquals("APP_ENV=prod", tf.text)
        assertEquals("Ctrl+S", targetRef.lastSentCtrlCombo)
        assertEquals("Ctrl+S", controller.lastCtrlComboLabel)
        assertEquals(CtrlState.OFF, controller.ctrlState)
        assertEquals(0, controller.ctrlActionsRemaining)
        assertNull(controller.clipboardStatusMessage)

        controller.onCtrlTap()
        controller.onCharacterTap("S", settings, emptyList())
        assertEquals("APP_ENV=prod", tf.text)
        assertEquals("Ctrl+S", controller.lastCtrlComboLabel)
        assertEquals(CtrlState.OFF, controller.ctrlState)
        assertNull(controller.clipboardStatusMessage)

        // Jika target menolak simpan (mis. InputConnection belum siap), pesan galat Ctrl+S muncul
        val failingController = KeyboardController(object : ImeTarget {
            override fun getTextBeforeCursor(n: Int): String = ""
            override fun getSelectedText(): String = ""
            override fun commitText(text: String) {}
            override fun deleteBeforeCursor(count: Int) {}
            override fun replaceWordBeforeCursor(oldWordLength: Int, newText: String) {}
            override fun moveCursor(delta: Int, extendSelection: Boolean) {}
            override fun selectAll() {}
            override fun performEnterAction(actionType: EnterActionType) {}
        })
        failingController.onCtrlTap()
        failingController.onCharacterTap("s", settings, emptyList())
        assertEquals(CtrlState.OFF, failingController.ctrlState)
        assertEquals(
            KeyboardApp.getString(R.string.ctrl_combo_failed, "S"),
            failingController.clipboardStatusMessage
        )
    }

    @Test
    fun inputConnectionImeTarget_saveDispatchesCtrlSKeyEventsAndHandlesNullIc() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dispatched = mutableListOf<KeyEvent>()
        val ic = object : BaseInputConnection(View(context), true) {
            override fun sendKeyEvent(event: KeyEvent?): Boolean {
                if (event != null) dispatched += event
                return true
            }
        }
        val target = KeyboardImeService.InputConnectionImeTarget(
            icProvider = { ic },
            onOpenSettings = {}
        )

        assertTrue(target.save())
        assertEquals(2, dispatched.size)
        val expectedMeta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        assertEquals(KeyEvent.ACTION_DOWN, dispatched[0].action)
        assertEquals(KeyEvent.KEYCODE_S, dispatched[0].keyCode)
        assertEquals(expectedMeta, dispatched[0].metaState)
        assertEquals(KeyEvent.ACTION_UP, dispatched[1].action)
        assertEquals(KeyEvent.KEYCODE_S, dispatched[1].keyCode)
        assertEquals(expectedMeta, dispatched[1].metaState)

        val nullTarget = KeyboardImeService.InputConnectionImeTarget(
            icProvider = { null },
            onOpenSettings = {}
        )
        assertFalse(nullTarget.save())
    }

    @Test
    fun textChunker_chunksLargeTextSafelyWithoutBreakingSurrogatesOrCombiningMarks() {
        val shortText = "Teks biasa " + "a".repeat(9_900)
        val shortChunks = runee.`fun`.keyboard.data.TextChunker.splitForChunkedPaste(shortText)
        assertEquals(1, shortChunks.size)
        assertEquals(shortText, shortChunks.first())

        // Build > 10,000 char text containing emojis (surrogate pairs & ZWJ) + combining accents near boundaries
        val unit = "Halo 👨‍👩‍👧‍👦 café e\u0301😀 "
        val sb = StringBuilder(26_000)
        while (sb.length < 24_000) {
            sb.append(unit)
        }
        val longText = sb.toString()
        val chunks = runee.`fun`.keyboard.data.TextChunker.splitForChunkedPaste(longText)
        assertTrue("Expected multiple chunks for ${longText.length} chars", chunks.size >= 6)
        chunks.forEach { chunk ->
            assertTrue("Chunk must remain non-empty", chunk.isNotEmpty())
            assertFalse("Chunk must not start with trailing low surrogate", Character.isLowSurrogate(chunk.first()))
            assertFalse("Chunk must not end with dangling high surrogate", Character.isHighSurrogate(chunk.last()))
            assertTrue("Chunk size reasonable", chunk.length <= runee.`fun`.keyboard.data.TextChunker.CHUNK_PASTE_SIZE + 32)
        }
        assertEquals(longText, chunks.joinToString(""))

        val (preview, totalChars) = runee.`fun`.keyboard.data.TextChunker.buildPreview(longText)
        assertEquals(longText.length, totalChars)
        assertTrue(preview.length <= runee.`fun`.keyboard.data.TextChunker.PREVIEW_MAX_CHARS)
        assertTrue(preview.endsWith("..."))
    }

    @Test
    fun typingVsPasteIsolation_capsActiveWordAt30AndIgnoresPastedText() {
        val longWord = "abcdefghijklmnopqrstuvwxyz1234567890"
        val extracted = FontStyleConverter.extractCurrentWordRawAndPlain(longWord, maxCodePoints = 30)
        assertEquals(30, extracted.second.length)
        assertEquals(longWord.takeLast(30), extracted.second)

        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val entries = listOf(
            PersonalDictionaryEntry(id = "s1", word = "Terima kasih banyak", shortcut = "tk", updatedAtMillis = 10L)
        )
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        // Pasting shortcut text "tk" or a 15,000-char string must NEVER populate suggestions or trigger expansion
        val hugePaste = "tk " + "B".repeat(15_000)
        controller.pasteText(hugePaste, settings, entries)
        assertEquals(hugePaste, tf.text)
        assertTrue(controller.suggestions.isEmpty())
        assertNull(controller.primaryAutoCorrect)
    }

    @Test
    fun pasteCrashProtection_handlesFailingTargetWithoutThrowing() {
        val throwingTarget = object : runee.`fun`.keyboard.ime.ImeTarget {
            override fun getTextBeforeCursor(n: Int) = ""
            override fun getSelectedText() = ""
            override fun commitText(text: String) {
                throw IllegalStateException("Simulated IPC transaction overflow")
            }
            override fun deleteBeforeCursor(count: Int) {}
            override fun replaceWordBeforeCursor(oldWordLength: Int, newText: String) {}
            override fun moveCursor(delta: Int, extendSelection: Boolean) {}
            override fun selectAll() {}
            override fun performEnterAction(actionType: runee.`fun`.keyboard.ime.EnterActionType) {}
        }
        val controller = KeyboardController(throwingTarget)
        controller.pasteText("x".repeat(25_000), KeyboardSettings(), emptyList())
        assertEquals("Could not paste text", controller.clipboardStatusMessage)
    }

    @Test
    fun dictionaryEngine_usesOnlyPersonalDictionaryWithoutBuiltInSuggestions() {
        // When personalEntries is empty, both idle & prefix typing must yield zero suggestions
        val idleEmpty = DictionaryEngine.getSuggestions("", "", emptyList())
        assertTrue(idleEmpty.suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("sek", "", emptyList()).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("tomo", "", emptyList()).suggestions.isEmpty())


        // Personal dictionary entries (short or long) remain suggested by shortcut and prefix
        val personal = mutableListOf<PersonalDictionaryEntry>()
        assertNull(DictionaryEngine.findShortcutMatch("sekarang", personal))
        personal.add(
            PersonalDictionaryEntry(id = "p1", word = "Oke", shortcut = "ok", updatedAtMillis = 10L)
        )
        val prioritized = DictionaryEngine.getSuggestions("ok", "", personal)
        assertEquals("Oke", prioritized.primaryAutoCorrect)
        assertEquals(listOf("Oke"), prioritized.suggestions)
    }

    @Test
    fun dictionaryEngine_bucketLookupHandlesRapidPrefixTypingAcrossPersonalDictionary() {
        val personal = listOf(
            PersonalDictionaryEntry(id = "p1", word = "Keyboard Cepat", shortcut = "kc", updatedAtMillis = 1L),
            PersonalDictionaryEntry(id = "p2", word = "Kantor Pusat", shortcut = "kp", updatedAtMillis = 2L)
        )
        // Mixed-case & rapid progressive prefix lookups hit matching first-char buckets reliably
        assertEquals("Keyboard Cepat", DictionaryEngine.getSuggestions("KC", "", personal).primaryAutoCorrect)
        assertFalse(DictionaryEngine.getSuggestions("Ka", "", personal).suggestions.contains("Kantor Pusat"))
        assertTrue(DictionaryEngine.getSuggestions("Kanto", "", personal).suggestions.contains("Kantor Pusat"))
        assertTrue(DictionaryEngine.getSuggestions("kanto", "", personal).suggestions.contains("Kantor Pusat"))
        // Built-in words like "informasi" / "schedule" and unknown tokens "xzq" must NOT appear
        // Di bawah 3 huruf belum ada saran kata dari kamus pribadi
        assertTrue(DictionaryEngine.getSuggestions("Kan", "", personal).suggestions.contains("Kantor Pusat"))
        assertTrue(DictionaryEngine.getSuggestions("info", "", personal).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("sche", "", personal).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("xzq", "", personal).suggestions.isEmpty())
    }

    @Test
    fun dictionaryEngine_prefixBucketKeepsAllWordsSoLengthClosenessCanRankThem() {
        // Lebih dari 32 kata dengan awalan "kanto" (saran prefix mulai 5 karakter). Kata yang paling dekat panjangnya
        // dengan ketikan ada di urutan terakhir input; harus tetap ditemukan dan menjadi saran pertama.
        val fillers = (1..40).map {
            PersonalDictionaryEntry(id = "k$it", word = "kanto" + "x".repeat(20) + it, updatedAtMillis = it.toLong())
        }
        val personal = fillers + PersonalDictionaryEntry(id = "utama", word = "Kantor utama", updatedAtMillis = 0L)
        val suggestions = DictionaryEngine.getSuggestions(
            currentWord = "kanto",
            previousWord = "",
            personalEntries = personal
        ).suggestions
        assertEquals("Kantor utama", suggestions.first())
    }

    @Test
    fun dictionaryEngine_allSuggestionsAndMutableListReplacementStayConsistent() {
        assertTrue(DictionaryEngine.getSuggestions("", "", emptyList()).suggestions.isEmpty())
        val personal = mutableListOf(
            PersonalDictionaryEntry(id = "p", word = "Selesai proyek", shortcut = "sel", updatedAtMillis = 1L)
        )
        assertEquals("Selesai proyek", DictionaryEngine.getSuggestions("sel", "", personal).primaryAutoCorrect)
        personal[0] = personal[0].copy(word = "Selamat bertugas", updatedAtMillis = 2L)
        assertEquals("Selamat bertugas", DictionaryEngine.getSuggestions("sel", "", personal).primaryAutoCorrect)
        val large = (1..10_000).map {
            PersonalDictionaryEntry(id = "$it", word = "kata$it", updatedAtMillis = it.toLong())
        }
        assertTrue(DictionaryEngine.getSuggestions("k", "", large).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("ka", "", large).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("xyz", "", large).suggestions.isEmpty())
        val katSuggestions = DictionaryEngine.getSuggestions("kat", "", large).suggestions
        assertEquals(10_000, katSuggestions.size)
        assertEquals(katSuggestions.distinct(), katSuggestions)
        val kata9Suggestions = DictionaryEngine.getSuggestions("kata9", "", large).suggestions
        assertTrue(kata9Suggestions.size > 3)
        assertEquals(kata9Suggestions.distinct(), kata9Suggestions)
    }

    @Test
    fun dictionaryEngine_unmodifiableSnapshotAndLongPrefixOver16CharsWorkCleanly() {
        val snapshot1 = java.util.Collections.unmodifiableList(
            listOf(
                PersonalDictionaryEntry(
                    id = "email1",
                    word = "penggunapanjang2026@gmail.com",
                    shortcut = "",
                    updatedAtMillis = 10L
                )
            )
        )
        DictionaryEngine.prewarmIndex(snapshot1)

        // 18-character prefix (> MAX_INDEX_PREFIX_LEN = 16) must still suggest the 29-char Gmail entry
        val longPrefixRes = DictionaryEngine.getSuggestions("penggunapanjang202", "", snapshot1)
        assertTrue(longPrefixRes.suggestions.contains("penggunapanjang2026@gmail.com"))

        // Replacing with a new unmodifiableList instance invalidates cleanly in O(1)
        val snapshot2 = java.util.Collections.unmodifiableList(
            listOf(
                PersonalDictionaryEntry(
                    id = "p2",
                    word = "Rapat Mingguan",
                    shortcut = "rm",
                    updatedAtMillis = 20L
                )
            )
        )
        assertEquals("Rapat Mingguan", DictionaryEngine.getSuggestions("rm", "", snapshot2).primaryAutoCorrect)
    }

    @Test
    fun multiShortcut_showsAllMatchesAlphabeticallyAndSpacebarPreservesTypedText() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "1", word = "Selamat pagi", shortcut = "sl", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "2", word = "Selamat siang", shortcut = "sl", updatedAtMillis = 20L),
            PersonalDictionaryEntry(id = "3", word = "Selamat malam", shortcut = "sl", updatedAtMillis = 30L),
            PersonalDictionaryEntry(id = "4", word = "Salam hangat", shortcut = "sl", updatedAtMillis = 5L)
        )

        val result = DictionaryEngine.getSuggestions(
            currentWord = "sl",
            previousWord = "",
            personalEntries = entries
        )
        // More than 1 shortcut match -> no forced auto-correct, all matches ordered alphabetically A-Z
        assertNull(result.primaryAutoCorrect)
        assertEquals(
            listOf("Salam hangat", "Selamat malam", "Selamat pagi", "Selamat siang"),
            result.suggestions
        )

        // Spacebar in KeyboardController preserves typed "sl " when >1 personal entries share the shortcut
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )
        controller.onCharacterTap("s", settings, entries)
        controller.onCharacterTap("l", settings, entries)
        // Urutan alfabetis A-Z: semua saran tampil tanpa batas 3 item, tanpa auto-correct paksa
        assertEquals(
            listOf("Salam hangat", "Selamat malam", "Selamat pagi", "Selamat siang"),
            controller.suggestions
        )

        controller.onSpaceTap(settings, entries)
        assertEquals("sl ", tf.text)
    }

    @Test
    fun textSuggestion_selectedPersonalEntriesStillListedAfterTaps() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val personal = listOf(
            PersonalDictionaryEntry(id = "1", word = "perhatian", shortcut = "", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "2", word = "pertanyaan", shortcut = "", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "3", word = "perjalanan", shortcut = "", updatedAtMillis = 10L)
        )
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        // Initially no personal entries are suggested if personalEntries is empty
        "per".forEach { controller.onCharacterTap(it.toString(), settings, emptyList()) }
        assertTrue(controller.suggestions.isEmpty())

        tf = TextFieldValue("")
        controller.invalidateLocalWordCache()

        // Tap "perjalanan" berulang; kebiasaan tidak lagi mengubah urutan, hanya memastikan tidak crash
        repeat(3) {
            controller.onCharacterTap("p", settings, personal)
            controller.onCharacterTap("e", settings, personal)
            controller.onCharacterTap("r", settings, personal)
            controller.onSuggestionTap("perjalanan", settings, personal)
            controller.onSpaceTap(settings, personal)
        }
        "perjal".forEach { controller.onCharacterTap(it.toString(), settings, personal) }
        assertTrue(controller.suggestions.contains("perjalanan"))
    }

    @Test
    fun typingFolderNameNum_listsAllActiveNumEntriesNewestFirst() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "n1", word = "081111111111", folder = "num", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "n2", word = "085222222222", folder = "num", updatedAtMillis = 30L),
            PersonalDictionaryEntry(id = "n3", word = "089333333333", folder = "num", updatedAtMillis = 20L, deleted = true),
            PersonalDictionaryEntry(id = "k1", word = "081444444444", folder = "Kerja", updatedAtMillis = 40L),
            PersonalDictionaryEntry(
                id = "n4", word = "087555555555", folder = SettingsRepository.FOLDER_SAMPAH,
                updatedAtMillis = 5L, trashedFrom = "num"
            )
        )
        assertEquals(listOf("085222222222", "081111111111"), DictionaryEngine.findFolderEntryWords("num", entries))
        assertEquals(listOf("085222222222", "081111111111"), DictionaryEngine.findFolderEntryWords("NUM", entries))
        assertTrue(DictionaryEngine.findFolderEntryWords("nu", entries).isEmpty())
        assertTrue(DictionaryEngine.findFolderEntryWords("", entries).isEmpty())
    }

    @Test
    fun typingFolderNameNum_showsFirstAndLastFourDigitsButInsertsFullNumber() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "n1", word = "+62 812-3456-7123", folder = "num", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "n2", word = "081234567890", folder = "num", updatedAtMillis = 20L),
            PersonalDictionaryEntry(id = "n3", word = "12345678", folder = "num", updatedAtMillis = 5L)
        )
        val choices = DictionaryEngine.findFolderEntryChoices("num", entries)
        assertEquals(listOf("0812…7890", "6281…7123", "12345678"), choices.map { it.word })
        assertEquals(listOf("081234567890", "+62 812-3456-7123", "12345678"), choices.map { it.insertText })
        assertEquals(listOf("081234567890", "+62 812-3456-7123", "12345678"), DictionaryEngine.findFolderEntryWords("num", entries))
    }

    @Test
    fun typingNumWithLastDigit_filtersNumEntriesByLastDigit() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "n1", word = "081111111123", folder = "num", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "n2", word = "+62 812-3456-7123", folder = "num", updatedAtMillis = 30L),
            PersonalDictionaryEntry(id = "n3", word = "0812345678999", folder = "num", updatedAtMillis = 20L),
            PersonalDictionaryEntry(id = "n4", word = "081234567123", folder = "num", updatedAtMillis = 25L, deleted = true),
            PersonalDictionaryEntry(id = "n5", word = "085714513616", folder = "num", updatedAtMillis = 35L),
            PersonalDictionaryEntry(id = "k1", word = "081444444123", folder = "Kerja", updatedAtMillis = 40L)
        )
        assertEquals(
            listOf("+62 812-3456-7123", "081111111123"),
            DictionaryEngine.findFolderEntryWords("num3", entries)
        )
        assertEquals(
            listOf("+62 812-3456-7123", "081111111123"),
            DictionaryEngine.findFolderEntryWords("NUM3", entries)
        )
        assertEquals(listOf("085714513616"), DictionaryEngine.findFolderEntryWords("num6", entries))
        assertEquals(listOf("0812345678999"), DictionaryEngine.findFolderEntryWords("num9", entries))
        assertTrue(DictionaryEngine.findFolderEntryWords("num0", entries).isEmpty())
        // Hanya tepat 1 digit yang memicu pintasan.
        assertTrue(DictionaryEngine.findFolderEntryWords("num36", entries).isEmpty())
        assertTrue(DictionaryEngine.findFolderEntryWords("num123", entries).isEmpty())
        assertTrue(DictionaryEngine.findFolderEntryWords("num1a", entries).isEmpty())
    }

    @Test
    fun folderedPersonalDictionaryEntries_remainActiveForShortcutsAndPrefixSuggestions() {
        val folderedEntries = listOf(
            PersonalDictionaryEntry(id = "f1", word = "CS siap membantu kakak!", shortcut = "csok", folder = "Kerja", updatedAtMillis = 10L),
            PersonalDictionaryEntry(id = "f2", word = "csresmi2026@gmail.com", shortcut = "", folder = "Kerja", updatedAtMillis = 11L),
            PersonalDictionaryEntry(id = "f3", word = "081234567890", shortcut = "", folder = "num", updatedAtMillis = 12L)
        )
        assertEquals(
            "CS siap membantu kakak!",
            DictionaryEngine.getSuggestions("csok", "", folderedEntries).primaryAutoCorrect
        )
        assertTrue(
            DictionaryEngine.getSuggestions("csres", "", folderedEntries).suggestions.contains("csresmi2026@gmail.com")
        )
        assertTrue(
            DictionaryEngine.getSuggestions("08123", "", folderedEntries).suggestions.contains("081234567890")
        )
        // Deleted personal entries are excluded
        val deletedOnly = listOf(
            PersonalDictionaryEntry(id = "d1", word = "terhapus", shortcut = "th", deleted = true, updatedAtMillis = 20L)
        )
        assertTrue(DictionaryEngine.getSuggestions("th", "", deletedOnly).suggestions.isEmpty())
    }

    @Test
    fun keyboardController_shortcutDoesNotAutoFillOnSpaceEnterNewlineOrPunctuation() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val entries = listOf(
            PersonalDictionaryEntry(id = "s1", word = "Terima kasih banyak", shortcut = "tk", updatedAtMillis = 10L)
        )
        val controller = KeyboardController(
            TextFieldImeTarget(
                getValue = { tf },
                setValue = { tf = it }
            )
        )

        // Space does not auto-expand
        controller.onCharacterTap("t", settings, entries)
        controller.onCharacterTap("k", settings, entries)
        assertEquals(listOf("Terima kasih banyak"), controller.suggestions)
        controller.onSpaceTap(settings, entries)
        assertEquals("tk ", tf.text)

        // Punctuation '.' does not auto-expand
        controller.onCharacterTap("t", settings, entries)
        controller.onCharacterTap("k", settings, entries)
        controller.onCharacterTap(".", settings, entries)
        assertEquals("tk tk.", tf.text)

        // Newline key inserts '\n' without auto-expanding shortcut
        controller.onSpaceTap(settings, entries)
        controller.onCharacterTap("t", settings, entries)
        controller.onCharacterTap("k", settings, entries)
        controller.onNewlineTap(settings, entries)
        assertEquals("tk tk. tk\n", tf.text)

        // Enter action does not auto-expand shortcut
        controller.onCharacterTap("t", settings, entries)
        controller.onCharacterTap("k", settings, entries)
        controller.onEnterTap(settings, entries)
        assertEquals("tk tk. tk\ntk\n", tf.text)

        // Explicit suggestion tap replaces typed shortcut
        controller.onCharacterTap("t", settings, entries)
        controller.onCharacterTap("k", settings, entries)
        controller.onSuggestionTap("Terima kasih banyak", settings, entries)
        assertEquals("tk tk. tk\ntk\nTerima kasih banyak", tf.text)
    }

    @Test
    fun dictionaryEngine_sortsPrefixMatchesAlphabeticallyWithoutShortcutPriority() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "p1", word = "Kantor biasa", shortcut = "", updatedAtMillis = 500L),
            PersonalDictionaryEntry(id = "p2", word = "Kantor pusat", shortcut = "kp", updatedAtMillis = 100L),
            PersonalDictionaryEntry(id = "p3", word = "Katalog umum", shortcut = "", updatedAtMillis = 600L),
            PersonalDictionaryEntry(id = "p4", word = "Katalog promo", shortcut = "kpr", updatedAtMillis = 100L)
        )

        val idleSuggestions = DictionaryEngine.getSuggestions(
            currentWord = "",
            previousWord = "",
            personalEntries = entries
        ).suggestions
        // Tidak sedang mengetik: saran kosong.
        assertTrue(idleSuggestions.isEmpty())

        // Dua huruf belum memunculkan saran kata dari kamus pribadi (minimal 3 huruf).
        val twoLetterSuggestions = DictionaryEngine.getSuggestions(
            currentWord = "Ka",
            previousWord = "",
            personalEntries = entries
        ).suggestions
        assertFalse(twoLetterSuggestions.contains("Kantor pusat"))
        assertFalse(twoLetterSuggestions.contains("Katalog promo"))

        val prefixSuggestions = DictionaryEngine.getSuggestions(
            currentWord = "Kanto",
            previousWord = "",
            personalEntries = entries
        ).suggestions
        assertEquals(listOf("Kantor biasa", "Kantor pusat"), prefixSuggestions)
    }

    @Test
    fun keyboardSettings_defaultsDisableBackgroundAutoSync() {
        val defaults = KeyboardSettings()
        assertEquals(false, defaults.floatingModeEnabled)
    }

    @Test
    fun settingsRepository_normalizeFolderPathFlattensSubfoldersAndCanonicalizesPrimaryFolders() {
        assertEquals("Kerja CS", SettingsRepository.normalizeFolderPath("Kerja/CS"))
        assertEquals("Kerja CS", SettingsRepository.normalizeFolderPath("  Kerja \\ CS  "))
        assertEquals("GM", SettingsRepository.normalizeFolderPath("GM"))
        assertEquals("num", SettingsRepository.normalizeFolderPath("Num"))
        assertEquals("pwd", SettingsRepository.normalizeFolderPath("pwd"))
        assertEquals("snip", SettingsRepository.normalizeFolderPath("snip"))
        assertEquals("balasan cepat", SettingsRepository.normalizeFolderPath("balasan cepat"))
        assertEquals("Keuangan", SettingsRepository.normalizeFolderPath("Keuangan"))
        assertEquals("", SettingsRepository.normalizeFolderPath("///"))
        assertFalse(SettingsRepository.normalizeFolderPath("A/B/C").contains('/'))

        val ordered = SettingsRepository.normalizeOrderedFolders(
            explicitFolders = listOf("Kerja", "PWD"),
            entries = emptyList()
        )
        assertEquals(
            listOf("snip", "pwd", "phrs", "num", "totp", "env", "tmp", "Kerja"),
            ordered
        )
    }

    @Test
    fun settingsRepository_normalizeWebsiteDomainKeepsOnlyMainDomain() {
        assertEquals("google.com", SettingsRepository.normalizeWebsiteDomain("https://myaccount.google.com/"))
        assertEquals("github.com", SettingsRepository.normalizeWebsiteDomain("https://www.github.com/x?y=1"))
        assertEquals("github.com", SettingsRepository.normalizeWebsiteDomain("github.com"))
        assertEquals("bbc.co.uk", SettingsRepository.normalizeWebsiteDomain("www.bbc.co.uk/news"))
        assertEquals("example.com", SettingsRepository.normalizeWebsiteDomain("user:pwd@sub.example.com:8080/a"))
        assertEquals("", SettingsRepository.normalizeWebsiteDomain("   "))
    }

    @Test
    fun dictionaryEngine_kataSandiNeverLeakIdleOrByPrefixOnlyByShortcut() {
        val entries = listOf(
            PersonalDictionaryEntry(id = "pub", word = "Halo dunia", shortcut = "hd", folder = "snip", updatedAtMillis = 1L),
            PersonalDictionaryEntry(id = "pwd1", word = "RahasiaSandi!2026", shortcut = "pwd1", folder = "pwd", updatedAtMillis = 2L),
            PersonalDictionaryEntry(id = "pwd_no_sc", word = "SandiTanpaPintasan", shortcut = "", folder = "pwd", updatedAtMillis = 3L)
        )
        // 1. Idle bar MUST NOT contain pwd entries
        val idle = DictionaryEngine.getSuggestions("", "", entries).suggestions
        assertTrue(idle.isEmpty())

        // 2. Typing prefix or exact text of password MUST NOT surface them
        assertTrue(DictionaryEngine.getSuggestions("Rah", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("RahasiaSandi!2026", "", entries).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("Sandi", "", entries).suggestions.isEmpty())

        // 3. Typing its exact shortcut DOES surface it immediately
        val pwdMatch = DictionaryEngine.getSuggestions("pwd1", "", entries)
        assertEquals("RahasiaSandi!2026", pwdMatch.primaryAutoCorrect)
        assertEquals(listOf("RahasiaSandi!2026"), pwdMatch.suggestions)
    }

    @Test
    fun keyboardController_liveTypedPreviewTracksCharactersIncludingSymbolsAndClearsOnBoundary() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val entries = listOf(
            PersonalDictionaryEntry(id = "s1", word = "Rahasia!2026", shortcut = "pwd", folder = "pwd", updatedAtMillis = 1L)
        )
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )

        "{\"k\":\"v\"}".forEach { ch ->
            controller.onCharacterTap(ch.toString(), settings, entries)
        }
        assertEquals("{\"k\":\"v\"}", controller.currentTypedText)

        controller.onBackspaceTap(settings, entries)
        assertEquals("{\"k\":\"v\"", controller.currentTypedText)

        controller.onSpaceTap(settings, entries)
        assertEquals("", controller.currentTypedText)

        // Works in password field too and clears after selecting shortcut suggestion
        controller.configureForEditor(true, runee.`fun`.keyboard.ime.EnterActionType.DONE, settings, entries)
        controller.onCharacterTap("p", settings, entries)
        controller.onCharacterTap("w", settings, entries)
        controller.onCharacterTap("d", settings, entries)
        assertEquals("pwd", controller.currentTypedText)
        controller.onSuggestionTap("Rahasia!2026", settings, entries)
        assertEquals("", controller.currentTypedText)
    }

    @Test
    fun keyboardController_personalShortcutsWorkInPasswordAndMaskedFieldsWithoutTrailingSpace() {
        var committedText = ""
        val maskedTarget = object : runee.`fun`.keyboard.ime.ImeTarget {
            override fun getTextBeforeCursor(n: Int): String = ""
            override fun getSelectedText(): String = ""
            override fun commitText(text: String) {
                committedText += text
            }
            override fun deleteBeforeCursor(count: Int) {
                committedText = committedText.dropLast(count.coerceAtMost(committedText.length))
            }
            override fun replaceWordBeforeCursor(oldWordLength: Int, newText: String) {
                committedText = committedText.dropLast(oldWordLength.coerceAtMost(committedText.length)) + newText
            }
            override fun moveCursor(delta: Int, extendSelection: Boolean) {}
            override fun selectAll() {}
            override fun performEnterAction(actionType: runee.`fun`.keyboard.ime.EnterActionType) {}
        }
        val entries = listOf(
            PersonalDictionaryEntry(id = "p1", word = "KunciRahasia#99", shortcut = "kr", updatedAtMillis = 1L),
            PersonalDictionaryEntry(id = "p2", word = "admin@contoh.id", shortcut = ";em", updatedAtMillis = 2L)
        )
        val settings = KeyboardSettings()
        val controller = KeyboardController(maskedTarget)

        // 1. Password field with hidden getTextBeforeCursor()
        controller.configureForEditor(
            isPassword = true,
            actionType = runee.`fun`.keyboard.ime.EnterActionType.DONE,
            settings = settings,
            personalEntries = entries
        )
        assertTrue(controller.suggestions.isEmpty())
        controller.onCharacterTap("k", settings, entries)
        controller.onCharacterTap("r", settings, entries)
        assertTrue(controller.suggestions.contains("KunciRahasia#99"))
        controller.onSuggestionTap("KunciRahasia#99", settings, entries)
        assertEquals("KunciRahasia#99", committedText)

        // 2. Non-password WebView/masked field (empty getTextBeforeCursor) + symbol-prefixed shortcut ";em"
        committedText = ""
        controller.configureForEditor(
            isPassword = false,
            actionType = runee.`fun`.keyboard.ime.EnterActionType.SEARCH,
            settings = settings,
            personalEntries = entries
        )
        controller.onCharacterTap(";", settings, entries)
        controller.onCharacterTap("e", settings, entries)
        controller.onCharacterTap("m", settings, entries)
        assertTrue(controller.suggestions.contains("admin@contoh.id"))
        controller.onSuggestionTap("admin@contoh.id", settings, entries)
        assertEquals("admin@contoh.id", committedText)
    }

    @Test
    fun shiftTap_afterShiftConsumedByLetter_doesNotTurnOnCapsLock() {
        var tf = TextFieldValue("")
        val settings = KeyboardSettings()
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf }, setValue = { tf = it })
        )

        controller.onShiftTap()
        assertEquals(ShiftState.SHIFTED, controller.shiftState)
        controller.onCharacterTap("a", settings, emptyList())
        assertEquals(ShiftState.OFF, controller.shiftState)

        // Shift cepat setelah huruf pertama harus Shift biasa, bukan Caps Lock.
        controller.onShiftTap()
        assertEquals(ShiftState.SHIFTED, controller.shiftState)
    }

    @Test
    fun suggestionChipLines_shortTextStaysSingleLineUpToColumnLimit() {
        assertEquals(listOf(""), suggestionChipLines(""))
        assertEquals(listOf("abc"), suggestionChipLines("abc"))
        assertEquals(listOf("runee.fun"), suggestionChipLines("runee.fun"))
        assertEquals(listOf("kuramanime"), suggestionChipLines("kuramanime"))
    }

    @Test
    fun suggestionChipLines_upToTwentyEightCharsShowsTwoBalancedLines() {
        // Frasa berspasi dipisah pada batas kata
        assertEquals(listOf("Selamat", "pagi"), suggestionChipLines("Selamat pagi"))
        assertEquals(listOf("Terima", "kasih"), suggestionChipLines("Terima kasih"))
        assertEquals(listOf("Di rumah", "sakit"), suggestionChipLines("Di rumah sakit"))

        // Email & URL hingga 28 karakter tampil utuh dalam 2 baris, dipisah rapi pada @, /, atau .
        assertEquals(listOf("pengguna123456", "@gmail.com"), suggestionChipLines("pengguna123456@gmail.com"))
        assertEquals(listOf("akunutama", "@gmail.com"), suggestionChipLines("akunutama@gmail.com"))
        assertEquals(listOf("runee.fun", "/keyboard/"), suggestionChipLines("runee.fun/keyboard/"))
        assertEquals(listOf("budi", "@gmail.com"), suggestionChipLines("budi@gmail.com"))
        assertEquals(listOf("kuramanime", ".ing"), suggestionChipLines("kuramanime.ing"))

        // Deret tanpa pemisah hingga 28 karakter tetap utuh dan dibagi seimbang
        assertEquals(listOf("12345678", "9012345"), suggestionChipLines("123456789012345"))
        assertEquals(listOf("12345678", "90123456"), suggestionChipLines("1234567890123456"))
        assertEquals(listOf("12345678901234", "56789012345678"), suggestionChipLines("1234567890123456789012345678"))
    }

    @Test
    fun suggestionChipLines_upToFortyTwoCharsShowsFullDetailAcrossThreeLines() {
        // Frasa panjang (~40 karakter) tampil utuh dalam 3 baris di batas kata tanpa pemotongan
        assertEquals(
            listOf("Selamat pagi,", "semoga harimu", "menyenangkan!"),
            suggestionChipLines("Selamat pagi, semoga harimu menyenangkan!")
        )
        assertEquals(
            listOf("Terima kasih", "banyak atas", "bantuannya ya!"),
            suggestionChipLines("Terima kasih banyak atas bantuannya ya!")
        )

        // URL dan email panjang (29..42 karakter) tampil utuh dalam 3 baris rapi
        assertEquals(
            listOf("penggunapa", "njang2026", "@gmail.com"),
            suggestionChipLines("penggunapanjang2026@gmail.com")
        )
        assertEquals(
            listOf("https://www.dc", ".console.alib", "abacloud.com"),
            suggestionChipLines("https://www.dc.console.alibabacloud.com")
        )
        assertEquals(
            listOf("user.name.long", "@sub.company", ".example.com"),
            suggestionChipLines("user.name.long@sub.company.example.com")
        )

        // Deret 40 dan 42 karakter tanpa pemisah tetap utuh dalam 3 baris seimbang
        assertEquals(
            listOf("12345678901234", "5678901234567", "8901234567890"),
            suggestionChipLines("1234567890123456789012345678901234567890")
        )
        assertEquals(
            listOf("12345678901234", "56789012345678", "90123456789012"),
            suggestionChipLines("123456789012345678901234567890123456789012")
        )
    }

    @Test
    fun suggestionChipLines_overFortyTwoCharsShowsThreeLineHeadAndTrailingDifference() {
        // Di atas 42 karakter (baku > 3x14): baris 1 & 2 = 28 awal, baris 3 = "…" + 13 akhir (~41 karakter nyata)
        assertEquals(
            listOf("abcdefghijklmn", "opqrstuvwxyzAB", "…EFGHIJKLMNOPQ"),
            suggestionChipLines("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQ")
        )
        assertEquals(
            listOf("v20.kuramanime", ".ing/quick/ong", "…er_by=updated"),
            suggestionChipLines("v20.kuramanime.ing/quick/ongoing?order_by=updated")
        )
        val urlA = suggestionChipLines("console.cloud.google.com/run/services/api-prod-01")
        val urlB = suggestionChipLines("console.cloud.google.com/run/services/api-prod-02")
        assertEquals(3, urlA.size)
        assertEquals("console.cloud.", urlA[0])
        assertEquals("google.com/run", urlA[1])
        assertEquals("…s/api-prod-01", urlA[2])
        assertEquals("…s/api-prod-02", urlB[2])
        assertTrue(urlA[2].endsWith("-01"))
        assertTrue(urlB[2].endsWith("-02"))
    }

    @Test
    fun suggestionChipLines_adaptsToColumnWidthPreservesTailAndSurrogatePairs() {
        // Emoji (pasangan surrogate UTF-16) tetap utuh pada pembagian 2 baris, 3 baris, maupun pemotongan >42
        val emoji = "\uD83D\uDE00"
        assertEquals(listOf(emoji.repeat(9), emoji.repeat(9)), suggestionChipLines(emoji.repeat(18)))
        assertEquals(
            listOf(emoji.repeat(14), emoji.repeat(13), emoji.repeat(13)),
            suggestionChipLines(emoji.repeat(40))
        )
        assertEquals(
            listOf(emoji.repeat(14), emoji.repeat(14), "…" + emoji.repeat(13)),
            suggestionChipLines(emoji.repeat(43))
        )

        // Kapasitas 1 baris vs 3 baris detail menyesuaikan lebar kolom
        assertEquals(8, suggestionSingleLineMaxChars(54f, isFloating = true))
        assertEquals(10, suggestionSingleLineMaxChars(75f, isFloating = false))
        assertEquals(11, suggestionMaxCharsPerLine(54f, isFloating = true))
        assertEquals(14, suggestionMaxCharsPerLine(75f, isFloating = false))
        assertEquals(18, suggestionMaxCharsPerLine(180f, isFloating = false))
        assertEquals(listOf("runee", ".fun"), suggestionChipLines("runee.fun", maxCharsPerLine = 11, singleLineMaxChars = 8))
        assertEquals(listOf("Selamat pagi"), suggestionChipLines("Selamat pagi", maxCharsPerLine = 16, singleLineMaxChars = 12))

        // Pemangkasan darurat dari kiri selalu menyisakan minimal 3 karakter terakhir
        assertEquals("…-01", trimLeftPreservingTail("…es/api-prod-01", minTailChars = 3) { it.length <= 4 })
        assertEquals("…rod-01", trimLeftPreservingTail("…es/api-prod-01", minTailChars = 3) { it.length <= 7 })
        assertEquals("…xyz", trimLeftPreservingTail("…abcdefghxyz", minTailChars = 3) { false })

        // Ukuran huruf adaptif: singkat > sedang 1 baris > 2 baris > 3 baris detail padat
        val shortSp = suggestionChipBaseFontSp(listOf("halo"), isFloating = false)
        val mediumSingleSp = suggestionChipBaseFontSp(listOf("google.com"), isFloating = false)
        val twoLineMediumSp = suggestionChipBaseFontSp(listOf("akunutama", "@gmail.com"), isFloating = false)
        val twoLineDenseSp = suggestionChipBaseFontSp(listOf("pengguna123456", "@gmail.com"), isFloating = false)
        val threeLineMediumSp = suggestionChipBaseFontSp(listOf("Terima kasih", "banyak atas", "bantuannya"), isFloating = false)
        val threeLineDenseSp = suggestionChipBaseFontSp(listOf("console.cloud.", "google.com/run", "…s/api-prod-01"), isFloating = false)
        val floatingShortSp = suggestionChipBaseFontSp(listOf("halo"), isFloating = true)
        assertTrue(shortSp > mediumSingleSp)
        assertTrue(mediumSingleSp > twoLineMediumSp)
        assertTrue(twoLineMediumSp > twoLineDenseSp)
        assertTrue(twoLineDenseSp > threeLineMediumSp)
        assertTrue(threeLineMediumSp > threeLineDenseSp)
        assertTrue(shortSp > floatingShortSp)
    }

    @Test
    fun keyboardController_doubleSpaceAfterPastedWordStaysTwoSpaces() {
        val tf = object {
            var value = TextFieldValue("")
        }
        val settings = KeyboardSettings()
        val entries = emptyList<PersonalDictionaryEntry>()
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf.value }, setValue = { tf.value = it })
        )
        controller.configureForEditor(
            isPassword = false,
            actionType = runee.`fun`.keyboard.ime.EnterActionType.ENTER,
            settings = settings,
            personalEntries = entries
        )

        controller.pasteText("kata", settings, entries)
        controller.onSpaceTap(settings, entries)
        controller.onSpaceTap(settings, entries)
        assertEquals("kata  ", tf.value.text)
    }

    @Test
    fun keyboardController_doubleSpaceAfterBackspaceRemovedSpaceStaysTwoSpaces() {
        val tf = object {
            var value = TextFieldValue("")
        }
        val settings = KeyboardSettings()
        val entries = emptyList<PersonalDictionaryEntry>()
        val controller = KeyboardController(
            TextFieldImeTarget(getValue = { tf.value }, setValue = { tf.value = it })
        )
        controller.configureForEditor(
            isPassword = false,
            actionType = runee.`fun`.keyboard.ime.EnterActionType.ENTER,
            settings = settings,
            personalEntries = entries
        )

        for (ch in "kata") {
            controller.onCharacterTap(ch.toString(), settings, entries)
        }
        controller.onSpaceTap(settings, entries)
        controller.onBackspaceTap(settings, entries)
        assertEquals("kata", tf.value.text)
        controller.onSpaceTap(settings, entries)
        controller.onSpaceTap(settings, entries)
        assertEquals("kata  ", tf.value.text)
    }
}
