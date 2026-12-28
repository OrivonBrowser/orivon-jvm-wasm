// Host limit: a connected UDP socket that sends to a loopback port nobody holds gets no answer; Linux fails the next call with ECONNREFUSED (the ICMP port unreachable).
// Java sees SocketTimeoutException where desktop Java throws PortUnreachableException. Linux prints: "udp to a closed port: poll 1, recv -1 Connection refused";
// here "poll 0, recv -1 Resource temporarily unavailable". The browser tells a page of no ICMP, and the host cannot know who else on the computer holds the port.
#include <arpa/inet.h>
#include <errno.h>
#include <netinet/in.h>
#include <poll.h>
#include <stdio.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>
int main(void) {
  struct sockaddr_in a = {.sin_family = AF_INET}; a.sin_addr.s_addr = htonl(INADDR_LOOPBACK); socklen_t n = sizeof a;
  int b = socket(AF_INET, SOCK_DGRAM, 0); bind(b, (void *)&a, n); getsockname(b, (void *)&a, &n); close(b);
  int s = socket(AF_INET, SOCK_DGRAM, 0); connect(s, (void *)&a, n); send(s, "x", 1, 0); usleep(100000); struct pollfd p = {s, POLLIN, 0}; int k = poll(&p, 1, 1500); char c; int r = recv(s, &c, 1, MSG_DONTWAIT);
  printf("udp to a closed port: poll %d, recv %d %s\n", k, r, r < 0 ? strerror(errno) : ""); 
  return 0; }
