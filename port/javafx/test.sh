#!/usr/bin/env bash
# test.sh <module> [<package or class>...]: runs OpenJFX's own unit tests of javafx.base or
# javafx.graphics on desktop Java against the classes build.sh made. javafx.graphics is tested with
# its stub toolkit, so no window is opened and no native code is loaded.
#
#   JFXSRC  patched OpenJFX source tree
#   BOOTJDK the desktop Java
#   OUT     the output directory build.sh filled
#
# JUnit comes from Maven Central, each jar held to the hash OpenJFX's own
# gradle/verification-metadata.xml names for it.
set -euo pipefail
: "${JFXSRC:?}" "${BOOTJDK:?}" "${OUT:?}"
module=${1:?usage: test.sh <module> [<package or class>...]}; shift
T="$OUT/test"; LIB="$OUT/testlib"
mkdir -p "$LIB"
rm -rf "$T/$module"; mkdir -p "$T/$module"/{modules,classes}

python3 -I - "$JFXSRC/gradle/verification-metadata.xml" "$LIB" <<'PY'
import hashlib, os, re, sys, time, urllib.error, urllib.request
text = open(sys.argv[1]).read()
wanted = "junit-jupiter-api junit-jupiter-engine junit-jupiter-params junit-platform-commons " \
    "junit-platform-engine junit-platform-launcher opentest4j apiguardian-api".split()
for m in re.finditer(r'<component group="([^"]+)" name="([^"]+)" version="([^"]+)">(.*?)</component>', text, re.S):
    group, name, version, body = m.groups()
    a = re.search(r'<artifact name="(%s-%s\.jar)">\s*<sha256 value="([0-9a-f]+)"' % (name, version), body)
    if name not in wanted or not a:
        continue
    target = os.path.join(sys.argv[2], a.group(1))
    if not os.path.exists(target):
        url = "https://repo1.maven.org/maven2/%s/%s/%s/%s" % (group.replace(".", "/"), name, version, a.group(1))
        for attempt in range(8):
            try:
                data = urllib.request.urlopen(url, timeout=120).read()
                break
            except urllib.error.HTTPError as e:
                if e.code != 429 or attempt == 7:
                    raise
                time.sleep(20 * (attempt + 1))
        if hashlib.sha256(data).hexdigest() != a.group(2):
            sys.exit("test.sh: %s is not the file OpenJFX names" % url)
        open(target, "wb").write(data)
    wanted.remove(name)
if wanted:
    sys.exit("test.sh: OpenJFX names no hash for %s" % wanted)
