// /proc/<pid>/stat field 22, a process's start time, is the same at every read on Linux. A host that works out the moment
// the computer started from the time now gives another number at a later read, and a program that keys a process by
// (pid, start time) takes it for another process: Java's ProcessHandle.current().info() then comes back empty.
#include <stdio.h>
#include <string.h>
#include <unistd.h>
static unsigned long long started(void) {
  char line[1024] = {0};
  FILE *f = fopen("/proc/self/stat", "r");
  if (!f || !fgets(line, sizeof line, f)) return 0;
  fclose(f);
  char *at = strrchr(line, ')') + 2;
  for (int field = 3; field < 22; field++) at = strchr(at, ' ') + 1;
  unsigned long long value = 0;
  sscanf(at, "%llu", &value);
  return value;
}
int main(void) {
  unsigned long long first = started();
  int moved = 0;
  for (int i = 0; i < 40; i++) { usleep(50000); if (started() != first) moved = 1; }
  printf("start time %s\n", moved ? "moved" : "stays");
  return 0;
}
