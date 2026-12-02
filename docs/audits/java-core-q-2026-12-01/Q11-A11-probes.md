# Q11 — own execution 04

Environment Debian OpenJDK/javac 21.0.12.1. Reconstructed executable package at /tmp/q11/examples/core/generics-erasure, three local git hash-object results exact frozen BASE:
- src/GenericsErasureDemo.java 46cf451910b0cdb62c1b551f403cef211a028882
- expected.stdout 5b3a78e4164a236c72dc0e7504a07b9b58e9724d
- verify.sh a1797bc408b07650a80031bd3e5bb47d8dbec8d2 (chmod +x)
README2a85d3badad5454e985cf17a965f918baa4be7d2 read remotely only.
```sh
cd /tmp/q11/examples/core/generics-erasure
sha256sum src/GenericsErasureDemo.java expected.stdout verify.sh > /tmp/q11/before.sha
bash -n verify.sh
LC_ALL=C bash verify.sh > /tmp/q11/run.stdout 2>/tmp/q11/run.stderr
cmp expected.stdout build/actual.stdout
javac --release 21 -Xlint:all -Werror -d /tmp/q11/current-direct src/GenericsErasureDemo.java
java -cp /tmp/q11/current-direct GenericsErasureDemo > /tmp/q11/current.direct.stdout
cmp expected.stdout /tmp/q11/current.direct.stdout
sha256sum -c /tmp/q11/before.sha
```
All exit0, runner stderr0 and 19LF/618 bytes SHA256 94468fe704799a74062474355cd729f035b2f57c573e642afd2fa0d355a44851. Fixture18LF/573 bytes SHA256 dacb3e4228e8212c29bbd14f539adb81747665d8812570c8c6b2411ffbe37e2a. Raw CI L681–699 after timestamp stripping same text/length. Exact 11 verify call sites (exclude method declaration). No local Gradle/JUnit.

## N21 four variants
Temporary copies preserve correct root depth /tmp/q11/{old,old-mutant,mutant}/examples/core/generics-erasure. Old pinned ref443713301242a12d6b2464c4884b537e87110abc source restored by replacing current separate destination declaration + call with copyFirst(destination,producerValues) (actual source uses a space after comma), deleting new verification line; local Git cb74baea1d4619ab098eb0b665d9431926a057cb equals remote old. Fixture/script at that exact old ref same blobs as BASE. In each mutant remove only line '        target.set(0, source.get(0));' with sed; no repo mutation.
| Variant | source Git | strict compile | direct JVM | runner | stdout |
|---|---|---:|---:|---:|---|
| old authentic | cb74baea1d4619ab098eb0b665d9431926a057cb | 0 | 0 | 0 | fixture/marker cmp0 |
| old no-op | 6d29faca2f5b490cf2077fc7728ac9193c95642c | 0 | 0 | 0 | fixture/marker cmp0 |
| current authentic | 46cf451910b0cdb62c1b551f403cef211a028882 | 0 | 0 | 0 | fixture/marker cmp0 |
| current no-op | ee367246013334d3e3f05a50bce3178f1e4be8a6 | 0 | 1 | 1 | both empty |
Separate javac --release21 -Xlint:all -Werror -d direct src/GenericsErasureDemo.java; java -cp direct GenericsErasureDemo; LC_ALL=C bash verify.sh in each tree. Old authentic/old mutant stderr files zero, success cmp as above; current mutant stderr:
```text
Exception in thread "main" java.lang.AssertionError: copyFirst must replace only the first element
    at GenericsErasureDemo.verify(GenericsErasureDemo.java:55)
    at GenericsErasureDemo.main(GenericsErasureDemo.java:113)
```
Current mutant exited before diff/cat, stdout zero. Source hash original rechecked. This verifies specific deletion sensitivity only.

