# Memasang TDLib (`libtdjson.so`)

Bagian **Telegram** dari aplikasi ini berjalan di atas [TDLib](https://core.telegram.org/tdlib),
library resmi Telegram. TDLib adalah library native (C++) dan **tidak ikut
dibundel** di repo ini, karena:

* binary-nya besar (±40 MB per ABI),
* dan sebaiknya Anda pakai build dari sumber resmi, bukan dari pihak ketiga —
  library ini memegang kredensial akun Telegram Anda.

Aplikasi tetap bisa di-build dan di-install tanpa TDLib. Tanpa library ini:

| Modul | Status tanpa TDLib |
|---|---|
| File Explorer | jalan penuh |
| Viewer (foto/video/audio/PDF/teks/arsip) | jalan penuh |
| Pemindai duplikat | jalan penuh |
| Web Browser | jalan penuh |
| Tab Telegram | menampilkan pesan "TDLib belum terpasang" |

## Letak file

Taruh `libtdjson.so` per-ABI di sini:

```
app/src/main/jniLibs/arm64-v8a/libtdjson.so      <- wajib (hampir semua HP modern)
app/src/main/jniLibs/armeabi-v7a/libtdjson.so    <- opsional (HP 32-bit lama)
app/src/main/jniLibs/x86_64/libtdjson.so         <- opsional (emulator)
```

Build Gradle mendeteksinya otomatis: kalau ada, modul native ikut di-compile dan
`BuildConfig.TDLIB_BUNDLED` jadi `true`; kalau tidak ada, build tetap sukses.
Jadi tidak ada yang perlu diubah di `build.gradle.kts`.

Beberapa build TDLib juga butuh `libc++_shared.so` di folder ABI yang sama.
Kalau aplikasi crash saat membuka tab Telegram dengan pesan
`dlopen failed: library "libc++_shared.so" not found`, salin file itu juga.

## Cara 1 — build sendiri dari sumber resmi (disarankan)

Repo ini sudah menyertakan `tools/build-tdlib-android.sh`, yang dipakai untuk
menghasilkan `libtdjson.so` arm64-v8a yang ikut di rilis ini. Baca komentar di
awal skrip untuk prasyaratnya; ringkasnya:

```bash
apt-get install -y gperf php libssl-dev zlib1g-dev cmake ninja-build
sdkmanager --install "ndk;27.2.12479018"

git clone --depth 1 https://github.com/tdlib/td.git /opt/src/td
git clone --depth 1 --branch openssl-3.0.15 \
    https://github.com/openssl/openssl.git /opt/src/openssl

# Tahap wajib: generate sumber TL di host dulu.
cd /opt/src/td && mkdir build-native && cd build-native
cmake -GNinja -DCMAKE_BUILD_TYPE=Release ..
cmake --build . --target prepare_cross_compiling -j4

# Lalu cross-compile.
/path/ke/tools/build-tdlib-android.sh
```

Hasilnya ±477 MB karena masih bersimbol debug. Strip dulu:

```bash
$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip \
    --strip-unneeded libtdjson.so        # jadi ±27 MB
```

Lalu salin ke `app/src/main/jniLibs/arm64-v8a/libtdjson.so`.

Waktu build di mesin 4 inti: OpenSSL ±2 menit, TDLib ±17 menit.

Dokumentasi resmi: <https://tdlib.github.io/td/build.html> (pilih target Android).

### Memverifikasi hasilnya

```bash
llvm-nm -D --defined-only libtdjson.so | grep -E "td_(create_client_id|send|receive|execute)"
llvm-readelf -d libtdjson.so | grep NEEDED
```

Keempat simbol itu wajib ada — jembatan JNI memanggilnya. Daftar `NEEDED`
seharusnya hanya berisi `libdl`, `libz`, `liblog`, `libm`, `libc`; kalau ada
`libc++_shared.so`, berkas itu harus ikut disalin ke folder ABI yang sama.

## Cara 2 — ambil dari AAR prebuilt

Kalau Anda sudah punya `.aar` TDLib (AAR hanyalah zip):

```bash
./tools/install-tdlib.sh /path/ke/tdlib.aar
```

Script itu mengekstrak `jni/<abi>/libtdjson.so` dari AAR dan menaruhnya di
tempat yang benar. Periksa dulu asal-usul AAR-nya.

## api_id dan api_hash

TDLib menolak jalan tanpa kredensial aplikasi. Ambil milik Anda sendiri — gratis —
di <https://my.telegram.org> → **API development tools**.

Dua cara memasukkannya:

1. **Lewat Settings di aplikasi** (paling gampang, tidak perlu rebuild).
2. **Saat build**, taruh di `local.properties`:

   ```properties
   TELEGRAM_API_ID=123456
   TELEGRAM_API_HASH=abcdef0123456789abcdef0123456789
   ```

   File `local.properties` tidak ikut ter-commit (sudah ada di `.gitignore`).

## Catatan soal batasan Telegram

* Chat/grup yang mengaktifkan **"restrict saving content"** tidak bisa diunduh.
  Aplikasi ini menghormati flag `can_be_saved` dari TDLib dan melewati chat
  seperti itu — sama seperti aplikasi Telegram resmi. Pengaturannya ada di
  Settings ("Hormati batasan simpan konten") kalau Anda perlu melihat alasannya
  di daftar, tapi file-nya tetap tidak diunduh.
* Telegram membatasi laju permintaan (`FLOOD_WAIT`). Pemindaian chat besar
  sengaja dibuat bertahap dan akan menunggu bila diminta server.
