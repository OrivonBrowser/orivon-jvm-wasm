// Counts what a process commits as Windows does: every private writable page asked for, touched or not (MAP_NORESERVE too), and whole
// thread stacks. Above COMMIT_LIMIT_MB a request is refused. Executable ranges are left out: V8 maps 512 MB a thread here, which it only reserves on Windows.
#include <map>
#include <pthread.h>
#include <sys/mman.h>
#include <sys/syscall.h>
#include <unistd.h>
#include <errno.h>
#include <stdlib.h>
#include <stdio.h>
#include <stdarg.h>
#include <dlfcn.h>
#include <string.h>
#include <atomic>
#include <mutex>
#include <fcntl.h>
typedef unsigned long U;
static std::map<U,U>& R(){ static auto*m=new std::map<U,U>; return *m; }
static pthread_mutex_t mu=PTHREAD_MUTEX_INITIALIZER; static U now_,peak_,limit_,refused_,refbytes_; static bool init_; static char logp[256];
static std::atomic<U> huge_{0};
static void init(){ if(init_)return; init_=true; const char*l=getenv("COMMIT_LIMIT_MB"); limit_=l?strtoul(l,0,10)<<20:~0ul; const char*p=getenv("COMMIT_LOG"); if(p) strncpy(logp,p,250); }
static int fd_=-2; static U toldp_,toldr_;
static void tell(){ if(!logp[0]||(peak_<toldp_+(16<<20)&&refused_==toldr_))return; toldp_=peak_;toldr_=refused_; if(fd_==-2){char q[300];snprintf(q,300,"%s.%d",logp,getpid());fd_=open(q,O_CREAT|O_WRONLY,0644);} char b[200]; int n=snprintf(b,200,"peak %7lu refused %5lu (%lu MB)          \n",peak_>>20,refused_,refbytes_>>20); if(fd_>=0&&pwrite(fd_,b,n,0)<0){} }
static U drop(U a,U b){ U n=0; auto&m=R(); auto it=m.lower_bound(a); if(it!=m.begin()){auto p=std::prev(it); if(p->second>a) it=p;}
  while(it!=m.end()&&it->first<b){ U s=it->first,e=it->second; it=m.erase(it); U x=s>a?s:a,y=e<b?e:b; n+=y-x; if(s<a)m[s]=a; if(e>b)m[b]=e; } return n; }
static U have(U a,U b){ U n=0; auto&m=R(); auto it=m.lower_bound(a); if(it!=m.begin()){auto p=std::prev(it); if(p->second>a) it=p;} for(;it!=m.end()&&it->first<b;++it){U x=it->first>a?it->first:a,y=it->second<b?it->second:b;n+=y-x;} return n; }
static void add(U a,U b){ now_-=drop(a,b); auto&m=R(); U s=a,e=b; auto it=m.lower_bound(a); if(it!=m.end()&&it->first==b){e=it->second;it=m.erase(it);} if(it!=m.begin()){auto p=std::prev(it); if(p->second==a){s=p->first;m.erase(p);}} m[s]=e; now_+=b-a; if(now_>peak_)peak_=now_; }
static U up(U n){return (n+4095)&~4095ul;}
static bool counts(int prot,int fl){ return (prot&PROT_WRITE)&&!(prot&PROT_EXEC)&&(fl&MAP_PRIVATE); }
static void* domap(void*a,size_t n,int prot,int fl,int fd,off_t o){ init(); n=up(n); bool c=counts(prot,fl)&&(fl&MAP_ANONYMOUS); pthread_mutex_lock(&mu);
  if(c&&now_+n>limit_){refused_++;refbytes_+=n;(tell(),pthread_mutex_unlock(&mu));errno=ENOMEM;return MAP_FAILED;}
  long r=syscall(SYS_mmap,a,n,prot,fl,fd,o); if(r!=-1){ if(c)add(r,r+n); else now_-=drop(r,r+n);} int e=errno; (tell(),pthread_mutex_unlock(&mu)); errno=e; return (void*)r; }
extern "C" void* mmap(void*a,size_t n,int p,int f,int fd,off_t o) noexcept {return domap(a,n,p,f,fd,o);}
extern "C" void* mmap64(void*a,size_t n,int p,int f,int fd,off64_t o) noexcept {return domap(a,n,p,f,fd,o);}
extern "C" int munmap(void*a,size_t n) noexcept { init(); n=up(n); pthread_mutex_lock(&mu); int r=syscall(SYS_munmap,a,n); if(!r)now_-=drop((U)a,(U)a+n); int e=errno; (tell(),pthread_mutex_unlock(&mu)); errno=e; return r; }
extern "C" int mprotect(void*a,size_t n,int p) noexcept { init(); n=up(n); pthread_mutex_lock(&mu); U x=(U)a; 
  if((p&PROT_WRITE)&&!(p&PROT_EXEC)){ U more=n-have(x,x+n); if(more&&now_+more>limit_){refused_++;refbytes_+=more;(tell(),pthread_mutex_unlock(&mu));errno=ENOMEM;return -1;} }
  int r=syscall(SYS_mprotect,a,n,p); if(!r){ if((p&PROT_WRITE)&&!(p&PROT_EXEC))add(x,x+n); else if(p==PROT_NONE||(p&PROT_EXEC)) now_-=drop(x,x+n);} int e=errno; (tell(),pthread_mutex_unlock(&mu)); errno=e; return r; }
struct S{void*(*f)(void*);void*a;U n;};
static void done(void*v){ pthread_mutex_lock(&mu); now_-=(U)v; (tell(),pthread_mutex_unlock(&mu)); }
static void* go(void*v){ S s=*(S*)v; free(v); void*r; pthread_cleanup_push(done,(void*)s.n); r=s.f(s.a); pthread_cleanup_pop(1); return r; }
extern "C" int pthread_create(pthread_t*t,const pthread_attr_t*at,void*(*f)(void*),void*a) noexcept { static auto real=(int(*)(pthread_t*,const pthread_attr_t*,void*(*)(void*),void*))dlsym(RTLD_NEXT,"pthread_create"); init();
  size_t n=8<<20; if(at)pthread_attr_getstacksize(at,&n); pthread_mutex_lock(&mu); if(now_+n>limit_){refused_++;refbytes_+=n;(tell(),pthread_mutex_unlock(&mu));return EAGAIN;} now_+=n; if(now_>peak_)peak_=now_; (tell(),pthread_mutex_unlock(&mu));
  S*s=(S*)malloc(sizeof(S)); *s={f,a,n}; int r=real(t,at,go,s); if(r){done((void*)n);free(s);} return r; }
