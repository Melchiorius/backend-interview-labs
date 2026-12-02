# Q09 — own executions 04

Environment Debian OpenJDK/javac 21.0.12.1. Exact tracked inputs reconstructed from frozen BASE and checked against remote SHA:
```text
dbb2f853031499001cf041f13674add87830547d negative/BadExternalPrivateAccess.java
7996c89ed2828b68c44ecfc01980b3d6be50453e negative/BadTypeQualifiedInstance.java
b1c96d1284b5d494d287a12b87f4e2e878070330 src/api/LeftOrigin.java
1f3aa7da8503b98ae0c32a7da1806764fdee501f src/api/Policy.java
0edd99cfe5bdbfea421f7854199168ffa2b089d8 src/api/RightOrigin.java
76a3748ccd12fdcd9b833f4a797db604ffe88a6b src/client/InterfaceCompositionDemo.java
79367227309e1114923ddcff1f92e524bc3fea62 src/client/InterfacePrivateAccessDemo.java
a3e0cb0cd6d07369d29f26e6d94fe4acd81870b8 src/client/Service.java
f57c1de624314608ac431f7fc336c87535b1d5f7 src/impl/AddTenPolicy.java
66e0c8f1132f796f458d35f5b5356209b55a885c src/impl/DoublePolicy.java
ace3e31706f134a05ea8871bbcd0a701cd5edbf9 src/impl/IncrementingDecorator.java
858007e8f1d57292c156d60a0190b23b3829065a expected.stdout
74215b0d5fb01bd4ed09a590eda2edb29931de62 verify.sh
```
README 11626bb2138d8e9e0da639c4a98771b869147a4c read remotely, verify.sh locally chmod +x (runner invoked with bash).
```sh
cd /tmp/q09/examples/core/interfaces-composition
find src negative -type f | sort | xargs sha256sum > /tmp/q09/before.sha
sha256sum expected.stdout verify.sh >> /tmp/q09/before.sha
bash -n verify.sh
export LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS
bash verify.sh > /tmp/q09/runner.stdout 2>/tmp/q09/runner.stderr
sha256sum -c /tmp/q09/before.sha
cmp expected.stdout build/actual.stdout
cmp build/private.expected.stdout build/private.actual.stdout
mkdir -p /tmp/q09/strict
javac --release 21 -Xlint:all -Werror -d /tmp/q09/strict $(find src -name '*.java'|sort)
java -cp /tmp/q09/strict client.InterfaceCompositionDemo > /tmp/q09/strict.stdout
cmp expected.stdout /tmp/q09/strict.stdout
java -cp /tmp/q09/strict client.InterfacePrivateAccessDemo
```
All successful; two expected javac rejections handled by runner. 13 before/after sha256 matches, runner stdout18LF/664B SHA256 8a08d0710c4d9746b114a00a87300cc6998861442bb3fb0749d7c14c9b2ccae7, stderr0; primary fixture SHA256 c9b80ff1eb7798cdb8c405da4672f9370ac97b2a74525a571685f4367460cf15. CI raw L615–632, stripped timestamps only, same text and length. Exact stdout:
```text
== Service with interchangeable policies ==
add ten: 77
double: 134
decorated double: 135
default describe: input=67 -> output=77
null dependency rejected: true
== Interface default resolution ==
two defaults: left|right
class wins: class
CHECK PASSED
nestPrivate=policy
EXPECTED REJECTION: BadExternalPrivateAccess (exit=1)
BadExternalPrivateAccess.java:8:22: compiler.err.report.access: helper(), private, client.InterfacePrivateAccessDemo.Policy
1 error
EXPECTED REJECTION: BadTypeQualifiedInstance (exit=1)
BadTypeQualifiedInstance.java:12:22: compiler.err.non-static.cant.be.ref: kindname.method, helper()
1 error
CHECK PASSED: stdout matches expected.stdout
```
Own negative control, separate tree with same exact runner and fixture, only added extra apply(input) before int result = apply(input) in Policy.describe (diff one insertion); changed SHA256 8ccb76871c70ccf6929cb6a0212a31d432639862ea7a99ba1cf9d2f2c1a039c3. bash verify.sh exit1 stdout0; stderr:
```text
Exception in thread "main" java.lang.AssertionError: Policy.describe must call apply exactly once
    at client.InterfaceCompositionDemo.check(InterfaceCompositionDemo.java:37)
    at client.InterfaceCompositionDemo.verifyRecording(InterfaceCompositionDemo.java:103)
    at client.InterfaceCompositionDemo.main(InterfaceCompositionDemo.java:201)
```
No standalone strict mutant compile/direct invocation claimed; runner reached JVM. Original 13 file hashes checked again intact.

