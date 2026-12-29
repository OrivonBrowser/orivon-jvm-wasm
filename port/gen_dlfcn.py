#!/usr/bin/env python3
"""Writes the name table of a JDK linked into one static WebAssembly program.

A static JDK finds its JNI functions (JNI_OnLoad_<lib>, Java_*) with
dlopen(NULL) and dlsym. A static program has no symbols to look through, and
the C library of a build without shared libraries has no dlopen, dlsym,
dlclose or dlerror at all (it has dladdr and dl_iterate_phdr). So this reads
the objects in the static libraries that are linked, and writes C that defines
those four over a table of every function there that is looked up by name.

wasm-ld does not join a declaration to a definition of another signature, so
each symbol is declared with its exact one, read from the object.

With ORIVON_BUILD=pic the C library has a real loader, and the program is
linked with --wrap=dlopen, dlsym, dlclose: the functions written
here stand in front of it. They answer for the program itself from the table
and hand every file to the loader.

usage: gen_dlfcn.py out.c lib1.a lib2.a ... [object.o ...]
"""

import os
import re
import sys

# Symbols the JDK looks up by name at run time.
WANTED = re.compile(
    r"^(Java_|JNI_OnLoad|JNI_OnUnload|Agent_OnLoad|Agent_OnUnload|Agent_OnAttach|"
    r"jdwpTransport_OnLoad|JVM_|JNI_|JDK_|jio_|ZIP_|JLI_|JIMAGE_|JNU_|"
    r"VerifyClass|GetStringPlatformChars|jvmLauncher|"
    # java.desktop lays out text through java.lang.foreign (sun.font.HBShaper).
    r"HB[A-Z][a-z]|jdk_hb_shape|"
    # freetypeScaler.c asks for whole-pixel hinting, as on Linux.
    r"FT_Property_Set|"
    # awt_Mlib.c: affine transforms, convolutions and look-ups of pictures.
    r"j2d_mlib_)"
)

# Functions of the C library that are looked up by name, where the name is not
# the function's own: off_t has 64 bits here, so there is one of each.
LIBC_ALIASES = {
    "fdopendir64": "fdopendir",
    "fstatat64": "fstatat",
    "openat64": "openat",
}

# By HotSpot and the JDK's libraries.
LIBC_JDK = """
copy_file_range fdopendir pthread_condattr_setclock renameat sched_getcpu
sigaction statx unlinkat
"""

