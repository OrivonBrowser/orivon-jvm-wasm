// A name removed after opendir() and before the first readdir(). Linux reads the folder at the first readdir, so the name is not listed
// (POSIX leaves it open). Linux prints: a c
#include <dirent.h>
#include <fcntl.h>
#include <stdio.h>
#include <sys/stat.h>
#include <unistd.h>

int main(void) {
    mkdir("rd", 0700);
    close(creat("rd/a", 0600)); close(creat("rd/b", 0600)); close(creat("rd/c", 0600));
    DIR *d = opendir("rd");
    if (!d) return perror("opendir"), 1;
    unlink("rd/b");
    for (struct dirent *e; (e = readdir(d));) if (e->d_name[0] != '.') printf("%s ", e->d_name);
    printf("\n");
    unlink("rd/a"); unlink("rd/c"); closedir(d); rmdir("rd");
    return 0;
}