## Exact extracted and isolated probes
[Probe source/result map](Q09-A09-probes.tsv) contains 56 group/compilation entries, not 56 unit tests. Exact I central source Git c03b80c875c0e183e8261857c3d53ad4d101c3d6 and C central 37c24d58e635cf5e00fb5298ebf7ff414d50348e verified by independently hashing extracted remote fence text with trailing LF and local git hash-object; same for G1 program 8822af2c97e11205671f060e579fbde12887f76e, G1 19 negatives and nine small-fence sources (seven positive + two StaticScope files). Remote SHA1 computed on UTF8 bytes with Git blob header, local git hash-object. Each exact central strict javac --release21 -Xlint:all -Werror / java -cp out / cmp expected; G1 strict with UTF8 encoding; I stdout9 SHA256 03472fa6967499aa8837e7c264334f8b8fcccd70e8ff9f6c7ebade23d6a7251d; C stdout8 SHA256 d8d001c2b2fe649e33d19bd6d6fd02a088de87bf0bfd32ecd4a485a39afe2ae2; G1 P01–P16 stdout16 SHA256 5ed60791984dc53c2eb6389a1c8e1de1595f8c882cafccabeb80ff5b53570f96. StaticScope pair strict compile with -d out and java -cp out demo.StaticScope; MarkerExtends strict compile and exact stdout67/0. 
Other 51 entries executed with /tmp/q09/probes/run.py (local script SHA256 e7c106c1d7868a25dc295228db671f2afccfb54cd90d871523a57408dc2cdd8e), each isolated NAME/NAME.java and out, command javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d out NAME.java, positive/explore java -cp out NAME. Local results.json SHA256 96c6df5a326343df3c2ae1fb4206502ac1e1457ef5a1268c95468a3b6933821d, original predeclared conditions preserved. Adapted source strings in TSV manually transferred from local execution script; LF escape denotes actual newline, append one terminal LF when rebuilding. Source hashes are those observed locally; no post-transfer byte hash of adapted TSV source asserted. For exact source use pinned article/plan locator, not handwritten reconstruction. All 15 positives in this series compile/run exit0, compiler stdout/stderr and JVM stderr empty; exact expected output. Additional strict positive groups above bring 20 successes. All34 negative javac exit1 stdout empty; expected key matched33/34 and one-error criterion33/34, combined32/34. N15 actual diagnostic cant.assign.val.to.var: static final,N vs predicted cant.assign.val.to.final.var. BadWiderReturn emitted 2 errors (does.not.override.abstract and override.incompatible.ret), intended key present but count mismatch. Semantic causes all34 verified; no rewriting expectation or treating all34 as strict matches. No lint claim for isolated series.
 
Explorations not counted as positive/negative PASS: CloneDefault compile0 no diagnostics, JVM NOT RUN, literal JLS9.4.1.2 nonprivate Object prohibition remains. PrivateBase typed output67; PrivateBaseDirect compile0, JVM1 stdout empty, exact error IllegalAccessError: class PrivateBaseDirect tried to access private method 'int Base.f()'. javap -c -p and -v show direct #16 Methodref PrivateBaseDirect.f:()I, invokevirtual offset10, typed invokeinterface Api.f:()I offset12. This supports a resolution explanation from JVMS5.4.3.3/5.4.4, not universal compiler-cause claim. Tracker fetch forbidden/unavailable, status/fix not verified. Historical author direct probe differs by class name/source hash. No source/fixture mutation in repository.
