# SPDX-License-Identifier: MIT
# record.py <program> <file>: runs `<program> record` with a page at descriptor 3 that says 800x600 and answers each
# picture, and writes everything the program sent to <file>.
import os, socket, struct, subprocess, sys

ours, theirs = socket.socketpair()
program = subprocess.Popen([sys.argv[1], 'record'], env={**os.environ, 'ORIVON_JVM_WINDOWS': '1'},
                           stdout=subprocess.PIPE, preexec_fn=lambda: os.dup2(theirs.fileno(), 3), close_fds=False)
theirs.close()
ours.sendall(struct.pack('<IIii', 8, 1, 800, 600))
sent, at = b'', 0
while True:
    piece = ours.recv(65536)
    if not piece:
        break
    sent += piece
    while len(sent) - at >= 8:
        length, kind = struct.unpack_from('<II', sent, at)
        if len(sent) - at < 8 + length:
            break
        if kind == 18:
            ours.sendall(struct.pack('<IIi', 4, 3, struct.unpack_from('<i', sent, at + 8)[0]))
        at += 8 + length
open(sys.argv[2], 'wb').write(sent)
sys.stdout.write(program.stdout.read().decode())
sys.exit(program.wait())
