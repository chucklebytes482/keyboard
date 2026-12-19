package runee.`fun`.keyboard

import runee.`fun`.keyboard.data.DictionaryEngine
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoShortcutTest {
    private fun e(id: String, shortcut: String, folder: String, deleted: Boolean = false) =
        PersonalDictionaryEntry(id = id, word = id, shortcut = shortcut, folder = folder, deleted = deleted)

    @Test
    fun pwdShortcutUsesFirstCharPlusPw() {
        assertEquals("pwdg", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_KATA_SANDI, "Github"))
    }

    @Test
    fun numFolderHasNoAutoShortcut() {
        assertEquals("", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_NOMOR, "081234567890"))
        assertFalse(SettingsRepository.isShortcutLockedFolder(SettingsRepository.FOLDER_NOMOR))
    }

    @Test
    fun lockedFoldersArePwdPhrsTotp() {
        listOf(
            SettingsRepository.FOLDER_KATA_SANDI,
            SettingsRepository.FOLDER_PHRS,
            SettingsRepository.FOLDER_A2F
        ).forEach {
            assertTrue(it, SettingsRepository.isShortcutLockedFolder(it))
        }
    }

    @Test
    fun totpMainDomainHandlesSecondLevelCountryTld() {
        assertEquals("totpbbcx", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_A2F, "x@y.com\nwww.bbc.co.uk"))
        assertEquals("totpbcaa", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_A2F, "ani@y.com\nbca.co.id"))
    }

    @Test
    fun suggestionsNeedThreeCharsBeforePrefixMatch() {
        val pribadi = PersonalDictionaryEntry(id = "w1", word = "selamat", shortcut = "",
            folder = SettingsRepository.FOLDER_BALASAN_CEPAT)
        assertTrue(DictionaryEngine.getSuggestions("se", "", listOf(pribadi)).suggestions.isEmpty())
        assertTrue(DictionaryEngine.getSuggestions("sel", "", listOf(pribadi)).suggestions.contains("selamat"))
        assertTrue(DictionaryEngine.getSuggestions("sela", "", listOf(pribadi)).suggestions.contains("selamat"))
    }

    @Test
    fun totpShortcutUsesWebsiteMainDomainAndEmailLetter() {
        assertEquals(
            "totpgoogleb",
            SettingsRepository.autoShortcut(SettingsRepository.FOLDER_A2F, "budi@x.com\ngoogle.com")
        )
        assertEquals(
            "totpgoogleb",
            SettingsRepository.autoShortcut(SettingsRepository.FOLDER_A2F, "budi@x.com\nhttps://myaccount.google.com/x")
        )
    }

    @Test
    fun totpShortcutLetterIsLowercaseFirstLetterOrDigitOfEmail() {
        assertEquals("totpgoogleb", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_A2F, "Budi@x.com\ngoogle.com"))
        assertEquals("totpgoogle7", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_A2F, "7budi@x.com\ngoogle.com"))
    }

    @Test
    fun totpAccountsWithSameDomainShareShortcut() {
        val first = SettingsRepository.autoShortcut(SettingsRepository.FOLDER_A2F, "budi@x.com\ngoogle.com")
        val second = SettingsRepository.autoShortcut(
            SettingsRepository.FOLDER_A2F,
            "bani@y.com\naccounts.google.com"
        )
        assertEquals(first, second)
        assertEquals("totpgoogleb", second)
        assertNotEquals(first, SettingsRepository.autoShortcut(SettingsRepository.FOLDER_A2F, "ani@y.com\ngoogle.com"))
    }

    @Test
    fun totpWithoutWebsiteGetsNoShortcut() {
        assertEquals("", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_A2F, "budi@x.com\n"))
    }

    @Test
    fun shortA2fEmailTruncatesWithEllipsis() {
        assertEquals("budi@x.com", SettingsRepository.shortA2fEmail("budi@x.com"))
        val long = SettingsRepository.shortA2fEmail("penggunapanjang2026@gmail.com")
        assertEquals(16, long.length)
        assertTrue(long.endsWith("\u2026"))
    }

    private fun suggest(word: String, vararg entries: PersonalDictionaryEntry) =
        DictionaryEngine.getSuggestions(word, "", entries.toList()).suggestions

    @Test
    fun emailAndWebsiteFromAutAppearAsSuggestionsAfterThreeChars() {
        val totp = PersonalDictionaryEntry(id = "a1", word = "budi@gmail.com\ngoogle.com", shortcut = "totpgoogleb",
            folder = SettingsRepository.FOLDER_A2F, secretCipher = "x")
        assertTrue(suggest("googl", totp).contains("google.com"))
        assertTrue(suggest("budi@", totp).contains("budi@gmail.com"))
        assertTrue(suggest("go", totp).isEmpty())
        assertTrue(suggest("goo", totp).contains("google.com"))
    }

    @Test
    fun pwdAndTrashContactsNeverSuggested() {
        val pwd = PersonalDictionaryEntry(id = "p1", word = "Github", shortcut = "pwdg", folder = SettingsRepository.FOLDER_KATA_SANDI)
        val trashedAut = PersonalDictionaryEntry(id = "a2", word = "zed@x.com\nzedsite.com", shortcut = "",
            folder = SettingsRepository.FOLDER_SAMPAH, trashedFrom = SettingsRepository.FOLDER_A2F)
        assertTrue(suggest("git", pwd).isEmpty())
        assertTrue(suggest("zed", trashedAut).isEmpty())
    }

    @Test
    fun pwdShortcutShowsAllMatchingInitialsIncludingLegacyNumberedEntries() {
        val entries = (1..7).map { index ->
            e("pwd$index", if (index == 1) "pwdg" else "pwdg$index", SettingsRepository.FOLDER_KATA_SANDI)
                .copy(word = "Gambar $index", updatedAtMillis = index.toLong())
        }
        val excluded = listOf(
            entries.first().copy(id = "deleted", word = "Gugur", deleted = true),
            entries.first().copy(id = "trash", word = "Gugur", folder = SettingsRepository.FOLDER_SAMPAH),
            entries.first().copy(id = "other", word = "Admin", shortcut = "pwda")
        )
        // Tampilan pwd hanya 3 karakter akhir lalu "…" di depan; sisipan tetap kata utuh.
        assertEquals((7 downTo 1).map { "…r $it" }, DictionaryEngine.findPagedShortcutWords("PWDG", entries + excluded))
        assertEquals((7 downTo 1).map { "Gambar $it" },
            DictionaryEngine.findPagedShortcutChoices("PWDG", entries + excluded).map { it.insertText })
        assertEquals("pwdg", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_KATA_SANDI, "Gambar 2"))
        assertTrue(DictionaryEngine.findPagedShortcutWords("pwd", entries).isEmpty())
    }

    @Test
    fun pwdSuggestionShowsLastThreeCharsButInsertsFullPassword() {
        val older = PersonalDictionaryEntry(id = "p1", word = "Avlqjhzyy12!", shortcut = "pwd",
            folder = SettingsRepository.FOLDER_KATA_SANDI, updatedAtMillis = 1L)
        val newer = PersonalDictionaryEntry(id = "p2", word = "Klbwfdnpgwrb15!", shortcut = "pwd",
            folder = SettingsRepository.FOLDER_KATA_SANDI, updatedAtMillis = 2L)
        // Pintasan persis "pwd": tampil "…" + 3 karakter akhir, terbaru dulu. Sisipan tetap kata sandi utuh.
        assertEquals(listOf("…15!", "…12!"), DictionaryEngine.findPagedShortcutWords("pwd", listOf(older, newer)))
        assertEquals(listOf("Klbwfdnpgwrb15!", "Avlqjhzyy12!"),
            DictionaryEngine.findPagedShortcutChoices("pwd", listOf(older, newer)).map { it.insertText })
        // Pintasan prefix pwd + huruf awal: tampilan dan sisipan sama polanya.
        assertEquals(listOf("…12!"), DictionaryEngine.findPagedShortcutWords("pwda", listOf(older, newer)))
        assertEquals(listOf("Avlqjhzyy12!"),
            DictionaryEngine.findPagedShortcutChoices("pwda", listOf(older, newer)).map { it.insertText })
    }

    @Test
    fun domainShortcutsReturnEveryMatchingA2fAccount() {
        val a2f = (1..7).map { index ->
            e("a$index", "totpgithubu", SettingsRepository.FOLDER_A2F)
                .copy(word = "user$index@example.test\ngithub.com", secretCipher = "synthetic", updatedAtMillis = index.toLong())
        }
        assertEquals((1..7).map { "a$it" }, DictionaryEngine.findA2fEntries("totpgithubu", a2f).map { it.id })
        // Totp domain saja menampilkan semua akun domain itu (yang aktif), terurut abjad email.
        assertEquals((1..7).map { "a$it" }, DictionaryEngine.findA2fEntries("totpgithub", a2f).map { it.id })
    }

    private fun a2fAccount(id: String, email: String, domain: String, secret: String = "synthetic", deleted: Boolean = false, updated: Long = 0L) =
        PersonalDictionaryEntry(id = id, word = "$email\n$domain", folder = SettingsRepository.FOLDER_A2F,
            secretCipher = secret, deleted = deleted, updatedAtMillis = updated)

    @Test
    fun totpNeedsDomainAndEmailLetterAndIgnoresDomainOnly() {
        val a2f = listOf(
            a2fAccount("a1", "anisa@x.com", "github.com", updated = 1L),
            a2fAccount("a2", "budi@x.com", "github.com", updated = 2L),
            a2fAccount("a5", "andi@x.com", "github.com", secret = "", updated = 5L),
            a2fAccount("a6", "axel@x.com", "github.com", deleted = true, updated = 6L),
            a2fAccount("a3", "anto@x.com", "google.com", updated = 3L),
            a2fAccount("a4", "rani@x.com", "googleplay.com", updated = 4L)
        )
        // Domain saja menampilkan semua akun aktif di domain itu (a5 tanpa seed dan a6 terhapus dilewati), urut abjad.
        assertEquals(listOf("a1", "a2"), DictionaryEngine.findA2fEntries("totpgithub", a2f).map { it.id })
        // Domain + huruf email pertama menyaring ke satu akun.
        assertEquals(listOf("a1"), DictionaryEngine.findA2fEntries("totpgithuba", a2f).map { it.id })
        assertEquals(listOf("a2"), DictionaryEngine.findA2fEntries("totpgithubb", a2f).map { it.id })
        assertTrue(DictionaryEngine.findA2fEntries("totpgithubx", a2f).isEmpty())
        assertTrue(DictionaryEngine.findA2fEntries("totpgit", a2f).isEmpty())
        assertTrue(DictionaryEngine.findA2fEntries("totp", a2f).isEmpty())
        // Batas domain utuh: "totpgoogle" hanya google, bukan googleplay; "totpgooglea" cocok google, bukan googleplay.
        assertEquals(listOf("a3"), DictionaryEngine.findA2fEntries("totpgoogle", a2f).map { it.id })
        assertEquals(listOf("a3"), DictionaryEngine.findA2fEntries("totpgooglea", a2f).map { it.id })
        assertEquals(listOf("a4"), DictionaryEngine.findA2fEntries("totpgoogleplay", a2f).map { it.id })
        assertEquals(listOf("a4"), DictionaryEngine.findA2fEntries("totpgoogleplayr", a2f).map { it.id })
    }

    @Test
    fun findA2fEntries_sortsAlphabeticallyByEmailIgnoringCaseAndRecency() {
        val a2f = listOf(
            a2fAccount("z", "zara@x.com", "google.com", updated = 300L),
            a2fAccount("b", "Budi@x.com", "google.com", updated = 200L),
            a2fAccount("a", "admin@x.com", "google.com", updated = 100L)
        )
        assertEquals(listOf("a", "b", "z"), DictionaryEngine.findA2fEntries("totpgoogle", a2f).map { it.id })
    }

    @Test
    fun foldersWithoutAutoRuleGetNoShortcut() {
        assertEquals("", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_BALASAN_CEPAT, "Halo"))
        assertEquals("", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_SAMPAH, "Halo"))
    }

    private fun site(folder: String, website: String) =
        PersonalDictionaryEntry(id = website, word = "kata\n$website", folder = folder)

    @Test
    fun mainDomainSortKeyUsesLabelWithoutTld() {
        assertEquals("google", SettingsRepository.mainDomainSortKey(site(SettingsRepository.FOLDER_A2F, "google.com")))
        assertEquals("google", SettingsRepository.mainDomainSortKey(site(SettingsRepository.FOLDER_A2F, "https://myaccount.google.com/")))
        assertEquals("bbc", SettingsRepository.mainDomainSortKey(site(SettingsRepository.FOLDER_A2F, "www.bbc.co.uk/news")))
        assertEquals("", SettingsRepository.mainDomainSortKey(site(SettingsRepository.FOLDER_BALASAN_CEPAT, "google.com")))
        assertEquals("", SettingsRepository.mainDomainSortKey(site(SettingsRepository.FOLDER_A2F, "")))
    }

    @Test
    fun frasaShortcutUsesFirstLetterOfFirstWordAndIgnoresLabel() {
        assertEquals("phrsa", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_PHRS, "abandon"))
        assertEquals("phrsa", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_PHRS, "abandon\ndompet utama"))
        assertEquals("phrsz", SettingsRepository.autoShortcut(SettingsRepository.FOLDER_PHRS, "zoo\nlabel"))
    }

    @Test
    fun frasaIsLockedFolder() {
        assertTrue(SettingsRepository.isShortcutLockedFolder(SettingsRepository.FOLDER_PHRS))
    }

    @Test
    fun pwdEntriesInSuggestionBarOrderByLastUsedFirst() {
        val older = PersonalDictionaryEntry(
            id = "p_old",
            word = "AlphaOne!8",
            shortcut = "pwda",
            folder = SettingsRepository.FOLDER_KATA_SANDI,
            updatedAtMillis = 10L
        )
        val newer = PersonalDictionaryEntry(
            id = "p_new",
            word = "AlphaTwo!8",
            shortcut = "pwda",
            folder = SettingsRepository.FOLDER_KATA_SANDI,
            updatedAtMillis = 20L
        )
        val entries = listOf(older, newer)
        assertEquals(
            listOf("p_new", "p_old"),
            DictionaryEngine.findPagedShortcutChoices("pwda", entries).map { it.entryId }
        )

        val usage = mapOf(DictionaryEngine.usageEntryKey("p_old") to 500L)
        assertEquals(
            listOf("p_old", "p_new"),
            DictionaryEngine.findPagedShortcutChoices("pwda", entries, usage).map { it.entryId }
        )

        val exactPwd = entries.map { it.copy(shortcut = "pwd") }
        assertEquals(
            listOf("p_old", "p_new"),
            DictionaryEngine.findPagedShortcutChoices("pwd", exactPwd, usage).map { it.entryId }
        )
    }
}
