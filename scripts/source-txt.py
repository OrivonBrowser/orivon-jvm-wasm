#!/usr/bin/env python3
# source-txt.py <repository folder> <kit folder> <JV_ROOT> <javafx: yes|no>: SOURCE.txt of a release, on stdout: which
# licence the program is under and where the source it was built from is. A site that ships the program carries it.
# Every fact comes from deps.json, git and the kit's VERSION, so that it names what this build was made of.
import json, os, subprocess, sys

repo, kit, root, javafx = sys.argv[1:5]
with open(os.path.join(repo, 'deps.json')) as f:
    deps = json.load(f)
git = lambda *a: subprocess.run(['git', '-C', repo, *a], capture_output=True, text=True).stdout.strip()
commit = git('rev-parse', 'HEAD') or 'unknown (not a git checkout)'
if git('status', '--porcelain', '--', 'patches', 'port', 'scripts', 'deps.json'):
    commit += ', with changes that are not committed (not a release: commit them and build again)'
with open(os.path.join(kit, 'VERSION')) as f:
    version = dict(line.split(' ', 1) for line in f.read().splitlines() if ' ' in line)
pinned = deps['kit']
if version.get('orivon-wasix') != pinned['version']:
    sys.exit(f"source-txt.py: the kit is {version.get('orivon-wasix')} and deps.json names {pinned['version']}")
libc_ref, libc_commit = version['wasix-libc'].split()

def source(name, note=''):
    s = deps['sources'][name]
    return f"  {s['what']}{note}\n    {s['url']}\n    SHA-256 {s['sha256']}\n"

linked = source('jdksrc') + (source('jfxsrc') if javafx == 'yes' else '') + source('fonts', ', the fonts in jdk/lib/modules')
print(f"""Licences of this Java, and where its source is

java.wasm is under the GNU General Public License, version 2 only (GPL-2.0-only), as a whole: HotSpot, OpenJDK's virtual
machine, is GPL-2.0-only without the Classpath Exception, and it is linked into the one program. java-pic.wasm, where
there is one, is the same. jspawnhelper.wasm and the files in jdk/ come from OpenJDK's class library and tools, GPL-2.0
with the Classpath Exception, which lets a program's own jar run on them under its own licence. The libraries linked
into the program keep their own licences. All texts and notices are in THIRD-PARTY-NOTICES beside this file. The plugin
that put these files here is under the MIT licence (LICENSE.orivon-jvm-wasm.txt).

The source

1. What this project changes and adds, with the scripts that build everything (scripts/dist.sh):
   {deps['repository']}
   commit {commit}
   patches/ (changes to OpenJDK{' and OpenJFX' if javafx == 'yes' else ''}), port/ (what is added to them), scripts/, deps.json.
   The npm package orivon-jvm-wasm carries the same folders in source/, but for two scripts that no build runs.
   Copies of the archives of 2 and of the kit's own source (3) are attached to this project's releases:
   {deps['repository']}/releases

2. The sources those patches are applied to, as deps.json pins them:
{linked}
3. The compiler kit orivon-wasix {pinned['version']}, whose libraries are linked into the program:
   {pinned['url']}
   SHA-256 {pinned['sha256']}
   C library: wasix-libc {libc_ref}, commit {libc_commit}
     {pinned['wasix-libc']}
     with Orivon's changes to it (the SHA-256 of their files, listed: {version.get('changes', '').split()[-1]})
   libc++, libc++abi, libunwind, compiler-rt: LLVM {version['llvm']}
     {pinned['llvm']}
   libffi: the kit's own code with libffi's interface (MIT)
   Source of the kit and of Orivon's changes: {pinned['source']}, commit {version['source'].split()[-1]}

4. Only used to build, and no part of what is shipped:
{source('bootjdk')}{source('antlr4') if javafx == 'yes' else ''}""")
