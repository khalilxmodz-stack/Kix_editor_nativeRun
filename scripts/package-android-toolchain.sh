#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BUILD_DIR="$ROOT_DIR/build/termux-armv7-toolchain"
INDEX_FILE="$BUILD_DIR/Packages"
STAGE_DIR="$BUILD_DIR/extracted"
ASSET_DIR="$ROOT_DIR/app/src/main/assets"
ASSET_FILE="$ASSET_DIR/kix-toolchain-armv7.zip"
REPO="https://packages-cf.termux.dev/apt/termux-main"

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/debs" "$STAGE_DIR" "$ASSET_DIR"

echo "== Download Termux ARMv7 package index =="
curl --fail --location --retry 3 "$REPO/dists/stable/main/binary-arm/Packages" -o "$INDEX_FILE"

NDK_ROOT="${ANDROID_NDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}/ndk/27.2.12479018}"
if [[ ! -d "$NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/sysroot" ]]; then
  echo "Android NDK sysroot not found: $NDK_ROOT" >&2
  exit 1
fi

python3 - "$INDEX_FILE" "$BUILD_DIR/debs" "$STAGE_DIR" "$REPO" "$NDK_ROOT" "$ASSET_FILE" "$ROOT_DIR/scripts/kix_clang_wrapper.c" "$ROOT_DIR/scripts/kix_lld_wrapper.c" <<'PY'
import lzma
import os
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

index_path, deb_dir, stage_dir, repo, ndk_root, asset_path, clang_wrapper_source, lld_wrapper_source = sys.argv[1:]
deb_dir = Path(deb_dir)
stage_dir = Path(stage_dir)
asset_path = Path(asset_path)
ndk_sysroot = Path(ndk_root) / "toolchains/llvm/prebuilt/linux-x86_64/sysroot"

text = Path(index_path).read_text(encoding="utf-8")
packages = {}
for stanza in re.split(r"\n\s*\n", text):
    fields = {}
    current = None
    for line in stanza.splitlines():
        if line.startswith((" ", "\t")) and current:
            fields[current] += " " + line.strip()
        elif ": " in line:
            current, value = line.split(": ", 1)
            fields[current] = value
    name = fields.get("Package")
    if name and fields.get("Architecture") in ("arm", "all") and fields.get("Filename"):
        packages[name] = fields

required = ["clang", "lld", "llvm", "libllvm", "ndk-sysroot", "libcompiler-rt"]
queue = list(required)
selected = {}
system_dependencies = {"libc", "libm", "libdl", "liblog", "libandroid", "libz", "libstdc++"}

while queue:
    name = queue.pop()
    if name in selected:
        continue
    package = packages.get(name)
    if package is None:
        if name in system_dependencies:
            continue
        raise SystemExit(f"Required Termux ARM package not found: {name}")
    selected[name] = package
    for dependency in (package.get("Pre-Depends", "") + "," + package.get("Depends", "")).split(","):
        dependency = dependency.strip()
        if not dependency:
            continue
        alternatives = [part.strip() for part in dependency.split("|")]
        resolved = None
        for alternative in alternatives:
            match = re.match(r"([A-Za-z0-9+_.:-]+)", alternative)
            if match and match.group(1) in packages:
                resolved = match.group(1)
                break
            if match and match.group(1) in system_dependencies:
                resolved = match.group(1)
                break
        if resolved and resolved not in selected and resolved not in system_dependencies:
            queue.append(resolved)
        elif resolved is None:
            raise SystemExit(f"Cannot resolve dependency '{dependency}' required by {name}")

print("Resolved ARMv7 packages:")
for name, package in sorted(selected.items()):
    print(f"  {name} {package.get('Version', '?')}")

for name, package in sorted(selected.items()):
    filename = package["Filename"]
    destination = deb_dir / Path(filename).name
    if not destination.exists():
        url = repo + "/" + filename
        print(f"Downloading {name}...")
        subprocess.run(
            ["curl", "--fail", "--location", "--retry", "3",
             "--user-agent", "apt/2.7.14", url, "-o", str(destination)],
            check=True,
        )
    subprocess.run(["dpkg-deb", "-x", str(destination), str(stage_dir)], check=True)

prefix = stage_dir / "data/data/com.termux/files/usr"

