# Licences: what is shipped, whose it is, what goes with it

Facts read from the files named, for this build. This is no legal opinion.

**`java.wasm` is GPL-2.0-only as a whole** (HotSpot has no Classpath Exception and is linked into it), and so is
`java-pic.wasm`. `jdk/` and `jspawnhelper.wasm` are GPL-2.0 with the Classpath Exception. The plugin is MIT.

## What a site ships

| Shipped | Made from | Licence, and the file that says so | Notice that goes along | In `THIRD-PARTY-NOTICES` |
|---|---|---|---|---|
| `java.wasm`: HotSpot | jdk27u `src/hotspot`, `patches/openjdk`, `port/jit` | GPL-2.0-only (the head of each HotSpot file; 3,795 of 3,806 name no Classpath Exception). `port/jit/*` designate the exception for themselves | GPL-2.0 text, Oracle and Azul copyright lines in the sources | GPL text: yes |
| `java.wasm`, `modules`: class library and its native code | jdk27u `src/java.*`, `src/jdk.*` | GPL-2.0 with the Classpath Exception (file heads; `LICENSE`, `ASSEMBLY_EXCEPTION`, `ADDITIONAL_LICENSE_INFO`) | those three files | yes |
| Third-party code inside OpenJDK (ICU, zlib, CLDR, Unicode data, Xerces, Xalan, jline and others) | `src/*/{share,unix,linux}/legal/*.md` | each file states its own | each file | yes, every such file (some are for code this build leaves out) |
| `java.wasm`: C library | wasix-libc with musl, cloudlibc, dlmalloc (compiler kit) | wasix-libc: Apache-2.0 WITH LLVM-exception, Apache-2.0 or MIT; musl MIT; dlmalloc CC0 (`licenses/README` of the kit) | the kit's `licenses/` | yes |
| `java.wasm`: libc++, libc++abi, libunwind, compiler-rt | LLVM (compiler kit) | Apache-2.0 WITH LLVM-exception (`licenses/*-LICENSE.TXT`) | the same | yes |
| `java.wasm`: libffi | the kit's own code with libffi's interface, not the libffi project's | MIT (`licenses/orivon-MIT.txt`) | the same | yes |
| `jspawnhelper.wasm` | jdk27u `src/java.base/unix/native/jspawnhelper`, the same libraries | GPL-2.0 with the Classpath Exception, and the libraries above | the same | yes |
| `jdk/lib/security/public_suffix_list.dat` | Mozilla Public Suffix List | MPL-2.0 (`java.base/share/legal/public_suffix.md`) | that file, which gives the address of the source form | yes |
| `jdk/lib/security/cacerts`, `blocked.certs` | `java.base/share/data/cacerts` | no licence file of their own in the source tree | none stated | no entry |
| `jdk/lib/tzdb.dat` | `java.base/share/data/tzdata` (IANA) | no licence file of their own in the source tree | none stated | no entry |
| `jdk/lib/{modules,ct.sym,jexec,jvm.cfg,jfr}`, `jdk/conf`, `jdk/release` | the OpenJDK build | as OpenJDK | as OpenJDK | yes |
| DejaVu fonts 2.37, once `java.desktop` is built (`port/awt/install.py`) | `dejavu-fonts-ttf` (deps.json) | Bitstream Vera and Arev terms, DejaVu changes public domain (`fonts/LICENSE`); a changed font may not be called "Bitstream" or "Vera" | the licence text with the copyright and trademark notices | yes, through `jdk.javadoc/share/legal/dejavufonts.md`, the same text |
| OpenJFX 27, in the program | jfxsrc, `patches/openjfx`, `port/javafx` | GPL-2.0 with the Classpath Exception (`jfxsrc/LICENSE`, `ADDITIONAL_LICENSE_INFO`), linked into a GPL-2.0-only program | `LICENSE`, `ADDITIONAL_LICENSE_INFO`, `ASSEMBLY_EXCEPTION`, `modules/*/src/main/legal/*.md` | yes, where JavaFX is in (some are for modules that are left out) |
| The plugin and its page part (`plugin/`), bundled into the site | this repository | MIT (`LICENSE`, "Copyright (c) 2026 Davide Martinico") | the MIT text | beside the notices, as `LICENSE.orivon-jvm-wasm.txt` |

The tests' jars (`tests/jars/jars.sha256`) are fetched when the tests run and are never shipped or committed: Bouncy
Castle (MIT), Jackson, Lucene, Netty, Tomcat, Groovy, google-java-format (Apache-2.0), H2 (MPL-2.0 or EPL-1.0), Jetty
(EPL-2.0 or Apache-2.0), ECJ (EPL-2.0), PlantUML MIT edition (MIT), Rhino (MPL-2.0), SLF4J (MIT). Licences as each
jar's manifest, licence file or Maven POM states them.


