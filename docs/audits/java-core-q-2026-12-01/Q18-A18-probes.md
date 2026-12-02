# Q18 — independent execution/reproduction

Debian OpenJDK/javac 21.0.12.1. All local work in /tmp/q18; no repository clone. Reconstructed exact eight package inputs, git hash-object/mode before and after:
- verify.sh 0c67360f4327745e477b0ff169341350147db9f8 mode100755
- src/SyntaxProbe.java 1c12e032cb1b2fca202e1453007caba2e6b662ee
- src/OperatorsProbe.java ebd9029cf2635bda1cf9f17f10780e4da1f77d4f
- src/p/Helper.java 196e82c2f5ec1b76423ba0e8b0391cbe3a88a915
- src/demo/PackageProbe.java 4fd8fcc873144898c7fe8cf5ca8f9a7f08d496b7
- syntax.expected.stdout 07f293cd7aa83eea4187354f4cbdebcb3a7c19a1
- operators.expected.stdout 31fdf76051bc29a58555de8334ee99b786b14248
- package.expected.stdout 0473713a70dc6c6fafef99beec7804f9381ece67
Other seven modes100644. README fetched 3b8a122048cd86bfcfec4a8426d0bdad3713bf79. All four G1 source bodies L149–205/L231–303/L350–355/L360–370 equal after removing two Theory comments; all three fixture bodies L210–223/L308–334/L375–377 exact.

## Runner and direct replay

Commands: env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS LC_ALL=C bash verify.sh, same with C.utf8. Both exit0, external stderr0, stdout1 LF/91 bytes SHA256 f70c4dd9462d21b082a7720352501eab01528985d36f2dfcad9a567f63c9275a. Inventory cmp0. One javac --release21 -Xlint:all exit/stderr checks, three JVMs with exit/stderr checks, three diff -u, trap cleanup; not Werror/explicit encoding/compiler stdout check. No charset measurement inside runner.
Separate direct joint compilation: javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d /tmp/q18/replay four exact Java sources, exit0; then each of SyntaxProbe, OperatorsProbe, demo.PackageProbe via java -cp /tmp/q18/replay, exit0/stderr0, cmp all fixtures0. Actual:
| Output | LF/bytes | SHA256 |
|---|---:|---|
| SY |14/130| c5c7fd65b40875dd8306dd787cfec87214b4e1794bd3dc474e5fff41e18ee5d5 |
| OP |27/295| aef549331bdf46bf59ef13d297db5f84748e9cf312d7ede6496e2fc355ae0d40 |
| PK |3/29| 4663c41c673307bf01e60da8555fb821effbdb80066281e0dc072a80e17407ad |
Direct actual outputs not extracted from CI or runner temp. SyntaxProbe with argument test exit0 differs only SY10=false. Bounded mutant in separate copy: fieldShadow return balance - this.balance (instead of +), runner exit1 diff SY02 expected14 actual-4, original inputs intact. No later comparisons claimed after first diff.

## Exact article fences

[Manifest](Q18-A18-code.tsv) 19 bodies, each FNV1a32 UTF16 with final LF verified locally and against GitHub source. 16 separate Java bodies with same-file harness main appended to 15 non-main classes, body unchanged. Strict javac release21/UTF8/Xlint:all/Werror/XDrawDiagnostics, 16 compile0/16 JVM exit0, no compiler stderr/JVM stderr; exact expected output. Pair p/Helper + demo/PackageProbe from article independently compiled using exact documented shell body L201–203, without Werror or explicit encoding as documented. 1 compilation, 1 JVM, stdout PK01–03 expected, shell exit0/stderr0. Total18 Java bodies,17 compile invocations,17 JVM. Positive source body hashes are not claims of original file being a standalone main; explicit harness contexts in manifest.

## Adapted independent positives

[Exact sources](Q18-A18-positive-sources.md): SyntaxQ.java git2fd7def3ef4d9a1daeb02fcfa57e138ba6378968 SHA256 a3ab04225d052b1d0025c2ad90a1232c8ba8c87447ee73b1539688abb0f35fc8; OpsQ.java git6c06ff9602851f404e9827992a4365735847f8e7 SHA256 ea018384e589280d4b4d2c061f1ad8ea0c650663e7c89cac7126545aee728bc7. One strict joint javac exit0/stdout0/stderr0 and two Java processes exit0/stderr0, no preview. Exact exception oracle checks class outside catch and rejects absent/wrong exception. OpsQ suppresses static lint only for intentional expression-qualified static call. SyntaxQ initial source draft corrected Map.entry qualification before first compilation (not failed compilation).

