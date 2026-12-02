# C08b — adapted backpressure/decision/copy/metric probe

Actual Linux OpenJDK Runtime Environment build 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. /tmp/c08b/C08b.java outside repository. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JDK_JAVAC_OPTIONS for javac; same runtime options except JDK_JAVAC_OPTIONS irrelevant to java.
```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror C08b.java >compile.out 2>compile.err
timeout 20 java C08b >actual.stdout 2>run.err
wc -l -c C08b.java actual.stdout compile.out compile.err run.err
sha256sum C08b.java actual.stdout
git hash-object C08b.java actual.stdout
```
Actual compile=0, run=0; 51 lines/1128 bytes; compile.out/compile.err/run.err all0 bytes. Source25 lines/5247 bytes SHA256 e1516dadbb4bc178f41c9a89e15109d10ac817f436990115ae2e4c0d94d3ff58 Git blobbcf9728154e8356a0803c848f28a8959ea072586. stdout SHA256 178eb70a334a119c95e7165e516853a66e42376be985979b368c1d6df7d208b6 Git blob946dbc066424c0369ff1c165ddd13d4e4b24d42f.
```text
model-unbounded-after3=60
model-bounded-queued=150
model-bounded-rejected=10
model-bounded-served=200
model-bounded-conservation=360
offer-first=true
offer-full=false
timed-full=false
drop-policy-keeps=[67]
interrupt-cleared=false
interrupt-restored=true
queue-drain=67
rendezvous-capacity=0
rendezvous-no-partner=false
priority-no-bound=2147483647
priority-head=1
insertion-order=[a, b]
access-order=[b, a]
lru-keys=[a, c]
lru-evicted=false
set-repeat=false
set-order=[1, 67, 2]
set-position=[67, 2, 1]
identity-size=2
equals-size=1
enum-order=[NEW, DONE]
enum-null-value=true
enum-null-key=NullPointerException
enum-set-order=[NEW, DONE]
range-backed=c
range-parent-set=d
range-bound=IllegalArgumentException
shallow-copy-payload=a67
shallow-copyOf-payload=a67
sublist-backed=d
view-reflects=d
copyOf-old-ref=a67
live-size=3
snapshot-size=2
snapshot-unmodifiable=UnsupportedOperationException
copyOf-null=NullPointerException
cow-old-payload=a67
cow-old-second=b
cow-old-exhausted=false
cow-current-size=3
model-mean-a=100
model-mean-b=100
model-p99-a=100
model-p99-b=4951
model-throughput-ops-per-sec=100
model-request-ms=67
```
Reproduction outline: own Objects.equals equality helper and expected exact RuntimeException class, no reliance on -ea. Unbounded analytical integer loop 3 ticks arrival120 then service100; independent bounded model capacity150 initial0, serve min(queued,100) then admit min(120,150-queued) per tick, record drops/rejections and conservation360. Different event ordering, not measured or a controlled throughput comparison. ABQ capacity1 offer67 true, offer1 false, timed offer1/1ms false, content [67]; preinterrupt current thread then put1, catch IE and check cleared, restore, finally clear intentional flag; take67. SQ offer without partner false/capacity0; PBQ initial1 accepts67 and1, remaining MAX_VALUE/head1. No workers spawned, no claim of actual blocked thread or timed duration.
LinkedHashMap insertion a,b then get(a) unchanged, own Lru extends LinkedHashMap(accessOrder=true, initial4, LF.75f) with serialVersionUID and removeEldestEntry size>2; putAll(insertion), get(a), put(c), check [a,c] and absent b (label lru-evicted=false prints containsKey(b)). LinkedHashSet repeat1 then addLast1. Distinct new String("x") references identity map size2 vs equality set1, EnumMap DONE67/NEW null declaration order and null key NPE, EnumSet order. TreeMap [1,67) range put2c, parent replacement1d visible, boundary67 IAE. Source ArrayList of mutable builders a,b, obtain subList, unmodifiable live view, copyOf, mutable ArrayList copy, COW and iterator. Append67 to payload, shared old references, subList.set first d visible in parent/view, copyOf old a67; source.add e then check live/snapshot sizes; do not touch subList after outside structural change. copyOf mutator UOE and null NPE; cow.set first f and add g, old iterator a67/b/exhausted, current3. Synthetic arrays100 values: a all100, b98 ones+2 values4951, mean=sum/n exact100, nearest-rank ceil(.99*n)-1, p99 different. Throughput and latency arithmetic constants, not measurement. No deep-copy, GC, concurrent consistency, JMH, performance, exact C4 runner, negatives, clean clone/Gradle/JUnit/GUI/HTTP-anchor. 51 lines are observations, not 51 JUnit tests; full temporary source not archived.
