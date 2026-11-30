#include <jni.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <unistd.h>
#include <cstdio>
#include <cstring>

#include <cstdlib>
#include <cerrno>
#include <exception>
#include <sstream>
#include <stdexcept>
#include <string>
#include <vector>

#include "kx_compiler_api.hpp"

namespace {

std::string fromJava(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

jstring toJava(JNIEnv* env, const std::string& value) {
    return env->NewStringUTF(value.c_str());
}

class ScopedEnvironment {
    struct SavedValue {
        std::string name;
        bool existed;
        std::string value;
    };
    std::vector<SavedValue> saved_;

public:
    void set(const std::string& name, const std::string& value) {
        const char* previous = std::getenv(name.c_str());
        saved_.push_back({name, previous != nullptr, previous ? previous : ""});
        if (setenv(name.c_str(), value.c_str(), 1) != 0) {
            throw std::runtime_error("Unable to set environment variable " + name);
        }
    }

    ~ScopedEnvironment() {
        for (auto it = saved_.rbegin(); it != saved_.rend(); ++it) {
            if (it->existed) setenv(it->name.c_str(), it->value.c_str(), 1);
            else unsetenv(it->name.c_str());
        }
    }
};

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_dev_kix_editor_MainActivity_nativeBuild(
        JNIEnv* env,
        jclass,
        jstring sourcePathValue,
        jstring outputPathValue,
        jstring llvmPathValue,
        jstring clangPathValue,
        jstring toolchainRootValue,
        jstring nativeLibraryDirValue,
        jstring resourceVersionValue) {
    try {
        const std::string sourcePath = fromJava(env, sourcePathValue);
        const std::string outputPath = fromJava(env, outputPathValue);
        const std::string llvmPath = fromJava(env, llvmPathValue);
        const std::string clangPath = fromJava(env, clangPathValue);
        const std::string toolchainRoot = fromJava(env, toolchainRootValue);
        const std::string nativeLibraryDir = fromJava(env, nativeLibraryDirValue);
        const std::string resourceVersion = fromJava(env, resourceVersionValue);

        if (sourcePath.empty() || outputPath.empty() || clangPath.empty() ||
            toolchainRoot.empty() || nativeLibraryDir.empty() || resourceVersion.empty()) {
            return toJava(env, "ERROR\nMissing compiler path or source/output path.");
        }

        const std::string libraryPath = nativeLibraryDir + ":" + toolchainRoot + "/lib";
        const char* oldLibraryPath = std::getenv("LD_LIBRARY_PATH");
        const char* oldPath = std::getenv("PATH");
        const std::string mergedLibraryPath =
                libraryPath + (oldLibraryPath && *oldLibraryPath ? ":" + std::string(oldLibraryPath) : "");
        const std::string mergedPath =
                nativeLibraryDir + (oldPath && *oldPath ? ":" + std::string(oldPath) : "");
        ScopedEnvironment environment;
        environment.set("LD_LIBRARY_PATH", mergedLibraryPath);
        environment.set("PATH", mergedPath);
        environment.set("KIX_TOOLCHAIN_ROOT", toolchainRoot);
        environment.set("KIX_NATIVE_LIB_DIR", nativeLibraryDir);
        environment.set("KIX_CLANG_RESOURCE_VERSION", resourceVersion);

        kx::BuildRequest request;
        request.sourcePath = sourcePath;
        request.sourceName = sourcePath;
        request.outputPath = outputPath;
        request.intermediatePath = llvmPath.empty() ? outputPath + ".ll" : llvmPath;
        request.clangPath = clangPath;
        request.targetTriple = "armv7a-linux-androideabi23";
        request.cpu = "cortex-a8";
        request.floatAbi = "softfp";
        request.optimization = "-O0";
        request.verifyLLVM = true;
        request.keepLLVM = true;

        const kx::BuildResult result = kx::BuildManager{}.build(request);
        if (!result.success) {
            std::ostringstream message;
            message << "ERROR\n";
            for (const auto& diagnostic : result.diagnostics) {
                message << kx::formatDiagnostic(diagnostic) << '\n';
            }
            if (!result.toolOutput.empty()) {
                message << result.toolOutput;
            }
            if (message.str() == "ERROR\n") {
                message << "KIX compilation failed (status "
                        << static_cast<int>(result.status) << ", exit "
                        << result.exitCode << ").";
            }
            return toJava(env, message.str());
        }

        return toJava(env, "OK\n" + result.toolOutput);
    } catch (const std::exception& error) {
        return toJava(env, std::string("ERROR\nNative KIX compiler exception: ") + error.what());
    } catch (...) {
        return toJava(env, "ERROR\nUnknown native KIX compiler failure.");
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_kix_editor_RunnerService_nativeRun(
        JNIEnv* env,
        jclass,
        jstring libraryPathValue,
        jstring stdinPathValue,
        jstring outputPathValue) {
    const std::string libraryPath = fromJava(env, libraryPathValue);
    const std::string stdinPath = fromJava(env, stdinPathValue);
    const std::string outputPath = fromJava(env, outputPathValue);
    if (libraryPath.empty() || stdinPath.empty() || outputPath.empty()) {
        return toJava(env, "ERROR\nMissing generated library or I/O file path.");
    }

    void* mathHandle = dlopen("libm.so", RTLD_NOW | RTLD_GLOBAL);
    void* library = dlopen(libraryPath.c_str(), RTLD_NOW | RTLD_LOCAL);
    if (library == nullptr) {
        const char* error = dlerror();
        if (mathHandle != nullptr) dlclose(mathHandle);
        return toJava(env, std::string("ERROR\nAndroid linker: ") +
                (error ? error : "could not load generated KIX library"));
    }

    dlerror();
    using KixMain = int (*)();
    auto entry = reinterpret_cast<KixMain>(dlsym(library, "main"));
    const char* symbolError = dlerror();
    if (entry == nullptr || symbolError != nullptr) {
        std::string message = std::string("ERROR\nGenerated KIX library has no callable main(): ") +
                (symbolError ? symbolError : "symbol not found");
        dlclose(library);
        if (mathHandle != nullptr) dlclose(mathHandle);
        return toJava(env, message);
    }

    const int savedStdin = dup(STDIN_FILENO);
    const int savedStdout = dup(STDOUT_FILENO);
    const int savedStderr = dup(STDERR_FILENO);
    // The Android UI connects to these named pipes while main() is running.
    const int input = open(stdinPath.c_str(), O_RDONLY);
    const int output = open(outputPath.c_str(), O_WRONLY);
    if (savedStdin < 0 || savedStdout < 0 || savedStderr < 0 || input < 0 || output < 0) {
        if (savedStdin >= 0) close(savedStdin);
        if (savedStdout >= 0) close(savedStdout);
        if (savedStderr >= 0) close(savedStderr);
        if (input >= 0) close(input);
        if (output >= 0) close(output);
        dlclose(library);
        if (mathHandle != nullptr) dlclose(mathHandle);
        return toJava(env, std::string("ERROR\nCannot prepare program I/O: ") + std::strerror(errno));
    }

    fflush(nullptr);
    if (dup2(input, STDIN_FILENO) < 0 ||
        dup2(output, STDOUT_FILENO) < 0 ||
        dup2(output, STDERR_FILENO) < 0) {
        dup2(savedStdin, STDIN_FILENO);
        dup2(savedStdout, STDOUT_FILENO);
        dup2(savedStderr, STDERR_FILENO);
        close(savedStdin); close(savedStdout); close(savedStderr);
        close(input); close(output);
        dlclose(library);
        if (mathHandle != nullptr) dlclose(mathHandle);
        return toJava(env, std::string("ERROR\nCannot redirect program I/O: ") + std::strerror(errno));
    }

    clearerr(stdin);
    clearerr(stdout);
    clearerr(stderr);
    setvbuf(stdout, nullptr, _IONBF, 0);
    setvbuf(stderr, nullptr, _IONBF, 0);
    int exitCode = -1;
    try {
        exitCode = entry();
        fflush(nullptr);
    } catch (...) {
        fflush(nullptr);
        exitCode = 255;
    }

    dup2(savedStdin, STDIN_FILENO);
    dup2(savedStdout, STDOUT_FILENO);
    dup2(savedStderr, STDERR_FILENO);
    clearerr(stdin);
    clearerr(stdout);
    clearerr(stderr);
    close(savedStdin); close(savedStdout); close(savedStderr);
    close(input); close(output);
    dlclose(library);
    if (mathHandle != nullptr) dlclose(mathHandle);

    return toJava(env, "OK\n[exit code: " + std::to_string(exitCode) + "]");
}
