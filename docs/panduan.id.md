---
nama: Keyboard
ringkas: Keyboard Android ringan dengan tombol Ctrl, papan klip, kamus pribadi, kode OTP, dan cadangan terenkripsi di perangkat.
ikon: ikon.png
urutan: 1
---

# Panduan Keyboard

Keyboard membantu Anda mengetik lebih cepat dengan pintasan teks pribadi, pengisian kata sandi serta kode dua langkah langsung dari bilah saran, papan klip sementara, dan cadangan offline terenkripsi.

## Mengaktifkan Keyboard

1. Buka aplikasi **Keyboard**, lalu masuk ke **Setelan**.
2. Aktifkan **Keyboard** di pengaturan *Bahasa dan masukan* Android.
3. Kembali ke aplikasi dan pilih **Keyboard** sebagai keyboard utama.
4. Uji pengetikan langsung di kolom uji pada halaman Setelan.

## Tampilan

Aplikasi dan keyboard memakai tampilan netral monokrom tanpa batas kartu: daftar datar, font Geist, dan ikon Phosphor. Huruf dan simbol papan ketik tampil tanpa pembatas kotak, langsung di atas latar; sorotan hanya muncul sesaat saat tombol ditekan. Tema terang/gelap mengikuti sistem perangkat. Baris **Cadangan Perangkat** dan **Web Panduan** berada di urutan teratas Setelan; atribusi lisensi sumber terbuka (Geist OFL-1.1, Phosphor Icons MIT) tercantum di bagian bawah Setelan.

## Allowlist Passkey

Browser yang dipercaya untuk meminta passkey tampil di **Setelan → Allowlist Passkey**. Entri bawaan hanya dapat dilihat. Bila browser lain yang Anda percaya belum terdaftar, tambahkan nama paket aplikasinya beserta nilai penandatangan aplikasinya, lalu simpan. Entri tambahan dapat dihapus kapan pun dari layar yang sama. Hanya tambahkan aplikasi browser yang benar-benar Anda percaya, karena aplikasi terdaftar dapat meminta passkey untuk situs yang dibukanya. Browser bawaan: Chrome, Chrome Dev, Firefox, dan Firefox Nightly. Entri tambahan ikut cadangan terenkripsi `passkey.pgp`, dan penghapusannya ikut menyebar saat sinkronisasi.

## Kamus Pribadi

Folder kamus tampil sebagai grid ubin besar berisi ikon, nama folder, dan jumlah kata. Ketuk ubin untuk membuka folder; tekan lama untuk memilih.

### Mencari dengan Pintasan

Kolom cari di atas kamus menyaring semua folder sekaligus dan menampilkan jumlah hasil. Selain teks bebas, Anda bisa memakai pintasan agar hasil tepat sasaran dari sekian banyak entri. Beberapa pintasan sekaligus berarti semua syarat harus terpenuhi, misalnya `folder:mfa domain:google has:totp`.

- `folder:mfa` — hanya folder itu (termasuk subfoldernya). Ganti `mfa` dengan nama folder lain.
- `email:budi` — alamat email yang mengandung teks itu.
- `domain:google` atau `situs:google.com` — situs entri; awalan alamat dan subdomain dikenali otomatis.
- `user:budi` atau `pengguna:budi` — nama pengguna akun.
- `has:totp`, `has:passkey`, `has:password` — entri yang punya kode dua langkah, kunci sandi, atau kata sandi.
- `jenis:kata-sandi` — jenis entri, misalnya `jenis:frasa` atau `jenis:mfa`.

Nilai yang mengandung spasi bisa dikutip, misalnya `folder:"kerja saya"`. Saat kolom cari disentuh, chip pintasan yang dibuat otomatis dari isi kamus Anda (folder dan situs terbanyak beserta jumlahnya) tampil di bawah kolom cari; ketuk chip untuk menyisipkan pintasannya, ketuk lagi untuk melepasnya.

### Folder & Subfolder