# By Java programs, through Linker.nativeLinker().defaultLookup(): on Linux all
# of libc and libm; here the functions of standard C and those of POSIX and Linux
# that programs name. A structure of theirs is laid out as on a Linux of 32 bits.
# Not alarm, setitimer, timer_create, shm_open, sem_open, shmat: a program that names
# one is rewritten by the host, a check in each loop or a second memory behind each
# access, and java.wasm grows by 0.3 or 14 MB and slows down for everybody.
LIBC_PROGRAMS = """
memchr memcmp memcpy memmove memset strcat strchr strcmp strcoll strcpy strcspn
strerror strlen strncat strncmp strncpy strpbrk strrchr strspn strstr strtok
strxfrm strdup strndup strnlen strtok_r strcasecmp strncasecmp strsep stpcpy
stpncpy strerror_r strsignal memmem memccpy mempcpy strcasestr strchrnul
abort abs atexit atof atoi atol atoll bsearch calloc div exit free getenv labs
ldiv llabs lldiv malloc mblen mbstowcs mbtowc qsort rand realloc srand strtod
strtof strtol strtold strtoll strtoul strtoull system wcstombs wctomb _Exit
aligned_alloc posix_memalign setenv unsetenv putenv realpath mkstemp mkdtemp
random srandom rand_r getrandom getentropy
clearerr fclose feof ferror fflush fgetc fgetpos fgets fopen fprintf fputc fputs
fread freopen fscanf fseek fsetpos ftell fwrite getc getchar perror printf putc
putchar puts remove rename rewind scanf setbuf setvbuf snprintf sprintf sscanf
tmpfile ungetc vfprintf vprintf vsnprintf vsprintf vsscanf fdopen fileno popen
pclose getline getdelim fseeko ftello dprintf asprintf vasprintf fmemopen
open_memstream
isalnum isalpha isblank iscntrl isdigit isgraph islower isprint ispunct isspace
isupper isxdigit tolower toupper
acos acosf acosh acoshf asin asinf asinh asinhf atan atan2 atan2f atanf atanh
atanhf cbrt cbrtf ceil ceilf copysign copysignf cos cosf cosh coshf erf erfc
erfcf erff exp exp2 exp2f expf expm1 expm1f fabs fabsf fdim fdimf floor floorf
fma fmaf fmax fmaxf fmin fminf fmod fmodf frexp frexpf hypot hypotf ilogb
ilogbf ldexp ldexpf lgamma lgammaf llrint llrintf llround llroundf log log10
log10f log1p log1pf log2 log2f logb logbf logf lrint lrintf lround lroundf modf
modff nan nanf nearbyint nearbyintf nextafter nextafterf pow powf remainder
remainderf remquo remquof rint rintf round roundf scalbln scalblnf scalbn
scalbnf sin sinf sinh sinhf sqrt sqrtf tan tanf tanh tanhf tgamma tgammaf trunc
truncf
asctime clock ctime difftime gmtime localtime mktime strftime time asctime_r
ctime_r gmtime_r localtime_r clock_gettime clock_getres nanosleep gettimeofday
timegm tzset
localeconv setlocale raise signal kill
btowc fgetwc fgetws fputwc fputws fwide fwprintf getwc getwchar mbrlen mbrtowc
mbsinit mbsrtowcs putwc putwchar swprintf swscanf ungetwc wcrtomb wcscat wcschr
wcscmp wcscoll wcscpy wcscspn wcsftime wcslen wcsncat wcsncmp wcsncpy wcspbrk
wcsrchr wcsrtombs wcsspn wcsstr wcstod wcstof wcstok wcstol wcstoll wcstoul
wcstoull wcsxfrm wmemchr wmemcmp wmemcpy wmemmove wmemset wprintf iswalnum
iswalpha iswblank iswcntrl iswctype iswdigit iswgraph iswlower iswprint iswpunct
iswspace iswupper iswxdigit towctrans towlower towupper wctrans wctype
access chdir chmod chown close creat dup dup2 dup3 execv execve execvp
fchdir fchmod fchown fcntl fdatasync flock fsync ftruncate getcwd getegid
geteuid getgid gethostname getlogin getpagesize getpgid getpgrp getpid getppid
getsid getuid ioctl isatty lchown link lseek mkdir mkfifo open openat pause pipe
pipe2 pread pwrite read readlink readv rmdir setgid setpgid setsid setuid sleep
symlink sync sysconf truncate ttyname umask uname unlink usleep wait waitpid
write writev _exit gettid
accept accept4 bind connect getpeername getsockname getsockopt htonl htons
inet_addr inet_ntop inet_pton listen ntohl ntohs poll recv recvfrom select send
sendto setsockopt shutdown socket socketpair getaddrinfo freeaddrinfo
gai_strerror eventfd epoll_create1 epoll_ctl epoll_wait
madvise mmap mprotect msync munmap getauxval getpriority getrlimit
getrusage prctl sched_yield setpriority setrlimit sysinfo opendir readdir
closedir stat fstat lstat fstatat statvfs utimensat futimens
getgroups getgrouplist getpwuid getpwuid_r getpwnam getpwnam_r getgrgid getgrgid_r
getgrnam getgrnam_r seteuid setegid getresuid getresgid getlogin_r
tcgetattr tcsetattr tcdrain tcflow tcflush tcsendbreak tcgetpgrp tcsetpgrp
cfmakeraw cfgetispeed cfgetospeed cfsetispeed cfsetospeed ttyname_r openpty
posix_openpt grantpt unlockpt ptsname ptsname_r
regcomp regexec regerror regfree glob globfree fnmatch getopt getopt_long nftw
iconv_open iconv iconv_close nl_langinfo newlocale uselocale freelocale
strptime strlcpy strlcat ffs memrchr rawmemchr bcmp bcopy bzero index rindex
reallocarray malloc_usable_size secure_getenv clearenv mkostemp mkstemps
drand48 srand48 lrand48 strtoimax strtoumax wcwidth wcswidth wcsdup mbsnrtowcs
wcsnrtombs exp10 sincos j0 j1 jn y0 y1 yn timespec_get basename dirname
__errno_location syscall pthread_self pthread_kill sigemptyset sigfillset
sigaddset sigdelset sigismember sigprocmask pthread_sigmask sigpending
sigsuspend sigwait sigtimedwait killpg clock_nanosleep getloadavg get_nprocs
sched_getaffinity sched_setaffinity posix_spawn posix_spawnp waitid wait3 wait4
pselect ppoll epoll_create epoll_pwait timerfd_create timerfd_settime
timerfd_gettime signalfd inotify_init1 inotify_add_watch inotify_rm_watch
memfd_create sem_init sem_destroy sem_wait sem_trywait
sem_timedwait sem_post sem_getvalue
gethostbyname getnameinfo getservbyname inet_aton inet_ntoa if_nametoindex
if_indextoname getifaddrs freeifaddrs sendmsg recvmsg sendfile
mlock munlock mincore posix_fallocate posix_fadvise fallocate lockf preadv
pwritev readlinkat symlinkat linkat mkdirat fchmodat fchownat faccessat
scandir alphasort dirfd rewinddir seekdir telldir pathconf fpathconf confstr
statfs fstatfs fstatvfs utime utimes futimes getxattr setxattr listxattr
removexattr lgetxattr fgetxattr fsetxattr syslog openlog closelog dladdr
"""
LIBC = {**{n: n for n in (LIBC_JDK + LIBC_PROGRAMS).split()}, **LIBC_ALIASES}
LIBC_HEADERS = """
arpa/inet.h ctype.h dirent.h dlfcn.h errno.h fcntl.h fnmatch.h ftw.h getopt.h
glob.h grp.h iconv.h ifaddrs.h inttypes.h langinfo.h libgen.h locale.h malloc.h
math.h net/if.h netdb.h poll.h pthread.h pty.h pwd.h regex.h sched.h
semaphore.h signal.h spawn.h stdio.h stdlib.h string.h strings.h sys/auxv.h sys/epoll.h sys/eventfd.h
sys/file.h sys/inotify.h sys/ioctl.h sys/mman.h sys/prctl.h sys/random.h sys/resource.h
sys/select.h sys/sendfile.h sys/signalfd.h sys/socket.h sys/stat.h
sys/statfs.h sys/statvfs.h sys/sysinfo.h sys/time.h sys/timerfd.h
sys/uio.h sys/utsname.h sys/wait.h sys/xattr.h syslog.h termios.h time.h unistd.h utime.h wchar.h wctype.h
""".split()

