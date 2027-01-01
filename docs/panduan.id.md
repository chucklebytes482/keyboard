---
nama: Keyboard
ringkas: Keyboard Android ringan dengan tombol Ctrl, papan klip, kamus pribadi, kode OTP, dan cadangan terenkripsi di perangkat.
ikon: ikon.png
urutan: 1
---

# Panduan Keyboard

Pintasan teks pribadi, kata sandi, dan kode dua langkah langsung dari bilah saran, plus cadangan offline terenkripsi.

## Mengaktifkan

1. Buka aplikasi **Keyboard**, masuk ke **Setelan**.
2. Aktifkan **Keyboard** di *Bahasa dan masukan* Android, lalu pilih sebagai keyboard utama.
3. Uji di kolom uji pada halaman Setelan.

## Kamus pribadi

- Enam folder utama: `snip` (teks pintasan), `pwd` (kata sandi), `mfa` (kode dua langkah), `env` (nilai rahasia), `phrs` (frasa), `tmp` (sampah, terhapus otomatis setelah 3 hari).
- Saran muncul setelah mengetik 3 karakter; ketuk saran untuk menyisipkan isi utuh. `env` hanya tampil lewat pintasan manual.
- Cari entri dengan teks bebas atau pintasan seperti `folder:mfa domain:google`.
- Di folder `pwd`, ikon acak membuat kata sandi siap pakai di subfolder `12` dan `24`.
- Teks yang disalin tersimpan di papan klip selama 1 jam; ketuk kartu untuk menempel, ikon petir untuk menyimpannya ke `snip`.

## Tombol cepat

- **Ctrl** sekali ketuk: A pilih semua, C salin, X potong, V tempel, S simpan.
- `?123` membuka panel simbol; geser **Spasi** untuk menggeser kursor; tahan **Hapus** untuk menghapus berulang.
- Teks tersorot dapat diperbaiki/diterjemahkan lewat **Fix**, **ID↔EN**, **Formal** bila kunci Gemini diisi di Pengaturan.

## Cadangan perangkat

1. **Setelan → Cadangan Perangkat**, pilih folder, masukkan kata sandi cadangan, ketuk **Buka & sinkronkan**.
2. Empat berkas cadangan (`keyboard.pgp`, `env.pgp`, `passkey.pgp`, `snip.json`) tersinkron otomatis tiap aplikasi dibuka.
3. Pulihkan di perangkat lain: salin keempat berkas ke folder pilihan, masukkan kata sandi yang sama.

## Jika ada masalah

- Kata sandi salah: periksa huruf besar/kecil; data lokal tetap dipertahankan.
- Folder tidak terbaca: pilih ulang folder cadangan di Setelan.
- Keyboard tidak muncul: pastikan sudah diaktifkan dan dipilih sebagai keyboard utama.
