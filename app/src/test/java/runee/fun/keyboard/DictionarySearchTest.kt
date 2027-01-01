package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import runee.`fun`.keyboard.data.DictionarySearch
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import runee.`fun`.keyboard.model.WebsiteHistoryItem

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DictionarySearchTest {

    private fun entry(
        id: String = "1",
        word: String = "",
        shortcut: String = "",
        folder: String = "mfa",
        subfolder: String = "",
        secretCipher: String = "",
        passkeyId: String = "",
        username: String = "",
        identity: String = "",
        note: String = "",
        websiteHistory: List<WebsiteHistoryItem> = emptyList()
    ) = PersonalDictionaryEntry(
        id = id,
        word = word,
        shortcut = shortcut,
        folder = folder,
        subfolder = subfolder,
        secretCipher = secretCipher,
        passkeyId = passkeyId,
        username = username,
        identity = identity,
        note = note,
        websiteHistory = websiteHistory
    )

    private fun matches(entry: PersonalDictionaryEntry, query: String): Boolean =
        DictionarySearch.matches(
            entry,
            SettingsRepository.entryFolderPath(entry),
            DictionarySearch.parse(query),
            shortcutVisible = !SettingsRepository.hidesShortcutField(entry.folder)
        )

    @Test
    fun parserAliasesQuotesAndAnd() {
        val parsed = DictionarySearch.parse(
            """folder:mfa situs:google pengguna:budi punya:totp jenis:kata-sandi "dua kata" bebas"""
        )
        assertEquals(
            listOf(
                DictionarySearch.Term.Folder("mfa"),
                DictionarySearch.Term.Domain("google"),
                DictionarySearch.Term.User("budi"),
                DictionarySearch.Term.Has(DictionarySearch.HasKind.TOTP),
                DictionarySearch.Term.Type("pwd"),
                DictionarySearch.Term.FreeText("dua kata"),
                DictionarySearch.Term.FreeText("bebas")
            ),
            parsed.terms
        )
        assertTrue(parsed.hasShortcut)
    }

    @Test
    fun parserQuotedShortcutValueAndUnknownKeyIsFreeText() {
        val parsed = DictionarySearch.parse("""folder:"kerja saya" foo:bar has:tidakada type:bukanjenis""")
        assertEquals(DictionarySearch.Term.Folder("kerja saya"), parsed.terms[0])
        assertEquals(DictionarySearch.Term.FreeText("foo:bar"), parsed.terms[1])
        assertEquals(DictionarySearch.Term.FreeText("has:tidakada"), parsed.terms[2])
        assertEquals(DictionarySearch.Term.FreeText("type:bukanjenis"), parsed.terms[3])
    }

    @Test
    fun parserEmptyAndIncompleteShortcut() {
        assertTrue(DictionarySearch.parse("").isEmpty)
        assertTrue(DictionarySearch.parse("   ").isEmpty)
        // Kunci dikenal tanpa nilai diabaikan agar hasil tidak kosong saat mengetik.
        assertTrue(DictionarySearch.parse("folder:").isEmpty)
        assertTrue(DictionarySearch.parse("has:").isEmpty)
        assertTrue(DictionarySearch.parse("""folder:"" """).isEmpty)
        assertTrue(DictionarySearch.parse("""folder:"   " """).isEmpty)
        assertEquals(
            listOf(DictionarySearch.Term.FreeText("budi")),
            DictionarySearch.parse("folder: budi").terms
        )
    }

    @Test
    fun emailFilterOnlyMatchesEmailField() {
        val mfa = entry(word = "budi@gmail.com\nhttps://accounts.google.com", note = "sari@gmail.com")
        assertTrue(matches(mfa, "email:budi@gmail"))
        assertTrue(matches(mfa, "surel:budi"))
        // Email di catatan tidak ikut cocok dengan filter email:.
        assertFalse(matches(mfa, "email:sari"))
        // Teks bebas tetap mencari semua field termasuk catatan.
        assertTrue(matches(mfa, "sari"))
    }

    @Test
    fun domainNormalizationAndMatching() {
        assertEquals(
            "accounts.google.com",
            DictionarySearch.normalizeDomain("https://www.Accounts.Google.com/login?x=1")
        )
        assertEquals("google.com", DictionarySearch.registrableDomain("accounts.google.com"))
        assertEquals("bbc.co.uk", DictionarySearch.registrableDomain("www.bbc.co.uk"))

        val mfa = entry(word = "budi@gmail.com\nhttps://accounts.google.com/signin")
        assertTrue(matches(mfa, "domain:google"))
        assertTrue(matches(mfa, "domain:google.com"))
        assertTrue(matches(mfa, "situs:https://www.google.com"))
        assertTrue(matches(mfa, "domain:accounts.google.com"))
        assertFalse(matches(mfa, "domain:github"))
        assertFalse(matches(mfa, "domain:evilgoogle.com"))

        val snipUrl = entry(folder = "snip", subfolder = "tautan", word = "https://www.tokopedia.com/promo")
        assertTrue(matches(snipUrl, "domain:tokopedia.com"))

        val history = entry(
            word = "budi@gmail.com\ngithub.com",
            websiteHistory = listOf(WebsiteHistoryItem(website = "gitlab.com"))
        )
        assertTrue(matches(history, "domain:gitlab.com"))
    }

    @Test
    fun folderTypeUserShortcutNoteFilters() {
        val pwd = entry(folder = "pwd", word = "SandiRahasia123", shortcut = "pwdb", username = "budi01")
        assertTrue(matches(pwd, "folder:pwd"))
        assertTrue(matches(pwd, "jenis:kata-sandi"))
        assertTrue(matches(pwd, "type:password"))
        assertFalse(matches(pwd, "folder:mfa"))
        assertTrue(matches(pwd, "user:budi"))
        assertFalse(matches(pwd, "pengguna:sari"))

        val snip = entry(folder = "snip", subfolder = "kerja", word = "halo dunia", shortcut = "hd", note = "untuk tim")
        assertTrue(matches(snip, "folder:snip"))
        assertTrue(matches(snip, "folder:kerja"))
        assertTrue(matches(snip, "folder:snip/kerja"))
        assertTrue(matches(snip, "pintasan:hd"))
        assertTrue(matches(snip, "catatan:tim"))
        assertFalse(matches(snip, "catatan:keluarga"))
    }

    @Test
    fun hasFilters() {
        val totp = entry(secretCipher = "k2:iv:cipher")
        val passkey = entry(passkeyId = "cred-1")
        val password = entry(folder = "pwd", word = "SandiRahasia123")
        val plain = entry(folder = "snip", word = "halo dunia panjang")

        assertTrue(matches(totp, "has:totp"))
        assertTrue(matches(totp, "punya:otp"))
        assertFalse(matches(passkey, "has:totp"))
        assertTrue(matches(passkey, "has:passkey"))
        assertTrue(matches(passkey, "has:kunci-sandi"))
        assertTrue(matches(password, "has:password"))
        assertTrue(matches(password, "has:kata-sandi"))
        assertFalse(matches(plain, "has:password"))
        assertFalse(matches(plain, "has:totp"))
    }

    @Test
    fun multipleShortcutsAreAnd() {
        val both = entry(
            word = "budi@gmail.com\ngoogle.com",
            secretCipher = "k2:iv:cipher",
            passkeyId = "cred-1"
        )
        assertTrue(matches(both, "folder:mfa domain:google has:totp has:passkey budi"))
        assertFalse(matches(both, "folder:mfa domain:github has:totp"))
        assertFalse(matches(both, "folder:pwd domain:google"))
    }

    @Test
    fun freeTextExactFolderNameStillMatchesFolderEntries() {
        val pwd = entry(folder = "pwd", word = "Akrt728194!")
        assertTrue(matches(pwd, "pwd"))
        assertTrue(matches(pwd, "Akrt"))
        assertFalse(matches(pwd, "mfa"))
    }

    @Test
    fun autoShortcutsMatchTotpDomainLetterPwdPhrsEnvAndEmail() {
        val totpGoogleA = entry(
            id = "t1",
            folder = "mfa",
            word = "andi@gmail.com\nhttps://accounts.google.com",
            secretCipher = "k2:x:y"
        )
        val totpGoogleB = entry(
            id = "t2",
            folder = "mfa",
            word = "budi@gmail.com\nhttps://accounts.google.com",
            secretCipher = "k2:x:z"
        )
        val totpGithubA = entry(
            id = "t3",
            folder = "mfa",
            word = "andi@github.com\nhttps://github.com",
            secretCipher = "k2:x:w"
        )
        val pwdA = entry(id = "p1", folder = "pwd", word = "Akrt728194!")
        val pwdB = entry(id = "p2", folder = "pwd", word = "Bmnp402918!")
        val phrsA = entry(id = "f1", folder = "phrs", word = "abandon ability able")
        val envA = entry(id = "e1", folder = "env", word = "API_KEY=123")

        // totp+domain+huruf pertama hanya cocok dengan akun berawalan huruf itu
        assertTrue(matches(totpGoogleA, "totpgooglea"))
        assertFalse(matches(totpGoogleB, "totpgooglea"))
        assertFalse(matches(totpGithubA, "totpgooglea"))

        // totp+domain cocok dengan semua akun domain itu, termasuk awalan domain (totpg)
        assertTrue(matches(totpGoogleA, "totpgoogle"))
        assertTrue(matches(totpGoogleB, "totpgoogle"))
        assertFalse(matches(totpGithubA, "totpgoogle"))
        assertTrue(matches(totpGoogleA, "totpg"))

        // em+huruf menyaring email totp
        assertTrue(matches(totpGoogleA, "ema"))
        assertFalse(matches(totpGoogleB, "ema"))

        // pwd+huruf, phrs+huruf, env+huruf
        assertTrue(matches(pwdA, "pwda"))
        assertFalse(matches(pwdB, "pwda"))
        assertTrue(matches(phrsA, "phrsa"))
        assertTrue(matches(envA, "enva"))

        // Indeks terkomputasi (DictionaryScreen) harus identik hasilnya dengan matches()
        val indexedTotp = DictionarySearch.indexEntry(totpGoogleA, "mfa", shortcutVisible = false)
        assertTrue(DictionarySearch.matchesIndexed(indexedTotp, DictionarySearch.parse("totpgooglea")))
        assertTrue(DictionarySearch.matchesIndexed(indexedTotp, DictionarySearch.parse("domain:google.com ema")))
        assertFalse(DictionarySearch.matchesIndexed(indexedTotp, DictionarySearch.parse("totpgoogleb")))
    }
}
