// A thread's own stack size, as pthread_getattr_np tells it: the library here tells no more than RLIMIT_STACK, 864 K in a page,
// whatever the thread was made with. Linux tells the 16384 K that were asked for, whatever the limit:
//   limit 8192 K / as it is 16384 K here 4 K below top / set 0 / raised 16384 K ... / back 16384 K ...
// The way around it: raise the limit for the one call (os::current_stack_base_and_size).
#define _GNU_SOURCE
#include <pthread.h>
#include <stdio.h>
#include <sys/resource.h>
static void show(const char*w){pthread_attr_t a;void*b;size_t s;pthread_getattr_np(pthread_self(),&a);pthread_attr_getstack(&a,&b,&s);printf("%s %zu K here %ld K below top\n",w,s>>10,(long)(((char*)b+s)-(char*)&a)>>10);}
static void*f(void*x){struct rlimit r,n;getrlimit(RLIMIT_STACK,&r);printf("limit %lld K\n",(long long)r.rlim_cur>>10);show("as it is");n=r;n.rlim_cur=n.rlim_max;printf("set %d\n",setrlimit(RLIMIT_STACK,&n));show("raised");setrlimit(RLIMIT_STACK,&r);show("back");return 0;}
int main(){pthread_attr_t a;pthread_t t;pthread_attr_init(&a);pthread_attr_setstacksize(&a,16<<20);pthread_create(&t,&a,f,0);pthread_join(t,0);return 0;}