C_TYPES = {0x7F: "int", 0x7E: "long long", 0x7D: "float", 0x7C: "double"}


def leb(buf, pos):
    result = shift = 0
    while True:
        b = buf[pos]
        pos += 1
        result |= (b & 0x7F) << shift
        shift += 7
        if not b & 0x80:
            return result, pos


def name_at(buf, pos):
    n, pos = leb(buf, pos)
    return buf[pos : pos + n].decode(), pos + n


def parse_object(buf):
    """Yield (name, kind, signature) for defined global symbols in a wasm object."""
    if buf[:4] != b"\0asm":
        return
    types, func_types, imported_funcs = [], [], 0
    symtab = None
    pos = 8
    while pos < len(buf):
        sid = buf[pos]
        size, pos = leb(buf, pos + 1)
        end = pos + size
        if sid == 1:  # type
            count, p = leb(buf, pos)
            for _ in range(count):
                p += 1  # 0x60
                np, p = leb(buf, p)
                params = list(buf[p : p + np])
                p += np
                nr, p = leb(buf, p)
                results = list(buf[p : p + nr])
                p += nr
                types.append((params, results))
        elif sid == 2:  # import
            count, p = leb(buf, pos)
            for _ in range(count):
                _, p = name_at(buf, p)
                _, p = name_at(buf, p)
                kind = buf[p]
                p += 1
                if kind == 0:
                    t, p = leb(buf, p)
                    func_types.append(t)
                    imported_funcs += 1
                elif kind == 1:  # table
                    p += 1
                    flags, p = leb(buf, p)
                    _, p = leb(buf, p)
                    if flags & 1:
                        _, p = leb(buf, p)
                elif kind == 2:  # memory
                    flags, p = leb(buf, p)
                    _, p = leb(buf, p)
                    if flags & 1:
                        _, p = leb(buf, p)
                elif kind == 3:  # global
                    p += 2
                elif kind == 4:  # tag
                    p += 1
                    _, p = leb(buf, p)
        elif sid == 3:  # function
            count, p = leb(buf, pos)
            for _ in range(count):
                t, p = leb(buf, p)
                func_types.append(t)
        elif sid == 0:
            cname, p = name_at(buf, pos)
            if cname == "linking":
                symtab = (p, end)
        pos = end
    if symtab is None:
        return
    p, end = symtab
    _, p = leb(buf, p)  # version
    while p < end:
        sub = buf[p]
        size, p = leb(buf, p + 1)
        sub_end = p + size
        if sub == 8:  # WASM_SYMBOL_TABLE
            count, q = leb(buf, p)
            for _ in range(count):
                kind = buf[q]
                flags, q = leb(buf, q + 1)
                undefined = flags & 0x10
                local = flags & 0x02
                explicit_name = flags & 0x40
                name = None
                if kind in (0, 2, 4, 5):  # function, global, tag, table
                    index, q = leb(buf, q)
                    if not undefined or explicit_name:
                        name, q = name_at(buf, q)
                    if kind == 0 and name and not undefined and not local:
                        params, results = types[func_types[index]]
                        yield name, "func", (params, results)
                elif kind == 1:  # data
                    name, q = name_at(buf, q)
                    if not undefined:
                        _, q = leb(buf, q)
                        _, q = leb(buf, q)
                        _, q = leb(buf, q)
                        if not local:
                            yield name, "data", None
                elif kind == 3:  # section
                    _, q = leb(buf, q)
        p = sub_end


