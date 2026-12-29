// A program that runs on and opens and closes files keeps, in its page, something of every one of them until it ends: the page's memory grows without end.
// Nothing is printed: a page starts this (`child_process.spawn`, `inPage`) and its heap is taken after a collection (DevTools) while it sleeps, for 1,000 and
// for 8,000 files: 25 MB and 47 MB here, about 3 KB a file. On Linux the memory of the process is the same after both. tests/life/7-heap.mjs shows it with Java.
//
// Cause: src/shim/worker/orivon-server.ts. `describe` keeps each handle it names to a Worker in `handles`, and lets it go when `handle.closed` settles; a file
// handle has no `closed`, and `call` (the way that is not the blocking one, `answerNow`) does nothing at its `close`. The map keeps the browser's handle object,
// about 8 functions each, until the Worker ends. What would do, tried in a built site: in `call`, once a `close` has succeeded,
//   if ('handle' in request && request.method === 'close' && handles.get(request.handle)?.handle.closed === undefined) handles.delete(request.handle)
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>

int main(int argc, char **argv) {
  int files = argc > 1 ? atoi(argv[1]) : 20000;
  for (int i = 0; i < files; i++) {
    char name[32];
    snprintf(name, sizeof name, "f%d", i % 200);
    int fd = open(name, O_WRONLY | O_CREAT | O_TRUNC, 0644);
    if (fd < 0 || write(fd, "x", 1) != 1 || close(fd) != 0) { perror(name); return 1; }
  }
  sleep(argc > 2 ? atoi(argv[2]) : 120);
  return 0;
}
