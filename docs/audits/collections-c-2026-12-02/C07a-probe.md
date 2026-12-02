# C07a — adapted local probe

Actual Linux x86_64 Debian13 OpenJDK/javac21.0.12.1, /tmp/c07a/C07a.java. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JDK_JAVAC_OPTIONS.
```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror C07a.java >compile.out 2>compile.err
timeout 15 java C07a >actual.stdout 2>run.err
wc -l -c actual.stdout compile.out compile.err run.err
sha256sum C07a.java actual.stdout
```
Actual compile/JVM status0, 58 lines/1441 bytes; compile.out/compile.err/run.err all0 bytes. Source SHA256 4ea5259b567df8dc28c04203c30308d7396627ba78343fd5092050fa20836e8a; stdout SHA256 de31fbc794a1aef3bd1ba9dee6fee20df765c95120d1a9f4156d07445ecf4ff1. Full temporary source not archived.
```text
missing=null
null-key=NullPointerException
null-value=NullPointerException
putAbsent-first=null
putAbsent-existing=67
remove-wrong=false
replace-wrong=false
replace-matching=true
replace-existing=3
replace-missing=null
remove-match=true
conditional-remove-null=false
equals-not-identity=true
lost-update-trace=1
absent-compute=67
present-skips=67
absent-count=1
null-computed=null
null-not-stored=false
absent-exception=IllegalArgumentException
exception-not-stored=false
present-absent=null
present-update=68
present-exception=IllegalArgumentException
present-unchanged=68
present-remove=null
present-removed=false
compute-absent=67
compute-exception=IllegalArgumentException
compute-unchanged=67
compute-remove=null
compute-removed=false
merge-absent=1
merge-present=2
merge-exception=IllegalArgumentException
merge-unchanged=2
merge-remove=null
merge-removed=false
merge-null-value=NullPointerException
null-function=NullPointerException
payload-exception=IllegalArgumentException
same-mapping=true
payload-effect=67
default-absent-loses=67
default-absent-calls=1
default-absent-mapping=67
default-compute-result=68
default-compute-seen=[1, 67]
default-present-result=68
default-present-seen=[1, 67]
default-merge-result=68
default-merge-seen=[1, 67]
default-replaceAll-result=68
default-replaceAll-seen=[1, 67]
invalid-null-adapter-contains=true
invalid-null-adapter-get=null
invalid-null-adapter-default=67
HashMap-default-correct=null
```
Outline: own class uses Objects.equals assertion helper, exception-class checker, CHM<String,Integer> null/absence/conditional operation and callback cases, distinct new String objects equality, sequential get/get/put/put model, explicit callback counter for computeIfAbsent, absent/present skip verified with callback that would throw AssertionError, exception/null result tests; Payload.n modified inside compute then throws, same reference and changed n observed. DefaultMap extends AbstractMap<String,Integer> implements ConcurrentMap, delegates entrySet/get/put and four atomic primitives to CHM; does not override five tested defaults. A one-shot hook before conditional replace/putIfAbsent simulates competing backing update from1→67 or insertion67 after read/computation. Hook is in conditional primitive, not in callback; all calls single-threaded. computeIfAbsent candidate1 lost/returns67/count1; compute, computeIfPresent, merge, replaceAll see old values1,67 and final68; use list to record callback observations. Adapter diagnostic, not general production ConcurrentMap. NullAdapter deliberately nonconforming extends AbstractMap implements ConcurrentMap, delegates primitives to plain HashMap, leaves inherited getOrDefault; stored null gives erroneous default67 despite containsKey true, contrasting actual HashMap result null. This is a counterexample to using defaults outside their stated assumptions, not claim of a compliant null-supporting concurrent map. No real race, stress, recursive map mutation, actual blocking, local compiler-negative, exact shipped runner, Gradle/JUnit, benchmark, GUI/HTTP. 58 observations not 58 JUnit tests.