# Termux Clang's Android ARMv7 driver requests these static runtime archives.
# They are shipped by the pinned Android NDK under Clang's resource directory,
# not inside the standalone NDK sysroot copied above.
ndk_clang_runtime_root = Path(ndk_root) / "toolchains/llvm/prebuilt/linux-x86_64/lib/clang"
unwind_candidates = sorted(ndk_clang_runtime_root.glob("*/lib/linux/arm/libunwind.a"))
atomic_candidates = sorted(ndk_clang_runtime_root.glob("*/lib/linux/arm/libatomic.a"))
if not unwind_candidates:
    raise SystemExit("Android NDK ARMv7 Clang runtime is missing libunwind.a")
if not atomic_candidates:
    raise SystemExit("Android NDK ARMv7 Clang runtime is missing libatomic.a")
(prefix / "lib").mkdir(parents=True, exist_ok=True)
shutil.copy2(unwind_candidates[-1], prefix / "lib/libunwind.a")
shutil.copy2(atomic_candidates[-1], prefix / "lib/libatomic.a")
for runtime_archive in ("libunwind.a", "libatomic.a"):
    archive_path = prefix / "lib" / runtime_archive
    if not archive_path.is_file() or archive_path.stat().st_size == 0:
        raise SystemExit(f"Failed to stage Android ARMv7 runtime archive: {runtime_archive}")
    print(f"Staged Android ARMv7 runtime: {archive_path} ({archive_path.stat().st_size} bytes)")

if not (prefix / "bin/clang").is_file():
    raise SystemExit("Termux ARMv7 clang executable was not installed")
if not (prefix / "bin/ld.lld").is_file():
    raise SystemExit("Termux ARMv7 LLD executable was not installed")
resource_dirs = sorted({item.resolve() for item in (prefix / "lib/clang").glob("*/include/stddef.h")})
if not resource_dirs:
    raise SystemExit("Clang resource headers were not installed")
resource_version = resource_dirs[-1].parent.parent.name
print(f"Clang resource version: {resource_version}")

# Executables must live in the APK native-library directory on Android 10+.
jni_libs = Path(asset_path).parents[1] / "jniLibs/armeabi-v7a"
jni_libs.mkdir(parents=True, exist_ok=True)
clang_source = prefix / "bin/clang"
lld_source = prefix / "bin/ld.lld"
if not clang_source.is_file() or not lld_source.is_file():
    raise SystemExit("Termux ARMv7 Clang or LLD executable is missing")
shutil.copyfile(clang_source.resolve(), jni_libs / "libkix_clang_bin.so")
shutil.copyfile(lld_source.resolve(), jni_libs / "libkix_lld_elf.so")
os.chmod(jni_libs / "libkix_clang_bin.so", 0o755)
os.chmod(jni_libs / "libkix_lld_elf.so", 0o755)

