#!/usr/bin/env python3
"""resolve.py <group:artifact[:classifier]:version>...: prints the `"<sha256> <path>",` lines of apps.json for these and what they need
at run time, as Maven resolves it."""
import hashlib, os, pathlib, subprocess, sys, tempfile

MIRROR = 'https://maven-central.storage-download.googleapis.com/maven2'


def resolve(coords, repos=()):
    with tempfile.TemporaryDirectory() as d:
        deps = ''
        for c in coords:
            g, a, *rest = c.split(':')
            cl = f'<classifier>{rest[0]}</classifier>' if len(rest) == 2 else ''
            deps += f'<dependency><groupId>{g}</groupId><artifactId>{a}</artifactId><version>{rest[-1]}</version>{cl}</dependency>'
        extra = ''.join(f'<repository><id>r{i}</id><url>{u}</url></repository>' for i, u in enumerate(repos))
        pathlib.Path(d, 'pom.xml').write_text(
            f'<project><modelVersion>4.0.0</modelVersion><groupId>x</groupId><artifactId>x</artifactId><version>1</version>'
            f'<repositories>{extra}</repositories><dependencies>{deps}</dependencies></project>')
        pathlib.Path(d, 's.xml').write_text(
            f'<settings><mirrors><mirror><id>g</id><mirrorOf>central</mirrorOf><url>{MIRROR}</url></mirror></mirrors></settings>')
        repo = os.environ.get('M2', os.path.expanduser('~/.m2/repository'))
        r = subprocess.run(['mvn', '-B', '-q', '-s', f'{d}/s.xml', f'-Dmaven.repo.local={repo}', '-f', f'{d}/pom.xml',
                            'org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies', f'-DoutputDirectory={d}/o',
                            '-Dmdep.useRepositoryLayout=true', '-DincludeScope=runtime'], capture_output=True, text=True)
        if r.returncode:
            raise SystemExit('\n'.join(l for l in r.stdout.splitlines() if 'ERROR' in l)[:1500])
        base = pathlib.Path(d, 'o')
        return [f'{hashlib.sha256(f.read_bytes()).hexdigest()} {f.relative_to(base)}' for f in sorted(base.rglob('*.jar'))]


if __name__ == '__main__':
    print('\n'.join(resolve(sys.argv[1:])))
