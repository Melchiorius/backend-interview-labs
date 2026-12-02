# C08a — adapted decision/contract probe

Actual OpenJDK Runtime Environment build 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1, Linux. /tmp/c08a/C08a.java outside repo. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JDK_JAVAC_OPTIONS.
```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror C08a.java >compile.out 2>compile.err
timeout 20 java C08a >actual.stdout 2>run.err
wc -l -c C08a.java actual.stdout compile.out compile.err run.err
sha256sum C08a.java actual.stdout
git hash-object C08a.java actual.stdout
```
Actual compile=0, run=0; 49 lines/945 bytes; compile.out/compile.err/run.err all0 bytes. Source23 lines/4850 bytes SHA256 f944a6ea73febaed8b0be99eb21f6b9d2c51870d0f9be69d7b75456e56749641 Git blob2b22914e8d2f5771ff6c9506044918730f5e0ebf. stdout SHA256 a68a176ffeb2df4391c8670458a00336e21450ce8c59068014910d1bc77b713b Git blobd0f7bbc6f87ddd0097b3bd02be222e3d3ddb442f.
```text
decimal-equals=false
decimal-compare=0
hash-set-size=2
tree-set-size=1
ensure-size=0
ensure-get=IndexOutOfBoundsException
indexed-sum=2278
iterated-sum=2278
array-index=34
cursor-add=670
cursor-next=34
indexed-add=671
deque-first=2
deque-last=1
deque-middle=67
deque-null=NullPointerException
collision-size=67
collision-hit=34
collision-miss=null
collision-miss-equals-observed=68
floor=67
exact-miss=null
range=[10, 67]
fifo-first=67
priority-first=1
priority-duplicate=1
priority-last=67
priority-empty=null
priority-remove-empty=NoSuchElementException
explicit-tie=1
heap-growth-drained=0
factory-empty=0
factory-size=67
linked-map-insertion=[b, a]
linked-map-position=[a, b]
linked-set-ordinary=[b, a]
linked-set-position=[a, b]
capacity-observed=1
first-offer=true
later-offer=false
capacity-now=0
boxed-value=67
boxed-null=null
intermediate-total=66
final-total=67
snapshot-payload=1
snapshot-no-new=false
current-size=2
wrapper-total=67
```
Own Objects.equals assertion, exception type helper. BigDecimal 1.0/1.00, HashSet vs TreeSet. AL.ensureCapacity67 empty/get exception, add1..67; LL indexed sum and for-each, cursor listIterator(33).add(670) next34, indexed add671. AD ends; CountingKey final int id, constant hash67, equals increments static counter, non-Comparable, HM initial128 inserts67, verify hit34 and absent-1; print count68 not assert exact. TM tariff floor70 and range vs HM exact miss. FIFO/PQ duplicate1 and tie comparator Job(priority,arrival), PQ initial1 inserts descending67..1 and asserts all polls ascending. Factory map expected67 empty then size67. LinkedHashMap ordinary replacement keeps b,a, putLast moves b; LinkedHashSet repeated add then addLast similarly. ABQ capacity1 sequential reservation counterexample. int[] vs boxed List<Integer> and null. CHM sequential debit/credit trace, COW old iterator reference sees field mutation but not new element, wrapper synchronized compound total. No threads created; not proof of concurrent execution, allocation/layout, cache/GC, exact treeification or time complexity, measured speed, JMH, exact C4 runner, local compiler-negative, clean clone or Gradle/JUnit/GUI/HTTP/anchor. 49 lines include diagnostic observed equals count, not 49 JUnit tests. Full temporary source not archived.