## What goes into every site

The plugin's `build` puts these beside the program, in `orivon-plugins/orivon-jvm-wasm/`, and `check` and `build` fail
when the folder of Java or the package lacks one.

| File | What it holds | Written by |
|---|---|---|
| `THIRD-PARTY-NOTICES` | Licence texts and notices: OpenJDK (GPL-2.0, the Classpath Exception, its third-party files), OpenJFX, the DejaVu fonts, the compiler kit's libraries | `scripts/dist.sh` |
| `SOURCE.txt` | Which part is under which licence; the repository and commit; the pinned upstream sources by address and SHA-256; the compiler kit with its wasix-libc commit, LLVM release and libffi | `scripts/source-txt.py`, from `deps.json`, git and the kit's `VERSION` |
| `LICENSE.orivon-jvm-wasm.txt` | The MIT text of the plugin and the page part | the plugin's `LICENSE` |

A site's own libraries (`nativeLibraries`) are the site's: their licences are its own to carry. Fetching the site's files
gives out the program; `SOURCE.txt` names the source and does not serve it.

## Source (GPL-2.0, section 3)

The npm package holds `source/` (`patches/`, `port/`, `scripts/`, `deps.json`, `INTERFACES.md`) and `SOURCE.txt`.
OpenJDK, OpenJFX, the fonts and the compiler kit are not in it: `SOURCE.txt` names them by address.

Before anything is distributed:

| What | Why |
|---|---|
| `https://github.com/OrivonBrowser/orivon-jvm-wasm` holds the commit `SOURCE.txt` names | The commit is that of the checkout the program was built in |
| The compiler kit's source is at the address `deps.json` names, at a commit whose `libc/patches` and `libc/orivon` give the SHA-256 in the kit's `VERSION` | Kit 0.3.0's `VERSION` names commit 9889a9a56029, which is there and gives that SHA-256 once `libc/orivon/portable/fetch.sh` has laid the pinned vector headers (as the kit's build does first) |

## Files without a notice

| Files | State |
|---|---|
| `plugin/`, `packaging/`, `tests/*.java` of ours, `scripts/` | no per-file notice; `LICENSE` at the root (MIT) is all |
| `port/build.sh`, `image.sh`, `pack_jdk.py`, `awt/install.py`, `awt/fonts/fontconfig.properties`, `module-info.java.extra`, `javafx/build.sh`, `include/orivon_code.h` | no notice, though the README puts `port/` under GPL-2.0 with the Classpath Exception. `orivon_code.h` is an interface a program includes: decide whether it is meant to be GPL |
| `port/awt/**`, `port/javafx/**` from browser-jvm | say "browser-jvm: ... Licensed like OpenJDK", with no copyright line and no year. They are so upstream (commit in `deps.json`); nothing was removed |
| `port/jit/wasmJit.{cpp,hpp}` from browser-jvm, `wasmJitHost.{cpp,hpp}` of ours | licence paragraph, no copyright line |
| `port/build.sh`, `gen_dlfcn.py`, `pack_jdk.py`, `patches/openjdk/0001-0006`, `patches/openjfx` | from browser-jvm; upstream has no notice in them either. Its `LICENSE` is OpenJDK's licence file |
| Files that patches add to OpenJDK | all carry a licence paragraph, none a copyright line |
| `tests/bench`, `tests/fuzz` | WjASM, MIT, "Copyright (c) 2026 Scorbutics": each folder holds the `LICENSE`, the files have no head |
| `tests/jit/JitCheck.java` | browser-jvm; `tests/jit/LICENSE` is GPL-2.0 |

No file from browser-jvm or WjASM lost a notice it had upstream
(compared file by file with the pinned commits).

## Names and pictures

No picture of Duke, no Oracle or Java logo is in the repository or the package (searched). Words in use: the
repository `orivon-jvm-wasm`, the npm package `orivon-jvm-wasm`, the manifest key `"orivon-jvm"`, the command `java`,
the page title "Java", texts that say "Run a Java program". `README.md` and `SOURCE.txt` say "OpenJDK is a trademark
of Oracle. This project is not connected with Oracle." `java -version` prints "OpenJDK", `jdk/release` has
`IMPLEMENTOR="N/A"`. The build has not been run against Java SE compatibility tests (the TCK), and nothing should call
it "Java compatible" or "a Java SE implementation".
