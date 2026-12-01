# Q14 own execution transcript

Local /tmp/q14, Debian OpenJDK/javac21.0.12.1. Five exact executable inputs matched frozen Git SHA; runner all four runs exit0, two cmp each exit0, SHA256 manifest intact after each. LC_ALL=C.UTF-8; default initially empty JAVA_TOOL_OPTIONS (3 notice lines/90B), explicit en_US/tr_TR options including UTF8 (3 notice lines/336B each), fourth clean unset stderr0. All four stdout53LF/867B sha256 df5b49630500a7f087001b0826c9b0f36ba267df4fe616068fa8d162b01a201f. Separate ordinary lint compile tracked sources exit0 one varargs warning ArraysG1.java:15:26 compiler.warn.varargs.unsafe.use.varargs.param lists. Exact G1 minus comments both ordinary lint compile0, one warning at line12, both JVM0 cmp0; original Git hashes in report. Mutant A09 offset 1→0 Git1d73703bc7c6f601a6ec627d017f23fb029b9b95, exit1 diff, stderr empty, old files preserved.

Own adapted source actual local Git / SHA256:
- ArraysQ.java 347ecd767587e34275efb1f40b2a3fce8aec8250 / ff674781a61f15329f2b68f9b61a000541b3d4e9f91dd411e5728602211749b2
- ListReceiveQ.java 2ca6d430fcf9671781fc894224f56d149846ca73 / 4d44877b14506c736ad3f565510773aab422f5bdb3a454ce6025c71889b81f32
- StringsQ.java 41f553826c1734f2e3070d34c9812e334229be93 / 9a1f97434372378ef74c206761d4971224b58827da7cd54fdaf3776a85aa84bd
- BuildersQ.java ab589516f02e2757847068b32d751b4a58207fa5 / d921390bdc85ebb68c64544fa6acfc913cdff300c21cb4d1fe3c40a564ec750e

ArraysQ and StringsQ/BuildersQ separate strict compile commands --release21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics, both exit0 no diagnostics. ListReceiveQ ordinary same flags minus Werror exit0; two warnings compiler.warn.varargs.unsafe.use.varargs.param at lines4/5. All five JVM0 stderr0. No assertions rely on -ea. Exact source bodies not yet published by this transcript; hashes and results retained.

ArraysQ stdout9LF/466B SHA256 ac308c57cbe6a457c09a5f315628d34317d8fe60908440c3178cdae377e57f7d:
```text
N01/N02/N13=rows,distinct zero-length,heterogeneous
AR02/17=unboxing and defaults
N03=dimensions2,read1,simple2,compound1; abrupt and bounds
N04/N05=clone/copy type,shallow,range,padding,exceptions
N06/AR20=[OK, old1, old2]; prevalidation intact; zero-length and overlap
N07/N08/N14=[[...]]; NaN/signed zero/null/hash
N09/N10=backing/ASE/no-op; primitive varargs; shallow snapshot
N11=List<?>[] runtime List component
N12=[c, bb, aa],hit=1,range=-4,[-0.0, 0.0, NaN]
```
ListReceiveQ stdout2LF/64B SHA256 ca1b34a80eb16e5949940a02c460c90ff8dea71f3f88caefd554ac70df29c744:
```text
N11=clone distinct/shared element/List[]
N11=heap pollution CCE
```
StringsQ explicit -Duser.language=en -Duser.country=US / tr/TR -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8, args language country, actual Locale and stdout charset checked. FORMAT and DISPLAY override only isolated process and restore in finally. Both stdout13LF/607B, en SHA25622663fe4950c29ee7238bfa8627a1ea3115a0bd101fcfcbd1e96d65ef8916902, tr SHA256d048a0df9fa6e4d07577282cceeb7207cbe5abbcc4674aa497e0d3d719971a66. Same lines except N26 startup tr_TR instead of en_US:
```text
N15=ab; concat empty identity; runtime + fresh; substring identity=true
N16=constant only; intern canonical; absent? observed receiver=true
N17=+ vs valueOf; char[] overload
N18=4 units/3 points; isolated low DE00; range/offset
N19=NBSP,NUL,EM SPACE,empty
N20=default dot excludes newline; DOTALL=0
N21=limits,zero-width,empty lengths1/0
N22=literal overlap/group/quoting/4 failures
N23/TX12=both join overloads,6 NPE; valueOf static types
N24=UTF16 vs point order; sharp S
N25=switch value/case/null/default
N26=en_US FORMAT=de_DE DISPLAY=en_US 1,5/1,5/1.5
N27/TX15=range superclass; raw unequal/NFC equal
```
BuildersQ stdout7LF/363B SHA256674cb9364e0f5c1239e3f86892fd7a720961cfb7330ac135c025dca8c95e491c:
```text
N29=same receiver/snapshots/late binding
N30=sequential interleaving model xx; protected x (no threads)
N31=16/18/0; grow3->8; trim observed=3
N32=Builder/Buffer identity vs compareTo; sets2/1
N33=null overloads; slice ul/bc; constructor NPE
N34=regrow NUL; reverse existing/new pair; delete unit; invalid point
N35/BL07=clamp,insert,strict range,loop equivalent
```
Negative isolated compile --release21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics, no Werror. 24 exact G1 +13 own; all37 exit1 stdout0,39 errors/1 warning. Initial array loop rc was printed incorrectly due to shell expansion after basename; all22 rerun with immediate rc capture, all22 exit1, actual diagnostics and source hashes retained. XInitializerAssign3 diagnostics intentionally grammar, XDimOrder intentional grammar; XJoinNull1 warning inexact.non-varargs.call plus ambiguity error, not warning-only. No diagnostic key pre-registration; verified semantic categories. [Full negatives](Q14-A14-negatives.tsv). 
