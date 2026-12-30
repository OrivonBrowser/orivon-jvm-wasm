// The end of a program that counts which of its lines ran (scripts/coverage.sh): writes the counts, in LLVM's raw form, to a file
// of its own in /tmp before the process goes, whichever way it goes. The linker sends _exit, _Exit and abort here (--wrap).
#include <fcntl.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <unistd.h>

int __llvm_profile_runtime;  // what counted code asks for, in place of LLVM's own start and end
extern uint64_t __llvm_profile_get_size_for_buffer(void);
extern int __llvm_profile_write_buffer(char *);
static int done;

static __attribute__((destructor)) void write_counts(void) {
  if (__atomic_exchange_n(&done, 1, __ATOMIC_SEQ_CST)) return;
  uint64_t size = __llvm_profile_get_size_for_buffer(), at = 0;
  char *bytes = malloc(size), name[80];
  if (bytes == NULL || __llvm_profile_write_buffer(bytes) != 0) return;
  struct timespec now;
  clock_gettime(CLOCK_REALTIME, &now);
  snprintf(name, sizeof name, "/tmp/%d-%lld-%ld.profraw", (int) getpid(), (long long) now.tv_sec, now.tv_nsec);
  int file = open(name, O_WRONLY | O_CREAT | O_EXCL, 0644);
  if (file < 0) return;
  while (at < size) {
    ssize_t n = write(file, bytes + at, size - at);
    if (n <= 0) break;
    at += n;
  }
  close(file);
}

extern _Noreturn void __real__exit(int);
extern _Noreturn void __real__Exit(int);
extern _Noreturn void __real_abort(void);
_Noreturn void __wrap__exit(int status) { write_counts(); __real__exit(status); }
_Noreturn void __wrap__Exit(int status) { write_counts(); __real__Exit(status); }
_Noreturn void __wrap_abort(void) { write_counts(); __real_abort(); }
