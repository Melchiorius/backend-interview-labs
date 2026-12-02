# Q12 — own execution

Debian OpenJDK/javac 21.0.12.1. Reconstructed executable inputs at /tmp/q12/examples/core/exceptions-resources (not full clone):
- source a1cd99dffb008b5527fdd125ed1f9766e9a975f2
- expected.stdout 6da1a0eec6679d944650f06e7d01d48a5760f2de
- verify.sh 2122214627b6bbb4db1727400238f8fa8fbb3f4d (chmod +x)
README read remotely only. Own bash -n, LC_ALL=C.UTF-8 bash verify.sh, cmp expected.stdout build/actual.stdout, cmp full output with appended marker, before/after SHA256 check all exit0. Fixture20LF/539B SHA256 c52f0f1b8a79641887f362ae7abc311e41925cea1de404664fd0673bb1a8b9f8, external21LF/584B SHA256 ffd02db971b4ad8d35a37a24ea466ae31cd14f74d7ff25b61b258621d2651a78, stderr empty. Separate -Xlint:all -Werror -XDrawDiagnostics exit1 because 2 finally.cannot.complete +12 try.resource.not.referenced warnings, warnings.and.werror. No strict runner success claimed.

Mutation at /tmp/q12/mutant/examples/core/exceptions-resources (correct depth): replace only 'if (broken) throw' with 'if (false && broken) throw'. Mutant source Git fc9e8858701a2c56b515a3d1591ab0388da858d9, unchanged fixture and script. Runner exit1 on diff, stdout19LF/805B diff, stderr0, P10/P13 supp-[], P11/P17 absent. Original inputs intact.

## Adapted positive checks
Commands javac --release 21 -Xlint:all -XDrawDiagnostics [-Werror first ExceptionsQ attempt only] -d NAME-out NAME.java; java -cp NAME-out NAME. Separate dirs. Initially ExceptionsQ strict exit1 finally.cannot.complete (line30 col124) and warnings.and.werror; unchanged source rerun without Werror exit0. All final compile stdout empty/JVM exit0 and stderr0. WarningsQ five warnings (four finally, one unreachable.catch); ResourcesQ nine warnings (unused resource). Source Git and SHA256 hashes from actual local files:
- ExceptionsQ.java 45 lines Git 0cafaad3fc4ff7cc5ef8644ee6ad7f0606c4ce86 SHA256 b5ef3687cd0118f046567bd79fcdddd57a819d62ef8329e2c14cecdbb7c3a938
- WarningsQ.java 11 lines Git c648d8ea2f51fc0a155b910a720d1223edd00428 SHA256 d7a2786b35c11287b5da0f247628cbd45718883d79f46e3566963cc033587d23
- ResourcesQ.java 38 lines Git d1f8e4c4aaa25bb173a538a9003318db960438e4 SHA256 c0645419908c12000f3c09bd02712e9d7d80b77ef04a38dcd0e2a94eef854503

Exact stdout ExceptionsQ:
```text
N01=direct
N02=literal
N02=typed
N02=eval
N03=specific
N04=67,68,reassigned
N05=handler:worker
N05=outer+joined
N06=named2+anonymous
N07=6768
N09=identity,trace,wrap,initCause
N10=defensive,cause,disabled,self,null,trace
N11=true,false,true,true
N12=call,creation
N23=cause identity and absence
```
Exact stdout WarningsQ:
```text
N03=warning-specific
N08=67,68,68
N08=own checked
```
Exact stdout ResourcesQ:
```text
N14=1,true
N15=2
N16=field1,eval1
N17=self:true,true
N17=close-only self
N17=disabled:0
N17=Error suppressed
N18=prior,child,deep,cause
N18=sole close retains deep
N19=0,1
N20=null body
N20=intersection1
N21=return,break,continue success/failure
N22=catch after attempt
N22=finally after attempt
```
All 33 lines are observations in three programs, not individual tests. Explicit checks throw AssertionError; no reliance on -ea. Details: ExceptionsQ Direct extends Throwable caught outer; typed null raise and expression throwing IAE; empty catches allowed; two Coded exceptions shared interface, reassigned ordinary catch; exceptions from catch/finally caught outer; worker handler before join continuation; two Named constructors and anonymous init; returned mutated StringBuilder; saved trace equal and top make; wrapping same cause; initCause(null) then reset rejected, self cause rejected, constructor cause null prevents reset; suppression defensive array, disabled validates self/null, stack disabled fill/set no effect; interrupt check and cleanup, checked Callable and checked receiver creation; separate cause absent before/after addSuppressed. WarningsQ normal catch warning, finally return/break/continue and replacement checked IOException. ResourcesQ Closeable changes state once, Fail marks closed before throwing exact IOException, two aliases close count2, final field receiver evaluated1, try(var c=factory()) allowed, same throwable close/body or both close IAE, observed cause same, outer suppressed identity; disabled distinct suppression zero, close Error identity; root prior/child/deep/cause identity and sole child deep; wrapper unregistered vs registered count0/1, bounded intersection count1 and AutoCloseable null with declared throws; return/break/continue with normal and failed close; catch/finally observe failed-close flag. [Full adapted source bodies](Q12-A12-positive-sources.md) are published separately, all three fenced input Git hashes match the actual local sources.

## Negatives
42 separate files/dedicated out dirs, LC_ALL=C.UTF-8, javac --release 21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics -d out NAME.java (no -Werror). All exit1 stdout0; 44 actual error diagnostics,9 warnings. 20 exact historic G1 sources (remove Markdown pipe escape only),22 new adapted; all42 local Git hashes match LF-terminated source text in [negative TSV](Q12-A12-negatives.tsv). 40/42 predicted substrings match (20/20 historic,20/22 adapted). Actual causes for the two discrepancies:
- XNullAuto.java:1:52: compiler.err.unreported.exception.need.to.catch.or.throw: java.lang.Exception
- XIntersectionBroad.java:1:113: compiler.warn.try.resource.throws.interrupted.exc: XIntersectionBroad.B
- XIntersectionBroad.java:1:211: compiler.err.unreported.exception.need.to.catch.or.throw: java.io.IOException
Both predictions used unreported.exception.implicit.close, not observed here; no semantic mismatch. XTwoDecl three parser diagnostics, all others one error. Actual negative-results.json SHA256 a27d0bc82ac1c9b053209a2099ed50c5318175b67569a953e696c2adcb36ea38. G1 source/runner equivalence exact (3 leading comments only), no claim same flags as original historical runs. Not run historical D-A12 author probe bodies byte-for-byte, all Markdown context blocks, local full Gradle/JUnit, actual OS kill/IO/JDBC/GUI/other JDK or stress.
