# Q23 — independent execution evidence

Debian OpenJDK/javac 21.0.12.1. Temporary /tmp/q23, no full clone. Five runner input files reconstructed; original Git SHA/mode verified pre/post:
- src/RegexProbe.java beba56a0fb7aea06f8635d6931500af98d3b7015 100644
- src/UtilProbe.java a20d735272080ac15f7e4cf4629ef044031fb3b7 100644
- regex.expected.stdout 231b33db3e9722d319769e4805720f32a07bbd07 100644
- util.expected.stdout ecff41e2f479d237f656d85cbdbc825bbe602aba 100644
- verify.sh addfdcf1d9a8e63695ecf642c76df0ba062a7ebb 100755
README fetched 8341fc47eac8faa9556ea8c57ca6d95be2cb1c61, not runner input. Fixtures initially obtained from actual direct JVM stdout **then verified against pre-existing immutable Git blob SHA and G1 SHA256**, not an oracle manufactured without independent reference. G1 body and fixture exact matches also verified through connector.

## Runner and direct replay
Strict separate joint javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d out runner/src/*.java, exit0 stdout/stderr0. Direct java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp out RegexProbe/UtilProbe, exit0 stderr0; stdout:
| label | LF | SHA256 |
|---|---:|---|
| RG |33|aee7f4eb5f2e17050773b3ec4a07033bbc866040a6bffcaef7d142ff0b693f12|
| UT |38|57cff41cdf848efe2a0092c3fe938efd91e1a3f537adc1213327609253eddbb7|

Three unchanged runner calls: env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVAC_OPTIONS LC_ALL=C PATH=/tmp/q23/bin:$PATH Q23_LOCALE_FLAGS="$flags" bash runner/verify.sh. Wrapper java exec absolute actual binary with -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 and flags empty/default, -Duser.language=en -Duser.country=US, -Duser.language=tr -Duser.country=TR. Each exit0/stderr0, 106-byte one-line marker SHA256 a78536e1e079a9de6414457fae8a6581a29f10ccd90955e1ccb6ce553d18a57f. Separate Props compiled strict and run under same wrapper, actual en_US:en:US:UTF-8:UTF-8:UTF-8 twice and tr_TR:tr:TR:UTF-8:UTF-8:UTF-8 (Locale/language/country/file.encoding/stdout.encoding/defaultCharset); no override default language/country, not native locales. Separate direct replay 6 extra JVMs with same wrapper and flags, all exit0/stderr0 and cmp0. Runner internal one javac, two JVMs, stderr/exit, two diffs, counts/actual and fixture SHA; no internal Werror, compiler stdout or environment measurement. Mutation in separate copy RG33 change lookahead digit count2→3, runner exit1 diff true→false, original inventory unchanged; UT later comparison not reached.

## Exact fences
Local 37 bodies manually reconstructed, final LF and FNV1a32 UTF16 compared to pinned articles. [Manifest](Q23-A23-code.tsv) exact Git ea29333a529f67064424b8b0ffb5894c9189cb86, SHA256 fbdef1674be137eb2593bb1959ffaf3cb2451ee1779223950ab3534401c629e5. Each separate R01–R18/U01–U19 class, all imports lifted, common util/regex imports; one javac --release21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d fences with all37 source files, exit0 stdout/stderr0; 37 separate java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp fences Rxx/Uxx, all exit0/stderr0 and full expected stdout compared. Manifest separates lines by semicolon. U07/U08 add prior local record User(String name,int rank); six supplemental observations U07 nullable name comparison; U08 first/second sort and safe null order; U13 code/insertion/hit; U15 view/copy and deliberate ASE; U16 sizes/reference identities; U19 comparator signs. U08 first print inserted immediately after first sort, before original second sort, otherwise body preserved. No assertion that all inline snippets standalone.

## Independent Q23
[Source](Q23-A23-positive-source.md), exact Java Git c8e7c93275c16650a50726b86b5e9649421decee SHA256 0b30f3a9e382dc36cf79a1412b41118a4bf13b06460f9217e1d53a02512a837a, 56LF/18887 bytes. javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d out Q23.java; java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp out Q23. Both exit0, compiler stdout/stderr0, JVM stderr0; actual stdout 4LF/124B SHA256 5676f3a0e1cf9f1b1a7ea0fa308961f83eaf2f3ca9c024796386f9ce2121dea4:
~~~text
REGEX checks=124 exceptions=23
setAll observed=[67, 0, 0] (not contractual state)
UTIL checks=58 exceptions=30
total=182:53
~~~
Counts are ok/eq/array-helper calls and exact-class exception helper calls, not independent test count; compound predicates not counted separately. Exception caught helper returns Throwable or null, exact verifies outside catch. Additional checks for identity of FAIL outside catch. Q23 source contains all independent mechanisms, including exact conditional matched/no-match error matrix, usePattern group null before subsequent search, namedGroups immutability, saved results, line terminators (CRLF contrasted with DOTALL a.*b; not all line-terminator behavior exhaustively tested), UCC, splitWithDelimiters and grapheme contrasts, comparator law counterexamples, selected-null fallback, int/long overflow, stable distinct ties, NaN payload signed zeros, mutable arrays/view/snapshot, exact range exceptions, legal parallelPrefix and small parallelSort, setAll thrown FAIL identity. No performance/parallelism claim. Observed exceptional state only, not a normative guarantee. No invalid comparator passed to sort, no invalid associative prefix execution.

## Negatives
[Manifest](Q23-A23-negatives.tsv) exact Git 3c10234fa4298a9aff0e1038f0ef7bae02cb9b10 SHA256 6466b458f56a75514eabd9760d717907d4554be3904ce7b21dca6dea7acd9f0f. Each independent source final LF in own fresh directory; javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d case case.java, no Werror. 14 exact G1 +5 adapted; 19/19 exit1/stdout0; 14/14 G1 and4/5 adapted primary predicted keys. NamedGroupNumber predicted prob.found.req vs actual cant.apply.symbols, overload rejects long; exact semantic reason confirmed. Actual keys tracked, full raw stderr temporary only. BareNull.java: import java.util.List; class BareNull { public static void main(String[] args) {System.out.println(List.of(null));} }. Separate javac --release21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics -d out BareNull.java exit0, compiler.warn.inexact.non-varargs.call, then java -cp out BareNull exit1 with NPE in List.of, stdout0. Not negative compiler count.

Own initial source-upload script failed due to accidental interpolation of replacement strings in JS, before writes; subsequent transfer decoded local bytes, verified exact Git source SHA, and published source artifact. No source modifications. No local full Gradle/JUnit, alternate environment, actual ReDoS/parallel stress, full Unicode/CLDR/cyclic/deep graph/serialization or HTTP/GUI/anchor validation.
