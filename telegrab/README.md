# TeleGrab

Aplikasi Android serba-guna untuk **mengunduh berkas dari Telegram**, lengkap
dengan **file explorer**, **penampil berkas bawaan**, **pencari duplikat**, dan
**web browser** — supaya tidak perlu berpindah-pindah aplikasi.

Antarmuka dalam Bahasa Indonesia. `minSdk 24` (Android 7.0) — `targetSdk 35`.

---

## Fitur

### 1. Unduhan Telegram
* Masuk dengan nomor telepon, kode verifikasi, password dua langkah, atau QR
  dari perangkat lain.
* Daftar seluruh chat dengan filter **Pribadi / Bot / Grup / Channel** dan
  pencarian nama.
* Pilih chat mana saja — satu, beberapa, atau semuanya sekaligus.
* Pilih tipe berkas yang dicari: foto, video, dokumen, musik, pesan suara, GIF,
  video bulat.
* Saring menurut ukuran minimum, rentang tanggal, dan kata kunci pada nama atau
  caption.
* Hasil pemindaian muncul bertahap, jadi unduhan bisa dimulai sebelum
  pemindaian selesai.
* Antrean unduhan: paralel (1–6 berkas), jeda/lanjut, ulangi yang gagal,
  progres dan kecepatan per berkas, berjalan terus di latar belakang lewat
  *foreground service*.
* **Lewati berkas yang sudah pernah diunduh** — dua lapis: id unik Telegram
  (gratis, sebelum mengunduh) dan hash isi berkas (menangkap kiriman ulang
  dengan id berbeda).
* Susunan folder bisa dipilih: satu folder, per chat, per tipe, per chat+tipe,
  atau per bulan.
* **Sembunyikan dari galeri** (bawaan aktif): foto dan video hasil unduhan tidak
  muncul di aplikasi galeri. Caranya dengan menulis berkas langsung ke
  filesystem di samping penanda `.nomedia`, bukan mendaftarkannya ke MediaStore
  — karena pendaftaran itulah yang membuat berkas tampil di galeri. Berkasnya
  tetap ada dan bisa dibuka lewat tab Berkas.
* Folder tujuan bebas lewat Storage Access Framework, atau `Download/TeleGrab`
  secara bawaan.

### 2. File Explorer
* Jelajah penyimpanan internal, kartu SD, root filesystem (`/`), dan pintasan
  (Download, DCIM/Camera, Pictures, Movies, Music, Documents, Media aplikasi,
  folder aplikasi).
* **Status akses** ditampilkan terus terang di Pengaturan → Akses sistem, dan
  folder yang ditolak menyebutkan penyebab sebenarnya: kurang izin, dikunci
  Android, atau memang butuh root. Ketiganya beda penanganan.
* **Akses root opsional.** Sebagian besar `/` (misalnya `/system`, `/proc`,
  `/sys`, `/vendor`) sudah terbaca tanpa root. Untuk folder yang ditolak,
  aplikasi bisa membacanya lewat `su` bila HP sudah di-root — ini tidak memberi
  hak apa pun dengan sendirinya: perlu HP yang memang sudah di-root oleh
  pemiliknya, dan aplikasi superuser tetap meminta izin lebih dulu. Di HP
  standar pilihan ini tidak berpengaruh dan aplikasi mengatakannya terus
  terang.
* Tampilan daftar atau petak, dengan pratinjau foto dan bingkai pertama video.
* Urutkan menurut nama, ukuran, tanggal, atau tipe — naik/turun; folder selalu
  di atas.
* Saring menurut tipe berkas, tampilkan/sembunyikan berkas tersembunyi.
* Pencarian di folder aktif maupun rekursif ke seluruh sub-folder.
* Operasi berkas: ubah nama, hapus, salin, potong/tempel, buat folder, bagikan.
  Pilih banyak sekaligus dengan tekan-lama.
* Indikator pemakaian penyimpanan per volume.

### 3. Penampil berkas bawaan
| Jenis | Didukung |
|---|---|
| Foto | JPG, PNG, WebP, GIF animasi, BMP, HEIC/HEIF, AVIF — cubit untuk zoom, geser, ketuk dua kali |
| Video | MP4, MKV, WebM, AVI, MOV, 3GP, TS, FLV, WMV — lewat ExoPlayer |
| Audio | MP3, M4A, AAC, OGG, Opus, WAV, FLAC, AMR |
| Dokumen | PDF (penampil halaman bawaan Android, render bertahap) |
| Teks & kode | TXT, MD, LOG, CSV, JSON, XML, YAML, HTML, CSS, JS/TS, Kotlin, Java, C/C++, Python, Go, Rust, SQL, SRT, dan lainnya — dengan nomor baris |
| Arsip | ZIP, APK, JAR — daftar isi beserta rasio kompresi |

Format di luar daftar itu ditawarkan untuk dibuka dengan aplikasi lain.

### 4. Pencari duplikat
Mencari berkas yang **isinya identik walau namanya berbeda**.

Perbandingan bertahap supaya tetap cepat di galeri besar:

1. **ukuran** — gratis, berkas beda panjang mustahil sama;
2. **sidik jari parsial** — 64 KB awal + 64 KB akhir, menyingkirkan kandidat
   setelah ±128 KB saja;
3. **SHA-256 penuh** — hanya untuk yang lolos dua tahap di atas.

Hasil dikelompokkan, dengan tombol **pilih otomatis**: simpan yang paling lama,
paling baru, paling dekat ke folder utama, atau nama paling awal. Setiap
kelompok dijamin menyisakan satu salinan. Penghapusan selalu lewat konfirmasi.

