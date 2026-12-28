// A folder that only the site's shipped files make (inPage.files) can be asked about and not opened: open() of it without
// O_DIRECTORY says ENOENT. Java lists a folder that way, so in a tab no cipher works: javax.crypto reads the folder
// conf/security/policy/unlimited of its own JDK first. Shown only by `spawn(.., { inPage: { files } })`, with a file at
// /shipped/in/file; on Linux and in wasix-run the folder is an ordinary one.
// Linux prints:
//   stat 0, folder 1
//   open 0, folder 1, entries 1
//   open for writing: Is a directory
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

int main(int argc, char **argv) {
  const char *path = argc > 1 ? argv[1] : "/shipped/in";
  struct stat st;
  int rc = stat(path, &st);
  printf("stat %d, folder %d\n", rc, rc == 0 && S_ISDIR(st.st_mode));
  int fd = open(path, O_RDONLY);
  if (fd < 0) {
    printf("open: %s\n", strerror(errno));
  } else {
    int entries = 0;
    fstat(fd, &st);
    DIR *dir = fdopendir(fd);
    for (struct dirent *e; dir != NULL && (e = readdir(dir)) != NULL;) entries += e->d_name[0] != '.';
    printf("open 0, folder %d, entries %d\n", S_ISDIR(st.st_mode), entries);
  }
  fd = open(path, O_RDWR);
  printf("open for writing: %s\n", fd < 0 ? strerror(errno) : "0");
  return 0;
}
