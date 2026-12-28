// Host fault: kernel/sockets/tcp.ts dials ::ffff:a.b.c.d as an IPv6 address, which fails with EAFNOSUPPORT on a computer without IPv6.
// Around it: -Djava.net.preferIPv4Stack=true.
// An IPv6 stream socket connects to an IPv4 address written ::ffff:a.b.c.d, as every socket of Java does. Linux: connect 0, peer family 10 there, 2 here, ::ffff:127.0.0.1
#include <arpa/inet.h>
#include <errno.h>
#include <stdio.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>
static void try(int v6server, int v6only0, int bindfirst) {
  struct sockaddr_in6 s6 = {.sin6_family = AF_INET6}; struct sockaddr_in s4 = {.sin_family = AF_INET}; s4.sin_addr.s_addr = v6server ? 0 : htonl(INADDR_LOOPBACK);
  int s = socket(v6server ? AF_INET6 : AF_INET, SOCK_STREAM, 0), off = 0; socklen_t z;
  if (v6server) { setsockopt(s, IPPROTO_IPV6, IPV6_V6ONLY, &off, 4); bind(s, (void *)&s6, z = sizeof s6); getsockname(s, (void *)&s6, &z); }
  else { bind(s, (void *)&s4, z = sizeof s4); getsockname(s, (void *)&s4, &z); s6.sin6_port = s4.sin_port; }
  listen(s, 5); int c = socket(AF_INET6, SOCK_STREAM, 0); if (v6only0) setsockopt(c, IPPROTO_IPV6, IPV6_V6ONLY, &off, 4);
  if (bindfirst) { struct sockaddr_in6 b = {.sin6_family = AF_INET6}; printf("bind %d ", bind(c, (void *)&b, sizeof b)); }
  struct sockaddr_in6 to = {.sin6_family = AF_INET6, .sin6_port = s6.sin6_port}; inet_pton(AF_INET6, "::ffff:127.0.0.1", &to.sin6_addr);
  int r = connect(c, (void *)&to, sizeof to); printf("server v%d, V6ONLY=0 %d, bound %d: connect %d %s", v6server ? 6 : 4, v6only0, bindfirst, r, r ? strerror(errno) : "");
  char t[64]; struct sockaddr_in6 p = {0}; z = sizeof p; getpeername(c, (void *)&p, &z); printf(" peer family %d %s\n", p.sin6_family, inet_ntop(AF_INET6, &p.sin6_addr, t, 64)); close(c); close(s); }
int main(void) { try(0, 0, 0); try(0, 1, 0); try(0, 1, 1); try(1, 0, 0); try(1, 1, 0); }