### 5. Proxy & jaringan
* Tambah proxy dengan menempel tautan: `tg://proxy?...`, `https://t.me/proxy?...`,
  `socks5://user:pass@host:port`, `http://host:3128`, atau sekadar `host:port`.
* **Uji & pakai tercepat**: semua proxy diukur ping-nya serentak lewat TDLib,
  lalu yang paling cepat dipakai otomatis. Yang tidak menjawab ditandai
  "Tidak terjangkau".
* Berlaku untuk koneksi Telegram. Tab Browser hanya bisa memakai proxy tipe
  **HTTP** — itu batasan WebView Android; proxy SOCKS/MTProto tetap jalan untuk
  Telegram sementara browser lewat koneksi langsung, dan aplikasi tidak
  berpura-pura sebaliknya.

**Tidak ada daftar server bawaan, dan itu disengaja.** Proxy maupun VPN melihat
lalu lintas yang melewatinya. Di HP yang sama ada sesi Telegram beserta nomor
telepon dan `api_hash` pemiliknya. Menyalurkan semua itu lewat operator gratis
yang tidak bisa diverifikasi adalah risiko nyata — layanan "gratis" di bidang ini
lazimnya dibiayai dari mencatat dan menjual lalu lintas tersebut. Jadi server
dipilih sendiri oleh pengguna, bukan dibawa aplikasi.

### 6. Web Browser
* Tab ganda, markah, riwayat, saran alamat.
* Mesin pencari bisa dipilih: Google, Bing, DuckDuckGo, Brave.
* SafeSearch mati secara bawaan (`safe=off`, `adlt=off`, `kp=-2`,
  `safesearch=off` sesuai mesinnya), bisa dinyalakan lagi di Pengaturan.
  Ini permintaan ke mesin pencari — jaringan, DNS, atau akun yang sedang login
  masih bisa memaksanya aktif dari sisi server.
* Video HTML5 bisa layar penuh, otomatis berputar ke lanskap, bilah sistem
  disembunyikan, dan tombol Kembali keluar dari layar penuh dulu.
* Mode gelap untuk isi halaman, mode desktop, JavaScript bisa dimatikan.
* Unduhan halaman masuk ke `Download/TeleGrab` lewat DownloadManager bawaan
  Android (sudah resumable dan punya notifikasi sistem).
* Cookie pihak ketiga dimatikan; akses berkas lokal dari halaman dimatikan.

---

## Membangun

```bash
git clone <repo>
cd telegrab
echo "sdk.dir=/path/ke/android-sdk" > local.properties
./gradlew :app:assembleRelease
```

APK ada di `app/build/outputs/apk/release/app-release.apk`.

### Menandatangani untuk rilis

Tanpa konfigurasi apa pun, build release memakai kunci debug — tetap bisa
di-install. Untuk kunci sendiri, tambahkan ke `local.properties`:

```properties
RELEASE_STORE_FILE=/path/ke/keystore.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
```

### TDLib

Bagian Telegram butuh `libtdjson.so`, yang **tidak ikut di repo ini**.
Lihat [docs/TDLIB.md](docs/TDLIB.md). Tanpa pustaka itu aplikasi tetap
ter-build dan ter-install; explorer, penampil, pencari duplikat, dan browser
jalan penuh, sedangkan tab Telegram menampilkan petunjuk pemasangan.

### api_id / api_hash

Ambil sendiri di <https://my.telegram.org> → **API development tools**, lalu
isikan lewat tab **Pengaturan** di aplikasi (atau saat build lewat
`local.properties`).

---

## Menguji

```bash
./gradlew :app:testDebugUnitTest
```

---

## Susunan kode

```
app/src/main/
├── cpp/                     jembatan JNI tipis ke TDLib (JSON interface)
└── java/com/wordtek/telegrab/
    ├── core/                utilitas murni: format, tipe berkas, hashing
    ├── tdlib/               klien TDLib: koneksi, login, korelasi request
    ├── data/                model, pengaturan, repositori chat & media
    ├── download/            antrean, penyimpan berkas, catatan, service
    ├── explorer/            daftar folder, operasi berkas, pencari duplikat
    ├── browser/             markah, riwayat, penanganan URL
    └── ui/                  Compose: satu paket per modul
```

Prinsip yang dipakai: logika murni dipisah dari Android supaya bisa diuji
tanpa perangkat (`core/`, `data/MediaExtractor`, `explorer/DuplicateFinder`,
`browser/UrlUtils`), dan setiap modul berdiri sendiri.

---

## Catatan & batasan

* **Konten yang dibatasi.** Chat, grup, atau channel yang mengaktifkan
  *restrict saving content* tidak bisa diunduh. Aplikasi menghormati flag
  `can_be_saved` dari TDLib dan melewatinya, sama seperti aplikasi Telegram
  resmi. Ini keputusan yang disengaja dan tidak akan dibuatkan jalan pintas:
  flag itu dipasang oleh pemilik konten, bukan oleh aplikasi ini. Kalau
  channel-nya milik Anda sendiri, matikan "Restrict Saving Content" di
  pengaturan channel dan unduhan langsung jalan.
* **Batas laju Telegram.** Pemindaian chat besar sengaja bertahap dan akan
  menunggu bila server meminta (`FLOOD_WAIT`).
* **Akses semua berkas.** Di Android 11+ file explorer hanya bisa melihat
  seluruh penyimpanan setelah izin *All files access* diberikan. Tanpa itu,
  unduhan tetap jalan (lewat MediaStore/SAF) tetapi penjelajahan terbatas pada
  folder milik aplikasi. Aplikasi meminta izin ini hanya dari tab Berkas.
* **RAR dan 7z** belum punya penampil isi bawaan.
