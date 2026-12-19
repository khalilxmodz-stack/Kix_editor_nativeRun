#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ARCHIVE="$ROOT_DIR/KIX_Compiler_v0.50.3.zip"
WORK_ROOT="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/kix-compiler-v0.50.3"
OUTPUT="$ROOT_DIR/build/armv7"

if [[ ! -f "$ARCHIVE" ]]; then
  echo "KIX compiler archive not found: $ARCHIVE" >&2
  exit 1
fi

rm -rf "$WORK_ROOT" "$OUTPUT"
mkdir -p "$WORK_ROOT" "$OUTPUT/host" "$OUTPUT/armv7"
unzip -q "$ARCHIVE" -d "$WORK_ROOT"

API_HEADER="$(find "$WORK_ROOT" -type f -name kx_compiler_api.hpp -print -quit)"
if [[ -z "$API_HEADER" ]]; then
  echo "KIX v0.50.3 archive is missing kx_compiler_api.hpp." >&2
  exit 1
fi
COMPILER_DIR="$(dirname "$API_HEADER")"
if [[ ! -f "$COMPILER_DIR/main.cpp" || ! -f "$COMPILER_DIR/kx_llvm_emitter.hpp" ]]; then
  echo "KIX v0.50.3 archive does not contain the expected compiler sources." >&2
  exit 1
fi

# Git archives may not retain executable bits for shell scripts.
find "$COMPILER_DIR" -type f -name '*.sh' -exec chmod +x {} +

# The archived emitter uses LLVM overflow intrinsics without explicit declarations.
# Add the canonical declarations so Android NDK Clang accepts the generated IR.
python3 - "$COMPILER_DIR/kx_llvm_emitter.hpp" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
source = path.read_text()
needle = 'declare void @llvm.trap()\\n";'
injected = """
  const char* overflowTypes[] = {"i8", "i16", "i32", "i64"};
  const char* overflowOps[] = {"sadd", "ssub", "smul", "uadd", "usub", "umul"};
  for (const char* type : overflowTypes) {
    for (const char* op : overflowOps) {
      ir << "declare { " << type << ", i1 } @llvm." << op
         << ".with.overflow." << type << "(" << type << ", " << type << ")\\n";
    }
  }
"""
if needle in source:
    path.write_text(source.replace(needle, needle + injected, 1))
    print("Patched legacy LLVM overflow intrinsic declarations.")
else:
    print("KIX v0.50.3 emitter already handles overflow intrinsic declarations; no compatibility patch needed.")
PY

cd "$COMPILER_DIR"
echo "== Build the KIX compiler for the Linux runner =="
sh build.sh
./kx --version | grep -F "KIX Compiler v0.50.3"

echo "== Run the KIX host regression suite =="
sh test.sh

echo "== Verify and execute a native KIX smoke program =="
./kx examples/direct_smoke.kx --direct-ir --verify-llvm -O0 \
  --artifact-prefix "$OUTPUT/host/direct_smoke"
HOST_OUTPUT="$("$OUTPUT/host/direct_smoke")"
printf '%s\n' "$HOST_OUTPUT"
printf '%s\n' "$HOST_OUTPUT" | grep -F "42" >/dev/null

ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
NDK_VERSION="27.2.12479018"
NDK_ROOT="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/$NDK_VERSION}"
NDK_BIN="$NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin"
ANDROID_CLANG="$NDK_BIN/clang"

if [[ ! -x "$ANDROID_CLANG" ]]; then
  echo "Android NDK Clang not found: $ANDROID_CLANG" >&2
  exit 1
fi

TARGET="armv7a-linux-androideabi23"
export KX_CLANG="$ANDROID_CLANG"

echo "== Cross-compile KIX programs for Android ARMv7 =="
./kx examples/direct_smoke.kx --direct-ir --verify-llvm \
  --target "$TARGET" --cpu cortex-a8 --float-abi softfp \
  --emit-object --artifact-prefix "$OUTPUT/armv7/kix_smoke" -O2

./kx examples/direct_armv7_abi.kx --direct-ir --verify-llvm \
  --target "$TARGET" --cpu cortex-a8 --float-abi softfp \
  --emit-object --artifact-prefix "$OUTPUT/armv7/armv7_abi" -O2

echo "== Link Android ARMv7 executables with the NDK sysroot =="
"$ANDROID_CLANG" --target="$TARGET" --sysroot="$NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/sysroot" \
  -march=armv7-a -mfloat-abi=softfp -fPIE -pie -Wl,--no-undefined \
  "$OUTPUT/armv7/kix_smoke.o" -o "$OUTPUT/armv7/kix-smoke-android-armv7"

"$ANDROID_CLANG" --target="$TARGET" --sysroot="$NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/sysroot" \
  -march=armv7-a -mfloat-abi=softfp -fPIE -pie -Wl,--no-undefined \
  "$OUTPUT/armv7/armv7_abi.o" -o "$OUTPUT/armv7/armv7-abi-android-armv7"

echo "== Link a JNI-loadable Android ARMv7 shared program library =="
"$ANDROID_CLANG" --target="$TARGET" --sysroot="$NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/sysroot" \
  -march=armv7-a -mfloat-abi=softfp -shared -fPIC -Wl,-u,main -Wl,--export-dynamic-symbol=main \
  "$OUTPUT/armv7/kix_smoke.o" -o "$OUTPUT/armv7/kix-smoke-android-armv7.so"

echo "== Validate ARMv7 ELF output =="
for binary in \
  "$OUTPUT/armv7/kix_smoke.o" \
  "$OUTPUT/armv7/armv7_abi.o" \
  "$OUTPUT/armv7/kix-smoke-android-armv7" \
  "$OUTPUT/armv7/armv7-abi-android-armv7" \
  "$OUTPUT/armv7/kix-smoke-android-armv7.so"; do
  readelf -h "$binary" | grep -q "Class:.*ELF32"
  readelf -h "$binary" | grep -q "Machine:.*ARM"
  file "$binary"
done
readelf -h "$OUTPUT/armv7/kix-smoke-android-armv7.so" | grep -q "Type:.*DYN"
readelf --dyn-syms "$OUTPUT/armv7/kix-smoke-android-armv7.so" | grep -Eq "FUNC.*GLOBAL.*main"

cat > "$OUTPUT/BUILD_INFO.txt" <<INFO
KIX compiler: v0.50.3
Build host: Linux x86_64 (GitHub Actions)
Android NDK: $NDK_VERSION
Target triple: $TARGET
CPU: cortex-a8
Float ABI: softfp
Outputs:
- armv7/kix_smoke.o
- armv7/armv7_abi.o
- armv7/kix-smoke-android-armv7
- armv7/armv7-abi-android-armv7
- armv7/kix-smoke-android-armv7.so (JNI/dlopen-loadable shared library)

The ARMv7 files are cross-compiled Android ELF artifacts.
They are not executed on the Linux x86_64 runner.
INFO

echo "KIX Linux-to-Android ARMv7 cross-build: PASS"
