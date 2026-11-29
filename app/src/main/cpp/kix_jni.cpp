#include <jni.h>

#include <cstdlib>
#include <exception>
#include <sstream>
#include <string>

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

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_dev_kix_editor_MainActivity_nativeBuild(
        JNIEnv* env,
        jclass,
        jstring sourcePathValue,
        jstring outputPathValue,
        jstring llvmPathValue,
        jstring clangPathValue,
        jstring toolchainRootValue) {
    try {
        const std::string sourcePath = fromJava(env, sourcePathValue);
        const std::string outputPath = fromJava(env, outputPathValue);
        const std::string llvmPath = fromJava(env, llvmPathValue);
        const std::string clangPath = fromJava(env, clangPathValue);
        const std::string toolchainRoot = fromJava(env, toolchainRootValue);

        if (sourcePath.empty() || outputPath.empty() || clangPath.empty() ||
            toolchainRoot.empty()) {
            return toJava(env, "ERROR\nMissing compiler path or source/output path.");
        }

        const std::string libraryPath = toolchainRoot + "/lib";
        const std::string binaryPath = toolchainRoot + "/bin";
        const char* oldLibraryPath = std::getenv("LD_LIBRARY_PATH");
        const char* oldPath = std::getenv("PATH");
        const std::string mergedLibraryPath =
                libraryPath + (oldLibraryPath && *oldLibraryPath ? ":" + std::string(oldLibraryPath) : "");
        const std::string mergedPath =
                binaryPath + (oldPath && *oldPath ? ":" + std::string(oldPath) : "");
        setenv("LD_LIBRARY_PATH", mergedLibraryPath.c_str(), 1);
        setenv("PATH", mergedPath.c_str(), 1);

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