- **Enam folder utama** selalu berada di urutan teratas dan bersifat permanen: `snip`, `mfa`, `pwd`, `env`, `phrs`, dan `tmp`.
- Entri di `snip` dan `env` diurutkan dari yang terbaru. Di kolom saran papan ketik, entri `snip` yang cocok diurutkan dari yang **terakhir dipakai**, lalu abjad **A–Z** untuk yang belum pernah dipakai.
- Folder `snip` mendukung **subfolder** manual (ikon pensil untuk ganti nama; tekan lama entri untuk memindahkan), sedangkan `pwd` hanya memakai subfolder generator (`pwd/12`, `pwd/24`) tanpa tombol tambah subfolder.
- Menghapus entri atau subfolder memindahkannya sementara ke `tmp` dan dapat dipulihkan ke folder asal; isi `tmp` terhapus otomatis setelah **3 hari** (dicek saat aplikasi atau keyboard dibuka).

### Generator Kata Sandi (`pwd`)

Di folder `pwd`, urutan ikon aksi dari kiri ke kanan adalah **acak (generator)** dan **`+`**:

1. Ketuk ikon acak sekali (tanpa popup).
2. Sistem langsung membuat **26 kata sandi (A–Z)** berisi huruf kapital awal, konsonan kecil acak, angka panjang, dan akhiran `!` ke dalam dua subfolder permanen berurutan **`12`** dan **`24`** (`pwd/12`, `pwd/24`).
3. Huruf awal yang sudah ada di subfolder tujuan dilewati otomatis agar tidak menimpa sandi lama.

- **Subfolder permanen (`pwd/12`, `pwd/24`)** beserta isinya tidak dapat dihapus, diganti nama, atau dipindah keluar/masuk, tetapi Anda tetap bisa menambah sandi manual lewat tombol **`+`**. Folder `pwd/8` lama tetap dapat dihapus.
- Jika kedua subfolder sudah lengkap 26 huruf A–Z, ikon generator disembunyikan otomatis.
- Saat menyinkronkan berkas cadangan lain, sandi yang cocok dengan pola generator otomatis digabung ke subfolder panjang masing-masing.

### Bilah Saran & Aturan Folder

Saran muncul setelah Anda mengetik minimal **3 karakter** (tidak tampil di kolom sandi kosong). Geser bilah saran ke kiri atau kanan jika muncul lebih dari 3 pilihan. Teks yang disisipkan selalu utuh tanpa menambah spasi otomatis, dengan tampilan hingga 3 baris yang menjaga bagian akhir teks panjang tetap terbaca.

