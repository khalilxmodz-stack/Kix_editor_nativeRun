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

/* Keep LLD's argv[0] as "ld.lld" so its driver selects the ELF linker. */
int main(int argc, char **argv) {
    const char *native_lib_dir = getenv("KIX_NATIVE_LIB_DIR");
    if (!native_lib_dir) {
        fprintf(stderr, "KIX LLD launcher: missing native library directory\n");
        return 126;
    }

    char linker_path[PATH_MAX];
    snprintf(linker_path, sizeof(linker_path), "%s/libkix_lld_elf.so", native_lib_dir);

    char **args = (char **)calloc((size_t)argc + 1, sizeof(char *));
    if (!args) {
        fprintf(stderr, "KIX LLD launcher: out of memory\n");
        return 126;
    }
    args[0] = "ld.lld";
    for (int i = 1; i < argc; ++i) args[i] = argv[i];
    args[argc] = NULL;

    execv(linker_path, args);
    fprintf(stderr, "KIX LLD launcher: cannot start LLD: %s\n", strerror(errno));
    free(args);
    return 127;
}
