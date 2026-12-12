---
nama: Keyboard
ringkas: Keyboard Android yang ringan, dengan tombol Ctrl, papan klip, kamus pribadi, dan cadangan ke folder pilihan Anda.
ikon: ikon.png
urutan: 1
---

# Panduan Keyboard

Keyboard adalah keyboard Android yang ringan dan cepat. Ada tombol Ctrl di baris bawah, papan klip, kamus pribadi, dan cadangan kamus ke perangkat Anda.

## Mengaktifkan Keyboard

1. Buka aplikasi Keyboard, lalu masuk ke Setelan.
2. Aktifkan Keyboard di pengaturan Bahasa dan masukan Android, lalu nyalakan.
3. Kembali ke aplikasi, pilih Keyboard sebagai keyboard utama.
4. Coba mengetik di kolom uji yang ada di Setelan.

## Kamus pribadi

- Ada tujuh folder utama yang selalu tampil di urutan atas: snip, pwd, phrs, num, totp, env, dan tmp. Folder utama tidak bisa diganti nama atau dihapus.
- Folder pwd dan snip bisa punya subfolder. Buka pwd atau snip, ketuk Subfolder, lalu beri nama. Tekan lama entri untuk memilihnya, ketuk ikon pindah, lalu pilih folder tujuan: subfolder lain atau kembali ke folder utama. Entri di subfolder tampil saat subfolder dibuka dan saat mencari.
- Subfolder bisa diganti nama lewat menu di kartunya. Menghapus subfolder memindahkan isinya ke tmp, dan subfolder itu tampil sebagai kartu di tmp. Ketuk kartunya untuk melihat isinya. Saat dipulihkan, entri kembali ke subfolder yang sama di folder utamanya (pwd atau snip), dan subfolder itu dibuat ulang.
- Tombol di baris folder hanya berupa ikon. Ikon folder terbuka membuat subfolder (di pwd dan snip), ikon + menambah kata, dan ikon acak (hanya di pwd) membuka generator kata sandi.
- Generator kata sandi: buka pwd, ketuk ikon acak, lalu pilih panjang 10 sampai 15 dan folder tujuan. Folder tujuan bisa folder utama yang menerima kata sandi (snip, pwd, folder kustom) atau subfolder pwd dan snip. Simpan aktif setelah folder tujuan dipilih. Setiap batch berisi 26 kata sandi: huruf awal A sampai Z, huruf kecil acak, satu angka, dan satu simbol dari ! - _. Kata sandi yang sudah ada di folder tujuan dilewati, dan jumlah yang tersimpan dan dilewati ditampilkan.
- Menghapus entri berarti memindahkannya ke tmp. Entri di tmp bisa dipulihkan. Entri di tmp dihapus otomatis 7 hari setelah masuk ke sana.
- Saran kata muncul setelah Anda mengetik minimal 3 karakter.
- Saran hingga 15 karakter tampil satu baris. Saran lebih dari 20 karakter tampil dengan 10 karakter pertama di baris pertama, lalu … dan 8 karakter terakhir di baris kedua. Teks yang disisipkan tetap utuh.

**Pintasan** adalah ketikan singkat yang memunculkan entri di bilah saran:

- Kata sandi di folder pwd: ketik pwd lalu huruf awal entri. Semua entri dengan huruf awal yang sama berbagi pintasan.
- Nomor di folder num: ketik num untuk melihat semua nomor. Ketik num lalu 1 digit terakhir nomor (mis. num6) untuk menyaring nomor yang berakhiran 6. Nomor baru harus minimal 10 digit.
- Kredensial di folder env: ketik env, lalu domain situs, lalu huruf pertama email. Contoh: envgithubb untuk email yang diawali b dengan situs github.com. Ketik env saja untuk melihat semua kredensial.
- Akun di folder totp: pola yang sama dengan env, diawali totp. Ketik totp lalu domain (mis. totpgoogle) untuk semua akun di domain itu. Tambahkan huruf pertama email (mis. totpgooglea) untuk satu akun.

Pintasan tidak mengganti teks otomatis. Entri muncul di bilah saran, lalu ketuk untuk memasukkannya. Kata sandi dan kredensial tidak muncul saat kolom masih kosong.

## Papan klip

Teks yang Anda salin tersimpan di panel Papan Klip. Riwayat ini hanya ada di memori. Riwayat tidak hilang saat aplikasi ditutup, dan dibersihkan otomatis 2 jam setelah teks disalin. Riwayat bisa hilang jika Android menghentikan proses keyboard, misalnya saat memori ponsel hampir penuh.

## Tombol Ctrl

