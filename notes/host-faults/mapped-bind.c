// Host fault: kernel/sockets/local-addresses.ts isOwn does not take ::ffff:127.0.0.1 for the loopback, on any computer. Around it: -Djava.net.preferIPv4Stack=true.
// An IPv6 socket is bound to an IPv4 address written ::ffff:127.0.0.1, as every socket of Java is. Linux with IPv6: every line 0.
#include <arpa/inet.h>
#include <errno.h>
#include <stdio.h>
#include <string.h>
#include <sys/socket.h>
int main(void) { for (int type = SOCK_STREAM; type <= SOCK_DGRAM; type++) for (int named = 0; named < 2; named++) { int off = 0, s = socket(AF_INET6, type, 0); setsockopt(s, IPPROTO_IPV6, IPV6_V6ONLY, &off, 4);
  struct sockaddr_in6 a = {.sin6_family = AF_INET6, .sin6_port = htons(named ? 28123 : 0)}; inet_pton(AF_INET6, "::ffff:127.0.0.1", &a.sin6_addr); int r = bind(s, (void *)&a, sizeof a);
  printf("%s bind %d %s", type == SOCK_STREAM ? "tcp" : "udp", r, r ? strerror(errno) : ""); if (type == SOCK_STREAM) { r = listen(s, 5); printf(" listen %d %s", r, r ? strerror(errno) : ""); } socklen_t z = sizeof a; getsockname(s, (void *)&a, &z); char t[64]; printf(" at %s port %d\n", inet_ntop(AF_INET6, &a.sin6_addr, t, 64), a.sin6_port != 0); } }