# Put LLVM's shared dependencies beside the APK-native executables. This keeps
# Android's linker namespace inside the installed, executable native-lib path.
shared_library_aliases = []
for shared in sorted((prefix / "lib").iterdir()):
    if not shared.is_file() or ".so" not in shared.name:
        continue
    packaged_name = shared.name if shared.name.endswith(".so") else shared.name + ".so"
    destination = jni_libs / packaged_name
    data_source = shared.resolve()
    if subprocess.run(["readelf", "-h", str(data_source)],
                      stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode != 0:
        continue
    if destination.exists():
        if destination.read_bytes() != data_source.read_bytes():
            raise SystemExit(f"Conflicting shared library basename: {shared.name}")
    else:
        shutil.copyfile(data_source, destination)
        os.chmod(destination, 0o755)
    shared_library_aliases.append(f"{shared.name}={packaged_name}")

(prefix / "lib/kix-native-libraries.map").write_text(
    "\n".join(shared_library_aliases) + "\n", encoding="utf-8"
)

ndk_bin = Path(ndk_root) / "toolchains/llvm/prebuilt/linux-x86_64/bin"
ndk_sysroot = Path(ndk_root) / "toolchains/llvm/prebuilt/linux-x86_64/sysroot"
wrapper_output = jni_libs / "libkix_clang.so"
subprocess.run([
    str(ndk_bin / "clang"),
    "--target=armv7a-linux-androideabi23",
    f"--sysroot={ndk_sysroot}",
    "-march=armv7-a", "-mfloat-abi=softfp", "-fPIE", "-pie", "-O2",
    str(Path(clang_wrapper_source)),
    "-o", str(wrapper_output),
], check=True)
print(f"Created APK-native Clang launcher: {wrapper_output}")

lld_wrapper_output = jni_libs / "libkix_lld_bin.so"
subprocess.run([
    str(ndk_bin / "clang"),
    "--target=armv7a-linux-androideabi23",
    f"--sysroot={ndk_sysroot}",
    "-march=armv7-a", "-mfloat-abi=softfp", "-fPIE", "-pie", "-O2",
    str(Path(lld_wrapper_source)),
    "-o", str(lld_wrapper_output),
], check=True)
print(f"Created APK-native LLD launcher: {lld_wrapper_output}")

for tool_name in ("libkix_clang.so", "libkix_clang_bin.so", "libkix_lld_bin.so", "libkix_lld_elf.so"):
    header = subprocess.check_output(["readelf", "-h", str(jni_libs / tool_name)], text=True)
    if "ELF32" not in header or "ARM" not in header:
        raise SystemExit(f"APK-native tool is not an ARMv7 ELF32 binary: {tool_name}")

# Bundle only the Android ARMv7 API 23 sysroot files required by the in-app linker.
source_usr = ndk_sysroot / "usr"
target_usr = prefix / "ndk-sysroot/usr"
source_include = source_usr / "include"
source_platform_libs = source_usr / "lib/arm-linux-androideabi"
source_api_libs = source_platform_libs / "23"
if not source_include.is_dir() or not source_api_libs.is_dir():
    raise SystemExit("NDK ARMv7 API 23 headers or libraries are missing")
shutil.copytree(source_include, target_usr / "include", dirs_exist_ok=True)
shutil.copytree(source_api_libs, target_usr / "lib/arm-linux-androideabi/23", dirs_exist_ok=True)
for item in source_platform_libs.iterdir():
    if item.is_file():
        shutil.copy2(item, target_usr / "lib/arm-linux-androideabi" / item.name)

# Documentation and manuals are not needed by the in-app compiler.
for relative in ("share/man", "share/doc", "share/info", "share/locale"):
    shutil.rmtree(prefix / relative, ignore_errors=True)

# Preserve executable modes. Resolve file symlinks into regular files because
# Android's Java ZIP extractor cannot recreate Unix symlinks.
with zipfile.ZipFile(asset_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
    root = prefix.parent
    for path in sorted(prefix.rglob("*")):
        relative = path.relative_to(root).as_posix()
        if relative.startswith("usr/bin/") or relative.startswith("usr/include/"):
            continue
        if relative.startswith("usr/lib/") and relative.count("/") == 2 and ".so" in path.name:
            continue
        if path.is_dir():
            continue
        resolved = path.resolve()
        if not resolved.is_file():
            continue
        try:
            resolved.relative_to(prefix.resolve())
        except ValueError:
            continue
        info = zipfile.ZipInfo(relative)
        mode = resolved.stat().st_mode
        info.create_system = 3
        info.external_attr = (mode & 0xFFFF) << 16
        archive.writestr(info, resolved.read_bytes(), compress_type=zipfile.ZIP_DEFLATED, compresslevel=6)

info_path = asset_path.with_suffix(".info")
info_path.write_text(
    "architecture=armeabi-v7a\n"
    f"clang_resource_version={resource_version}\n"
    "target=armv7a-linux-androideabi23\n"
    "float_abi=softfp\n"
    "apk_native_tools=libkix_clang.so,libkix_clang_bin.so,libkix_lld_bin.so,libkix_lld_elf.so\n",
    encoding="utf-8",
)
with zipfile.ZipFile(asset_path, "r") as archive:
    names = set(archive.namelist())
    for required_runtime in ("usr/lib/libunwind.a", "usr/lib/libatomic.a"):
        if required_runtime not in names:
            raise SystemExit(f"Packaged Android toolchain is missing {required_runtime}")
print("Verified ARMv7 libunwind.a and libatomic.a in the Android toolchain asset.")
print(f"Created Android toolchain asset: {asset_path} ({asset_path.stat().st_size} bytes)")
PY

echo "Android ARMv7 Clang/LLVM runtime package: PASS"
