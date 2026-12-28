// Address space given back and reserved again is zeroed, although PROT_NONE lets nobody read it: 512 MB resident.
//   orivon-cc -w reserve-again-touches.c -o r.wasm; run it with the argument 0 to 7 and look at the resident size.
// Resident size of the whole run in MB, on this host:
//   0 reserved once 123   1 given back, reserved again 628   2 with an address wished for 116   3 both ends given back 117
//   4 readable, untouched 121   5 PROT_NONE over PROT_NONE 632   6 MADV_DONTNEED of what nobody touched 627   7 huge pages 115
// Linux: every one stays under 2 MB, and /proc/self/statm says so.
// HotSpot reserves its heap this way; patch 0102 makes it reserve once. 5 and 6 are what it does when it uncommits.
#include <sys/mman.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define F (MAP_PRIVATE|MAP_ANONYMOUS|MAP_NORESERVE)
static long rss(void){char b[4096];FILE*f=fopen("/proc/self/statm","r");long a;fscanf(f,"%ld",&a);fclose(f);return a;}
int main(int c,char**v){int m=atoi(v[1]);size_t n=512u<<20;char*p;
 if(m==0){p=mmap(0,n,PROT_NONE,F,-1,0);}
 if(m==1){p=mmap(0,n,PROT_NONE,F,-1,0);munmap(p,n);p=mmap(0,n,PROT_NONE,F,-1,0);}           // reserved, given back, reserved again
 if(m==2){p=mmap((void*)0x30000000,n,PROT_NONE,F,-1,0);}                                    // with a wish
 if(m==3){p=mmap(0,n+(16<<20),PROT_NONE,F,-1,0);munmap(p,1<<20);munmap(p+(1<<20)+n,15<<20);}
 if(m==4){p=mmap(0,n,PROT_READ|PROT_WRITE,F,-1,0);}
 if(m==5){p=mmap(0,n,PROT_NONE,F,-1,0);mmap(p,n,PROT_NONE,F|MAP_FIXED,-1,0);}
 if(m==6){p=mmap(0,n,PROT_NONE,F,-1,0);madvise(p,n,MADV_DONTNEED);}
 if(m==7){p=mmap(0,n,PROT_NONE,F,-1,0);madvise(p,n,MADV_HUGEPAGE);madvise(p,n,MADV_NOHUGEPAGE);}
 printf("mode %d ok %d\n",m,p!=MAP_FAILED);}
