# C01a — actual focused execution
Debian OpenJDK/javac 21.0.12.1 (build 21.0.12.1+1-1-deb13u1-Debian), LC_ALL=C; JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS unset. Temporary /tmp/c01a.JV9FlA. Adapted Probe.java wraps retyped article statement fragments L48–56 and L62–68 in main; adds independent contrasts. This is not exact Git-blob runner replay, not an exhaustive compile matrix. Standalone negative L29–32 retyped, not byte-compared with original fence. Commands:
~~~sh
javac --release 21 -Xlint:all -Werror Probe.java
java Probe
javac --release 21 -XDrawDiagnostics InvalidMapHierarchy.java
javac --release 21 -XDrawDiagnostics BadMap.java
javac --release 21 -XDrawDiagnostics BadSequenced.java
~~~
Positive compile exit0 stdout/stderr0; JVM exit0 stderr0. Actual full stdout:
~~~text
[67, 67]
true
false
1
second
third
snapshot=3,live=67
snapshot immutable
backed=fourth
set position=[67, 1]
access order=[b, a]
enum=[NEW, DONE]
enum map={NEW=67, DONE=null},contains=true
enum null key rejected
enum null element rejected
sorted compare vs equals=1:false
priority=1
enum sequenced=false:false
~~~
Each negative separate javac exit1 stdout0 one error. InvalidMapHierarchy line3:33 compiler.err.prob.found.req / inconvertible.types HashMap<String,Integer> -> Collection<String>. BadMap line2:75 same reason Map<capture ?,capture ?> -> Collection<?>. BadSequenced line2:61 compiler.err.prob.found.req / cant.apply.diamond.1 / infer.no.conforming.instance.exists HashSet<E> -> SequencedSet<Integer>. These are compiler observations not mandated diagnostic text.
Measured SHA256 local inputs: Probe.java b30bee8f2f1e005f77c73d8132c9b283f2664f7b7c95bab9ccecae0905bdeaec; InvalidMapHierarchy.java b4fe7d7029d63ee858dcecca8ddf5ed09bc9d2d4698358ce2a467b84778fe878; BadMap.java 500629795c0e2b4b22772cd70f9af942882641332d7b38c667f76b27b70a977e; BadSequenced.java 31a2ec0ef03785a425e4ac18f34bdfbda86208affb5cbc5bbb21deade2132572; run.out b0d94885e584956a4bdc7d77ad15464287ab5255088d5b264c4595e3417cb2f6.

Reproduction outline: article fragments unchanged except wrapping; after obtaining reverse snapshot for third, base put third=67 then compare snapshot/live; attempt setValue(68) expect UOE; reversed.putFirst("fourth",4) then original.lastEntry key. LinkedHashSet List.of(1,67) addFirst(67); access-order LinkedHashMap(16,0.75f,true) put a=1,b=67 get a; enum Status NEW,PAID,DONE, EnumSet.of(DONE,NEW), EnumMap put DONE=null/NEW=67, check contains and null insertions; TreeSet BigDecimal 1.0 and 1.00 compare size vs equals; PriorityQueue add67 then1 remove; SequencedSet.class.isAssignableFrom(EnumSet.class) and SequencedMap.class.isAssignableFrom(EnumMap.class). BadMap method contains Map<?,?> m = new HashMap<>(); Collection<?> c = m;. BadSequenced field SequencedSet<Integer> set = new HashSet<>();. No source or teaching modification. Full probe source not preserved in Git; commands/outline/hash and actual transcript recorded, no assertion of independently byte-reproducible transcription.