- **Pintasan manual** (di luar `pwd`, `phrs`, `mfa`): ketik 3 huruf awal pintasan (atau lengkap jika kurang dari 3 huruf).
- **`snip`**: entri baru atau suntingan minimal **7 karakter** (awalan web `https://www.`, `https://`, dan `www.` dibuang saat disimpan). Ketik **3 karakter pertama isi entri** atau **pintasan manual** (opsional); sisipan selalu berupa isi utuh.
- **`pwd`**: ketik `pwd` + huruf awal (tampil `…` + 3 karakter akhir di saran, diurutkan dari yang paling terakhir dipakai). Entri manual minimal **7 karakter**, mengetuk entri tidak membuka popup, dan tiap kartu punya ikon kotak salin di pojok kanan.
- **`env`**: hanya lewat pintasan manual (awal kosong); mengetik `env` tidak menampilkan saran. Saran hanya menampakkan 5 karakter pertama. Minimal **7 karakter**, tanpa subfolder. Pintasan bisa diubah kapan pun; di dialog entri kolom nilai tampil maksimal 2 baris, langsung terbuka untuk diketik manual saat menambah entri baru, sedangkan entri tersimpan awalnya terkunci (ikon kali mengosongkan isi sekaligus membukanya untuk ditulis manual); ikon tempel atau pemulihan riwayat mengisinya dan menguncinya kembali; nilai lama otomatis tersimpan di riwayat (maksimal 3) saat disimpan.
- **Enkripsi**: hanya `snip` yang plaintext. Nilai `pwd`, `phrs`, `mfa`, `env`, dan folder buatan tersimpan terenkripsi di perangkat; entri lama plaintext dimigrasi otomatis saat dibaca/sync.
- **`mfa`**: ketik `mfa` + huruf awal domain (mis. `mfag`, saran domain diurutkan dari yang paling terakhir dipakai), lalu ketuk domain di saran untuk memunculkan kode 6 digit langsung di bilah atas (atau tambah huruf awal email, mis. `mfagooglea`). Popup `mfa` memakai 5 kolom tetap dengan urutan **email**, **website**, **totp**, **passkey**, dan **ID** (username). Entri yang belum komplit dapat disimpan dan dilengkapi kapan pun: `email`, `totp`, dan `ID` dapat diubah bebas, sedangkan `website` terkunci saat terisi dan `passkey` hanya-baca. Kolom `website`, `totp`, dan `passkey` memiliki ikon `X` untuk langsung mengosongkan/melepas nilai serta ikon riwayat yang membuka popup pemilih (maksimal 5 riwayat terbaru per kolom; riwayat TOTP menampilkan kode 6 digit langsung tanpa membocorkan secret, dan melepas passkey tetap menjaga kunci privatnya agar bisa dipulihkan kapan pun). Nilai `ID` juga muncul otomatis di saran ketik keyboard seperti `email` dan `website`. Saat passkey disimpan, kolom `website` terisi otomatis dengan domain utama dan otomatis digabung bila sudah ada entri dengan email serta domain utama yang sama. Mengedit `email` dan `website` suatu entri hingga sama dengan entri lain juga langsung menggabungkan keduanya saat disimpan: kolom yang sudah terisi tidak ditimpa, kolom kosong diisi dari entri pasangannya, nilai `totp`/`passkey` yang bentrok masuk riwayat masing-masing, dan pengosongan `totp`/`passkey` lewat ikon `X` tetap dihormati (nilai pasangan masuk riwayat, bukan kolom aktif); entri ber-passkey menampilkan ringkasan 8 karakter awalan ID passkey tanpa titik-titik sebagai lencana kecil di kartu, kolom hanya-baca, dan popup riwayat.

## Papan Klip & Tombol Cepat

### Papan Klip

- Teks yang disalin tersimpan sementara di memori selama **1 jam** (hilang jika proses keyboard dihentikan sistem).
- Ketuk kartu untuk menempel teks, atau ketuk ikon petir di pojok kanan bawah kartu untuk menyimpannya langsung ke folder `snip`.

### Tombol Ctrl & Navigasi

