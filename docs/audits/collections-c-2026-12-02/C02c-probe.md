# C02c — independent adapted probe
Debian OpenJDK/javac21.0.12.1 build 21.0.12.1+1-1-deb13u1-Debian, temp /tmp/c02c.qIkazy, LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS. Actual javac --release 21 -Xlint:all -Werror Probe.java && java Probe > run.out, exit0. Actual stdout 20 LF lines:
~~~text
[a, b]
[b, a]
insertion replace/reinsert OK
[a, b]
[a, b]
[b, a]
null and replace paths OK
views/reversed/putAll OK
access iterator CME observed
[b, a]
false
set position/reverse/equality OK
[a, c]
weak strong value/null key OK (no GC claim)
1
2
identity views/null OK
Hashtable rejects null
TreeMap comparator/null OK
HashMap shallow clone OK
~~~
SHA256 Probe.java 88e068c7db2931485bbb594532dfdece5ca6e29cd6e7919011a76cf43cafcfd4; run.out 094ee543823eace294982ddac262f181fb60be9461a12dac8d8d2b702d8beff5. Adapted article statements L185–193,209–217 (callback modified to fail if incorrectly invoked),231–241,251–261,287–297 in main. check(boolean) throws AssertionError on false, order(m,keys) checks new ArrayList<>(m.keySet()).equals(List.of(keys)). Fresh access map helper initializes a=v,b=67. Verify failed replace(a,67,68) no move; successful replace(a,1,1), replace(a,null,null), mapped-null getOrDefault, putIfAbsent(a,68) with previous1 and putIfAbsent(a,null) with previous null, mapped-null merge no callback, compute returning null removes. Verify containsKey/containsValue/keys/values/entry iterator and firstEntry no access, reverse get updates backing, putAll from linked source a,b, get(a) after iterator then next CME observed. LinkedHashSet reverse.addLast existing moves base first and equality order-insensitive. LRU exact expected [a,c]. Weak map put(key,key), get same identity, Reference.reachabilityFence(key), put(null,"null-key"), containsKey(null); no GC request or timing assertion, no empirical proof of non-collection. Distinct equal record IDs in HashMap/IdentityHashMap; two distinct new String("67") values, identity containsValue/entrySet and keySet; null mapping allowed. TreeMap BigDecimal compare==0 with null value, null-friendly comparator accepts null key/value. Hashtable null value NPE. HashMap.clone shares mutable StringBuilder value. Full temp source not archived to Git; outline/hash retained. No negative compilation fence here, no full shipped runner or real GC/reachability experiment, no timing/concurrency test.
