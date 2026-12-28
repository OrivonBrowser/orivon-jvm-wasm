#define _GNU_SOURCE
#include <stdio.h>
#include <string.h>
#include <errno.h>
#include <stdlib.h>
#include <time.h>
#include <sys/mman.h>
#define M (1<<20)
static double now(){struct timespec t;clock_gettime(CLOCK_MONOTONIC,&t);return t.tv_sec*1e3+t.tv_nsec/1e6;}
static int zero(char*p,size_t n){for(size_t i=0;i<n;i+=512)if(p[i])return 0;return 1;}
static void rss(const char*w){FILE*f=fopen("/proc/self/statm","r");long a=0,b=0;if(f){fscanf(f,"%ld %ld",&a,&b);fclose(f);}fprintf(stderr,"%s: size %ld rss %ld\n",w,a,b);}
int main(int c,char**v){ int P=PROT_READ|PROT_WRITE, F=MAP_PRIVATE|MAP_ANONYMOUS|MAP_NORESERVE; double t=now();
 rss("start");
 char*r=mmap(0,600*M,PROT_NONE,F,-1,0); printf("reserve %s\n",r==MAP_FAILED?strerror(errno):"ok"); fprintf(stderr,"reserve ms %.1f\n",now()-t); rss("reserved");
 t=now(); char*q=mmap(r+64*M,64*M,P,F|MAP_FIXED,-1,0); printf("commit %d\n",q==r+64*M); fprintf(stderr,"commit ms %.1f\n",now()-t); printf("zero %d\n",zero(q,64*M)); memset(q,7,64*M);
 t=now(); q=mmap(r+64*M,64*M,PROT_NONE,F|MAP_FIXED,-1,0); printf("uncommit %d\n",q==r+64*M); fprintf(stderr,"uncommit ms %.1f\n",now()-t);
 t=now(); q=mmap(r+96*M,64*M,P,F|MAP_FIXED,-1,0); printf("recommit %d zero %d\n",q==r+96*M,zero(q,64*M)); fprintf(stderr,"recommit ms %.1f\n",now()-t);
 q=mmap(r+130*M,65536,P,F|MAP_FIXED,-1,0); printf("small zero %d\n",zero(q,65536)); r[97*M]=1; mmap(r+96*M,65536,P,F|MAP_FIXED,-1,0); printf("neighbour kept %d\n",r[97*M]);
 printf("trim %d %d\n",munmap(r,10*M),munmap(r+500*M,100*M)); printf("kept %d\n",r[97*M]);
 char*s=mmap(0,8*M,P,F,-1,0); printf("other in the hole or elsewhere, zero %d apart %d\n",zero(s,8*M), s+8*M<=r+10*M||s>=r+500*M); memset(s,1,8*M);
 char*h=mmap((void*)(r+500*M),4*M,PROT_NONE,F,-1,0); fprintf(stderr,"hint taken %d\n",h==r+500*M); 
 printf("release %d\n",munmap(r+10*M,490*M)); char*z=mmap(0,600*M,PROT_NONE,F,-1,0); printf("again %s\n",z==MAP_FAILED?strerror(errno):"ok"); z=mmap(z,600*M,P,F|MAP_FIXED,-1,0); printf("zero %d\n",z==MAP_FAILED?-1:zero(z,600*M));
 for(int i=0;i<200;i++){t=now();char*a=mmap(0,2*M,PROT_NONE,F,-1,0);if(a==MAP_FAILED){printf("fail %d\n",i);break;}mmap(a,65536,P,F|MAP_FIXED,-1,0);a[0]=1;}
 fprintf(stderr,"last reserve+commit ms %.2f\n",now()-t);
 // malloc still works beside
 char*m=malloc(50*M); printf("malloc %d\n",m!=0); memset(m,3,50*M); free(m); printf("s %d\n",s[4*M]); rss("end");
}
