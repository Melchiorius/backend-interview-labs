# C04c — exact local replay
Local /tmp/c04c-exact, Linux x86_64 Debian OpenJDK/javac21.0.12.1 build21.0.12.1+1-1-deb13u1-Debian. LC_ALL=C, unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS. Five files copied by here-doc from frozen connector content, then git hash-object/size/mode checked (C04c-practice.tsv); README connector only. chmod755 verify.sh. Actual commands (negative status captured independently):
~~~sh
bash -n verify.sh
./verify.sh > replay/verify.out 2> replay/verify.err
mkdir -p replay/{positive,N01,N02}
javac --release 21 -encoding UTF-8 -Xlint:all -Werror -d replay/positive src/SequentialIteratorProbe.java > replay/compile.out 2> replay/compile.err
java -cp replay/positive SequentialIteratorProbe > replay/actual.stdout 2> replay/actual.err
diff -u expected.stdout replay/actual.stdout
cmp expected.stdout replay/actual.stdout
java src/SequentialIteratorProbe.java > replay/source.stdout 2> replay/source.err
cmp expected.stdout replay/source.stdout
for c in N01 N02; do
  s=0
  javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d replay/$c negative/$c.java > replay/$c.log 2>&1 || s=$?
  test "$s" = 1
done
~~~
All positive commands exit0. compile.out/err, actual.err, source.err, verify.err all0 bytes. Exact verify.out (7 lines,427 bytes):
~~~text
N01.java:5:26: compiler.err.foreach.not.applicable.to.type: java.util.HashMap<java.lang.String,java.lang.Integer>, (compiler.misc.type.req.array.or.iterable)
1 error
N01 exit=1
N02.java:4:51: compiler.err.cant.resolve.location.args: kindname.method, get, , int, (compiler.misc.location: kindname.class, java.util.ArrayDeque<java.lang.Integer>, null)
1 error
N02 exit=1
PASS: 52 stdout lines, 2 isolated compiler-negative cases
~~~
Direct separate negative compiles reproduce same diagnostic and '1 error', exit1 each; N01.log 2 lines166 bytes, N02.log 2 lines181 bytes. No positive output directory on negative classpath. Actual stdout and normal source-launcher stdout 52 LF lines1562 bytes, cmp/diff exact, empty diff. Archived C04c-actual.stdout is frozen fixture copied in connector after verifying actual local equality.
Actual SHA256:
- expected.stdout, replay/actual.stdout, replay/source.stdout: 4f41b20b30dfbb10f62a70fcc459e54bd85641699dd12422088c2f1d48350326
- replay/verify.out: 6bb8422c71cccb586f4ca7c3b2eef28f5f7ed513431a06a32701448740cebaaa
- replay/N01.log: 73deabefd3a8568ddcba700fb54af11d90ad7b801c2f5be34c1efcd6678f9c18
- replay/N02.log: c1429c27688dc5784bac43633ed1a3679cc6eabaade550544d56e909d518af9e
No whole repository clone or local Gradle/JUnit, no actual concurrent updates or performance claims.
