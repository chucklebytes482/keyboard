# Preview Visual Per Fungsi (`chucklebytes482/keyboard`)

Aplikasi web interaktif untuk mempratinjau setiap fungsi UI Android IME (`ime/`), layar pengaturan (`ui/screens/`), dan dialog kamus beserta nama fungsi Kotlin, berkas sumber, serta `testTag`-nya.

## Memakai ulang di sesi baru (AI Studio Build / lokal)

1. Salin `index.html`, `tsconfig.json`, `vite.config.ts`, dan seluruh folder `src/` dari direktori `preview/` ini ke root workspace pratinjau.
2. Pasang dependensi dari `preview/package.json` (`lucide-react`, `react`, `react-dom`, `tailwindcss`, `@tailwindcss/vite`, `vite`).
3. Jalankan `npm run dev` (port `3000`) untuk membuka pratinjau interaktif, atau `npm run build` untuk memeriksa kompilasi.

## Isi berkas utama

- `src/data/keyboardCatalog.ts` — Katalog fitur per fungsi (IME, layar, dialog), path berkas Kotlin, dan `testTag`.
- `src/components/ImePreviews.tsx` — Pratinjau interaktif papan ketik (QWERTY, bilah saran, panel simbol, clipboard, trackpad spasi, mode mengambang).
- `src/components/AppScreenPreviews.tsx` — Pratinjau layar pengaturan, kamus pribadi, cadangan, dan dialog.
- `src/components/InspectorPanel.tsx` — Panel inspektor kode & antrean perintah perbaikan per komponen.
- `src/components/PreviewTheme.tsx` — Palet terang/gelap dan zona hotspot interaktif.