def archive_members(path):
    """Yield (member bytes, export_all). A plain object is one of the port's
    own, and all it defines can be looked up."""
    data = open(path, "rb").read()
    if data[:8] != b"!<arch>\n":
        yield data, True
        return
    pos = 8
    while pos + 60 <= len(data):
        hdr = data[pos : pos + 60]
        size = int(hdr[48:58].decode().strip())
        body = data[pos + 60 : pos + 60 + size]
        name = hdr[:16].decode().strip()
        if name.startswith("#1/"):  # BSD long name
            n = int(name[3:])
            body = body[n:]
        yield body, False
        pos += 60 + size + (size & 1)


def c_decl(i, name, kind, sig):
    # A private C name bound to the real symbol by an asm label, so the
    # declaration cannot clash with a system header's prototype.
    if kind == "data":
        return 'extern char s%d __asm__("%s");' % (i, name)
    params, results = sig
    ret = C_TYPES[results[0]] if results else "void"
    args = ", ".join(C_TYPES[t] for t in params) or "void"
    return 'extern %s s%d(%s) __asm__("%s");' % (ret, i, args, name)


def main():
    pic = os.environ.get("ORIVON_BUILD") == "pic"
    out, archives = sys.argv[1], sys.argv[2:]
    syms = {}
    for a in archives:
        for member, export_all in archive_members(a):
            for name, kind, sig in parse_object(member):
                if export_all or WANTED.match(name):
                    syms[name] = (kind, sig)
    for name in LIBC:
        syms.setdefault(name, ("libc", None))
    names = sorted(syms)
    with open(out, "w") as f:
        f.write("// Generated by port/gen_dlfcn.py. Do not edit.\n")
        f.write("#define _GNU_SOURCE\n#include <stdarg.h>\n#include <stddef.h>\n#include <dlfcn.h>\n")
        for h in LIBC_HEADERS:
            f.write("#include <%s>\n" % h)
        f.write("\n")
        for i, n in enumerate(names):
            if syms[n][0] != "libc":
                f.write(c_decl(i, n, *syms[n]) + "\n")
        f.write("\nstatic const struct { const char* name; void* addr; } SYMS[] = {\n")
        for i, n in enumerate(names):
            target = LIBC[n] if syms[n][0] == "libc" else "s%d" % i
            f.write('  {"%s", (void*)&%s},\n' % (n, target))
        f.write("};\n\n")
        f.write(DLFCN_PIC if pic else DLFCN_IMPL)
    print("%s: %d symbols" % (out, len(names)))


