package runee.`fun`.keyboard.ui

// Konfigurasi tunggal aplikasi (plan/stddev/01-proyek.md §2, 06-ui.md §10):
// URL dan konstanta sejenis hanya dari objek ini, bukan literal di layar.
object Config {
    const val guideUrl = "https://runee.fun/keyboard/" // teks-teknis
}

// Alias nama berkas agar rujukan KeyboardConfig.guideUrl tetap satu sumber.
object KeyboardConfig {
    const val guideUrl = Config.guideUrl
}
