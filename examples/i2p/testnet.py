#!/usr/bin/env python3
"""A private I2P network on this computer, for machines that cannot reach the reseed hosts.

Starts N ordinary routers on 127.0.0.1, ports 20100 up (network id 99, so none of them can ever talk to the real
network), the first two floodfill, the second one serving a test site through an I2P server tunnel. With --join it
writes a config folder for the router under test, which is then started by hand against the same network.

  python3 -I testnet.py --base <i2p folder> --work <dir> --java <java> [--routers 6] [--floodfills 2] [--known 0] --join <config dir>

With --routers 60 --floodfills 8 --known 240 the router under test has the work of a start on the real network:
hundreds of descriptions to read, verify and keep, and some of the routers it picks do not answer.

Runs until killed (SIGTERM or Ctrl-C) and stops the routers it started. Prints the test site's address.
"""
import argparse, base64, hashlib, http.server, os, shutil, signal, socketserver, subprocess, sys, threading, time

MARK = 'orivon-jvm i2p testnet page'


def net_keys(port, floodfill, ip):  # a router banlists a peer whose connection comes from another address
    return {
        'router.networkID': '99', 'router.reseedDisable': 'true', 'i2np.allowLocal': 'true',
        'i2np.ntcp.hostname': ip, 'i2np.ntcp.autoip': 'false', 'i2np.ntcp.port': port,
        'i2np.udp.host': ip, 'i2np.udp.port': port, 'i2np.udp.internalPort': port,
        'i2np.udp.addressSources': 'config', 'i2np.upnp.enable': 'false', 'time.disabled': 'true',
        'router.floodfillParticipant': str(floodfill).lower(), 'router.rejectStartupTime': '0',
        # The shipped blocklist holds 127.0.0.0/8, where this network lives.
        'router.blocklist.enable': 'false',
    }


def read_props(path):
    props = {}
    if os.path.exists(path):
        with open(path, encoding='utf-8') as f:
            for line in f:
                if '=' in line and not line.startswith('#'):
                    k, v = line.rstrip('\n').split('=', 1)
                    props[k] = v
    return props


def write_props(path, props):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        f.writelines(f'{k}={v}\n' for k, v in props.items())


def identity(path):
    """The bytes of the RouterIdentity or Destination a file starts with: 384 key bytes and a certificate."""
    data = open(path, 'rb').read()
    return data[:387 + int.from_bytes(data[385:387], 'big')]


def b64(data):
    return base64.b64encode(data, altchars=b'-~').decode()


def seed(netdb, infos):
    for info in infos:
        name = b64(hashlib.sha256(identity(info)).digest())
        folder = os.path.join(netdb, 'r' + name[0])
        os.makedirs(folder, exist_ok=True)
        shutil.copy(info, os.path.join(folder, f'routerInfo-{name}.dat'))


