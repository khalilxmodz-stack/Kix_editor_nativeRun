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

## Android ARMv7 native Run (JNI + LLVM)

The editor now includes a JNI bridge to the KIX v0.48.2 Compiler API and an ARMv7 Clang/LLVM toolchain packaged in the APK's native-library directory. This is required by Android 10+ execute-permission restrictions; compiler executables are not launched from writable app-data files.

When the user taps **Run**:

1. The Java editor writes the current `.kx` source and STDIN into the app-private project directory.
2. JNI calls the KIX `BuildManager` directly using the compiler headers extracted from the pinned `KIX_Compiler_v0.48.zip`.
3. KIX builds typed IR and LLVM IR for `armv7a-linux-androideabi23`.
4. The bundled Android Clang verifies the LLVM IR and links a JNI-loadable ARMv7 shared library against the Android NDK API 23 sysroot.
5. The editor binds to `RunnerService` in the dedicated Android `:runner` process. That process loads the generated shared library, calls its KIX `main()` entry point, redirects its own STDIN/STDOUT/STDERR, and returns captured output and the exit code over Messenger IPC. A trap, `exit()`, or native crash therefore terminates only the runner process, not the editor.

The first Run extracts Clang resource files and the NDK sysroot into app-private storage. Clang, LLD, and their shared dependencies remain in the installed APK native-library directory. The compiler and generated program do not require Termux to be installed. The runner is limited to 10 seconds per program. The Output screen has a Stop control; timeout or manual cancellation kills only the `:runner` process. The editor process does not redirect or modify its standard file descriptors. The APK currently targets `armeabi-v7a` and Android API 24 or newer; generated KIX programs target Android API 23.

### Native components

- `libkix_jni.so`: C++17 JNI bridge linked with the KIX Compiler API; compilation remains in the editor process and execution is invoked from `RunnerService`.
- APK-native Termux ARMv7 Clang/LLVM/LLD executables and shared dependencies.
- Pinned Android NDK ARMv7 API 23 headers and linker sysroot.
- KIX compiler frontend and LLVM IR generation.
- Android ARMv7 shared-library generation and JNI `dlopen` execution.

The GitHub Actions build validates both ARMv7 PIE output and a JNI-loadable shared library, then verifies that the APK contains the JNI library and toolchain asset. A successful Linux CI build does not replace a physical-device execution test; the final runtime check must be performed on an ARMv7 Android device.

## Android APK build

GitHub Actions also builds the debug APK:

```sh
gradle --no-daemon assembleDebug
```

The APK is uploaded as part of the `KIX-Android-ARMv7-and-Editor` artifact.
