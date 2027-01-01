package runee.`fun`.keyboard.data

import runee.`fun`.keyboard.model.PersonalDictionaryEntry
import java.util.Locale

/**
 * Penamaan otomatis passkey dan pencocokan entri email+domain.
 * Nama berkas = gabungan 5 karakter pertama email dan domain:
 * alex@northwind.test + acme.test -> alex-acme.test.passkey.pgp.
 * Backup semua passkey digabung dalam satu berkas keyboard-passkey.pgp
 * di folder keyboard_backup_pgp.
 */
object PasskeyNaming {
    const val BACKUP_FOLDER_NAME = "keyboard_backup_pgp"
    const val SHORT_ID_MAX_CHARS = 8

    /** Ringkasan ID kredensial passkey untuk tampilan kolom dan riwayat (8 karakter awalan tanpa elipsis). */
    fun shortId(credentialId: String): String = credentialId.trim().take(SHORT_ID_MAX_CHARS)

    private val SANITIZE_REGEX = Regex("[^a-z0-9._-]")

    private fun sanitize(raw: String): String =
        raw.trim().lowercase(Locale.ROOT)
            .replace(SANITIZE_REGEX, "-")
            .trim('-', '.')

    /** 5 karakter pertama email (sebelum @ bila lebih pendek dari 5 tidak dipaksa). */
    fun emailPrefix(email: String): String {
        val clean = email.trim().lowercase(Locale.ROOT)
        val local = clean.substringBefore('@')
        val source = if (local.length >= 5) local else clean
        return sanitize(source.take(5)).ifEmpty { "user" }
    }

    fun domainPart(domain: String): String =
        sanitize(SettingsRepository.normalizeWebsiteDomain(domain).ifEmpty { domain })
            .ifEmpty { "domain" }

    fun entryFileName(email: String, domain: String): String =
        "${emailPrefix(email)}-${domainPart(domain)}.passkey.pgp"

    /**
     * Nama lengkap rekaman di data backup passkey (berkasnya terpisah dari totp):
     * email utuh + domain, mis. alex@northwind.test-acme.test.
     * Label di UI tetap cukup "passkey".
     */
    fun recordName(email: String, domain: String): String =
        "${email.trim().lowercase(Locale.ROOT)}-${domainPart(domain)}"


    /**
     * Entri aktif folder totp dengan email dan domain yang sama (tanpa peduli huruf;
     * subdomain disamakan ke domain utama, mis. myaccount.google.com = google.com).
     */
    fun findMatchingEntry(
        entries: List<PersonalDictionaryEntry>,
        email: String,
        domain: String
    ): PersonalDictionaryEntry? {
        val targetEmail = email.trim().lowercase(Locale.ROOT)
        val targetDomain = SettingsRepository.normalizeWebsiteDomain(domain)
        if (targetEmail.isEmpty() || targetDomain.isEmpty()) return null
        return entries.firstOrNull { entry ->
            val entryEmail = entry.word.substringBefore('\n').trim().lowercase(Locale.ROOT)
            val entryUsername = entry.username.trim().lowercase(Locale.ROOT)
            !entry.deleted &&
                SettingsRepository.normalizeFolderPath(entry.folder) == SettingsRepository.FOLDER_A2F &&
                (entryEmail == targetEmail || entryUsername == targetEmail) &&
                SettingsRepository.normalizeWebsiteDomain(
                    entry.word.split('\n').getOrElse(1) { "" }
                ) == targetDomain
        }
    }
}
