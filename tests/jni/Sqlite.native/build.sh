#!/usr/bin/env bash
# build.sh <out.so>: sqlite-jdbc's native library (its NativeDB.c over SQLite, with the options of its Makefile) for this Java.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); . "$here/../fetch-source.sh"
out=$(realpath -m "$1")
get sqlite http://archive.ubuntu.com/ubuntu/pool/main/s/sqlite3/sqlite3_3.55.0.orig.tar.xz 6d39ea6d031ff37fbc48a1bd3e589f046b745700db0b806b4cf04f2231179f00
get sqlite-jdbc https://github.com/xerial/sqlite-jdbc/archive/refs/tags/3.55.0.0.tar.gz b606f2013524be500c53231648c14a9c155ad674a75964d59020e7500d2f76e3
J=$src/sqlite-jdbc
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT; cd "$work"
# The amalgamation: needs tclsh and a C compiler of this machine.
"$src/sqlite/configure" > configure.log 2>&1 && make sqlite3.c > amalgamation.log 2>&1 || { tail -20 amalgamation.log configure.log >&2; exit 1; }
"$DESKTOP_JAVA/bin/javac" -proc:none -nowarn -h . -d classes -cp "$here/../../jars/lib/slf4j-api-2.0.20.jar" -sourcepath "$J/src/main/java" "$J/src/main/java/org/sqlite/core/NativeDB.java"
mv org_sqlite_core_NativeDB.h NativeDB.h
# What sqlite-jdbc's Makefile does to the source, then its flags.
mkdir o; cp sqlite3.h o/
sed 's/sqlite3_api;/sqlite3_api = 0;/g' sqlite3ext.h > o/sqlite3ext.h
perl -p -e 's/^opendb_out:/  if(!db->mallocFailed && rc==SQLITE_OK){ rc = RegisterExtensionFunctions(db); }\nopendb_out:/;' sqlite3.c |
  perl -p -e 's/^(static const char \* const sqlite3azCompileOpt.+)$/$1\n\n  "JDBC_EXTENSIONS",/;' > o/sqlite3.c
cat "$J"/src/main/ext/*.c >> o/sqlite3.c
flags=$(sed -n '/CC) -o \$@ -c \$(CCFLAGS)/,/SQLITE_OUT)\/sqlite3.c$/p' "$J/Makefile" | grep -o -- '-D[A-Z_0-9]*=*[0-9]*' | tr '\n' ' ')
# shellcheck disable=SC2086
"$here/../../../scripts/jni-lib.sh" "$out" o/sqlite3.c "$J/src/main/java/org/sqlite/core/NativeDB.c" -Io -I. $flags -DSQLITE_ENABLE_UPDATE_DELETE_LIMIT -Wno-implicit-function-declaration -pthread -lm
