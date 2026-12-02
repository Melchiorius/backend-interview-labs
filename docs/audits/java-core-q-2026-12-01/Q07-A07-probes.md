# Q07 — собственное исполнение 04

Debian OpenJDK/javac21.0.12.1, LC_ALL=C, JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS unset. 
## Точный runner
Реконструкция четырёх input files из GitHub в /tmp/q07; git hash-object each matched frozen SHA:
- src/InitializationDemo.java 89777df4cf02018c0cf2381bbf0ca01f54efeb49
- src/ImplicitSuperDemo.java fc504e5d0037b854feae11c3185d2309c6bf8a87
- expected.stdout 53a990195e07dde9eca9a250bef2e1017f71c8da
- verify.sh 07b4af40fbfda1724bb1fe623981281071316d20
README a58318390afe35a984723576a79115136c3cda64 read remote; mode100644 remote. 
```sh
cd /tmp/q07/examples/core/initialization
sha256sum src/*.java expected.stdout verify.sh > /tmp/q07/before.sha
bash -n verify.sh
cd /tmp/q07
env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS LC_ALL=C bash examples/core/initialization/verify.sh > runner.stdout 2>runner.stderr
cd examples/core/initialization
sha256sum -c /tmp/q07/before.sha
cmp expected.stdout build/actual.stdout
cmp build/implicit-super.expected.stdout build/implicit-super.actual.stdout
```
Exit0, stdout32LF/815B SHA256 ecae04fe4e741ee2e132f891b006896e57c315cde60a810865dd249a2e4cb0ae; stderr0; all four before/after hashes match; both cmp exit0. 29 fixture lines + two zeros + CHECK PASSED: stdout matches expected.stdout. Exact current input CI raw L537–568 after timestamp stripping equals remote fixture+two zeros+marker (815B). No JUnit.

## Additional isolated adapted probes
[Source/result TSV](Q07-A07-probes.tsv): each single-line source plus LF; hashes from actual local sources. Source text transferred manually into audit record; no independent cryptographic comparison of record text against local bytes after transfer claimed. Every probe in own /tmp/q07/probes/NAME, source NAME.java, output out. Command javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d out NAME.java, then for positive only java -cp out NAME. 13 positive javac+JVM exit0, exact expected stdout (backslash-n in TSV denotes LF), compiler stdout/stderr and JVM stderr empty. 17 negative exit1, stdout empty, one error each. Predeclared diagnostic substring 16/17, NOT 17/17; actual BadCheckedInstance.java:1:32 compiler.err.unreported.exception.need.to.catch.or.throw: java.io.IOException, not predeclared unreported.exception.default.constructor. Both represent checked exception boundary here; article L1010 gives general cause, not wrong key. No rerun or overwrite of expectation. All seventeen rejection causes inspected. 
Actual negative details: NoSuper (arg.length.mismatch), AmbiguousSuper (Parent(String...), Parent(Integer...)), PrivateSuper (Parent(), private), CheckedExplicit/CheckedDefault IOException, FirstStatement super, CyclicThis recursive.ctor.invocation, BadStaticForward/BadInstanceForward illegal.forward.ref, BadBlankFinal/BadLocal n, EarlyThis this, BadCheckedStatic IOException, BadCheckedInstance IOException, BadCompletion normal completion, BadCircular A, BadOneCtor IOException. Exact-class failure oracle in adapted FailurePropagation verifies thrown class outside catch (no-op would yield null and fail; no separate no-op run). Does not verify original cause type or identity. 
No lint/Werror, no all-inline, no local Gradle/JUnit; not combining historic author/CI counts.

## Separate two-version constant probe
```sh
cd /tmp/q07
mkdir -p binary/{old,new,client}
printf '%s\n' 'public class Lib {public static final int K=67; public static final Integer BOX=67;}' > binary/old/Lib.java
printf '%s\n' 'public class Lib {public static final int K=68; public static final Integer BOX=68;}' > binary/new/Lib.java
printf '%s\n' 'public class Client { public static void main(String[] args){System.out.println(Lib.K+":"+Lib.BOX);} }' > binary/client/Client.java
javac --release 21 -d binary/old binary/old/Lib.java
javac --release 21 -cp binary/old -d binary/client binary/client/Client.java
java -cp binary/client:binary/old Client
sha256sum binary/client/Client.class
javac --release 21 -d binary/new binary/new/Lib.java
java -cp binary/client:binary/new Client
sha256sum binary/client/Client.class
mkdir -p binary/recompiled
javac --release 21 -cp binary/new -d binary/recompiled binary/client/Client.java
java -cp binary/recompiled:binary/new Client
```
Actual 67:67, 67:68, 68:68; unchanged old Client.class SHA256 df6340d5b3e637e9736afd97dddaf724356a177c83cf48ba6a83b5ad7ff378e6 twice. Shell set -eu; all four javac and three JVM success. Not an exhaustive binary evolution or bytecode experiment. Historical article author's NOT RUN remains historically correct. 
