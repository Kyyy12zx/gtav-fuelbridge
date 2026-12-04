#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
: "${ANDROID_NDK_HOME:=${ANDROID_NDK_ROOT:-}}"
if [[ -z "$ANDROID_NDK_HOME" || ! -f "$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" ]]; then
  echo "ERROR: Set ANDROID_NDK_HOME to an installed Android NDK." >&2
  exit 2
fi
BUILD="$ROOT/build/android-arm64"
OUT="$ROOT/jniLibs/arm64-v8a"
cmake -S "$ROOT/src/main/cpp" -B "$BUILD" \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-24 -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release
cmake --build "$BUILD" --config Release --parallel
mkdir -p "$OUT"
cp "$BUILD/libfuelbridge.so" "$OUT/libfuelbridge.so"
if command -v llvm-readelf >/dev/null 2>&1; then
  llvm-readelf -h "$OUT/libfuelbridge.so" | grep -q 'AArch64' || { echo 'ERROR: output is not AArch64' >&2; exit 3; }
fi
echo "Built: $OUT/libfuelbridge.so"
