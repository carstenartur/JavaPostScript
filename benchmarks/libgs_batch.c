#define _POSIX_C_SOURCE 200809L
#include <ghostscript/iapi.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>

/* Fresh interpreter instance per document, persistent native host.
 * Includes init/exit to guarantee isolation and EPSCrop semantics. */
static int convert(char *input, char *output) {
    void *instance = NULL;
    int rc = gsapi_new_instance(&instance, NULL);
    if (rc < 0) return rc;
    char *args[] = {"libgs", "-q", "-dSAFER", "-dBATCH", "-dNOPAUSE",
        "-dEPSCrop", "-sDEVICE=png16m", "-r72", "-dGraphicsAlphaBits=4",
        "-dTextAlphaBits=4", "-o", output, "-f", input};
    rc = gsapi_set_arg_encoding(instance, GS_ARG_ENCODING_UTF8);
    if (rc >= 0) {
        rc = gsapi_init_with_args(instance, (int)(sizeof args / sizeof args[0]), args);
        int end = gsapi_exit(instance);
        if (rc == 0 || rc == -101) rc = end;
    }
    gsapi_delete_instance(instance);
    return rc == -101 ? 0 : rc;
}
static double now(void) {
    struct timespec t;
    if (clock_gettime(CLOCK_MONOTONIC, &t)) exit(2);
    return t.tv_sec * 1000.0 + t.tv_nsec / 1000000.0;
}
int main(int argc, char **argv) {
    if (argc != 3) return 2;
    for (int i = -10; i < 50; i++) {
        double start = now();
        int rc = convert(argv[1], argv[2]);
        double elapsed = now() - start;
        if (rc != 0) { fprintf(stderr, "libgs error %d\n", rc); return 1; }
        if (i >= 0) printf("%d\t%.6f\n", i, elapsed);
    }
    return 0;
}
