# C07d — adapted local probe

Actual Linux x86_64 Debian OpenJDK Runtime Environment build 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. /tmp/c07d/C07d.java, outside repository. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JDK_JAVAC_OPTIONS.
```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror C07d.java >compile.out 2>compile.err
timeout 25 java C07d >actual.stdout 2>run.err
wc -l -c C07d.java actual.stdout compile.out compile.err run.err
sha256sum C07d.java actual.stdout
git hash-object C07d.java actual.stdout
```
Actual compile=0, run=0; 41 lines/963 bytes; compile.out/compile.err/run.err all0 bytes. Source 77 lines/5121 bytes SHA256 4e66ffaf704deb94ab45c66ecb2cf177c058f3134d930b8c312c040308af36e6 Git blob c6a050ae77eea6a3a67ed7441ec0525878e36c47. stdout SHA256 9a8d351406cce7b3081551659b61986bd9f42c789a780089f0d1d93b1cedb19a Git blob dcd0aa548bbe2c69aa3432b4f8c77daa223e6716.
```text
empty-object-reduce=null
empty-search=null
empty-int-min=2147483647
sum-seq=70
filtered-seq=69
all-filtered-seq=null
min-seq=1
search-valid-seq=true
search-miss-seq=null
foreach-seq=[a, b, c]
sum-split=70
filtered-split=69
all-filtered-split=null
min-split=1
search-valid-split=true
search-miss-split=null
foreach-split=[a, b, c]
bulk-entry-setValue=UnsupportedOperationException
collision-replace=17
collision-read=67
collision-remove=67
collision-size=31
growth-stable-size=4096
skip-map-keys=[1, 5, 67]
skip-map-floor=5
skip-map-ceiling=67
skip-range-backed=d
skip-range-outside=IllegalArgumentException
skip-entry-snapshot=a
skip-entry-setValue=UnsupportedOperationException
skip-map-null=NullPointerException
skip-set-order=[1, 5, 67]
skip-set-neighbor=5
skip-set-duplicate=false
skip-set-range-add=true
skip-set-backed=true
skip-set-null=NullPointerException
adder-after-completion=2000
detached-old-adder=2001
detached-map-missing=null
replacement-adder=1
```
Reproduction outline: own Objects.equals checks independent of -ea and exception helper. Empty CHM reference reduce/search and primitive min with MAX_VALUE identity. Populate a1/b67/c2; thresholds Long.MAX_VALUE and1, reduceValues(Integer::sum), transformed v>1?v:null, all-filtered null, primitive min, search valid set {67,2} or miss, forEach accumulates keys into concurrent set and rejects duplicate visits on stable map; checks Set equality only, printed encounter order not guaranteed. bulk forEachEntry sequential setValue expects UOE. Record Key(int id) constant hashCode67, CHM initial128, insert32 keys, replace/read/remove id17, size31. Separate CHM initial1, sequentially insert4096 keys and verify each by get, size4096; no actual capacity or tree topology asserted.
CSLM integer→string 67c/1a/5b, sorted keys/neighbor, [1,67) backed range put2d and out-of-range67 IAE, firstEntry snapshot a then map replace1 new, setValue UOE, null value NPE. CSLSet [67,1,5,5], order/neighbor/duplicate, backed subset add2 and contains2, null NPE. Frequency map actual fixed two-thread pool, CountDownLatch start (3s timeout), each task loops1000 computeIfAbsent("x",k->new LongAdder()).increment(); both Future.get(5s), after completion check2000; finally shutdownNow and awaitTermination(3s) or fail; outer timeout25s. Sequential saved old adder remove mapping/increment old, assert2001 and absent map, new counter increments1. No guaranteed overlapping updates, no concurrent bulk update, private stripe/bin measurement, actual contention, stress, benchmark, local compiler-negative, exact shared runner, Gradle/JUnit, clean clone or GUI/HTTP/anchor. Full temporary source not archived; 41 observations not 41 JUnit tests.
