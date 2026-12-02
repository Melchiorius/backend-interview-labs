# C03a — adapted independent probe
Local Linux Debian OpenJDK/javac21.0.12.1 build21.0.12.1+1-1-deb13u1-Debian, temp /tmp/c03a.TSzXR3. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS. Actual javac --release 21 -Xlint:all -Werror Probe.java >compile.out 2>compile.err; java Probe >run.out 2>run.err; exit0 both, compile.out/err/run.err zero bytes. Actual 26 LF stdout lines:
~~~text
2
0
1
IndexOutOfBoundsException
[67, 1, 2, 3]
2
[67, 1, 3]
1
remove overloads=[67]
[1, 67, 2, 3]
2
cursor remove=[1, 67, 3]
1
67
67
null
NoSuchElementException
NoSuchElementException
NoSuchElementException
NoSuchElementException
deque growth/order/end operations OK
full offer=false
IllegalStateException
IndexOutOfBoundsException
vector guarded operation OK (single thread)
Stack inherits positional API
~~~
Separate BadDeque.java:
~~~java
import java.util.ArrayDeque;
class BadDeque { int x = new ArrayDeque<Integer>().get(0); }
~~~
Actual javac --release 21 -XDrawDiagnostics BadDeque.java >negative.log 2>&1 exit1:
~~~text
BadDeque.java:2:51: compiler.err.cant.resolve.location.args: kindname.method, get, , int, (compiler.misc.location: kindname.class, java.util.ArrayDeque<java.lang.Integer>, null)
1 error
~~~
SHA256 Probe.java 0f7321fbad905a333ce2b62019d8e9905563402c311acc6941109c3b1bdd2391; BadDeque.java 4650cad7e59afcdffdf337f70c80173c09f58409169239b0d45e108e1b83094c; run.out 749da9737fcc38a09c24d7b58a436e924f397577561540e85b796cabd676533d; negative.log fc3377bc2029598325fd2c828e6d8036708fb6a3c58f308b1d7356320e2c19b7.
Reproduction: six article fragments wrapped in main with imports; check(boolean) throws AssertionError on false, throwsType requires requested RuntimeException or subtype and prints requested type name. Additional assertions add(size,68), remove overloads on [67,1,67], valid cursor next then remove, all empty poll/peek/last null and remove/element/removeLast NSE. Small deque initial2: append1,2/removeFirst1/append67/addFirst68/append0..99, drain68,2,67,0..99; then addFirst67/addLast68/pollLast68/pollFirst67. Tests logical order not private ring shape. Bounded ArrayBlockingQueue capacity1 offer67 then offer68 false and add68 ISE. Vector with sole67: two sequential !isEmpty observations then remove0 twice, second throws IOOBE (printed superclass), then refill and synchronized(v) snippet removes last, empty verified. Stack push1,push67, add(0,68), remove(0)==68/pop()==67 verifies inherited positional operations. No actual concurrency, no timing, no reflection. Full temp source not archived, outline and digests retained. Adapted compiler-negative, not shipped N02 replay.
