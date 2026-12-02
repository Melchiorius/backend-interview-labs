# C07b — adapted local probe

Actual Linux x86_64 Debian OpenJDK Runtime Environment build 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. /tmp/c07b/C07b.java, no repository source modification. Initial strict compile exit1 due to `[serial] non-transient instance field of a serializable class declared with a non-serializable type` (instrumentation subclass HashMap monitor); fixed only own field to transient. Final run with LC_ALL=C, Java env option overrides unset:
```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror C07b.java >compile.out 2>compile.err
timeout 30 java C07b >actual.stdout 2>run.err
wc -l -c actual.stdout compile.out compile.err run.err
sha256sum C07b.java actual.stdout
```
Final combined status0 (compile and JVM succeeded), stdout37 lines/948 bytes, compile.out/compile.err/run.err all0 bytes. Source SHA256 180ece04b87915f25a5b2acd914f1a53918373cb2d31c54448442b13b2bd81b0; stdout SHA256 3af8af58e9b898f48160a3d13069ad899d5036bb04738f2270fd656f84191324.
```text
intermediate-total=66
final-total=67
single-state-total=67
empty-observed=true
empty-not-reserved=false
size-stable=1
contains-stable=true
plain-view-add=UnsupportedOperationException
mapped-add=true
mapped-value=67
mapped-existing-add=false
mapped-existing-value=1
mapped-null=NullPointerException
view-remove=true
view-removal-backed=false
map-write-backed=true
chm-traversal-observed=[a, c, d]
chm-current-keys=[c, d]
cow-old=[a67, b]
cow-current=[a67, d, c]
cow-same-element=true
cow-remove=UnsupportedOperationException
cow-set=UnsupportedOperationException
cow-add=UnsupportedOperationException
cow-no-op-addIfAbsent=false
cow-no-op-remove=false
cow-same-set=true
wrapper-method-monitor=0
wrapper-compound-total=2000
wrapper-traversal=[x]
wrapper-stream=2000
view-monitor-is-map-monitor=false
backing-monitor-is-map-monitor=false
map-published-fields=67:ready
map-same-reference=true
queue-published-fields=67:ready
queue-same-reference=true
```
Outline: explicit Objects.equals check (not -ea) and exception helper. Sequential map A67/B0 compute debit/merge credit, intermediate66 and final67; single record Balances(67,0) compute both, one get total67. Empty map observation then insert67, stable contains/size. CHM keySet backed tests plain add UOE, mapped view adds b67 but existing a1 unchanged, null mapped value NPE, removal reflected and map put visible. Iterator created with a,c, then same thread put d/remove a, print TreeSet of observed keys only; stable current keys checked. COW StringBuilder a,b old iterator and ListIterator, add c/set index1 d, append67 to a, old/current strings, identity and all three unsupported mutators; no-op returns, no array reflection. 
Actual executor fixed two threads. CheckedMap extends HashMap<String,Integer>, serialVersionUID and transient Object monitor; overrides get and put to assert Thread.holdsLock(monitor), assigned wrapper before tasks submitted. Wrapper initial x0, two tasks each1000 increments synchronized(m), Future.get 5s each, final2000; sequential traversal/stream under same monitor, separately holdsLock false for backing/view monitors without unsafe access. 
Payload plain fields int n and String text, constructed and assigned67/ready inside writer task. Map reader loops get with 5s monotonic timeout and Thread.onSpinWait; reader checks fields immediately upon non-null before returning; writer task put and returns reference; main gets both within6s each after submission; no writer→reader join/latch before get. Queue ArrayBlockingQueue capacity1, consumer poll(5s) and check fields before return, producer creates/initializes payload and offer(5s), both futures collected with6s deadlines and identity checked. Executor shutdownNow/awaitTermination(5s) in finally, outer timeout30s, normal completion. No later unsynchronized payload writes, no actual blocking schedule guaranteed, no actual weak-iterator race, no stress or JMM proof. Full temp source not archived, transcript/digests retained; 37 observations not 37 JUnit tests. No clean clone/local Gradle/JUnit, local compiler-negative, exact shared runner, allocations/benchmark/private layout or GUI/HTTP/anchor.
