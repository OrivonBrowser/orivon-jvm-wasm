// A last call that hands on a struct by value. Linux: 1 2 3 4. orivon-c++ -O2 of the kit 0.3.0 (ORIVON_BUILD=eh, pic): 7 2 3 4.
#include <stdio.h>
struct R{int a,b,c,d;}; __attribute__((noinline)) void g(R r){ volatile int big[40]; for(int i=0;i<40;i++)big[i]=7; printf("%d %d %d %d\n",r.a,r.b,r.c,r.d);} __attribute__((noinline)) void f(const R&r){g(r);}
int main(){R r={1,2,3,4}; f(r);}
