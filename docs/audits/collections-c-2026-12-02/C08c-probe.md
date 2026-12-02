# C08c — adapted semantic workload probe

Actual Linux x86_64 Debian13 (trixie), OpenJDK Runtime Environment build 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. /tmp/c08c/C08c.java outside repository. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JDK_JAVAC_OPTIONS for javac; runtime unset first three. Actual strict compile exit0 and JVM exit0.
```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror C08c.java >compile.out 2>compile.err
timeout 20 java C08c >actual.stdout 2>run.err
wc -l -c C08c.java actual.stdout compile.out compile.err run.err
sha256sum C08c.java actual.stdout
git hash-object C08c.java actual.stdout
```
Source60 lines/2713 bytes SHA256 d91a14be3fec9e3fea0190153b3362a7f5b839ec39ae80b124bb1f762571a87d Git blob4640b9ed68f9bbb40a125f08c9a5c8da5cae9462. Actual stdout42 lines/1074 bytes SHA256 60645da8b911636e70de9afa07bfbfe4983eb430c0333c2e6ae0cd17be07393a Git blob9e8552b7157d8a150b1cb0914bfa494efbd5ed15. Compile stdout/stderr and JVM stderr all0 bytes.
```text
array67-first=1
array67-last=0
array67-distinct=67
array67-sum=2211
linked67-first=1
linked67-last=0
linked67-distinct=67
linked67-sum=2211
array10000-first=1
array10000-last=0
array10000-distinct=10000
array10000-sum=49995000
linked10000-first=1
linked10000-last=0
linked10000-distinct=10000
linked10000-sum=49995000
distinct-hash-size=67
distinct-hash-same-mappings=true
distinct-hash-hits=5
distinct-hash-misses=2
distinct-hash-sum=103
distinct-hash-equals-observed=5
distinct-hash-tree-equivalent-1=1
distinct-hash-tree-equivalent-1=1
distinct-hash-tree-equivalent-1=1
distinct-hash-tree-equivalent-34=34
distinct-hash-tree-equivalent-66=66
distinct-hash-tree-equivalent-67=null
distinct-hash-tree-equivalent-67=null
colliding-size=67
colliding-same-mappings=true
colliding-hits=5
colliding-misses=2
colliding-sum=103
colliding-equals-observed=253
colliding-tree-equivalent-1=1
colliding-tree-equivalent-1=1
colliding-tree-equivalent-1=1
colliding-tree-equivalent-34=34
colliding-tree-equivalent-66=66
colliding-tree-equivalent-67=null
colliding-tree-equivalent-67=null
```
Reproduction outline: own Objects.equals checks throw AssertionError independently of -ea. Four plain list loops initialize indices 0..n-1 for ArrayList/LinkedList at n67/10000; index initially0 then (index+1)%n; unbox value, accumulate sum, visited set, assert first1, last0, n distinct and formula sum. This is semantic simulation, not annotated IndexedRead compilation or benchmark; extra visited-set work not proposed measured path. record Key(int id,boolean collide), equals increments static counter and compares both fields, hashCode returns collide?67:id, non-Comparable, comparator compares id then collide for TreeMap. Each policy separately creates HashMap initial128 and TreeMap, inserts67 logical IDs (0..66), same mapping per policy; query trace [1,1,1,34,66,67,67] using new keys; reset static counter just before trace; check hits5/misses2/sum103, print observed equals count, no assert exact or comparison of speed; independently compare each lookup with TreeMap. Keys differ in policy flag across scenarios, not falsely same Java identity/equality across maps; same logical IDs and trace. No threads, actual bin shape/GC/cache/latency, DCE or constant folding proof, JMH annotations/harness, stress, local negative, exact C4 runner, clean clone/Gradle/JUnit/GUI/HTTP-anchor. Full temp source not archived. 42 observations include two diagnostic count values, not 42 JUnit tests.
