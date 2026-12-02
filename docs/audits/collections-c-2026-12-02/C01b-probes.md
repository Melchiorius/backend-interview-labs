# C01b — local adapted probe, actual execution
Debian OpenJDK/javac 21.0.12.1 build 21.0.12.1+1-1-deb13u1-Debian, LC_ALL=C, JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS unset. Temp /tmp/c01b.Bvplwz. Adapted Probe.java in main retypes article L86–88,96–97 (exception caught),103–108,127–131 (assert intermediate results),141–147,157–162; adds explicit checks. Independent standalone negatives BadInvariant (article L172 field wrapped in class) and BadProducer (List<? extends Object>.add("67")). Not exact Git blob runnable replay or exhaustive test matrix.

~~~sh
javac --release 21 -Xlint:all -Werror Probe.java && java Probe > run.out
javac --release 21 -XDrawDiagnostics BadInvariant.java > BadInvariant.out 2> BadInvariant.err
javac --release 21 -XDrawDiagnostics BadProducer.java > BadProducer.out 2> BadProducer.err
sha256sum *.java run.out
wc -l run.out
~~~
Positive compile+JVM exit0; actual stdout 40 LF lines:
~~~text
false
true
true
hash collision: true
identity contrast: true
cross implementation: true
fixed add: UnsupportedOperationException
fixed remove absent: UnsupportedOperationException
factory null: NullPointerException
true
true
true
false
put previous: true
empty queue: true
empty remove: NoSuchElementException
empty element: NoSuchElementException
deque null: NullPointerException
removeAll: true
addAll: true
retainAll: true
removeIf: true
containsAll multiplicity: true
true
false
keySet add: UnsupportedOperationException
entry writes through: true
entry iterator removes: true
entry immutable: UnsupportedOperationException
entry copy null: NullPointerException
values removal: true
3
2
nonstructural replacement: true
shallow: true
set duplicate: IllegalArgumentException
map duplicate: IllegalArgumentException
copy null: NullPointerException
wildcards: true
self value: true
~~~
BadInvariant exit1 line2:45 compiler.err.prob.found.req/inconvertible.types ArrayList<String>→List<Object>; BadProducer exit1 line2:57 compiler.err.cant.apply.symbols with captureof ? extends Object incompatible String. Each diagnostic 1 error, separate invocation; exact message is compiler-specific. Actual SHA256:
- Probe.java b2f206fa2ac9bf820a31ab0e9a01a2866bdb6c5b464c9f6b754bee5185df5ee3
- BadInvariant.java d517a2da570c6632f058d7852c1c68c25b369a5f7f032966f197d4611b8a7c32
- BadProducer.java c91fd917dec6dd5668f016f51613e336e2fcbe21d3159eae97f7079c7d03ac3a
- run.out 9854896ee64418dce0764d73d8a5cd4b36ca38433940a50a3bfc7c8c78ceee3d

Additional checks: Aa/BB equal hash unequal equals; distinct new String objects value equal; HashMap vs TreeMap same mapping, ArrayList vs LinkedList same values; absent remove on List.of; HashMap.put previous null then67; empty ArrayDeque poll/peek null, remove/element NSE, null insertion NPE. Check intermediate bulk contents using equals, and containsAll duplicates. After keySet removal only b left; entrySet iterator next/setValue(67), Map.Entry.copyOf before iterator.remove; map empty and independent entry retained, values.remove removes sole mapping. Mutable backing source set(0,68) live sees 68 snapshot sees1, shallow mutable StringBuilder appended. Set.of duplicate and Map.of duplicate IAE; List.copyOf(Arrays.asList(67,null)) NPE; producer ArrayList<String> add(null) permitted, consumer ArrayList<Object> receives String. Self-value HashMap lookup identity, no recursive hash/equals invocation. Exception checks require expected subtype and fail if absent; boolean checks throw AssertionError if false. Exact full temp source not archived in repo; hashes and actual transcript/outline preserved. No JUnit count, no execution of invalid self-key, no serialization run; additional exact runner verification C02.
