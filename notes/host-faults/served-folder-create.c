// A folder that only the site's shipped files make (inPage.files) cannot be written in: creating a file there says ENOENT,
// though stat() says the folder is there. A program that keeps a new file beside one it was shipped with fails. Shown with
// `spawn(.., { inPage: { files } })` and with `wasix-run --serve`, a file at shipped/in/file. The plugin goes around it: it
// makes each such folder in the app's own files before the start (plugin/runtime/site-files.js).
// Linux prints:
//   stat 0, folder 1
//   create: ok
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

int main(int argc, char **argv) {
  const char *folder = argc > 1 ? argv[1] : "shipped/in";
  char path[1024];
  struct stat st;
  int rc = stat(folder, &st);
  printf("stat %d, folder %d\n", rc, rc == 0 && S_ISDIR(st.st_mode));
  snprintf(path, sizeof path, "%s/new", folder);
  int fd = open(path, O_WRONLY | O_CREAT, 0644);
  printf("create: %s\n", fd < 0 ? strerror(errno) : "ok");
  if (fd >= 0) { close(fd); unlink(path); }
  return 0;
}