class Page(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        body = f'<!doctype html><title>{MARK}</title><p>{MARK}</p>\n'.encode()
        self.send_response(200)
        self.send_header('Content-Type', 'text/html')
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *_):
        pass


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--base', required=True)
    ap.add_argument('--work', required=True)
    ap.add_argument('--java', required=True)
    ap.add_argument('--routers', type=int, default=6)
    ap.add_argument('--address', default='127.0.0.1', help='address of router {i}, for a network of several (see wire.sh)')
    ap.add_argument('--join-address', default='127.0.0.1', help='address of the router under test')
    ap.add_argument('--run', default='', help='command that starts what follows it where router {i} has its address')
    ap.add_argument('--floodfills', type=int, default=2)
    ap.add_argument('--known', type=int, default=0, help='so many more routers that everybody knows and nobody reaches')
    ap.add_argument('--join', help='config folder to write for the router under test')
    args = ap.parse_args()
    base, work = os.path.abspath(args.base), os.path.abspath(args.work)
    classpath = ':'.join(os.path.join(base, 'lib', n) for n in sorted(os.listdir(os.path.join(base, 'lib'))))

    site = socketserver.ThreadingTCPServer(('127.0.0.1', 0), Page)
    site.daemon_threads = True
    threading.Thread(target=site.serve_forever, daemon=True).start()

    dirs = []
    for i in range(args.routers):
        cfg = os.path.join(work, f'r{i}', 'config')
        dirs.append(cfg)
        port = str(20100 + i)
        keys = net_keys(port, i < args.floodfills, args.address.format(i=i))
        keys.update({'i2cp.disableInterface': 'true', 'router.sharePercentage': '80',
                     'i2np.bandwidth.inboundKBytesPerSecond': '1024', 'i2np.bandwidth.outboundKBytesPerSecond': '1024',
                     'router.newsRefreshFrequency': '0', 'router.updateDisabled': 'true'})
        write_props(os.path.join(cfg, 'router.config'), keys)
        clients = {'clientApp.0.main': 'net.i2p.i2ptunnel.TunnelControllerGroup', 'clientApp.0.name': 'tunnels',
                   'clientApp.0.args': 'i2ptunnel.config', 'clientApp.0.delay': '20', 'clientApp.0.startOnLoad': 'true'}
        write_props(os.path.join(cfg, 'clients.config'), clients if i == 1 else {})
        if i == 1:
            write_props(os.path.join(cfg, 'i2ptunnel.config'), {
                'tunnel.0.name': 'test site', 'tunnel.0.type': 'httpserver', 'tunnel.0.targetHost': '127.0.0.1',
                'tunnel.0.targetPort': str(site.server_address[1]), 'tunnel.0.privKeyFile': 'site.dat',
                'tunnel.0.spoofedHost': 'test.i2p', 'tunnel.0.startOnLoad': 'true',
                'tunnel.0.option.i2cp.destination.sigType': '7', 'tunnel.0.option.i2cp.leaseSetEncType': '6,4',
                'tunnel.0.option.inbound.length': '2', 'tunnel.0.option.outbound.length': '2'})

    routers = []

    def halt():
        for p in routers:
            p.terminate()
        for p in routers:
            try:
                p.wait(20)
            except subprocess.TimeoutExpired:
                p.kill()
        routers.clear()

    def stop(*_):
        halt()
        sys.exit(0)

    def start():
        for i, cfg in enumerate(dirs):
            log = open(os.path.join(work, f'r{i}', 'out.log'), 'w')
            routers.append(subprocess.Popen(
                [*args.run.format(i=i).split(), args.java, '-XX:+UseSerialGC', '-XX:TieredStopAtLevel=1', '-Xmx192m', '-Djava.awt.headless=true',
                 f'-Di2p.dir.base={base}', f'-Di2p.dir.config={cfg}', '-Djbigi.dontLog=true', '-cp', classpath,
                 'net.i2p.router.Router'], cwd=base, stdout=log, stderr=subprocess.STDOUT))

    def await_files(files, what):
        for _ in range(600):
            if all(os.path.exists(f) and os.path.getsize(f) > 400 for f in files):
                return
            time.sleep(1)
        print(f'{what} not written: see r*/config/logs', file=sys.stderr)
        stop()

    signal.signal(signal.SIGTERM, stop)
    signal.signal(signal.SIGINT, stop)

    # Started once so that each router has an identity, then again knowing the others: a router that starts
    # with an empty netDb waits long before it looks again.
    infos = [os.path.join(d, 'router.info') for d in dirs]
    key = os.path.join(dirs[1], 'site.dat')
    start()
    await_files(infos, 'a helper router.info')
    time.sleep(5)
    halt()
    silents = []
    if args.known > 0:
        silent = os.path.join(work, 'silent')
        shutil.rmtree(silent, ignore_errors=True)
        subprocess.run([args.java, '-cp', classpath, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'peers', 'Peers.java'),
                        silent, str(args.known)], check=True)
        silents = [os.path.join(silent, n) for n in sorted(os.listdir(silent))]
    for i, d in enumerate(dirs):
        # The floodfills hand the silent ones on. The first two routers and the rest know none, so that the network itself works.
        seed(os.path.join(d, 'netDb'), [f for f in infos if not f.startswith(d + os.sep)] + (silents if 2 <= i < args.floodfills else []))
    start()
    await_files([key], 'the test site key')

    if args.join:
        join = os.path.abspath(args.join)
        os.makedirs(join, exist_ok=True)
        # A config folder that holds a router.config is not filled from the base folder again: copy what would be.
        for name in ('clients.config', 'i2ptunnel.config', 'webapps.config', 'hosts.txt'):
            if os.path.exists(os.path.join(base, name)):
                shutil.copy(os.path.join(base, name), join)
        keys = read_props(os.path.join(base, 'router.config'))
        keys.update(net_keys('20090', False, args.join_address))
        write_props(os.path.join(join, 'router.config'), keys)
        seed(os.path.join(join, 'netDb'), infos + silents)

    dest = base64.b32encode(hashlib.sha256(identity(key)).digest()).decode().rstrip('=').lower()
    print(f'testnet up: {len(dirs)} routers, site http://{dest}.b32.i2p/', flush=True)
    while True:
        time.sleep(30)
        dead = [i for i, p in enumerate(routers) if p.poll() is not None]
        if dead:
            print(f'router(s) {dead} stopped', file=sys.stderr, flush=True)
            stop()


main()
