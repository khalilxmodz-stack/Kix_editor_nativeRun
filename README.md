# KIX Editor Native

Native Android editor for the KIX programming language.

## Current editor features

- Monospace source editor for `.kx` files.
- Live syntax highlighting for KIX keywords, types, functions, strings, numbers, operators, and comments.
- Save and open `main.kx` in app-private storage.
- Dedicated STDIN input field and output panel.
- Run integration that invokes the native KIX compiler when installed at the app's private `files/bin/kx` path, captures compiler/runtime output, and applies execution time limits.

## Native compiler requirement

**The KIX compiler is not included in this APK yet.** The Run button does not fake compilation: it reports that the Android compiler is missing. To enable real compilation, provide the KIX 0.48.2 compiler source/archive and its LLVM dependencies so an Android arm64-v8a build can be produced and packaged at `app/src/main/assets/bin/kx`. The Android port must also verify the compiler's actual output naming and runtime library requirements.

The available KIX Arabic guide documents the language and CLI examples, but it is not the compiler source code.

## Build

GitHub Actions workflow: `.github/workflows/build.yml`

```sh
gradle --no-daemon assembleDebug
```

The workflow uploads `app/build/outputs/apk/debug/app-debug.apk` as the `KIX-Editor-debug-apk` artifact.
