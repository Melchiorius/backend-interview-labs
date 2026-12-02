# C06b — adapted local probe, final run

Actual Linux x86_64 Debian 13, OpenJDK/javac 21.0.12.1. /tmp/c06b/C06b.java; no repository source modification. Java option overrides unset, LC_ALL=C.
```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror C06b.java >compile.out 2>compile.err
java C06b >actual.stdout 2>run.err
wc -l -c actual.stdout compile.out compile.err run.err
sha256sum C06b.java actual.stdout
```
Final compile=0/run=0, 39 lines/803 bytes; compile.out/compile.err/run.err all0 bytes. Source SHA256 a8a838136de6fae937cd0eeb663e7ccc4192e66bd8d31f84b3717a514f123ee4; stdout SHA256 2db7b74a6f6830323dc1d80d5641a7c778bd036b543b102f4667908beeb7d217. Earlier exploratory run also succeeded with exception at second comparison and 7 elements; final strengthened scenario exception at third comparison and 15 elements. Only final run counted.
```text
top-example=[67, 5]
top-repeat=[67, 67]
top-empty=[]
top-zero=[]
top-negative-k=[]
top-oversize=[67, 1, -5]
top-extremes=[2147483647]
top-reference-cases=940
equal-distinct=true
remove-equal=true
equal-removal-observed-a=0,b=1
repeat-removal=true
repeat-remaining=1
unique-remove=true
unique-absent=0
unique-new-head=true
missing-remove=false
rebuilt-size=4
rebuilt-a=1
rebuilt-b=2
rebuilt-c=1
rebuilt-order=[0, 0, 3, 5]
invalid-key-peek-observed=2
invalid-comparator-peek-observed=1
cycle-01=-1
cycle-12=-1
cycle-20=-1
compare-exception-identity=true
failed-offer-size-observed=15
failed-offer-array-observed=[1, 2, 3, 4, 5, 6, 7, 4, 9, 10, 11, 12, 13, 14, 15]
pq-duplicates=3
tree-unique=2
tree-neighbor=67
pbq-offer1=true
pbq-offer2=true
pbq-capacity=2147483647
pbq-take=2
pbq-poll=67
pbq-empty=null
```
Reproduction outline: explicit assertion helper Objects.equals, no -ea dependency. topK method text L106–119 unchanged except enclosing class/imports. Named inputs [1,67,5,2]/2, [67,1,67,67,2]/2, empty/3, [1,67]/0 and -1, [1,67,-5]/10, [MIN,MAX,0]/1. Random(67), n=0..39 and k=-1..n+2, new array r.ints(n,-8,9).toArray for each pair, independent Arrays.stream(a).boxed().sorted(reverseOrder()).limit(max(0,k)).toList reference, 940 pairs. Task final id, mutable priority, equals/hashCode by id; compare by priority. Distinct equals pair id1 priorities1 and67 plus id2 priority5, remove(b), print observed identity counts and assert their sum1. Repeated b twice plus c, remove once assert one remains. Unique b remove true/absent then set priority1, reinsert and check head identity, missing remove false. Rebuild from shallow saved list [a,b,b,c], remove all by identity from reconstructed list, clear old queue, set b.priority=0, new queue same comparator with others and same target occurrence count, assert counts and drained priorities. Two deliberately invalid states (mutable priority and external reverse flag) printed only; old queues discarded. Cyclic comparator on {0,1,2} sign checks only. Injected comparator throws same IllegalStateException on third compare with a==0 during offer(0) into 1..15; catch and assert identity, print size and toArray only; discard, no portable postfailure guarantee. PQ/TreeSet duplicate contrast and neighbor; PBQ capacity1 offer twice, remainingCapacity, sequential take and poll, no actual blocking. Full temporary source not archived; hashes and transcript are actual local observations, not exact shipped practice or JUnit. No local compiler-negative, clean clone, Gradle, stress, private layout or benchmark. 39 stdout observations not 39 tests; 940 internal reference comparisons are bounded generated cases.