SyntaxQ actual stdout 6 LF/172 bytes SHA256 c5702e4c624eafffd1fad5ed8aae79a4c6b8a9f8ff55ffc741b95ccf074970e5:
~~~text
scope/DA/EF=67,67,68; hiding=67,68
imports=Entry,List; obscuring=67,ok
var=String,Object,anonymous67
var positions/capture referent=68,1
unicode=67
unicode eligibility=6,Z
~~~
OpsQ actual stdout11 LF/421 bytes SHA256 0622648722fd3842d93f2aa13508a662ea5a4bb7905e11029e1cdee3048febab:
~~~text
eval=X,X,RAB,RA
inc=byte:-128,char:65535,Integer:68,null,4
array=2,1,2,1,0,saved68:1; assignment byte
promotion=-1889934592,6700000000
division=MIN,MIN,0,0; 4 exact ArithmeticException
shift=int,2,MIN,2L,0,-1,MAX
boolean=skip0; eager1 each; six abrupt-left; null-if
conditional=byte,int,double; poly67/68; selected-null
equality=numeric,boolean,reference,NaN,signed-zero
concat/bitwise/constant=OK
transfer=20,21,false:0
~~~
These 17 output groups not17 unit tests. Exact class and counts verified by assertions, not necessarily every individual value printed. Transfer tasks separately contextualized with renamed variables, expected result same.

## Mixed import, compilation unit, launcher, literal zero

[13 exact adapted source files](Q18-A18-multi-sources.md) each Git hash verified. Five separate compile invocations with p/A.java q/B.java plus specified case, javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d out_<case>. Choice exit1/no JVM: compiler.err.cant.apply.symbol p.A.pick(int) for long, nested possible.loss.of.precision long,int. Normative JLS6.4.1/15.12.2.1 predicts nonshadowed long overload applicable. Shadow exit0/run0 67,69,68; Wild exit0/run0 69; BothSingle exit1 ref.ambiguous for int; BothSingleLong exit0/run0 69. Actual mixed discrepancy scoped to this javac, no new upstream ID. No count conflation with 72 negative manifest.
Names/p/Names.java, elsewhere/Other.java, p/package-info.java, q/Use.java explicit files in one compile release21/UTF8/Xlint:all/XDrawDiagnostics (no Werror), exit0, warning keys deprecated.annotation.has.no.effect (package), auxiliary.class.accessed.from.outside.of.its.source.file (Sibling). q.Use run0 stdout 67:67:ok:p.Names$Member. This is a package membership/file discovery contrast, not module runtime.
Launch.java strict compile0. Child test exit0 stdout1 (inherited varargs main); NoMain exit1 main method not found, NonStaticMain exit1 main method is not static. Not javac-negative. Zero.java compile0 with warning compiler.warn.div.zero (without Werror), JVM exit1 ArithmeticException / by zero. Separately exact G1 one-line CheckDivisionZeroCompile.java (git868654a0241994e54558477a3cc01389d52fa2f9) javac release21/XDrawDiagnostics exit0; no JVM for class with no main. Adapted StaticOK.java git58e7ba81aaa49a41b0150f8134f81a511d871609 with real static Thread.MIN_PRIORITY and String.CASE_INSENSITIVE_ORDER imports strict compile0/run0 stdout1:true. Historical original candidate full source unavailable, adapted positive not falsely exact.

## Negative source manifest and limits

[72 source scenarios](Q18-A18-negatives.tsv) (one JSON map of source files per row, complete final LF). Local manifest git632677e25b833b59d3fd8442252d16065404f61e SHA256 3eb545273e46f7abe5eb69c2af89ca49be972cd77f12fa97b881b1ccc0175859, GitHub blob identical. G1 32 exact single-file cases + two-file SY15 (both files present) exact after table extraction. Adapted39 separate incl two-file UnnamedUse; each in fresh directory javac --release21 -encoding UTF-8 -XDrawDiagnostics -d out, no Werror. All72 exit1/stdout0; 33/33 G1 and38/39 adapted predicted diagnostic key exact. ConstInvoke predicted prob.found.req; actual T.java:1:34 compiler.err.cant.apply.symbol: kindname.method, f, byte, int, kindname.class, T, nested possible.loss.of.precision int,byte; correct failure reason, not article defect. SY13 and SY17 multiple diagnostics retained; SY15 two not.def.public.cant.access. Full raw stderr stored locally during run, repository manifest contains actual keys and exact source bodies, not all raw stderr.
No full clone/local Gradle/JUnit, alternate JDK/OS, native locale matrix, module-path, classloading/Reflection, full Unicode/DA/FP/boxing/array matrices, JMM/JIT/GC/JMH, GUI/HTTP/anchors. No claim all inline prose snippets individually compiled; all formal fenced bodies checked plus targeted independent inline tests.
