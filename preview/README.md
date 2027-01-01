# Preview Visual Per Fungsi (`chucklebytes482/keyboard`)

Aplikasi web interaktif untuk mempratinjau setiap fungsi UI Android IME (`ime/`), layar pengaturan (`ui/screens/`), dan dialog kamus beserta nama fungsi Kotlin, berkas sumber, serta `testTag`-nya.

## Memakai ulang di sesi baru

1. Jalankan `python3 <plan>/skills/preview-visual/scripts/sync_preview.py restore <repo> <workspace>`.
2. Pasang dependensi dari `preview/package.json` (`@phosphor-icons/react`, `react`, `react-dom`, `tailwindcss`, `@tailwindcss/vite`, `vite`). Ikon mengikuti Phosphor Icons dan font Geist/Geist Mono sesuai `plan/stddev/06-ui.md`; warna khusus papan ketik IME yang netral (latar papan/tombol) dipertahankan sebagai warna khusus keyboard.
3. Jalankan `npm run dev` (port `3000`) untuk membuka pratinjau interaktif, atau `npm run build` untuk memeriksa kompilasi.

## Isi berkas utama

- `src/data/keyboardCatalog.ts` — Katalog fitur per fungsi (IME, layar, dialog), path berkas Kotlin, dan `testTag`.
- `src/components/ImePreviews.tsx` — Pratinjau interaktif papan ketik (QWERTY, bilah saran, panel simbol, clipboard, trackpad spasi, mode mengambang).
- `src/components/AppScreenPreviews.tsx` — Pratinjau layar pengaturan, kamus pribadi, cadangan, dan dialog.
- `src/components/InspectorPanel.tsx` — Panel inspektor kode dan salin perintah perbaikan satu per satu per komponen.
- `src/components/PreviewTheme.tsx` — Palet terang/gelap dan zona hotspot interaktif.