PY
JARS=$(printf '%s:' "$LIB"/*.jar)

# compile <list of files> <javac options>...: a file that names what build.sh leaves out (the other
# systems' windows, fonts and graphics) is left out too, and written down with what it named. A file
# that fails to compile for any other reason stops the run.
compile() {
  local list=$1; shift
  : > "$T/$module/errors.txt"
  until "$BOOTJDK/bin/javac" -nowarn -Xlint:none -encoding UTF-8 -Xmaxerrs 100000 "$@" "@$list" > "$T/$module/javac.log" 2>&1; do
    python3 -I - "$list" "$T/$module/javac.log" "$T/$module/excluded.txt" "$JFXSRC" "$OUT/work" <<'PY' || { cat "$T/$module/javac.log" >&2; exit 1; }
import os, re, sys
listed, log, out, jfx, work = sys.argv[1:]
text = open(log).read()
# What build.sh removed: packages of other systems.
gone = r"(glass[./]ui[./](android|gtk|headless|ios|mac|monocle|win)|javafx[./]font[./](coretext|directwrite)|prism[./](d3d|es2|mtl)|effect[./]impl[./]es2|javafx[./]iio[./]ios|LinuxInput|LinuxSystem|MouseInput|MouseState|ScreenFactory|X11|Monocle|HBGlyphLayout|PangoGlyphLayout|OSPango|FramebufferY8|EPDFrameBuffer|EPD|Udev|C\b)"
bad = {}
for block in re.split(r"(?m)^(?=/.*\.java:\d+: error: )", text):
    m = re.match(r"(/.*\.java):\d+: error: (.*)", block)
    if m:
        bad.setdefault(m.group(1), block)
files = open(listed).read().split()
drop = [f for f in bad if f in files]
if not drop:
    sys.exit(1)
with open(out, "a") as o:
    for f in drop:
        o.write("%s: %s\n" % (os.path.relpath(f, jfx), " / ".join(l.strip() for l in bad[f].splitlines()[:4])))
open(listed, "w").write("".join(f + "\n" for f in files if f not in bad))
PY
  done
}

# The tests look into the modules through classes ("shims") that are part of them.
modules=(javafx.base); [[ $module == javafx.base ]] || modules+=("$module")
for m in "${modules[@]}"; do
  cp -r "$OUT/work/classes/$m" "$T/$module/modules/$m"
  if [[ -d "$JFXSRC/modules/$m/src/shims/java" ]]; then
    find "$JFXSRC/modules/$m/src/shims/java" -name '*.java' > "$T/$module/shims-$m.txt"
    compile "$T/$module/shims-$m.txt" --module-path "$T/$module/modules" \
      --patch-module "$m=$JFXSRC/modules/$m/src/shims/java" -d "$T/$module/modules/$m"
  fi
done

# What the tests of this module and of those below it are allowed to see.
options=(--module-path "$T/$module/modules" --add-modules "$(IFS=,; echo "${modules[*]}")")
for m in "${modules[@]}"; do
  if [[ -f "$JFXSRC/modules/$m/src/test/addExports" ]]; then
    while read -r line; do
      line=${line%$'\r'}; [[ -n $line && $line != \#* ]] || continue
      read -r -a words <<< "$line"; options+=("${words[@]}")
    done < "$JFXSRC/modules/$m/src/test/addExports"
  fi
  options+=(--add-reads "$m=ALL-UNNAMED")
done

src="$JFXSRC/modules/$module/src/test"
# javafx.graphics is tested with OpenJFX's toolkit that draws nothing.
# CssMetaDataTest walks a folder of the module's classes, which are not on the class path here.
stub=; [[ $module != javafx.graphics ]] || stub="-Djavafx.toolkit=test.com.sun.javafx.pgstub.StubToolkit -DCSS_META_DATA_TEST_DIR=$T/$module/modules/$module/javafx"
find "$src/java" -name '*.java' > "$T/$module/tests.txt"
# A module's tests use the helpers of javafx.base's.
[[ $module == javafx.base ]] || find "$JFXSRC/modules/javafx.base/src/test/java/test" -name '*.java' ! -name '*Test.java' >> "$T/$module/tests.txt"
cat > "$T/$module/RunTests.java" <<'JAVA'
import static org.junit.platform.engine.discovery.DiscoverySelectors.*;

import java.nio.file.Path;
import java.util.*;
import org.junit.platform.engine.*;
import org.junit.platform.engine.discovery.ClassNameFilter;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.launcher.*;
import org.junit.platform.launcher.core.*;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

/**
 * "list <classes folder> [package or class]..." prints the classes that have tests;
 * "run <class>" runs one of them and prints its failures and a line of counts.
 */
public class RunTests {
    static LauncherDiscoveryRequest request(List<DiscoverySelector> selectors) {
        return LauncherDiscoveryRequestBuilder.request()
            .configurationParameter("junit.jupiter.execution.timeout.test.method.default", "60 s")
            .filters(ClassNameFilter.includeClassNamePatterns("^(?!.*\\$).*"))
            .selectors(selectors).build();
    }

    public static void main(String[] args) {
        var launcher = LauncherFactory.create();
        if (args[0].equals("list")) {
            var selectors = new ArrayList<DiscoverySelector>();
            for (String a : Arrays.copyOfRange(args, 2, args.length)) {
                selectors.add(Character.isUpperCase(a.charAt(a.lastIndexOf('.') + 1)) ? selectClass(a) : selectPackage(a));
            }
            if (selectors.isEmpty()) selectors.addAll(selectClasspathRoots(Set.of(Path.of(args[1]))));
            var plan = launcher.discover(request(selectors));
            for (var engine : plan.getRoots()) for (var type : plan.getChildren(engine)) {
                if (type.getSource().orElse(null) instanceof ClassSource c) System.out.println(c.getClassName());
            }
            System.exit(0);
        }
        var summary = new SummaryGeneratingListener();
        var failures = new TestExecutionListener() {
            @Override public void executionFinished(TestIdentifier id, TestExecutionResult r) {
                if (r.getStatus() == TestExecutionResult.Status.FAILED) {
                    System.out.println("FAILED " + id.getUniqueId() + ": " + r.getThrowable().map(Object::toString).orElse(""));
                }
            }
        };
        launcher.execute(request(List.of(selectClass(args[1]))), summary, failures);
        var s = summary.getSummary();
        System.out.println("TOTALS " + s.getTestsFoundCount() + " " + s.getTestsSucceededCount() + " " + s.getTestsFailedCount()
            + " " + s.getTestsSkippedCount() + " " + s.getTestsAbortedCount() + " " + s.getContainersFailedCount());
        System.exit(0);
    }
}
JAVA
echo "$T/$module/RunTests.java" >> "$T/$module/tests.txt"
compile "$T/$module/tests.txt" "${options[@]}" -cp "$JARS" -d "$T/$module/classes"
[[ ! -f "$T/$module/excluded.txt" ]] || echo "left out, naming what build.sh removes: $(wc -l < "$T/$module/excluded.txt") files ($T/$module/excluded.txt)"
[[ ! -d "$src/resources" ]] || cp -r "$src/resources/." "$T/$module/classes/"
# OpenJFX's build runs the tests in the module's folder, beside what it made there.
mkdir -p "$T/$module/cwd/build/module-lib"
cp "$OUT/javafx.properties" "$T/$module/cwd/build/module-lib/"
cd "$T/$module/cwd"
export run="$T/$module" cp="$T/$module/classes:$JARS"
printf '%s\n' "$BOOTJDK/bin/java" -ea -Djava.awt.headless=true -Djavafx.enablePreview=true -Djavafx.suppressPreviewWarning=true \
  $stub "${options[@]}" -cp "$cp" RunTests > "$run/java.args"
mapfile -t java < "$run/java.args"
"${java[@]}" list "$run/classes" "$@" > "$run/classes.txt"
# One JVM per class, as OpenJFX's build runs them: tests change what a JVM keeps (loggers, the toolkit).
rm -rf "$run/out"; mkdir "$run/out"
xargs -a "$run/classes.txt" -P "${JOBS:-3}" -I{} bash -c 'mapfile -t java < "$run/java.args"; timeout 900 "${java[@]}" run {} > "$run/out/{}.log" 2>&1 || true'
grep -h '^FAILED' "$run"/out/*.log || true
silent=0
for c in $(cat "$run/classes.txt"); do grep -q '^TOTALS' "$run/out/$c.log" || { echo "NO RESULT $c"; silent=$((silent+1)); }; done
grep -h '^TOTALS' "$run"/out/*.log | awk -v silent=$silent '{f+=$2; p+=$3; x+=$4; s+=$5; a+=$6; c+=$7} END{printf "classes %d tests %d passed %d failed %d skipped %d aborted %d containersFailed %d noResult %d\n", NR, f, p, x, s, a, c, silent; exit (x+c+silent) ? 1 : 0}'
