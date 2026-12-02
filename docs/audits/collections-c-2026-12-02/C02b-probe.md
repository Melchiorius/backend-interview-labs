# C02b independent adapted execution
Debian OpenJDK/javac21.0.12.1 build 21.0.12.1+1-1-deb13u1-Debian. Temp /tmp/c02b.HhGtv8. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS. Commands javac --release 21 -Xlint:all -Werror Probe.java; java Probe > run.out. Both exit0; 25 stdout LF lines, actual:
~~~text
66
null
n=16 nonComparable=17 comparable=4
n=32 nonComparable=33 comparable=5
n=67 nonComparable=68 comparable=6
n=128 nonComparable=129 comparable=7
67
null
false
68
null
false
mapped null retained=true
putIfAbsent=true
mapped null merge=true
merge null argument: NullPointerException
callback throws: IllegalArgumentException
structural callback: ConcurrentModificationException
callback side effect retained=true
replacement callback observed without CME
user hash exception: IllegalStateException
user equals exception: IllegalArgumentException
replacement iterator observed=true
structural iterator: ConcurrentModificationException
sequential interleaving=68
~~~
SHA256 Probe.java 11c60a0e2ee915d1d37c6bc530e40447197cf02c896a94318ae94bb77336e7d8; run.out 250e47cd596aac80965e8d75fc5f728c479f1cd7e40f46d455576492a9e1e86a. Adapted article record CollisionKey(id) hash67, HashMap<>(128) 67 distinct ids, equal/absent lookup, assertions. CountKey and OrderedKey each final id, hash67, equals increments static counter and compares id; OrderedKey implements Comparable<OrderedKey> with Integer.compare. Two maps initial256, insert n distinct keys, reset counters, absent -1 query; both return null. These observed counts are not guarantees, no timing/private layout measured. Second article six outputs reproduced exactly, extra checks on mapped-null computeIfAbsent, putIfAbsent, mapped-null merge callback not called, null merge value. Deliberately prohibited callback puts new key side and returns1 -> CME with side retained; callback replacing existing x -> observed no CME, not permitted pattern. BadKey hash throws ISE if flag set, equals always throws IAE; after inserting one valid-hash instance, query two distinct instances separately. Iterator existing value replace then next works in this probe; new key insertion then next CME; no universal guarantee. Sequential absence check twice then put67/68 yields68, no actual threads. Assertions fail if expected booleans/exceptions absent. Full temp source not archived, outline and exact digest retained. No compiler-negative fence in range, exact shared runner later, no local Gradle/JUnit/stress/benchmark.