## Exact isolated sources
[Positive](Q11-A11-positives.tsv), [negative](Q11-A11-negatives.tsv). Source locators refer to exact frozen BASE and source hash independently calculated on remote LF-terminated fence/table text; 78/78 matches actual local git hashes. Local /tmp/q11/probes/runneg.py SHA256 6ec6c997acbdb52fdad04fb75582e1d518de7d9b89aa652950a167142c85d5fc; runpos.py 3ae609c00abaa8b6f7ab01bebc4b302ef00b9b490cfb7f0cdb3d59eaf138a027; negative-results.json 9ad259e2253e0d8361514953aa9b1a2e8e8d83f180c0e5a065a40d14ae0aee54; positive-results.json 76edca5e85736be9050e0143f084976d4d73082c3d28624b7ce7bf0faa07096c. Actual diagnostic key/cause summaries in TSV, not every literal stderr line. Each file has distinct out dir; LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS for these probes.
- Current articles positives: javac --release 21 -encoding UTF-8 -XDrawDiagnostics -Xlint:all [-Werror except six warning files] -d out NAME.java, java -cp out NAME. 17/17 exact expected stdout/expected warning count; compile stdout/JVM stderr0; 11 strict no warnings; six warning files15 warnings (RawReads6, CastCases2, PollutedCheck2, VarargsWarnings2, VarargsUnsafe1, BridgeCase2).
- Current + historical negatives: javac --release 21 -encoding UTF-8 -XDrawDiagnostics -Xlint:all -Werror -d out NAME.java; 55 exit1/stdout empty, all55 predeclared substrings match. Article 33:38 errors/1 warning; G1 22:24 errors/1 warning. Combined 62 errors,2 missing.SVUID warnings. Repeated-bound/inherited-double and two class-literal/override files have multiple diagnostics; BadWildcardMethod three. No Werror-only rejection accepted.
- Historical six positives: javac --release21 -Xlint:unchecked -Xlint:varargs -XDrawDiagnostics -d out NAME.java, java -cp out NAME, cmp exact expected; six compile and JVM exit0, compile stdout/JVM stderr empty. GenericsProbes20 lines and2 warnings, P21 true/0 warning, W01–W04 five warnings 1/2/1/1; separate from current 17. Exact G1 P17=2,1,child observation not universal bridge count.
- Four javap commands (ErasedTypes/RawReads/CastCases -s -c -p; BridgeCase$Child -c -p -v) exit0. Fifth return bridge javap -p -s -c -v on current strict compiled GenericsErasureDemo$Child exit0. No exhaustive classfile analysis.
```text
ErasedTypes descriptors: [LErasedTypes$Outer$Inner;
([Ljava/util/List;)[Ljava/util/List;
(Ljava/lang/Object;)Ljava/lang/Object;
(Ljava/lang/Runnable;)Ljava/lang/Runnable;
RawReads get offsets24,32,41; pop46; get69 -> checkcast String74.
CastCases checkcast List7; complete unchecked assignment no List check; get59 -> checkcast String64.
BridgeCase$Child:
void put(java.lang.Object);
  descriptor: (Ljava/lang/Object;)V
  flags: (0x1040) ACC_BRIDGE, ACC_SYNTHETIC
  0: aload_0
  1: aload_1
  2: checkcast #29 // class java/lang/String
  5: invokevirtual #31 // Method put:(Ljava/lang/String;)V
  8: return
GenericsErasureDemo$Child:
java.lang.Object get();
  descriptor: ()Ljava/lang/Object;
  flags: (0x1040) ACC_BRIDGE, ACC_SYNTHETIC
  0: aload_0
  1: invokevirtual #9 // Method get:()Ljava/lang/String;
  4: areturn
```
Observation specific compiler; no assertion universal bridge count, signature layout or compatibility. Full local Gradle/JUnit/clean clone, all contextual snippets, other compiler/JDK, exhaustive classfile/metadata/inference, frameworks, concurrency, JIT/benchmark, GUI/HTTP not run.