- **Ctrl sekali ketuk**: pilih **A** (pilih semua), **C** (salin), **X** (potong), **V** (tempel), atau **S** (simpan berkas); mati otomatis setelah satu aksi, atau ketuk Ctrl lagi untuk membatalkan. Saat Ctrl aktif, sentuhan pada **Shift** diarahkan ke **Ctrl+A** agar tidak salah mengetik (tanpa meredupkan tombol).
- **Simbol & angka**: ketuk `?123` untuk membuka panel simbol 3 halaman (`10+10+7`, tetap terbuka saat mengetik berurutan); ketuk `ABC` untuk kembali ke huruf. Baris 3 punya tombol tetap **`=\<` (`1/3`–`3/3`)** di kiri bawah untuk beralih cepat antar halaman dengan sekali klik (tanpa geser) dan tombol **Hapus (`⌫`)** di kanan bawah sejajar QWERTY. **Hal 1** angka & tanda baca (koma tersedia lewat tahan **`.`**), **Hal 2** alat CLI (`Esc`, `Tab`, `↓`, `↑`, `Home`, `End`, `Del`) & token kode, dan **Hal 3** mata uang, tipografi, matematika dasar (`×`, `÷`, `√`, `π`, `±`, `≠`, `≤`, `≥`, `∞`), pecahan/pangkat, serta ceklist. Tahan simbol pembuka (`(`, `[`, `{`, `<`, `"`, `'`, `` ` ``, `$`, `/`) untuk pasangan otomatis dengan kursor di tengah, atau tahan angka **`0`–`9`** untuk format daftar (`1. `–`9. `).
- **AI Teks (Gemini)**: isi dan simpan **API key Gemini** di **Pengaturan** (disimpan terenkripsi lokal di Android Keystore, tidak ikut cadangan; otomatis aktif setelah tersimpan tanpa saklar terpisah). Saat teks disorot (non-sandi), kolom saran menampilkan **`Fix`**, **`ID↔EN`**, dan **`Formal`**, disertai **`Batal`** saat memproses dan **`Undo`** 1-ketuk lokal setelah teks diganti. Permintaan berjalan paralel (respons valid pertama langsung dipakai, koneksi TLS dipanaskan otomatis tanpa token saat teks disorot): `gemini-3.1-flash-lite ∥ gemini-3.5-flash-lite` → fallback darurat `gemini-4-helium`.
- **Kursor & popup titik ringkas**: geser tombol **Spasi** ke kiri/kanan untuk menggeser kursor, tahan **titik (`.`)** untuk membuka popup ringkas `2×6` (6 emoji wajah/tangan, pasangan kursor-tengah `()` `""` `<>`, serta `!`, `,`, `?` dengan koma default), dan tahan **Hapus** untuk menghapus berulang.
- **Mode melayang**: ketuk ikon melayang di bilah atas untuk memperkecil keyboard dan menggeser posisinya lewat pegangan.

## Cadangan Perangkat

Kamus pribadi dan akun MFA tersimpan offline di folder `keyboard_backup_pgp` dalam empat berkas: `keyboard.pgp` (utama), `env.pgp` (folder env), `passkey.pgp` (kunci passkey dan allowlist kustom), dan `snip.json` (folder snip, teks polos yang mudah diedit manual). Tiga berkas `.pgp` terenkripsi OpenPGP:

1. Buka **Setelan → Cadangan Perangkat**, lalu pilih folder penyimpanan.
2. Masukkan kata sandi cadangan (spasi di awal/akhir diabaikan), lalu ketuk **Buka & sinkronkan**.
3. Untuk memulihkan di perangkat lain, salin keempat berkas itu ke folder yang dipilih lalu masukkan kata sandi yang sama.

- Sinkronisasi menggabung data secara aman tanpa menimpa cadangan yang ada saat data lokal kosong, dan dapat dihentikan kapan saja lewat **Kunci cadangan**.
- Berkas `.pgp` memakai enkripsi simetris AES-256 OpenPGP berisi JSON standar yang juga dapat dibuka dengan OpenKeychain, GnuPG, atau Kleopatra.
- Mengedit `snip.json` manual: `scopeSubfolder` menentukan subfolder yang ditimpa (`"cmd"` hanya menimpa `cmd`, `"*"` menimpa semua snip, kosong disimpulkan dari isi berkas); root dan subfolder lain tidak ikut tertimpa. Berkas kosong ber-scope eksplisit mengosongkan scope itu.
- Berkas cadangan yang rusak atau metadata-nya tidak cocok (`keyboard.pgp`, `env.pgp`, `passkey.pgp`, `snip.json`) tidak digabung ke data lokal dan ditulis ulang otomatis dari data lokal pada sinkronisasi itu juga, tanpa berkas salinan. Kata sandi yang salah berbeda: sinkronisasi berhenti dan berkas tidak diubah.

## Jika Ada Masalah

- **"Kata sandi salah atau berkas OpenPGP rusak. Data lokal dipertahankan."** — periksa kembali kata sandi beserta huruf besar/kecilnya.
- **"Folder tidak dapat dibaca. Pilih lagi folder cadangan."** — pilih ulang folder cadangan di Setelan.
- **Keyboard tidak muncul** — pastikan Keyboard sudah diaktifkan dan dipilih sebagai keyboard utama sistem.
