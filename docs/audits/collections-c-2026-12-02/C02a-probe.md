# C02a — independent adapted probe
Debian OpenJDK/javac 21.0.12.1 build 21.0.12.1+1-1-deb13u1-Debian, temp /tmp/c02a.EfXUQC; LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS. Actual commands javac --release 21 -Xlint:all -Werror Probe.java; java Probe > run.out; both exit0. 16 LF stdout lines. No reflective/private capacity access. The count is only user hashCode calls, not time or allocation measurement.
~~~text
2
one
one
mutated get=null, contains=false, size=1
entry key identity=true
2
null
true
true
factory null rejected
set add=true,false, null=true,false
independent=true
indices=1,1 -> 1,17
13th put hash calls=1, size=13
newHashMap size=0
newHashMap filled=67
~~~
SHA256 actual Probe.java a73cd8bf0f87525ad54c49385582d780f2b0b1eaf2cb01150a59fe8b7575ebad; run.out 573f56147ed0ecdf58ecc902ba8c375ccc32490f38edca0ab08209b077db4463.
Reproduction: three adapted article fragments wrapped in main; record Key(id) hash67; mutable key equality/hash by id, insert id1 then change67; map null key and x=null; additional null replacement, Map.of null exception, HashSet duplicate67/null, copy source.keySet then remove from source. CountKey final id and static calls increment in hashCode returning id, equals by id. Default HashMap insert i=1..12 keys (i==2?17:i==1?1:i+32), values i. Reset calls; insert CountKey(67) value67, print calls and size; assert size13 and values for fresh keys1/17. Arithmetic masks15/31; factory HashMap.<String,Integer>newHashMap(67), insert k0..k66 and assert size67. require throws AssertionError on false. Full probe source not archived, outline and exact digest retained; this is not byte-verified shipped runner replay, no claim internal table size measured. No additional compiler negatives in this checkpoint.
