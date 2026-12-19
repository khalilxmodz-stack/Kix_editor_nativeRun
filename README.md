<p align="center">
  <img src="icon.png" width="112" alt="KIX application logo" />
</p>

<h1 align="center">KIX Editor</h1>
<p align="center">A native Android development environment for the KIX programming language.</p>

<p align="center">
  <strong>ARMv7 · JNI · LLVM · Native execution</strong>
</p>

## Compiler release

This application bundles **KIX Compiler v0.50.3** from `KIX_Compiler_v0.50.3.zip`. The same archive is used by the Linux compiler checks and by the Android JNI build; CMake discovers the public compiler API header from the extracted archive instead of referring to an older source directory.

## Editor experience

- Uses the repository icon.png as the Android launcher icon and the logo in the splash screen and editor header.
- Dark, Light, and Monokai editor themes with configurable font size.
- Monospace source editor for `.kx` files.
- Live syntax highlighting for KIX keywords, types, functions, strings, numbers, operators, and comments.
- Context-aware autocomplete for language keywords and built-ins, plus symbols declared in the current source file (functions, structs, enums, variables, and typed parameters).
- Autocomplete popup is non-focusable and configured not to request the soft keyboard, so suggestions should not dismiss the keyboard while typing.
- Automatic indentation: pressing Enter copies the leading spaces/tabs from the previous line, preserving the current indentation depth.
- Long source lines remain on one line and scroll horizontally; the editor does not soft-wrap them.
- Searchable `basicKIX` quick reference for the editor's language keywords, types, and built-in functions.
- Blue rounded buttons with bordered surfaces, plus an in-app quick-start guide for the compiler and Run workflow.
- About dialog linking to this GitHub repository and crediting `Made by khalilxmodz™ / ai assistant`.
- Save and open `main.kx` in app-private storage.
- Dedicated STDIN input field and output panel.
- Run integration calls the bundled KIX v0.50.3 compiler through JNI, builds Android ARMv7 code, and captures program input/output in an isolated runner process.

## KIX compiler source

The repository contains `KIX_Compiler_v0.50.3.zip`, which includes the KIX v0.50.3 C++17 compiler source, typed-IR frontend, LLVM IR emitter, examples, and regression tests.

## Linux to Android ARMv7 cross-build

GitHub Actions builds the KIX compiler natively on Linux, then uses Android NDK Clang to lower KIX-generated LLVM IR into Android ARMv7 objects and PIE executables.

The workflow:

1. Extracts and builds KIX v0.50.3 on the Linux runner.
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

The editor now includes a JNI bridge to the KIX v0.50.3 Compiler API and an ARMv7 Clang/LLVM toolchain packaged in the APK's native-library directory. This is required by Android 10+ execute-permission restrictions; compiler executables are not launched from writable app-data files.

When the user taps **Run**:

1. The Java editor writes the current `.kx` source and STDIN into the app-private project directory.
2. JNI calls the KIX `BuildManager` directly using the compiler headers extracted from the pinned `KIX_Compiler_v0.50.3.zip`.
3. KIX builds typed IR and LLVM IR for `armv7a-linux-androideabi23`.
4. The bundled Android Clang verifies the LLVM IR and links a JNI-loadable ARMv7 shared library against the Android NDK API 23 sysroot.
5. The editor binds to `RunnerService` in the dedicated Android `:runner` process. That process loads the generated shared library, calls its KIX `main()` entry point, redirects its own STDIN/STDOUT/STDERR, and returns captured output and the exit code over Messenger IPC. A trap, `exit()`, or native crash therefore terminates only the runner process, not the editor.

The first Run extracts Clang resource files and the NDK sysroot into app-private storage. Clang, LLD, and their shared dependencies remain in the installed APK native-library directory. The compiler and generated program do not require Termux to be installed. The runner is limited to 5 minutes per program; the Output screen includes a Stop control. The Output screen has a Stop control; timeout or manual cancellation kills only the `:runner` process. The editor process does not redirect or modify its standard file descriptors. The APK currently targets `armeabi-v7a` and Android API 24 or newer; generated KIX programs target Android API 23.

### Native components

- `libkix_jni.so`: C++17 JNI bridge linked with the KIX Compiler API; compilation remains in the editor process and execution is invoked from `RunnerService`.
- APK-native Termux ARMv7 Clang/LLVM/LLD executables and shared dependencies.
- Pinned Android NDK ARMv7 API 23 headers and linker sysroot.
- KIX compiler frontend and LLVM IR generation.
- Android ARMv7 shared-library generation and JNI `dlopen` execution.

The GitHub Actions build validates both ARMv7 PIE output and a JNI-loadable shared library, then verifies that the APK contains the JNI library and toolchain asset. A successful Linux CI build does not replace a physical-device execution test; the final runtime check must be performed on an ARMv7 Android device.

## Launch experience and code completion

The launcher opens a dedicated KIX splash screen before starting the editor. It presents the KIX brand mark, product name, and a short workspace preparation indicator, then transitions into the editor.

Autocomplete combines the built-in KIX keyword/function list with declarations discovered in the current editor buffer. It recognizes function names, struct and enum names, common typed declarations, and typed parameters. Local symbols are identified separately in the suggestion list so project-defined names are easy to distinguish from KIX built-ins. Suggestions are filtered by the current identifier prefix and ordered by the closest name length.

The completion popup is non-focusable, touchable, and configured with `INPUT_METHOD_NOT_NEEDED`; it must not take focus away from the source editor or intentionally hide the active keyboard. The editor retains focus when suggestions are refreshed.

## Android APK build

GitHub Actions also builds the debug APK:

```sh
gradle --no-daemon assembleDebug
```

The APK is uploaded as part of the `KIX-Android-ARMv7-JNI-LLVM-v0.50.3` artifact.


## basicKIX language reference

The in-app `basicKIX` page is a searchable reference for the language words and built-ins currently exposed by the editor's KIX completion vocabulary. It groups control-flow words, declarations, types, literals, I/O, strings, memory, files, conversion, math, and process helpers, with a short description for each. Search by a word such as `if`, `i32`, `ptr`, or `puts` to quickly recall its purpose.

## Editor indentation and long lines

When Enter inserts a new line, the editor copies the leading spaces or tabs from the preceding line. The rule is based on the actual indentation width, not a fixed three-space setting. Long lines are kept intact and can be viewed by horizontal scrolling instead of automatic soft-wrapping.
