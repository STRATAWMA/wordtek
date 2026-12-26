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

Butuh Linux/macOS, Android NDK, CMake, dan ±1–3 jam.

```bash
git clone https://github.com/tdlib/td.git
cd td/example/android
# Edit check-environment.sh / build.sh bila perlu, lalu:
./build.sh
```

Script resmi Telegram itu mengunduh NDK + OpenSSL, meng-compile TDLib untuk
semua ABI, dan menghasilkan `tdlib/libs/<abi>/libtdjson.so`. Salin file-nya ke
`app/src/main/jniLibs/<abi>/`.

Dokumentasi resmi: <https://tdlib.github.io/td/build.html> (pilih target Android).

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
