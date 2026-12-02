# Q22 execution evidence (04)
OpenJDK 21.0.12.1 Debian build 21.0.12.1+1-1-deb13u1-Debian, javac --release 21; temporary /tmp/q22. Previous interrupted attempt not counted; repeat from fresh files. No clone. 

## Exact runner replay
Source bytes manually reconstructed from frozen connector content; both Git blob hashes match original, verify.sh Git SHA also exact. First strict compile on both sources: javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d classes runner/src/*.java; exit0 stdout/stderr0. Initial two JVM exit0 stderr0. Actual outputs independently matched **both pre-existing expected Git blob hashes and published G1 SHA256**, then copied identical bytes into local fixture files (not invented/rebaselined fixtures). G1 source/fixtures in plan L142–195/L242–320/L200–232/L325–362 match source with only Theory comments stripped and fixtures byte-for-byte, checked via connector.
| Input | Git SHA | mode |
|---|---|---|
| NumbersProbe.java | f5ca274514476578157a3d3f8a82770ee4e90c4f |644|
| DateTimeProbe.java | c211bab9904c19067bcf4e2bdd25afdcdd18629e |644|
| numbers.expected.stdout |22685c5d854ac04a751e0086e37354804e917f46|644|
| datetime.expected.stdout |1171ca945b922ab62729482725144383c1239c5f|644|
| verify.sh |3cc17166fe4bc6dbce724fe0cb842ac0336295f7|755|
Actual 33 LF/580B NM SHA256 9c9e8000292ee4face04197388feadb50ba8cdc1e7a9099c3b89ecbdd4b6ea83; DT38 LF/964B SHA256 71a4bb9934201ec65ba8e7d89658dd19a9b815d40a6c2218b6dd125d61b4d908. Three commands env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVAC_OPTIONS -u CLASSPATH LC_ALL=C TZ=Etc/UTC bash runner/verify.sh, same C/Pacific/Honolulu, C.utf8/Asia/Tokyo: exit0, all marker CHECK PASSED: Java 21 Numbers/DateTime; 1 clean javac, 2 JVM, 33+38=71 stdout lines, exact G1 SHA-256. Separate six java -cp classes launches (3 each, same LC_ALL/TZ, first three Java option variables unset) cmp0 against initial outputs. No effective locale inside runner measured. Native locale choices limited; not national locale test matrix. Actual runner checks warnings via stderr, exit, exact line count/full diff and both SHA256, not compiler stdout. Mutant separate tree fma last addend1.0→2.0, runner exit1 diff NM33=7.0→8.0; original five hashes/modes rechecked unchanged.
 
## Independent Q22.java
[Exact source](Q22-A22-positive-source.md), local git hash-object 0eabf9f74c9a42d4c4450734d0e32d37aefbe881, SHA256 9befbc68fd1804ddc636f54c78d1ad0446ce0d8ef8119281722343947ae5fedc; connector blob hash match before wrapped Markdown creation. javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics Q22.java && java Q22 | tee actual, no printed compiler/JVM diagnostic; actual output SHA256 c7535d6986b05df88c2cb7f5d944acc35feccce770d5a6f1f826c316cdef097b. Actual:
~~~text
NM checks=150 exact failures=26
Europe/Berlin tzdb=[2026b]
Asia/Tokyo tzdb=[2026b]
Australia/Lord_Howe tzdb=[2026b]
Pacific/Apia tzdb=[2026b]
America/Sao_Paulo tzdb=[2026b]
DT checks=80 exact failures=19
~~~
ok/eq throw on mismatch; fail checks exact class outside catch (cannot count swallowed assertion); 275 completed checks including 45 expected runtime exceptions. No time-based measurements. Source groups directly implement per-row evidence in verdicts. Additional exact observed cases: ordinary BigDecimal out-of-range conversion -> Long.MIN_VALUE (not falsely attributed to historical 02/03); all 12 table isSupported cells; actual parsed ZoneId precedence; quiet NaN float/double with records; finite tolerance normalized opposing MAX values; Clock tick negative/3ns/overflow; calendar start skipped date. 

## Fences and negatives
[Code](Q22-A22-code.tsv) gives exact pinned body L ranges, FNV1a32 over UTF16 with final LF (not cryptographic proof), checked on reconstructed original body and connector text. Wrapper import java.math.*; import java.util.*; import java.time.*; import java.time.format.*; import java.time.temporal.*; public class F{n} {public static void main(String[] args) { BODY }}; F2 appended System.out.println(bad+":"+alsoBad+":"+good+":"+checked); F14 prepended ZoneId berlin = ZoneId.of("Europe/Berlin");. No body edits; body hashes matched18/18. One javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics F1.java ... F18.java, compiler exit0/stdout/stderr0, 18 separate java -cp fences F{n} exit0/stderr0, exact predicted stdout strings (semicolon-delimited lines in manifest). Not claim all inline examples as independent units. 
13 isolated negative source files in manifest, fresh dirs, javac --release 21 -encoding UTF-8 -XDrawDiagnostics filename, all exit1/stdout0, actual primary key and stderr SHA256, exact predicted keys all13 (8 exact G1+5 adapted). Negative artifact Git blob509c968d945e2127fc19ca9fc5016221233fb7e4 confirmed against local. Separate Warning.java body strictfp class Warning {} + LF, javac --release 21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics Warning.java (no Werror), exit0, stderr Warning.java:1:10: compiler.warn.strictfp / 1 warning, not negative. 
