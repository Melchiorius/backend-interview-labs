# C06a — фактический локальный adapted probe

Linux Debian OpenJDK/javac 21.0.12.1. Temporary /tmp/c06a-pq/C06a.java, no repository modification. Own class with explicit eq/assertion helper (not Java assert flag), record Task, exception helper, drain helper. Five article fences adapted (natural/reverse, explicit tie order, remove overload, sorted copy, illustrative heap converted to values), supplemental isolated cases; not exact textual compilation of Markdown or shipped SortedHeapProbe.
Commands (LC_ALL=C; Java option overrides unset):
```bash
LC_ALL=C env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVAC_OPTIONS javac --release 21 -encoding UTF-8 -Xlint:all -Werror C06a.java >compile.out 2>compile.err
LC_ALL=C env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS java C06a >actual.stdout 2>run.err
wc -l -c actual.stdout compile.out compile.err run.err
sha256sum C06a.java actual.stdout
```
Actual compile=0, run=0, 48 lines/1084 bytes; compile.out/compile.err/run.err all 0 bytes. Source SHA256 e8fe3d976b7a9e45d600538542c8f28c8618402bb73cc0bd9c820b81da4beab0; stdout SHA256 ce0ece96fe7eb08c3ebab80eca63c6fc2ba626cc3632bd0326e829af956197bf. Source not archived, no claim of exact future replay from outline.
```text
head=2
size=3
natural-poll=[2, 5, 67]
max-head=67
tie-size=3
tie-compare=0
tie-equals=false
tie-contains-absent=false
tie-remove-absent=false
tie-remove-one=true
tie-multiplicity=1
tie-other=true
explicit-order=first
overflow-sign-1=-1
overflow-sign-2=-1
safe-sign=1
empty-poll=null
empty-peek=null
empty-remove=NoSuchElementException
empty-element=NoSuchElementException
offer=true
add=true
element=2
element-size=2
null-natural=NullPointerException
null-comparator=NullPointerException
typed-noncomparable=ClassCastException
mixed-natural=ClassCastException
mixed-custom=1
remove-object=true
remove-head=2
poll-duplicate=2
remaining=5
sorted-copy=[67, 5, 2]
copy-source-size=3
copy-source-drain=[67, 5, 2]
iterator-observed=[2, 5, 67, 8]
spliterator-observed=[2, 5, 67, 8]
array-sorted=[2, 5, 8, 67]
heap-drain=[2, 5, 8, 67]
iterator-size=6
iterator-removed=false
iterator-double-remove=IllegalStateException
observed-same-thread-cme=ConcurrentModificationException
heapify-drain-equal=true
insert-drain-equal=true
arbitrary-remove=true
arbitrary-drain=[1, 2, 3, 4, 5, 6, 7, 9, 10]
```
Outline: natural insert 67,2,5; max comparator; Task(name,priority,sequence) distinct same priority plus repeated a reference, remove absent compare-zero task and one equal occurrence, unique sequence with second inserted before first; overflow signs on MAX_VALUE,-1 only; all empty/normal pairs; null even nullsFirst, typed noncomparable Task and Number mixed Integer/Long natural vs custom comparingDouble. Invalid natural queues discarded after exceptions. Remove overloads with [67,2,5,2]. Reverse-order shallow copy sorted without changing source. Initial capacity1 then add [2,5,67,8], iterator/stream order printed as observation, not asserted; typed array sorted independently, drain checked. Iterator removal of actual returned unique int, double remove ISE, same-thread external addition followed by next observed CME (not general guarantee). Bulk and sequential insertion of descending 128..1, drain equals sorted values; no performance measurement. Arbitrary removal of 8 then expected remaining sorted multiset. No compiler-negative locally, no exact runner, no full clone/Gradle/JUnit/stress/benchmark/GUI. 48 lines are observations, not 48 independent tests; two traversal lines only printed.
