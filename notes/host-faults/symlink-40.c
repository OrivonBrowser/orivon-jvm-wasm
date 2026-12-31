// A path that goes through 40 symbolic links resolves on Linux, and 41 are ELOOP. Linux prints ok, ok for 39 and 40, and
// "Too many levels of symbolic links" twice for 41. The C library of the kit 0.3.0 refuses 40 in realpath (musl counts with `++cnt ==
// SYMLOOP_MAX`, which wants `cnt++`); Java follows one link by itself (realpath_orivon.h).
#include <errno.h>
#include <limits.h>
#include <stdlib.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

int main(void) {
    mkdir("sl", 0700); mkdir("sl/child", 0700);
    symlink("..", "sl/child/up");
    for (int n = 39; n <= 41; n++) {
        char path[1024] = "sl";
        for (int i = 0; i < n; i++) strcat(path, "/child/up");
        struct stat s;
        char real[PATH_MAX];
        printf("%d stat %s", n, stat(path, &s) ? strerror(errno) : "ok");
        printf(", realpath %s\n", realpath(path, real) ? "ok" : strerror(errno));
    }
    unlink("sl/child/up"); rmdir("sl/child"); rmdir("sl");
    return 0;
}
