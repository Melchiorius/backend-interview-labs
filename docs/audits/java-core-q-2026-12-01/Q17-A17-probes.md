# Q17 — own execution/reproduction

Debian OpenJDK/javac21.0.12.1. All local work in temporary /tmp/q17; no repo checkout. Reconstructed exact five inputs, git hash-object/mode verified before and after fixed runs:
- verify.sh fac453f085c3bfa5918ac1e59dbe2cc9ad495aee 100755
- src/EnumProbe.java 25a0c29c4c5a40cecf718416f5bbeb633c323268 100644
- src/ControlProbe.java e4dde97c807d662e73dc6787209af72e7be10ae0 100644
- enum.expected.stdout c0882cec6473f15b3a7e42c8567ffc4984ef6e2c 100644
- control.expected.stdout b5aa84341f7acc9c32666001de18af64e0f47de2 100644

README fetched 98e8764e818e99036055d81cbad645633d65b929. G1 exact positive source L149–227/L268–397 match after stripping two Theory comments and intentional Locale import/ROOT delta on EnumProbe; fixture bodies L232–261/L402–422 exact. Historical pre-B4b EnumProbe fetched at 3f5648eddc98f0308328224d840e9d3933c6bb3a, exact blob 6ef17acdf2d754dfb0a8bdfa4a69c00655a43a31 locally verified (remove entire Locale import line, replace Locale.ROOT call with parameterless toLowerCase). Other four inputs unchanged. First separately created mutant left blank import line, same effect, not counted as historical exact source. No source edits in GitHub.

## Joint runner and direct replay

LC_ALL=C, JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS unset. PATH-local wrapper exec absolute real java with -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 and mode-specific language/country (default no extra, en/US, tr/TR). Run bash pkg/verify.sh for each, output/stderr captured. Old pre-B4b same commands.

| Version | default | en_US | tr_TR |
|---|---|---|---|
| exact fixed | exit0 | exit0 | exit0 |
| exact old | exit0 | exit0 | exit1 |

All six external stderr0. Fixed three stdout marker identical SHA256 26afdccc3f89bfa75dd8a442e00264f47f1a043b8a4c27e67173e94eb50f2b54. Old Turkish first diff:
~~~diff
-E01=[status-new, status-paid, status-sent, status-done]
+E01=[status-new, status-paıd, status-sent, status-done]
~~~
Both JVMs ran before first diff; second diff not reached when first fails. Separate bounded mutant exit1 same diff. Runner one javac release21/Xlint:all exit and stderr check, two JVMs with each exit/stderr check, full diffs and trap; no internal line/hash assertion or compiler stdout assertion. No hidden locale prerequisite.