1. Ketuk Ctrl sekali. Ctrl aktif untuk satu kombinasi.
2. Ketuk satu huruf:
   - A: pilih semua
   - C: salin
   - X: potong
   - V: tempel
3. Ctrl mati otomatis setelah satu huruf, tombol Hapus, Spasi, atau Enter. Ketuk Ctrl lagi untuk mematikannya seketika.

## Simbol

Ketuk ?123 untuk membuka panel simbol. Panel berisi angka dan simbol.

Secara default, mengetuk simbol tidak menutup panel simbol, jadi Anda bisa mengetik beberapa simbol berurutan. Keyboard kembali ke huruf setelah Anda menekan Spasi. Ketuk ABC untuk kembali ke huruf kapan saja. Tombol kunci di awal baris ketiga panel simbol menahan panel tetap terbuka saat Spasi ditekan. Ketuk kunci lagi untuk membukanya.

Geser tombol Spasi ke kiri atau kanan untuk menggerakkan kursor. Ketuk dua kali tombol spasi untuk menambahkan titik diikuti satu spasi. Tombol di baris bawah adalah koma. Tahan tombol Hapus untuk menghapus terus-menerus.

## Mode melayang

Ketuk ikon mode melayang di bilah atas. Keyboard jadi lebih kecil dan bisa digeser ke posisi mana pun di layar. Geser pegangannya untuk memindahkan posisi.

## Cadangan perangkat

Cadangan menyimpan kamus pribadi dan akun A2F dalam satu berkas terenkripsi. Cadangan bekerja sepenuhnya di perangkat Anda.

1. Buka Setelan, lalu Cadangan Perangkat.
2. Pilih folder di penyimpanan perangkat. Keyboard membuat subfolder keyboard_backup_vxenc di dalamnya.
3. Masukkan kata sandi cadangan, lalu ketuk Buka dan sinkronkan.

Berkas cadangannya bernama keyboard.vxenc. Untuk memulihkan di perangkat lain, letakkan berkas itu di folder yang sama, pilih folder itu, lalu masukkan kata sandi yang sama.

- Entri yang ada di perangkat digabung. Entri lokal yang tidak ada di berkas tetap aman.
- Sinkron otomatis berjalan selama cadangan terbuka. Ketuk Kunci cadangan untuk menghentikannya.
- Spasi di awal dan akhir kata sandi diabaikan. Spasi di tengah tetap dipakai.
- Simpan kata sandi cadangan di tempat yang aman. Tanpa kata sandi itu, berkas cadangan tidak bisa dibuka.

## Format berkas cadangan

Berkas keyboard.vxenc memakai format VXENC. Di dalamnya ada data kamus dan akun A2F dalam format JSON, lalu seluruhnya dienkripsi dengan kata sandi cadangan.

Setelah dibuka, Keyboard memeriksa struktur datanya: nama format, daftar folder, dan aturan isi tiap entri, termasuk entri yang tidak boleh duplikat. Berkas yang tidak sesuai ditolak, walaupun kata sandinya benar. Format VXENC sendiri hanya memastikan kata sandinya benar dan berkasnya utuh.

## Berkas VXENC

Menu Berkas VXENC di Setelan bisa mengenkripsi, mendekripsi, dan mengganti sandi berkas VXENC di perangkat Anda. Berkas tidak dikirim ke mana pun.

1. Buka Setelan, lalu ketuk Berkas VXENC.
2. Pilih mode di bagian atas: Enkripsi, Dekripsi, atau Ganti sandi.
3. Ketuk Pilih berkas, lalu isi sandi sesuai mode.
4. Ketuk tombol di bagian bawah, lalu pilih tempat menyimpan hasilnya.

- Enkripsi: berkas biasa menjadi berkas VXENC. Sandi baru minimal 8 karakter.
- Dekripsi: berkas VXENC menjadi berkas biasa. Sandi harus sama dengan sandi saat enkripsi.
- Ganti sandi: berkas VXENC dibuka dengan sandi lama, lalu disimpan sebagai berkas baru dengan sandi baru. Berkas asli tidak diubah.
- Hasil diperiksa ulang setelah disimpan. Jika tidak sama, Keyboard memberi tahu dan berkas tidak dianggap tersimpan.
- Berkas dibatasi sampai 16 MiB. Sandi dan isi berkas tidak disimpan setelah layar ditutup.

## Jika ada masalah

- **"Kata sandi salah atau berkas rusak"**: periksa lagi kata sandi, termasuk huruf besar dan kecil.
- **"Folder tidak dapat dibaca"**: pilih lagi folder cadangan di Setelan.
- **Keyboard tidak muncul**: pastikan Keyboard sudah diaktifkan dan dipilih sebagai keyboard utama.
