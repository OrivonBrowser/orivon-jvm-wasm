// The largest datagram over IPv6: 65,527 bytes (65,535 less the header of 8), 20 more than over IPv4. The host of orivon-shim 0.16.2 in Node: "65527: Message too large", 3 of 3.
// What Linux prints was NOT run: the machine this was found on has no IPv6. By OpenJDK's test and the size of the field, "sent 65527 got 65527" and then an error for 65528.
#include <arpa/inet.h>
#include <errno.h>
#include <stdio.h>
#include <string.h>
#include <sys/socket.h>
static char out[70000], in[70000];
int main(void) {
  int a = socket(AF_INET6, SOCK_DGRAM, 0), b = socket(AF_INET6, SOCK_DGRAM, 0), size = 200000;
  setsockopt(b, SOL_SOCKET, SO_SNDBUF, &size, sizeof size); setsockopt(a, SOL_SOCKET, SO_RCVBUF, &size, sizeof size);
  struct sockaddr_in6 to = {.sin6_family = AF_INET6, .sin6_addr = IN6ADDR_LOOPBACK_INIT}; socklen_t n = sizeof to;
  if (bind(a, (struct sockaddr *) &to, sizeof to) || getsockname(a, (struct sockaddr *) &to, &n)) { perror("bind"); return 1; }
  for (int len = 65507; len <= 65528; len += len == 65507 ? 20 : 1) {
    ssize_t s = sendto(b, out, len, 0, (struct sockaddr *) &to, sizeof to);
    if (s < 0) printf("%d: %s\n", len, strerror(errno)); else printf("sent %d got %d\n", (int) s, (int) recv(a, in, sizeof in, 0));
  }
}
