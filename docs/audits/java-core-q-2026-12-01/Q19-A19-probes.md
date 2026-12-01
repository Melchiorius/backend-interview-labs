# Q19 — independent execution/reproduction

Debian OpenJDK/javac21.0.12.1. All local work in /tmp/q19; no repository clone. Six reconstructed exact runner inputs Git blob/mode matched:
- verify.sh 392d9dd8ebb899b6b4e2e3580e5c5e89ae01bdcd mode100755
- src/AssertProbe.java b2a71a690e0a8147a510c1c8a82a14674d7b04c0
- src/OptionalProbe.java 41c29730cb091d130245753f7aebdd1c974a339b
- AssertProbe.default.expected.stdout 2803cb66ba4a1885349d83c17c4eab27fb0062fc
- AssertProbe.ea.expected.stdout 38f9298b71509cfa294fcfe006b39e1667d44721
- OptionalProbe.expected.stdout 379a09cf5d0f85698658e67c7f24173fe9e00a78
Other five mode100644. README fetched ebe7a4078455458f230eec67ce840a39ffb7d914. G1 source bodies L137–205/L253–316 exact after stripping two Theory comments; three fixture bodies L211–225/L231–245/L322–357 exact.

## Runner and direct replay

Commands: env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS LC_ALL=C bash verify.sh; same with C.utf8. Both success and observed marker only. Runner checks compiler exit/stderr, three separate JVM exit/stderr and full diff -u, trap cleanup; no internal Werror/encoding/hash/count/compiler stdout assertions. No charset measurement inside runner.
Separate strict compilation: javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d ../replay src/*.java, exit0; java -cp ../replay AssertProbe, java -ea -cp ../replay AssertProbe, java -cp ../replay OptionalProbe, exit0 and full cmp with fixture0. Direct measured actual:
| Output | LF/bytes | SHA256 |
|---|---:|---|
| A0 |15/190| a44a4e134830d9d25268e6627be0e537d3714fcd756d5bc041158be07e67301e |
| A1 |15/219| 164cadf935ce8e3ea58b84ee1e6768e0fdc830f0b06fdc77eabd33a15d2ea747 |
| OT |36/427| 0958bd7fbe9cd36a07d59fa800c3ad0b64c5c7d63a421b05170c76bf2a908476 |
Direct outputs separate from CI/runner. Replayed 9 configurations capturing stdout/stderr and rc, each exact cmp0 and stderr0: default, -da, -ea -da:AssertProbe, -esa, -dsa → A0; -ea, -ea:AssertProbe, -da -ea:AssertProbe, -ea -dsa → A1. Includes all eight article commands (added explicit classpath), all seven README extra flags and two baseline modes; no double counting distinct flags. Extra OptionalProbe -ea exit0/cmp0/stderr0. Mutant separate copy int sideEffects=67 instead of0, runner exit1 diff AS05=0 → AS05=67; later diffs not reached; original AssertProbe blob unchanged.

## Article fences

[Manifest](Q19-A19-code.tsv) exact body FNV1a32 UTF16 with final LF compared locally against pinned article. 21 distinct temporary Harness.java compiles strict flags above, 25 JVM launches: A12/A31/A105/A133 both -da/-ea; A165 default; sixteen Optional executable blocks default. All21 compiler stdout/stderr empty, exit0; all25 JVM exit0, stderr empty, exact expected stdout per manifest. A12 adds local condition/detail; A165 adds value and throwing computeMessage body (must not be called); O162 splits lookup member and main fragment at blank line; O337 supplies minimal repository interface and key plus positive/missing harness. Other class bodies unchanged, main harness appended. O127–133 is API signatures only, not treated as executable/negative. A58–65 replayed separately with explicit classpath as above.
Exact Direct.java Git 65a4cef4d0791cbc1f8fe3a28aa7a48ad7645138/FNV0bcf3d6b; Foo.java Git bcff5e32f0efcf7720c1ee7d37dd9353ea516e2e/FNV16370714, compiled jointly with ScopeMain, Scope, Child, AssertQ in one strict invocation. Four exact JVM runs: Direct -da direct=false, -ea direct=true; Foo -da cyclic=true then cyclic=false, -ea cyclic=true twice. Separate javap -p -c -classpath out Direct Baz Bar exit0, 95 LF/3113 bytes, SHA256 eda10893ad6875d46f4412275c598b3cecc9e7dae754e59d41d53c43c9d821db. Direct.<clinit> desiredAssertionStatus offset2, putstatic $assertionsDisabled13, getstatic/ifne18/21; Baz.<clinit> putstatic13, Bar.<clinit> invokestatic Baz.testAsserts0. This observed lowering, not universal bytecode promise. JLS14.10 literal before-completion rule and Direct observed behavior remain unresolved, as article says. No system assertions or dynamic loaders probed.
Total23 executable bodies (21 contextual plus two exact complete units), 22 compilation invocations (one shared with other probes), 29 JVM runs of these bodies; separate launcher command group9 not included.

## Own scoped policy matrix

Exact [adapted sources](Q19-A19-positive-sources.md) ScopeMain git233091008536414c7602341587bd0a2908bdb257, p/Scope git9490fa9478a7d402235eb336f648c121e5bd6cc9, p/sub/Child gite0905c3ffbf0fc6df28ececdf98dbd803229ba39. Captured each separate JVM: return0/stderr0. Columns ScopeMain:Scope:Nested:Child:Scope.desired:Nested.desired.
| Flags | Actual |
|---|---|
| default | false:false:false:false:false:false |
| -ea | true:true:true:true:true:true |
| -esa | false:false:false:false:false:false |
| -ea -dsa | true:true:true:true:true:true |
| -ea:... | true:false:false:false:false:false |
| -ea:p... | false:true:true:true:true:true |
| -ea:p... -da:p.Scope | false:false:false:true:false:true |
| -da:p.Scope -ea:p... | false:false:false:true:false:true |
| -ea:p.Scope$Nested | false:false:false:false:false:true |
| -ea:p.Scope -da:p.Scope$Nested | false:true:true:false:true:false |
| -ea:p... -da:p.sub... | false:true:true:false:true:true |
| -ea:p.Scope -da:p.Scope | false:false:false:false:false:false |
| -da:p.Scope -ea:p.Scope | false:true:true:false:true:false |

## Independent adapted positives

AssertQ Git 836b07b9954c2f1156f829bf4cb93bde35936f5e SHA256 13c8c9dfb839b8e8c6976ee821182aeb56e20b6105dfb8d642dbff4ae27e544a. Compiled strict joint with five other files above, runs -da/-ea exit0 observed no diagnostics. Actual:
~~~text
assert=false; counts=0:0; detail/cause/abrupt/mandatory=OK
Objects=5:1; identity/null/receiver=OK
transfer=0:0
assert=true; counts=2:1; detail/cause/abrupt/mandatory=OK
Objects=5:1; identity/null/receiver=OK
transfer=1:1
~~~
The helper caught returns Throwable or null; checks outside catch use IllegalStateException, exact class and identity; no expectation based on Java assert except the mechanism intentionally being tested. Exact hierarchy catch(Exception) excluded. Message null observations only this JDK. Bound receiver null assertion verified even when value present. Mandatory NPE independent of mode. Transfer uses adapted local names; separate factories/get tested.
OptionalQ Git a302ce80284bea1ff1961607df794b7622aa0b39 SHA256 6985d9eced071a0c9844c4be565d220d5e38aae12b028a0623eddace02cca142. Separate strict javac exit0 stdout/stderr0; JVM exit0/stderr0, 10 LF/376 bytes:
~~~text
presence=OK
fallback=2:1,external-null,receiver-NPE
throw=NSEE,NPE,checked identity,skips
variance=67,67,67
map/flat/filter=sync,lazy-stream,nested,empty-skips
null-callbacks=16; factories=4:2; abrupt=OK
stream=1:0,ordered,null-wrapper
primitives=136,unbox,flatten,NaN,zero
equals/hash=shallow alias,empty hash0
saved-local/transfer=hit,miss1:1,null-exception,storage failure
~~~
16 callback cases =8 map/flatMap/filter/or,2 orElseGet,6 action null. Correct empty callbacks skip, chosen action counters separately checked; chosen supplier and Optional.map current thread verified, no concurrency conclusions. Three primitive callbacks contribute total136; no full primitive branch matrix. Source files published as audit-only Markdown with Git hash match. No performance inference or identity as key. Error helper rejects missing/wrong exact class by outside-catch check; no separately executed helper mutation claim.

## Isolated compiler negatives

[23 source cases](Q19-A19-negatives.tsv) exact local manifest Git a82beb86ebe7ee5526779d7bf31b6614160f55e9 SHA256 15b08fcadb86032aa12b33198a5d8aa77ba0b85db6766f1801c197174602a772, GitHub blob identical. G1 11 exact cases (2 AS+9 OT), source filenames preserved and final LF; adapted12 T.java. Each fresh directory javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d out filename, without Werror; all23 exit1/stdout0. 11/11 G1 and10/12 adapted predicted keys matched. WrongPredicate predicted prob.found.req, actual cant.apply.symbol; incompatible callback parameter. AssertReturn predicted illegal.start.of.expr, actual assert.as.identifier,expected; assert is statement not expression. Full stderr in temporary per-case files, tracked manifest includes source and keys, not raw stderr bodies. Runtime errors never counted as compiler-negative.

## Limits

Exact file/hash evidence, body fingerprints and contextual wrappers as noted; no claim every inline prose fragment independently executed, no full local clone/Gradle/JUnit, system code assertions, late ClassLoader/JPMS, native locale matrix/other JDK/OS, framework/serialization, concurrency/JMM/JIT/GC/JMH, GUI/HTTP/anchors, full primitive/parallel/collector matrix. A19.1/2 historical acceptance reviewed from findings and Q00 provenance; no revalidation of all historic author stdout byte-for-byte. Source and teaching files preserved.
