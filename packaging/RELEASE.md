# Making a release

A GitHub release publishes the npm package `orivon-jvm-wasm`. Set the version in `plugin/package.json`, pin the program in
`packaging/program.json`, merge that to `main`, and publish a GitHub release for the tag `v<version>` on it. `release.yml` checks
that the tag names the version and is on `main`, runs CI on it, and publishes the tarball CI made and tested, with provenance.
Started by hand on a tag it does all but publish.

GitHub does not build the program: a release publishes the one that was tested. `program.json` pins it, and `program.mjs` fetches
it, checks its hashes and lays it out in `dist/` for `make.mjs`.

**No npm token is stored.** npm takes a package because GitHub vouches for the workflow (npm's trusted publishing): the settings
of the package on npm name the repository `OrivonBrowser/orivon-jvm-wasm`, in that very case, and the file `release.yml`. npm has
no settings for a package it does not hold, so the first version is sent by hand, from the tarball of its trial run.

## Building and testing the program

From a fresh clone of the commit that holds the sources, with the compiler kit whose archive `deps.json` pins:

```bash
export JV_ROOT=<a folder with about 10 GB free> KIT_ARCHIVE=<orivon-wasix-0.1.1-linux-x64.tar.xz>
DIST_PIC=yes bash scripts/dist.sh dist
DESKTOP_JAVA=<a JDK 27> SHIM=<a checkout of orivon-shim> JAVA_WASM=$PWD/dist/java.wasm JAVA_HOME_IMAGE=$PWD/dist/jdk tests/run.sh all
node packaging/make.mjs
```

## Pinning it

```bash
tar -czf orivon-jvm-wasm-dist.tar.gz -C dist .
sha256sum dist/java.wasm
echo "sha512-$(openssl dgst -sha512 -binary orivon-jvm-wasm-dist.tar.gz | base64 -w0)"
git rev-parse HEAD
```

Attach the tarball, and the files `packaging/source-copies.sh <kit> <folder>` gathers, to a GitHub release of its own, tagged `program-<first 12 digits of java.wasm's sha256>` on that commit and
marked as a pre-release (a tag that starts so publishes nothing), and write the four values into `program.json`.

The pull request that pins it runs `program.yml`: the same answers on ARM, on Linux and on a Mac.

## Before a release

1. The tests above pass on the program that is packed.
2. Read what changed in `dist/THIRD-PARTY-NOTICES` since the last release.
3. The source of the release is public at the commit `dist/SOURCE.txt` names, the compiler kit's too.
