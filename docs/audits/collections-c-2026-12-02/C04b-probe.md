# C04b independent adapted probe
Linux x86_64 Debian OpenJDK/javac21.0.12.1 build21.0.12.1+1-1-deb13u1-Debian, temp /tmp/c04b.6IDgOu, LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS. Actual javac --release 21 -Xlint:all -Werror Probe.java >compile.out 2>compile.err; java Probe >run.out 2>run.err, exit0 both, compile.out/err and run.err 0 bytes. Actual 42 LF stdout:
~~~text
array sum=68
both sums=136
array expression evaluations=1
array method sum=68
custom Iterable sum=68
iterator calls=1
entry sum=68
values sum=68
keys equal=true
COW old=[1, 2]
COW fresh=[1, 2, 67]
COW remove=UnsupportedOperationException
COW list set=UnsupportedOperationException
COW list add=UnsupportedOperationException
COW list remove=UnsupportedOperationException
COW same old reference=true
COW mutable payload=a67
CHM keys observed=[1, 67]
CHM live map=true
CHM values observed=[1, 67, 68]
CHM entries observed=[1=1, 67=67, 68=68]
first=1
remaining=[67, 2]
exhausted=false
same callback exception=true
before exception=[1, 67]
null action=NullPointerException
late traversal=[1, 2, 67]
bound estimate=2
bound advance observed=ConcurrentModificationException
action before detection=[1]
prefix present=true
prefix=[1, 2]
suffix=[67, 68]
exhausted advance=false
ArrayList ORDERED SIZED SUBSIZED=true
ArrayList IMMUTABLE=false
COW flags=true
COW split snapshot=[1, 2, 67]
CHM flags=true
CHM SIZED=false
ordered parallel result=[1, 2, 67]
~~~
Separate BadMapFor.java:
~~~java
import java.util.HashMap;
class BadMapFor { void bad() { for (var e : new HashMap<String,Integer>()) {} } }
~~~
Actual javac --release 21 -XDrawDiagnostics BadMapFor.java >negative.log 2>&1 exit1:
~~~text
BadMapFor.java:2:45: compiler.err.foreach.not.applicable.to.type: java.util.HashMap<java.lang.String,java.lang.Integer>, (compiler.misc.type.req.array.or.iterable)
1 error
~~~
SHA256 Probe.java 8289b69170ee40221ee7b47157712d26d8c8366d12d7cc0691416f729392055e; BadMapFor.java 536c689b9ef3acc790d263302a8b352d1fe376c41347e06f1fe24742d2ef7c66; run.out 02bb024f0117c322718f84b8602f866741804a906ac9391b44cb12c52297cdf1; negative.log 0e843c1b1e6444fdb5e212be79181c4a7108fe7fbb77847c17f641e819a96c6f.
Three article fragments adapted into main. eq asserts Objects.equals and prints result; ex requires RuntimeException subtype or fails. drain consumes iterator/spliterator into ArrayList. array() increments counter and returns {1,67}; Plain implements Iterable<Integer> with iterator counter and List.of(1,67).iterator(); verify HashMap entry/value sums and key set membership. COW snapshot created before add, separate current list and listIterator mutators, mutable old reference after source set. CHM initial 1→1,2→2, key iterator then put67/remove2, drain printed without exact subset/count/order assertion; compare map only at quiescence; values iterator then put68; entry iterator then remove1. No actual concurrent mutation or deterministic membership guarantee. forEachRemaining exception action mutates separate seen list, throws same failure object on67; no later use of that iterator. ArrayList first split traversal after add before binding; second estimateSize binds then add and tryAdvance effects list (deliberate invalidation diagnostic, not portable CME timing); third split prefix/suffix separately, exhausted tryAdvance false. Flags tested through hasCharacteristics, no reflection. COW split before add68; CHM key split flags, no SIZED. Ordered parallel list result only; no speed/thread claims. Full temp source not archived, outline and digests retained. Adapted negative only, not shipped N01 or exact runner.
