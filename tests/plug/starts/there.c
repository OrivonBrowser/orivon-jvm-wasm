/* there.c <path>: whether a program can start the file there, as `test -x` asks. */
#include <stdio.h>
#include <sys/stat.h>
#include <unistd.h>

int main(int argc, char **argv) {
    struct stat s;
    if (argc < 2) return 2;
    printf("%s\n", stat(argv[1], &s) == 0 && S_ISREG(s.st_mode) && access(argv[1], X_OK) == 0 ? "there" : "missing");
    return 0;
}
