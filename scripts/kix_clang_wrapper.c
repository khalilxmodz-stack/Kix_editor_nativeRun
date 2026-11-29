#define _POSIX_C_SOURCE 200809L

#include <errno.h>
#include <limits.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#ifndef PATH_MAX
#define PATH_MAX 4096
#endif

/*
 * APK-native launcher for the bundled ARMv7 Clang toolchain.
 * Android permits execution from the installed APK native-library directory,
 * but blocks execve() from ordinary writable app-data files on modern targets.
 */
int main(int argc, char **argv) {
    const char *toolchain_root = getenv("KIX_TOOLCHAIN_ROOT");
    const char *native_lib_dir = getenv("KIX_NATIVE_LIB_DIR");
    const char *resource_version = getenv("KIX_CLANG_RESOURCE_VERSION");
    if (!toolchain_root || !native_lib_dir || !resource_version) {
        fprintf(stderr, "KIX Clang launcher: missing toolchain environment\n");
        return 126;
    }

    char clang_path[PATH_MAX];
    char sysroot_arg[PATH_MAX];
    char resource_arg[PATH_MAX];
    char bin_arg[PATH_MAX];
    char library_arg[PATH_MAX];
    char linker_arg[PATH_MAX];

    snprintf(clang_path, sizeof(clang_path), "%s/libkix_clang_bin.so", native_lib_dir);
    snprintf(sysroot_arg, sizeof(sysroot_arg), "--sysroot=%s/ndk-sysroot", toolchain_root);
    snprintf(resource_arg, sizeof(resource_arg), "-resource-dir=%s/lib/clang/%s",
             toolchain_root, resource_version);
    snprintf(bin_arg, sizeof(bin_arg), "-B%s", native_lib_dir);
    /* Clang uses the NDK sysroot, but ARMv7 runtime archives are staged in
     * the extracted Termux prefix. Add that library directory explicitly. */
    snprintf(library_arg, sizeof(library_arg), "-L%s/lib", toolchain_root);
    snprintf(linker_arg, sizeof(linker_arg), "--ld-path=%s/libkix_lld_bin.so",
             native_lib_dir);

    int compile_only = 0;
    for (int i = 1; i < argc; ++i) {
        if (strcmp(argv[i], "-c") == 0) {
            compile_only = 1;
            break;
        }
    }

    char **args = (char **)calloc((size_t)argc + 12, sizeof(char *));
    if (!args) {
        fprintf(stderr, "KIX Clang launcher: out of memory\n");
        return 126;
    }

    int count = 0;
    args[count++] = clang_path;
    args[count++] = "--target=armv7a-linux-androideabi23";
    args[count++] = sysroot_arg;
    args[count++] = resource_arg;
    args[count++] = bin_arg;
    args[count++] = library_arg;
    args[count++] = linker_arg;
    args[count++] = "-fuse-ld=lld";

    for (int i = 1; i < argc; ++i) {
        args[count++] = argv[i];
    }

    /* Keep these last so they override any PIE defaults from the compiler API. */
    if (!compile_only) {
        args[count++] = "-shared";
        args[count++] = "-fPIC";
        args[count++] = "-Wl,-u,main";
        args[count++] = "-Wl,--export-dynamic-symbol=main";
    }
    args[count] = NULL;

    execv(clang_path, args);
    fprintf(stderr, "KIX Clang launcher: cannot start bundled Clang: %s\n",
            strerror(errno));
    free(args);
    return 127;
}
