// The stand-in for java.wasm in the plugin's tests: it is started as the real one is and says what it was given, so a test
// sees the start and no Java is needed. Lines that begin with "@" are facts the tests read.
//   -Dstandin.serve=<port>  answers HTTP on that port of the loopback until it has served -Dstandin.requests=<n> (0: for ever)
//   -Dstandin.fd3=1         writes a line on descriptor 3 and echoes what comes back there, until that end closes
//   -Dstandin.stdin=1       echoes standard input, line by line
//   -Dstandin.exit=<n>      ends with that code
//   -Dstandin.flood=<n>     writes that many letters, one at a time
//   -Dstandin.spawn=1       starts <java.home>/bin/java -version as a child and says its code
#include <arpa/inet.h>
#include <dirent.h>
#include <errno.h>
#include <netinet/in.h>
#include <spawn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>

extern char **environ;

static const char *property(int argc, char **argv, const char *name) {
  size_t n = strlen(name);
  for (int i = 1; i < argc; i++)
    if (!strncmp(argv[i], "-D", 2) && !strncmp(argv[i] + 2, name, n) && argv[i][2 + n] == '=') return argv[i] + 3 + n;
  return NULL;
}

// The size and a sum of the bytes of a file, so a test sees it arrived whole.
static void file(const char *path) {
  FILE *f = fopen(path, "rb");
  if (!f) return;
  struct stat st;
  if (fstat(fileno(f), &st) || !S_ISREG(st.st_mode)) { fclose(f); return; }
  unsigned long sum = 0;
  int c;
  while ((c = fgetc(f)) != EOF) sum = (sum + (unsigned char)c) % 1000000007u;
  printf("@file %s %ld %lu\n", path, (long)st.st_size, sum);
  fclose(f);
}

static void serve(int port, int requests) {
  int s = socket(AF_INET, SOCK_STREAM, 0), on = 1;
  setsockopt(s, SOL_SOCKET, SO_REUSEADDR, &on, sizeof on);
  struct sockaddr_in a = { .sin_family = AF_INET, .sin_port = htons(port), .sin_addr.s_addr = htonl(INADDR_LOOPBACK) };
  if (bind(s, (struct sockaddr *)&a, sizeof a) || listen(s, 8)) { perror("@serve"); exit(70); }
  printf("@listening %d\n", port);
  for (int served = 0; !requests || served < requests; served++) {
    int c = accept(s, NULL, NULL);
    if (c < 0) break;
    char in[2048];
    ssize_t n = read(c, in, sizeof in - 1);
    if (n > 0) {
      const char *body = "<!doctype html><title>stand-in</title><h1>stand-in serves</h1>";
      dprintf(c, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: %zu\r\nConnection: close\r\n\r\n%s", strlen(body), body);
    }
    close(c);
  }
  close(s);
}

int main(int argc, char **argv) {
  setvbuf(stdout, NULL, _IOLBF, 0);
  if (argc > 1 && !strcmp(argv[argc - 1], "-version")) fputs("openjdk version \"27\" (stand-in)\n", stderr);
  for (int i = 0; i < argc; i++) printf("@arg %s\n", argv[i]);
  const char *names[] = { "JAVA_HOME", "HOME", "TMPDIR", "PWD", "ORIVON_JVM_WINDOWS", "FROM_APP" };
  for (size_t i = 0; i < sizeof names / sizeof *names; i++)
    if (getenv(names[i])) printf("@env %s=%s\n", names[i], getenv(names[i]));
  char cwd[512];
  if (getcwd(cwd, sizeof cwd)) printf("@cwd %s\n", cwd);
  for (int i = 1; i < argc; i++)
    if (argv[i][0] != '-') file(argv[i]);
  const char *home = getenv("JAVA_HOME");
  if (home) {
    char path[600];
    snprintf(path, sizeof path, "%s/lib/modules", home); file(path);
    snprintf(path, sizeof path, "%s/bin/java", home);
    printf("@java-home-program %s\n", access(path, R_OK) ? "missing" : "there");
    snprintf(path, sizeof path, "%s/lib/jspawnhelper", home);
    printf("@jspawnhelper %s\n", access(path, R_OK) ? "missing" : "there");
  }
  if (property(argc, argv, "standin.flood"))
    for (int i = 0, n = atoi(property(argc, argv, "standin.flood")); i < n; i++) write(1, i % 100 ? "x" : i % 200 ? "\n" : "<b>", i % 200 ? 1 : 3);
  if (property(argc, argv, "standin.spawn") && home) {
    char path[600];
    snprintf(path, sizeof path, "%s/bin/java", home);
    char *child[] = { "java", "-version", NULL };
    pid_t pid;
    int status = 0, error = posix_spawn(&pid, path, NULL, NULL, child, environ);
    // The host starts no served file until it is marked executable: what the real launcher has to do too.
    if (error == EACCES && !chmod(path, 0755)) error = posix_spawn(&pid, path, NULL, NULL, child, environ);
    if (error) printf("@spawn error %s\n", strerror(error));
    else { waitpid(pid, &status, 0); printf("@spawn ended %d\n", WEXITSTATUS(status)); }
  }
  if (property(argc, argv, "standin.fd3")) {
    char buffer[256];
    if (write(3, "hello on 3\n", 11) != 11) perror("@fd3");
    ssize_t n;
    while ((n = read(3, buffer, sizeof buffer)) > 0) {
      printf("@fd3 %.*s\n", (int)(n - (buffer[n - 1] == '\n')), buffer);
      if (write(3, buffer, (size_t)n) != n) break;
      break;
    }
  }
  if (property(argc, argv, "standin.stdin")) {
    char line[256];
    while (fgets(line, sizeof line, stdin)) { printf("@stdin %s", line); if (!strcmp(line, "end\n")) break; }
  }
  const char *port = property(argc, argv, "standin.serve");
  const char *requests = property(argc, argv, "standin.requests");
  if (port) serve(atoi(port), requests ? atoi(requests) : 0);
  const char *code = property(argc, argv, "standin.exit");
  if (code) { fprintf(stderr, "Exception in thread \"main\": stand-in asked to end with %s\n", code); return atoi(code); }
  puts("@done");
  return 0;
}