Direct separate compile each version javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d out src/*.java. Both exit0/no displayed diagnostics. Separate java invocations with same JVM options for each of three modes per program per version: 12 processes, all exit0/empty stderr. Fixed E30/C21 exact cmp every mode; old E30 diff only E01 in tr_TR; old C21 cmp0 every mode. Fixture SHA256 enum b363bfaec52fd6b23bc76bc8715c94f9eb90d893b5cfdd8ed045e2d9951a3749, control 1ae84c930d4f6434ba4eb0c3df7a1e995c96ae51f869a127d7ec08a8da984171. These are separate direct captures, not output from inside runner or CI.

## Exact article locale experiment and fenced code

All 24 exact Java bodies and FNV1a32 UTF16 including final LF match pinned article; one sh block fingerprints separately. [Code manifest](Q17-A17-code.tsv). Separate temp source and class dirs; strict flags above except EnumLocaleProbe documented javac --release 21 -encoding UTF-8 -d out -cp out EnumLocaleProbe.java (compiled exact EnumNameDemo dependency separately with strict flags; no auxiliary-class lint in documented second command). 25 compile invocations for24 bodies including dependency repeated, 24 JVM launches with tr_TR/UTF-8; all compilers exit0/empty stdout/stderr and JVMs exit0/empty stderr, actual expected stdout confirmed. Four harnesses add only main calling EnumIdentityDemo.inspect(); ExplicitBracesDemo.choose(true,true)/(false,true)/(true,false); DefiniteAssignmentGood.value(true/false); ReachabilityPositive.answer(true/false). Others use own main. EnumLocaleProbe exact source shows tr_TR, name=PAID, ordinal=1, code=80, valueOf=true, default=status-paıd, root=status-paid,toString=status-paid. Separate first run locale properties native UTF8 (system default); this differs from the LC_ALL=C experiment, not a contradiction.

Execute article E144–153 commands with separate old/fixed directories and output capture. Old article variant removes Locale import and replaces call; fixed exact. Four compilations exit0 and 12 Java launches exit0. All six EnumNameDemo outputs exact equal. EnumLocaleProbe default and en_US cmp0; tr_TR only toString difference. Actual fixed tr_TR stdout:
~~~text
locale=tr_TR
user.language=tr
user.country=TR
stdout.encoding=UTF-8
file.encoding=UTF-8
native.encoding=ANSI_X3.4-1968
stdout.charset=UTF-8
default.charset=UTF-8
name=PAID
ordinal=1
code=80
valueOf=true
default=status-paıd
root=status-paid
toString=status-paid
~~~
These measured properties are in standalone article probe, not direct measurements inside the runner JVMs. No system-native locale matrix.

## Independent adapted positive probes

[Exact sources](Q17-A17-positive-sources.md) verified via Git hash-object: EnumQ f020be29d12e9210e8825fa8a702b814a9bd0f72 SHA256 4dd0540900caa028eadb077813fbabd6ce0993be94ee482abf25af37bab3661c, ControlQ 278f986286ba45ad23af7f9bd7bea468cf00131c SHA256 0f4a62a76eefdab82ab13ec67fc8734d4d6d729923e778daec5d05a40807dced. One joint strict javac exit0 and two Java processes exit0 with no diagnostics shown. EnumQ launched with -Duser.language=tr -Duser.country=TR -Dstdout.encoding=UTF-8, ControlQ default. Exception oracle checks exact class outside catch and rejects missing/wrong. Local finally warning suppressions only deliberate replacements.

~~~text
identity=OK; empty=0; local=A; null=NPE
values=isolated; order=declaration; overload=67,1; varargs=0; mutable=1
init=null,67,67
bodies=1,67,67; sealed=true,false; declaring=OK
set=order,null,empty-copy,IAE,iterator
map=order,absent/present-null,empty-copy,IAE,iterator
display=tr_TR:status-paid:paıd
boolean=short-circuit,unbox,abrupt-left
loops=wddij5u; break-do=1
foreach=10,once,copy,mutation,null
transfers=1,67,1,67,1
switch=selector-once,discard,legacy,default-first
literal-contexts=67,1,67,67,0,67; throw,NPE
DA/reachability/combined=88
~~~

First seven lines EnumQ, second seven ControlQ; 14 observation groups, not14 tests. Set/map mutation while iterating single-threaded only; API weak consistency not proof of concurrent safety. Exact 5 corrected result assignments and adapted null checked; separate MissingYield/AllThrow exact negatives.

## Isolated compiler negatives

[66 complete sources and observed diagnostic categories](Q17-A17-negatives.tsv) exact local manifest Git blob 518caafa9413153b9a7b21f6a1777515996b6ace SHA256 3d78b44aa6f65b0c1c803436ae44824cd243c95767270fe5f46048f8fe7afedf. Reconstructed31 G1 source lines automatically compared against exact G1 table in manifest recreation; all31 expected key match. Additional35 adapted, each in separate Test.java (local filename T.java), javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d out, no Werror, all66 exit1/stdout0. 65/66 predicted keys match: EmptyAbstract predicted enum.no.subclasses; actual T.java:1:1: compiler.err.does.not.override.abstract: E, f(), E (1 error), same language reason. No rerun needed, discrepancy preserved. N11 grammar intentionally emits expected/enum.constant.expected/expected/premature.eof, N32 two errors. N27 intentionally excluded; current E26 and exact qualified examples pass. This is separate from historical and CI counts. No local full Gradle/JUnit, actual serialization, cloning, full compiler/JMM matrix, JPMS/loader/binary/benchmark/GUI/other JDK/OS.