DLFCN_IMPL = r"""
#define NSYMS (sizeof(SYMS) / sizeof(SYMS[0]))
static void* const SELF = (void*)&SYMS;
static _Thread_local char message[512];
static _Thread_local int unread;

// The C library's own dladdr and dl_iterate_phdr leave their errors here too.
void __dl_seterr(const char* format, ...) {
  va_list ap;
  va_start(ap, format);
  vsnprintf(message, sizeof message, format, ap);
  va_end(ap);
  unread = 1;
}

char* dlerror(void) {
  if (!unread) return NULL;
  unread = 0;
  return message;
}

void* dlopen(const char* file, int mode) {
  (void)mode;
  if (file == NULL) return SELF;
  if (access(file, F_OK) != 0) {
    __dl_seterr("%s: cannot open shared object file: No such file or directory", file);
  } else {
    __dl_seterr("%s: this Java is one static program, which loads no native library", file);
  }
  return NULL;
}

int dlclose(void* handle) { (void)handle; return 0; }

// Any handle is the program: SELF, RTLD_DEFAULT and RTLD_NEXT see one table.
void* dlsym(void* restrict handle, const char* restrict name) {
  (void)handle;
  size_t lo = 0, hi = NSYMS;
  while (lo < hi) {
    size_t mid = (lo + hi) / 2;
    int c = strcmp(SYMS[mid].name, name);
    if (c == 0) return SYMS[mid].addr;
    if (c < 0) lo = mid + 1; else hi = mid;
  }
  __dl_seterr("undefined symbol: %s", name);
  return NULL;
}
"""
DLFCN_PIC = r"""
#define NSYMS (sizeof(SYMS) / sizeof(SYMS[0]))
static void* const SELF = (void*)&SYMS;

void* __real_dlopen(const char* file, int mode);
void* __real_dlsym(void* restrict handle, const char* restrict name);
int __real_dlclose(void* handle);

// These two return once every thread has heard of them, which one that computes does
// not by itself: HotSpot sees to that between a 1 and a 0 (port/jit/wasmJitHost.hpp).
void orivon_host_wait(int begins);

static void* load(const char* file, int mode) {
  orivon_host_wait(1);
  void* handle = __real_dlopen(file, mode);
  orivon_host_wait(0);
  return handle;
}

static void* find(void* handle, const char* name) {
  orivon_host_wait(1);
  void* address = __real_dlsym(handle, name);
  orivon_host_wait(0);
  return address;
}

// What a library of the site calls as dlopen and dlsym (port/trim_exports.py).
__attribute__((visibility("default"), used)) void* orivon_library_dlopen(const char* file, int mode) { return load(file, mode); }
__attribute__((visibility("default"), used)) void* orivon_library_dlsym(void* handle, const char* name) { return find(handle, name); }

// dlopen(NULL) is the program; a file is the loader's.
void* __wrap_dlopen(const char* file, int mode) {
  return file == NULL ? SELF : load(file, mode);
}

int __wrap_dlclose(void* handle) { return handle == SELF ? 0 : __real_dlclose(handle); }

// The program's own names, then whatever the loader can add to them.
void* __wrap_dlsym(void* restrict handle, const char* restrict name) {
  if (handle == SELF || handle == RTLD_DEFAULT || handle == RTLD_NEXT) {
    size_t lo = 0, hi = NSYMS;
    while (lo < hi) {
      size_t mid = (lo + hi) / 2;
      int c = strcmp(SYMS[mid].name, name);
      if (c == 0) return SYMS[mid].addr;
      if (c < 0) lo = mid + 1; else hi = mid;
    }
    if (handle == SELF) handle = RTLD_DEFAULT;
  }
  return find(handle, name);
}
"""

if __name__ == "__main__":
    main()
