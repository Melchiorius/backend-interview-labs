# C05a — adapted independent probe
Linux Debian OpenJDK/javac21.0.12.1 build21.0.12.1+1-1-deb13u1-Debian, temp /tmp/c05a.JEyAOv. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS. Actual javac --release 21 -Xlint:all -Werror Probe.java >compile.out 2>compile.err; java Probe >run.out 2>run.err, exit0 both, compile.out/err/run.err zero bytes. Actual 63 LF stdout:
~~~text
overflow forward=-2147483648
overflow reverse=-2147483648
safe signs=[1, -1]
natural comparator=null
cycle signs=[1, 1, -1]
name only=0
chain sign=-1
reversed sign=1
null first=-1
null last=1
decimal equals=false
decimal compare=0
tree decimal size=1
hash decimal size=2
previous value=1
length map size=1
equivalent lookup=67
tie break size=2
tree equals hash=true
hash equals tree=false
sorted keys=[10, 20, 30]
neighbors=[10, 20, 20, 30]
set neighbors=[10, 20, 20, 30]
missing lower=null
first last=[10, 30]
poll set ends=[10, 30]
empty firstKey=NoSuchElementException
empty lastKey=NoSuchElementException
empty firstEntry=null
empty lastEntry=null
empty pollFirstEntry=null
empty pollLastEntry=null
empty first=NoSuchElementException
empty last=NoSuchElementException
empty pollFirst=null
empty pollLast=null
nullable lowerKey=null
nullable lowerEntry=null-key
absent lowerEntry=null
backing insert=middle
view replacement=changed
out of range put=IllegalArgumentException
default subMap=[10, 15, 20]
head tail=[[10, 15], [20, 30]]
empty valid range=true
bad endpoints=IllegalArgumentException
exclusive nested endpoint=3
inclusive nested endpoint=IllegalArgumentException
descending range=[30, 20, 15]
reverse write through=reverse
reversed keys=[30, 20, 15, 10]
map putFirst=UnsupportedOperationException
map putLast=UnsupportedOperationException
set range backed=[10, 15, 20, 30]
set out of range add=IllegalArgumentException
set head tail=[[10, 15], [20, 30]]
descending set removal=[10, 20, 30]
reversed set=[30, 20, 10]
set addFirst=UnsupportedOperationException
set addLast=UnsupportedOperationException
set removeFirst=10
map pollLastEntry=30
range clear backing=true
~~~
Separate BadTree.java:
~~~java
import java.util.TreeSet;
class BadTree { int x = new TreeSet<Integer>().get(0); }
~~~
Actual javac --release 21 -XDrawDiagnostics BadTree.java >negative.log 2>&1 exit1:
~~~text
BadTree.java:2:47: compiler.err.cant.resolve.location.args: kindname.method, get, , int, (compiler.misc.location: kindname.class, java.util.TreeSet<java.lang.Integer>, null)
1 error
~~~
SHA256 Probe.java ad69dacb0369b38cefd56e31a1849e6ff3af64f4572538c6793beec8ba4316bc; BadTree.java 06e7d849edeaa92974d58c9cb4c569547522387ee4d4c48edadc4378742e668a; run.out d6225e285414c6957dc5543fbb1d25ff58d01b6cffd5cdfe85b93fcd8d8e7cc7; negative.log a3298e717dab43b9eb54f202583a995ae284a651eb3090324eb63cf2d20d9191.
Five article fences adapted in main; eq asserts Objects.equals, ex requires specified RuntimeException subtype or fails. Finite cycle comparator (a,b)->a.equals(b)?0:((a+1)%3==b?1:-1) for {0,1,2}; no sort/tree call with invalid comparator. Record Person same name different id, comparing/name thenComparingInt/id. BigDecimal and length comparator as article, tie-break natural order, case-insensitive TreeSet A vs HashSet a asymmetry. TreeMap<Integer,String> insert30,10,20; separate TreeSet from keys; empty map/set all shown. Null-friendly map null->"null-key",67->"x"; entry distinguishes missing. Range [10,30) add15, replace20, excluded30 error, valid empty[16,19], nested headMap30 exclusive allowed/inclusive rejected; desc subMap(30,true,10,false). TreeSet [10,20,30] range add15, reject30, descending remove15, reversed view, explicit positioning UOE; removeFirst. Map pollLastEntry removes outside30, then range.clear removes remaining keys. No timing, reflection, private tree layout or invalid key mutation in this scope. Full temp source not archived; outline/digests retained. Adapted negative only, not exact shipped N02.
