# Q16 — independent execution evidence

Debian OpenJDK/javac 21.0.12.1. Reconstructed five inputs: verify.sh e68ce40ecee8a9679580b879aae9167e44bd026f mode100755; SealedProbe.java 39a9765fb5728697dadb55c4e5ba0b06bd09c51d; PatternsProbe.java 3ba02b7c84700c0545c2f35bb5c7643ef4740fd6; sealed.expected.stdout 6040f553a410ae71994e807b1169a11842fe22d7; patterns.expected.stdout f4fb9918ae98983f9fb399561dfee9e7b0b2430c, others100644. README2f7e8906bad5981a75bd340915d79e4a917d285e. Exact G1 sources L148–200/L224–329, fixtures L206–216/L335–354 match. Runner two environments C/Pacific-Honolulu and C.utf8/Asia-Tokyo (TZ Pacific/Honolulu, Asia/Tokyo), rc0/external stderr0 both; 32 LF/473 bytes SHA256 e929cf66fe84455c8bab9469e49a5759d5bb4ff7b941c5611d0c363c39c6efed, full cmp0 and input inventory cmp0. One javac --release21 -Xlint:all, two JVMs, two exact diff -u, printed observations and marker; temp cleanup. No per-JVM stderr capture or runtime locale measurement. Mutant String guard length >3 → >4 exit1 P02 expected long:abcd got short:abcd; original inputs unchanged.

Strict positives javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d out; Warn and Empty-fallthrough without Werror, negatives without Werror. Contextual snippets wrapped in separate Harness, full declarations retained, only required enclosing class/main added. All 29 body fingerprints FNV1a32 UTF16 including final LF matched source; 28 Java bodies, paired module files one invocation, 26 positive compile invocations, 1 exact article negative, 19 runs, 7 compile-only. Text inventory not code. Named M01 compiled from exact two article files and module declaration; no module-path run. Independent explicit split R.java/A.java and named-module compile0; implicit split and unnamed N24 rejected. Original G1 negatives N01–N23 restored exactly from table (⏎ to LF), N24 two files, 24/24 exit1 predicted category. Adapted 82/82 exit1, 33 sealed (including two multi-file),49 patterns. Source/diagnostic manifests verified via Git hash-object and GitHub blob: ccd6cf4977e9dd6e76db754ec8fd14e2e69152fc, 5db0c7d8b6e630a0f8829b6317cdd80927b44c72. See TSVs for case detail; these are distinct from CI and historical delivery counts.

Exact adapted sources and actual Git source hashes in positive-sources.md. Initial PatternsQ compilation failed match.binding.exists because own harness conjunction reused variable; names r/t corrected, final strict compile0/run0. SealedQ strict compile0/run0; Warn compile0 warning possible.fall-through.into.case, run0 2:1.

SealedQ stdout:
```text
dag=true,true; two-parents=true,true
indirect-local/anonymous/private=OK
generic=67; array-type=OK
SAM=67,67,68,69
enum=false,true,67; local=67,67
switch=root,leaf,67
cast=true,false,CCE
implicit=A,marker; result=ok:67,err:bad,pending; mutable=1
```
PatternsQ stdout:
```text
flow=true,true,false; binding=67; early=5,-1; same=true,false
legacy=0,0; Long=67; separate bindings=67
guard/constant/total/null/default=OK
order=2:2:second; final=67
array=0:1; method=1:0
generic=X,null,X; nested=13,-1
nested-null=true,false,true; outer=false,false
short=a
count=n
exceptions=9 exact classes; accessor cause and direct/selector/guard/body identity OK
answer=positive,yes,no; enum=A,B
```

Nine exception checks: two MatchException cause identity AssertionError, direct AssertionError identity, selector/guard/body IllegalStateException identity, Boolean guard null NPE, null selector NPE, nested mismatch MatchException. SealedQ static-compatible cast catches runtime CCE. Four external field guard variants reject on this javac; no general mutation prohibition or portable accessor count. No full clone/local Gradle, alternative JDK/OS, runtime module path, GUI/HTTP or benchmark.
