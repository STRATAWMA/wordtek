#!/usr/bin/env bash
# Build libtdjson.so for Android from source.
#
# Prerequisites, all of which the script expects to already be in place:
#   * Android NDK under /opt/android-sdk/ndk/
#   * TDLib checkout at /opt/src/td, OpenSSL checkout at /opt/src/openssl
#   * a host build of TDLib's `prepare_cross_compiling` target, which generates
#     the TL sources:
#         cd /opt/src/td && mkdir build-native && cd build-native
#         cmake -GNinja -DCMAKE_BUILD_TYPE=Release ..
#         cmake --build . --target prepare_cross_compiling -j4
#     (needs gperf, php, libssl-dev, zlib1g-dev on the host)
#
# Two stages, in this order:
#   1. OpenSSL, cross-compiled static, because TDLib links it directly;
#   2. TDLib's tdjson target, against that OpenSSL.
#
# The result is ~477 MB unstripped; strip it before shipping:
#   llvm-strip --strip-unneeded libtdjson.so   # -> ~27 MB
# then copy it to app/src/main/jniLibs/<abi>/libtdjson.so.
#
# A static C++ runtime is used on purpose, so the finished library needs only
# libc/libm/libdl/libz/liblog and no libc++_shared.so has to be shipped.
set -euo pipefail

NDK="$(ls -d /opt/android-sdk/ndk/* | head -1)"
API=24
ABI=arm64-v8a
PREFIX=/opt/src/openssl-android-$ABI
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64"

echo "### NDK  : $NDK"
echo "### ABI  : $ABI (API $API)"
export ANDROID_NDK_ROOT="$NDK"
export PATH="$TOOLCHAIN/bin:$PATH"

# ------------------------------------------------------------------ OpenSSL
if [ ! -f "$PREFIX/lib/libcrypto.a" ]; then
  echo "### [1/2] OpenSSL -> $PREFIX"
  cd /opt/src/openssl
  make clean >/dev/null 2>&1 || true
  ./Configure android-arm64 -D__ANDROID_API__=$API \
      no-shared no-tests \
      --prefix="$PREFIX" --openssldir="$PREFIX" >/dev/null
  make -j4 build_libs
  make install_dev >/dev/null
  echo "### OpenSSL selesai: $(ls -l $PREFIX/lib/libcrypto.a | awk '{print $5}') byte"
else
  echo "### [1/2] OpenSSL sudah ada, dilewati"
fi

# ------------------------------------------------------------------- TDLib
echo "### [2/2] TDLib tdjson"
cd /opt/src/td
rm -rf "build-android-$ABI"
mkdir -p "build-android-$ABI"
cd "build-android-$ABI"

cmake -GNinja \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="$ABI" \
  -DANDROID_PLATFORM="android-$API" \
  -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=MinSizeRel \
  -DOPENSSL_ROOT_DIR="$PREFIX" \
  -DOPENSSL_INCLUDE_DIR="$PREFIX/include" \
  -DOPENSSL_CRYPTO_LIBRARY="$PREFIX/lib/libcrypto.a" \
  -DOPENSSL_SSL_LIBRARY="$PREFIX/lib/libssl.a" \
  -DOPENSSL_USE_STATIC_LIBS=TRUE \
  -DTD_ENABLE_LTO=OFF \
  .. 2>&1 | tail -12

# -j3 rather than -j4: the generated TdApi translation units are memory-hungry
# and this container has 15 GB across 4 cores.
cmake --build . --target tdjson -j3

echo "### HASIL"
find . -name "libtdjson.so" -exec ls -l {} \;
