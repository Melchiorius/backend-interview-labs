# C07e — adapted N8 helper probe

Actual Linux x86_64 Debian13 (trixie), OpenJDK Runtime Environment build 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. /tmp/c07e/N8Probe.java, outside repository. Frozen source L86–119 CheckedAction/runWithCleanup/captureFailure transcribed as L4–37 (connector text compared with transcribed local fragment: 34 lines/1485 ASCII chars exact text match). Own surrounding class/test harness, not full frozen source identity or shipped verify.sh replay. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JDK_JAVAC_OPTIONS.
```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror N8Probe.java >compile.out 2>compile.err
timeout 20 java N8Probe >actual.stdout 2>run.err
wc -l -c N8Probe.java actual.stdout compile.out compile.err run.err
sha256sum N8Probe.java actual.stdout
git hash-object N8Probe.java actual.stdout
```
Actual compile=0, run=0; 28 lines/892 bytes; compile.out/compile.err/run.err all0 bytes. Source108 lines/6722 bytes SHA256 f575684fdd05b8a41c2c6a8db7b84f08faf87ac0d7b1ec6639498910c2996e26 Git blob066e6266141405bd9d77643dba90ece90cc15653. stdout SHA256 f96bc894b9010fcbaa74699eed3421876b7efdbd3f199e5d5ebc95d377848970 Git blob656787870e2ec9686042e72f362bdcbbd7abf597.
```text
happy cleanup = true
primary only identity = true
secondary only identity = true
both primary identity = true
both secondary identity = true
original cause identity = true
primary IE identity = true
sole cleanup IE identity = true
injected sole IE no automatic flag = true
secondary IE preserves primary = true
secondary IE suppressed = true
secondary IE flag = true
Error primary identity = true
Error secondary suppressed = true
sole Error identity = true
same throwable identity = true
self suppression skipped = true
same IE identity = true
same IE suppression skipped = true
same IE flag restored = true
disabled primary identity = true
disabled suppression empty = true
disabled suppression still restores flag = true
actual Future failure type = true
actual Future cause identity = true
actual Future secondary identity = true
actual executor terminated = true
final flag clear = true
```
Reproduction outline: own boolean check throws AssertionError on false independently of -ea. Exact helper fragment uses stated checked types, RuntimeException/Error, primary and secondary identity guard and flag restoration. Work/cleanup lambdas synchronously inject fresh exceptions, successful cleanup sets boolean; ExecutionException(worker) with IllegalStateException cleanup preserves primary/cause/suppressed identities. Same injected InterruptedException as primary/sole cleanup is propagated; no automatic flag because merely throwing constructed IE is not a real interrupted wait. TimeoutException primary + IE cleanup preserves primary/suppressed and sets flag; finally clears intentional diagnostic flag. Two AssertionError objects test Error primary/secondary and sole cleanup, not real fatal VM error. Same RuntimeException object in both lambdas gives no self-suppressed entry; same IE object gives no self-suppressed entry and flag restored. NoSuppression extends RuntimeException (serialVersionUID=1L) uses super("primary",null,false,true); primary identity remains and suppressed empty with secondary IE, flag restored. Clear diagnostic flag in finally after each intentional restore. Actual newSingleThreadExecutor with daemon thread submits lambda throwing same worker IllegalStateException; get(3,SECONDS) inside helper, cleanup lambda intentionally throws a simulated IllegalStateException; result actual ExecutionException with same worker cause and simulated cleanup secondary. Separate finally shutdownNow/awaitTermination(3s) succeeds, isTerminated and clean flag checked. Outer timeout20s. No real awaitTermination interruption, no actual cleanup failure injected into pool itself, no complete runner or source hash equality claim, no stress or all interleavings. Full temp source not archived; 28 observations not 28 JUnit tests. 
