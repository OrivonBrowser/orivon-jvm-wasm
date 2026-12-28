// A file the site serves a program (spawn's inPage files) is mode 0644, so a program cannot start it though it is there:
// posix_spawn answers EACCES. Linux answers the same for a file of mode 0644; what differs is that no start can mark one
// executable. Arguments: the path of the served file.
#include <errno.h>
#include <spawn.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/wait.h>
extern char **environ;
int main(int argc, char **argv) {
  if (argc < 2) { puts("served child"); return 0; }
  struct stat st;
  int found = stat(argv[1], &st);
  printf("stat %d mode %o\n", found, (unsigned)st.st_mode);
  pid_t pid;
  char *child[] = { "child", NULL };
  int error = posix_spawn(&pid, argv[1], NULL, NULL, child, environ);
  printf("spawn: %s\n", error ? strerror(error) : "ok");
  if (!error) waitpid(pid, NULL, 0);
  int changed = chmod(argv[1], 0755);
  printf("chmod: %s\n", changed ? strerror(errno) : "ok");
  if (!changed) {
    error = posix_spawn(&pid, argv[1], NULL, NULL, child, environ);
    printf("spawn after chmod: %s\n", error ? strerror(error) : "ok");
    if (!error) waitpid(pid, NULL, 0);
  }
  return 0;
}

/* Linux, for a file of mode 0644 given as the argument:
     stat 0 mode 100644
     spawn: Permission denied
     chmod: ok
     spawn after chmod: ok
   On Orivon (inPage.files, in Chromium): the same EACCES; chmod 0755 by the program then lets it start. The stat above is
   what Linux prints with the mode in octal. */
