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

## Kamus Pribadi

### Folder & Subfolder

- **Tujuh folder utama** selalu berada di urutan teratas dan bersifat permanen: `snip`, `pwd`, `phrs`, `num`, `totp`, `env`, dan `tmp`.
- Entri di `snip` dan `env` diurutkan dari yang terbaru, sedangkan saran di papan ketik tetap urut abjad **A–Z**.
- Folder `pwd` dan `snip` mendukung **subfolder** (ikon pensil untuk ganti nama; tekan lama entri untuk memindahkan).
- Di subfolder `snip`, alamat `https://` tanpa spasi otomatis mendapat tombol buka browser (awalan `https://` disembunyikan di kartu, tetapi tetap utuh saat disunting).
- Menghapus entri atau subfolder memindahkannya sementara ke `tmp` dan dapat dipulihkan ke folder asal; isi `tmp` terhapus otomatis setelah **3 hari** (dicek saat aplikasi atau keyboard dibuka).

### Generator Kata Sandi (`pwd`)

Di folder `pwd`, urutan ikon aksi dari kiri ke kanan adalah **acak (generator)**, **subfolder**, dan **`+`**:

1. Ketuk ikon acak sekali (tanpa popup).
2. Sistem langsung membuat **26 kata sandi (A–Z)** berisi huruf kapital awal, konsonan kecil acak, angka panjang, dan akhiran `!` ke dalam tiga subfolder permanen berurutan **`8`**, **`12`**, dan **`24`** (`pwd/8`, `pwd/12`, `pwd/24`).
3. Huruf awal yang sudah ada di subfolder tujuan dilewati otomatis agar tidak menimpa sandi lama.

- **Subfolder permanen (`pwd/8`, `pwd/12`, `pwd/24`)** beserta isinya tidak dapat dihapus, diganti nama, atau dipindah keluar/masuk, tetapi Anda tetap bisa menambah sandi manual lewat tombol **`+`**.
- Jika ketiga subfolder sudah lengkap 26 huruf A–Z, ikon generator disembunyikan otomatis.
- Saat menyinkronkan berkas cadangan lain, sandi yang cocok dengan pola generator otomatis digabung ke subfolder panjang masing-masing.

### Bilah Saran & Aturan Folder

Saran muncul setelah Anda mengetik minimal **3 karakter** (tidak tampil di kolom sandi kosong). Geser bilah saran ke kiri atau kanan jika muncul lebih dari 3 pilihan. Teks yang disisipkan selalu utuh tanpa menambah spasi otomatis, dengan tampilan hingga 3 baris yang menjaga bagian akhir teks panjang tetap terbaca.

- **Pintasan manual** (di luar `pwd`, `phrs`, `totp`): ketik 3 huruf awal pintasan (atau lengkap jika kurang dari 3 huruf).
- **`snip`**: entri baru atau suntingan minimal **8 karakter**.
- **`pwd`**: ketik `pwd` + huruf awal (tampil `…` + 3 karakter akhir di saran, diurutkan dari yang paling terakhir dipakai). Entri manual minimal **8 karakter**, mengetuk entri tidak membuka popup, dan tiap kartu punya ikon kotak salin di pojok kanan.
- **`num`**: ketik `num` untuk semua nomor, atau tambah 1 digit akhir (mis. `num6`). Minimal **8 digit**.
- **`env`**: ketik `env`, `env` + huruf awal (mis. `enva`), 3 karakter awal isi, atau pintasan manual (awal kosong, bisa diubah kapan saja). Saran hanya menampakkan 5 karakter pertama. Minimal **8 karakter**, tanpa subfolder, dan isi teks terkunci setelah disimpan.
- **`totp`**: ketik `totp` + huruf awal domain (mis. `totpg`, saran domain diurutkan dari yang paling terakhir dipakai), lalu ketuk domain di saran untuk memunculkan kode 6 digit langsung di bilah atas (atau tambah huruf awal email, mis. `totpgooglea`).

## Papan Klip & Tombol Cepat

### Papan Klip

- Teks yang disalin tersimpan sementara di memori selama **1 jam** (hilang jika proses keyboard dihentikan sistem).
- Ketuk kartu untuk menempel teks, atau ketuk ikon petir di pojok kanan bawah kartu untuk menyimpannya langsung ke folder `snip`.

### Tombol Ctrl & Navigasi

- **Ctrl sekali ketuk**: pilih **A** (pilih semua), **C** (salin), **X** (potong), **V** (tempel), atau **S** (simpan berkas); mati otomatis setelah satu aksi, atau ketuk Ctrl lagi untuk membatalkan.
- **Simbol & angka**: ketuk `?123` untuk membuka panel simbol (tetap terbuka saat mengetik berurutan); ketuk `ABC` untuk kembali ke huruf.
- **Kursor & tanda baca cepat**: geser tombol **Spasi** ke kiri/kanan untuk menggeser kursor, tahan **titik (`.`)** untuk membuka 16 simbol cepat, dan tahan **Hapus** untuk menghapus berulang.
- **Mode melayang**: ketuk ikon melayang di bilah atas untuk memperkecil keyboard dan menggeser posisinya lewat pegangan.

## Cadangan Perangkat

Seluruh kamus pribadi dan akun A2F tersimpan offline dalam satu berkas terenkripsi OpenPGP (`keyboard_backup_pgp/keyboard.pgp`):

1. Buka **Setelan → Cadangan Perangkat**, lalu pilih folder penyimpanan.
2. Masukkan kata sandi cadangan (spasi di awal/akhir diabaikan), lalu ketuk **Buka & sinkronkan**.
3. Untuk memulihkan di perangkat lain, salin berkas `keyboard.pgp` ke folder yang dipilih lalu masukkan kata sandi yang sama.

- Sinkronisasi menggabung data secara aman tanpa menimpa cadangan yang ada saat data lokal kosong, dan dapat dihentikan kapan saja lewat **Kunci cadangan**.
- Berkas memakai enkripsi simetris AES-256 OpenPGP berisi JSON standar yang juga dapat dibuka dengan OpenKeychain, GnuPG, atau Kleopatra. Berkas yang rusak atau diubah tidak sah diabaikan demi menjaga data lokal.

## Jika Ada Masalah

- **"Kata sandi salah atau berkas OpenPGP rusak. Data lokal dipertahankan."** — periksa kembali kata sandi beserta huruf besar/kecilnya.
- **"Folder tidak dapat dibaca. Pilih lagi folder cadangan."** — pilih ulang folder cadangan di Setelan.
- **Keyboard tidak muncul** — pastikan Keyboard sudah diaktifkan dan dipilih sebagai keyboard utama sistem.
