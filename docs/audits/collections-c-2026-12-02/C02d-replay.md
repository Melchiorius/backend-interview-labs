# C02d exact local replay — provenance and transcript
Local temp /tmp/c02d.mElmdS; Linux x86_64, Debian OpenJDK Runtime Environment 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1, LC_ALL=C, unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS. Five files copied from frozen connector text by manual here-docs, then verified with git hash-object and byte sizes (see practice.tsv) before execution. README read-only connector. verify.sh chmod755 to match frozen executable mode. No local repo clone.

~~~sh
bash -n verify.sh
bash verify.sh > verify.out 2> verify.err
mkdir -p replay/positive
javac --release 21 -encoding UTF-8 -Xlint:all -Werror -d replay/positive src/ContractsHashProbe.java > replay/compile.out 2> replay/compile.err
java -cp replay/positive ContractsHashProbe > replay/actual.stdout 2> replay/actual.err
diff -u expected.stdout replay/actual.stdout
cmp expected.stdout replay/actual.stdout
# For each N01, N02, separate directory and actual compiler exit captured:
mkdir -p replay/N01 replay/N02
javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d replay/N01 negative/N01.java > replay/N01.log 2>&1
javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d replay/N02 negative/N02.java > replay/N02.log 2>&1
java src/ContractsHashProbe.java --observe-collisions > replay/collisions.stdout 2> replay/collisions.err
java -cp replay/positive ContractsHashProbe --observe-collisions > replay/collisions.compiled.stdout 2> replay/collisions.compiled.err
cmp replay/collisions.stdout replay/collisions.compiled.stdout
java src/ContractsHashProbe.java > replay/source.stdout 2> replay/source.err
cmp expected.stdout replay/source.stdout
~~~
Both negative commands exit1 (in actual shell status captured via || status=$?; above commands shown independently, not intended as set -e script). All other commands exit0. verify.err, compile.out/err, actual.err, collisions.err/compiled.err, source.err all 0 bytes. Exact verify.out:
~~~text
N01.java:4:28: compiler.err.prob.found.req: (compiler.misc.inconvertible.types: java.util.HashMap<java.lang.String,java.lang.Integer>, java.util.Collection<java.lang.String>)
1 error
N01 exit=1
N02.java:5:28: compiler.err.prob.found.req: (compiler.misc.inconvertible.types: java.util.ArrayList<java.lang.String>, java.util.List<java.lang.Object>)
1 error
N02 exit=1
PASS: 71 stdout lines, 2 isolated compiler-negative cases
~~~
Separate direct N01/N02 logs reproduce exact diagnostic lines and '1 error', not just matching category. No shared positive classpath in negative compile. Actual stdout 71 LF lines,2324 bytes, cmp and diff empty/exit0. Archived C02d-actual.stdout from connector frozen identical fixture after actual local cmp verification. Source launcher normal also identical.
~~~text
same-hash n=16 absent equals calls=17
same-hash n=32 absent equals calls=33
same-hash n=67 absent equals calls=68
same-hash n=128 absent equals calls=129
~~~
Source and compiled opt-in match, 4 lines; observation not normative, not timing or direct private tree measurement.
Actual local SHA256:
- expected.stdout, replay/actual.stdout, replay/source.stdout: 3c41d19240711dcc895e14b3a9f3878c892296d3141b4b7e5929dab2364807cb
- replay/collisions.stdout: 46446519aec5925a273b4c545864f33a70629b407b06115b4cea27362e51111b
- verify.out: 4f99a5d68efae14d33389bc29316ef352488dd49cb1ade8a26ccd53aed70d3c8
- replay/N01.log: 242f93a989a0e288faa0a069b83fff182e16476e490d928d99e74fb94ef09f2a
- replay/N02.log: 6a3003db3b3d9707c8fe5aa5152e4f30698139d58c2065fb5187eb10789f97b9
