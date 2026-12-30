// Host fault: a program a page starts with `inPage` is at the address the site serves it from, though `inPage.files` lists the same bytes at the
// path `argv0` names. Linux (`/usr/lib/jvm/orivon/bin/java`): "/usr/lib/jvm/orivon/bin/java"; in a tab: "/orivon-plugins/orivon-jvm-wasm/java.wasm".
// Node with `wasix-run.mjs --path` answers as Linux does. In a tab: JAVA_WASM=<this, built> LAUNCH_TAB=1 tests/launch.sh <root> 60
#include <stdio.h>
#include <unistd.h>
int main(void) { char b[4096] = {0}; readlink("/proc/self/exe", b, sizeof b - 1); printf("%s\n", b); }
