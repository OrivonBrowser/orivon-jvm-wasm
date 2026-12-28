#define _GNU_SOURCE
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <errno.h>
#include <pthread.h>
#include <sched.h>
#include <signal.h>
#include <unistd.h>
#include <fcntl.h>
#include <time.h>
#include <dlfcn.h>
#include <sys/prctl.h>
#include <sys/syscall.h>
#include <sys/sendfile.h>
#include <sys/sysinfo.h>
#include <sys/mman.h>
#include <sys/resource.h>
#include <sys/times.h>
#include <sys/auxv.h>
#include <linux/futex.h>
#define R(e) do { errno=0; long r=(long)(e); printf("%-60s %ld %s\n", #e, r, r==-1?strerror(errno):""); } while(0)
#define OK(e) do { errno=0; int r=!!(e); printf("%-60s %s %s\n", #e, r?"yes":"no", r?"":strerror(errno)); } while(0)
static int fx=1; static pid_t main_tid;
static void *waiter(void*a){ long r=syscall(SYS_futex,&fx,FUTEX_WAIT_PRIVATE,1,NULL,NULL,0); printf("futex woke, word %d r %ld tid differs %d\n",fx,r, (int)(syscall(SYS_gettid)!=main_tid)); 
 pthread_attr_t at; void*b; size_t s; R(pthread_getattr_np(pthread_self(),&at)); pthread_attr_getstack(&at,&b,&s); size_t g; pthread_attr_getguardsize(&at,&g); int x; printf("thread stack holds me %d size>=1M %d guard %zu\n",(char*)&x>(char*)b&&(char*)&x<(char*)b+s, s>=1<<20,g);
 clockid_t c; R(pthread_getcpuclockid(pthread_self(),&c)); struct timespec t; R(clock_gettime(c,&t)); return 0;}
static void h(int s, siginfo_t*i, void*u){ static const char m[]="handler ran\n"; write(1,m,12);} 
int main(void){ setvbuf(stdout,0,_IONBF,0);
 main_tid=syscall(SYS_gettid); OK(main_tid==gettid()); OK(main_tid==getpid());
 OK(prctl(PR_GET_TIMERSLACK)>=0); R(prctl(PR_SET_TIMERSLACK,1)); R(prctl(PR_SET_NAME,"abcdef")); char n[16]={0}; R(prctl(PR_GET_NAME,n)); puts(n);
 OK(syscall(SYS_membarrier,0,0,0)>=0); R(syscall(SYS_membarrier,1<<4,0,0)); R(syscall(SYS_membarrier,1<<3,0,0));
 cpu_set_t cs; OK(sched_getaffinity(0,sizeof cs,&cs)==0); OK(CPU_COUNT(&cs)>=1); OK(sysconf(_SC_NPROCESSORS_CONF)>=1); OK(sysconf(_SC_NPROCESSORS_ONLN)==CPU_COUNT(&cs));
 struct sysinfo si; R(sysinfo(&si)); OK((unsigned long long)si.totalram*si.mem_unit>100000000ull); printf("mem_unit %u total %lu free %lu\n",si.mem_unit,(unsigned long)si.totalram,(unsigned long)si.freeram);
 OK(sched_getcpu()>=0); printf("page %ld phys %ld\n",sysconf(_SC_PAGESIZE),sysconf(_SC_PHYS_PAGES));
 int f=open("/tmp/a",O_RDWR|O_CREAT|O_TRUNC,0600); write(f,"0123456789",10); int g=open("/tmp/b",O_RDWR|O_CREAT|O_TRUNC,0600); off_t o=2; R(sendfile(g,f,&o,5)); char b[20]={0}; pread(g,b,19,0); puts(b); printf("%d\n",(int)o);
 pthread_t t; pthread_attr_t a; pthread_attr_init(&a); R(pthread_attr_setstacksize(&a,1<<20)); pthread_create(&t,&a,waiter,0); usleep(200000); R(syscall(SYS_futex,&fx,FUTEX_WAKE_PRIVATE,1<<30,0,0,0)); pthread_join(t,0);
 pthread_attr_t at; void*sb; size_t ss; R(pthread_getattr_np(pthread_self(),&at)); pthread_attr_getstack(&at,&sb,&ss); int x; printf("main stack holds me %d size %zu\n",(char*)&x>(char*)sb&&(char*)&x<(char*)sb+ss,ss);
 struct sigaction sa={0}; sa.sa_sigaction=h; sa.sa_flags=SA_SIGINFO|SA_RESTART; for(int s=1;s<32;s++) if(s!=9&&s!=19) if(sigaction(s,&sa,0)) printf("sigaction %d %s\n",s,strerror(errno)); R(raise(SIGQUIT)); R(pthread_kill(pthread_self(),SIGUSR2));
 stack_t st; R(sigaltstack(0,&st)); struct rlimit rl; R(getrlimit(RLIMIT_STACK,&rl)); R(getrlimit(RLIMIT_NOFILE,&rl));
 clockid_t c; R(clock_getcpuclockid(0,&c)); R(pthread_getcpuclockid(pthread_self(),&c)); struct timespec ts; R(clock_getres(CLOCK_MONOTONIC,&ts)); printf("res %ld\n",ts.tv_nsec); struct tms tm; OK(times(&tm)!=-1);
 Dl_info di; R(dladdr((void*)main,&di)); printf("%s\n",di.dli_fname?di.dli_fname:"null"); 
 char l[200]; long k=readlink("/proc/self/exe",l,199); l[k<0?0:k]=0; printf("exe %ld %s\n",k,l);
 const char*fs[]={"/proc/self/maps","/proc/self/stat","/proc/self/status","/proc/stat","/proc/meminfo","/proc/cpuinfo","/proc/self/cgroup","/proc/self/mountinfo","/proc/cgroups","/proc/version","/proc/sys/kernel/threads-max","/proc/sys/vm/max_map_count","/proc/sys/kernel/pid_max","/sys/kernel/mm/transparent_hugepage/enabled","/sys/devices/system/cpu/online","/etc/os-release","/proc/self/coredump_filter","/proc/self/task","/proc/self/fd","/proc/self/cmdline","/proc/self/smaps_rollup"};
 for(int i=0;i<sizeof fs/sizeof*fs;i++){int d=open(fs[i],O_RDONLY); char q[61]={0}; long n=d<0?-1:read(d,q,60); for(char*p=q;*p;p++) if(*p=='\n')*p='|'; printf("%s: fd %d read %ld %s\n",fs[i],d<0?-1:0,n,q); if(d>=0) close(d);} 
 void*p=mmap(0,1<<20,PROT_NONE,MAP_PRIVATE|MAP_ANONYMOUS|MAP_NORESERVE,-1,0); printf("mmap none %s\n",p==MAP_FAILED?strerror(errno):"ok"); p=mmap(0,1<<20,PROT_READ|PROT_WRITE,MAP_PRIVATE|MAP_ANONYMOUS,-1,0); printf("mmap rw %s\n",p==MAP_FAILED?strerror(errno):"ok"); R(mprotect(p,4096,PROT_NONE)); R(madvise(p,65536,MADV_DONTNEED)); void*q=mmap(p,4096,PROT_READ|PROT_WRITE,MAP_PRIVATE|MAP_ANONYMOUS|MAP_FIXED,-1,0); printf("fixed %s\n",q==p?"ok":strerror(errno)); R(munmap((char*)p+65536,65536)); R(munmap(p,1<<20));
}
