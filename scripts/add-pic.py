#!/usr/bin/env python3
# add-pic.py <release> <pic release>: puts the program of an ORIVON_BUILD=pic release into an eh one as java-pic.wasm and
# lists it as "pic" in jdk.json. A site with libraries of its own starts it over the eh release's files of Java: the two
# must be of the same Java (the classes of their lib/modules are the same; their bytes are not, for the build's own notes
# and the order of its style sheets).
import hashlib, json, os, shutil, sys

out, pic = sys.argv[1:3]
load = lambda folder: json.load(open(os.path.join(folder, 'jdk.json')))
listed, other = load(out), load(pic)
release = lambda folder: open(os.path.join(folder, 'jdk/release'), 'rb').read()
if listed['version'] != other['version'] or release(out) != release(pic):
    sys.exit('add-pic.py: the two releases are of different Java: build both from the same sources')
shutil.copyfile(os.path.join(pic, 'java.wasm'), os.path.join(out, 'java-pic.wasm'))
with open(os.path.join(out, 'java-pic.wasm'), 'rb') as f:
    listed['pic'] = {'url': 'java-pic.wasm', 'sha256': hashlib.file_digest(f, 'sha256').hexdigest()}
with open(os.path.join(out, 'jdk.json'), 'w') as f:
    json.dump(listed, f, indent=2)
    f.write('\n')
print(f"add-pic.py: java-pic.wasm, {os.path.getsize(os.path.join(out, 'java-pic.wasm'))} bytes")
