# Q13 own execution transcript

Debian OpenJDK/javac21.0.12.1; local /tmp/q13a, not full clone. Exact current runner four files Git hashes in report, bash -n, three runs and two cmp each, all exit0. Input SHA256 manifests verified four files after each run and after mutant. Default stderr empty; en_US/tr_TR injected JAVA_TOOL_OPTIONS each3LF/336B (Picked up JAVA_TOOL_OPTIONS), actual OS locales C,C.utf8,POSIX. Actual fixture44LF/650B SHA25642c1854ebf93d1d3b6e79571a8086c9e6d96dfb81a2daeaa4e8ffece21f77f82, external45LF/695B SHA256f97f7d5661d666a7bb63a67a6cb56b569bf18bfdd894ece3e0287dec6869dfec. Extra strict compile0. Original G1 source restored minus three current leading comments and sole P19 TreeMap expression reversed, both Git hashes match G1 exact fences; strict compile0, two JVM exits0 stderr0 P33LF/509B C11LF/141B; combined cmp0 fixture. Separate mutant second close B removed Git23f23b0837087919e6623c7dff8c8747c199d657, runner exit1, 11LF/330B diff P24=after=AB→P24=after=A, stderr0.

Adapted source hashes (locally executed full source, not a full clone):
- StreamsQ.java Git f03c8a1a35dac632866ff5012713a8d6ce8dab3c SHA256 b0d0d6d10705794bbd4418c7bf2123dcdfcad53ca6af33ac752b3786db1503b0
- LocaleQ.java Git e786cd3a68fa6609280096329ee20381e5f6269f SHA256 924b802c0f12cdc0b150f717acf7082f14b877bbafd32dbe3152078d5b3c0c2a
- AdvancedQ.java Git fce8a7e1852529701a7055c3d2ec7a10be2dca35 SHA256 ab7400181392fed5e5380df169eced39f24927595c7f7a365570a92e3c28299a
Two separate javac commands --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics, first StreamsQ/LocaleQ together and then AdvancedQ. Both exit0 stdout/stderr0. Four JVM exits0/stderr0. Explicit checks throw AssertionError (not reliant on -ea); own adapted examples not exact literal copies of every Markdown fence.

StreamsQ stdout15LF/453B:
```text
N01=factories,finite iterate,order
N02=factory eager; iterator lazy; spliterator
N03=[v68]
N05=[create1, close1, outer]
N06=stable distinct,sort; CCE
N07=count=1,calls=0
N08=branch/closed ISE; receiver=true,true
N09=3 UOE; fixed-size set=[68]; element=[6768]
N10=[67],[67]; null contrast
N11=-2147483648,2147483648; empty stats,unbox
N12=mixed [1],[8, 2]
N13=[a, b, c]
N14=[67, 68]
N15=selected null NPE; empty matches
ST31=deferred wrapped IOException
```
LocaleQ separately with explicit -Duser.language=en -Duser.country=US / tr/TR plus -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8; program checks actual language/country and System.out.charset=UTF8. Output 1LF/45B and 1LF/46B respectively:
```text
en_US old=[BORIS] U+0049 root=[BORIS] U+0049
tr_TR old=[BORİS] U+0130 root=[BORIS] U+0049
```
AdvancedQ stdout19LF/570B:
```text
N16=16,36; -6,-2; 1.0,0.0
N17=6,3
N18=fresh; good=[1, 2, 3, 4],wrong=[1]
N19=abc; finisher required
N20={67=abc},{},{a=2}
N21=null key observed; 6 NPE
N22=empty both; downstream key retained; null classifier NPE
N23=50,50; concurrent/unordered
N24=[0, 1, 2, 3, 4]
N25=last mode
N26=late vs snapshot
N27=2,2; filter=-1
N28=distinct,supp=1,events=[1, 2, 3]
N28=same,supp=0,events=[1, 2, 3]
N28=disabled,supp=0,events=[1, 2, 3]
N28=later Error,supp=1,events=[1, 2, 3]
N28=first Error,supp=1,events=[1, 2, 3]
N28=TWR self IAE
N29={false=[1, 3], true=[2, 4]}; count=3,peek=0
```
N16 bad identity and subtraction parallel values are observed only, assert sequential numbers and valid sum6, floating grouping. N17 max incompatibility explicit 2 vs 3; valid sum6. N18 direct bad supplier calls only, wrong combiner local result printed not asserted invariant. N28 five fresh streams: terminal count==1 and empty events before close, expected primary identity, null cause, exact suppressed array and registration events1,2,3, repeat close no added events observed. TWR IAE cause identity and both arrays empty. N29 map equals per-key, stable TreeMap print, count==3 asserted, peek not asserted. [Full adapted source bodies](Q13-A13-positive-sources.md) are published separately, all three fenced input Git hashes match the actual local sources. No race/hang/escaped-consumer/real IO experiment.

Negatives: 24 individual javac --release 21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics, no Werror. 17 exact G1 table (all remote/local source hashes equal), 6 adapted, 1 exact multiline CheckedFunctionProbe. All exit1 stdout0,25 errors,0 warnings,20/24 predicted keys. Four top-key mismatches N01/N04 actual prob.found.req for incompatible Function/List vs Stream (expected cant.apply.symbol); N10/N11 actual cant.apply.symbol for Consumer arity and Predicate int return (expected prob.found.req). N03 two diagnostic lines, both related to IntStream collect arity/Collector vs Supplier. All24 semantic reasons confirmed. CheckedFunctionProbe actual L4:43 unreported.exception.need.to.catch.or.throw IOException. [Registry full sources and summary](Q13-A13-negatives.tsv). 
