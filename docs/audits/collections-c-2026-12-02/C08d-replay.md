# C08d exact replay evidence

Local path /tmp/c08d-exact, outside repo. Linux x86_64 Debian GNU/Linux13 trixie, OpenJDK Runtime Environment build21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. Five execution input files transcribed from frozen connector content and checked against actual Git tree hashes, size and mode before execution; all exact. README connector only, no local hash claim. Source12108 bytes/210 lines, SHA256 6fbe657576b18071c24dd2c0570a109361dcff8ca24af9f9020ff34ba24afaa7; runner1091/27 SHA256 de40577e3344695c38682a2890e37d975363e6c4f2589847c322f2b854d60c5b; N01 264/9 SHA256 1b194b8ab580e8c6ba08dbecb7e1dc2b52813f7d7f35fa548419b62a82f9114c; N02 268/9 SHA256 e0c617f32ffb634c41489a21cb7ea416658eb129f1d67c7f38cce47538d583c5; fixture2122/71 SHA256 315408ea696ce5f8bf2c0c48c10db4315662e76770ecd7cf42221195ea2b3022. Runner mode755, others644; [practice matrix](C08d-practice.tsv) actual Git blob IDs. 
Actual commands (in working directory):
~~~bash
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JDK_JAVAC_OPTIONS
mkdir -p evidence/{strict,N01,N02}
sha256sum src/*.java verify.sh negative/*.java expected.stdout > evidence/before.sha256
bash -n verify.sh
timeout 60 ./verify.sh >evidence/runner.stdout 2>evidence/runner.stderr
javac --release 21 -encoding UTF-8 -XDrawDiagnostics -Xlint:all -Werror -d evidence/strict src/ConcurrentCollectionsProbe.java >evidence/compile.stdout 2>evidence/compile.stderr
timeout 30 java -cp evidence/strict ConcurrentCollectionsProbe >evidence/actual.stdout 2>evidence/jvm.stderr
diff -u expected.stdout evidence/actual.stdout >evidence/diff.stdout
cmp expected.stdout evidence/actual.stdout
timeout 30 java src/ConcurrentCollectionsProbe.java >evidence/launcher.stdout 2>evidence/launcher.stderr
cmp expected.stdout evidence/launcher.stdout
for n in N01 N02; do
  rc=0
  javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d evidence/$n negative/$n.java >evidence/$n.log 2>&1 || rc=$?
  test "$rc" = 1
  test -z "$(find evidence/$n -type f)"
done
grep -F 'compiler.err.cant.resolve.location.args' evidence/N01.log
grep -F 'compiler.err.unreported.exception.need.to.catch.or.throw' evidence/N02.log
sha256sum -c evidence/before.sha256
~~~
Actual all positive commands exit0, isolated negative compilers exit1, no output classes in either negative directory. Strict output classes ConcurrentCollectionsProbe.class and ConcurrentCollectionsProbe$CheckedAction.class. Post-run all5 SHA256 OK; rechecked git hash-object, bytes, lines and mode exactly same. Actual runner stdout7 lines370 bytes SHA256 0323b1aef9dfb55012f93e3adb6922a66ae3521b7afec1a4c96d072b06ff823b:
~~~text
N01.java:7:10: compiler.err.cant.resolve.location.args: kindname.method, put, , int, (compiler.misc.location.1: kindname.variable, q, java.util.Queue<java.lang.Integer>)
1 error
N01 exit=1
N02.java:7:22: compiler.err.unreported.exception.need.to.catch.or.throw: java.lang.InterruptedException
1 error
N02 exit=1
PASS: 71 stdout lines, 2 isolated compiler-negative cases
~~~
Separate N01 log SHA256 fa688eebd58c176665773d4b939174f4da9b244f61b760aa7a619a04a654637f and N02 log SHA256 da05da09911bd1f2d9a370f2a92f6e6c8a3f51f420277d3d56ec6eb117a7457a contain same respective two lines. Actual separate JVM and source launcher outputs both71 lines2122 bytes SHA256315408ea696ce5f8bf2c0c48c10db4315662e76770ecd7cf42221195ea2b3022, exact cmp/diff with fixture, actual Git hash-object 812ab3fa9ee69c69ac3e12d59f4d6df1114cb842. [Archived stdout](C08d-actual.stdout) populated from connector fixture after actual local byte comparison and Git blob equality, not direct upload of local process file; readback must match same Git blob. Actual L54 increments2000, L62–71 all N8 true. Compile stdout/stderr, JVM/launcher stderr, runner stderr, diff stdout all0 bytes. No local clean clone, Gradle/JUnit, actual blocked-worker interruption, profiling or stress/JMH; C07e and C07c separate probes not part of this exact output. No run count inflated into JUnit tests.
