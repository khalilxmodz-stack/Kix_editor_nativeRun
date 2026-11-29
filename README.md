# KIX Editor Native

Native Android editor for the KIX programming language.

## Current editor features

- Monospace source editor for `.kx` files.
- Live syntax highlighting for KIX keywords, types, functions, strings, numbers, operators, and comments.
- Save and open `main.kx` in app-private storage.
- Dedicated STDIN input field and output panel.
- Run integration that invokes a native KIX compiler when installed at the app's private `files/bin/kx` path, captures compiler/runtime output, and applies execution time limits.

## KIX compiler source

The repository contains `KIX_Compiler_v0.48.zip`, which includes the KIX v0.48.2 C++17 compiler source, typed-IR frontend, LLVM IR emitter, examples, and regression tests.

## Linux to Android ARMv7 cross-build

GitHub Actions builds the KIX compiler natively on Linux, then uses Android NDK Clang to lower KIX-generated LLVM IR into Android ARMv7 objects and PIE executables.

The workflow:

1. Extracts and builds KIX v0.48.2 on the Linux runner.
2. Runs the compiler regression suite and a native KIX smoke test.
3. Compiles KIX programs with LLVM verification for `armv7a-linux-androideabi23`.
4. Links the generated objects against the Android NDK sysroot.
5. Verifies that the objects and executables are ELF32/ARM.
6. Builds the Android editor APK and uploads all outputs as one Actions artifact.

The ARMv7 executable is cross-compiled, not executed on the x86_64 GitHub runner. A physical-device runtime test is a separate validation step.

### Run locally on Linux

Requirements: a C++17 compiler, Clang/LLVM, Android SDK command-line tools, and Android NDK `27.2.12479018`.

```sh
sdkmanager --install "ndk;27.2.12479018"
bash scripts/build-armv7.sh
```

Outputs are written to `build/armv7/`.

## Android editor runtime status

The cross-build creates Android ARMv7 KIX program artifacts. It does **not** package a self-hosted KIX compiler into the editor APK, and it does not yet enable the editor's Run button on-device. The Run button still requires an Android-compatible compiler at `files/bin/kx`; packaging and on-device execution integration remain separate work.

## Android APK build

GitHub Actions also builds the debug APK:

```sh
gradle --no-daemon assembleDebug
```

The APK is uploaded as part of the `KIX-Android-ARMv7-and-Editor` artifact.
