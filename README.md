# KIX Editor Native

A native Android editor project for the KIX programming language.

## Current first milestone

- Native Android UI with a monospace KIX source editor.
- On-screen keyboard support and a dedicated STDIN text field.
- Save and open `main.kx` in app-private storage.
- Output panel and an explicitly-labeled offline preview for simple `puts("...")` / `printf("...")` string literals.
- GitHub Actions builds a debug APK and uploads it as an artifact.

## Important runtime status

The preview runner is **not** the KIX compiler and does not execute arbitrary KIX programs. The KIX 0.48.x toolchain uses a native compiler / LLVM workflow; integrating that compiler for Android requires its source tree, Android NDK/LLVM compatibility work, and packaged native binaries for supported ABIs. This initial build does not claim native compilation yet.

## Build

The GitHub Actions workflow is `.github/workflows/build.yml`. It runs:

```sh
gradle --no-daemon assembleDebug
```

The APK is uploaded as the `KIX-Editor-debug-apk` workflow artifact.

## Next runtime milestone

Port or cross-compile the KIX compiler for Android (arm64-v8a first), bundle the executable and required shared libraries, then connect Run + STDIN to a process runner with timeout, cancellation, and output capture.
