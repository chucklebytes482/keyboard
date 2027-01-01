export type FeatureCategory = 'ime' | 'screen' | 'dialog';

export interface SubComponentRef {
  id: string;
  label: string;
  kotlinName: string;
  filePath: string;
  line: number;
  testTag?: string;
  role: string;
}

export interface RelatedLogicRef {
  kotlinName: string;
  filePath: string;
  line: number;
  note: string;
}

export interface KeyboardFeatureSpec {
  id: string;
  category: FeatureCategory;
  titleId: string;
  titleEn: string;
  shortDesc: string;
  primaryFunction: string;
  filePath: string;
  line: number;
  testTags: string[];
  subComponents: SubComponentRef[];
  relatedLogic: RelatedLogicRef[];
}

export const REPO_INFO = {
  owner: 'chucklebytes482',
  repo: 'keyboard',
  branch: 'main',
  commit: '0515b09',
  packageName: 'runee.fun.keyboard',
  websiteUrl: 'https://runee.fun/keyboard/',
  sourcePrefix: 'app/src/main/java/runee/fun/keyboard/',
} as const;

export const KEYBOARD_FEATURES: KeyboardFeatureSpec[] = [
  {
    "id": "ime-qwerty",
    "category": "ime",
    "titleId": "Papan Ketik QWERTY & Bilah Atas",
    "titleEn": "QWERTY Keyboard & Top Bar",
    "shortDesc": "Susunan utama papan ketik gaya HeliBoard datar tanpa kotak huruf: bilah saran, bilah alat tetap (Papan Klip, Pengaturan, Melayang), tinggi tubuh terkunci tetap (0 px loncatan), baris bawah ringkas ala Gboard dengan pil spasi berbingkai tipis dan tombol titik tekan-lama, huruf besar ala HeliBoard (30sp), sorotan tekan dipertajam yang hanya muncul sesaat (tombol transparan saat diam, tanpa kotak permanen), efek getar ringan, serta hitbox tanpa celah mati. Keadaan Shift OFF, SHIFTED, lalu CAPS_LOCK hanya lewat ketuk ganda cepat; label Enter kontekstual mengikuti aksi editor (Cari, Kirim, Lanjut, Selesai, Buka, atau ↵).",
    "primaryFunction": "KeyboardView",
    "filePath": "ime/KeyboardView.kt",
    "line": 594,
    "testTags": [
      "suggestion_strip_slot",
      "ime_fixed_toolbar",
      "ime_settings_button",
      "keyboard_body_container",
      "key_shift",
      "key_backspace",
      "key_.",
      "key_enter"
    ],
    "subComponents": [
      {
        "id": "top-bar",
        "label": "Bilah Saran & Alat Atas",
        "kotlinName": "TopUtilityAndSuggestionBar",
        "filePath": "ime/KeyboardView.kt",
        "line": 1016,
        "testTag": "suggestion_strip_slot",
        "role": "Menampung slot saran 3 kolom (latar strip surface), chip A2F, banner status klip, dan bilah ikon tetap di sisi kanan; chevron petunjuk geser transparan beranimasi di tepi pager saat item lebih dari 3."
      },
      {
        "id": "fixed-toolbar",
        "label": "Bilah Ikon Tetap (Pengaturan, Papan Klip, Melayang)",
        "kotlinName": "FixedToolbarIconRow",
        "filePath": "ime/KeyboardView.kt",
        "line": 1154,
        "testTag": "ime_fixed_toolbar",
        "role": "Tiga tombol cepat berurutan: Pengaturan (ime_settings_button), Papan Klip (ime_clipboard_button), dan Mode Melayang (ime_floating_mode_toggle)."
      },
      {
        "id": "qwerty-grid",
        "label": "Baris Huruf QWERTY & Shift",
        "kotlinName": "QwertyLetterRows",
        "filePath": "ime/KeyboardView.kt",
        "line": 2425,
        "testTag": "key_q",
        "role": "Permukaan datar tanpa pembatas/kotak tombol di dalam KeyboardGridContainer bertinggi tetap, huruf tegas ala HeliBoard 30sp normal / 23sp melayang (simbol 26sp/20sp), tombol transparan saat diam dengan Clean Tonal terang (chip #E4E4E9, tekan #D1D1D6 di atas papan #F2F2F7, gelap #4A515E), baris 3 simetris kiri–kanan (Shift & Hapus 1.45f, huruf z–m 1.0f), hitbox tanpa celah mati (batas geser 112dp), efek getar ringan."
      },
      {
        "id": "backspace-key",
        "label": "Tombol Hapus Tahan-Ulang",
        "kotlinName": "BackspaceKey",
        "filePath": "ime/KeyboardView.kt",
        "line": 3472,
        "testTag": "key_backspace",
        "role": "Ikon 24dp datar tanpa kotak saat diam; menghapus satu code point per ketuk atau terus-menerus saat ditahan dengan efek getar ringan."
      },
      {
        "id": "bottom-row",
        "label": "Baris Bawah (?123, Ctrl, Spasi, Titik, Enter)",
        "kotlinName": "BottomNavigationRow",
        "filePath": "ime/KeyboardView.kt",
        "line": 2794,
        "testTag": "key_enter",
        "role": "Tetap terpasang saat beralih ke simbol agar kursor stabil; tinggi ringkas ala Gboard (bottomRowHeightDp = 44dp). Proporsi (spasi diperlebar, tombol lain dipangkas ~10%): ?123/ABC (1.5642), Ctrl (1.18665), Spasi (4.4725), Titik + popup tekan-lama (1.18665), Enter tinta aksen tanpa kotak (1.44); Spasi berbentuk pil inset berbingkai tipis (keyBg, garis outline alpha 0.7) yang terisi sorotan tekan saat ditekan; tombol lain transparan saat diam, sorotan dipertajam hanya sesaat saat ditekan, Ctrl/Shift aktif tonal tipis tanpa bingkai."
      },
      {
        "id": "shift-enter",
        "label": "Keadaan Shift & Label Enter Kontekstual",
        "kotlinName": "QwertyLetterRows",
        "filePath": "ime/KeyboardView.kt",
        "line": 2570,
        "role": "Ikon Shift berubah menurut OFF/SHIFTED/CAPS_LOCK; Enter menampilkan label aksi editor.",
        "testTag": "key_shift"
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "KeyboardController.onCharacterTap",
        "filePath": "ime/KeyboardController.kt",
        "line": 506,
        "note": "Menangani ketikan huruf, pelepasan Shift otomatis, dan intersepsi kombinasi Ctrl."
      },
      {
        "kotlinName": "KeyboardController.onShiftTap",
        "filePath": "ime/KeyboardController.kt",
        "line": 476,
        "note": "Siklus ShiftState: OFF → ONCE → CAPS_LOCK."
      },
      {
        "kotlinName": "KeyPointersTracker.handleDown",
        "filePath": "ime/KeyboardView.kt",
        "line": 329,
        "note": "Pelacakan multi-sentuh dengan findSlotAt tanpa celah mati serta toleransi geser 112dp."
      },
      {
        "kotlinName": "readFallbackSystemBarInsets",
        "filePath": "ime/KeyboardView.kt",
        "line": 562,
        "note": "Menggabungkan inset bilah navigasi sistem dari WindowInsets ignoringVisibility dan WindowMetrics agar baris bawah papan ketik tidak tertindih tombol navigasi sistem."
      },
      {
        "kotlinName": "KeyboardImeService.onStartInputView",
        "filePath": "ime/KeyboardImeService.kt",
        "line": 329,
        "note": "Konfigurasi editor, EnterActionType, dan penyegaran kamus saat keyboard muncul."
      },
      {
        "kotlinName": "KeyboardController.onShiftTap",
        "filePath": "ime/KeyboardController.kt",
        "line": 582,
        "note": "Mengatur Shift sekali dan caps lock lewat ketuk ganda cepat."
      }
    ]
  },
  {
    "id": "ime-period-popup",
    "category": "ime",
    "titleId": "Popup Tekan Lama Titik (2×6 Ringkas)",
    "titleEn": "Period Long-Press 2×6 Compact Popup",
    "shortDesc": "Tekan lama tombol titik \".\" membuka overlay ringkas 2×6 (6 emoji wajah/tangan: 😀 😂 😊 😭 👍 👎; baris 2: pasangan kursor-tengah () \"\" <> dan ! , ? dengan koma \",\" terkunci di baris 1 kolom 4).",
    "primaryFunction": "PeriodLongPressPopupOverlay",
    "filePath": "ime/KeyboardView.kt",
    "line": 3340,
    "testTags": [
      "key_.",
      "period_longpress_popup",
      "period_popup_cell_1_4",
      "keyboard_body_container"
    ],
    "subComponents": [
      {
        "id": "period-popup-overlay",
        "label": "Overlay Popup 2×6 Ringkas",
        "kotlinName": "PeriodLongPressPopupOverlay",
        "filePath": "ime/KeyboardView.kt",
        "line": 3340,
        "testTag": "period_longpress_popup",
        "role": "Dirender langsung di dalam keyboard_body_container (tanpa PopupWindow/fokus) dengan sudut 24dp, latar redup di belakang, sorotan lingkaran aksen, menutupi baris 2–3 di sisi kanan dengan koma \",\" terkunci di (1, 4)."
      },
      {
        "id": "period-key",
        "label": "Tombol Titik & Gestur Tekan-Lama-Geser",
        "kotlinName": "PeriodPopupKey",
        "filePath": "ime/KeyboardView.kt",
        "line": 3168,
        "testTag": "key_.",
        "role": "Ketuk menyisipkan \".\", tekan lama membuka popup dengan jangkar default koma \",\", lalu geser jari untuk memilih simbol dan lepas untuk menyisipkan."
      },
      {
        "id": "period-body-lock",
        "label": "Wadah Tubuh Bertinggi Terkunci (0 px Resize)",
        "kotlinName": "KeyboardBodyContent / KeyboardGridContainer",
        "filePath": "ime/KeyboardView.kt",
        "line": 952,
        "testTag": "keyboard_body_container",
        "role": "Mengunci satu bodyHeightDp agar popup titik dan perpindahan panel simbol tidak mengubah tinggi jendela IME di editor web."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "DEFAULT_PERIOD_POPUP_GRID",
        "filePath": "ime/KeyboardView.kt",
        "line": 3308,
        "note": "Menyusun grid ringkas 2×6 (6 emoji wajah/tangan: 😀 😂 😊 😭 👍 👎; baris 2: () \"\" <> ! , ?) dengan koma \",\" terkunci di (1, 4)."
      },
      {
        "kotlinName": "resolvePeriodPopupCell",
        "filePath": "ime/KeyboardView.kt",
        "line": 3326,
        "note": "Memetakan posisi jari saat geser pada popup 2×6 atau membatalkan bila keluar jauh dari area popup."
      },
      {
        "kotlinName": "KeyboardLayoutMetrics.bottomRowHeightDp",
        "filePath": "ime/KeyboardLayoutMetrics.kt",
        "line": 24,
        "note": "Menghitung tinggi baris spasi ringkas ala Gboard (44dp docked, -4dp dari baris huruf) tanpa padding bawah berlebih."
      }
    ]
  },
  {
    "id": "ime-symbols",
    "category": "ime",
    "titleId": "Panel Simbol 3 Halaman (81)",
    "titleEn": "3-Page Click-Switch Symbols (81)",
    "shortDesc": "3 halaman simbol (81 unik, 10+10+7 per halaman seperti Gboard) dengan tombol tetap =\\< (1/3–3/3) di kiri bawah untuk beralih cepat sekali klik dan tombol Hapus (⌫) di kanan bawah sejajar QWERTY: H1 angka & tanda baca (koma/emoji/pasangan lewat tahan .), H2 alat CLI & token dev, H3 mata uang/matematika dasar/pecahan/pangkat. Titik petunjuk tekan lama, tombol alat berchip tonal, pasangan khusus untuk 0, $, dan /, serta halaman kembali ke pertama saat panel ditinggalkan.",
    "primaryFunction": "SymbolsPagerPanel",
    "filePath": "ime/KeyboardView.kt",
    "line": 2745,
    "testTags": [
      "symbols_panel",
      "key_symbols",
      "key_backspace",
      "symbol_page_switch"
    ],
    "subComponents": [
      {
        "id": "symbols-pager",
        "label": "3 Halaman Simbol 10+10+7 + Tombol =\\< & Hapus (81 Simbol)",
        "kotlinName": "SYMBOLS_PAGES / SymbolsPagerPanel",
        "filePath": "ime/KeyboardView.kt",
        "line": 2362,
        "testTag": "symbols_panel",
        "role": "Beralih instan 1/3–3/3 lewat tombol tetap =\\< (kiri bawah) dan Hapus tetap (kanan bawah sejajar QWERTY); H1 angka & tanda baca (koma/emoji/pasangan di tahan titik); H2 alat CLI (Esc/Tab/↓/↑/Home/End/Del) & token dev; H3 mata uang, tipografi, matematika dasar (× ÷ √ π ± ≠ ≤ ≥ ∞), pecahan/pangkat & ceklist; tahan simbol pembuka untuk pasangan kursor tengah dan tahan 0–9 untuk format 1. – 9."
      },
      {
        "id": "symbols-key",
        "label": "Tombol Simbol Non-Fokus (Stabilitas Kursor)",
        "kotlinName": "SymbolPagerKey",
        "filePath": "ime/KeyboardView.kt",
        "line": 2966,
        "role": "Memakai pointerInput (detectTapGestures dengan onTap & onLongPress) + semantics tanpa Modifier.clickable/FocusableNode agar editor web tidak mereset kursor."
      },
      {
        "id": "symbols-abc",
        "label": "Tombol ?123 / ABC (Toggle 2 Klik)",
        "kotlinName": "BottomNavigationRow (key_symbols)",
        "filePath": "ime/KeyboardView.kt",
        "line": 2844,
        "testTag": "key_symbols",
        "role": "Klik ?123 untuk membuka panel simbol (tetap terbuka setelah memilih simbol atau Spasi); klik ABC untuk kembali ke QWERTY."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "KeyboardController.onSymbolsButtonTap",
        "filePath": "ime/KeyboardController.kt",
        "line": 461,
        "note": "Toggle 2 klik tombol ?123 ↔ ABC antara QWERTY dan panel simbol tanpa mode lock."
      },
      {
        "kotlinName": "KeyboardController.setPage",
        "filePath": "ime/KeyboardController.kt",
        "line": 451,
        "note": "Berpindah antara KeyboardPage.QWERTY dan KeyboardPage.SYMBOLS_1 di dalam satu wadah bertinggi tetap."
      },
      {
        "kotlinName": "KeyboardImeService.disableFocusRecursively",
        "filePath": "ime/KeyboardImeService.kt",
        "line": 466,
        "note": "Menonaktifkan fokus pada ComposeView dan seluruh anak dinamisnya agar kursor Chrome/AI Studio tidak meloncat."
      }
    ]
  },
  {
    "id": "ime-ctrl",
    "category": "ime",
    "titleId": "Tombol Ctrl & Pintasan A/C/X/V/S",
    "titleEn": "Ctrl Key & A/C/X/V/S Combos",
    "shortDesc": "Tombol Ctrl satu-ketuk (armed) di baris bawah untuk Pilih Semua (A), Salin (C), Potong (X), Tempel (V), dan Simpan (S) lalu mati otomatis. Keadaan aktif hanya isian sorotan dan teks aksen tanpa tepi tebal; ketukan Shift saat Ctrl aktif dialihkan menjadi huruf A.",
    "primaryFunction": "CtrlKey",
    "filePath": "ime/KeyboardView.kt",
    "line": 3212,
    "testTags": [
      "key_ctrl"
    ],
    "subComponents": [
      {
        "id": "ctrl-button",
        "label": "Tombol Ctrl (OFF / ARMED)",
        "kotlinName": "CtrlKey",
        "filePath": "ime/KeyboardView.kt",
        "line": 2946,
        "testTag": "key_ctrl",
        "role": "Datar transparan saat OFF, dan menyorot warna aksen + tepi 1.5dp saat CtrlState.ARMED. Ketuk ulang untuk menonaktifkan seketika."
      },
      {
        "id": "ctrl-combo-keys",
        "label": "Tombol A, C, X, V, S Saat Ctrl Aktif",
        "kotlinName": "KeyboardController.onCharacterTap",
        "filePath": "ime/KeyboardController.kt",
        "line": 506,
        "testTag": "key_a",
        "role": "Memicu onCtrlSelectAll, onCtrlCopy, onCtrlCut, onCtrlPaste, atau onCtrlSave lalu mereset Ctrl ke OFF."
      },
      {
        "id": "ctrl-status-banner",
        "label": "Banner Status Papan Klip / Galat Ctrl",
        "kotlinName": "TopUtilityAndSuggestionBar (clipboard_status_banner)",
        "filePath": "ime/KeyboardView.kt",
        "line": 1078,
        "testTag": "clipboard_status_banner",
        "role": "Menampilkan umpan balik singkat bila kombinasi Ctrl+A/C/X/V/S gagal dikirim."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "KeyboardController.onCtrlTap",
        "filePath": "ime/KeyboardController.kt",
        "line": 496,
        "note": "Mengaktifkan atau membatalkan CtrlState.ARMED."
      },
      {
        "kotlinName": "InputConnectionImeTarget.sendCtrlKey",
        "filePath": "ime/KeyboardImeService.kt",
        "line": 849,
        "note": "Fallback pengiriman event tombol keras Ctrl+key ke editor Android."
      },
      {
        "kotlinName": "InputConnectionImeTarget.selectAll / copy / cut / paste / save",
        "filePath": "ime/KeyboardImeService.kt",
        "line": 857,
        "note": "Eksekusi aksi seleksi, salin, potong, tempel, dan simpan (Ctrl+S) pada InputConnection aktif."
      }
    ]
  },
  {
    "id": "ime-spacebar",
    "category": "ime",
    "titleId": "Trackpad Spasi",
    "titleEn": "Spacebar Trackpad",
    "shortDesc": "Geser tombol Spasi kiri/kanan untuk menggerakkan kursor per langkah; ketuk menyisipkan spasi biasa dan tahan lama membuka pemilih metode input.",
    "primaryFunction": "SpacebarTrackpadKey",
    "filePath": "ime/KeyboardView.kt",
    "line": 3599,
    "testTags": [
      "key_spacebar"
    ],
    "subComponents": [
      {
        "id": "spacebar-key",
        "label": "Area Geser & Ketuk Spasi",
        "kotlinName": "SpacebarTrackpadKey",
        "filePath": "ime/KeyboardView.kt",
        "line": 3599,
        "testTag": "key_spacebar",
        "role": "Ketuk = onSpaceTap, geser horizontal = onSpacebarTrackpadStep (getar halus tiap langkah), tahan lama = pemilih IME sistem."
      },
      {
        "id": "trackpad-math",
        "label": "Kalkulasi Langkah Geser Trackpad",
        "kotlinName": "takeTrackpadStep",
        "filePath": "ime/TrackpadStep.kt",
        "line": 11,
        "role": "Mengonversi jarak seret horizontal (px) menjadi langkah perpindahan kursor diskrit."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "KeyboardController.onSpaceTap",
        "filePath": "ime/KeyboardController.kt",
        "line": 635,
        "note": "Menangani ketukan spasi biasa tanpa menutup panel simbol."
      },
      {
        "kotlinName": "KeyboardController.onSpacebarTrackpadStep",
        "filePath": "ime/KeyboardController.kt",
        "line": 842,
        "note": "Meneruskan perpindahan kursor kiri/kanan ke target editor."
      },
      {
        "kotlinName": "InputConnectionImeTarget.moveCursor",
        "filePath": "ime/KeyboardImeService.kt",
        "line": 779,
        "note": "Pelacakan seleksi standar HeliBoard memakai teks sekitar (getTextBeforeCursor/getTextAfterCursor) agar tidak melompat di kolom teks panjang."
      }
    ]
  },
  {
    "id": "ime-suggestions",
    "category": "ime",
    "titleId": "Bilah Saran A–Z & Pintasan Kamus",
    "titleEn": "A–Z Suggestions & Shortcuts",
    "shortDesc": "Saran kata umum diurutkan A–Z tanpa batas 3 item dan disisipkan apa adanya tanpa spasi otomatis, sedangkan entri snip yang cocok, entri folder pwd, dan pelengkapan domain mfa (saat mengetik mfa+huruf a–z seperti mfag) diurutkan berdasarkan penggunaan terakhir (snip yang belum pernah dipakai tetap A–Z); bila saran lebih dari 3, bilah dapat digeser horizontal per 3 kolom dengan chevron petunjuk geser transparan beranimasi di tepi (kiri/kanan sesuai halaman) agar semuanya tampil. Sorotan khusus menandai pintasan persis tunggal; pemicu folder mencakup pwd, env, em, dan phrs diikuti huruf.",
    "primaryFunction": "SuggestionChipsRow",
    "filePath": "ime/KeyboardView.kt",
    "line": 1419,
    "testTags": [
      "suggestion_chip",
      "paged_suggestions",
      "folder_word_chip",
      "suggestion_toolbar_divider",
      "suggestion_pager_hint_prev",
      "suggestion_pager_hint_next"
    ],
    "subComponents": [
      {
        "id": "suggestion-pager",
        "label": "Pager Saran 3 Kolom",
        "kotlinName": "ThreeColumnSuggestionPager / SuggestionPagerEdgeHint",
        "filePath": "ime/KeyboardView.kt",
        "line": 1905,
        "testTag": "paged_suggestions",
        "role": "Menampilkan 3 kolom saran per halaman yang bisa digeser horizontal dengan garis pemisah kolom tipis (1dp, tinggi 54%, alpha 0.7); bila lebih dari 1 halaman (>3 item), chevron transparan beranimasi nudge 2.5dp + alpha 0.55–0.95 (1 dtk bolak-balik) muncul di tepi: suggestion_pager_hint_prev hanya bila ada halaman sebelumnya, suggestion_pager_hint_next hanya bila ada halaman berikutnya, tanpa mengganggu sentuhan."
      },
      {
        "id": "suggestion-chip",
        "label": "Chip Saran & Pemformatan 3 Baris (~40 Karakter)",
        "kotlinName": "SuggestionChipsRow / suggestionChipLines",
        "filePath": "ime/KeyboardView.kt",
        "line": 1292,
        "testTag": "suggestion_chip",
        "role": "Menampilkan semua saran terurut A–Z (≤3 kolom dalam baris statis, >3 kolom dalam ThreeColumnSuggestionPager yang dapat digeser per 3 kolom); ≤10 karakter 1 baris; 11–28 karakter 2 baris; 29–42 karakter 3 baris utuh (~40 karakter); >42 karakter 2 baris awal + \"…\" + ekor baris 3; pwd \"…\" + 3 akhir; env hanya 5 karakter awal; pintasan mfa memicu saran A2F."
      },
      {
        "id": "folder-words-row",
        "label": "Baris Saran Folder (pwd / env / phrs)",
        "kotlinName": "FolderWordsRow",
        "filePath": "ime/KeyboardView.kt",
        "line": 2080,
        "testTag": "folder_word_chip",
        "role": "Daftar entri dari folder yang dipicu lewat kata kunci pintasan (mis. pwda, env/enva) dalam pager 3 kolom yang sama, lengkap dengan chevron petunjuk geser saat lebih dari 3 entri."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "DictionaryEngine.getSuggestions",
        "filePath": "data/DictionaryEngine.kt",
        "line": 727,
        "note": "Mencocokkan pintasan dan prefiks ≥3 karakter (termasuk pintasan manual pada folder biasa maupun env dan domain mfa saat mengetik mfa+a–z), mengurutkan pelengkapan domain berdasar penggunaan terakhir dan saran lain A–Z tanpa spasi otomatis."
      },
      {
        "kotlinName": "DictionaryEngine.findPagedShortcutChoices",
        "filePath": "data/DictionaryEngine.kt",
        "line": 415,
        "note": "Menangani entri pwd berurutan penggunaan terakhir serta pemicu folder env/enva (5 karakter awal di bilah, sisipan utuh)."
      },
      {
        "kotlinName": "InputConnectionImeTarget.replaceWordBeforeCursor",
        "filePath": "ime/KeyboardImeService.kt",
        "line": 683,
        "note": "Mengganti kata sebelum kursor dalam batch edit aman tanpa garis bawah composing."
      }
    ]
  },
  {
    "id": "ime-a2f",
    "category": "ime",
    "titleId": "Chip OTP A2F Live (TOTP)",
    "titleEn": "Live A2F TOTP Suggestion Chips",
    "shortDesc": "Ketik mfag (mfa + huruf awal domain a–z) untuk memilih pintasan domain mfa (mis. mfagoogle) atau ketik mfagooglea untuk langsung memunculkan pager 3 kolom berisi kode 6 digit TOTP live dan alamat email terurut abjad. Dekripsi dilakukan lazy per halaman aktif (halaman lain tampil \"••••••\" sampai digeser).",
    "primaryFunction": "A2fChipsRow",
    "filePath": "ime/KeyboardView.kt",
    "line": 2248,
    "testTags": [
      "a2f_chip",
      "suggestion_pager_hint_prev",
      "suggestion_pager_hint_next"
    ],
    "subComponents": [
      {
        "id": "a2f-chip-row",
        "label": "Pager 3 Kolom Kode OTP A2F",
        "kotlinName": "A2fChipsRow",
        "filePath": "ime/KeyboardView.kt",
        "line": 2121,
        "testTag": "a2f_chip",
        "role": "Menampilkan kode 6 digit live di atas dan alamat email di bawah dalam ThreeColumnSuggestionPager dengan chevron petunjuk geser tepi saat lebih dari 3 chip (diperbarui otomatis tiap 30 detik); dekripsi lazy per halaman aktif & halaman sebelah saat digeser (\"••••••\" sebelum dimuat); ketuk kolom untuk menyisipkan kode."
      },
      {
        "id": "a2f-chip-model",
        "label": "Model Chip & Pembaruan Detik (Lazy per Halaman)",
        "kotlinName": "KeyboardController.buildA2fChips / onA2fPagesVisible / refreshA2fCode",
        "filePath": "ime/KeyboardController.kt",
        "line": 1198,
        "role": "Mendekripsi seed lewat SecretVault secara lazy per halaman aktif/sebelah melalui onA2fPagesVisible dan memperbarui kode TOTP secara berkala setiap pergantian periode."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "TotpGenerator.currentCodeFromBase32",
        "filePath": "data/TotpGenerator.kt",
        "line": 68,
        "note": "Menghitung kode TOTP 6 digit dari secret Base32 standar RFC 6238."
      },
      {
        "kotlinName": "DictionaryEngine.findA2fEntries",
        "filePath": "data/DictionaryEngine.kt",
        "line": 279,
        "note": "Mencocokkan pintasan mfa + domain situs + huruf pertama email lalu mengurutkannya sesuai abjad email."
      },
      {
        "kotlinName": "KeyboardController.onA2fChipTap",
        "filePath": "ime/KeyboardController.kt",
        "line": 802,
        "note": "Mengganti pintasan dengan kode 6 digit tanpa spasi tambahan."
      }
    ]
  },
  {
    "id": "ime-clipboard",
    "category": "ime",
    "titleId": "Panel Papan Klip Memori & Simpan ke Snip",
    "titleEn": "In-Memory Clipboard Panel & Move to Snip",
    "shortDesc": "Menampilkan klip teks tersalin sementara di memori proses keyboard (kedaluwarsa otomatis 1 jam) dengan tombol cepat petir untuk memindahkan klip langsung ke folder snip. Keadaan kosong dan riwayat nonaktif mempunyai pesan sendiri; panel menutup otomatis setelah tempel.",
    "primaryFunction": "ClipboardPanel",
    "filePath": "ime/KeyboardView.kt",
    "line": 4021,
    "testTags": [
      "clipboard_grid",
      "clipboard_item_<id>",
      "clipboard_move_to_snip_<id>",
      "ime_clipboard_button"
    ],
    "subComponents": [
      {
        "id": "clipboard-toggle",
        "label": "Tombol Papan Klip di Bilah Atas",
        "kotlinName": "FixedToolbarIconRow (ime_clipboard_button)",
        "filePath": "ime/KeyboardView.kt",
        "line": 1175,
        "testTag": "ime_clipboard_button",
        "role": "Membuka atau menutup UtilityPanel.CLIPBOARD pada area grid keyboard."
      },
      {
        "id": "clipboard-grid",
        "label": "Grid Ubin Klip Tersalin",
        "kotlinName": "ClipboardPanel",
        "filePath": "ime/KeyboardView.kt",
        "line": 3750,
        "testTag": "clipboard_grid",
        "role": "Menampilkan pratinjau teks & jumlah karakter (>200). Ketuk ubin untuk menempelkan teks penuh (mendukung tempel bertahap)."
      },
      {
        "id": "clipboard-move-snip",
        "label": "Tombol Pindah Cepat ke Folder Snip",
        "kotlinName": "ClipboardPanel (clipboard_move_to_snip_<id>)",
        "filePath": "ime/KeyboardView.kt",
        "line": 3843,
        "testTag": "clipboard_move_to_snip_<id>",
        "role": "Ikon petir (Bolt) di pojok kanan bawah ubin klip untuk menyimpan teks klip langsung ke folder snip kamus."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "InMemoryClipboardBackingStore.saveClipboardText",
        "filePath": "data/ClipboardStorage.kt",
        "line": 196,
        "note": "Menyimpan klip di RAM, mencegah duplikat berurutan, dan membersihkan entri >1 jam."
      },
      {
        "kotlinName": "SettingsRepository.moveClipboardItemToSnip",
        "filePath": "data/SettingsRepository.kt",
        "line": 1784,
        "note": "Memindahkan teks klip dari papan klip memori menjadi entri permanen di folder snip."
      },
      {
        "kotlinName": "TextChunker.splitForChunkedPaste",
        "filePath": "data/ClipboardStorage.kt",
        "line": 79,
        "note": "Memecah teks sangat panjang pada batas code point aman agar tempel tidak terpotong."
      },
      {
        "kotlinName": "KeyboardController.pasteText",
        "filePath": "ime/KeyboardController.kt",
        "line": 896,
        "note": "Menyisipkan isi klip penuh lalu membersihkan konteks saran pasca-tempel."
      }
    ]
  },
  {
    "id": "ime-floating",
    "category": "ime",
    "titleId": "Mode Keyboard Melayang (Floating)",
    "titleEn": "Floating Draggable Keyboard",
    "shortDesc": "Memperkecil lebar keyboard menjadi jendela melayang dengan pegangan geser di bagian bawah agar bisa dipindah bebas di layar. Lebar tetap 70% sisi pendek layar tanpa ubah ukuran; posisi ternormalisasi diingat dan pegangan berupa pil dengan ikon titik enam.",
    "primaryFunction": "KeyboardInnerContent",
    "filePath": "ime/KeyboardView.kt",
    "line": 693,
    "testTags": [
      "floating_keyboard_container",
      "floating_drag_handle",
      "ime_floating_mode_toggle"
    ],
    "subComponents": [
      {
        "id": "floating-container",
        "label": "Wadah Keyboard Melayang",
        "kotlinName": "KeyboardInnerContent (floating_keyboard_container)",
        "filePath": "ime/KeyboardView.kt",
        "line": 858,
        "testTag": "floating_keyboard_container",
        "role": "Memperkecil ukuran tombol, gap (2.5dp), dan font (23sp huruf / 20sp simbol) datar tanpa kotak agar nyaman diketik satu tangan."
      },
      {
        "id": "floating-drag-handle",
        "label": "Pegangan Geser (Drag Handle)",
        "kotlinName": "KeyboardInnerContent (floating_drag_handle)",
        "filePath": "ime/KeyboardView.kt",
        "line": 922,
        "testTag": "floating_drag_handle",
        "role": "Ikon DragHandle untuk menggeser koordinat X/Y keyboard mengambang secara bebas."
      },
      {
        "id": "floating-toggle",
        "label": "Tombol Mode Melayang",
        "kotlinName": "FixedToolbarIconRow (ime_floating_mode_toggle)",
        "filePath": "ime/KeyboardView.kt",
        "line": 1199,
        "testTag": "ime_floating_mode_toggle",
        "role": "Mengaktifkan atau mengembalikan keyboard ke lebar penuh (docked)."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "KeyboardLayoutMetrics.floatingWidthPx",
        "filePath": "ime/KeyboardLayoutMetrics.kt",
        "line": 45,
        "note": "Menghitung lebar dan tinggi papan ketik dalam mode melayang vs docked."
      },
      {
        "kotlinName": "KeyboardImeService.onComputeInsets",
        "filePath": "ime/KeyboardImeService.kt",
        "line": 406,
        "note": "Mengatur touchableRegion agar area layar di luar keyboard melayang tetap bisa disentuh."
      }
    ]
  },
  {
    "id": "screen-settings",
    "category": "screen",
    "titleId": "Layar Setelan Utama",
    "titleEn": "Main Settings Screen",
    "shortDesc": "Layar beranda aplikasi berisi 8 blok berurutan: Cadangan Perangkat, Web Panduan, Status Aktivasi IME, Kolom Uji Ketik, Kamus Pribadi, Allowlist Passkey, dan Lisensi Sumber Terbuka. Blok ketujuh adalah AI Teks untuk API key Gemini dan blok kedelapan lisensi sumber terbuka.",
    "primaryFunction": "SettingsScreen",
    "filePath": "ui/screens/SettingsScreen.kt",
    "line": 76,
    "testTags": [
      "settings_list",
      "open_device_backup_sheet_button",
      "home_guide_card",
      "enable_ime_button",
      "select_ime_button",
      "settings_typing_field",
      "open_dictionary_menu_button",
      "open_passkey_allowlist_button",
      "settings_licenses_row"
    ],
    "subComponents": [
      {
        "id": "row-backup",
        "label": "1. Baris Cadangan Perangkat",
        "kotlinName": "SettingsScreen (open_device_backup_sheet_button)",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 118,
        "testTag": "open_device_backup_sheet_button",
        "role": "Membuka ModalBottomSheet DeviceBackupSheetContent untuk sinkron cadangan OpenPGP (.pgp)."
      },
      {
        "id": "row-guide",
        "label": "2. Baris Web Panduan (runee.fun)",
        "kotlinName": "SettingsScreen (home_guide_card)",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 138,
        "testTag": "home_guide_card",
        "role": "Membuka Config.guideUrl (https://runee.fun/keyboard/) di browser dengan ikon tautan luar."
      },
      {
        "id": "section-ime-status",
        "label": "3. Seksi Status Aktivasi Keyboard",
        "kotlinName": "ImeStatusSection",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 305,
        "testTag": "enable_ime_button",
        "role": "Menampilkan status ACTIVE_DEFAULT (hijau), ENABLED_NOT_DEFAULT (kuning), atau DISABLED (merah) + tombol Aktifkan & Pilih."
      },
      {
        "id": "typing-field",
        "label": "4. Kolom Uji Ketik",
        "kotlinName": "SettingsScreen (settings_typing_field)",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 186,
        "testTag": "settings_typing_field",
        "role": "OutlinedTextField 3–6 baris untuk langsung mencoba mengetik dengan Keyboard tanpa keluar aplikasi."
      },
      {
        "id": "row-dictionary",
        "label": "5. Baris Menu Kamus Pribadi",
        "kotlinName": "SettingsScreen (open_dictionary_menu_button)",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 202,
        "testTag": "open_dictionary_menu_button",
        "role": "Menampilkan jumlah kata aktif & pintasan, lalu membuka rute ROUTE_DICTIONARY."
      },
      {
        "id": "row-allowlist",
        "label": "6. Baris Allowlist Passkey",
        "kotlinName": "SettingsScreen (open_passkey_allowlist_button)",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 219,
        "testTag": "open_passkey_allowlist_button",
        "role": "Menampilkan jumlah entri bawaan + kustom, lalu membuka rute ROUTE_PASSKEY_ALLOWLIST untuk mengelola browser tepercaya passkey."
      },
      {
        "id": "row-licenses",
        "label": "7. Baris Lisensi Sumber Terbuka",
        "kotlinName": "SettingsScreen (settings_licenses_row)",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 231,
        "testTag": "settings_licenses_row",
        "role": "Atribusi Geist (OFL-1.1) dan Phosphor Icons (MIT) di bagian bawah Setelan."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "MainViewModel.refreshImeStatus",
        "filePath": "ui/MainViewModel.kt",
        "line": 106,
        "note": "Mengecek InputMethodManager apakah Keyboard sudah aktif dan menjadi IME default."
      },
      {
        "kotlinName": "Config.guideUrl",
        "filePath": "ui/KeyboardConfig.kt",
        "line": 6,
        "note": "Konstanta URL halaman panduan di runee.fun/keyboard/."
      }
    ]
  },
  {
    "id": "screen-dictionary",
    "category": "screen",
    "titleId": "Manajer Kamus Pribadi",
    "titleEn": "Personal Dictionary Manager",
    "shortDesc": "File manager kamus dengan grid ubin folder besar (6 folder utama snip, mfa, pwd, env, phrs, tmp mengisi sekitar 70% layar), subfolder pwd/snip, urutan terbaru-dulu di snip/env, pencarian, mode pilih tekan-lama, dan TOTP live ketuk-salin. Grid frasa phrs dua kolom ubin datar; keadaan kosong kamus, folder, dan tanpa hasil menyediakan pembersihan pencarian; sintaks pencarian mendukung shortcut:/pintasan:, note:/catatan:, dan has:email/note/shortcut.",
    "primaryFunction": "DictionaryScreen",
    "filePath": "ui/screens/DictionaryScreen.kt",
    "line": 94,
    "testTags": [
      "dictionary_search_input",
      "dictionary_search_results",
      "dictionary_search_clear_button",
      "clear_dictionary_search_button",
      "dictionary_list",
      "breadcrumb_root",
      "breadcrumb_trash_parent",
      "exit_selection_button",
      "select_all_items_button",
      "restore_selected_button",
      "move_selected_button",
      "delete_selected_button",
      "folder_rename_<name>",
      "totp_passkey_badge_<id>",
      "folder_breadcrumb_bar",
      "selection_action_bar",
      "add_folder_button",
      "add_generator_button",
      "add_subfolder_button",
      "add_dictionary_button",
      "folder_item_<name>",
      "dictionary_item_<id>",
      "pwd_copy_button_<id>",
      "a2f_code_text"
    ],
    "subComponents": [
      {
        "id": "dict-search",
        "label": "Kolom Pencarian Kamus",
        "kotlinName": "DictionaryScreen (dictionary_search_input) / DictionarySearch.parse",
        "filePath": "ui/screens/DictionaryScreen.kt",
        "line": 445,
        "testTag": "dictionary_search_input",
        "role": "Pencarian sesuai posisi tanpa chip pintasan (chip dihapus): placeholder petunjuk sintaks (Cari… coba folder:mfa has:totp), di root mencari semua folder (termasuk pintasan otomatis mfa+domain+huruf, pwd+huruf, phrs+huruf, env+huruf, em+huruf), di folder tertentu menyaring folder itu saja; mendukung sintaks folder:, email:, domain:/situs:, user:/pengguna:, has:totp/passkey/password, jenis: (beberapa pintasan = AND, nilai boleh dikutip); jumlah hasil tampil (dictionary_search_results), tombol X di kolom cari (clear_dictionary_search_button), dan tombol Bersihkan pencarian (dictionary_search_clear_button) muncul pada keadaan kosong."
      },
      {
        "id": "dict-breadcrumb",
        "label": "Bilah Breadcrumb Folder",
        "kotlinName": "FolderBreadcrumbBar",
        "filePath": "ui/screens/DictionaryScreen.kt",
        "line": 959,
        "testTag": "folder_breadcrumb_bar",
        "role": "Menunjukkan jalur navigasi (Folder utama > pwd > kerja, atau tmp > subfolder asal)."
      },
      {
        "id": "dict-actions",
        "label": "Baris Ikon Aksi Folder (+Folder, Generator, Subfolder, +Kata)",
        "kotlinName": "DictionaryScreen (add_*_button)",
        "filePath": "ui/screens/DictionaryScreen.kt",
        "line": 546,
        "testTag": "add_dictionary_button",
        "role": "Menyesuaikan konteks folder: Generator acak di pwd sekali klik tanpa popup (langsung membuat subfolder permanen berurutan 12, 24 dan otomatis sembunyi bila keduanya lengkap 26 huruf), Subfolder hanya di pwd/snip, tombol + manual tetap aktif."
      },
      {
        "id": "dict-selection",
        "label": "Bilah Aksi Mode Seleksi (Pulihkan, Pindah, Hapus)",
        "kotlinName": "SelectionActionBar",
        "filePath": "ui/screens/DictionaryScreen.kt",
        "line": 1050,
        "testTag": "selection_action_bar",
        "role": "Muncul saat tekan-lama item: Pilih Semua, Pulihkan (di tmp), Pindah ke subfolder (di pwd/snip, kecuali subfolder permanen generator), dan Hapus."
      },
      {
        "id": "dict-folder-grid",
        "label": "Grid Ubin Folder & Subfolder",
        "kotlinName": "FolderTile",
        "filePath": "ui/screens/DictionaryScreen.kt",
        "line": 1162,
        "testTag": "folder_item_<name>",
        "role": "Grid ubin borderless surfaceVariant radius 10dp (2 kolom ponsel, 3 kolom lebar), susunan vertikal: ikon Phosphor di atas, nama folder selebar ubin (maks 2 baris ellipsis), jumlah kata di bawahnya, pensil ganti-nama kecil di sudut atas (folder_rename_<name>). Tinggi ubin root dipaskan agar grid mengisi sekitar 70% layar dan menyisakan sekitar 30% bawah kosong untuk ~6 folder root; ubin subfolder ringkas 132dp ikon 40dp. Folder lebih banyak tetap bisa digulir. Ikon khusus per folder (Lightning, Shield, Lock, Code untuk env, Bookmark), kartu subfolder tmp ikut grid, subfolder permanen pwd/12, pwd/24 tanpa tombol ganti nama."
      },
      {
        "id": "dict-item-row",
        "label": "Baris Entri Kamus & TOTP Live",
        "kotlinName": "DictionaryItemRow / A2fCodeDisplay",
        "filePath": "ui/screens/DictionaryScreen.kt",
        "line": 1477,
        "testTag": "dictionary_item_<id>",
        "role": "Menampilkan kata, pintasan, kode A2F live (a2f_code_text — ketuk untuk salin 6 digit otomatis dengan efek ringan tanpa ikon), ikon kotak transparan salin sandi di pojok kanan baris pwd (pwd_copy_button_<id>), dan lencana ringkas 8 karakter awalan ID passkey (totp_passkey_badge_<id>) pada entri mfa ber-passkey; mengetuk entri aktif di pwd tidak membuka popup."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "SettingsRepository.upsertDictionaryEntry",
        "filePath": "data/SettingsRepository.kt",
        "line": 309,
        "note": "Validasi aturan folder (min 7 karakter snip/pwd/env, BIP39 phrs, domain mfa, isi kata env langsung terbuka untuk diketik manual pada entri baru, sedangkan entri tersimpan awalnya terkunci dan terbuka setelah dikosongkan lewat ikon kali sedangkan kolom pintasannya tetap bisa diubah kapanpun) dan penyimpanan."
      },
      {
        "kotlinName": "SettingsRepository.generateAllLengthPasswordBatches / mergeDeviceBackup",
        "filePath": "data/SettingsRepository.kt",
        "line": 810,
        "note": "Generator sekali klik (tanpa popup) mengisi subfolder permanen pwd/12, pwd/24 berurutan 12, 24 dengan 26 sandi A–Z (pwd/8 lama tetap dapat dihapus); menyembunyikan tombol generator saat keduanya lengkap; dan mengarahkan entri pola generator saat gabung cadangan."
      },
      {
        "kotlinName": "PasswordGenerator.generateBulk / oneWord / matchedLengthOption",
        "filePath": "data/PasswordGenerator.kt",
        "line": 23,
        "note": "Menghasilkan 26 sandi (12/24 karakter): huruf kapital A–Z + konsonan kecil acak + angka + diakhiri \"!\", serta mendeteksi panjang sandi pola generator."
      },
      {
        "kotlinName": "SettingsRepository.moveToTrash / restoreFromTrash",
        "filePath": "data/SettingsRepository.kt",
        "line": 1553,
        "note": "Soft-delete ke folder tmp dengan retensi otomatis 3 hari dan pemulihan ke subfolder asal."
      }
    ]
  },
  {
    "id": "screen-passkey-allowlist",
    "category": "screen",
    "titleId": "Pengaturan Allowlist Passkey",
    "titleEn": "Passkey Allowlist Settings",
    "shortDesc": "Daftar bawaan lima entri dari empat paket browser (Chrome, Chrome Dev dengan dua sidik jari, Firefox, Firefox Nightly) dan entri kustom paket plus sidik jari sertifikat; entri kustom ikut cadangan terenkripsi passkey.pgp dengan penanda penghapusan.",
    "primaryFunction": "PasskeyAllowlistScreen",
    "filePath": "ui/screens/PasskeyAllowlistScreen.kt",
    "line": 56,
    "testTags": [
      "passkey_allowlist_list",
      "passkey_allowlist_warning",
      "passkey_allowlist_built_in_<package>",
      "passkey_allowlist_custom_<package>",
      "passkey_allowlist_package_input",
      "passkey_allowlist_fingerprint_input",
      "passkey_allowlist_add_button",
      "passkey_allowlist_delete_<package>",
      "passkey_allowlist_custom_empty",
      "passkey_allowlist_error"
    ],
    "subComponents": [
      {
        "id": "allowlist-warning",
        "label": "Peringatan Kepercayaan",
        "kotlinName": "PasskeyAllowlistScreen (passkey_allowlist_warning)",
        "filePath": "ui/screens/PasskeyAllowlistScreen.kt",
        "line": 56,
        "testTag": "passkey_allowlist_warning",
        "role": "Mengingatkan hanya aplikasi browser tepercaya yang boleh ditambah karena aplikasi terdaftar dapat meminta passkey untuk situs yang dibukanya."
      },
      {
        "id": "allowlist-built-in",
        "label": "Daftar Bawaan (Hanya Tampil)",
        "kotlinName": "AllowlistEntryRow (removable=false)",
        "filePath": "ui/screens/PasskeyAllowlistScreen.kt",
        "line": 280,
        "testTag": "passkey_allowlist_built_in_<package>",
        "role": "Baris datar 56dp berisi nama paket dan sidik jari mono yang bisa dipilih; tanpa tombol hapus."
      },
      {
        "id": "allowlist-custom",
        "label": "Daftar Kustom Pemilik",
        "kotlinName": "AllowlistEntryRow (removable=true)",
        "filePath": "ui/screens/PasskeyAllowlistScreen.kt",
        "line": 280,
        "testTag": "passkey_allowlist_custom_<package>",
        "role": "Entri kustom tersimpan di DataStore yang sama (tidak ikut cadangan perangkat), masing-masing dengan tombol hapus."
      },
      {
        "id": "allowlist-add-form",
        "label": "Formulir Tambah Aplikasi Browser",
        "kotlinName": "PasskeyAllowlistScreen (passkey_allowlist_add_button)",
        "filePath": "ui/screens/PasskeyAllowlistScreen.kt",
        "line": 56,
        "testTag": "passkey_allowlist_add_button",
        "role": "Input nama paket + sidik jari SHA-256 (tepat 32 pasang hex titik dua, dinormalisasi huruf besar); duplikat bawaan/kustom ditolak dengan pesan jelas, bukan ditimpa."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "PasskeyAllowlist.validateNewEntry / merged",
        "filePath": "data/PasskeyAllowlist.kt",
        "line": 98,
        "note": "Validasi ketat paket dan sidik jari, tolak duplikat, gabung bawaan + kustom bersih menjadi JSON allowlist istimewa."
      },
      {
        "kotlinName": "SettingsRepository.addCustomPasskeyAllowlistEntry",
        "filePath": "data/SettingsRepository.kt",
        "line": 173,
        "note": "Menyimpan entri kustom di DataStore keyboard_prefs yang sama; tidak ikut cadangan perangkat."
      },
      {
        "kotlinName": "KeyboardCredentialProviderService.onBeginGetCredentialRequest",
        "filePath": "passkey/KeyboardCredentialProviderService.kt",
        "line": 73,
        "note": "Login passkey alur standar Credential Manager: satu PublicKeyCredentialEntry per akun yang cocok (rpId boleh kosong, dicocokkan ke host origin/subdomain atau allowCredentials), lalu verifikasi biometrik/PIN di PasskeyActivity."
      },
      {
        "kotlinName": "PasskeyActivity.resolveOrigin",
        "filePath": "passkey/PasskeyActivity.kt",
        "line": 229,
        "note": "Membaca entri kustom dengan timeout 2 detik dan fallback bawaan saja bila gagal, lalu getOrigin dengan allowlist gabungan."
      }
    ]
  },
  {
    "id": "screen-backup",
    "category": "screen",
    "titleId": "Lembar Cadangan Perangkat OpenPGP",
    "titleEn": "Device Backup Bottom Sheet",
    "shortDesc": "ModalBottomSheet untuk memilih folder perangkat (membuat subfolder keyboard_backup_pgp/keyboard.pgp), memasukkan sandi, sinkron gabung aman, mengunci cadangan, dan memigrasikan passkey dari penyedia kredensial lain (Android 14+). Sinkronisasi multi-berkas dalam folder keyboard_backup_pgp mencakup keyboard.pgp, env.pgp, passkey.pgp, dan snip.json; keadaan terkunci, memproses, dan terbuka menampilkan spinner serta kata sandi tersimpan tersamar.",
    "primaryFunction": "DeviceBackupSheetContent",
    "filePath": "ui/screens/DeviceBackupScreen.kt",
    "line": 52,
    "testTags": [
      "device_backup_path_card",
      "device_grant_folder_button",
      "device_backup_password",
      "device_forget_password_button",
      "device_sync_button",
      "device_lock_button",
      "device_backup_path_text",
      "passkey_migrate_button"
    ],
    "subComponents": [
      {
        "id": "backup-path-row",
        "label": "Baris Lokasi Folder Cadangan",
        "kotlinName": "DeviceBackupSheetBody (device_backup_path_card)",
        "filePath": "ui/screens/DeviceBackupScreen.kt",
        "line": 137,
        "testTag": "device_backup_path_card",
        "role": "Menampilkan lokasi folder perangkat aktif dan tombol Pilih folder (ACTION_OPEN_DOCUMENT_TREE)."
      },
      {
        "id": "backup-password",
        "label": "Kolom Kata Sandi & Hapus Sandi Tersimpan",
        "kotlinName": "DeviceBackupSheetBody (device_backup_password)",
        "filePath": "ui/screens/DeviceBackupScreen.kt",
        "line": 176,
        "testTag": "device_backup_password",
        "role": "Input kata sandi disamarkan (maks 128 byte UTF-8) plus tombol hapus sandi tersimpan jika ada."
      },
      {
        "id": "backup-actions",
        "label": "Tombol Buka/Sinkronkan & Kunci Cadangan",
        "kotlinName": "DeviceBackupSheetBody (device_sync_button / device_lock_button)",
        "filePath": "ui/screens/DeviceBackupScreen.kt",
        "line": 219,
        "testTag": "device_sync_button",
        "role": "Menjalankan unlockAndSync atau syncNow serta tombol ikon gembok untuk mengunci sesi cadangan."
      },
      {
        "id": "backup-passkey-migrate",
        "label": "Seksi Passkey & Tombol Migrasi Passkey",
        "kotlinName": "DeviceBackupSheetBody (passkey_migrate_button)",
        "filePath": "ui/screens/DeviceBackupScreen.kt",
        "line": 242,
        "testTag": "passkey_migrate_button",
        "role": "Di bawah pemisah: judul + penjelasan passkey dan tombol garis luar Migrasi passkey (nonaktif saat sinkron berjalan) untuk memindahkan passkey dari penyedia kredensial lain ke kamus mfa perangkat ini."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "MainViewModel.migratePasskeys",
        "filePath": "ui/MainViewModel.kt",
        "line": 304,
        "note": "Memigrasikan passkey dari penyedia kredensial lain lewat alur transfer kredensial sistem (Android 14+); hasil tersimpan ke entri mfa, sisanya dilewati dengan pesan jelas."
      },
      {
        "kotlinName": "DeviceDictionaryBackupManager.sync",
        "filePath": "data/DeviceDictionaryBackupManager.kt",
        "line": 339,
        "note": "Alur baca OpenPGP remote, anti-timpa data kosong, prioritas data lokal, gabung aman last-write-wins, dan tulis atomik kembali ke perangkat."
      },
      {
        "kotlinName": "OpenPgpBackupCipher.encode / decode",
        "filePath": "data/backup/OpenPgpBackupCipher.kt",
        "line": 46,
        "note": "Enkripsi/dekripsi standar terbuka OpenPGP simetris (AES-256 + S2K SHA-256 + MDC wajib)."
      },
      {
        "kotlinName": "BackupPasswordRules.isValidPassword",
        "filePath": "data/backup/BackupCipher.kt",
        "line": 24,
        "note": "Membersihkan spasi tepi dan memvalidasi panjang kata sandi 1–128 byte UTF-8."
      },
      {
        "kotlinName": "unionByIdNewestWins",
        "filePath": "data/BackupUnion.kt",
        "line": 10,
        "note": "Penggabungan entri lokal dan perangkat berdasarkan updatedAtMillis terbaru."
      }
    ]
  },
  {
    "id": "screen-scaffold",
    "category": "screen",
    "titleId": "Kerangka Navigasi & Top App Bar",
    "titleEn": "Navigation Scaffold & Top App Bar",
    "shortDesc": "Kerangka utama aplikasi yang mengatur CenterAlignedTopAppBar, tombol kembali, SnackbarHost, 3 rute navigasi (Setelan, Kamus Pribadi, Allowlist Passkey), dan ModalBottomSheet cadangan.",
    "primaryFunction": "KeyboardMainScaffold",
    "filePath": "MainActivity.kt",
    "line": 116,
    "testTags": [
      "back_to_settings_button"
    ],
    "subComponents": [
      {
        "id": "scaffold-topbar",
        "label": "CenterAlignedTopAppBar & Tombol Kembali",
        "kotlinName": "KeyboardMainScaffold",
        "filePath": "MainActivity.kt",
        "line": 116,
        "testTag": "back_to_settings_button",
        "role": "Menyesuaikan judul berdasarkan rute aktif (Setelan Keyboard / Kamus Pribadi / Allowlist Passkey) dan menampilkan tombol kembali bila bukan beranda."
      },
      {
        "id": "scaffold-navhost",
        "label": "NavHost 3 Rute Utama",
        "kotlinName": "KeyboardNavHost",
        "filePath": "MainActivity.kt",
        "line": 266,
        "role": "Mengatur perpindahan antar ROUTE_SETTINGS, ROUTE_DICTIONARY, dan ROUTE_PASSKEY_ALLOWLIST dengan launchSingleTop."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "MainActivity.resolveRouteFromIntent",
        "filePath": "MainActivity.kt",
        "line": 93,
        "note": "Membuka rute spesifik saat diluncurkan dari pintasan atau intent luar."
      }
    ]
  },
  {
    "id": "dialog-entry",
    "category": "dialog",
    "titleId": "Dialog Entri Kamus & Lihat Frasa BIP39",
    "titleEn": "Dictionary Entry & BIP39 Phrase Dialogs",
    "shortDesc": "Dialog adaptif untuk menambah/mengubah entri sesuai folder (Kata biasa, env dengan kolom Pintasan awal kosong yang dapat diubah kapanpun sementara isi kata langsung terbuka untuk diketik manual pada entri baru dan entri tersimpan awalnya terkunci hingga dikosongkan lewat ikon kali, mfa 5 kolom Email → Website → TOTP → Passkey → ID tanpa kolom pintasan/identitas/catatan, pemilih riwayat website/TOTP/passkey, phrs dengan kolom frasa + label opsional dan dialog tampilan tanpa-salin, serta tombol Pulihkan untuk entri di tmp). Riwayat kolom mfa dan env maksimal tiga nilai; judul mengikuti mode, galat validasi tampil inline, dan frasa memakai toolbar tempel saja.",
    "primaryFunction": "DictionaryEntryDialog",
    "filePath": "ui/screens/DictionaryDialogs.kt",
    "line": 85,
    "testTags": [
      "dictionary_entry_dialog",
      "a2f_email_input",
      "a2f_website_input",
      "a2f_secret_input",
      "a2f_passkey_id_input",
      "a2f_passkey_copy_button",
      "a2f_username_input",
      "dictionary_word_input",
      "dictionary_shortcut_input",
      "frasa_phrase_input",
      "frasa_view_button",
      "frasa_label_input",
      "save_dictionary_button",
      "restore_dictionary_button",
      "a2f_history_dialog",
      "a2f_history_restore_<index>",
      "frasa_grid",
      "frasa_copy_all_button",
      "dictionary_entry_title",
      "env_history_button",
      "env_clear_button",
      "env_paste_button",
      "a2f_website_history_button",
      "a2f_totp_history_button",
      "a2f_passkey_history_button"
    ],
    "subComponents": [
      {
        "id": "entry-fields",
        "label": "Form Adaptif (Reguler / env / pwd / mfa / phrs)",
        "kotlinName": "DictionaryEntryDialog",
        "filePath": "ui/screens/DictionaryDialogs.kt",
        "line": 84,
        "role": "Menyesuaikan kolom isian menurut folder aktif: entri env menampilkan kolom Pintasan (awal kosong dan tetap dapat diubah kapanpun meski setelah disimpan, sedangkan Kata pada entri baru langsung terbuka untuk diketik manual dan entri tersimpan awalnya terkunci hingga dikosongkan lewat ikon kali); folder pwd/phrs/mfa tidak menampilkan kolom pintasan dan tidak ada kolom catatan. Entri MFA tepat 5 kolom berurutan Email (a2f_email_input) → Website (a2f_website_input) → TOTP (a2f_secret_input, terisi tampil bertopeng •••••••• dengan Riwayat + X, kosong terbuka untuk tempel seed Base32) → pasangan terhubung Passkey di atas (a2f_passkey_id_input, hanya-baca 8 karakter awalan, ikon salin transparan alpha 0.6 di kiri a2f_passkey_copy_button, Riwayat + X di kanan) dan ID di bawahnya (a2f_username_input, label ID; pengguna passkey tersimpan di kolom ini), dipisah garis pembatas 1px dengan sudut luar membulat 10dp; kolom Identitas sudah dihapus."
      },
      {
        "id": "a2f-history-picker",
        "label": "Dialog Pemilih Riwayat mfa (Website / TOTP / Passkey)",
        "kotlinName": "A2fHistoryPickerDialog / A2fHistoryRow",
        "filePath": "ui/screens/DictionaryDialogs.kt",
        "line": 749,
        "testTag": "a2f_history_dialog",
        "role": "Ikon riwayat + X di kolom website, TOTP, dan passkey: X mengosongkan/melepas nilai (masuk riwayat), ikon riwayat membuka pemilih maksimal 5 riwayat terbaru per kolom (a2f_history_restore_<index>); riwayat TOTP tampil sebagai kode 6 digit live tanpa membocorkan secret, riwayat passkey menjaga kunci privat agar bisa dipulihkan."
      },
      {
        "id": "frasa-viewer",
        "label": "Dialog Tampilan Frasa BIP39 (NoCopyTextToolbar + Salin Semua)",
        "kotlinName": "FrasaPhraseDialog / NoCopyTextToolbar",
        "filePath": "ui/screens/DictionaryDialogs.kt",
        "line": 1067,
        "testTag": "frasa_copy_all_button",
        "role": "Menampilkan kisi 2 kolom kata frasa BIP39 bernomor tanpa seleksi teks, dengan satu tombol Salin semua (frasa_copy_all_button)."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "Bip39.isValidPhrase / wordsOf",
        "filePath": "data/Bip39.kt",
        "line": 27,
        "note": "Memvalidasi setiap kata dalam frasa pemulihan terhadap daftar kata BIP39 bahasa Inggris."
      },
      {
        "kotlinName": "SecretVault.encryptSecret / decryptSecretOrNull",
        "filePath": "data/SecretVault.kt",
        "line": 84,
        "note": "Mengenkripsi seed A2F dan frasa BIP39 memakai Android Keystore di perangkat."
      }
    ]
  },
  {
    "id": "dialog-folder-ops",
    "category": "dialog",
    "titleId": "Dialog Folder, Pindah Subfolder & Hapus",
    "titleEn": "Folder, Move & Confirm Delete Dialogs",
    "shortDesc": "Kumpulan dialog manajemen struktur kamus: buat/ganti nama folder & subfolder, pindah entri antar subfolder, dan konfirmasi hapus ke tmp.",
    "primaryFunction": "FolderNameDialog",
    "filePath": "ui/screens/DictionaryDialogs.kt",
    "line": 1106,
    "testTags": [
      "folder_name_input",
      "confirm_folder_name_button",
      "move_target_<path>",
      "confirm_delete_items_button"
    ],
    "subComponents": [
      {
        "id": "dlg-folder-name",
        "label": "Dialog Buat / Ganti Nama Folder",
        "kotlinName": "FolderNameDialog",
        "filePath": "ui/screens/DictionaryDialogs.kt",
        "line": 910,
        "role": "Dipakai untuk membuat folder baru, membuat subfolder di pwd/snip, dan mengganti nama subfolder."
      },
      {
        "id": "dlg-move-sub",
        "label": "Dialog Pindah Entri ke Subfolder",
        "kotlinName": "MoveToSubfolderDialog",
        "filePath": "ui/screens/DictionaryDialogs.kt",
        "line": 999,
        "role": "Menampilkan daftar subfolder tujuan atau opsi kembali ke folder utama (pwd atau snip)."
      },
      {
        "id": "dlg-confirm-del",
        "label": "Dialog Konfirmasi Hapus Item",
        "kotlinName": "ConfirmDeleteItemsDialog",
        "filePath": "ui/screens/DictionaryDialogs.kt",
        "line": 958,
        "role": "Meminta konfirmasi sebelum memindahkan entri/subfolder ke tmp (atau hapus permanen dari tmp)."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "SettingsRepository.createSubfolder / moveEntriesToSubfolder",
        "filePath": "data/SettingsRepository.kt",
        "line": 1244,
        "note": "Mengelola jalur subfolder pwd/ dan snip/ serta perpindahan entri di dalamnya."
      },
      {
        "kotlinName": "SettingsRepository.deleteEntriesAndFolders",
        "filePath": "data/SettingsRepository.kt",
        "line": 1443,
        "note": "Menghapus folder beserta isinya atau memindahkan ke folder tmp."
      }
    ]
  },
  {
    "id": "ime-ai-actions",
    "category": "ime",
    "titleId": "Aksi AI Teks pada Sorotan (Fix / ID↔EN / Formal)",
    "titleEn": "AI Text Actions on Selection (Fix / ID↔EN / Formal)",
    "shortDesc": "Bila API key Gemini tersimpan, bukan kolom kata sandi, dan ada teks tersorot, bilah saran diganti chip Fix, ID↔EN, dan Formal. Hasil menggantikan sorotan maksimal 1.500 karakter; selama proses tampil Memproses dan Batal, sesudahnya Undo memulihkan teks asli. Galat tampil sebagai banner status dan teks asli utuh. Prioritas bilah: banner status, loading AI, Undo, aksi AI, A2F, folder, lalu saran.",
    "primaryFunction": "TopUtilityAndSuggestionBar",
    "filePath": "ime/KeyboardView.kt",
    "line": 1026,
    "testTags": [
      "ai_actions_bar",
      "ai_action_fix",
      "ai_action_translate",
      "ai_action_formal",
      "ai_loading_bar",
      "ai_cancel_chip",
      "ai_undo_chip",
      "clipboard_status_banner",
      "suggestion_strip_slot"
    ],
    "subComponents": [
      {
        "id": "ai-action-row",
        "label": "Baris Aksi AI",
        "kotlinName": "TopUtilityAndSuggestionBar",
        "filePath": "ime/KeyboardView.kt",
        "line": 1171,
        "role": "Chip Fix, ID↔EN, dan Formal untuk teks tersorot.",
        "testTag": "ai_actions_bar"
      },
      {
        "id": "ai-loading-row",
        "label": "Baris Loading & Batal",
        "kotlinName": "TopUtilityAndSuggestionBar",
        "filePath": "ime/KeyboardView.kt",
        "line": 1096,
        "role": "Indikator Memproses dan chip Batal selama permintaan AI berjalan.",
        "testTag": "ai_loading_bar"
      },
      {
        "id": "ai-undo-chip",
        "label": "Chip Undo AI",
        "kotlinName": "TopUtilityAndSuggestionBar",
        "filePath": "ime/KeyboardView.kt",
        "line": 1143,
        "role": "Memulihkan teks asli sesudah hasil AI diterapkan.",
        "testTag": "ai_undo_chip"
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "KeyboardController.canShowAiActions",
        "filePath": "ime/KeyboardController.kt",
        "line": 365,
        "note": "Menentukan aksi AI boleh tampil dari key, jenis kolom, dan sorotan."
      },
      {
        "kotlinName": "KeyboardImeService.handleAiAction",
        "filePath": "ime/KeyboardImeService.kt",
        "line": 342,
        "note": "Menjalankan aksi AI dan mengganti sorotan dengan hasil."
      },
      {
        "kotlinName": "GeminiTextClient.process",
        "filePath": "data/GeminiTextClient.kt",
        "line": 201,
        "note": "Memproses teks Fix, terjemahan ID↔EN, atau Formal lewat Gemini."
      }
    ]
  },
  {
    "id": "screen-ai-text-settings",
    "category": "screen",
    "titleId": "Setelan AI Teks (API Key Gemini)",
    "titleEn": "AI Text Settings (Gemini API Key)",
    "shortDesc": "Blok ketujuh Setelan: kolom API key tersamar dengan ikon intip, Simpan key terenkripsi di perangkat, Tes koneksi dengan status menguji, terhubung beserta model dan waktu, atau galat, serta Hapus key hanya bila ada key tersimpan. Tanpa sakelar; AI aktif otomatis begitu key tersimpan.",
    "primaryFunction": "AiTextSettingsSection",
    "filePath": "ui/screens/SettingsScreen.kt",
    "line": 259,
    "testTags": [
      "settings_ai_text_section",
      "ai_text_api_key_field",
      "ai_text_save_key_button",
      "ai_text_test_button",
      "ai_text_clear_key_button",
      "ai_text_test_status"
    ],
    "subComponents": [
      {
        "id": "ai-key-field",
        "label": "Kolom API Key & Intip",
        "kotlinName": "AiTextSettingsSection",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 282,
        "role": "Kolom key tersamar dengan tombol tampil/sembunyi.",
        "testTag": "ai_text_api_key_field"
      },
      {
        "id": "ai-key-actions",
        "label": "Simpan, Tes & Hapus Key",
        "kotlinName": "AiTextSettingsSection",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 311,
        "role": "Tombol simpan, tes koneksi, dan hapus key tersimpan.",
        "testTag": "ai_text_save_key_button"
      },
      {
        "id": "ai-test-status",
        "label": "Status Tes Koneksi",
        "kotlinName": "AiTextSettingsSection",
        "filePath": "ui/screens/SettingsScreen.kt",
        "line": 357,
        "role": "Status menguji, terhubung, atau galat koneksi Gemini.",
        "testTag": "ai_text_test_status"
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "MainViewModel.saveGeminiApiKey",
        "filePath": "ui/MainViewModel.kt",
        "line": 413,
        "note": "Menyimpan API key Gemini terenkripsi."
      },
      {
        "kotlinName": "MainViewModel.testGeminiConnection",
        "filePath": "ui/MainViewModel.kt",
        "line": 438,
        "note": "Menguji koneksi Gemini dari draf atau key tersimpan."
      },
      {
        "kotlinName": "SettingsRepository.saveGeminiApiKey",
        "filePath": "data/SettingsRepository.kt",
        "line": 1896,
        "note": "Menyimpan API key ke penyimpanan terenkripsi."
      }
    ]
  },
  {
    "id": "dialog-env-history",
    "category": "dialog",
    "titleId": "Dialog Riwayat env & Aksi Kolom env",
    "titleEn": "Env History Dialog & Env Field Actions",
    "shortDesc": "Ikon kali dan tempel sejajar judul dialog entri env: kali mengosongkan dan membuka edit manual, tempel mengisi dari papan klip lalu mengunci kembali. Ikon riwayat membuka pemilih maksimal tiga nilai lama bertopeng dengan cap waktu; Pulihkan mengisi dan mengunci kembali, nilai tak terbaca ditandai.",
    "primaryFunction": "EnvHistoryPickerDialog",
    "filePath": "ui/screens/DictionaryDialogs.kt",
    "line": 811,
    "testTags": [
      "env_history_dialog",
      "env_history_button",
      "env_clear_button",
      "env_paste_button",
      "dictionary_entry_title"
    ],
    "subComponents": [
      {
        "id": "env-actions",
        "label": "Tombol Kali & Tempel env",
        "kotlinName": "EnvActionButton",
        "filePath": "ui/screens/DictionaryDialogs.kt",
        "line": 870,
        "role": "Aksi kosongkan/edit manual dan tempel papan klip sejajar judul.",
        "testTag": "env_clear_button"
      },
      {
        "id": "mfa-field-actions",
        "label": "Aksi Riwayat/Kali Kolom mfa",
        "kotlinName": "A2fFieldTrailingActions",
        "filePath": "ui/screens/DictionaryDialogs.kt",
        "line": 895,
        "role": "Tombol riwayat dan kali pada kolom website, seed, dan passkey mfa.",
        "testTag": "a2f_website_history_button"
      },
      {
        "id": "env-history-row",
        "label": "Baris Riwayat env",
        "kotlinName": "A2fHistoryRow",
        "filePath": "ui/screens/DictionaryDialogs.kt",
        "line": 1064,
        "role": "Nilai lama bertopeng, cap waktu, dan Pulihkan."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "SecretVault.decryptSecretOrNull",
        "filePath": "data/SecretVault.kt",
        "line": 90,
        "note": "Membaca nilai riwayat terenkripsi atau menandainya tak terbaca."
      }
    ]
  },
  {
    "id": "dialog-passkey-system",
    "category": "dialog",
    "titleId": "Passkey Sistem: Pilihan Kredensial & Verifikasi",
    "titleEn": "System Passkey: Credential Choice & Verification",
    "shortDesc": "Keyboard sebagai penyedia passkey Android 14+: Credential Manager menampilkan entri buat passkey atau satu entri per akun cocok, lalu PasskeyActivity memunculkan prompt biometrik kuat atau PIN untuk membuat atau memakai passkey. Batal atau gagal menutup tanpa hasil; origin browser istimewa divalidasi allowlist dan aplikasi native lewat Digital Asset Links.",
    "primaryFunction": "PasskeyActivity",
    "filePath": "passkey/PasskeyActivity.kt",
    "line": 198,
    "testTags": [],
    "subComponents": [
      {
        "id": "passkey-create",
        "label": "Buat Passkey",
        "kotlinName": "PasskeyActivity",
        "filePath": "passkey/PasskeyActivity.kt",
        "line": 66,
        "role": "Menangani permintaan buat passkey sesudah verifikasi."
      },
      {
        "id": "passkey-get",
        "label": "Pakai Passkey",
        "kotlinName": "PasskeyActivity",
        "filePath": "passkey/PasskeyActivity.kt",
        "line": 130,
        "role": "Menangani permintaan pakai passkey akun terpilih."
      },
      {
        "id": "passkey-provider",
        "label": "Entri Penyedia Kredensial",
        "kotlinName": "KeyboardCredentialProviderService",
        "filePath": "passkey/KeyboardCredentialProviderService.kt",
        "line": 57,
        "role": "Menyediakan entri buat dan pakai passkey ke Credential Manager."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "PasskeyActivity.resolveOrigin",
        "filePath": "passkey/PasskeyActivity.kt",
        "line": 229,
        "note": "Memvalidasi origin browser atau aplikasi peminta."
      },
      {
        "kotlinName": "PasskeyAllowlist.merged",
        "filePath": "data/PasskeyAllowlist.kt",
        "line": 128,
        "note": "Menggabungkan allowlist bawaan dan kustom untuk origin browser."
      }
    ]
  },
  {
    "id": "theme",
    "category": "screen",
    "titleId": "Tema Monokrom Geist Terang/Gelap",
    "titleEn": "Monochrome Geist Light/Dark Theme",
    "shortDesc": "Seluruh aplikasi dan papan ketik memakai tema monokrom netral mengikuti terang gelap sistem tanpa warna dinamis; Geist untuk UI, Geist Mono untuk nilai teknis, bentuk tombol dan dialog konsisten, ikon Phosphor, serta teks Indonesia Inggris.",
    "primaryFunction": "KeyboardTheme",
    "filePath": "ui/theme/Theme.kt",
    "line": 1,
    "testTags": [],
    "subComponents": [
      {
        "id": "color-tokens",
        "label": "Token Warna",
        "kotlinName": "LightPrimary",
        "filePath": "ui/theme/Color.kt",
        "line": 1,
        "role": "Token warna terang, gelap, dan semantik."
      },
      {
        "id": "typography",
        "label": "Tipografi Geist",
        "kotlinName": "KeyboardTypography",
        "filePath": "ui/theme/Type.kt",
        "line": 1,
        "role": "Skala tipografi Geist dan Geist Mono."
      }
    ],
    "relatedLogic": [
      {
        "kotlinName": "KeyboardAppRoot",
        "filePath": "MainActivity.kt",
        "line": 1,
        "note": "Memasang tema sebagai akar UI aplikasi."
      }
    ]
  }
];

export const CATEGORY_LABELS: Record<'all' | FeatureCategory, string> = {
  all: 'Semua',
  ime: 'IME',
  screen: 'Layar',
  dialog: 'Dialog',
};
