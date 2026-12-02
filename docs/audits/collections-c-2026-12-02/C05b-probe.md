# C05b — adapted independent probe
Local Linux Debian OpenJDK/javac21.0.12.1 build21.0.12.1+1-1-deb13u1-Debian, temp /tmp/c05b.NObB7W. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS. Actual javac --release 21 -Xlint:all -Werror Probe.java >compile.out 2>compile.err; java Probe >run.out 2>run.err, exit0 both, compile.out/err/run.err zero bytes. Actual 45 LF stdout (first44 lines verbatim, last mapping line described below):
~~~text
snapshot old=old
snapshot setValue=UnsupportedOperationException
navigation snapshot 1=UnsupportedOperationException
navigation snapshot 3=UnsupportedOperationException
navigation snapshot 1=UnsupportedOperationException
navigation snapshot 2=UnsupportedOperationException
navigation snapshot 2=UnsupportedOperationException
navigation snapshot 3=UnsupportedOperationException
navigation snapshot 1=UnsupportedOperationException
navigation snapshot 3=UnsupportedOperationException
poll remaining=[2]
entry old=two
entry writes through=changed
snapshot same reference=true
snapshot payload=a67
equivalent put old=first
equivalent size=1
actual stored a=true
actual stored b=false
remove actual stored=second
removed before mutation=true
new rank lookup=second
old rank missing=false
invalid key lookup observed=null
invalid key traversal observed=[67, 2, 3]
changed comparator lookup observed=null
changed comparator traversal observed=[1, 2, 3]
rebuilt order=[3, 2, 1]
rebuilt lookup=a
natural map null=NullPointerException
natural set null=NullPointerException
nullable first=null
nullable map keys=true
natural map null value=true
raw mixed key=ClassCastException
raw mixed element=ClassCastException
typed noncomparable first key=ClassCastException
custom mixed keys=2
ordered size=128
first last=[1, 128]
remove existing=67
removed absent=false
tree fail fast observed=ConcurrentModificationException
set fail fast observed=ConcurrentModificationException
~~~
Line45: serialized map mappings={1=1, 2=2, ... 66=66, 68=68, ... 128=128, 200=200} (abbreviated in this report only; actual complete map printed and equality asserted, all 128 mappings; full output digest below).
Separate BadKey.java:
~~~java
import java.util.TreeMap;
class BadKey { void bad(){new TreeMap<Integer,String>().put("x","y");} }
~~~
Actual javac --release 21 -XDrawDiagnostics BadKey.java >negative.log 2>&1 exit1:
~~~text
BadKey.java:2:56: compiler.err.cant.apply.symbols: kindname.method, put, java.lang.String,java.lang.String,{(compiler.misc.inapplicable.method: kindname.method, java.util.TreeMap, put(java.lang.Integer,java.lang.String), (compiler.misc.no.conforming.assignment.exists: (compiler.misc.inconvertible.types: java.lang.String, java.lang.Integer))),(compiler.misc.inapplicable.method: kindname.method, java.util.TreeMap, put(java.lang.Integer,java.lang.String,boolean), (compiler.misc.arg.length.mismatch))}
1 error
~~~
SHA256 Probe.java 2c4095e5d2007a4a7941e05b6cf36c60d67cec1e4925fca080059a486dd3139f; BadKey.java 82349119cab24417e7fa47b85f450e09d4a23622c96a389fedd5209004ae57ff; run.out 03c4e5a4d54566c3fb67b92c92db1e4166bd206cc69ded39f26604262e8f0bc5; negative.log 3d8debba61a710df177ee15b5df52ba6663547bb29a2a4d4a60424c37b8c1f52.
Reproduction: three article fragments adapted into main with imports java.util.*, java.io.*. eq(label,expected,actual) asserts Objects.equals then prints actual; ex requires RuntimeException subtype or fails. First map 1→old, snapshot, replace new, add2→two/3→three; eight navigation entries first,last,lower(2),floor(2),ceiling(2),higher(2),pollFirst,pollLast; each setValue throws, map retains2, entrySet iterator next setValue changed. Separate StringBuilder a snapshot before replacing source with b, mutate captured a append67. Ranked class int rank, comparator comparingInt; a/b rank1, equivalent put, obtain actual stored via firstEntry, remove before mutate/reinsert. Invalid key case insert rank2/1/3 then left.rank=67; lookup and traversal printed only. Invalid comparator case boolean[] reverse={false}, comparator uses Integer.compare(x,y) or Integer.compare(y,x), insert2/1/3, Map.copyOf saved before changing boolean; invalid observations printed only; new stable reverse-order tree putAll(saved) verified. Null cases and intentional raw mixed map/set, typed Object key natural CCE, custom Comparator.comparing(Object::toString) two heterogeneous keys; suppress raw/unchecked only intentional method. Insert 128 descending ints, remove67, add200 after iterator creation, tree/set CME observed in concrete I. Serialize only trusted natural integer map into ByteArrayOutputStream then read in-memory and compare mappings. No reflection, exact topology, timing, actual race, untrusted deserialization or arbitrary wire-format claim. Full temp source not archived, outline and digests retained. Adapted negative only, not shipped N01.
