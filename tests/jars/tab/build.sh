#!/usr/bin/env bash
# build.sh <folder>: tab.jar in it, from Main.java, for Java 17, by the desktop javac (DESKTOP_JAVA, else the one on PATH).
set -euo pipefail
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS
H=$(cd "$(dirname "$0")" && pwd); O=${1:?usage: build.sh <folder>}; J=${DESKTOP_JAVA:+$DESKTOP_JAVA/bin/}
mkdir -p "$O/classes"
"${J}javac" --release 17 -d "$O/classes" "$H/Main.java"
# The certificate its server of TLS shows, signed by itself.
rm -f "$O/classes/server.p12"
"${J}keytool" -genkeypair -alias server -keyalg EC -groupname secp256r1 -validity 36500 -dname CN=localhost -ext SAN=dns:localhost,ip:127.0.0.1 -storetype PKCS12 -keystore "$O/classes/server.p12" -storepass changeit 2> /dev/null
"${J}jar" --create --file "$O/tab.jar" --main-class Main --date 2026-01-01T00:00:00Z -C "$O/classes" .
echo "$O/tab.jar"
