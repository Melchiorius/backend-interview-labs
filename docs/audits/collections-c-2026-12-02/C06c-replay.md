# C06c — exact C3 replay

Actual local Linux x86_64 Debian 13, OpenJDK Runtime Environment build 21.0.12.1+1-1-deb13u1-Debian, javac 21.0.12.1. Working directory /tmp/c06c-exact, outside repository. Five execution input files materialized from frozen BASE connector text and chmod755 verify.sh; before execution git hash-object/size/mode matched frozen Git tree and C00 inventory exactly 5/5, hashes repeated after execution unchanged. README read via connector only. Not a clean clone. 
Commands (actual run, separate empty output directories; no modification to runner):
```bash
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JDK_JAVAC_OPTIONS
export LC_ALL=C
bash -n verify.sh
./verify.sh > runner.out 2> runner.err
mkdir -p positive N01 N02
javac --release 21 -encoding UTF-8 -Xlint:all -Werror -d positive src/SortedHeapProbe.java > compile.out 2> compile.err
java -cp positive SortedHeapProbe > actual.stdout 2> run.err
diff -u expected.stdout actual.stdout
cmp expected.stdout actual.stdout
java src/SortedHeapProbe.java > launcher.stdout 2> launcher.err
cmp expected.stdout launcher.stdout
# For each case separately:
javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d N01 negative/N01.java > N01.log 2>&1
javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d N02 negative/N02.java > N02.log 2>&1
# Each negative status captured and verified equal to 1.
```
Actual runner output (verbatim):
```text
N01.java:4:50: compiler.err.cant.apply.symbols: kindname.method, put, java.lang.String,java.lang.String,{(compiler.misc.inapplicable.method: kindname.method, java.util.TreeMap, put(java.lang.Integer,java.lang.String), (compiler.misc.no.conforming.assignment.exists: (compiler.misc.inconvertible.types: java.lang.String, java.lang.Integer))),(compiler.misc.inapplicable.method: kindname.method, java.util.TreeMap, put(java.lang.Integer,java.lang.String,boolean), (compiler.misc.arg.length.mismatch))}
1 error
N01 exit=1
N02.java:4:48: compiler.err.cant.resolve.location.args: kindname.method, get, , int, (compiler.misc.location: kindname.class, java.util.TreeSet<java.lang.Integer>, null)
1 error
N02 exit=1
PASS: 51 stdout lines, 2 isolated compiler-negative cases
```
Actual separate negative compilations produced the same diagnostic text above (each 1 error, exit1); grep for precise String→Integer nested inconvertible types and missing get(int) reasons passed, no class files in either isolated directory. The broad shipped category check is not itself proof of exact reason, so separate reason check is recorded. Strict positive compile, JVM, both cmp and diff, launcher all exit0. bash -n exit0; runner.err, compile.out, compile.err, run.err, launcher.err all empty (0 bytes). 
Actual stdout and expected and launcher stdout: 51 lines, 1416 bytes; SHA256 8c2f19d50f3f6713142431b6bffb5664047a1aa27644a8da53dd6f28d3fc900c. All three byte-identical. [Archive](C06c-actual.stdout) populated from connector fixture after local independent byte equality (not direct runtime-byte upload), Git blob matches frozen fixture 8a92058216e12363b641fd37d511a5a341ad3fed. Source/negative/runner hashes in [matrix](C06c-practice.tsv). 
No local full Gradle/JUnit, clean clone, Windows/other JDK, concurrent scheduling, benchmark, GUI/HTTP/anchor check. R08 analytical in shipped runner; C05b/C06b own probes separate. No claim 51 JUnit tests, or all G1/inline code executed.
